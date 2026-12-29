package app.upbox.style.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FolderBadgeAnimationTest {

    @Test
    fun `badge reveal on close is smooth and holds the full badge for the handoff`() {
        val close = FolderBadgeAnimation.of(isOpening = false)
        assertEquals(0f, close.alphaAt(0f), 0.0001f)
        assertEquals(FolderBadgeAnimation.BADGE_HIDDEN_SCALE, close.scaleAt(0f), 0.0001f)
        assertEquals(0f, close.alphaAt(FolderBadgeAnimation.BADGE_REVEAL_START_FRACTION), 0.0001f)
        assertEquals(1f, close.alphaAt(FolderBadgeAnimation.BADGE_REVEAL_END_FRACTION), 0.0001f)
        assertEquals(1f, close.alphaAt(1f), 0.0001f)
        assertEquals(1f, close.scaleAt(1f), 0.0001f)
        var previousAlpha = 0f
        var previousScale = FolderBadgeAnimation.BADGE_HIDDEN_SCALE
        for (step in 0..100) {
            val fraction = step / 100f
            val alpha = close.alphaAt(fraction)
            val scale = close.scaleAt(fraction)
            assertTrue(alpha >= previousAlpha)
            assertTrue(scale >= previousScale)
            assertTrue(alpha in 0f..1f)
            assertTrue(scale in FolderBadgeAnimation.BADGE_HIDDEN_SCALE..1f)
            previousAlpha = alpha
            previousScale = scale
        }
        val midReveal = (FolderBadgeAnimation.BADGE_REVEAL_START_FRACTION +
            FolderBadgeAnimation.BADGE_REVEAL_END_FRACTION) / 2f
        assertTrue(close.alphaAt(midReveal) > 0f && close.alphaAt(midReveal) < 1f)
        assertTrue(close.scaleAt(midReveal) > FolderBadgeAnimation.BADGE_HIDDEN_SCALE)
        assertTrue(close.scaleAt(midReveal) < 1f)
    }

    @Test
    fun `badge fades out early on open`() {
        val open = FolderBadgeAnimation.of(isOpening = true)
        assertEquals(1f, open.alphaAt(0f), 0.0001f)
        assertEquals(1f, open.scaleAt(0f), 0.0001f)
        assertEquals(0f, open.alphaAt(FolderBadgeAnimation.BADGE_FADE_END_FRACTION), 0.0001f)
        assertEquals(
            FolderBadgeAnimation.BADGE_HIDDEN_SCALE,
            open.scaleAt(FolderBadgeAnimation.BADGE_FADE_END_FRACTION),
            0.0001f,
        )
        assertEquals(0f, open.alphaAt(1f), 0.0001f)
        var previousAlpha = 1f
        var previousScale = 1f
        for (step in 0..100) {
            val fraction = step / 100f
            val alpha = open.alphaAt(fraction)
            val scale = open.scaleAt(fraction)
            assertTrue(alpha <= previousAlpha)
            assertTrue(scale <= previousScale)
            assertTrue(alpha in 0f..1f)
            assertTrue(scale in FolderBadgeAnimation.BADGE_HIDDEN_SCALE..1f)
            previousAlpha = alpha
            previousScale = scale
        }
    }

    @Test
    fun `badge curves clamp fractions outside the animation`() {
        for (isOpening in listOf(true, false)) {
            val curve = FolderBadgeAnimation.of(isOpening)
            assertEquals(curve.alphaAt(0f), curve.alphaAt(-0.5f))
            assertEquals(curve.scaleAt(0f), curve.scaleAt(-0.5f))
            assertEquals(curve.alphaAt(1f), curve.alphaAt(1.5f))
            assertEquals(curve.scaleAt(1f), curve.scaleAt(1.5f))
        }
    }
}
