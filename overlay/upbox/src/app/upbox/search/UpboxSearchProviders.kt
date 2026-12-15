// upbox: extra search providers for conversions, calendar events and Nextcloud files.
package app.upbox.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import app.lawnchair.search.algorithms.data.Calculation
import app.lawnchair.search.algorithms.engine.SearchProvider
import app.lawnchair.search.algorithms.engine.SearchResult
import app.lawnchair.search.algorithms.engine.UpboxSearchResult
import app.lawnchair.search.algorithms.engine.UpboxSection
import app.upbox.search.model.CurrencyConverter
import app.upbox.search.model.EcbRateCache
import app.upbox.search.model.EcbRatesRepository
import app.upbox.search.model.UnitConverter
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object UpboxSearchProviders {
    fun all(): List<SearchProvider> = listOf(
        ConversionSearchProvider,
        CalendarSearchProvider,
        NextcloudSearchProvider,
    )
}

object EcbRatesFetcher {
    const val RATE_URL = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 10_000

    fun fetch(): String? {
        val connection = (URL(RATE_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            useCaches = false
            setRequestProperty("User-Agent", "Wobblechair")
        }
        return try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) return null
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            connection.disconnect()
        }
    }
}

object ConversionSearchProvider : SearchProvider {
    override val id: String = "upbox_conversions"

    override fun search(context: Context, query: String): Flow<List<SearchResult>> = flow {
        if (query.isBlank() || !UpboxSearchPrefs.conversionsEnabled(context)) {
            emit(emptyList())
            return@flow
        }
        val local = UnitConverter.convert(query)
        if (local != null) {
            emit(
                listOf(
                    SearchResult.Calculation(
                        Calculation(
                            equation = local.subtitle,
                            result = local.result,
                            isValid = true,
                        ),
                    ),
                ),
            )
            return@flow
        }
        if (!CurrencyConverter.looksLikeCurrency(query)) {
            emit(emptyList())
            return@flow
        }
        val answer = withContext(Dispatchers.IO) {
            val cacheFile = File(File(context.filesDir, "upbox_search"), "ecb_rates.json")
            val rates = EcbRatesRepository(EcbRateCache(cacheFile)).rates {
                EcbRatesFetcher.fetch()
            }
            rates?.let { CurrencyConverter.convert(query, it) }
        }
        if (answer == null) {
            emit(emptyList())
        } else {
            emit(
                listOf(
                    SearchResult.Calculation(
                        Calculation(
                            equation = answer.subtitle,
                            result = answer.result,
                            isValid = true,
                        ),
                    ),
                ),
            )
        }
    }
}

object CalendarSearchProvider : SearchProvider {
    override val id: String = "upbox_calendar"
    private const val MAX_RESULTS = 5

    override fun search(context: Context, query: String): Flow<List<SearchResult>> = flow {
        if (query.isBlank() || !UpboxSearchPrefs.calendarEnabled(context)) {
            emit(emptyList())
            return@flow
        }
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            emit(emptyList())
            return@flow
        }
        val events = withContext(Dispatchers.IO) { queryEvents(context, query.trim(), MAX_RESULTS) }
        emit(
            events.map<UpboxCalendarEvent, SearchResult> { event ->
                UpboxSearchResult(
                    section = UpboxSection.CALENDAR,
                    target = UpboxResultTargets.createCalendarTarget(context, event),
                )
            },
        )
    }

    private fun queryEvents(context: Context, query: String, max: Int): List<UpboxCalendarEvent> {
        return try {
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.ALL_DAY,
                CalendarContract.Events.EVENT_LOCATION,
            )
            val selection = "(" +
                "${CalendarContract.Events.TITLE} LIKE ? OR " +
                "${CalendarContract.Events.DESCRIPTION} LIKE ? OR " +
                "${CalendarContract.Events.EVENT_LOCATION} LIKE ?" +
                ") AND ${CalendarContract.Events.DELETED} = 0"
            val args = arrayOf("%$query%", "%$query%", "%$query%")
            val results = mutableListOf<UpboxCalendarEvent>()
            context.contentResolver.query(
                CalendarContract.Events.CONTENT_URI,
                projection,
                selection,
                args,
                "${CalendarContract.Events.DTSTART} ASC",
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
                val titleIndex = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                val startIndex = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                val endIndex = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
                val allDayIndex = cursor.getColumnIndexOrThrow(CalendarContract.Events.ALL_DAY)
                val locationIndex = cursor.getColumnIndex(CalendarContract.Events.EVENT_LOCATION)
                while (cursor.moveToNext() && results.size < max) {
                    if (cursor.isNull(startIndex) || cursor.isNull(titleIndex)) continue
                    val id = cursor.getLong(idIndex)
                    val title = cursor.getString(titleIndex)?.takeIf { it.isNotBlank() } ?: continue
                    val start = cursor.getLong(startIndex)
                    val end = if (cursor.isNull(endIndex)) start else cursor.getLong(endIndex)
                    val allDay = cursor.getInt(allDayIndex) != 0
                    val location = if (locationIndex >= 0 && !cursor.isNull(locationIndex)) {
                        cursor.getString(locationIndex)?.takeIf { it.isNotBlank() }
                    } else {
                        null
                    }
                    results.add(UpboxCalendarEvent(id, title, start, end, allDay, location))
                }
            }
            results
        } catch (_: Throwable) {
            emptyList()
        }
    }
}

object NextcloudSearchProvider : SearchProvider {
    override val id: String = "upbox_nextcloud"
    private const val MAX_RESULTS = 5
    private const val DEBOUNCE_MS = 350L
    private const val SEARCH_TIMEOUT_MS = 10_000L

    override fun search(context: Context, query: String): Flow<List<SearchResult>> = flow {
        if (query.isBlank() || !UpboxSearchPrefs.nextcloudEnabled(context)) {
            emit(emptyList())
            return@flow
        }
        emit(emptyList())
        delay(DEBOUNCE_MS)
        if (!UpboxSearchPrefs.nextcloudEnabled(context)) {
            emit(emptyList())
            return@flow
        }
        val credentials = NextcloudCredentialStore.load(context)
        if (credentials == null) {
            emit(emptyList())
            return@flow
        }
        val entries = withTimeoutOrNull(SEARCH_TIMEOUT_MS) {
            NextcloudClient.search(
                server = credentials.server,
                credentials = credentials,
                query = query.trim(),
                limit = MAX_RESULTS,
            )
        }.orEmpty()
        if (!UpboxSearchPrefs.nextcloudEnabled(context)) {
            emit(emptyList())
            return@flow
        }
        emit(
            entries.take(MAX_RESULTS).map<app.upbox.search.model.NextcloudSearchEntry, SearchResult> { entry ->
                UpboxSearchResult(
                    section = UpboxSection.NEXTCLOUD,
                    target = UpboxResultTargets.createNextcloudTarget(context, entry),
                )
            },
        )
    }
}
