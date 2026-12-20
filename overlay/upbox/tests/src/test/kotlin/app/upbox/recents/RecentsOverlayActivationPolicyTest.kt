package app.upbox.recents

import app.upbox.recents.model.RecentsOverlayActivationPolicy
import app.upbox.recents.model.RecentsViewMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsOverlayActivationPolicyTest {

    @Test
    fun `persisted default sort alone never activates the overlay`() {
        assertFalse(
            RecentsOverlayActivationPolicy.isOverlayActive(
                viewMode = RecentsViewMode.STANDARD,
                query = "",
                sessionSortToggled = false,
            ),
        )
        assertFalse(
            RecentsOverlayActivationPolicy.isOverlayActive(
                viewMode = RecentsViewMode.CAROUSEL,
                query = "   ",
                sessionSortToggled = false,
            ),
        )
        for (mode in listOf(
            RecentsViewMode.VERTICAL_STACK,
            RecentsViewMode.MINI_GRID,
        )) {
            assertTrue(
                RecentsOverlayActivationPolicy.isOverlayActive(
                    viewMode = mode,
                    query = "",
                    sessionSortToggled = false,
                ),
            )
        }
    }

    @Test
    fun `non-blank query or explicit session sort toggle activates horizontal overlay`() {
        assertTrue(
            RecentsOverlayActivationPolicy.isOverlayActive(
                viewMode = RecentsViewMode.STANDARD,
                query = "camera",
                sessionSortToggled = false,
            ),
        )
        assertTrue(
            RecentsOverlayActivationPolicy.isOverlayActive(
                viewMode = RecentsViewMode.CARD_FAN,
                query = "",
                sessionSortToggled = true,
            ),
        )
        assertTrue(
            RecentsOverlayActivationPolicy.isOverlayActive(
                viewMode = RecentsViewMode.COMPACT_STACK,
                query = "  maps ",
                sessionSortToggled = true,
            ),
        )
    }

    @Test
    fun `overlay only appears once Overview is nearly settled`() {
        assertFalse(
            RecentsOverlayActivationPolicy.shouldShowOverlay(
                progress = 0.002f,
                viewMode = RecentsViewMode.VERTICAL_STACK,
                query = "",
                sessionSortToggled = false,
            ),
        )
        assertFalse(
            RecentsOverlayActivationPolicy.shouldShowOverlay(
                progress = 0.84f,
                viewMode = RecentsViewMode.MINI_GRID,
                query = "phone",
                sessionSortToggled = true,
            ),
        )
        assertTrue(
            RecentsOverlayActivationPolicy.shouldShowOverlay(
                progress = 0.85f,
                viewMode = RecentsViewMode.MINI_GRID,
                query = "",
                sessionSortToggled = false,
            ),
        )
        assertTrue(
            RecentsOverlayActivationPolicy.shouldShowOverlay(
                progress = 1f,
                viewMode = RecentsViewMode.STANDARD,
                query = "phone",
                sessionSortToggled = false,
            ),
        )
    }

    @Test
    fun `crossfade alpha is zero below threshold and smooth to one`() {
        assertEquals(0f, RecentsOverlayActivationPolicy.crossfadeAlpha(0f))
        assertEquals(0f, RecentsOverlayActivationPolicy.crossfadeAlpha(0.001f))
        assertEquals(0f, RecentsOverlayActivationPolicy.crossfadeAlpha(0.85f))
        val middle = RecentsOverlayActivationPolicy.crossfadeAlpha(0.925f)
        assertTrue(middle > 0f && middle < 1f)
        assertEquals(0.5f, middle, 0.0001f)
        assertEquals(1f, RecentsOverlayActivationPolicy.crossfadeAlpha(1f))
        assertEquals(1f, RecentsOverlayActivationPolicy.crossfadeAlpha(2f))
        assertEquals(0f, RecentsOverlayActivationPolicy.crossfadeAlpha(Float.NaN))
    }

    @Test
    fun `stock cards are never hidden mid-swipe`() {
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(0.001f))
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(0.002f))
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(0.5f))
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(0.85f))
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(0.99f))
        assertTrue(RecentsOverlayActivationPolicy.shouldHideStockCards(1f))
        assertTrue(RecentsOverlayActivationPolicy.shouldHideStockCards(1.5f))
        assertFalse(RecentsOverlayActivationPolicy.shouldHideStockCards(Float.NaN))
    }

    @Test
    fun `static snapshot is required for every non-standard style`() {
        assertFalse(
            RecentsOverlayActivationPolicy.requiresStaticSnapshot(RecentsViewMode.STANDARD),
        )
        for (mode in RecentsViewMode.entries.filter { it != RecentsViewMode.STANDARD }) {
            assertTrue(
                RecentsOverlayActivationPolicy.requiresStaticSnapshot(mode),
                "expected snapshot request for $mode",
            )
        }
    }
}
