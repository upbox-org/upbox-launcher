package app.upbox.recents

import app.upbox.recents.model.RecentsChromeGeometry
import app.upbox.recents.model.RecentsInfoBarStyle
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RecentsChromeGeometryTest {
    private val density = 2f
    private val statusInset = 48
    private val navInset = 40

    @Test
    fun `info bar sits below status bar for all four styles`() {
        val expectedTop = statusInset + 16
        for (style in RecentsInfoBarStyle.entries) {
            val metrics = RecentsChromeGeometry.chromeMetrics(
                statusBarInsetPx = statusInset,
                navBarInsetPx = navInset,
                displayHeightPx = 2400,
                density = density,
                showInfoBar = true,
                infoBarStyle = style,
                showSearchBar = false,
                showIconStrip = false,
                actionBarTopPx = 1900,
            )
            assertEquals(expectedTop, metrics.infoBarTopPx, "style=$style")
            assertEquals(
                RecentsChromeGeometry.infoBarTopPx(statusInset, density),
                metrics.infoBarTopPx,
                "style=$style",
            )
            assertTrue(metrics.infoBarBottomPx > metrics.infoBarTopPx)
            assertEquals(
                expectedTop + metrics.infoBarHeightPx,
                metrics.infoBarBottomPx,
                "style=$style",
            )
            assertTrue(
                metrics.contentTopPx >= metrics.infoBarBottomPx + 16,
                "style=$style",
            )
        }
        assertEquals(
            statusInset + 16,
            RecentsChromeGeometry.infoBarTopPx(statusInset, density),
        )
        assertEquals(0, RecentsChromeGeometry.infoBarTopPx(-5, 0f))
    }

    @Test
    fun `measured info bar height wins over style default`() {
        val metrics = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = true,
            infoBarStyle = RecentsInfoBarStyle.DASHBOARD_MINI,
            infoBarMeasuredHeightPx = 120,
            showSearchBar = true,
            showIconStrip = false,
            actionBarTopPx = 1900,
        )
        assertEquals(120, metrics.infoBarHeightPx)
        assertEquals(statusInset + 16 + 120 + 12, metrics.searchBarTopPx)
        assertEquals(
            RecentsChromeGeometry.searchBarHeightPx(density),
            metrics.searchBarHeightPx,
        )
        assertTrue(metrics.searchBarTopPx > metrics.infoBarBottomPx)
        assertEquals(
            metrics.searchBarTopPx + metrics.searchBarHeightPx + 16,
            metrics.contentTopPx,
        )
    }

    @Test
    fun `search bar sits at status bar when info bar is off and never overlaps`() {
        val withoutInfo = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = false,
            showSearchBar = true,
            showIconStrip = false,
            actionBarTopPx = 1900,
        )
        assertEquals(statusInset + 16, withoutInfo.searchBarTopPx)
        assertTrue(withoutInfo.infoBarHeightPx == 0)
        assertEquals(
            withoutInfo.searchBarTopPx + withoutInfo.searchBarHeightPx + 16,
            withoutInfo.contentTopPx,
        )

        val withInfo = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = true,
            infoBarStyle = RecentsInfoBarStyle.DASHBOARD_MINI,
            showSearchBar = true,
            showIconStrip = false,
            actionBarTopPx = 1900,
        )
        assertTrue(withInfo.searchBarTopPx > withInfo.infoBarBottomPx)
        assertTrue(withInfo.searchBarTopPx >= withoutInfo.searchBarTopPx)
        assertEquals(
            RecentsChromeGeometry.searchBarLeftPx(20, density),
            20 + 24,
        )
        assertEquals(
            RecentsChromeGeometry.searchBarRightMarginPx(30, density),
            30 + 24,
        )
    }

    @Test
    fun `content top without bars starts below status inset`() {
        val metrics = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = false,
            showSearchBar = false,
            showIconStrip = false,
            actionBarTopPx = 1900,
        )
        assertEquals(statusInset + 16, metrics.contentTopPx)
        assertEquals(1900 - 16, metrics.contentBottomPx)
        assertEquals(0, metrics.infoBarTopPx)
        assertEquals(0, metrics.searchBarTopPx)
    }

    @Test
    fun `icon strip and action bar both bound the card bottom`() {
        val withoutStrip = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = false,
            showSearchBar = false,
            showIconStrip = false,
            actionBarTopMarginPx = 64,
            actionBarHeightPx = 96,
        )
        val withStrip = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = false,
            showSearchBar = false,
            showIconStrip = true,
            actionBarTopMarginPx = 64,
            actionBarHeightPx = 96,
        )
        val stripTop = 2400 - (12 + navInset) - 96
        assertEquals(stripTop, 2252)
        assertEquals(2252 - 16 - 64 - 96, withStrip.contentBottomPx)
        assertEquals(2400 - navInset - 16 - 64 - 96, withoutStrip.contentBottomPx)
        assertTrue(withStrip.contentBottomPx < withoutStrip.contentBottomPx)

        // Measured action bar top is also supported for overlay content.
        val measuredAction = RecentsChromeGeometry.chromeMetrics(
            statusBarInsetPx = statusInset,
            navBarInsetPx = navInset,
            displayHeightPx = 2400,
            density = density,
            showInfoBar = false,
            showSearchBar = false,
            showIconStrip = true,
            actionBarTopPx = 1900,
        )
        assertTrue(measuredAction.contentBottomPx <= 1900 - 16)
        assertEquals(1900 - 16 - 8, measuredAction.contentBottomPx)
    }

    @Test
    fun `small and tall screens keep space for cards across all chrome combinations`() {
        val screens = listOf(1280 to 2.0f, 2400 to 2.625f)
        val styles = RecentsInfoBarStyle.entries
        for ((height, screenDensity) in screens) {
            for (showInfo in listOf(false, true)) {
                for (showSearch in listOf(false, true)) {
                    for (showStrip in listOf(false, true)) {
                        val style = if (showInfo) styles[(height + if (showSearch) 1 else 0) % styles.size]
                        else RecentsInfoBarStyle.MINIMAL
                        val metrics = RecentsChromeGeometry.chromeMetrics(
                            statusBarInsetPx = (24 * screenDensity).toInt(),
                            navBarInsetPx = (24 * screenDensity).toInt(),
                            displayHeightPx = height,
                            density = screenDensity,
                            showInfoBar = showInfo,
                            infoBarStyle = style,
                            showSearchBar = showSearch,
                            showIconStrip = showStrip,
                            actionBarTopMarginPx = (24 * screenDensity).toInt(),
                            actionBarHeightPx = (48 * screenDensity).toInt(),
                        )
                        val label =
                            "h=$height info=$showInfo search=$showSearch strip=$showStrip style=$style"
                        assertTrue(metrics.contentTopPx > 0, label)
                        assertTrue(metrics.contentBottomPx > metrics.contentTopPx, label)
                        assertTrue(
                            metrics.contentBottomPx <= height,
                            label,
                        )
                        if (showInfo) {
                            assertTrue(
                                metrics.infoBarTopPx >= (24 * screenDensity).toInt() + 9,
                                label,
                            )
                        }
                        if (showSearch) {
                            assertTrue(
                                metrics.contentTopPx >=
                                    metrics.searchBarTopPx + metrics.searchBarHeightPx + 8,
                                label,
                            )
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `task fit leaves fitting cards untouched and clears chrome on small screens`() {
        val unchanged = RecentsChromeGeometry.fitTaskRect(
            leftPx = 100,
            topPx = 400,
            rightPx = 900,
            bottomPx = 1700,
            contentTopPx = 300,
            contentBottomPx = 1800,
        )
        assertEquals(1f, unchanged.scale)
        assertEquals(0f, unchanged.translationYPx)
        assertEquals(400, unchanged.finalTopPx)
        assertEquals(1700, unchanged.finalBottomPx)

        val shiftedDown = RecentsChromeGeometry.fitTaskRect(
            leftPx = 100,
            topPx = 240,
            rightPx = 900,
            bottomPx = 1360,
            contentTopPx = 320,
            contentBottomPx = 1440,
        )
        assertEquals(1f, shiftedDown.scale)
        assertEquals(320, shiftedDown.finalTopPx)
        assertEquals(1360 + 80, shiftedDown.finalBottomPx)

        val scaled = RecentsChromeGeometry.fitTaskRect(
            leftPx = 100,
            topPx = 240,
            rightPx = 900,
            bottomPx = 1360,
            contentTopPx = 320,
            contentBottomPx = 1180,
        )
        assertTrue(scaled.scale < 1f)
        assertEquals(320, scaled.finalTopPx)
        assertEquals(1180, scaled.finalBottomPx)
        assertTrue(scaled.finalLeftPx >= 100)
        assertTrue(scaled.finalRightPx <= 900)
        assertEquals(
            (900 - 100).toFloat() * scaled.scale,
            (scaled.finalRightPx - scaled.finalLeftPx).toFloat(),
            1.5f,
        )
    }

    @Test
    fun `task fit clears info search and strip across screens and styles`() {
        val screens = listOf(1280 to 2.0f, 2400 to 2.625f)
        for ((height, screenDensity) in screens) {
            for (showInfo in listOf(false, true)) {
                for (showSearch in listOf(false, true)) {
                    for (showStrip in listOf(false, true)) {
                        val metrics = RecentsChromeGeometry.chromeMetrics(
                            statusBarInsetPx = (24 * screenDensity).toInt(),
                            navBarInsetPx = (24 * screenDensity).toInt(),
                            displayHeightPx = height,
                            density = screenDensity,
                            showInfoBar = showInfo,
                            infoBarStyle = RecentsInfoBarStyle.DASHBOARD_MINI,
                            showSearchBar = showSearch,
                            showIconStrip = showStrip,
                            actionBarTopMarginPx = (24 * screenDensity).toInt(),
                            actionBarHeightPx = (48 * screenDensity).toInt(),
                        )
                        val cardHeight = (height * 0.7f).toInt()
                        val cardTop = (height - cardHeight) / 2
                        val cardBottom = cardTop + cardHeight
                        val fit = RecentsChromeGeometry.fitTaskRect(
                            leftPx = 90,
                            topPx = cardTop,
                            rightPx = 990,
                            bottomPx = cardBottom,
                            contentTopPx = metrics.contentTopPx,
                            contentBottomPx = metrics.contentBottomPx,
                        )
                        val label =
                            "h=$height info=$showInfo search=$showSearch strip=$showStrip"
                        assertTrue(fit.finalTopPx >= metrics.contentTopPx, label)
                        assertTrue(fit.finalBottomPx <= metrics.contentBottomPx, label)
                        assertTrue(fit.scale <= 1f && fit.scale > 0f, label)
                        assertTrue(fit.finalBottomPx > fit.finalTopPx, label)
                    }
                }
            }
        }
    }

    @Test
    fun `adjustTaskRect is idempotent for all chrome combinations and taskbar clearance`() {
        val width = 1080
        val height = 2400
        val density = 2.625f
        val cardWidth = 756
        val cardHeight = 1680
        val left = (width - cardWidth) / 2
        val top = (height - cardHeight) / 2
        val right = left + cardWidth
        val bottom = top + cardHeight
        for (clearance in listOf(0, 240)) {
            for (showInfo in listOf(false, true)) {
                for (style in RecentsInfoBarStyle.entries) {
                    for (showSearch in listOf(false, true)) {
                        for (showStrip in listOf(false, true)) {
                            for ((actionsTop, actionsHeight) in listOf(0 to 0, 63 to 126)) {
                                val label = "clearance=$clearance info=$showInfo style=$style " +
                                    "search=$showSearch strip=$showStrip actions=$actionsTop/$actionsHeight"
                                val first = RecentsChromeGeometry.adjustTaskRect(
                                    leftPx = left,
                                    topPx = top,
                                    rightPx = right,
                                    bottomPx = bottom,
                                    displayHeightPx = height,
                                    statusBarInsetPx = 100,
                                    navBarInsetPx = 63,
                                    density = density,
                                    taskbarClearancePx = clearance,
                                    showInfoBar = showInfo,
                                    infoBarStyle = style,
                                    showSearchBar = showSearch,
                                    showIconStrip = showStrip,
                                    actionBarTopMarginPx = actionsTop,
                                    actionBarHeightPx = actionsHeight,
                                )
                                val second = RecentsChromeGeometry.adjustTaskRect(
                                    leftPx = first.finalLeftPx,
                                    topPx = first.finalTopPx,
                                    rightPx = first.finalRightPx,
                                    bottomPx = first.finalBottomPx,
                                    displayHeightPx = height,
                                    statusBarInsetPx = 100,
                                    navBarInsetPx = 63,
                                    density = density,
                                    taskbarClearancePx = clearance,
                                    showInfoBar = showInfo,
                                    infoBarStyle = style,
                                    showSearchBar = showSearch,
                                    showIconStrip = showStrip,
                                    actionBarTopMarginPx = actionsTop,
                                    actionBarHeightPx = actionsHeight,
                                )
                                assertEquals(first.finalLeftPx, second.finalLeftPx, label)
                                assertEquals(first.finalTopPx, second.finalTopPx, label)
                                assertEquals(first.finalRightPx, second.finalRightPx, label)
                                assertEquals(first.finalBottomPx, second.finalBottomPx, label)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun `all extras off without clearance leaves the upstream task rect unchanged`() {
        val fit = RecentsChromeGeometry.adjustTaskRect(
            leftPx = 162,
            topPx = 360,
            rightPx = 918,
            bottomPx = 2040,
            displayHeightPx = 2400,
            statusBarInsetPx = 100,
            navBarInsetPx = 63,
            density = 2.625f,
            taskbarClearancePx = 0,
            showInfoBar = false,
            showSearchBar = false,
            showIconStrip = false,
        )
        assertEquals(1f, fit.scale)
        assertEquals(0f, fit.translationYPx)
        assertEquals(162, fit.finalLeftPx)
        assertEquals(360, fit.finalTopPx)
        assertEquals(918, fit.finalRightPx)
        assertEquals(2040, fit.finalBottomPx)
    }

    @Test
    fun `adjustTaskRect keeps the upstream aspect ratio within one pixel`() {
        val width = 1080
        val height = 2400
        val density = 2.625f
        val cardWidth = 756
        val cardHeight = 1680
        val left = (width - cardWidth) / 2
        val top = (height - cardHeight) / 2
        val right = left + cardWidth
        val bottom = top + cardHeight
        for (clearance in listOf(0, 240)) {
            for (showInfo in listOf(false, true)) {
                for (style in RecentsInfoBarStyle.entries) {
                    for (showSearch in listOf(false, true)) {
                        for (showStrip in listOf(false, true)) {
                            val label = "clearance=$clearance info=$showInfo style=$style " +
                                "search=$showSearch strip=$showStrip"
                            val fit = RecentsChromeGeometry.adjustTaskRect(
                                leftPx = left,
                                topPx = top,
                                rightPx = right,
                                bottomPx = bottom,
                                displayHeightPx = height,
                                statusBarInsetPx = 100,
                                navBarInsetPx = 63,
                                density = density,
                                taskbarClearancePx = clearance,
                                showInfoBar = showInfo,
                                infoBarStyle = style,
                                showSearchBar = showSearch,
                                showIconStrip = showStrip,
                                actionBarTopMarginPx = 63,
                                actionBarHeightPx = 126,
                            )
                            val expectedWidth = cardWidth * fit.scale
                            val expectedHeight = cardHeight * fit.scale
                            val actualWidth = fit.finalRightPx - fit.finalLeftPx
                            val actualHeight = fit.finalBottomPx - fit.finalTopPx
                            assertTrue(abs(actualWidth - expectedWidth) <= 1f, label)
                            assertTrue(abs(actualHeight - expectedHeight) <= 1f, label)
                        }
                    }
                }
            }
        }
    }
}
