// upbox: Android-free filtering of daily forecast entries against the device's local date.
package app.upbox.weather.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

object WeatherDailyFilter {
    const val FORECAST_COLUMNS = 5

    /** Local calendar date for [nowMillis] in [zoneId] (the device time zone by default). */
    fun localDate(nowMillis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()

    /** Parses the snapshot's ISO local date; returns null for malformed values. */
    fun parseDate(date: String): LocalDate? =
        runCatching { LocalDate.parse(date.trim()) }.getOrNull()

    /**
     * Drops every daily entry whose date is before [today], then keeps the first
     * [FORECAST_COLUMNS] remaining entries in their original order. Entries with unparseable
     * dates cannot be placed in the local calendar and are dropped as well.
     */
    fun filter(daily: List<WeatherDaily>, today: LocalDate): List<WeatherDaily> {
        val result = ArrayList<WeatherDaily>(FORECAST_COLUMNS)
        for (entry in daily) {
            val date = parseDate(entry.date) ?: continue
            if (date.isBefore(today)) continue
            result.add(entry)
            if (result.size == FORECAST_COLUMNS) break
        }
        return result
    }

    /**
     * Always returns exactly [FORECAST_COLUMNS] slots: the remaining future entries followed by
     * null placeholders so the view can render "--" without gaps or crashing.
     */
    fun columns(daily: List<WeatherDaily>, today: LocalDate): List<WeatherDaily?> {
        val visible = filter(daily, today)
        return List(FORECAST_COLUMNS) { index -> visible.getOrNull(index) }
    }
}
