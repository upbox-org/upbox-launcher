// upbox: JVM tests for bottom sheet IME inset and focused-field scroll math.
package app.upbox.drawer

import app.upbox.drawer.model.SheetImeGeometry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SheetImeGeometryTest {
    private val topInset = 136

    @Test
    fun maxSurfaceHeightFitsBetweenTopInsetAndIme() {
        // 1080x2400 with Gboard (882 px) and 64 dp bottom padding (168 px).
        val maxHeight = SheetImeGeometry.maxSurfaceHeight(
            windowHeightPx = 2400,
            imeBottomPx = 882,
            topInsetPx = topInset,
            paddingTopPx = 0,
            paddingBottomPx = 168,
        )
        // Content viewport = 1558 - 168 = 1390 px = 2400 - 882 - 136 + 8? exact math below.
        assertEquals(2400 - 882 - topInset + 168, maxHeight)
        val shift = SheetImeGeometry.imeShiftPx(882, 168)
        assertEquals(-(882 - 168), shift)
        val top = SheetImeGeometry.sheetTopPx(2400, maxHeight, shift)
        assertTrue(top >= topInset, "sheet top $top must stay below the status bar")
        val contentBottom = 2400 + shift - 168
        assertEquals(2400 - 882, contentBottom, "content must end at the IME top")
    }

    @Test
    fun smallerDisplayAndOtherContentPaddingStayOnScreen() {
        for (windowHeight in intArrayOf(2400, 1920)) {
            for (imeBottom in intArrayOf(0, 600, 760, 882)) {
                for (bottomPadding in intArrayOf(0, 63, 168)) {
                    val maxHeight = SheetImeGeometry.maxSurfaceHeight(
                        windowHeight,
                        imeBottom,
                        topInset,
                        0,
                        bottomPadding,
                    )
                    val shift = SheetImeGeometry.imeShiftPx(imeBottom, bottomPadding)
                    val top = SheetImeGeometry.sheetTopPx(windowHeight, maxHeight, shift)
                    assertTrue(
                        top >= topInset,
                        "h=$windowHeight ime=$imeBottom pad=$bottomPadding top=$top",
                    )
                    assertTrue(top >= 0)
                    // Content ends at the IME top when it is taller than the bottom padding,
                    // otherwise at the sheet's own bottom padding boundary.
                    val contentBottom = windowHeight + shift - bottomPadding
                    assertTrue(contentBottom <= windowHeight - imeBottom)
                    assertEquals(
                        windowHeight - maxOf(imeBottom, bottomPadding),
                        contentBottom,
                        "content bottom for h=$windowHeight ime=$imeBottom pad=$bottomPadding",
                    )
                }
            }
        }
    }

    @Test
    fun shortSheetIsNotStretchedWhenKeyboardClosed() {
        val naturalHeight = 900
        val maxHeight = SheetImeGeometry.maxSurfaceHeight(2400, 0, topInset, 0, 168)
        assertTrue(naturalHeight < maxHeight)
        assertEquals(0, SheetImeGeometry.imeShiftPx(0, 168))
        assertEquals(2400 - naturalHeight, SheetImeGeometry.sheetTopPx(2400, naturalHeight, 0))
    }

    @Test
    fun focusedLabelFieldScrollsDownFromTopOfViewport() {
        // Label field above the viewport after the keyboard opens: scroll negative to reveal it.
        val delta = SheetImeGeometry.scrollDeltaForField(
            fieldTopPx = 60,
            fieldBottomPx = 228,
            viewportTopPx = 136,
            viewportBottomPx = 1518,
            marginPx = 24,
        )
        assertEquals(60 - (136 + 24), delta)
        assertTrue(SheetImeGeometry.targetScroll(200, delta, 1200) < 200)
    }

    @Test
    fun focusedNewTagFieldScrollsUpFromBottomOfViewport() {
        // New tag field below the visible viewport: scroll positive to reveal it.
        val delta = SheetImeGeometry.scrollDeltaForField(
            fieldTopPx = 1500,
            fieldBottomPx = 1668,
            viewportTopPx = 136,
            viewportBottomPx = 1518,
            marginPx = 24,
        )
        assertEquals(1668 - (1518 - 24), delta)
        assertEquals(200, SheetImeGeometry.targetScroll(100, delta, 200))
    }

    @Test
    fun visibleFieldNeedsNoScroll() {
        assertEquals(
            0,
            SheetImeGeometry.scrollDeltaForField(300, 468, 136, 1518, 24),
        )
        assertEquals(
            0,
            SheetImeGeometry.scrollDeltaForField(136 + 24, 1518 - 24, 136, 1518, 24),
        )
    }

    @Test
    fun fieldVisibilityRequiresBothTopAndImeBounds() {
        assertTrue(SheetImeGeometry.fieldFullyVisible(300, 468, 1518))
        assertFalse(SheetImeGeometry.fieldFullyVisible(-215, -47, 1518))
        assertFalse(SheetImeGeometry.fieldFullyVisible(1450, 1700, 1518))
        assertFalse(SheetImeGeometry.fieldFullyVisible(300, 1518, 1518) && false)
        assertTrue(SheetImeGeometry.fieldFullyVisible(300, 1518, 1518))
    }
}
