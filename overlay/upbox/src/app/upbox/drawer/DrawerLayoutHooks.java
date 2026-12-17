// upbox: app drawer layout hooks for the bottom search bar. The policy lives here so the
// upstream files only need one call each.
package app.upbox.drawer;

import android.content.Context;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;

import androidx.recyclerview.widget.RecyclerView;

import com.android.launcher3.BuildConfig;
import com.android.launcher3.R;
import com.android.launcher3.allapps.AllAppsRecyclerView;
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
            View header, View tabs, int offset, String event, int translationY, float alpha,
            boolean collapsed, int snappedScrolledY, int maxTranslation, boolean rowsCollapsed) {
        if (!BuildConfig.DEBUG) {
            return;
        }
        int tabTop = header.getTop() + tabs.getTop() + Math.round(tabs.getTranslationY());
        View recents = findChildBySimpleName(header, "PredictionRowView");
        String recentsTranslationY = recents == null
                ? "none" : Float.toString(recents.getTranslationY());
        String recentsAlpha = recents == null ? "none" : Float.toString(recents.getAlpha());
        String recentsVisibility = recents == null
                ? "none" : visibilityName(recents.getVisibility());
        String recentsClip = recents == null
                ? "none" : String.valueOf(recents.getClipBounds());
        String recentsHeight = recents == null ? "none" : Integer.toString(recents.getHeight());
        StringBuilder line = new StringBuilder("scroll event=" + event)
                .append(" offset=").append(offset)
                .append(" headerTop=").append(header.getTop())
                .append(" tabsTop=").append(tabTop)
                .append(" translationY=").append(translationY)
                .append(" alpha=").append(alpha)
                .append(" collapsed=").append(collapsed)
                .append(" snappedScrolledY=").append(snappedScrolledY)
                .append(" maxTranslation=").append(maxTranslation)
                .append(" rowsCollapsed=").append(rowsCollapsed)
                .append(" recentsTranslationY=").append(recentsTranslationY)
                .append(" recentsAlpha=").append(recentsAlpha)
                .append(" recentsVisibility=").append(recentsVisibility)
                .append(" recentsClip=").append(recentsClip)
                .append(" recentsHeight=").append(recentsHeight);
        appendBounds(line, header, tabs);
        Log.d(TAG, line.toString());
    }

    /** Debug-only state/bounds trace on search open/close and page changes. */
    public static void logHeaderState(View header, String event) {
        if (!BuildConfig.DEBUG || header == null) {
            return;
        }
        logHeaderStateNow(header, event);
        header.post(() -> {
            if (header.isAttachedToWindow()) {
                logHeaderStateNow(header, event + "-post");
            }
        });
    }

    private static void logHeaderStateNow(View header, String event) {
        View tabs = header.findViewById(R.id.tabs);
        StringBuilder line = new StringBuilder("state event=").append(event);
        appendBounds(line, header, tabs);
        Log.d(TAG, line.toString());
    }

    private static void appendBounds(StringBuilder line, View header, View tabs) {
        int[] loc = new int[2];
        header.getLocationOnScreen(loc);
        line.append(" headerScreenTop=").append(loc[1])
                .append(" headerScreenBottom=").append(loc[1] + header.getHeight())
                .append(" headerVisibility=").append(visibilityName(header.getVisibility()))
                .append(" headerAlpha=").append(header.getAlpha());
        View recents = findChildBySimpleName(header, "PredictionRowView");
        int recentsTop = -1;
        int recentsBottom = -1;
        boolean recentsDrawn = false;
        if (recents != null) {
            recents.getLocationOnScreen(loc);
            recentsTop = loc[1];
            recentsBottom = loc[1] + recents.getHeight();
            recentsDrawn = header.getVisibility() == View.VISIBLE
                    && header.isShown()
                    && recents.getVisibility() == View.VISIBLE
                    && recents.isShown()
                    && recents.getAlpha() > 0.01f
                    && header.getAlpha() > 0.01f;
        }
        AllAppsRecyclerView rv = findVisibleAppsRecyclerView((View) header.getParent());
        int gridFirstTop = -1;
        int gridFirstBottom = -1;
        String gridFirstClass = "none";
        if (rv != null && rv.getChildCount() > 0) {
            View first = rv.getChildAt(0);
            first.getLocationOnScreen(loc);
            gridFirstTop = loc[1];
            gridFirstBottom = loc[1] + first.getHeight();
            gridFirstClass = first.getClass().getSimpleName();
        }
        boolean overlap = recentsDrawn && gridFirstTop >= 0 && recentsBottom > gridFirstTop;
        line.append(" recentsTop=").append(recentsTop)
                .append(" recentsBottom=").append(recentsBottom)
                .append(" recentsDrawn=").append(recentsDrawn)
                .append(" gridRv=").append(rv == null ? "none" : rv.getClass().getSimpleName() + "@" + rv.getId())
                .append(" gridFirstTop=").append(gridFirstTop)
                .append(" gridFirstBottom=").append(gridFirstBottom)
                .append(" gridFirstClass=").append(gridFirstClass)
                .append(" gridPaddingTop=").append(rv == null ? -1 : rv.getPaddingTop())
                .append(" gridScrollOffset=").append(rv == null ? -1 : rv.computeVerticalScrollOffset())
                .append(" gridRvTop=").append(rv == null ? -1 : screenTop(rv))
                .append(" overlap=").append(overlap);
        if (tabs != null) {
            boolean tabsGone = tabs.getVisibility() == View.GONE;
            int tabsCount = tabs instanceof ViewGroup group ? group.getChildCount() : -1;
            line.append(" tabsHeight=").append(tabsGone ? 0 : tabs.getHeight())
                    .append(" tabsVisibility=").append(visibilityName(tabs.getVisibility()))
                    .append(" tabsCount=").append(tabsCount)
                    .append(" tabsScreenTop=").append(screenTop(tabs))
                    .append(" tabsTranslationY=").append(tabs.getTranslationY());
        }
    }

    private static int screenTop(View view) {
        int[] loc = new int[2];
        view.getLocationOnScreen(loc);
        return loc[1];
    }

    private static AllAppsRecyclerView findVisibleAppsRecyclerView(View view) {
        if (view == null) {
            return null;
        }
        if (view instanceof AllAppsRecyclerView rv) {
            if (rv.isShown() && rv.getVisibility() == View.VISIBLE && rv.getChildCount() > 0) {
                return rv;
            }
        }
        if (view instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                AllAppsRecyclerView found = findVisibleAppsRecyclerView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View findChildBySimpleName(View parent, String simpleName) {
        if (!(parent instanceof android.view.ViewGroup group)) {
            return null;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (simpleName.equals(child.getClass().getSimpleName())) {
                return child;
            }
        }
        return null;
    }

    private static String visibilityName(int visibility) {
        switch (visibility) {
            case View.VISIBLE:
                return "VISIBLE";
            case View.INVISIBLE:
                return "INVISIBLE";
            case View.GONE:
                return "GONE";
            default:
                return Integer.toString(visibility);
        }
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
