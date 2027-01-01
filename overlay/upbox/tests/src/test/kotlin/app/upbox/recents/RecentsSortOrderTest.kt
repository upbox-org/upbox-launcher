package app.upbox.recents

import app.upbox.recents.model.RecentsSortKey
import app.upbox.recents.model.RecentsSortOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class RecentsSortOrderTest {
    @Test
    fun `stored values keep their meaning`() {
        val stored = mapOf(
            "recent" to RecentsSortOrder.RECENT,
            "oldest_first" to RecentsSortOrder.OLDEST_FIRST,
            "alpha_asc" to RecentsSortOrder.ALPHA_ASC,
            "alpha_desc" to RecentsSortOrder.ALPHA_DESC,
            "locked_first" to RecentsSortOrder.LOCKED_FIRST,
            "locked_last" to RecentsSortOrder.LOCKED_LAST,
        )
        assertEquals(stored, RecentsSortOrder.entries.associateBy { it.storageKey })
        for ((value, order) in stored) assertEquals(order, RecentsSortOrder.fromStorageKey(value))
        for (unknown in listOf(null, "", "RECENT", "size")) {
            assertEquals(RecentsSortOrder.RECENT, RecentsSortOrder.fromStorageKey(unknown))
        }
    }

    @Test
    fun `every key has two directions`() {
        for (order in RecentsSortOrder.entries) {
            assertEquals(order.key, order.reversed.key)
            assertNotEquals(order, order.reversed)
            assertEquals(order, order.reversed.reversed)
        }
        assertEquals(RecentsSortKey.entries.size * 2, RecentsSortOrder.entries.size)
    }

    @Test
    fun `the menu names the current direction and the first one of the others`() {
        val first = listOf(
            RecentsSortOrder.RECENT,
            RecentsSortOrder.ALPHA_ASC,
            RecentsSortOrder.LOCKED_FIRST,
        )
        for (order in first) assertEquals(first, RecentsSortOrder.menuRows(order))
        assertEquals(
            listOf(RecentsSortOrder.OLDEST_FIRST, RecentsSortOrder.ALPHA_ASC, RecentsSortOrder.LOCKED_FIRST),
            RecentsSortOrder.menuRows(RecentsSortOrder.OLDEST_FIRST),
        )
        assertEquals(
            listOf(RecentsSortOrder.RECENT, RecentsSortOrder.ALPHA_DESC, RecentsSortOrder.LOCKED_FIRST),
            RecentsSortOrder.menuRows(RecentsSortOrder.ALPHA_DESC),
        )
        assertEquals(
            listOf(RecentsSortOrder.RECENT, RecentsSortOrder.ALPHA_ASC, RecentsSortOrder.LOCKED_LAST),
            RecentsSortOrder.menuRows(RecentsSortOrder.LOCKED_LAST),
        )
    }
}
