// upbox: date-mapped Breezy daily forecast intents for visible bitweather forecast columns.
package app.upbox.weather

import app.upbox.weather.model.BreezyForecastIntents
import app.upbox.weather.model.WeatherDaily
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BreezyForecastIntentsTest {
    private fun day(date: String) = WeatherDaily(date, 10, 5, "CLEAR")

    private val daily = listOf(
        day("2026-12-14"),
        day("2026-12-15"),
        day("2026-12-16"), // Wednesday, past when today is Thursday
        day("2026-12-17"), // Thursday
        day("2026-12-18"), // Friday
        day("2026-12-19"), // Saturday
        day("2026-12-20"), // Sunday
        day("2026-12-21"), // Monday (not visible: only five columns)
    )

    @Test
    fun columnsMapToTheirDateIndexAfterPastDaysAreFilteredOut() {
        val today = LocalDate.of(2026, 12, 17)
        val targets = BreezyForecastIntents.targets(daily, today)

        assertEquals(
            listOf("2026-12-17", "2026-12-18", "2026-12-19", "2026-12-20", "2026-12-21"),
            targets.map { it?.date },
        )
        // Three past entries (14th, 15th, 16th) stay in the index: visible column 0 is index 3.
        assertEquals(listOf(3, 4, 5, 6, 7), targets.map { it?.dailyIndex })
        assertEquals(listOf(0, 1, 2, 3, 4), targets.map { it?.column })
    }

    @Test
    fun fridayAndSaturdayColumnsProduceTheirDateExtras() {
        val today = LocalDate.of(2026, 12, 17)
        val friday = assertNotNull(
            BreezyForecastIntents.targetForColumn(daily, today, column = 1),
        )
        assertEquals("2026-12-18", friday.date)
        assertEquals(4, friday.dailyIndex)

        val saturday = assertNotNull(
            BreezyForecastIntents.targetForColumn(daily, today, column = 2),
        )
        assertEquals("2026-12-19", saturday.date)
        assertEquals(5, saturday.dailyIndex)
    }

    @Test
    fun placeholderColumnsFireNoIntent() {
        val stale = listOf(
            day("2026-12-12"),
            day("2026-12-13"),
            day("2026-12-14"),
            day("2026-12-16"),
            day("2026-12-17"),
            day("2026-12-18"),
        )
        val today = LocalDate.of(2026, 12, 16)
        val targets = BreezyForecastIntents.targets(stale, today)
        assertEquals(listOf(3, 4, 5), targets.take(3).map { it?.dailyIndex })
        assertNull(targets[3])
        assertNull(targets[4])
        assertNull(BreezyForecastIntents.targetForColumn(stale, today, column = 3))
        assertNull(BreezyForecastIntents.targetForColumn(stale, today, column = 4))
        assertNull(BreezyForecastIntents.targetForColumn(stale, today, column = -1))
        assertNull(BreezyForecastIntents.targetForColumn(stale, today, column = 5))

        val allPast = listOf(day("2026-12-10"), day("2026-12-11"))
        assertEquals(
            List(5) { null },
            BreezyForecastIntents.targets(allPast, today),
        )
    }

    @Test
    fun actionNamesFollowTheTargetPackage() {
        assertEquals(
            "org.breezyweather.ACTION_SHOW_DAILY_FORECAST",
            BreezyForecastIntents.actionFor("org.breezyweather"),
        )
        assertEquals(
            "org.breezyweather.debug.ACTION_SHOW_DAILY_FORECAST",
            BreezyForecastIntents.actionFor("org.breezyweather.debug"),
        )
        assertEquals("DAILY_INDEX", BreezyForecastIntents.KEY_DAILY_INDEX)
    }

    @Test
    fun packageResolutionPrefersStandardAndFallsBackToDebug() {
        assertEquals(
            "org.breezyweather",
            BreezyForecastIntents.resolvePackage { true },
        )
        assertEquals(
            "org.breezyweather",
            BreezyForecastIntents.resolvePackage { it == "org.breezyweather" || it == "org.breezyweather.debug" },
        )
        assertEquals(
            "org.breezyweather.debug",
            BreezyForecastIntents.resolvePackage { it == "org.breezyweather.debug" },
        )
        assertNull(BreezyForecastIntents.resolvePackage { false })
        assertNull(BreezyForecastIntents.resolvePackage { it == "org.example.other" })
    }

    @Test
    fun eachColumnUsesADistinctRequestCode() {
        val codes = (0 until 5).map { BreezyForecastIntents.requestCodeForColumn(it) }
        assertEquals(codes.size, codes.toSet().size)
        for (i in codes.indices) {
            for (j in i + 1 until codes.size) {
                assertNotEquals(codes[i], codes[j])
            }
        }
    }
}
