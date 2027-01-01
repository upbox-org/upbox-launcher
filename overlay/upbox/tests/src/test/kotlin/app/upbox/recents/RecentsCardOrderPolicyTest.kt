package app.upbox.recents

import app.upbox.recents.model.RecentsCardOrderPolicy
import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsSortKey
import app.upbox.recents.model.RecentsSortOrder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RecentsCardOrderPolicyTest {
    private fun app(label: String, rank: Int, locked: Boolean = false) = RecentsQueryItem(
        taskId = 100 + rank,
        label = label,
        packageName = "app.${label.lowercase()}",
        isLocked = locked,
        recencyRank = rank,
    )

    /** Names in the order the row would show them, with "-" for tiles that must not move. */
    private fun shown(
        cards: List<RecentsQueryItem?>,
        order: RecentsSortOrder,
        keepNewestFirst: Boolean = false,
    ): List<String> = RecentsCardOrderPolicy.arrange(cards, order, keepNewestFirst)
        .map { cards[it]?.label ?: "-" }

    private val row = listOf(
        app("Maps", 0),
        app("Camera", 1),
        app("Signal", 2, locked = true),
        app("browser", 3),
        app("Clock", 4, locked = true),
        app("Zebra", 5),
    )

    @Test
    fun `every order arranges the cards strictly`() {
        assertEquals(
            listOf("Maps", "Camera", "Signal", "browser", "Clock", "Zebra"),
            shown(row, RecentsSortOrder.RECENT),
        )
        assertEquals(
            listOf("Zebra", "Clock", "browser", "Signal", "Camera", "Maps"),
            shown(row, RecentsSortOrder.OLDEST_FIRST),
        )
        assertEquals(
            listOf("browser", "Camera", "Clock", "Maps", "Signal", "Zebra"),
            shown(row, RecentsSortOrder.ALPHA_ASC),
        )
        assertEquals(
            listOf("Zebra", "Signal", "Maps", "Clock", "Camera", "browser"),
            shown(row, RecentsSortOrder.ALPHA_DESC),
        )
        assertEquals(
            listOf("Signal", "Clock", "Maps", "Camera", "browser", "Zebra"),
            shown(row, RecentsSortOrder.LOCKED_FIRST),
        )
        assertEquals(
            listOf("Maps", "Camera", "browser", "Zebra", "Signal", "Clock"),
            shown(row, RecentsSortOrder.LOCKED_LAST),
        )
    }

    @Test
    fun `other tiles keep their position`() {
        val withTiles = listOf(null) + row.take(3) + null + row.drop(3) + null
        assertEquals(
            listOf("-", "browser", "Camera", "Clock", "-", "Maps", "Signal", "Zebra", "-"),
            shown(withTiles, RecentsSortOrder.ALPHA_ASC),
        )
        for (order in RecentsSortOrder.entries) {
            val arranged = RecentsCardOrderPolicy.arrange(withTiles, order)
            assertEquals(listOf(0, 4, 8), listOf(0, 4, 8).map { arranged[it] }, "$order")
        }
    }

    @Test
    fun `every order can be reached from every other one`() {
        val random = Random(7)
        repeat(50) {
            val shuffled = row.shuffled(random)
            for (order in RecentsSortOrder.entries) {
                val arranged = RecentsCardOrderPolicy.arrange(shuffled, order).map { shuffled[it] }
                assertEquals(shown(row, order), arranged.map { it.label }, "$order")
                assertEquals(
                    arranged.size,
                    RecentsCardOrderPolicy.firstMoved(RecentsCardOrderPolicy.arrange(arranged, order)),
                    "sorting twice must not move a card",
                )
            }
        }
    }

    @Test
    fun `equal names stay in recency order`() {
        val twins = listOf(app("Chat", 2), app("Chat", 0), app("Chat", 1))
        for (order in RecentsSortOrder.entries - RecentsSortOrder.OLDEST_FIRST) {
            assertEquals(listOf(1, 2, 0), RecentsCardOrderPolicy.arrange(twins, order), "$order")
        }
    }

    @Test
    fun `a card without a rank counts as the newest`() {
        val started = app("Zed", 0).copy(taskId = 7, recencyRank = RecentsCardOrderPolicy.NEWEST_RANK)
        assertEquals("Zed", shown(row + started, RecentsSortOrder.RECENT).first())
        assertEquals("Zed", shown(row + started, RecentsSortOrder.OLDEST_FIRST).last())
    }

    @Test
    fun `the large tablet tile stays in front`() {
        for (order in RecentsSortOrder.entries) {
            val names = shown(row.reversed(), order, keepNewestFirst = true)
            assertEquals("Maps", names.first(), "$order")
            assertEquals(shown(row, order) - "Maps", names.drop(1), "$order")
        }
    }

    @Test
    fun `without a running app the row opens at the newest app by recency`() {
        val withTiles = listOf(null) + row + null
        for (order in RecentsSortOrder.entries) {
            for (tablet in listOf(false, true)) {
                val arranged = RecentsCardOrderPolicy.arrange(withTiles, order, tablet)
                val start = RecentsCardOrderPolicy.start(arranged, withTiles, order, tablet)
                val byRecency = order.key == RecentsSortKey.RECENCY
                val expected = if (byRecency || tablet) "Maps" else shown(row, order).first()
                assertEquals(expected, withTiles[start!!]?.label, "$order, tablet $tablet")
            }
            assertNull(RecentsCardOrderPolicy.start(listOf(0), listOf(null), order))
        }
    }

    @Test
    fun `only the cards behind the first change have to move`() {
        val arranged = RecentsCardOrderPolicy.arrange(
            listOf(app("Alpha", 0), app("Beta", 1), app("Delta", 2), app("Camera", 3)),
            RecentsSortOrder.ALPHA_ASC,
        )
        assertEquals(listOf(0, 1, 3, 2), arranged)
        assertEquals(2, RecentsCardOrderPolicy.firstMoved(arranged))
    }

    @Test
    fun `rows without cards are left alone`() {
        for (order in RecentsSortOrder.entries) {
            assertTrue(RecentsCardOrderPolicy.arrange(emptyList(), order).isEmpty())
            assertEquals(listOf(0, 1), RecentsCardOrderPolicy.arrange(listOf(null, null), order, true))
        }
    }
}
