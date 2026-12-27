package app.upbox.recents

import app.upbox.recents.model.RecentsOverlayActivationPolicy
import app.upbox.recents.model.RecentsPresentation
import app.upbox.recents.model.RecentsViewMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsOverlayActivationPolicyTest {

    @Test
    fun `overlay only appears for its own layouts once Overview is nearly settled`() {
        for (presentation in RecentsPresentation.entries) {
            val drawsOverlay = presentation != RecentsPresentation.CARDS
            for (progress in listOf(Float.NaN, 0f, 0.002f, 0.84f)) {
                assertFalse(
                    RecentsOverlayActivationPolicy.shouldShowOverlay(progress, presentation),
                    "$presentation at $progress",
                )
            }
            for (progress in listOf(0.85f, 0.999f, 1f, 1.5f)) {
                assertEquals(
                    drawsOverlay,
                    RecentsOverlayActivationPolicy.shouldShowOverlay(progress, presentation),
                    "$presentation at $progress",
                )
            }
        }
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
