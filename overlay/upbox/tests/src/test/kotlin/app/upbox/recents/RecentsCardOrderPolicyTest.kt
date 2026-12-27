package app.upbox.recents

import app.upbox.recents.model.RecentsCardOrderPolicy
import app.upbox.recents.model.RecentsQueryItem
import app.upbox.recents.model.RecentsSortOrder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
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
            listOf("browser", "Camera", "Clock", "Maps", "Signal", "Zebra"),
            shown(row, RecentsSortOrder.ALPHA_ASC),
        )
        assertEquals(
            listOf("Signal", "Clock", "Maps", "Camera", "browser", "Zebra"),
            shown(row, RecentsSortOrder.LOCKED_FIRST),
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
        assertEquals(listOf(1, 2, 0), RecentsCardOrderPolicy.arrange(twins, RecentsSortOrder.ALPHA_ASC))
    }

    @Test
    fun `a card without a rank counts as the newest`() {
        val started = app("Zed", 0).copy(taskId = 7, recencyRank = RecentsCardOrderPolicy.NEWEST_RANK)
        assertEquals("Zed", shown(row + started, RecentsSortOrder.RECENT).first())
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
