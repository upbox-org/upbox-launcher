// upbox: Android-free mapping of visible forecast columns to Breezy Weather daily forecast intents.
package app.upbox.weather.model

import java.time.LocalDate

/** A visible forecast column resolved to a Breezy Weather daily forecast index by date. */
data class BreezyForecastTarget(
    val column: Int,
    val date: String,
    val dailyIndex: Int,
)

object BreezyForecastIntents {
    const val PACKAGE = "org.breezyweather"
    const val DEBUG_PACKAGE = "org.breezyweather.debug"
    val PACKAGES: List<String> = listOf(PACKAGE, DEBUG_PACKAGE)

    const val ACTION_SUFFIX = ".ACTION_SHOW_DAILY_FORECAST"
    const val KEY_DAILY_INDEX = "DAILY_INDEX"

    /** Request codes are distinct per forecast column so PendingIntents are never reused. */
    const val REQUEST_CODE_BASE = 0x4257

    fun actionFor(packageName: String): String = packageName + ACTION_SUFFIX

    /** Prefers org.breezyweather and falls back to org.breezyweather.debug when only that is installed. */
    fun resolvePackage(isInstalled: (String) -> Boolean): String? =
        PACKAGES.firstOrNull(isInstalled)

    fun requestCodeForColumn(column: Int): Int {
        require(column in 0 until WeatherDailyFilter.FORECAST_COLUMNS) { "invalid column $column" }
        return REQUEST_CODE_BASE + column
    }

    /**
     * Maps every visible column (0..FORECAST_COLUMNS-1) to the index of its date in the complete
     * [daily] list. Past days hidden by WeatherDailyFilter still occupy their original index, so
     * column 1 is not assumed to be Breezy index 0. Placeholder columns ("--") map to null.
     */
    fun targets(daily: List<WeatherDaily>, today: LocalDate): List<BreezyForecastTarget?> =
        WeatherDailyFilter.columns(daily, today).mapIndexed { column, entry ->
            val date = entry?.let { WeatherDailyFilter.parseDate(it.date) }
                ?: return@mapIndexed null
            val index = daily.indexOfFirst { WeatherDailyFilter.parseDate(it.date) == date }
            if (index < 0) null else BreezyForecastTarget(column, date.toString(), index)
        }

    fun targetForColumn(daily: List<WeatherDaily>, today: LocalDate, column: Int): BreezyForecastTarget? =
        targets(daily, today).getOrNull(column)
}
