package app.upbox.weather

import app.upbox.weather.model.GridItem
import app.upbox.weather.model.TextMeasurement
import app.upbox.weather.model.WeatherRowMigration
import app.upbox.weather.model.WeatherSnapshotParser
import app.upbox.weather.model.WeatherTextSizing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeatherSnapshotParserTest {
    private val validJson = """
        {"version":1,"place":"Berlin","updatedAt":"2026-12-15T11:00:00Z","stale":false,
         "source":"open-meteo","unit":"C","current":{"temp":4,"condition":"CLOUDY","isDay":false},
         "daily":[
           {"date":"2026-12-15","max":6,"min":-1,"condition":"CLEAR"},
           {"date":"2026-12-16","max":5,"min":-2,"condition":"RAIN"},
           {"date":"2026-12-17","max":4,"min":-3,"condition":"SNOW"},
           {"date":"2026-12-18","max":3,"min":-4,"condition":"FOG"},
           {"date":"2026-12-19","max":2,"min":-5,"condition":"WIND"}
         ],"font":{"nativePx":8}}
    """.trimIndent()

    @Test
    fun parsesValidContractV1Snapshot() {
        val snapshot = assertNotNull(WeatherSnapshotParser.parse(validJson))
        assertEquals(1, snapshot.version)
        assertEquals("Berlin", snapshot.place)
        assertEquals(false, snapshot.stale)
        assertEquals("open-meteo", snapshot.source)
        assertEquals("C", snapshot.unit)
        assertEquals(4, snapshot.current.temp)
        assertEquals("CLOUDY", snapshot.current.condition)
        assertFalse(snapshot.current.isDay)
        assertEquals(5, snapshot.daily.size)
        assertEquals(-1, snapshot.daily[0].min)
        assertEquals("RAIN", snapshot.daily[1].condition)
        assertEquals(8, snapshot.font.nativePx)
    }

    @Test
    fun parsesStaleFahrenheitSnapshotWithBreezySource() {
        val json = validJson
            .replace("\"stale\":false", "\"stale\":true")
            .replace("\"unit\":\"C\"", "\"unit\":\"F\"")
            .replace("\"source\":\"open-meteo\"", "\"source\":\"breezy\"")
            .replace("\"temp\":4", "\"temp\":39")
        val snapshot = assertNotNull(WeatherSnapshotParser.parse(json))
        assertTrue(snapshot.stale)
        assertEquals("F", snapshot.unit)
        assertEquals("breezy", snapshot.source)
        assertEquals(39, snapshot.current.temp)
    }

    @Test
    fun rejectsEmptyMalformedAndIncompleteSnapshots() {
        assertNull(WeatherSnapshotParser.parse(null))
        assertNull(WeatherSnapshotParser.parse(""))
        assertNull(WeatherSnapshotParser.parse("  "))
        assertNull(WeatherSnapshotParser.parse("{}"))
        assertNull(WeatherSnapshotParser.parse("not json"))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"version\":1", "\"version\":2")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"place\":\"Berlin\"", "\"place\":\"\"")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"nativePx\":8", "\"nativePx\":0")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"unit\":\"C\"", "\"unit\":\"K\"")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"source\":\"open-meteo\"", "\"source\":\"other\"")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"condition\":\"CLOUDY\"", "\"condition\":\"TORNADO\"")))
        assertNull(WeatherSnapshotParser.parse(validJson.replace("\"stale\":false", "\"stale\":\"false\"")))
    }

    @Test
    fun rejectsSnapshotWithFewerThanFiveDailyEntries() {
        val fourDays = """
            {"version":1,"place":"Berlin","updatedAt":"2026-12-15T11:00:00Z","stale":false,
             "source":"breezy","unit":"C","current":{"temp":1,"condition":"CLOUDY","isDay":true},
             "daily":[
               {"date":"2026-12-15","max":2,"min":1,"condition":"CLEAR"},
               {"date":"2026-12-16","max":2,"min":1,"condition":"CLEAR"},
               {"date":"2026-12-17","max":2,"min":1,"condition":"CLEAR"},
               {"date":"2026-12-18","max":2,"min":1,"condition":"CLEAR"}
             ],"font":{"nativePx":8}}
        """.trimIndent()
        assertNull(WeatherSnapshotParser.parse(fourDays))
    }
}

class WeatherTextSizingTest {
    @Test
    fun choosesLargestIntegerMultipleThatFitsWidth() {
        // Width grows linearly from 30px at nativePx=8.
        val size = WeatherTextSizing.chooseTextSizePx(
            nativePx = 8,
            preferredMultiple = 4,
            minMultiple = 1,
            maxWidthPx = 100,
            maxHeightPx = 0,
        ) { px -> TextMeasurement(widthPx = 30f * (px / 8f), heightPx = 10f * (px / 8f)) }
        assertEquals(24, size)
        assertEquals(0, size % 8)
    }

    @Test
    fun choosesMultipleThatFitsHeightToo() {
        val size = WeatherTextSizing.chooseTextSizePx(
            nativePx = 8,
            preferredMultiple = 6,
            minMultiple = 1,
            maxWidthPx = 1000,
            maxHeightPx = 50,
        ) { px -> TextMeasurement(widthPx = px.toFloat(), heightPx = px * 1.2f) }
        // 6x=48 -> 57.6 high too tall; 5x=40 -> 48 fits.
        assertEquals(40, size)
        assertEquals(0, size % 8)
    }

    @Test
    fun fallsBackToMinimumMultipleButNeverFractional() {
        val size = WeatherTextSizing.chooseTextSizePx(
            nativePx = 8,
            preferredMultiple = 5,
            minMultiple = 2,
            maxWidthPx = 1,
            maxHeightPx = 1,
        ) { px -> TextMeasurement(widthPx = px.toFloat() * 2f, heightPx = px.toFloat() * 2f) }
        assertEquals(16, size)
        assertEquals(0, size % 8)
    }

    @Test
    fun iconScaleUsesIntegerNearestNeighbourFactor() {
        assertEquals(1, WeatherTextSizing.iconScale(16, 16, 15, 100))
        assertEquals(3, WeatherTextSizing.iconScale(16, 16, 50, 100))
        assertEquals(4, WeatherTextSizing.iconScale(16, 16, 100, 70))
        assertEquals(1, WeatherTextSizing.iconScale(0, 16, 100, 100))
        assertEquals(5, WeatherTextSizing.iconScale(16, 16, 1000, 1000, maxScale = 5))
    }
}

class WeatherRowMigrationTest {
    private fun item(
        id: Int,
        y: Int,
        x: Int = 0,
        screen: Int = 0,
        spanX: Int = 1,
        spanY: Int = 1,
    ) = GridItem(id, screen, x, y, spanX, spanY)

    private fun assertNoOverlap(plan: List<app.upbox.weather.model.GridMove>, items: List<GridItem>, columns: Int, rows: Int) {
        val grid = HashMap<Pair<Int, Int>, Int>()
        val movesById = plan.associateBy { it.id }
        for (item in items) {
            val pos = movesById[item.id]
            val screen = pos?.screenId ?: item.screenId
            val x = pos?.cellX ?: item.cellX
            val y = pos?.cellY ?: item.cellY
            for (dx in 0 until item.spanX) {
                for (dy in 0 until item.spanY) {
                    val cellX = x + dx
                    val cellY = y + dy
                    assertTrue(cellX in 0 until columns && cellY in 0 until rows, "out of bounds $cellX,$cellY")
                    val key = screen to (cellY * columns + cellX)
                    assertNull(grid[key], "overlap at $key between ${grid[key]} and ${item.id}")
                    grid[key] = item.id
                }
            }
        }
    }

    @Test
    fun movesSecondRowItemWithinFirstPageBelowReservedRows() {
        val items = listOf(item(1, y = 1, x = 2), item(2, y = 2, x = 0))
        val plan = WeatherRowMigration.plan(
            columns = 4,
            rows = 5,
            firstScreenId = 0,
            orderedScreenIds = listOf(0, 3),
            items = items,
            firstNewScreenId = 10,
        )
        assertEquals(listOf(1), plan.moves.map { it.id })
        val move = plan.moves.single()
        assertEquals(0, move.screenId)
        // Rows 2..4 below the reserved area are scanned left-to-right; (0,2) is occupied by item 2.
        assertEquals(1, move.cellX)
        assertEquals(2, move.cellY)
        assertTrue(plan.newScreenIds.isEmpty())
        assertNoOverlap(plan.moves, items, 4, 5)
    }

    @Test
    fun keepsRowsBelowTheReservedAreaUntouched() {
        val items = listOf(item(1, y = 2, x = 1), item(2, y = 3, x = 3))
        val plan = WeatherRowMigration.plan(
            columns = 4,
            rows = 5,
            firstScreenId = 0,
            orderedScreenIds = listOf(0),
            items = items,
        )
        assertTrue(plan.moves.isEmpty())
    }

    @Test
    fun movesToNextPageWhenFirstPageHasNoRoom() {
        val items = ArrayList<GridItem>()
        items.add(item(1, y = 1, x = 0)) // occupies reserved row on first page
        // Fill all rows below the reserved area on a 3x4 grid (rows 2 and 3).
        var id = 10
        for (x in 0 until 3) {
            items.add(item(id++, y = 2, x = x))
            items.add(item(id++, y = 3, x = x))
        }
        // Page 3 has one existing item leaving (1,0) free for the moved item.
        items.add(item(50, y = 0, x = 0, screen = 3, spanX = 2))
        val plan = WeatherRowMigration.plan(
            columns = 3,
            rows = 4,
            firstScreenId = 0,
            orderedScreenIds = listOf(0, 3),
            items = items,
            firstNewScreenId = 10,
        )
        val move = plan.moves.single { it.id == 1 }
        assertEquals(3, move.screenId)
        assertEquals(2, move.cellX)
        assertEquals(0, move.cellY)
        assertTrue(plan.newScreenIds.isEmpty())
        assertNoOverlap(plan.moves, items, 3, 4)
    }

    @Test
    fun createsNewPageWhenAllExistingPagesAreFull() {
        val items = ArrayList<GridItem>()
        items.add(item(1, y = 1, x = 0, spanX = 1, spanY = 1))
        var id = 10
        for (y in 2 until 4) {
            for (x in 0 until 3) items.add(item(id++, y = y, x = x))
        }
        // Second page completely full.
        for (y in 0 until 4) {
            for (x in 0 until 3) items.add(item(id++, y = y, x = x, screen = 5))
        }
        val plan = WeatherRowMigration.plan(
            columns = 3,
            rows = 4,
            firstScreenId = 0,
            orderedScreenIds = listOf(0, 5),
            items = items,
            firstNewScreenId = 6,
        )
        val move = plan.moves.single { it.id == 1 }
        assertEquals(listOf(6), plan.newScreenIds)
        assertEquals(6, move.screenId)
        assertEquals(0, move.cellX)
        assertEquals(0, move.cellY)
        assertNoOverlap(plan.moves, items, 3, 4)
    }

    @Test
    fun preservesSpansOfWidgetsAndNeverDropsMultipleMovedItems() {
        val items = listOf(
            item(1, y = 1, x = 0, spanX = 4, spanY = 4), // 4x4 widget cannot fit below 2 reserved rows on a 5-row page
            item(2, y = 1, x = 1, spanX = 1, spanY = 1),
            item(3, y = 2, x = 0, spanX = 2, spanY = 1),
        )
        val plan = WeatherRowMigration.plan(
            columns = 4,
            rows = 5,
            firstScreenId = 0,
            orderedScreenIds = listOf(0),
            items = items,
            firstNewScreenId = 1,
        )
        assertEquals(setOf(1, 2), plan.moves.map { it.id }.toSet())
        assertEquals(2, plan.moves.size)
        val widgetMove = plan.moves.single { it.id == 1 }
        // 4x2 widget does not fit below the reserved rows on a 4x5 first page, so it moves to a new page.
        assertEquals(1, widgetMove.screenId)
        assertEquals(0, widgetMove.cellX)
        assertEquals(0, widgetMove.cellY)
        val iconMove = plan.moves.single { it.id == 2 }
        assertEquals(0, iconMove.screenId)
        assertEquals(2, iconMove.cellY)
        assertEquals(2, iconMove.cellX)
        assertNoOverlap(plan.moves, items, 4, 5)
    }
}
