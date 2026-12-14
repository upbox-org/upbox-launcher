// upbox: app drawer layout hooks for the bottom search bar. The policy lives here so the
// upstream files only need one call each.
package app.upbox.drawer;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.widget.RelativeLayout;

import androidx.recyclerview.widget.RecyclerView;

import com.android.launcher3.BuildConfig;
import com.android.launcher3.R;
import com.android.launcher3.views.ActivityContext;

public final class DrawerLayoutHooks {
    private static final String TAG = "UpboxDrawer";

    private DrawerLayoutHooks() {
    }

    /**
     * Debug-only scroll trace for the emulator evidence. Release builds drop this at runtime and
     * the string concatenation is only reached in a debug build.
     */
    public static void logHeaderScroll(
            View header, View tabs, int translationY, float alpha) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        int tabTop = header.getTop() + tabs.getTop() + Math.round(tabs.getTranslationY());
        Log.d(TAG, "scroll headerTop=" + header.getTop()
                + " tabsTop=" + tabTop
                + " translationY=" + translationY
                + " alpha=" + alpha);
    }

    /** Room the bottom search bar takes above the navigation bar. */
    public static int searchBarSpace(Context context) {
        return dimension(context, R.dimen.search_box_container_height)
                + dimension(context, R.dimen.upbox_drawer_search_bar_gap);
    }

    /** Pins the search bar to the bottom and keeps the fast scroller above it. */
    public static void applySearchBarAtBottom(
            View searchContainer, View fastScroller, boolean atBottom, int navBarInset) {
        if (searchContainer.getLayoutParams() instanceof RelativeLayout.LayoutParams searchParams) {
            if (atBottom) {
                searchParams.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
            } else {
                searchParams.removeRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
            }
        }
        if (fastScroller.getLayoutParams() instanceof RelativeLayout.LayoutParams scrollerParams) {
            scrollerParams.bottomMargin = atBottom
                    ? navBarInset + searchBarSpace(searchContainer.getContext())
                    : 0;
        }
    }

    /**
     * Anchor at the top instead of below the search container. The XML {@code layout_below}
     * anchor would otherwise leave the header (and the tabs inside it) at the bottom bar.
     */
    public static void positionHeaderAtTop(View header) {
        if (!(header.getLayoutParams() instanceof RelativeLayout.LayoutParams params)) {
            return;
        }
        params.removeRule(RelativeLayout.BELOW);
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.topMargin = 0;
    }

    /** Bottom padding of the app lists for the current search bar position. */
    public static int listBottomPadding(
            View drawer, int navBarInset, int navBarScrimHeight, boolean atBottom) {
        Context context = drawer.getContext();
        return DrawerGeometry.listBottomPadding(
                atBottom,
                false,
                false,
                navBarInset,
                navBarScrimHeight,
                dimension(context, R.dimen.search_box_container_height),
                dimension(context, R.dimen.upbox_drawer_search_bar_gap));
    }

    /** Bottom margin of the "Pause work apps" button for the current search bar position. */
    public static int workButtonBottomMargin(
            Context context, int baseMargin, boolean atBottom) {
        return DrawerGeometry.workButtonBottomMargin(
                true,
                atBottom,
                false,
                baseMargin,
                dimension(context, R.dimen.search_box_container_height),
                dimension(context, R.dimen.upbox_drawer_search_bar_gap));
    }

    /**
     * With the search bar on top, keeps the first visible app row whole when the list stops.
     * The bottom-bar mode keeps stock's free scroll position.
     */
    public static void snapTopRow(RecyclerView list) {
        if (list.getChildCount() == 0) {
            return;
        }
        if (ActivityContext.lookupContext(list.getContext())
                .getAppsView().isSearchBarAtBottom()) {
            return;
        }
        View first = null;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child.getBottom() > 0 && (first == null || child.getTop() < first.getTop())) {
                first = child;
            }
        }
        if (first == null) {
            return;
        }
        int dy = DrawerGeometry.rowSnapScrollDelta(first.getTop());
        if (dy != 0) {
            list.smoothScrollBy(0, dy);
        }
    }

    private static int dimension(Context context, int resId) {
        return context.getResources().getDimensionPixelSize(resId);
    }
}
