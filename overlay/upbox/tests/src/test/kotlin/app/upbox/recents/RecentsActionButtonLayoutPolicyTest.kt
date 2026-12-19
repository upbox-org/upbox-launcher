package app.upbox.recents

import app.upbox.recents.model.RecentsActionButtonLayoutPolicy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsActionButtonLayoutPolicyTest {

    @Test
    fun `compact buttons are symmetric for one to five buttons`() {
        val density = 2.75f
        val outer = RecentsActionButtonLayoutPolicy.compactOuterPaddingPx(density)
        val halfGap = RecentsActionButtonLayoutPolicy.compactHalfGapPx(density)
        for (count in 1..5) {
            for (width in intArrayOf(720, 1080, 1440, 1081)) {
                val slots = RecentsActionButtonLayoutPolicy.compactSlots(
                    totalWidthPx = width,
                    count = count,
                    outerPaddingPx = outer,
                    halfGapPx = halfGap,
                )
                assertEquals(count, slots.size)
                assertTrue(
                    RecentsActionButtonLayoutPolicy.isSymmetric(width, slots, outer, halfGap),
                    "expected symmetric slots for count=$count width=$width: $slots",
                )
                val widths = slots.map { it.last - it.first + 1 }
                assertTrue(widths.max() - widths.min() <= 1)
            }
        }
    }

    @Test
    fun `compact padding and gaps are equal on both sides`() {
        val density = 3f
        assertEquals(12, RecentsActionButtonLayoutPolicy.compactOuterPaddingPx(density))
        assertEquals(6, RecentsActionButtonLayoutPolicy.compactHalfGapPx(density))
        assertEquals(24, RecentsActionButtonLayoutPolicy.spacedOuterPaddingPx(density))
        assertEquals(6, RecentsActionButtonLayoutPolicy.compactDrawablePaddingPx(density))
        val slots = RecentsActionButtonLayoutPolicy.compactSlots(
            totalWidthPx = 1080,
            count = 4,
            outerPaddingPx = 12,
            halfGapPx = 6,
        )
        val firstLeft = slots.first().first
        val lastRight = 1080 - (slots.last().last + 1)
        assertEquals(firstLeft, lastRight)
        assertFalse(
            RecentsActionButtonLayoutPolicy.compactSlots(0, 4, 12, 6).isNotEmpty(),
        )
    }
}
