// upbox: Android binding for app tags, custom drawer tabs and the mixed personal/work list.
// Lives in the launcher3 allapps package so the upstream hooks stay one line each.
package com.android.launcher3.allapps;

import static com.android.launcher3.allapps.ActivityAllAppsContainerView.AdapterHolder.MAIN;
import static com.android.launcher3.allapps.ActivityAllAppsContainerView.AdapterHolder.SEARCH;
import static com.android.launcher3.allapps.ActivityAllAppsContainerView.AdapterHolder.WORK;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

import app.lawnchair.LawnchairLauncher;
import app.lawnchair.font.FontManager;
import app.lawnchair.theme.color.tokens.ColorStateListTokens;
import app.lawnchair.theme.drawable.DrawableTokens;
import app.upbox.drawer.UpboxDrawerOrgPrefs;
import app.upbox.drawer.model.CustomTab;
import app.upbox.drawer.model.DrawerApp;
import app.upbox.drawer.model.DrawerOrgConfig;
import app.upbox.drawer.model.DrawerTab;
import app.upbox.drawer.model.DrawerTabFilter;
import app.upbox.drawer.model.DrawerTabKind;
import app.upbox.drawer.model.DrawerTabs;
import app.upbox.drawer.model.DrawerTabsConfig;
import app.upbox.drawer.model.WorkProfileDisplayState;
import app.upbox.drawer.model.WorkUtilityPolicy;
import com.android.launcher3.LauncherFiles;
import com.android.launcher3.R;
import com.android.launcher3.model.data.AppInfo;
import com.android.launcher3.model.data.ItemInfo;
import com.android.launcher3.util.LockedUserState;
import com.android.launcher3.workprofile.PersonalWorkSlidingTabStrip;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

public final class UpboxDrawerOrgHooks {
    private static final String TAG = "UpboxDrawerOrg";

    private static final Map<ActivityAllAppsContainerView<?>, State> STATES = new WeakHashMap<>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static volatile long sRevision = 0;
    private static volatile boolean sInstalled = false;
    private static boolean sRefreshPosted = false;

    private static final class State {
        boolean dynamic = false;
        long boundRevision = -1;
        String selectedTabId = DrawerTabs.ID_ALL;
        String lastNonWorkTabId = DrawerTabs.ID_ALL;
        String tabsSignature = "";
        List<DrawerTab> tabs = Collections.emptyList();
        boolean workUtilityAttachPosted = false;
    }

    private UpboxDrawerOrgHooks() {
    }

    private static State state(ActivityAllAppsContainerView<?> container) {
        State state = STATES.get(container);
        if (state == null) {
            state = new State();
            STATES.put(container, state);
        }
        return state;
    }

    public static void install(Context context) {
        if (sInstalled) {
            return;
        }
        sInstalled = true;
        Context appContext = context.getApplicationContext();
        // Direct Boot: the backed-up preferences are in credential encrypted storage.
        LockedUserState.get(appContext).runOnUserUnlocked(() ->
                appContext.getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY,
                        Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener((prefs, key) -> {
                    if (key == null || key.startsWith("upbox_drawer_")) {
                        requestRefresh();
                    }
                }));
    }

    public static void onPreferencesChanged(Context context) {
        requestRefresh();
    }

    private static void requestRefresh() {
        sRevision++;
        if (!sInstalled || sRefreshPosted) {
            return;
        }
        sRefreshPosted = true;
        MAIN_HANDLER.post(() -> {
            sRefreshPosted = false;
            LawnchairLauncher launcher = LawnchairLauncher.Companion.getInstance();
            // While another activity (for example the drawer settings screen) is in front,
            // only bump the revision. The launcher's real onResume rebinds once it is back.
            if (launcher != null && launcher.hasBeenResumed()) {
                onLauncherResume(launcher);
            }
        });
    }

    /** Refreshes the open drawer after settings/tags/tabs changed, without restarting. */
    public static void onLauncherResume(LawnchairLauncher launcher) {
        ActivityAllAppsContainerView<?> container = launcher.getAppsView();
        if (container == null) {
            return;
        }
        State state = state(container);
        if (state.boundRevision == sRevision) {
            return;
        }
        if (container.isSearching()) {
            return;
        }
        state.boundRevision = sRevision;
        container.rebindAdapters(true);
    }

    /** Whether the tab bar must be shown: at least two effective tabs are visible. */
    public static boolean shouldShowTabs(
            ActivityAllAppsContainerView<?> container, boolean hasWorkApps) {
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        return DrawerTabs.INSTANCE.shouldShowTabBar(
                config.getTabs(), hasWorkProfile(container, hasWorkApps), hasWorkApps);
    }

    /** Called after the stock adapters/pages are set up in rebindAdapters(). */
    public static void onTabsBound(ActivityAllAppsContainerView<?> container) {
        State state = state(container);
        state.boundRevision = sRevision;
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        DrawerTabsConfig tabsConfig = config.getTabs();
        boolean hasWork = hasWorkProfile(container, container.getWorkManager().hasWorkApps());
        if (!DrawerTabs.INSTANCE.isDynamicMode(tabsConfig, hasWork)) {
            state.dynamic = false;
            state.tabs = Collections.emptyList();
            state.tabsSignature = "";
            restoreStockTabs(container);
            AllAppsRecyclerView workRv = container.mAH.get(WORK).mRecyclerView;
            if (workRv != null) {
                workRv.setVisibility(View.VISIBLE);
            }
            syncStockWorkUtility(container, state);
            return;
        }
        state.dynamic = true;
        state.tabsSignature = tabsSignature(tabsConfig);
        List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(tabsConfig, hasWork);
        state.tabs = tabs;
        if (DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId) == null) {
            String fallback = DrawerTabs.INSTANCE.findTab(tabs, state.lastNonWorkTabId) != null
                    && !DrawerTabs.ID_WORK.equals(state.lastNonWorkTabId)
                    ? state.lastNonWorkTabId : firstNonWorkTabId(tabs);
            state.selectedTabId = fallback != null ? fallback : DrawerTabs.ID_ALL;
        }
        if (!DrawerTabs.ID_WORK.equals(state.selectedTabId)) {
            state.lastNonWorkTabId = state.selectedTabId;
        }
        buildTabStrip(container, state, tabs);
        applyState(container, state, tabs, config, hasWork, false);
        Log.d(TAG, "configured tabs=" + tabs.size() + " selected=" + state.selectedTabId
                + " hasWork=" + hasWork + " mixed=" + tabsConfig.getMixedList());
    }

    public static void onTabsUnbound(ActivityAllAppsContainerView<?> container) {
        State state = STATES.get(container);
        if (state != null) {
            state.dynamic = false;
            state.tabs = Collections.emptyList();
            state.tabsSignature = "";
            state.boundRevision = sRevision;
        }
    }

    /** Called after the PagedView/WorkProfileManager handled a page change. */
    public static void onActivePageChanged(
            ActivityAllAppsContainerView<?> container, int currentActivePage) {
        State state = STATES.get(container);
        if (state == null) {
            return;
        }
        if (!state.dynamic) {
            syncStockWorkUtility(container, state);
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean hasWork = hasWorkProfile(container, container.getWorkManager().hasWorkApps());
        List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(config.getTabs(), hasWork);
        if (tabs.isEmpty()) {
            return;
        }
        state.tabs = tabs;
        if (currentActivePage == SEARCH) {
            syncWorkUtility(container, state, tabs, hasWork);
            return;
        }
        if (currentActivePage == WORK
                && DrawerTabs.INSTANCE.findTab(tabs, DrawerTabs.ID_WORK) != null) {
            state.selectedTabId = DrawerTabs.ID_WORK;
            applyState(container, state, tabs, config, hasWork, false);
            return;
        }
        if (currentActivePage == MAIN) {
            DrawerTab selected = DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId);
            if (selected == null || selected.getKind() == DrawerTabKind.WORK) {
                String target = state.lastNonWorkTabId;
                DrawerTab candidate = DrawerTabs.INSTANCE.findTab(tabs, target);
                if (candidate == null || candidate.getKind() == DrawerTabKind.WORK) {
                    target = firstNonWorkTabId(tabs);
                }
                if (target != null) {
                    state.selectedTabId = target;
                    state.lastNonWorkTabId = target;
                }
            }
            applyState(container, state, tabs, config, hasWork, false);
        }
    }

    /** Called from ActivityAllAppsContainerView.onAppsUpdated after the lists updated. */
    public static void onAppsUpdated(ActivityAllAppsContainerView<?> container) {
        State state = STATES.get(container);
        if (state == null) {
            return;
        }
        if (!state.dynamic) {
            state.boundRevision = sRevision;
            syncStockWorkUtility(container, state);
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        DrawerTabsConfig tabsConfig = config.getTabs();
        String signature = tabsSignature(tabsConfig);
        if (!signature.equals(state.tabsSignature)) {
            state.boundRevision = -1;
            MAIN_HANDLER.post(() -> {
                State current = STATES.get(container);
                if (current != null && current.boundRevision != sRevision && !container.isSearching()) {
                    current.boundRevision = sRevision;
                    container.rebindAdapters(true);
                }
            });
            return;
        }
        boolean hasWork = hasWorkProfile(container, container.getWorkManager().hasWorkApps());
        List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(tabsConfig, hasWork);
        if (tabs.isEmpty()) {
            return;
        }
        state.tabs = tabs;
        if (DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId) == null) {
            String fallback = firstNonWorkTabId(tabs);
            state.selectedTabId = fallback != null ? fallback : DrawerTabs.ID_ALL;
        }
        applyState(container, state, tabs, config, hasWork, false);
    }

    /** Called after WorkProfileManager changed its state (pause/resume/transition). */
    public static void onWorkStateChanged(ActivityAllAppsContainerView<?> container) {
        State state = STATES.get(container);
        if (state == null) {
            return;
        }
        if (!state.dynamic) {
            syncStockWorkUtility(container, state);
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean hasWork = hasWorkProfile(container, container.getWorkManager().hasWorkApps());
        List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(config.getTabs(), hasWork);
        if (tabs.isEmpty()) {
            return;
        }
        state.tabs = tabs;
        applyState(container, state, tabs, config, hasWork, false);
    }

    /** Defer inflating the work utility button until the launcher container is attached. */
    public static boolean canAttachWorkUtility(ActivityAllAppsContainerView<?> container) {
        return container.isAttachedToWindow() && pauseWorkButtonEnabled(container.getContext());
    }

    /** Runs [attach] after the container is attached while [enabled] and [noView] still hold. */
    public static void scheduleWorkUtilityAttach(
            ActivityAllAppsContainerView<?> container,
            BooleanSupplier enabled,
            BooleanSupplier noView,
            Runnable attach) {
        container.post(() -> {
            if (container.isAttachedToWindow() && enabled.getAsBoolean() && noView.getAsBoolean()) {
                attach.run();
            }
        });
    }

    /** Defers work utility inflation until the container is attached. */
    public static void scheduleAttach(
            ActivityAllAppsContainerView<?> container, WorkProfileManager work) {
        scheduleWorkUtilityAttach(
                container,
                () -> work.getCurrentState() == UserProfileManager.STATE_ENABLED
                        && pauseWorkButtonEnabled(container.getContext()),
                () -> work.getWorkUtilityView() == null,
                work::attachWorkUtilityViews);
    }

    /** True when a list needs bottom padding for the currently visible work utility button. */
    public static boolean usesWorkUtility(
            ActivityAllAppsContainerView<?> container,
            ActivityAllAppsContainerView<?>.AdapterHolder holder) {
        State state = STATES.get(container);
        WorkProfileManager work = container.getWorkManager();
        if (work == null || work.getWorkUtilityView() == null) {
            return false;
        }
        boolean dynamic = state != null && state.dynamic;
        if (dynamic) {
            if (holder != container.mAH.get(MAIN) && holder != container.mAH.get(WORK)) {
                return false;
            }
        } else if (holder != container.mAH.get(WORK)) {
            return false;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean hasWork = hasWorkProfile(container, work.hasWorkApps());
        if (!hasWork) {
            return false;
        }
        DrawerTabKind tabKind = DrawerTabKind.WORK;
        if (dynamic) {
            List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(config.getTabs(), hasWork);
            DrawerTab selected = DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId);
            if (selected == null) {
                return false;
            }
            tabKind = selected.getKind();
        }
        return WorkUtilityPolicy.INSTANCE.shouldShowWorkUtility(
                config.getPauseWorkAppsButton(),
                profileDisplayState(work),
                tabKind,
                hasWork,
                container.isSearching());
    }

    private static void buildTabStrip(
            ActivityAllAppsContainerView<?> container, State state, List<DrawerTab> tabs) {
        PersonalWorkSlidingTabStrip strip = container.findViewById(R.id.tabs);
        if (strip == null) {
            return;
        }
        // Keep the stock tab buttons as hidden children: ActivityAllAppsContainerView's stock
        // rebind path always calls findViewById(R.id.tab_personal/tab_work) when tabs are shown.
        removeCustomTabs(strip);
        hideStockTabs(strip);
        if (tabs.size() <= 1) {
            // upbox: zero or one tab needs no tab bar; keep the container gone and reclaim height.
            strip.setVisibility(View.GONE);
            return;
        }
        Context context = container.getContext();
        int margin = dp(context, 4);
        FontManager fontManager = FontManager.INSTANCE.get(context);
        for (DrawerTab tab : tabs) {
            Button button = new Button(context);
            button.setAllCaps(false);
            button.setText(titleForTab(context, tab));
            button.setContentDescription(titleForTab(context, tab));
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            button.setGravity(Gravity.CENTER);
            button.setSingleLine(true);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setIncludeFontPadding(false);
            button.setMinimumWidth(0);
            button.setMinimumHeight(0);
            button.setPadding(0, 0, 0, 0);
            button.setStateListAnimator(null);
            button.setBackground(DrawableTokens.AllAppsTabsBackground.resolve(context));
            button.setTextColor(ColorStateListTokens.AllAppsTabText.resolve(context));
            fontManager.setCustomFont(button, R.id.font_body_medium);
            button.setTag(tab.getId());
            button.setId(View.generateViewId());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
            lp.setMarginStart(margin);
            lp.setMarginEnd(margin);
            button.setOnClickListener(v -> onTabClicked(container, state, tab.getId()));
            strip.addView(button, lp);
        }
        strip.setVisibility(View.VISIBLE);
    }

    private static boolean isStockTab(View view) {
        int id = view.getId();
        return id == R.id.tab_personal || id == R.id.tab_work;
    }

    private static void removeCustomTabs(PersonalWorkSlidingTabStrip strip) {
        for (int i = strip.getChildCount() - 1; i >= 0; i--) {
            View child = strip.getChildAt(i);
            if (!isStockTab(child)) {
                strip.removeViewAt(i);
            }
        }
    }

    private static void hideStockTabs(PersonalWorkSlidingTabStrip strip) {
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (isStockTab(child)) {
                child.setVisibility(View.GONE);
            }
        }
    }

    private static void restoreStockTabs(ActivityAllAppsContainerView<?> container) {
        PersonalWorkSlidingTabStrip strip = container.findViewById(R.id.tabs);
        if (strip == null) {
            return;
        }
        removeCustomTabs(strip);
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (isStockTab(child)) {
                child.setVisibility(View.VISIBLE);
            }
        }
        strip.setTag(null);
    }

    private static String titleForTab(Context context, DrawerTab tab) {
        switch (tab.getKind()) {
            case ALL:
                return context.getString(R.string.upbox_drawer_all_tab);
            case PERSONAL:
                return context.getString(R.string.all_apps_personal_tab);
            case WORK:
                return context.getString(R.string.all_apps_work_tab);
            case CUSTOM:
            default:
                CustomTab custom = tab.getCustom();
                return custom != null && !custom.getTitle().isEmpty()
                        ? custom.getTitle() : tab.getTitle();
        }
    }

    private static void onTabClicked(
            ActivityAllAppsContainerView<?> container, State state, String tabId) {
        if (!state.dynamic) {
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean hasWork = hasWorkProfile(container, container.getWorkManager().hasWorkApps());
        List<DrawerTab> tabs = DrawerTabs.INSTANCE.activeTabs(config.getTabs(), hasWork);
        DrawerTab tab = DrawerTabs.INSTANCE.findTab(tabs, tabId);
        if (tab == null) {
            return;
        }
        state.tabs = tabs;
        if (tab.getKind() == DrawerTabKind.WORK) {
            state.selectedTabId = DrawerTabs.ID_WORK;
            updateSelection(container, state);
            if (container.mViewPager != null) {
                container.mViewPager.snapToPage(WORK);
            }
            if (container.mViewPager == null || container.mViewPager.getNextPage() != WORK) {
                applyState(container, state, tabs, config, hasWork, false);
            } else {
                syncWorkUtility(container, state, tabs, hasWork);
                applyPadding(container);
            }
            return;
        }
        state.lastNonWorkTabId = tabId;
        state.selectedTabId = tabId;
        boolean onWorkPage = container.getCurrentPage() == WORK;
        applyState(container, state, tabs, config, hasWork, !onWorkPage);
        if (onWorkPage && container.mViewPager != null) {
            container.mViewPager.snapToPage(MAIN);
        }
    }

    private static void applyState(
            ActivityAllAppsContainerView<?> container,
            State state,
            List<DrawerTab> tabs,
            DrawerOrgConfig config,
            boolean hasWork,
            boolean resetList) {
        DrawerTab selected = DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId);
        if (selected == null) {
            String fallback = firstNonWorkTabId(tabs);
            state.selectedTabId = fallback != null ? fallback : DrawerTabs.ID_ALL;
            selected = DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId);
        }
        if (selected == null) {
            return;
        }
        boolean hasWorkTab = DrawerTabs.INSTANCE.findTab(tabs, DrawerTabs.ID_WORK) != null;
        AllAppsRecyclerView workRv = container.mAH.get(WORK).mRecyclerView;
        if (workRv != null) {
            workRv.setVisibility(hasWorkTab ? View.VISIBLE : View.GONE);
        }
        if (!hasWorkTab && container.mViewPager != null
                && container.mViewPager.getNextPage() != MAIN) {
            container.mViewPager.setCurrentPage(MAIN);
        }
        if (selected.getKind() != DrawerTabKind.WORK) {
            updateMainFilter(container, selected, config, hasWork);
        }
        updateSelection(container, state);
        syncWorkUtility(container, state, tabs, hasWork);
        applyPadding(container);
        if (resetList && !container.isSearching()) {
            container.reset(true);
        }
    }

    private static void updateMainFilter(
            ActivityAllAppsContainerView<?> container,
            DrawerTab tab,
            DrawerOrgConfig config,
            boolean hasWork) {
        WorkProfileManager work = container.getWorkManager();
        PrivateProfileManager privateManager = container.getPrivateProfileManager();
        Predicate<ItemInfo> workMatcher = work.getItemInfoMatcher();
        Predicate<ItemInfo> privateMatcher = privateManager != null
                ? privateManager.getItemInfoMatcher() : null;
        boolean workVisible = work.shouldShowWorkApps();
        Predicate<ItemInfo> filter = info -> {
            if (!(info instanceof AppInfo app)) {
                return false;
            }
            if (privateMatcher != null && privateMatcher.test(info)) {
                return false;
            }
            boolean isWork = workMatcher.test(info);
            String key = app.toComponentKey().toString();
            DrawerApp appDesc = new DrawerApp(key, isWork, false);
            return DrawerTabFilter.INSTANCE.matches(
                    tab, appDesc, config.getTags(), hasWork, workVisible);
        };
        container.mAH.get(MAIN).mAppsList.updateItemFilter(filter);
    }

    private static void updateSelection(
            ActivityAllAppsContainerView<?> container, State state) {
        PersonalWorkSlidingTabStrip strip = container.findViewById(R.id.tabs);
        if (strip == null) {
            return;
        }
        strip.setTag(state.selectedTabId);
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            Object tag = child.getTag();
            child.setSelected(tag != null && tag.equals(state.selectedTabId));
        }
    }

    /** Custom tab strips select by tab id instead of the pager's page index. */
    public static int tabIndexForSelection(View strip, int fallback) {
        if (!(strip instanceof android.view.ViewGroup group)) {
            return -1;
        }
        Object selected = strip.getTag();
        if (!(selected instanceof String)) {
            return -1;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            Object tag = group.getChildAt(i).getTag();
            if (selected.equals(tag)) {
                return i;
            }
        }
        return fallback;
    }

    /** Resolves the tab id selection index, keeping [fallback] when the strip is stock. */
    public static int tabIndexOrCurrent(View strip, int fallback) {
        if (!(strip instanceof android.view.ViewGroup)) {
            return fallback;
        }
        int index = tabIndexForSelection(strip, fallback);
        return index >= 0 ? index : fallback;
    }

    /** Stock separate Personal/Work tabs: only the running Work page has the Pause button. */
    private static void syncStockWorkUtility(
            ActivityAllAppsContainerView<?> container,
            State state) {
        WorkProfileManager work = container.getWorkManager();
        if (work == null) {
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean hasWork = hasWorkProfile(container, work.hasWorkApps());
        boolean show = WorkUtilityPolicy.INSTANCE.shouldShowPauseButton(
                config.getPauseWorkAppsButton(),
                profileDisplayState(work),
                DrawerTabKind.WORK,
                hasWork,
                container.isSearching());
        WorkUtilityView view = work.getWorkUtilityView();
        if (!show) {
            if (view != null) {
                work.detachWorkUtilityViews();
                applyPadding(container);
            }
            return;
        }
        if (view == null) {
            if (!container.isAttachedToWindow() || state.workUtilityAttachPosted) {
                return;
            }
            state.workUtilityAttachPosted = true;
            container.post(() -> {
                state.workUtilityAttachPosted = false;
                if (!container.isAttachedToWindow()) {
                    return;
                }
                State current = STATES.get(container);
                if (current == null || current.dynamic || work.getWorkUtilityView() != null) {
                    return;
                }
                DrawerOrgConfig latest = UpboxDrawerOrgPrefs.readConfig(container.getContext());
                boolean hasWorkNow = hasWorkProfile(
                        container, container.getWorkManager().hasWorkApps());
                if (!WorkUtilityPolicy.INSTANCE.shouldShowPauseButton(
                        latest.getPauseWorkAppsButton(),
                        profileDisplayState(work),
                        DrawerTabKind.WORK,
                        hasWorkNow,
                        container.isSearching())) {
                    return;
                }
                work.attachWorkUtilityViews();
                syncStockWorkUtility(container, current);
            });
            return;
        }
        boolean visible = container.getCurrentPage() == WORK && !container.isSearching();
        if (visible) {
            view.animateVisibility(true);
        } else {
            view.animateVisibility(false);
        }
        view.post(() -> applyPadding(container));
    }

    private static void syncWorkUtility(
            ActivityAllAppsContainerView<?> container,
            State state,
            List<DrawerTab> tabs,
            boolean hasWork) {
        WorkProfileManager work = container.getWorkManager();
        if (work == null) {
            return;
        }
        if (!hasWork) {
            if (work.getWorkUtilityView() != null) {
                work.detachWorkUtilityViews();
                applyPadding(container);
            }
            return;
        }
        DrawerOrgConfig config = UpboxDrawerOrgPrefs.readConfig(container.getContext());
        boolean pauseEnabled = config.getPauseWorkAppsButton();
        WorkProfileDisplayState profileState = profileDisplayState(work);
        if (profileState != WorkProfileDisplayState.PAUSED && !pauseEnabled) {
            if (work.getWorkUtilityView() != null) {
                work.detachWorkUtilityViews();
                applyPadding(container);
            }
            return;
        }
        DrawerTab selected = DrawerTabs.INSTANCE.findTab(tabs, state.selectedTabId);
        boolean show = WorkUtilityPolicy.INSTANCE.shouldShowWorkUtility(
                pauseEnabled,
                profileState,
                selected != null ? selected.getKind() : null,
                hasWork,
                container.isSearching());
        if (show && work.getWorkUtilityView() == null) {
            if (!container.isAttachedToWindow()) {
                return;
            }
            if (state.workUtilityAttachPosted) {
                return;
            }
            state.workUtilityAttachPosted = true;
            container.post(() -> {
                state.workUtilityAttachPosted = false;
                if (!container.isAttachedToWindow()) {
                    return;
                }
                State current = STATES.get(container);
                if (current == null || !current.dynamic || work.getWorkUtilityView() != null) {
                    return;
                }
                DrawerOrgConfig latest = UpboxDrawerOrgPrefs.readConfig(container.getContext());
                boolean hasWorkNow = hasWorkProfile(
                        container, container.getWorkManager().hasWorkApps());
                List<DrawerTab> tabsNow =
                        DrawerTabs.INSTANCE.activeTabs(latest.getTabs(), hasWorkNow);
                DrawerTab selectedNowTab =
                        DrawerTabs.INSTANCE.findTab(tabsNow, current.selectedTabId);
                WorkProfileDisplayState stateNow = profileDisplayState(work);
                if (stateNow != WorkProfileDisplayState.PAUSED
                        && !latest.getPauseWorkAppsButton()) {
                    return;
                }
                if (!WorkUtilityPolicy.INSTANCE.shouldShowWorkUtility(
                        latest.getPauseWorkAppsButton(),
                        stateNow,
                        selectedNowTab != null ? selectedNowTab.getKind() : null,
                        hasWorkNow,
                        container.isSearching())) {
                    return;
                }
                work.attachWorkUtilityViews();
                syncWorkUtility(container, current, tabsNow, hasWorkNow);
            });
            return;
        }
        WorkUtilityView view = work.getWorkUtilityView();
        if (view == null) {
            return;
        }
        boolean paused = profileState == WorkProfileDisplayState.PAUSED;
        Context context = container.getContext();
        TextView pauseText = view.findViewById(R.id.pause_text);
        String label = context.getString(
                paused ? R.string.work_apps_enable_btn_text : R.string.work_apps_pause_btn_text);
        if (pauseText != null) {
            pauseText.setText(label);
        }
        view.getWorkFAB().setContentDescription(label);
        view.getWorkFAB().setOnClickListener(v -> work.setWorkProfileEnabled(paused));
        if (show) {
            view.animateVisibility(true);
        } else {
            view.animateVisibility(false);
        }
        view.post(() -> applyPadding(container));
    }

    private static boolean pauseWorkButtonEnabled(Context context) {
        return UpboxDrawerOrgPrefs.readConfig(context).getPauseWorkAppsButton();
    }

    private static WorkProfileDisplayState profileDisplayState(WorkProfileManager work) {
        int state = work.getCurrentState();
        if (state == UserProfileManager.STATE_DISABLED) {
            return WorkProfileDisplayState.PAUSED;
        }
        if (state == UserProfileManager.STATE_ENABLED) {
            return WorkProfileDisplayState.RUNNING;
        }
        return WorkProfileDisplayState.TRANSITION;
    }

    private static void applyPadding(ActivityAllAppsContainerView<?> container) {
        if (container.mAH.get(MAIN) != null) {
            container.mAH.get(MAIN).applyPadding();
        }
        if (container.mAH.get(WORK) != null) {
            container.mAH.get(WORK).applyPadding();
        }
    }

    @Nullable
    private static String firstNonWorkTabId(List<DrawerTab> tabs) {
        for (DrawerTab tab : tabs) {
            if (tab.getKind() != DrawerTabKind.WORK) {
                return tab.getId();
            }
        }
        return null;
    }

    private static boolean hasWorkProfile(
            ActivityAllAppsContainerView<?> container, boolean hasWorkApps) {
        WorkProfileManager work = container.getWorkManager();
        if (work == null) {
            return hasWorkApps;
        }
        return hasWorkApps || work.hasWorkApps() || work.getProfileUser() != null;
    }

    private static String tabsSignature(DrawerTabsConfig config) {
        return config.toJson() + "|" + config.getMixedList();
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
