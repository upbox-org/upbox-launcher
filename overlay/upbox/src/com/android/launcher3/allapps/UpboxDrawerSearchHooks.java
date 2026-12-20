// upbox: app drawer search bar, header and device-management hooks.
// Lives in the launcher3 allapps package so the upstream hooks stay one line each.
package com.android.launcher3.allapps;

import android.content.Context;
import android.view.View;
import android.widget.Button;

import app.lawnchair.font.FontManager;
import app.lawnchair.preferences2.PreferenceCacheExtensionsKt;
import app.lawnchair.preferences2.PreferenceManager2;
import app.upbox.drawer.DrawerLayoutHooks;
import app.upbox.drawer.DrawerSearchBarPreferences;
import com.android.launcher3.R;

public final class UpboxDrawerSearchHooks {
    private UpboxDrawerSearchHooks() {
    }

    public static boolean isSearchBarAtBottom(ActivityAllAppsContainerView<?> view) {
        return !PreferenceCacheExtensionsKt.firstCached(
                        PreferenceManager2.getInstance(view.getContext()).getHideAppDrawerSearchBar())
                && !view.isSearchBarFloating()
                && DrawerSearchBarPreferences.drawerSearchBarAtBottom(view.getContext());
    }

    public static boolean configureDeviceManagementTabs(ActivityAllAppsContainerView<?> view) {
        if (view.mActivityContext.getStringCache() == null) {
            return true;
        }
        Context context = view.getContext();
        Button personalTab = view.findViewById(R.id.tab_personal);
        if (personalTab != null) {
            personalTab.setText(R.string.all_apps_personal_tab);
            personalTab.setAllCaps(false);
            FontManager.INSTANCE.get(context).setCustomFont(personalTab, R.id.font_button);
        }
        Button workTab = view.findViewById(R.id.tab_work);
        if (workTab != null) {
            workTab.setText(R.string.all_apps_work_tab);
            workTab.setAllCaps(false);
            FontManager.INSTANCE.get(context).setCustomFont(workTab, R.id.font_button);
        }
        return true;
    }

    public static void prepareSearchTransition(FloatingHeaderView header) {
        header.setFloatingRowsCollapsed(true);
        header.setVisibility(header.usingTabs() ? View.VISIBLE : View.GONE);
        header.maybeSetTabVisibility(View.VISIBLE);
    }

    public static void scrollAdapterToTop(AllAppsRecyclerView rv, Context context) {
        if (PreferenceCacheExtensionsKt.firstCached(
                PreferenceManager2.getInstance(context).getRememberPosition())) {
            rv.scrollToPosition(0);
        } else {
            rv.scrollToTop();
        }
    }

    public static boolean needsWorkUtilityPadding(
            ActivityAllAppsContainerView<?> view,
            ActivityAllAppsContainerView<?>.AdapterHolder holder,
            boolean isWork) {
        return isWork || UpboxDrawerOrgHooks.usesWorkUtility(view, holder);
    }

    /** Always lets the overlay handle the bottom-bar state. */
    public static boolean usesBottomBar() {
        return true;
    }

    public static int tabsMarginTop(Context context) {
        return context.getResources().getDimensionPixelSize(R.dimen.all_apps_tabs_margin_top);
    }

    public static int tabHeight(Context context) {
        return context.getResources().getDimensionPixelSize(R.dimen.all_apps_header_pill_height);
    }

    public static void clipPinnedRows(FloatingHeaderRow[] rows, int paddingTop,
            int rowTranslationY, Context context) {
        int clipTop = app.upbox.drawer.DrawerGeometry.floatingRowsClipTop(
                true, paddingTop, rowTranslationY, tabHeight(context));
        android.graphics.Rect rowClip = clipTop > 0
                ? new android.graphics.Rect(0, clipTop, Integer.MAX_VALUE, Integer.MAX_VALUE)
                : null;
        for (FloatingHeaderRow row : rows) {
            View rowView = row instanceof View
                    ? (View) row
                    : row instanceof PluginHeaderRow
                            ? ((PluginHeaderRow) row).mView : null;
            if (rowView != null) {
                rowView.setClipBounds(rowClip);
            }
        }
    }
}
