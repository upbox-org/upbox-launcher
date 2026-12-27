package app.upbox.recents

import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsContentRotation
import app.upbox.recents.model.RecentsIconStripPolicy
import app.upbox.recents.model.RecentsInfoBarStyle
import app.upbox.recents.model.RecentsRotatedChrome
import app.upbox.recents.model.RecentsRotatedChromePolicy
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecentsRotatedChromePolicyTest {
    private val density = 2.625f
    private val width = 1080
    private val height = 2400
    private val topInset = 63
    private val bottomInset = 63
    private val rotated = listOf(RecentsContentRotation.LANDSCAPE, RecentsContentRotation.SEASCAPE)

    private fun chrome(
        rotation: RecentsContentRotation,
        info: RecentsInfoBarStyle? = RecentsInfoBarStyle.DASHBOARD_MINI,
        strip: Boolean = true,
    ): RecentsRotatedChrome = RecentsRotatedChromePolicy.layout(
        rotation = rotation,
        launcherWidthPx = width,
        displayTopInsetPx = topInset,
        displayBottomInsetPx = bottomInset,
        density = density,
        showInfoBar = info != null,
        infoBarHeightPx = RecentsChromeGeometry.infoBarHeightPx(
            info ?: RecentsInfoBarStyle.MINIMAL,
            density,
        ),
        showIconStrip = strip,
    )

    @Test
    fun `rotation follows the orientation handler`() {
        assertEquals(
            RecentsContentRotation.NATURAL,
            RecentsRotatedChromePolicy.rotationFor(true, 0f),
        )
        assertEquals(
            RecentsContentRotation.LANDSCAPE,
            RecentsRotatedChromePolicy.rotationFor(false, 90f),
        )
        assertEquals(
            RecentsContentRotation.SEASCAPE,
            RecentsRotatedChromePolicy.rotationFor(false, 270f),
        )
        // Launcher in landscape itself (home screen rotation) is natural content.
        assertFalse(RecentsRotatedChromePolicy.rotationFor(true, 90f).isRotated)
    }

    @Test
    fun `search bar hides while rotated and returns in portrait`() {
        for (rotation in rotated) {
            assertFalse(RecentsRotatedChromePolicy.showSearchBar(true, rotation))
        }
        assertTrue(RecentsRotatedChromePolicy.showSearchBar(true, RecentsContentRotation.NATURAL))
        assertFalse(RecentsRotatedChromePolicy.showSearchBar(false, RecentsContentRotation.NATURAL))
        assertFalse(
            RecentsRotatedChromePolicy.showSearchBar(
                enabled = true,
                rotation = RecentsContentRotation.NATURAL,
                windowMatchesDisplay = false,
            ),
        )
    }

    @Test
    fun `window matches the display only in the same orientation`() {
        assertTrue(RecentsRotatedChromePolicy.windowMatchesDisplay(1080, 2400, 1080, 2400))
        assertTrue(RecentsRotatedChromePolicy.windowMatchesDisplay(2400, 1080, 2400, 1080))
        assertFalse(RecentsRotatedChromePolicy.windowMatchesDisplay(1080, 2400, 2400, 1080))
        assertFalse(RecentsRotatedChromePolicy.windowMatchesDisplay(2400, 1080, 1080, 2400))
        // Unknown sizes must never hide the bar.
        assertTrue(RecentsRotatedChromePolicy.windowMatchesDisplay(0, 0, 2400, 1080))
        assertTrue(RecentsRotatedChromePolicy.windowMatchesDisplay(1080, 2400, 0, 0))
    }

    @Test
    fun `bars stay on screen and clear of the card band`() {
        val stripHalf = RecentsIconStripPolicy.heightPx(density) / 2f
        for (rotation in rotated) {
            for (style in RecentsInfoBarStyle.entries) {
                val result = chrome(rotation, style)
                val infoHalf = RecentsChromeGeometry.infoBarHeightPx(style, density) / 2f
                val info = result.infoBarCenterXPx
                val strip = result.iconStripCenterXPx
                val label = "$rotation $style"
                assertTrue(info - infoHalf >= 0f && info + infoHalf <= width, label)
                assertTrue(strip - stripHalf >= 0f && strip + stripHalf <= width, label)
                assertTrue(result.contentLeftPx < result.contentRightPx, label)
                if (rotation == RecentsContentRotation.LANDSCAPE) {
                    assertTrue(strip + stripHalf <= result.contentLeftPx, label)
                    assertTrue(info - infoHalf >= result.contentRightPx, label)
                    assertTrue(info + infoHalf <= width - topInset, label)
                    assertTrue(strip - stripHalf >= bottomInset, label)
                } else {
                    assertTrue(info + infoHalf <= result.contentLeftPx, label)
                    assertTrue(strip - stripHalf >= result.contentRightPx, label)
                    assertTrue(info - infoHalf >= topInset, label)
                    assertTrue(strip + stripHalf <= width - bottomInset, label)
                }
            }
        }
    }

    @Test
    fun `one-handed offset applies to upright content only`() {
        assertTrue(RecentsRotatedChromePolicy.allowsOneHandedOffset(RecentsContentRotation.NATURAL))
        for (rotation in rotated) {
            assertFalse(RecentsRotatedChromePolicy.allowsOneHandedOffset(rotation))
        }
    }

    @Test
    fun `action bar follows the card again once the content is upright`() {
        fun stale(
            rotation: RecentsContentRotation = RecentsContentRotation.NATURAL,
            isTablet: Boolean = false,
            taskSizeKnown: Boolean = true,
            current: Int = 313,
        ) = RecentsRotatedChromePolicy.isActionBarStale(
            rotation, isTablet, taskSizeKnown, current, 226,
        )
        assertTrue(stale())
        assertFalse(stale(current = 226))
        assertFalse(stale(isTablet = true))
        assertFalse(stale(taskSizeKnown = false))
        for (rotation in rotated) assertFalse(stale(rotation = rotation))
    }

    @Test
    fun `half side insets center a bar between the insets`() {
        val leftInset = 136
        val barWidth = 380
        val screen = 2400
        // FrameLayout: (parent - child) / 2 + leftMargin - rightMargin.
        val left = (screen - barWidth) / 2 +
            RecentsRotatedChromePolicy.centeringMarginPx(leftInset) -
            RecentsRotatedChromePolicy.centeringMarginPx(0)
        assertEquals((leftInset + screen) / 2, left + barWidth / 2)
        assertEquals(0, RecentsRotatedChromePolicy.centeringMarginPx(0))
        assertEquals(0, RecentsRotatedChromePolicy.centeringMarginPx(-5))
    }

    @Test
    fun `seascape mirrors landscape`() {
        val landscape = chrome(RecentsContentRotation.LANDSCAPE)
        val seascape = chrome(RecentsContentRotation.SEASCAPE)
        assertEquals(width - landscape.infoBarCenterXPx, seascape.infoBarCenterXPx)
        assertEquals(width - landscape.iconStripCenterXPx, seascape.iconStripCenterXPx)
        assertEquals(width - landscape.contentRightPx, seascape.contentLeftPx)
        assertEquals(width - landscape.contentLeftPx, seascape.contentRightPx)
    }

    @Test
    fun `task rect is untouched without bars and fits between them otherwise`() {
        // 70 percent of the launcher window, centered like the upstream rect.
        val left = 162
        val top = 360
        val right = 918
        val bottom = 2040
        for (rotation in rotated) {
            val plain = RecentsRotatedChromePolicy.fitTaskRect(
                left, top, right, bottom, chrome(rotation, info = null, strip = false),
            )
            assertEquals(
                listOf(left, top, right, bottom),
                listOf(
                    plain.finalLeftPx, plain.finalTopPx, plain.finalRightPx, plain.finalBottomPx,
                ),
            )

            val bars = chrome(rotation)
            val fit = RecentsRotatedChromePolicy.fitTaskRect(left, top, right, bottom, bars)
            assertTrue(fit.finalLeftPx >= bars.contentLeftPx, "$rotation")
            assertTrue(fit.finalRightPx <= bars.contentRightPx, "$rotation")
            val centerY = (fit.finalTopPx + fit.finalBottomPx) / 2f
            assertTrue(abs(centerY - height / 2f) <= 1f, "$rotation center=$centerY")
            val aspect = (fit.finalBottomPx - fit.finalTopPx).toFloat() /
                (fit.finalRightPx - fit.finalLeftPx)
            assertTrue(abs(aspect - (bottom - top).toFloat() / (right - left)) < 0.02f)

            // Adjusting an adjusted rect must not drift.
            val again = RecentsRotatedChromePolicy.fitTaskRect(
                fit.finalLeftPx, fit.finalTopPx, fit.finalRightPx, fit.finalBottomPx, bars,
            )
            assertEquals(fit.finalLeftPx, again.finalLeftPx)
            assertEquals(fit.finalTopPx, again.finalTopPx)
            assertEquals(fit.finalRightPx, again.finalRightPx)
            assertEquals(fit.finalBottomPx, again.finalBottomPx)
        }
    }
}
