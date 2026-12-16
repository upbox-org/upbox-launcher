package app.upbox.weather

import app.upbox.weather.model.BitweatherAvailability
import app.upbox.weather.model.BitweatherSwapStateMachine
import app.upbox.weather.model.GridItem
import app.upbox.weather.model.SmartspaceContent
import app.upbox.weather.model.WeatherDaily
import app.upbox.weather.model.WeatherDailyFilter
import app.upbox.weather.model.WeatherRowMigration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WeatherDailyFilterTest {
    private fun day(date: String) = WeatherDaily(date, 10, 5, "CLEAR")

    private val fiveDays = listOf(
        day("2026-12-15"),
        day("2026-12-16"),
        day("2026-12-17"),
        day("2026-12-18"),
        day("2026-12-19"),
    )

    @Test
    fun dropsYesterdayAndStartsColumnOneWithToday() {
        val columns = WeatherDailyFilter.columns(fiveDays, LocalDate.of(2026, 12, 16))
        assertEquals(5, columns.size)
        assertEquals("2026-12-16", columns[0]?.date)
        assertEquals("2026-12-17", columns[1]?.date)
        assertEquals("2026-12-18", columns[2]?.date)
        assertEquals("2026-12-19", columns[3]?.date)
        assertNull(columns[4])
    }

    @Test
    fun dropsEntriesFromThreeDaysAgoAndFillsPlaceholders() {
        val stale = listOf(
            day("2026-12-12"),
            day("2026-12-13"),
            day("2026-12-14"),
            day("2026-12-16"),
            day("2026-12-17"),
            day("2026-12-18"),
        )
        val columns = WeatherDailyFilter.columns(stale, LocalDate.of(2026, 12, 16))
        assertEquals(
            listOf("2026-12-16", "2026-12-17", "2026-12-18", null, null),
            columns.map { it?.date },
        )
    }

    @Test
    fun timeZoneEdgeAtMidnightUsesLocalDate() {
        val instant = Instant.parse("2026-12-15T23:30:00Z")
        val berlin = ZoneId.of("Europe/Berlin")
        val losAngeles = ZoneId.of("America/Los_Angeles")
        val berlinMillis = instant.toEpochMilli()

        // 23:30 UTC is already 00:30 on 16 Dec in Berlin, but still 15 Dec in Los Angeles.
        assertEquals(LocalDate.of(2026, 12, 16), WeatherDailyFilter.localDate(berlinMillis, berlin))
        assertEquals(LocalDate.of(2026, 12, 15), WeatherDailyFilter.localDate(berlinMillis, losAngeles))

        val berlinColumns = WeatherDailyFilter.columns(fiveDays, WeatherDailyFilter.localDate(berlinMillis, berlin))
        assertEquals("2026-12-16", berlinColumns[0]?.date)
        val laColumns = WeatherDailyFilter.columns(fiveDays, WeatherDailyFilter.localDate(berlinMillis, losAngeles))
        assertEquals("2026-12-15", laColumns[0]?.date)
    }

    @Test
    fun fewerThanFiveRemainingRendersRemainingAndPlaceholders() {
        val onlyTwoFuture = listOf(
            day("2026-12-14"),
            day("2026-12-15"),
            day("2026-12-16"),
            day("2026-12-17"),
        )
        val columns = WeatherDailyFilter.columns(onlyTwoFuture, LocalDate.of(2026, 12, 16))
        assertEquals(5, columns.size)
        assertEquals("2026-12-16", columns[0]?.date)
        assertEquals("2026-12-17", columns[1]?.date)
        assertNull(columns[2])
        assertNull(columns[3])
        assertNull(columns[4])

        val allPast = listOf(day("2026-12-10"), day("2026-12-11"))
        val placeholders = WeatherDailyFilter.columns(allPast, LocalDate.of(2026, 12, 16))
        assertEquals(5, placeholders.size)
        assertEquals(List(5) { null }, placeholders)
    }

    @Test
    fun keepsOnlyFirstFiveFutureEntriesWhenMoreThanFiveExist() {
        val sevenDays = fiveDays + listOf(day("2026-12-20"), day("2026-12-21"))
        val columns = WeatherDailyFilter.columns(sevenDays, LocalDate.of(2026, 12, 16))
        assertEquals(
            listOf("2026-12-16", "2026-12-17", "2026-12-18", "2026-12-19", "2026-12-20"),
            columns.map { it?.date },
        )
    }
}

class BitweatherSwapStateMachineTest {
    private fun availability(
        setting: Boolean = true,
        installed: Boolean = true,
        permission: Boolean = true,
        snapshot: Boolean = true,
        font: Boolean = true,
    ) = BitweatherAvailability(setting, installed, permission, snapshot, font)

    @Test
    fun noPermissionStaysOnOriginalThenGrantSwapsToBitweather() {
        val machine = BitweatherSwapStateMachine(availability(permission = false))
        assertEquals(SmartspaceContent.ORIGINAL, machine.content)
        assertEquals(SmartspaceContent.BITWEATHER, machine.setPermissionGranted(true))
    }

    @Test
    fun emptySnapshotStaysOriginalUntilDataArrives() {
        val machine = BitweatherSwapStateMachine(availability(snapshot = false))
        assertEquals(SmartspaceContent.ORIGINAL, machine.content)
        assertEquals(SmartspaceContent.BITWEATHER, machine.setSnapshotPresent(true))
        assertEquals(SmartspaceContent.ORIGINAL, machine.setSnapshotPresent(false))
    }

    @Test
    fun revokeFallsBackToOriginalEvenWithCachedSnapshot() {
        val machine = BitweatherSwapStateMachine(availability())
        assertEquals(SmartspaceContent.BITWEATHER, machine.content)
        assertEquals(SmartspaceContent.ORIGINAL, machine.setPermissionGranted(false))
        assertEquals(false, machine.conditions.permissionGranted)
        assertEquals(false, machine.conditions.snapshotPresent)
        assertEquals(SmartspaceContent.BITWEATHER, machine.evaluate(availability()))
    }

    @Test
    fun uninstallFallsBackToOriginalAndDoesNotSurviveReinstallWithoutData() {
        val machine = BitweatherSwapStateMachine(availability())
        assertEquals(SmartspaceContent.BITWEATHER, machine.content)
        assertEquals(SmartspaceContent.ORIGINAL, machine.onPackageRemoved())
        assertEquals(false, machine.conditions.installed)
        assertEquals(false, machine.conditions.permissionGranted)
        assertEquals(false, machine.conditions.snapshotPresent)
        assertEquals(SmartspaceContent.ORIGINAL, machine.onPackageInstalled())
        assertEquals(SmartspaceContent.BITWEATHER, machine.evaluate(availability()))
    }

    @Test
    fun settingOffFallsBackToOriginalAndFreshEvaluationTransitionsAllStates() {
        val machine = BitweatherSwapStateMachine()
        assertEquals(SmartspaceContent.ORIGINAL, machine.content)
        assertEquals(SmartspaceContent.BITWEATHER, machine.evaluate(availability()))
        assertEquals(SmartspaceContent.ORIGINAL, machine.setSettingEnabled(false))
        assertEquals(SmartspaceContent.BITWEATHER, machine.setSettingEnabled(true))
        assertEquals(SmartspaceContent.ORIGINAL, machine.evaluate(availability(snapshot = false)))
        assertEquals(SmartspaceContent.ORIGINAL, machine.evaluate(availability(permission = false)))
        assertEquals(SmartspaceContent.ORIGINAL, machine.evaluate(availability(installed = false)))
        assertEquals(SmartspaceContent.ORIGINAL, machine.evaluate(availability(font = false)))
        assertEquals(SmartspaceContent.BITWEATHER, machine.evaluate(availability()))
    }
}

class WeatherRowMigrationIdempotenceTest {
    @Test
    fun secondMigrationForSamePageMovesNothingAndKeepsItems() {
        val items = listOf(
            GridItem(1, 0, 0, 1, 1, 1),
            GridItem(51, 0, 1, 1, 1, 1),
            GridItem(2, 0, 0, 2, 1, 1),
        )
        val first = WeatherRowMigration.plan(
            columns = 4,
            rows = 5,
            firstScreenId = 0,
            orderedScreenIds = listOf(0),
            items = items,
            firstNewScreenId = 3,
        )
        assertEquals(setOf(1, 51), first.moves.map { it.id }.toSet())

        val moved = items.map { item ->
            val move = first.moves.firstOrNull { it.id == item.id }
            if (move == null) item else item.copy(
                screenId = move.screenId,
                cellX = move.cellX,
                cellY = move.cellY,
            )
        }
        val second = WeatherRowMigration.plan(
            columns = 4,
            rows = 5,
            firstScreenId = 0,
            orderedScreenIds = listOf(0),
            items = moved,
            firstNewScreenId = 3,
        )
        assertEquals(emptyList(), second.moves)
        assertEquals(emptyList(), second.newScreenIds)
    }
}
