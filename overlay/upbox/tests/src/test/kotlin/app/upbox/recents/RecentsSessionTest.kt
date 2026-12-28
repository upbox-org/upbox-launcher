package app.upbox.recents

import app.upbox.recents.model.RecentsCardPhase
import app.upbox.recents.model.RecentsPresentation
import app.upbox.recents.model.RecentsSession
import app.upbox.recents.model.RecentsSortOrder
import app.upbox.recents.model.RecentsViewConfig
import app.upbox.recents.model.RecentsViewMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RecentsSessionTest {
    private val queries = listOf("", "   ", "maps", " maps ")
    private val chosenOrders = listOf(null) + RecentsSortOrder.entries

    /** Every layout, default order, picked order, search text and card phase. */
    private fun forEverySession(check: (RecentsSession) -> Unit) {
        for (mode in RecentsViewMode.entries) {
            for (default in RecentsSortOrder.entries) {
                for (chosen in chosenOrders) {
                    for (query in queries) {
                        for (phase in RecentsCardPhase.entries) {
                            check(RecentsSession(mode, default, chosen, query, phase))
                        }
                    }
                }
            }
        }
    }

    private fun expectedPresentation(mode: RecentsViewMode, query: String): RecentsPresentation =
        when (mode) {
            RecentsViewMode.VERTICAL_STACK -> RecentsPresentation.VERTICAL_STACK
            RecentsViewMode.MINI_GRID -> RecentsPresentation.MINI_GRID
            RecentsViewMode.STANDARD,
            RecentsViewMode.CAROUSEL,
            RecentsViewMode.CARD_FAN,
            RecentsViewMode.COMPACT_STACK,
            -> if (query.isBlank()) RecentsPresentation.CARDS else RecentsPresentation.MINI_GRID
        }

    @Test
    fun `only the layout and a search decide what is drawn`() = forEverySession { session ->
        assertEquals(
            expectedPresentation(session.viewMode, session.query),
            session.presentation,
            "$session",
        )
    }

    @Test
    fun `only the stock row shows the running app live, again after a search`() =
        forEverySession { session ->
            val standard = session.viewMode == RecentsViewMode.STANDARD
            assertEquals(standard && session.query.isBlank(), session.showsLiveApp, "$session")
            assertEquals(false, session.withQuery("maps").showsLiveApp)
            assertEquals(standard, session.withQuery("maps").withQuery("").showsLiveApp)
            for (order in RecentsSortOrder.entries) {
                assertEquals(session.showsLiveApp, session.withOrder(order).showsLiveApp)
            }
        }

    @Test
    fun `picking an order never changes the layout`() = forEverySession { session ->
        for (order in RecentsSortOrder.entries) {
            val sorted = session.withOrder(order)
            assertEquals(session.presentation, sorted.presentation, "$session -> $order")
            assertEquals(session.viewMode, sorted.viewMode)
            assertEquals(session.query, sorted.query)
            assertEquals(order, sorted.shownOrder)
            assertEquals(order, sorted.cardOrder)
        }
    }

    @Test
    fun `the vertical stack only appears when it is the chosen layout`() = forEverySession { session ->
        assertEquals(
            session.viewMode == RecentsViewMode.VERTICAL_STACK,
            session.presentation == RecentsPresentation.VERTICAL_STACK,
            "$session",
        )
    }

    @Test
    fun `changing the layout keeps the order and the search`() = forEverySession { session ->
        // The settings and the Grid chip are out of reach during a swipe.
        if (session.phase == RecentsCardPhase.SWIPING) return@forEverySession
        for (mode in RecentsViewMode.entries) {
            val changed = session.withConfig(
                RecentsViewConfig(
                    viewMode = mode,
                    showSearchAndSort = true,
                    defaultSortOrder = session.defaultOrder,
                ),
            )
            assertEquals(session.shownOrder, changed.shownOrder, "$session -> $mode")
            assertEquals(session.cardOrder, changed.cardOrder)
            assertEquals(session.query, changed.query)
            assertEquals(expectedPresentation(mode, session.query), changed.presentation)
        }
    }

    @Test
    fun `clearing the search returns to the chosen layout and keeps the order`() =
        forEverySession { session ->
            val searching = session.withQuery("maps")
            val cleared = searching.withQuery("")
            assertEquals(expectedPresentation(session.viewMode, "maps"), searching.presentation)
            assertEquals(expectedPresentation(session.viewMode, ""), cleared.presentation)
            assertEquals(session.shownOrder, searching.shownOrder)
            assertEquals(session.shownOrder, cleared.shownOrder)
            assertEquals(session.copy(query = ""), cleared)
        }

    @Test
    fun `closing Recents forgets the picked order and the search`() = forEverySession { session ->
        val closed = session.closed()
        assertNull(closed.chosenOrder)
        assertEquals("", closed.query)
        assertEquals(RecentsCardPhase.CLOSED, closed.phase)
        assertEquals(session.viewMode, closed.viewMode)
        assertEquals(session.defaultOrder, closed.defaultOrder)
        assertEquals(session.defaultOrder, closed.shownOrder)
        assertEquals(RecentsSortOrder.RECENT, closed.cardOrder)
        assertEquals(expectedPresentation(session.viewMode, ""), closed.presentation)
    }

    @Test
    fun `cards keep the recency order until Recents is the target`() = forEverySession { session ->
        val expected = when (session.phase) {
            RecentsCardPhase.CLOSED, RecentsCardPhase.SWIPING -> RecentsSortOrder.RECENT
            RecentsCardPhase.OPEN -> session.chosenOrder ?: session.defaultOrder
            RecentsCardPhase.OPEN_AS_SEEN -> session.chosenOrder ?: RecentsSortOrder.RECENT
        }
        assertEquals(expected, session.cardOrder, "$session")
    }

    @Test
    fun `the chip names the order of the cards once Recents is open`() = forEverySession { session ->
        val open = session.opened()
        assertEquals(open.cardOrder, open.shownOrder, "$session")
    }

    @Test
    fun `a new swipe starts in recency order without leftovers`() = forEverySession { session ->
        if (session.phase == RecentsCardPhase.SWIPING) {
            assertEquals(session, session.swiping())
            return@forEverySession
        }
        val swiping = session.swiping()
        assertEquals(session.closed().copy(phase = RecentsCardPhase.SWIPING), swiping, "$session")
        assertEquals(RecentsSortOrder.RECENT, swiping.cardOrder)
    }

    @Test
    fun `the default order applies to every layout when no neighbour was visible`() {
        for (mode in RecentsViewMode.entries) {
            for (default in RecentsSortOrder.entries) {
                val closed = RecentsSession(viewMode = mode, defaultOrder = default)
                for (open in listOf(closed.opened(), closed.swiping().opened())) {
                    assertEquals(default, open.shownOrder, "$mode $default")
                    assertEquals(default, open.cardOrder, "$mode $default")
                    assertEquals(expectedPresentation(mode, ""), open.presentation)
                }
            }
        }
    }

    @Test
    fun `horizontal cards that were already visible keep the recency order`() {
        for (mode in RecentsViewMode.entries) {
            for (default in RecentsSortOrder.entries) {
                val open = RecentsSession(viewMode = mode, defaultOrder = default)
                    .swiping()
                    .opened(neighboursSeen = true)
                val expected = if (mode.isHorizontalStyle) RecentsSortOrder.RECENT else default
                assertEquals(expected, open.shownOrder, "$mode $default")
                assertEquals(expected, open.cardOrder, "$mode $default")
                // The menu still sorts, and going back to Recent is the normal state again.
                assertEquals(RecentsSortOrder.ALPHA_ASC, open.withOrder(RecentsSortOrder.ALPHA_ASC).cardOrder)
                assertEquals(RecentsSortOrder.RECENT, open.withOrder(RecentsSortOrder.RECENT).cardOrder)
            }
        }
    }

    @Test
    fun `cards of a swipe are named by the order they are visible in`() = forEverySession { session ->
        val swiping = session.swiping()
        if (swiping.chosenOrder != null) return@forEverySession
        val expected =
            if (session.viewMode.isHorizontalStyle) RecentsSortOrder.RECENT else session.defaultOrder
        assertEquals(expected, swiping.shownOrder, "$session")
        // Nothing on screen changes when the swipe ends in Recents after all.
        assertEquals(expected, swiping.opened(neighboursSeen = true).shownOrder, "$session")
    }

    @Test
    fun `a quick switch from Home walks through the cards by recency`() {
        for (mode in RecentsViewMode.entries) {
            for (default in RecentsSortOrder.entries) {
                val closed = RecentsSession(viewMode = mode, defaultOrder = default)
                val switching = closed.visible(quickSwitching = true)
                assertEquals(RecentsSortOrder.RECENT, switching.cardOrder, "$mode $default")
                assertEquals(switching, switching.visible(quickSwitching = true))
                // The same swipe can stop in Recents. Its cards do not jump then.
                val open = switching.visible(quickSwitching = false)
                assertEquals(switching.shownOrder, open.shownOrder, "$mode $default")
                assertEquals(open.shownOrder, open.cardOrder, "$mode $default")
            }
        }
    }

    @Test
    fun `opening from Home applies the default order at once`() {
        for (mode in RecentsViewMode.entries) {
            for (default in RecentsSortOrder.entries) {
                val open = RecentsSession(viewMode = mode, defaultOrder = default)
                    .visible(quickSwitching = false)
                assertEquals(RecentsCardPhase.OPEN, open.phase, "$mode $default")
                assertEquals(default, open.cardOrder, "$mode $default")
            }
        }
    }

    @Test
    fun `an open visit does not follow later launcher states`() = forEverySession { session ->
        val open = session.opened()
        assertEquals(open, open.visible(quickSwitching = true))
        assertEquals(open, open.visible(quickSwitching = false))
    }

    @Test
    fun `opening twice does not change the phase again`() = forEverySession { session ->
        val open = session.opened()
        assertEquals(open, open.opened())
        assertEquals(open, open.opened(neighboursSeen = true))
        val seen = session.swiping().opened(neighboursSeen = true)
        assertEquals(seen, seen.opened())
    }

    @Test
    fun `hiding the search bar drops the search but not the order`() = forEverySession { session ->
        val hidden = session.withConfig(
            RecentsViewConfig(
                viewMode = session.viewMode,
                showSearchAndSort = false,
                defaultSortOrder = session.defaultOrder,
            ),
        )
        assertEquals("", hidden.query, "$session")
        assertEquals(session.shownOrder, hidden.shownOrder)
    }

    @Test
    fun `defaults show the stock cards in recency order`() {
        val session = RecentsSession()
        assertEquals(RecentsPresentation.CARDS, session.opened().presentation)
        assertEquals(RecentsSortOrder.RECENT, session.opened().cardOrder)
        assertEquals(RecentsSortOrder.RECENT, session.opened().shownOrder)
    }
}
