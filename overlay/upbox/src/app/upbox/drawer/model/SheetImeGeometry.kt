// upbox: Android-free layout math for bottom sheets above the IME and focused-field scrolling.
package app.upbox.drawer.model

object SheetImeGeometry {
    /** Usable sheet content height between the top inset and the IME top. */
    fun availableHeight(windowHeightPx: Int, imeBottomPx: Int, topInsetPx: Int): Int =
        maxOf(0, windowHeightPx - maxOf(0, imeBottomPx) - maxOf(0, topInsetPx))

    /**
     * Maximum surface height including its vertical content padding. The content ends above the
     * IME (or above the bottom padding when no keyboard is open), so keeping the surface at this
     * height while shifted keeps the sheet top at or below [topInsetPx].
     */
    fun maxSurfaceHeight(
        windowHeightPx: Int,
        imeBottomPx: Int,
        topInsetPx: Int,
        paddingTopPx: Int,
        paddingBottomPx: Int,
    ): Int {
        val bottomBlock = maxOf(maxOf(0, imeBottomPx), maxOf(0, paddingBottomPx))
        val contentViewport = maxOf(0, windowHeightPx - bottomBlock - maxOf(0, topInsetPx))
        return contentViewport + maxOf(0, paddingTopPx) + maxOf(0, paddingBottomPx)
    }

    /** Negative translation that lifts a bottom sheet above the IME, honoring bottom padding. */
    fun imeShiftPx(imeBottomPx: Int, contentPaddingBottomPx: Int): Int =
        -maxOf(0, maxOf(0, imeBottomPx) - maxOf(0, contentPaddingBottomPx))

    /** Top edge of a bottom-aligned sheet after applying its (negative) shift. */
    fun sheetTopPx(windowHeightPx: Int, surfaceHeightPx: Int, shiftPx: Int): Int =
        windowHeightPx + shiftPx - surfaceHeightPx

    /**
     * Scroll delta (positive scrolls content up) that brings a focused field fully inside the
     * viewport, keeping [marginPx] from both edges. A field taller than the viewport aligns its top.
     */
    fun scrollDeltaForField(
        fieldTopPx: Int,
        fieldBottomPx: Int,
        viewportTopPx: Int,
        viewportBottomPx: Int,
        marginPx: Int = 0,
    ): Int {
        val margin = maxOf(0, marginPx)
        val top = viewportTopPx + margin
        val bottom = viewportBottomPx - margin
        if (bottom <= top) {
            return fieldTopPx - viewportTopPx
        }
        return when {
            fieldTopPx < top -> fieldTopPx - top
            fieldBottomPx > bottom -> fieldBottomPx - bottom
            else -> 0
        }
    }

    /** Target scroll position after applying a delta, clamped to the scrollable range. */
    fun targetScroll(currentScrollPx: Int, deltaPx: Int, maxScrollPx: Int): Int =
        (currentScrollPx + deltaPx).coerceIn(0, maxOf(0, maxScrollPx))

    /** True when the complete field bounds are on screen and above the IME. */
    fun fieldFullyVisible(fieldTopPx: Int, fieldBottomPx: Int, imeTopPx: Int): Boolean =
        fieldTopPx >= 0 && fieldBottomPx <= imeTopPx
}
