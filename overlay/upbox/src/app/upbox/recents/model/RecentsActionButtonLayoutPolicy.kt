package app.upbox.recents.model

/**
 * Pure symmetric geometry for the Recents action button row.
 *
 * Both the compact (4+ buttons) and spaced (1..3 buttons) layouts use the same
 * outer padding on the left and right, equal gaps between pills and centered
 * icon and label content inside each pill.
 */
object RecentsActionButtonLayoutPolicy {
    const val COMPACT_OUTER_PADDING_DP = 4f
    const val COMPACT_HALF_GAP_DP = 2f
    const val SPACED_OUTER_PADDING_DP = 8f
    const val COMPACT_BUTTON_TEXT_SP = 12f
    const val COMPACT_DRAWABLE_PADDING_DP = 2f

    @JvmStatic
    fun dpToPx(dp: Float, density: Float): Int = (dp * density + 0.5f).toInt()

    @JvmStatic
    fun compactOuterPaddingPx(density: Float): Int =
        dpToPx(COMPACT_OUTER_PADDING_DP, density)

    @JvmStatic
    fun compactHalfGapPx(density: Float): Int =
        dpToPx(COMPACT_HALF_GAP_DP, density).coerceAtLeast(1)

    @JvmStatic
    fun spacedOuterPaddingPx(density: Float): Int =
        dpToPx(SPACED_OUTER_PADDING_DP, density)

    @JvmStatic
    fun compactDrawablePaddingPx(density: Float): Int =
        dpToPx(COMPACT_DRAWABLE_PADDING_DP, density)

    /**
     * Returns the horizontal bounds of [count] equal-weight compact buttons.
     *
     * Every button is surrounded by [halfGapPx] on both sides, so the left and
     * right edges are symmetrical around [totalWidthPx] and all gaps are equal.
     * Width remainder pixels go to the middle buttons so the outer edges never
     * bias to one side.
     */
    @JvmStatic
    fun compactSlots(
        totalWidthPx: Int,
        count: Int,
        outerPaddingPx: Int,
        halfGapPx: Int,
    ): List<IntRange> {
        if (count <= 0 || totalWidthPx <= 0) return emptyList()
        val usable = (totalWidthPx - 2 * outerPaddingPx - 2 * count * halfGapPx)
            .coerceAtLeast(0)
        val baseWidth = usable / count
        val remainder = usable - baseWidth * count
        val extras = IntArray(count)
        var remaining = remainder
        var offset = 0
        while (remaining > 0 && offset < count) {
            val leftIndex = (count - 1) / 2 - offset
            val rightIndex = count / 2 + offset
            if (leftIndex >= 0) {
                extras[leftIndex]++
                remaining--
            }
            if (rightIndex < count && rightIndex != leftIndex && remaining > 0) {
                extras[rightIndex]++
                remaining--
            }
            offset++
        }
        var cursor = outerPaddingPx + halfGapPx
        val slots = ArrayList<IntRange>(count)
        for (i in 0 until count) {
            val width = baseWidth + extras[i]
            slots += cursor until (cursor + width)
            cursor += width + 2 * halfGapPx
        }
        return slots
    }

    @JvmStatic
    fun isSymmetric(
        totalWidthPx: Int,
        slots: List<IntRange>,
        outerPaddingPx: Int,
        halfGapPx: Int,
    ): Boolean {
        if (slots.isEmpty()) return true
        val expectedEdge = outerPaddingPx + halfGapPx
        if (slots.first().first != expectedEdge) return false
        if (totalWidthPx - (slots.last().last + 1) != expectedEdge) return false
        val gap = 2 * halfGapPx
        for (i in 1 until slots.size) {
            if (slots[i].first - (slots[i - 1].last + 1) != gap) return false
        }
        return true
    }
}
