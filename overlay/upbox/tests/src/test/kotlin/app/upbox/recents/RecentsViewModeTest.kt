package app.upbox.recents

import app.upbox.recents.model.RecentsViewMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsViewModeTest {

    @Test
    fun `only standard is not experimental`() {
        assertFalse(RecentsViewMode.STANDARD.isExperimental)
        for (mode in RecentsViewMode.entries) {
            assertEquals(mode != RecentsViewMode.STANDARD, mode.isExperimental, "$mode")
        }
        assertEquals(
            listOf(RecentsViewMode.STANDARD),
            RecentsViewMode.entries.filterNot { it.isExperimental },
        )
        assertTrue(
            RecentsViewMode.CAROUSEL.isExperimental &&
                RecentsViewMode.CARD_FAN.isExperimental &&
                RecentsViewMode.COMPACT_STACK.isExperimental &&
                RecentsViewMode.VERTICAL_STACK.isExperimental &&
                RecentsViewMode.MINI_GRID.isExperimental,
        )
    }
}
