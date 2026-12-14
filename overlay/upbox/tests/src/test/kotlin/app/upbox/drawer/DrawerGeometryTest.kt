// upbox: JVM tests for the app drawer search bar layout math.
package app.upbox.drawer

import kotlin.test.Test
import kotlin.test.assertEquals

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
}
