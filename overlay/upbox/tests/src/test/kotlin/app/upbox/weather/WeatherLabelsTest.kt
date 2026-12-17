// upbox: locale label formatting tests for the bitweather view (de-DE, en-US, en-GB).
package app.upbox.weather

import app.upbox.weather.model.WeatherDaily
import app.upbox.weather.model.WeatherDailyFilter
import app.upbox.weather.model.WeatherLabels
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class WeatherLabelsTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val de = Locale.forLanguageTag("de-DE")
    private val us = Locale.forLanguageTag("en-US")
    private val gb = Locale.forLanguageTag("en-GB")
    private val dec15 = Instant.parse("2026-12-15T11:00:00Z").toEpochMilli()
    private val today = LocalDate.of(2026, 12, 15)

    private data class LabelCase(
        val locale: Locale,
        val todayLabel: String,
        val expectedLabels: List<String>,
    )

    private fun day(date: String) = WeatherDaily(date, 10, 5, "CLEAR")

    private val daily = listOf(
        day("2026-12-14"),
        day("2026-12-15"),
        day("2026-12-16"),
        day("2026-12-17"),
        day("2026-12-18"),
        day("2026-12-19"),
    )

    @Test
    fun germanLabelsUseGermanLocale() {
        assertEquals(
            "Di., 15. Dez.",
            WeatherLabels.formatDate(dec15, de, "EEE, d. MMM", berlin),
        )
        assertEquals(
            "Heute",
            WeatherLabels.dayLabel("2026-12-15", today, de, "Heute"),
        )
        assertEquals(
            "Mi.",
            WeatherLabels.dayLabel("2026-12-16", today, de, "Heute"),
        )
        assertEquals(
            "Do.",
            WeatherLabels.dayLabel("2026-12-17", today, de, "Heute"),
        )
        assertEquals("04:05", WeatherLabels.formatClock(4, 5, de))
    }

    @Test
    fun englishUsLabelsUseAmericanLocale() {
        assertEquals(
            "Tue, Dec 15",
            WeatherLabels.formatDate(dec15, us, "EEE, MMM d", berlin),
        )
        assertEquals(
            "Today",
            WeatherLabels.dayLabel("2026-12-15", today, us, "Today"),
        )
        assertEquals(
            "Wed",
            WeatherLabels.dayLabel("2026-12-16", today, us, "Today"),
        )
        assertEquals(
            "Thu",
            WeatherLabels.dayLabel("2026-12-17", today, us, "Today"),
        )
        assertEquals("04:05", WeatherLabels.formatClock(4, 5, us))
    }

    @Test
    fun englishGbLabelsUseBritishLocale() {
        assertEquals(
            "Tue, 15 Dec",
            WeatherLabels.formatDate(dec15, gb, "EEE, d MMM", berlin),
        )
        assertEquals(
            "Today",
            WeatherLabels.dayLabel("2026-12-15", today, gb, "Today"),
        )
        assertEquals(
            "Wed",
            WeatherLabels.dayLabel("2026-12-16", today, gb, "Today"),
        )
        assertEquals(
            "Thu",
            WeatherLabels.dayLabel("2026-12-17", today, gb, "Today"),
        )
        assertEquals("04:05", WeatherLabels.formatClock(4, 5, gb))
    }

    @Test
    fun dateChangeFilteringKeepsTodayInColumnOneInEveryLocale() {
        val cases = listOf(
            LabelCase(de, "Heute", listOf("Heute", "Mi.", "Do.", "Fr.", "Sa.")),
            LabelCase(us, "Today", listOf("Today", "Wed", "Thu", "Fri", "Sat")),
            LabelCase(gb, "Today", listOf("Today", "Wed", "Thu", "Fri", "Sat")),
        )
        for ((locale, todayLabel, expectedLabels) in cases) {
            val columns = WeatherDailyFilter.columns(daily, today)
            assertEquals("2026-12-15", columns[0]?.date)
            val labels = columns.map { entry ->
                if (entry == null) {
                    WeatherLabels.PLACEHOLDER
                } else {
                    WeatherLabels.dayLabel(
                        date = entry.date,
                        today = today,
                        locale = locale,
                        todayLabel = todayLabel,
                    )
                }
            }
            assertEquals(expectedLabels, labels)
        }
    }

    @Test
    fun dateChangeToNextDayDropsYesterdayAndColumnOneIsStillToday() {
        val nextDay = LocalDate.of(2026, 12, 16)
        val cases = listOf(
            LabelCase(de, "Heute", listOf("Heute", "Do.", "Fr.", "Sa.", "--")),
            LabelCase(us, "Today", listOf("Today", "Thu", "Fri", "Sat", "--")),
            LabelCase(gb, "Today", listOf("Today", "Thu", "Fri", "Sat", "--")),
        )
        for ((locale, todayLabel, expectedLabels) in cases) {
            val columns = WeatherDailyFilter.columns(daily, nextDay)
            assertEquals("2026-12-16", columns[0]?.date)
            val labels = columns.map { entry ->
                if (entry == null) {
                    WeatherLabels.PLACEHOLDER
                } else {
                    WeatherLabels.dayLabel(
                        date = entry.date,
                        today = nextDay,
                        locale = locale,
                        todayLabel = todayLabel,
                    )
                }
            }
            assertEquals(expectedLabels, labels)
        }
    }
}
