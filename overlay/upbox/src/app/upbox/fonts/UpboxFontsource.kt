package app.upbox.fonts

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.ui.text.font.FontFamily
import app.upbox.fonts.model.FontsourceCache
import app.upbox.fonts.model.FontsourceCatalog
import app.upbox.fonts.model.FontsourceIds
import app.upbox.fonts.model.FontsourceSelection
import app.upbox.fonts.model.TtfValidator
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Downloads Google font families from Fontsource instead of the Google Play
 * services font provider.
 *
 * Every family is resolved through `https://api.fontsource.org/v1/fonts/{id}`;
 * the TrueType files are fetched from the jsDelivr URLs that the API returns
 * (pinned to the reported package version). Files are cached below
 * `filesDir/upbox_fonts`, so a font that was downloaded once keeps working
 * offline, including after a launcher restart.
 *
 * All work runs on a private IO scope. The returned [Deferred] cannot be
 * cancelled by a preview that leaves the screen; it is shared by every caller
 * that asks for the same family variant.
 */
object UpboxFontsource {

    private const val API_BASE = "https://api.fontsource.org/v1/fonts/"
    private const val TAG = "UpboxFontsource"
    private const val USER_AGENT = "upbox-launcher-fontsource/1"
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val MAX_REDIRECTS = 3
    private const val MAX_METADATA_BYTES = 1L * 1024 * 1024
    private const val MAX_TTF_BYTES = 8L * 1024 * 1024
    private const val MAX_CACHE_BYTES = 32L * 1024 * 1024
    private const val METADATA_TTL_MS = 30L * 24 * 60 * 60 * 1000
    private const val MISSING_TTL_MS = 7L * 24 * 60 * 60 * 1000
    private const val MAX_MEMORY_FONTS = 64

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("upbox-fontsource"))

    private val inflight = ConcurrentHashMap<String, Deferred<FontsourceResult>>()

    private val caches = ConcurrentHashMap<String, FontsourceCache>()

    private val memory = object : LinkedHashMap<String, Typeface>(MAX_MEMORY_FONTS, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, Typeface>?,
        ): Boolean = size > MAX_MEMORY_FONTS
    }

    /** The Fontsource loader replaces the GMS font provider for this fork. */
    fun replacesGmsFonts(): Boolean = true

    /** Typeface that is already in memory; never touches disk or network. */
    fun cachedTypeface(context: Context, family: String, variant: String): Typeface? {
        val key = key(family, variant)
        return synchronized(memory) { memory[key] }
    }

    /** Compose family backed by the cached Fontsource typeface or the default typeface. */
    fun composeFamily(context: Context, family: String, variant: String): FontFamily =
        FontFamily(cachedTypeface(context, family, variant) ?: Typeface.DEFAULT)

    suspend fun load(context: Context, family: String, variant: String): Typeface? =
        result(context, family, variant).typefaceOrNull

    suspend fun result(context: Context, family: String, variant: String): FontsourceResult {
        cachedTypeface(context, family, variant)?.let { return FontsourceResult.Loaded(it) }

        val key = key(family, variant)
        val created = scope.async(start = CoroutineStart.LAZY) {
            try {
                loadInternal(context.applicationContext, family, variant)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "cannot resolve $family $variant", e)
                FontsourceResult.Failed(FailureReason.NETWORK)
            }
        }
        val winner = inflight.putIfAbsent(key, created)
        val deferred = winner ?: created.also { job ->
            job.invokeOnCompletion { inflight.remove(key, job) }
            job.start()
        }
        return deferred.await()
    }

    private suspend fun loadInternal(
        context: Context,
        family: String,
        variant: String,
    ): FontsourceResult {
        val id = FontsourceIds.fromFamily(family)
        if (id.isEmpty()) return FontsourceResult.Missing

        val cache = cacheFor(context)
        val cachedMetadata = cache.readMetadata(id)
        val cachedSelection = cachedMetadata
            ?.let(FontsourceCatalog::parse)
            ?.let { FontsourceCatalog.select(it, variant) }

        if (cachedSelection != null && cache.isFullyCached(cachedSelection)) {
            return loaded(cache, cachedSelection, family, variant)
        }

        val missingFresh = cache.isMarkedMissing(id) &&
            (cache.missingAgeMillis(id) ?: Long.MAX_VALUE) < MISSING_TTL_MS
        if (missingFresh && cachedSelection == null) return FontsourceResult.Missing

        var selection = cachedSelection
        val metadataFresh = (cache.metadataAgeMillis(id) ?: Long.MAX_VALUE) < METADATA_TTL_MS
        if (selection == null || !metadataFresh) {
            when (val refreshed = refreshMetadata(cache, id, variant)) {
                is RefreshResult.Ready -> selection = refreshed.selection
                RefreshResult.Missing -> return FontsourceResult.Missing
                is RefreshResult.Failed -> if (selection == null) return FontsourceResult.Failed(refreshed.reason)
            }
        }
        val files = ArrayList<File>(selection.files.size)
        for ((index, spec) in selection.files.withIndex()) {
            val target = cache.fileFor(selection, spec.subset)
            if (cache.isUsable(target) && typefaceFor(target) != null) {
                files += target
                continue
            }
            cache.deleteCorrupt(target)
            try {
                downloadFile(target, spec.url)
                files += target
            } catch (e: CancellationException) {
                throw e
            } catch (e: InvalidFontException) {
                Log.w(TAG, "invalid font for ${spec.subset}: ${spec.url}", e)
                if (index == 0) return FontsourceResult.Failed(FailureReason.INVALID_FONT)
            } catch (e: HttpStatusException) {
                Log.w(TAG, "HTTP ${e.code} for ${spec.url}")
                if (index == 0) return FontsourceResult.Failed(FailureReason.HTTP)
            } catch (e: IOException) {
                Log.w(TAG, "download failed for ${spec.url}", e)
                if (index == 0) return FontsourceResult.Failed(FailureReason.NETWORK)
            }
        }
        if (files.isEmpty()) return FontsourceResult.Failed(FailureReason.NETWORK)

        val typeface = buildTypeface(files) ?: run {
            Log.w(TAG, "Typeface rejected cached files for $family $variant")
            return FontsourceResult.Failed(FailureReason.INVALID_FONT)
        }
        cache.touch(files)
        memoryPut(key(family, variant), typeface)
        runCatching { cache.cleanup(MAX_CACHE_BYTES) }
        return FontsourceResult.Loaded(typeface)
    }

    private fun loaded(
        cache: FontsourceCache,
        selection: FontsourceSelection,
        family: String,
        variant: String,
    ): FontsourceResult {
        val files = cache.usableFiles(selection)
        if (files.size != selection.files.size) {
            return FontsourceResult.Failed(FailureReason.INVALID_FONT)
        }
        val typeface = buildTypeface(files) ?: run {
            Log.w(TAG, "Typeface rejected cached files for $family $variant")
            return FontsourceResult.Failed(FailureReason.INVALID_FONT)
        }
        cache.touch(files)
        memoryPut(key(family, variant), typeface)
        return FontsourceResult.Loaded(typeface)
    }

    private suspend fun refreshMetadata(
        cache: FontsourceCache,
        id: String,
        variant: String,
    ): RefreshResult {
        val raw = try {
            fetchMetadata(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            if (e.code == HttpURLConnection.HTTP_NOT_FOUND) {
                cache.markMissing(id)
                return RefreshResult.Missing
            }
            return RefreshResult.Failed(FailureReason.HTTP)
        } catch (e: IOException) {
            return RefreshResult.Failed(FailureReason.NETWORK)
        }

        if (raw == null) {
            cache.markMissing(id)
            return RefreshResult.Missing
        }
        val parsed = FontsourceCatalog.parse(raw) ?: return RefreshResult.Failed(FailureReason.METADATA)
        val selection = FontsourceCatalog.select(parsed, variant)
            ?: return RefreshResult.Failed(FailureReason.METADATA)
        cache.writeMetadata(id, raw)
        return RefreshResult.Ready(selection)
    }

    /** Raw API document, or null for HTTP 404. */
    private suspend fun fetchMetadata(id: String): String? {
        return try {
            String(httpGet(API_BASE + id, "application/json", MAX_METADATA_BYTES), Charsets.UTF_8)
        } catch (e: HttpStatusException) {
            if (e.code == HttpURLConnection.HTTP_NOT_FOUND) null else throw e
        }
    }

    private suspend fun downloadFile(target: File, url: String) {
        val bytes = httpGet(url, "font/ttf,application/octet-stream", MAX_TTF_BYTES)
        target.parentFile?.mkdirs()
        val part = File.createTempFile("${target.name}.", ".part", target.parentFile)
        try {
            FileOutputStream(part).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            if (!TtfValidator.isValid(part)) throw InvalidFontException("invalid TTF")
            if (typefaceFor(part) == null) throw InvalidFontException("Typeface rejected the font")
            if (!part.renameTo(target)) {
                target.delete()
                if (!part.renameTo(target)) throw IOException("cannot move ${part.name} into place")
            }
        } finally {
            if (part.exists()) part.delete()
        }
    }

    private suspend fun httpGet(urlString: String, accept: String, maxBytes: Long): ByteArray {
        var current = URL(urlString)
        repeat(MAX_REDIRECTS + 1) {
            currentCoroutineContext().ensureActive()
            validateUrl(current)

            val connection = (current.openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", USER_AGENT)
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: throw IOException("redirect without location")
                    current = URL(current, location)
                    return@repeat
                }
                if (code != HttpURLConnection.HTTP_OK) throw HttpStatusException(code)
                val declared = connection.contentLengthLong
                if (declared > maxBytes) throw IOException("response too large")

                connection.inputStream.use { input ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw IOException("response too large")
                        output.write(buffer, 0, read)
                    }
                    return output.toByteArray()
                }
            } finally {
                connection.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    private fun validateUrl(url: URL) {
        if (!url.protocol.equals("https", ignoreCase = true)) throw IOException("HTTPS required")
        when (url.host.lowercase()) {
            "api.fontsource.org" ->
                if (!url.path.startsWith("/v1/fonts/")) throw IOException("unexpected API path")
            "cdn.jsdelivr.net" ->
                if (!FontsourceCatalog.isAllowedDownloadUrl(url.toString())) {
                    throw IOException("unexpected font URL")
                }
            else -> throw IOException("unexpected host: ${url.host}")
        }
    }

    private fun typefaceFor(file: File): Typeface? =
        runCatching { Typeface.createFromFile(file) }.getOrNull()

    private fun buildTypeface(files: List<File>): Typeface? {
        if (files.isEmpty()) return null
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Api29.build(files)
            } else {
                Typeface.createFromFile(files.first())
            }
        }.getOrNull()
    }

    private fun cacheFor(context: Context): FontsourceCache {
        val root = File(context.filesDir, "upbox_fonts")
        return synchronized(caches) {
            caches[root.absolutePath] ?: FontsourceCache(root)
                .apply { ensureDirectories() }
                .also { caches[root.absolutePath] = it }
        }
    }

    private fun memoryPut(key: String, typeface: Typeface) {
        synchronized(memory) { memory[key] = typeface }
    }

    private fun key(family: String, variant: String): String =
        FontsourceIds.fromFamily(family) + "|" + variant

    private sealed interface RefreshResult {
        data class Ready(val selection: FontsourceSelection) : RefreshResult
        data object Missing : RefreshResult
        data class Failed(val reason: FailureReason) : RefreshResult
    }

    private class HttpStatusException(val code: Int) : IOException("HTTP $code")

    private class InvalidFontException(message: String) : IOException(message)
    /**
     * API 29 is the first release with android.graphics.fonts and a fallback
     * builder. Keeping it in its own object prevents class verification from
     * loading these types on Android 8/9, where minSdk 26 still runs.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private object Api29 {
        fun build(files: List<File>): Typeface {
            val families = files.map { file ->
                PlatformFontFamily.Builder(PlatformFont.Builder(file).build()).build()
            }
            val builder = Typeface.CustomFallbackBuilder(families.first())
            families.drop(1).forEach { builder.addCustomFallback(it) }
            return builder.build()
        }
    }
}
