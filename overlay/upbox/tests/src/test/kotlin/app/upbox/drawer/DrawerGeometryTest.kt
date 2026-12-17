// upbox: JVM tests for the app drawer search bar layout math.
package app.upbox.drawer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DrawerGeometryTest {
    private val contentTop = 120
    private val searchBarTop = 80
    private val searchBarHeight = 180
    private val headerGap = 18
    private val navBarInset = 60
    private val navBarScrim = 0
    private val pauseBaseMargin = 66

    @Test
    fun headerTopStaysBelowTheStatusBarWithTheBarAtTheBottom() {
        for (workProfile in booleanArrayOf(false, true)) {
            for (keyboardOpen in booleanArrayOf(false, true)) {
                assertEquals(
                    contentTop,
                    DrawerGeometry.headerTop(
                        true,
                        workProfile,
                        keyboardOpen,
                        contentTop,
                        searchBarTop,
                        searchBarHeight,
                        headerGap,
                    ),
                )
            }
        }
    }

    @Test
    fun headerTopStaysBelowTheSearchFieldWithTheBarOnTop() {
        for (workProfile in booleanArrayOf(false, true)) {
            for (keyboardOpen in booleanArrayOf(false, true)) {
                assertEquals(
                    searchBarTop + searchBarHeight + headerGap,
                    DrawerGeometry.headerTop(
                        false,
                        workProfile,
                        keyboardOpen,
                        contentTop,
                        searchBarTop,
                        searchBarHeight,
                        headerGap,
                    ),
                )
            }
        }
    }

    @Test
    fun listBottomPaddingLeavesRoomForTheBottomBar() {
        for (workProfile in booleanArrayOf(false, true)) {
            for (keyboardOpen in booleanArrayOf(false, true)) {
                assertEquals(
                    navBarInset,
                    DrawerGeometry.listBottomPadding(
                        false,
                        workProfile,
                        keyboardOpen,
                        navBarInset,
                        navBarScrim,
                        searchBarHeight,
                        headerGap,
                    ),
                )
                assertEquals(
                    navBarInset + searchBarHeight + headerGap,
                    DrawerGeometry.listBottomPadding(
                        true,
                        workProfile,
                        keyboardOpen,
                        navBarInset,
                        navBarScrim,
                        searchBarHeight,
                        headerGap,
                    ),
                )
            }
        }
    }

    @Test
    fun listBottomPaddingUsesTheNavBarScrimWhenItIsTaller() {
        assertEquals(
            90 + searchBarHeight + headerGap,
            DrawerGeometry.listBottomPadding(
                true,
                true,
                false,
                navBarInset,
                90,
                searchBarHeight,
                headerGap,
            ),
        )
    }

    @Test
    fun pauseButtonKeepsItsGapAboveTheBottomBar() {
        for (keyboardOpen in booleanArrayOf(false, true)) {
            assertEquals(
                pauseBaseMargin,
                DrawerGeometry.workButtonBottomMargin(
                    true,
                    false,
                    keyboardOpen,
                    pauseBaseMargin,
                    searchBarHeight,
                    headerGap,
                ),
            )
            assertEquals(
                pauseBaseMargin + searchBarHeight + headerGap,
                DrawerGeometry.workButtonBottomMargin(
                    true,
                    true,
                    keyboardOpen,
                    pauseBaseMargin,
                    searchBarHeight,
                    headerGap,
                ),
            )
        }
    }

    @Test
    fun pauseButtonHasNoMarginWithoutAWorkProfile() {
        for (keyboardOpen in booleanArrayOf(false, true)) {
            assertEquals(
                0,
                DrawerGeometry.workButtonBottomMargin(
                    false,
                    true,
                    keyboardOpen,
                    pauseBaseMargin,
                    searchBarHeight,
                    headerGap,
                ),
            )
        }
    }

    @Test
    fun bottomBarRidesAboveTheKeyboardWithoutCountingTheNavBarTwice() {
        assertEquals(0, DrawerGeometry.searchBarTranslationY(false, 800, navBarInset))
        assertEquals(-(800 - navBarInset), DrawerGeometry.searchBarTranslationY(true, 800, navBarInset))
        assertEquals(0, DrawerGeometry.searchBarTranslationY(true, 40, navBarInset))
        assertEquals(0, DrawerGeometry.searchBarTranslationY(true, 0, navBarInset))
    }

    @Test
    fun topSearchBarKeepsItsPositionForEveryKeyboardInset() {
        for (ime in intArrayOf(0, 40, 800, 1600)) {
            for (nav in intArrayOf(0, 40, navBarInset)) {
                assertEquals(
                    0,
                    DrawerGeometry.searchBarTranslationY(false, ime, nav),
                    "ime=$ime nav=$nav",
                )
            }
        }
    }

    @Test
    fun pinnedTabsStayAtTheHeaderTopForEveryScrollPositionInTopAndBottomMode() {
        val padding = 11
        val rows = 291
        val margin = 11
        val tabLayoutTop = padding + rows + margin
        // The same pinned rule applies whether the search bar is on top or at the bottom.
        for (searchBarAtBottom in booleanArrayOf(false, true)) {
            val tabsPinned = true
            for (scroll in intArrayOf(0, -1, -37, -174, -313, -2000)) {
                assertEquals(
                    -tabLayoutTop,
                    DrawerGeometry.tabsTranslationY(tabsPinned, scroll, tabLayoutTop),
                    "bottom=$searchBarAtBottom scroll=$scroll",
                )
            }
        }
    }

    @Test
    fun hiddenTabBarNeverPinsRowsAndMatchesHeaderGridPadding() {
        val padding = 11
        val rows = 291
        val margin = 11
        val bottomAdjust = 11
        val tabHeight = 126
        assertTrue(DrawerGeometry.effectiveTabsPinned(true, true).not())
        assertTrue(DrawerGeometry.effectiveTabsPinned(true, false))
        assertTrue(DrawerGeometry.effectiveTabsPinned(false, false).not())
        val pinned = DrawerGeometry.effectiveTabsPinned(true, true)
        for (scroll in intArrayOf(0, -1, -37, -174, -313)) {
            val rowTranslation = DrawerGeometry.floatingRowsTranslationY(
                pinned,
                scroll,
                padding,
                margin,
                tabHeight,
            )
            assertEquals(scroll, rowTranslation)
            val recentsBottom = padding + rowTranslation + rows
            val gridTop = DrawerGeometry.gridTopPadding(
                true,
                rows,
                padding,
                bottomAdjust,
                margin,
            )
            assertEquals(rows + padding, gridTop)
            assertTrue(recentsBottom <= gridTop, "scroll=$scroll bottom=$recentsBottom top=$gridTop")
        }
    }

    @Test
    fun shownTabBarKeepsPinnedRowsAboveTheGridPadding() {
        val padding = 11
        val rows = 291
        val margin = 11
        val bottomAdjust = 11
        val tabHeight = 126
        val pagedViewTopPadding = 21
        val pinned = DrawerGeometry.effectiveTabsPinned(true, false)
        assertTrue(pinned)
        for (scroll in intArrayOf(0, -37, -174, -313)) {
            val rowTranslation = DrawerGeometry.floatingRowsTranslationY(
                pinned,
                scroll,
                padding,
                margin,
                tabHeight,
            )
            val recentsBottom = padding + rowTranslation + rows
            // The paged view starts below the tab bar and pads its list from the header.
            val gridFirstTop = tabHeight + pagedViewTopPadding + DrawerGeometry.gridTopPadding(
                false,
                rows,
                padding,
                bottomAdjust,
                margin,
            ) + scroll
            assertTrue(recentsBottom <= gridFirstTop, "scroll=$scroll bottom=$recentsBottom top=$gridFirstTop")
        }
    }

    @Test
    fun unpinnedTabsKeepTheStockScrollTranslation() {
        for (scroll in intArrayOf(0, -1, -37, -313, -2000)) {
            assertEquals(
                scroll,
                DrawerGeometry.tabsTranslationY(false, scroll, 313),
            )
        }
    }

    @Test
    fun pinnedFloatingRowsStartBelowThePinnedTabsAndCollapseUpward() {
        val padding = 11
        val margin = 11
        val tabHeight = 126
        val rowsAtRest = tabHeight + margin - padding
        assertEquals(
            rowsAtRest,
            DrawerGeometry.floatingRowsTranslationY(true, 0, padding, margin, tabHeight),
        )
        // The row top relative to the header is padding + translation = tab height + margin.
        assertEquals(
            tabHeight + margin,
            padding + DrawerGeometry.floatingRowsTranslationY(true, 0, padding, margin, tabHeight),
        )
        // Scrolling moves the rows up; at full collapse they are above the header top.
        assertEquals(
            rowsAtRest - 200,
            DrawerGeometry.floatingRowsTranslationY(true, -200, padding, margin, tabHeight),
        )
        assertTrue(
            padding + DrawerGeometry.floatingRowsTranslationY(true, -313, padding, margin, tabHeight) < 0,
        )
    }

    @Test
    fun unpinnedFloatingRowsKeepTheStockScrollTranslation() {
        for (scroll in intArrayOf(0, -1, -37, -313, -2000)) {
            assertEquals(
                scroll,
                DrawerGeometry.floatingRowsTranslationY(false, scroll, 11, 11, 126),
            )
        }
    }

    @Test
    fun partialTopRowSnapsBackDownByItsClippedOffset() {
        assertEquals(0, DrawerGeometry.rowSnapScrollDelta(0))
        assertEquals(0, DrawerGeometry.rowSnapScrollDelta(1))
        assertEquals(0, DrawerGeometry.rowSnapScrollDelta(334))
        assertEquals(-1, DrawerGeometry.rowSnapScrollDelta(-1))
        assertEquals(-140, DrawerGeometry.rowSnapScrollDelta(-140))
    }

    @Test
    fun listAtTopShowsFullRecentsRow() {
        val padding = 11
        val rows = 291
        val margin = 11
        val tabHeight = 126
        val maxTranslation = rows + margin + padding
        val rowTranslation = DrawerGeometry.floatingRowsTranslationY(
            true,
            0,
            padding,
            margin,
            tabHeight,
        )
        // Stale saved positions (Remember scroll position) do not change the settled state at top.
        val headerTranslation = DrawerGeometry.headerTranslationY(
            DrawerGeometry.settledHeaderTranslationY(0, maxTranslation),
            maxTranslation,
        )
        assertEquals(0, headerTranslation)
        assertEquals(
            false,
            DrawerGeometry.floatingRowsScrolledOut(false, 0, headerTranslation, padding),
        )
        assertEquals(tabHeight + margin, padding + rowTranslation)
        // Clip top 0 means the complete recents row is visible (no clip bounds).
        assertEquals(
            0,
            DrawerGeometry.floatingRowsClipTop(true, padding, rowTranslation, tabHeight),
        )
    }

    @Test
    fun afterSnapRecentsRowStateMatchesSettledOffset() {
        val padding = 11
        val rows = 291
        val margin = 11
        val tabHeight = 126
        val maxTranslation = rows + margin + padding
        val scrolledOffset = 342
        val firstRowTop = maxTranslation - scrolledOffset
        val snapDelta = DrawerGeometry.rowSnapScrollDelta(firstRowTop)
        val settledOffset = scrolledOffset + snapDelta
        assertEquals(maxTranslation, settledOffset)

        val headerTranslation = DrawerGeometry.headerTranslationY(
            DrawerGeometry.settledHeaderTranslationY(settledOffset, maxTranslation),
            maxTranslation,
        )
        assertEquals(-maxTranslation, headerTranslation)
        val rowTranslation = DrawerGeometry.floatingRowsTranslationY(
            true,
            headerTranslation,
            padding,
            margin,
            tabHeight,
        )
        assertEquals(
            -settledOffset + tabHeight + margin - padding,
            rowTranslation,
        )
        assertEquals(
            false,
            DrawerGeometry.floatingRowsScrolledOut(
                false,
                headerTranslation,
                headerTranslation,
                padding,
            ),
        )
        // The snapped row is fully clipped below the pinned tabs at this offset.
        assertTrue(
            DrawerGeometry.floatingRowsClipTop(true, padding, rowTranslation, tabHeight) >= rows,
        )
    }
}
