// upbox: JVM tests for the popup placement and scroll decision math.
package app.upbox.popup.model

import app.upbox.popup.model.PopupFit.Placement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PopupFitTest {
    private val itemHeight = 137
    private val itemGap = 5
    private val extra = 34

    private fun contentHeight(items: Int, height: Int = itemHeight, gap: Int = itemGap): Int {
        return items * height + (items - 1) * gap
    }

    @Test
    fun fitsAboveWhenThereIsRoomAbove() {
        val content = contentHeight(7)
        val result = PopupFit.fit(2400, 136, 63, 1500, 1600, content, extra)

        assertEquals(Placement.ABOVE, result.placement)
        assertEquals(1500 - extra - content, result.top)
        assertEquals(content, result.height)
        assertFalse(result.scrollable)
        assertTrue(result.showArrow)
    }

    @Test
    fun fitsBelowNearTheTopWithoutEnteringTheStatusBarInset() {
        val content = contentHeight(7)
        val result = PopupFit.fit(2400, 136, 63, 450, 534, content, extra)

        assertEquals(Placement.BELOW, result.placement)
        assertEquals(534 + extra, result.top)
        assertTrue(result.top >= 136)
        assertTrue(result.top + result.height <= 2400 - 63)
        assertFalse(result.scrollable)
        assertTrue(result.showArrow)
    }

    @Test
    fun prefersAboveWhenBothSidesFit() {
        val content = contentHeight(3)
        val result = PopupFit.fit(2400, 136, 63, 1180, 1260, content, extra)

        assertEquals(Placement.ABOVE, result.placement)
        assertEquals(1180 - extra - content, result.top)
        assertTrue(result.showArrow)
    }

    @Test
    fun centersInsideInsetsWhenNeitherSideFitsButMenuDoes() {
        val content = 1800
        val insetTop = 136
        val insetBottom = 63
        val result = PopupFit.fit(2400, insetTop, insetBottom, 800, 900, content, extra)

        assertEquals(Placement.MIDDLE, result.placement)
        assertEquals(insetTop + (2400 - insetTop - insetBottom - content) / 2, result.top)
        assertTrue(result.top >= insetTop)
        assertTrue(result.top + result.height <= 2400 - insetBottom)
        assertEquals(content, result.height)
        assertFalse(result.scrollable)
        assertFalse(result.showArrow)
    }

    @Test
    fun centerUsesInsetAreaNotFullScreenHeight() {
        val result = PopupFit.fit(2400, 136, 63, 800, 900, 1800, extra)
        val fullScreenCenter = (2400 - 1800) / 2

        assertTrue(result.top > fullScreenCenter)
        assertEquals(136 + (2400 - 136 - 63 - 1800) / 2, result.top)
    }

    @Test
    fun scrollsWhenTallerThanAvailableAndUsesFullInsetHeight() {
        val available = 2400 - 136 - 63
        val content = contentHeight(17)
        val result = PopupFit.fit(2400, 136, 63, 1000, 1100, content, extra)

        assertTrue(content > available)
        assertEquals(Placement.MIDDLE, result.placement)
        assertTrue(result.scrollable)
        assertEquals(136, result.top)
        assertEquals(available, result.height)
        assertEquals(2400 - 63, result.top + result.height)
        assertFalse(result.showArrow)
    }

    @Test
    fun scrollableViewportDoesNotSnapToWholeItems() {
        val available = 2400 - 136 - 63
        val content = contentHeight(17)
        val result = PopupFit.fit(2400, 136, 63, 1000, 1100, content, extra)
        val stride = itemHeight + itemGap

        assertTrue(result.scrollable)
        assertEquals(available, result.height)
        assertTrue(result.height % stride != 0, "last visible item should stay partially cut")
    }

    @Test
    fun exactlyAvailableHeightFitsWithoutScrolling() {
        val insetTop = 100
        val insetBottom = 50
        val available = 1000 - insetTop - insetBottom
        val result = PopupFit.fit(1000, insetTop, insetBottom, 400, 480, available, 20)

        assertEquals(Placement.MIDDLE, result.placement)
        assertFalse(result.scrollable)
        assertEquals(available, result.height)
        assertEquals(insetTop, result.top)
        assertEquals(1000 - insetBottom, result.top + result.height)
        assertFalse(result.showArrow)
    }

    @Test
    fun defaultScreenFitsSevenEntriesWithoutScrolling() {
        val content = contentHeight(7)
        val result = PopupFit.fit(2400, 136, 63, 1000, 1084, content, extra)

        assertFalse(result.scrollable)
        assertEquals(content, result.height)
        assertTrue(result.top >= 136)
        assertTrue(result.top + result.height <= 2337)
    }

    @Test
    fun fitsAcrossScreenHeightsInsetsAndItemCounts() {
        val heights = intArrayOf(1600, 2000, 2400, 3200)
        val topInsets = intArrayOf(0, 80, 136)
        val bottomInsets = intArrayOf(0, 48, 63)
        val targetTops = intArrayOf(300, 900, 1500)

        for (screen in heights) {
            for (topInset in topInsets) {
                for (bottomInset in bottomInsets) {
                    val available = screen - topInset - bottomInset
                    if (available <= 0) continue
                    for (items in 1..18) {
                        val content = contentHeight(items)
                        for (targetTop in targetTops) {
                            if (targetTop >= screen) continue
                            val targetBottom = targetTop + 84
                            val result = PopupFit.fit(
                                screen, topInset, bottomInset,
                                targetTop, targetBottom, content, extra,
                            )

                            assertTrue(result.height <= available)
                            if (content > available) {
                                assertTrue(result.scrollable)
                                assertEquals(Placement.MIDDLE, result.placement)
                                assertEquals(topInset, result.top)
                                assertEquals(available, result.height)
                                assertFalse(result.showArrow)
                            } else {
                                assertFalse(result.scrollable)
                                assertEquals(content, result.height)
                                assertTrue(result.top >= topInset)
                                assertTrue(result.top + result.height <= screen - bottomInset)
                                if (result.placement == Placement.ABOVE) {
                                    assertTrue(result.top + result.height <= targetTop)
                                    assertTrue(result.showArrow)
                                } else if (result.placement == Placement.BELOW) {
                                    assertTrue(result.top >= targetBottom)
                                    assertTrue(result.showArrow)
                                } else {
                                    assertFalse(result.showArrow)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun negativeInsetsAreTreatedAsZeroAndTinyScreensStillReturnFiniteBounds() {
        val result = PopupFit.fit(500, -20, -10, 250, 300, 300, 20)
        assertEquals(Placement.MIDDLE, result.placement)
        assertEquals(100, result.top)
        assertFalse(result.scrollable)
        val tiny = PopupFit.fit(100, 60, 60, 40, 60, 300, 20)
        assertTrue(tiny.scrollable)
        assertEquals(0, tiny.height)
        assertEquals(60, tiny.top)
    }
}
