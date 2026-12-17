// upbox: layout math for the app drawer search bar, ported from Fugueti Launcher
// (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005, GPL-3.0-or-later.
// This file has no Android dependencies so the JVM tests can exercise it.
package app.upbox.drawer;

public final class DrawerGeometry {
    private DrawerGeometry() {
    }

    /**
     * Y of the header top in drawer content coordinates.
     *
     * <p>With the bar at the bottom, the header starts at the content top, which the drawer
     * already padding-inset below the status bar. With the bar on top, stock positions the header
     * below the search field.
     */
    public static int headerTop(
            boolean searchBarAtBottom,
            boolean hasWorkProfile,
            boolean keyboardOpen,
            int contentTopInset,
            int searchBarTop,
            int searchBarHeight,
            int headerGap) {
        return searchBarAtBottom
                ? contentTopInset
                : searchBarTop + searchBarHeight + headerGap;
    }

    /** Bottom padding of the app lists, so the last row can scroll above the search bar. */
    public static int listBottomPadding(
            boolean searchBarAtBottom,
            boolean hasWorkProfile,
            boolean keyboardOpen,
            int navBarInset,
            int navBarScrimHeight,
            int searchBarHeight,
            int searchBarGap) {
        int base = Math.max(navBarInset, navBarScrimHeight);
        return searchBarAtBottom ? base + searchBarHeight + searchBarGap : base;
    }

    /**
     * Bottom margin of the "Pause work apps" button. The button keeps its normal gap above the
     * search bar. The keyboard does not change the margin: the button and the search bar both
     * translate with the IME.
     */
    public static int workButtonBottomMargin(
            boolean hasWorkProfile,
            boolean searchBarAtBottom,
            boolean keyboardOpen,
            int baseMargin,
            int searchBarHeight,
            int searchBarGap) {
        if (!hasWorkProfile) {
            return 0;
        }
        return searchBarAtBottom ? baseMargin + searchBarHeight + searchBarGap : baseMargin;
    }

    /** Translation that lifts a bottom search bar above the keyboard. */
    public static int searchBarTranslationY(
            boolean searchBarAtBottom,
            int imeInset,
            int navBarInset) {
        return searchBarAtBottom ? -Math.max(0, imeInset - navBarInset) : 0;
    }

    /**
     * Translation of the Personal/Work tab bar. With pinned tabs (top and bottom search bar
     * layouts with a work profile) the tabs stay directly below the search bar at the top of the
     * header for every scroll position. Without tabs they keep stock's scroll translation.
     */
    public static int tabsTranslationY(
            boolean tabsPinned,
            int scrollTranslation,
            int tabLayoutTop) {
        return tabsPinned ? -tabLayoutTop : scrollTranslation;
    }

    /** Hidden tabs are never pinned, even when the search bar sits at the bottom. */
    public static boolean effectiveTabsPinned(boolean tabsPinned, boolean tabsHidden) {
        return tabsPinned && !tabsHidden;
    }

    /**
     * Translation of the floating rows (recent apps, divider). With pinned tabs they start below
     * the tabs and then collapse upward behind them like stock; without tabs they keep stock's
     * scroll translation.
     */
    public static int floatingRowsTranslationY(
            boolean tabsPinned,
            int scrollTranslation,
            int headerPaddingTop,
            int tabsMarginTop,
            int tabHeight) {
        return tabsPinned
                ? scrollTranslation + tabHeight + tabsMarginTop - headerPaddingTop
                : scrollTranslation;
    }

    /**
     * Top padding of the app grid below the header. Without tabs the header rows end at the
     * header padding plus floating row height; with tabs the tabs margin and bottom adjustment
     * also reserve space. Matches FloatingHeaderView.getMaxTranslation().
     */
    public static int gridTopPadding(
            boolean tabsHidden,
            int floatingRowsHeight,
            int headerPaddingTop,
            int tabsAdditionalPaddingBottom,
            int tabsMarginTop) {
        if (tabsHidden) {
            return floatingRowsHeight + headerPaddingTop;
        }
        return floatingRowsHeight + tabsAdditionalPaddingBottom + tabsMarginTop;
    }

    /**
     * Scroll delta that keeps the first visible app row whole when the list comes to rest. A row
     * clipped at the top of the list (negative top) is moved back down by its own top offset;
     * offsets at or below the top boundary need no correction.
     */
    public static int rowSnapScrollDelta(int firstVisibleRowTop) {
        return firstVisibleRowTop < 0 ? firstVisibleRowTop : 0;
    }

    /** Header translation at a settled list offset, clamped to the maximum collapse. */
    public static int settledHeaderTranslationY(int listOffset, int maxTranslation) {
        return -Math.min(Math.max(listOffset, 0), maxTranslation);
    }

    /** Clamps the header translation against the maximum collapse. */
    public static int headerTranslationY(int translationY, int maxTranslation) {
        return Math.max(translationY, -maxTranslation);
    }

    /** Whether the floating rows are fully scrolled out and should be hidden. */
    public static boolean floatingRowsScrolledOut(
            boolean floatingRowsCollapsed,
            int uncappedTranslationY,
            int headerTranslationY,
            int headerPaddingTop) {
        return floatingRowsCollapsed
                || uncappedTranslationY < headerTranslationY - headerPaddingTop;
    }

    /** Top clip of the floating rows below pinned tabs; zero means the full row is visible. */
    public static int floatingRowsClipTop(
            boolean tabsPinned,
            int headerPaddingTop,
            int rowTranslationY,
            int tabHeight) {
        if (!tabsPinned) {
            return 0;
        }
        int rowTop = headerPaddingTop + rowTranslationY;
        return Math.max(0, tabHeight - rowTop);
    }
}
