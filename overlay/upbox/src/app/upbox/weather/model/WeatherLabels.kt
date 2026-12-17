// upbox: locale-aware clock, date and weekday labels for the bitweather view.
package app.upbox.weather.model

import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object WeatherLabels {
    const val DATE_SKELETON = "EEE d MMM"
    const val WEEKDAY_SKELETON = "EEE"
    const val PLACEHOLDER = "--"

    /** Formats the clock digits in the same locale as every other label in the view. */
    fun formatClock(hour: Int, minute: Int, locale: Locale): String =
        String.format(locale, "%02d:%02d", hour, minute)

    /**
     * Formats [nowMillis] using the CLDR best date [bestPattern] (from
     * android.text.format.DateFormat.getBestDateTimePattern) for [locale].
     */
    fun formatDate(
        nowMillis: Long,
        locale: Locale,
        bestPattern: String,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val formatter = SimpleDateFormat(bestPattern, locale)
        formatter.timeZone = TimeZone.getTimeZone(zoneId)
        return formatter.format(Date(nowMillis))
    }

    /**
     * Returns the localized [todayLabel] from string resources when [date] is [today],
     * otherwise the format-style short weekday of [date] in [locale].
     */
    fun dayLabel(
        date: String,
        today: LocalDate,
        locale: Locale,
        todayLabel: String,
        weekdayPattern: String = WEEKDAY_SKELETON,
    ): String {
        val parsed = WeatherDailyFilter.parseDate(date) ?: return PLACEHOLDER
        if (parsed == today) return todayLabel
        return DateTimeFormatter.ofPattern(weekdayPattern, locale).format(parsed)
    }
}
