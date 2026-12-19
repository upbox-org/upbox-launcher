package app.upbox.recents

import app.upbox.recents.model.RecentsCardTransformPolicy
import app.upbox.recents.model.RecentsViewMode
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsCardTransformPolicyTest {

    @Test
    fun `standard mode is strictly identity for every offset`() {
        for (offset in listOf(-2f, -1f, -0.5f, 0f, 0.25f, 1f, 2f, Float.NaN)) {
            val transform = RecentsCardTransformPolicy.transform(
                RecentsViewMode.STANDARD,
                offset,
            )
            assertEquals(RecentsCardTransformPolicy.IDENTITY, transform)
            assertTrue(transform.isIdentity)
            assertEquals(1f, transform.scale)
            assertEquals(1f, transform.alpha)
            assertEquals(0f, transform.rotation)
            assertEquals(0f, transform.rotationY)
            assertEquals(0f, transform.translationX)
            assertEquals(0f, transform.translationY)
        }
    }

    @Test
    fun `offset is clamped to minus one and one past edges`() {
        for (mode in RecentsViewMode.entries) {
            assertEquals(
                RecentsCardTransformPolicy.transform(mode, 1f),
                RecentsCardTransformPolicy.transform(mode, 3f),
            )
            assertEquals(
                RecentsCardTransformPolicy.transform(mode, -1f),
                RecentsCardTransformPolicy.transform(mode, -3f),
            )
            assertEquals(
                RecentsCardTransformPolicy.transform(mode, 0f),
                RecentsCardTransformPolicy.transform(mode, Float.NaN),
            )
        }
    }

    @Test
    fun `all styles are centered and neutral at zero offset`() {
        for (mode in RecentsViewMode.entries) {
            val transform = RecentsCardTransformPolicy.transform(mode, 0f)
            assertTrue(transform.isIdentity, "expected identity for $mode at center")
        }
    }

    @Test
    fun `carousel applies 3d tilt depth scale alpha and inward pull`() {
        val positive = RecentsCardTransformPolicy.transform(RecentsViewMode.CAROUSEL, 0.5f)
        val negative = RecentsCardTransformPolicy.transform(RecentsViewMode.CAROUSEL, -0.5f)
        val edge = RecentsCardTransformPolicy.transform(RecentsViewMode.CAROUSEL, 1f)

        assertEquals(0f, positive.rotation)
        assertTrue(positive.rotationY > 0f)
        assertEquals(-positive.rotationY, negative.rotationY)
        assertEquals(-positive.translationX, negative.translationX)
        assertTrue(positive.translationX < 0f)
        assertTrue(negative.translationX > 0f)
        assertTrue(positive.scale < 1f)
        assertTrue(positive.alpha < 1f)
        assertTrue(edge.scale < positive.scale)
        assertTrue(edge.alpha < positive.alpha)
        assertEquals(RecentsCardTransformPolicy.CAROUSEL_MIN_SCALE, edge.scale, 0.0001f)
        assertEquals(RecentsCardTransformPolicy.CAROUSEL_MIN_ALPHA, edge.alpha, 0.0001f)
        assertEquals(
            RecentsCardTransformPolicy.CAROUSEL_MAX_ROTATION_Y_DEG,
            edge.rotationY,
            0.0001f,
        )
        assertTrue(edge.scale > 0f)
        assertTrue(edge.alpha > 0f)
    }

    @Test
    fun `card fan applies angled rotation and depth translation`() {
        val positive = RecentsCardTransformPolicy.transform(RecentsViewMode.CARD_FAN, 0.5f)
        val negative = RecentsCardTransformPolicy.transform(RecentsViewMode.CARD_FAN, -0.5f)
        val edge = RecentsCardTransformPolicy.transform(RecentsViewMode.CARD_FAN, 1f)

        assertFalse(positive.isIdentity)
        assertTrue(positive.rotation > 0f)
        assertEquals(-positive.rotation, negative.rotation)
        assertEquals(-positive.rotationY, negative.rotationY)
        assertEquals(-positive.translationX, negative.translationX)
        assertTrue(positive.translationX < 0f)
        assertEquals(positive.translationY, negative.translationY)
        assertTrue(positive.translationY > 0f)
        assertTrue(edge.scale < positive.scale)
        assertTrue(edge.alpha < positive.alpha)
        assertEquals(RecentsCardTransformPolicy.FAN_MIN_SCALE, edge.scale, 0.0001f)
        assertEquals(RecentsCardTransformPolicy.FAN_MIN_ALPHA, edge.alpha, 0.0001f)
        assertEquals(RecentsCardTransformPolicy.FAN_MAX_ROTATION_DEG, edge.rotation, 0.0001f)
        assertEquals(
            RecentsCardTransformPolicy.FAN_MAX_ROTATION_Y_DEG,
            edge.rotationY,
            0.0001f,
        )
    }

    @Test
    fun `compact stack overlaps horizontally with depth scale and no rotation`() {
        val center = RecentsCardTransformPolicy.transform(RecentsViewMode.COMPACT_STACK, 0f)
        val right = RecentsCardTransformPolicy.transform(RecentsViewMode.COMPACT_STACK, 1f)
        val left = RecentsCardTransformPolicy.transform(RecentsViewMode.COMPACT_STACK, -1f)
        val half = RecentsCardTransformPolicy.transform(RecentsViewMode.COMPACT_STACK, 0.5f)

        assertTrue(center.isIdentity)
        for (transform in listOf(center, half, right, left)) {
            assertEquals(0f, transform.rotation)
            assertEquals(0f, transform.rotationY)
            assertEquals(0f, transform.translationY)
        }
        assertEquals(RecentsCardTransformPolicy.COMPACT_STACK_MAX_OVERLAP, abs(right.translationX), 0.0001f)
        assertEquals(-right.translationX, left.translationX)
        assertTrue(right.translationX < 0f)
        assertTrue(left.translationX > 0f)
        assertEquals(RecentsCardTransformPolicy.COMPACT_STACK_MIN_SCALE, right.scale, 0.0001f)
        assertEquals(RecentsCardTransformPolicy.COMPACT_STACK_MIN_ALPHA, right.alpha, 0.0001f)
        assertTrue(half.scale > right.scale && half.scale < 1f)
        assertTrue(right.scale >= 0.85f)
    }

    @Test
    fun `pixel translation scales by card size and clamps negatives`() {
        val transform = RecentsCardTransformPolicy.transform(RecentsViewMode.COMPACT_STACK, 1f)
        assertEquals(
            transform.translationX * 400f,
            RecentsCardTransformPolicy.pixelTranslationX(transform, 400f),
            0.0001f,
        )
        assertEquals(
            transform.translationY * 600f,
            RecentsCardTransformPolicy.pixelTranslationY(transform, 600f),
            0.0001f,
        )
        assertEquals(0f, RecentsCardTransformPolicy.pixelTranslationX(transform, -10f))
        assertEquals(0f, RecentsCardTransformPolicy.pixelTranslationY(transform, -10f))
    }
}
