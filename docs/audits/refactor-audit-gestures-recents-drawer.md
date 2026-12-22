# Refactor audit: gestures, drawer, drawerorg, Recents and Recents UI

Date: 2026-12-22
Baseline: `7f63e6c` (`dc2db13^`), applied to a separate `/tmp` worktree with its
own overlay and patch stack.
Current: branch `dev`, patches regenerated after the audit fixes.
Ranges compared: `0100-0199` gestures, `0200-0299` drawer, `0900-0999`
drawerorg, `1600-1699` recents, `1700-1799` recentsui.

## Method

The baseline patch stack was applied in a `/tmp` worktree and all upstream files
touched by the listed ranges were copied out. The same files were copied from the
current applied `work/` tree and diffed file by file. Every overlay helper that
replaced inline baseline code was then reviewed against the inline code it
replaced. Changes made by the three intended later commits `b34e8c1`, `2f788e1`
and `4761a89` were separated from `dc2db13` and `68c3bc2` changes and judged as
intended.

Four real regressions from the refactor were found and restored:

1. `0200`: `FloatingHeaderView.applyVerticalMove()` had lost the debug
   `logHeaderState(this, "frame")` bounds trace.
2. `0900`: `CustomizeDialog` had moved `UpboxAppTagsSection` out of the
   `PreferenceGroup` into which the baseline hook placed it.
3. `1670`: `RecentsDismissUtils.clearUnlockedRecentTasksGlobally` read the
   mutable `keepTaskView.taskIds` inside the async `RecentsModel.getTasks`
   callback instead of snapshotting the ids before the callback was posted.
4. `1720`: `RecentsView.updateOverviewProgress` called `RecentsOneHanded`
   before `RecentsIconStrip`, swapping the baseline hook order.

`RefactorAuditTest` has one JVM test per fix. All four tests failed on the
refactored version before the fixes and pass after the fixes (see the commit
report for the failing run).

The known bottom search bar alpha inversion from `dc2db13` was restored by
`2f788e1` and then replaced by the configurable `DrawerSearchBarBackgroundPolicy`
in `4761a89`, which is an intended later change (Transparent default, Pill
option). The `SystemUiProxy` binder constant `FIRST_CALL_TRANSACTION + 4` to
`+ 5` change is the Android 16.0 AIDL id 5 fix documented by `b34e8c1` and is
also intended.

## Verdict summary

| Verdict | Hooks |
| --- | ---: |
| same | 169 |
| intended | 15 |
| regression fixed | 5 |
| question | 0 |
| **hooks compared** | **189** |

Four real regressions were fixed. Five hook rows carry the regression-fixed
verdict because the single call-order regression covers both the
`RecentsOneHanded` and `RecentsIconStrip` call sites in
`RecentsView.updateOverviewProgress`.

Rows below are one row per upstream hook or helper call site in the listed
ranges. Baseline and current line references are to the applied upstream source
or the overlay file.

## Gestures 0100-0199

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| G1 | `0100-gestures-prefs.patch` | `PreferenceManager2` eight extra gesture prefs | Eight `fg_*` keys with `GestureHandlerConfig.NoOp` | Same keys and defaults, same helper | same | `patches/0100-gestures-prefs.patch`; `lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt:895` |
| G2 | `0100-gestures-prefs.patch` | `gestureHaptics` and `gestureSensitivity` prefs | `fg_gesture_haptics=true`, sensitivity `MEDIUM` | Same defaults and keys | same | `lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt:915`; `GestureRecognizerTest` |
| G3 | `0100-gestures-prefs.patch` | `gestureHandler(kind)` mapper | Maps all 13 `GestureKind` values to the five stock and eight extra prefs | Identical exhaustive mapping | same | `lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt:926` |
| G4 | `0101-gestures-actions.patch` | `OpenAppGestureHandler` shortcut branch | `runCatching startShortcut(...)` with `ActionErrors.report` | Delegates to `UpboxGestureActions.openShortcut`, same call, args and error report | same | `lawnchair/src/app/lawnchair/gestures/handlers/OpenAppGestureHandler.kt:33`; `overlay/upbox/src/app/upbox/gestures/actions/UpboxGestureActions.kt:11` |
| G5 | `0102-gestures-touch.patch` | `LawnchairLauncher.createTouchControllers` | `UpboxGestureTouchController` replaces upstream vertical swipe controller as first controller | Same first controller, import/variable only | same | `lawnchair/src/app/lawnchair/LawnchairLauncher.kt:312`; `GestureRecognizerTest` |
| G6 | `0102-gestures-touch.patch` | `WorkspaceTouchListener` ACTION_DOWN | Records empty-space down time before GestureDetector | Same call and order | same | `src/com/android/launcher3/touch/WorkspaceTouchListener.java:104` |
| G7 | `0102-gestures-touch.patch` | `WorkspaceTouchListener.onDoubleTap` | Suppresses upstream `gestureController.onDoubleTap()`, keeps `mDoubleTapPending=true` | Same suppression and return true | same | `src/com/android/launcher3/touch/WorkspaceTouchListener.java:262` |
| G8 | `0103-gestures-settings.patch` | Gestures settings destination | Patched `GesturePreferences` body called `UpboxGesturePreferences` | Route calls `UpboxGesturePreferences()` directly; stock function is unused | same | `lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt:204` |
| G9 | `0104-gestures-test-pad.patch` | `UpboxGesturesTestPad` route definition | Serializable route `lawnchair://settings/gestures-test-pad` | Same route data object in overlay route file | same | `overlay/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:38` |
| G10 | `0104-gestures-test-pad.patch` | Gesture test pad composable registration | Registered after `GesturesPickApp` | Same position via `upboxGesturesTestPadRoutes()` | same | `lawnchair/src/app/lawnchair/ui/preferences/navigation/PreferenceNavigation.kt:206`; `UpboxPreferenceRoutes.kt:84` |
| G11 | `0105-gestures-unit-tests.patch` | Robolectric JVM test configuration | `testOptions.includeAndroidResources`, `upbox/testsrc`, JUnit/Robolectric/AndroidX test deps | Same configuration moved to `overlay/upbox/unit-tests.gradle`; pristine jar filter unchanged | same | `overlay/upbox/unit-tests.gradle:2` |
| G12 | `0105-gestures-unit-tests.patch` | `build.gradle` apply hook | Applied `upbox/unit-tests.gradle` after dependencies | Same apply line next to overlay build config | same | `build.gradle`; `patches/0105-gestures-unit-tests.patch:7` |

## Drawer 0200-0299

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| D1 | `0200-drawer-bottom-search.patch` | `AllAppsSearchInput` insets helper field | Inline IME/nav fields and `barGap` resource | `DrawerSearchInsetsHooks(this)` with same gap and at-bottom lambda | same | `lawnchair/src/app/lawnchair/allapps/AllAppsSearchInput.kt:127`; `overlay/upbox/src/app/upbox/drawer/DrawerSearchInsetsHooks.kt:10` |
| D2 | `0200-drawer-bottom-search.patch` | `AllAppsSearchInput` QSB background alpha | Baseline top rule plus opaque pill at bottom; `dc2db13` inverted bottom to transparent | Configurable bottom background with Transparent default and Pill option; top rule unchanged | intended (`2f788e1`, `4761a89`) | `AllAppsSearchInput.kt:196`; `DrawerSearchBarBackgroundPolicy.kt:29`; `DrawerSearchBarBackgroundPolicyTest` |
| D3 | `0200-drawer-bottom-search.patch` | `AllAppsSearchInput` inset animation callback | Registered `keyboardAnimationCallback` on attach | Registers `upboxInsets.callback`, same progress/end logic and root insets | same | `AllAppsSearchInput.kt:435`; `DrawerSearchInsetsHooks.kt:19` |
| D4 | `0200-drawer-bottom-search.patch` | `setInsets` bottom margin | `insets.bottom + barGap` when at bottom else 0 | `upboxInsets.bottomMargin(insets.bottom)`, same result | same | `AllAppsSearchInput.kt:536`; `DrawerSearchInsetsHooks.kt:40` |
| D5 | `0200-drawer-bottom-search.patch` | `setInsets` top margin at bottom | `atBottom` branch sets top margin 0 | `upboxInsets.atBottom()` branch in same `when` before floating/sheet branches | same | `AllAppsSearchInput.kt:539` |
| D6 | `0200-drawer-bottom-search.patch` | `setInsets` keyboard offset update | Set nav bar inset and updated translation before `requestLayout` | `upboxInsets.onInsets(insets.bottom)` after margins, before `requestLayout`; same formula | same | `AllAppsSearchInput.kt:549`; `DrawerSearchInsetsHooks.kt:43` |
| D7 | `0200-drawer-bottom-search.patch` | `onApplyWindowInsets` super and return | Updated IME offset, called `super.onApplyWindowInsets`, returned input insets | `wrapInsets` calls `onApplyWindowInsets`, then super lambda, returns input insets; order preserved | same | `AllAppsSearchInput.kt:553`; `DrawerSearchInsetsHooks.kt:53` |
| D8 | `0200-drawer-bottom-search.patch` | `AppDrawerPreferences` bottom search row | `DrawerSearchBarBottomPreference()` after search preference row | Same composable at same place | same | `lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerPreferences.kt:92` |
| D9 | `0200-drawer-bottom-search.patch` | Nested bottom background preference | Not present at baseline | Added inside bottom search preference by `4761a89` (Transparent/Pill list) | intended (`4761a89`) | `overlay/upbox/src/app/upbox/drawer/DrawerPreferences.kt:42`; `DrawerSearchBarBackgroundPolicyTest` |
| D10 | `0200-drawer-bottom-search.patch` | `ActivityAllAppsContainerView` layout at bottom | Upstream placed search container by top/hidden rules | Calls `applySearchBarAtBottom()` before choosing off-top layout | same | `src/com/android/launcher3/allapps/ActivityAllAppsContainerView.java:835` |
| D11 | `0200-drawer-bottom-search.patch` | Layout branch condition | `isAppDrawerSearchBarHidden()` | `isSearchBarOffTop()` (hidden or at bottom) | same | `ActivityAllAppsContainerView.java:836` |
| D12 | `0200-drawer-bottom-search.patch` | `setupHeader` hide flag | Hidden search bar flag | `isSearchBarOffTop()` | same | `ActivityAllAppsContainerView.java:857` |
| D13 | `0200-drawer-bottom-search.patch` | `setupHeader` pinned tabs | `mHeader.setTabsPinned(mUsingTabs)` | Same call and argument | same | `ActivityAllAppsContainerView.java:859` |
| D14 | `0200-drawer-bottom-search.patch` | `setupHeader` header content | Tabs or visible rows when search bar not hidden | Same boolean using `isAppDrawerSearchBarHidden()` so bottom bar keeps rows | same | `ActivityAllAppsContainerView.java:868` |
| D15 | `0200-drawer-bottom-search.patch` | `setupHeader` visibility during search | `hasHeaderContent` only | `hasHeaderContent && !isSearching()` | same | `ActivityAllAppsContainerView.java:869` |
| D16 | `0200-drawer-bottom-search.patch` | `setupHeader` list reset | `scrollToPosition(0)` when remember position else `scrollToTop()` | `UpboxDrawerSearchHooks.scrollAdapterToTop` does the same branch | same | `ActivityAllAppsContainerView.java:876`; `UpboxDrawerSearchHooks.java:105` |
| D17 | `0200-drawer-bottom-search.patch` | `setupHeader` header top positioning | `positionHeaderAtTop` when search bar off top | Same helper call before `layoutWithoutSearchContainer` | same | `ActivityAllAppsContainerView.java:883` |
| D18 | `0200-drawer-bottom-search.patch` | `updateHeaderScroll` early return | Returns when hidden and no tabs | Returns when hidden or bottom and no tabs | same | `ActivityAllAppsContainerView.java:917` |
| D19 | `0200-drawer-bottom-search.patch` | `isSearchBarAtBottom` guard | Hidden/floating check plus preference | Helper uses same pref cache and floating check; Direct Boot returns false before unlock (`2f788e1`) | intended (`2f788e1`) | `ActivityAllAppsContainerView.java:1084`; `UpboxDrawerSearchHooks.java:25`; `DirectBootGuardTest` |
| D20 | `0200-drawer-bottom-search.patch` | `isSearchBarOffTop` | Hidden or at bottom | Same expression | same | `ActivityAllAppsContainerView.java:1085` |
| D21 | `0200-drawer-bottom-search.patch` | `applySearchBarAtBottom` layout | RelativeLayout bottom rule and fast scroller margin | Helper delegates to `DrawerLayoutHooks.applySearchBarAtBottom` with same nav inset | same | `ActivityAllAppsContainerView.java:1086`; `UpboxDrawerSearchHooks.java:52` |
| D22 | `0200-drawer-bottom-search.patch` | `setInsets` fast scroller refresh | Calls apply rule on new insets | Same call before grid padding | same | `ActivityAllAppsContainerView.java:1403` |
| D23 | `0200-drawer-bottom-search.patch` | `dispatchApplyWindowInsets` | Super called, input insets returned instead of super result | Same super call and return input insets | same | `ActivityAllAppsContainerView.java:1447` |
| D24 | `0200-drawer-bottom-search.patch` | Search results visibility header | Tabs or visible rows when not hidden | Same expression; debug search bounds log kept | same | `ActivityAllAppsContainerView.java:1475`; `DrawerLayoutHooks.java:64` |
| D25 | `0200-drawer-bottom-search.patch` | List bottom padding | `max(navInset, scrimHeight)` | `listBottomPadding` adds search height/gap only at bottom | same | `ActivityAllAppsContainerView.java:1485`; `DrawerLayoutHooks.java:228` |
| D26 | `0200-drawer-bottom-search.patch` | `AllAppsRecyclerView` settle snap | Snap first visible top row in top mode only | Same helper call in idle scroll branch | same | `src/com/android/launcher3/allapps/AllAppsRecyclerView.java:176`; `DrawerLayoutHooks.java:257` |
| D27 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView` idle/scroll listener | Recompute from list offset on scroll and idle; log and invalidate collapsed change | Same via `moved`, `applyVerticalMove`, `logScroll`, collapsed compare | same | `FloatingHeaderView.java:64`; `FloatingHeaderView.java:88`; `UpboxDrawerSearchHooks.java:92` |
| D28 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView` pinned tabs state | `mTabsPinned` field and setter | Same field and setter | same | `FloatingHeaderView.java:115`; `FloatingHeaderView.java:268` |
| D29 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView` page debug trace | Logs `page-<type>` in setup | Same call | same | `FloatingHeaderView.java:300` |
| D30 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView.moved` top reset | Offset zero clears collapsed/snapped/translation and returns | Same early return | same | `FloatingHeaderView.java:340` |
| D31 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` translation clamp | `DrawerGeometry.headerTranslationY` with max translation | Same | same | `FloatingHeaderView.java:366`; `DrawerGeometry.java:134` |
| D32 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` effective pin | Hidden tabs never pin | Same `effectiveTabsPinned(mTabsPinned, mTabsHidden)` | same | `FloatingHeaderView.java:367`; `DrawerGeometry.java:82` |
| D33 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` row translation | Pinned offset includes tab height and margin | Helper uses same resource values and formula | same | `FloatingHeaderView.java:368`; `DrawerGeometry.java:91`; `UpboxDrawerSearchHooks.java:58` |
| D34 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` scrolled-out rows | Collapsed or uncapped below header padding hides rows | Same `floatingRowsScrolledOut` condition and row translation | same | `FloatingHeaderView.java:370`; `DrawerGeometry.java:139` |
| D35 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` tab translation | Pinned tabs get `-tabTop`, otherwise translation | Same helper with `mTabLayout.getTop()` fallback `padding + rowsHeight + margin` | same | `FloatingHeaderView.java:381`; `UpboxDrawerSearchHooks.java:70` |
| D36 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` row clipping below tabs | Clips rows when pinned, null clip when not pinned | Same helper called only when pinned, same `floatingRowsClipTop` geometry | same | `FloatingHeaderView.java:382`; `UpboxDrawerSearchHooks.java:137` |
| D37 | `0200-drawer-bottom-search.patch` | `applyVerticalMove` frame bounds trace | Called `DrawerLayoutHooks.logHeaderState(this, "frame")` | Restored in patch 0200 after refactor dropped it | regression fixed | `FloatingHeaderView.java:402`; `RefactorAuditTest.kt:68` |
| D38 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView.reset` remembered offset | Only reads scroll offset when remember position and current RV exist | Same helper `rememberedListOffset` | same | `FloatingHeaderView.java:425`; `UpboxDrawerSearchHooks.java:78` |
| D39 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView.reset` settled animation | Animates or jumps to settled translation from offset, sets collapsed state | Same helper calls and collapsed comparison | same | `FloatingHeaderView.java:426`; `FloatingHeaderView.java:436` |
| D40 | `0200-drawer-bottom-search.patch` | `FloatingHeaderView.reset` debug trace | Logs `reset-anim` or `reset` | Same call | same | `FloatingHeaderView.java:441` |
| D41 | `0200-drawer-bottom-search.patch` | `WorkUtilityView` bottom margin | Adds search bar height/gap above bottom bar | Same `workButtonMargin` helper and geometry | same | `src/com/android/launcher3/allapps/WorkUtilityView.java:193`; `UpboxDrawerSearchHooks.java:88` |
| D42 | `0201-drawer-single-tab.patch` | `SearchTransitionController` search transition | Collapse rows; hide header without tabs, show with tabs; sync tab visibility | Same `prepareSearchTransition` helper | same | `src/com/android/launcher3/allapps/SearchTransitionController.java:69`; `UpboxDrawerSearchHooks.java:99` |

## Drawer organization 0900-0999

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| O1 | `0900-drawer-org.patch` | `LawnchairApp` install | Installs drawer organization preference listener after unlock | Same call and Direct Boot deferral | same | `lawnchair/src/app/lawnchair/LawnchairApp.kt:78`; `UpboxDrawerOrgHooks.java:83` |
| O2 | `0900-drawer-org.patch` | `LawnchairLauncher.onResume` | Refreshes custom tabs on launcher resume | Same hook; refresh worker now skips non-resumed launcher (`2f788e1`) | intended (`2f788e1`) | `LawnchairLauncher.kt:476`; `UpboxDrawerOrgHooks.java:109` |
| O3 | `0900-drawer-org.patch` | `CustomizeDialog` app tags section | Tags section inside first `PreferenceGroup` after hide switch | Restored inside the same group after `dc2db13` moved it outside | regression fixed | `lawnchair/src/app/lawnchair/override/CustomizeDialog.kt:205`; `RefactorAuditTest.kt:19` |
| O4 | `0900-drawer-org.patch` | `AppDrawerPreferences` org entry | Inline `NavigationActionPreference` with title, subtitle, route | `UpboxDrawerOrgEntry()` renders same preference with same text and route | same | `AppDrawerPreferences.kt:94`; `overlay/upbox/src/app/upbox/drawer/ui/DrawerOrgUi.kt:722` |
| O5 | `0900-drawer-org.patch` | `PreferenceNavigation` org route | Registered `UpboxDrawerOrg` composable | `upboxDrawerOrgRoutes()` registers same route after style routes | same | `PreferenceNavigation.kt:134`; `UpboxPreferenceRoutes.kt:99` |
| O6 | `0900-drawer-org.patch` | `UpboxDrawerOrg` route object | Serializable deep link `lawnchair://settings/upbox-drawer-org` | Same data object and deep link in overlay route file | same | `overlay/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:53` |
| O7 | `0900-drawer-org.patch` | `ActivityAllAppsContainerView` active page change | Notifies drawer org after work manager page change | Same call | same | `ActivityAllAppsContainerView.java:680`; `UpboxDrawerOrgHooks.java:193` |
| O8 | `0900-drawer-org.patch` | `ActivityAllAppsContainerView` tabs bound | Configures custom tabs after icon containers register | Same call; overlay keeps stock tabs hidden and restores them (`2f788e1`) | intended (`2f788e1`) | `ActivityAllAppsContainerView.java:769`; `UpboxDrawerOrgHooks.java:146` |
| O9 | `0900-drawer-org.patch` | `ActivityAllAppsContainerView` apps updated | Refreshes custom filters after apps update | Same call | same | `ActivityAllAppsContainerView.java:1275`; `UpboxDrawerOrgHooks.java:234` |
| O10 | `0900-drawer-org.patch` | `setDeviceManagementResources` | Null-safe personal/work tab label and font updates | Early-return helper handles string cache null and both null checks identically | same | `ActivityAllAppsContainerView.java:1495`; `UpboxDrawerSearchHooks.java:32` |
| O11 | `0900-drawer-org.patch` | `shouldShowTabs` | `UpboxDrawerOrgHooks.shouldShowTabs(this, mHasWorkApps)` | Same delegate | same | `ActivityAllAppsContainerView.java:1513`; `UpboxDrawerOrgHooks.java:138` |
| O12 | `0900-drawer-org.patch` | Adapter work utility padding | Work holder or overlay mixed-list holder with work utility view | Helper checks utility view first then same `isWork or usesWorkUtility` condition | same | `ActivityAllAppsContainerView.java:1898`; `UpboxDrawerSearchHooks.java:114` |
| O13 | `0900-drawer-org.patch` | `WorkProfileManager` work utility attach | Posts attach after layout when state enabled, attached and view absent | `scheduleAttach` wraps same post and three guards | same | `WorkProfileManager.java:123`; `UpboxDrawerOrgHooks.java:292` |
| O14 | `0900-drawer-org.patch` | `WorkProfileManager` work state change | Keeps work button reachable in mixed/custom lists | Same call | same | `WorkProfileManager.java:127`; `UpboxDrawerOrgHooks.java:271` |
| O15 | `0900-drawer-org.patch` | `PersonalWorkSlidingTabStrip` selection index | Uses `tabIndexForSelection` result when >= 0 | `tabIndexOrCurrent` returns selection index or fallback; same for real tab strip | same | `PersonalWorkSlidingTabStrip.java:77`; `UpboxDrawerOrgHooks.java:572` |

## Recents provider 1600-1699

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| P1 | `1600-recents-animation-start.patch` | `Compatibility.usesCompactRecentsAnimationStartParcel` | Calls `RecentsAnimationStartCompat.usesCompactLayoutOnDevice()` | Same on-device compact-layout decision | same | `lawnchair/src/app/lawnchair/util/Compatibility.kt:16` |
| P2 | `1600-recents-animation-start.patch` | `Compatibility.isAndroidBaklavaInitial` | Upstream generic Baklava initial check | `RecentsAndroidVersionPolicy.isAndroid16Initial` uses `SDK_INT_FULL`, property, fingerprint | intended (`b34e8c1`) | `Compatibility.kt:48`; `RecentsAnimationStartCompat.kt:28`; `RecentsAndroidVersionPolicyTest` |
| P3 | `1600-recents-animation-start.patch` | `SystemUiProxy` onAnimationStart dispatch | Parses compact/legacy parcel on SDK >= 36 and invokes stub listener | Helper does same guard, parse, listener call, return true | same | `quickstep/src/com/android/quickstep/SystemUiProxy.kt:1430`; `UpboxRecentsAnimationHooks.java:16` |
| P4 | `1600-recents-animation-start.patch` | AOSP Baklava start transaction constant | Upstream `FIRST_CALL_TRANSACTION + 4` | Corrected to `+ 5` for AIDL id 5; documented as Android 16.0 fix | intended (`b34e8c1`) | `SystemUiProxy.kt:1591`; `RecentsAnimationStartParcelTest` |
| P5 | `1610-protolog-guard.patch` | `ActiveGestureProtoLogProxy.logLauncherDestroyed` | Returns when ProtoLog not initialized (`!isProtoLogInitialized`) | Same early return | same | `quickstep/src_protolog/com/android/quickstep/util/ActiveGestureProtoLogProxy.java:68` |
| P6 | `1610-protolog-guard.patch` | `QuickstepProtoLogGroup.isProtoLogInitialized` | Warns once without stack trace while uninitialized, returns initialized state | Helper guard uses same warn-once guard and same tag string, no stack trace | same | `quickstep/src_protolog/com/android/quickstep/util/QuickstepProtoLogGroup.java:46`; `RecentsProtoLogHooks.kt:17`; `UpboxProtoLogGuardTest` |
| P7 | `1620-recents-recovery.patch` | `AbsSwipeUpHandler.onRecentsAnimationCanceled` | Clears queued `mRecentsAnimationStartCallbacks` after unregistering listener | Same call and order | same | `quickstep/src/com/android/quickstep/AbsSwipeUpHandler.java:1054` |
| P8 | `1620-recents-recovery.patch` | `InputConsumerUtils` home/overview consumer decision | Calls `RecentsRecoveryPolicy.shouldUseOverviewForHome` with same five inputs | Helper receives same container/running task/gesture args and passes same booleans | same | `quickstep/src/com/android/quickstep/InputConsumerUtils.kt:554`; `UpboxRecoveryHooks.kt:11`; `RecentsRecoveryPolicyTest` |
| P9 | `1620-recents-recovery.patch` | `InputConsumerUtils` reason message | Home task visible through shell transition message | Same updated text | same | `InputConsumerUtils.kt:608` |
| P10 | `1620-recents-recovery.patch` | `TaskAnimationManager` stale timeout callback | Ignores stale callbacks, notifies canceled listeners on timeout | Same stale check and `newCallbacks.notifyAnimationCanceled()` | same | `quickstep/src/com/android/quickstep/TaskAnimationManager.java:193`; `TaskAnimationManager.java:198`; `RecentsRecoveryPolicyTest` |
| P11 | `1620-recents-recovery.patch` | `TaskAnimationManager` immediate start abort | Calls `notifyAnimationCanceled` when start pending is false and callbacks match | Helper `abortPending` uses same predicate | same | `TaskAnimationManager.java:382`; `UpboxRecoveryHooks.kt:25` |
| P12 | `1630-recents-status.patch` | `QuickActionsPreferences` enabled plumbing | New `enabled` param reaches group, switch and drag handle | Same parameter flow | same | `quickstep` no; `lawnchair/src/app/lawnchair/ui/preferences/components/QuickActionsPreferences.kt:32` |
| P13 | `1630-recents-status.patch` | `ReorderablePreferenceGroup` enabled reset visibility | Reset row hidden when disabled or order default | Same `visible = enabled && localItems != defaultList` | same | `lawnchair/src/app/lawnchair/ui/preferences/components/reorderable/ReorderablePreference.kt:136` |
| P14 | `1630-recents-status.patch` | `ReorderableDragHandle` disabled branch | Early delegate to non-draggable handle before haptics/long-press | Same early call with positional args resolving to same overload | same | `lawnchair/src/app/lawnchair/ui/preferences/components/reorderable/ReorderablePreferenceDefaults.kt:158` |
| P15 | `1630-recents-status.patch` | `PreferencesDashboard` Recents entry | Always visible provider-driven description | Still always visible under `ExpandAndShrink(visible=true)` with same description helper | same | `lawnchair/src/app/lawnchair/ui/preferences/destinations/PreferencesDashboard.kt:204`; `PreferencesDashboard.kt:208` |
| P16 | `1630-recents-status.patch` | `QuickstepPreferences` status card and inactive notice | Status card plus notice when provider inactive | `UpboxRecentsStatusSection` renders both with same handle values | same | `lawnchair/src/app/lawnchair/ui/preferences/destinations/QuickstepPreferences.kt:76`; `RecentsProviderUi.kt:233` |
| P17 | `1630-recents-status.patch` | Translucent background controls gating | Switch and slider enabled only when Recents provider active | Same `recentsActive` on both | same | `QuickstepPreferences.kt:88`; `QuickstepPreferences.kt:97` |
| P18 | `1630-recents-status.patch` | Quick actions gating | `QuickActionsPreferences` enabled only when active | Same flag passed | same | `QuickstepPreferences.kt:110` |
| P19 | `1630-recents-status.patch` | Window corner radius controls gating | Switch and slider enabled only when active | Same flag on both | same | `QuickstepPreferences.kt:122`; `QuickstepPreferences.kt:130` |
| P20 | `1630-recents-status.patch` | Phone taskbar switch gating | Experimental taskbar switch enabled when active | Same flag inside hidden taskbar group | same | `QuickstepPreferences.kt:142` |
| P21 | `1640-recents-fixes.patch` | `LawnchairOverviewActionsView` action layout | Layout helper + per-button enablement after order changes | Same helper calls | same | `LawnchairOverviewActionsView.kt:78`; `RecentsActionButtons.kt:68` |
| P22 | `1640-recents-fixes.patch` | `LawnchairOverviewActionsView.updateActionButtonsEnabled` | Computes hasTasks from hidden flags and calls applyEnabled | Overload computes same hidden flags/disabled flags and calls same applyEnabled | same | `LawnchairOverviewActionsView.kt:82`; `RecentsActionButtons.kt:37` |
| P23 | `1640-recents-fixes.patch` | `TaskOverlayFactoryImpl` overlay binding | Binds callbacks and lock even if thumbnail null | `alwaysBindOverlay()` returns true, so same unconditional binding | same | `lawnchair/src/app/lawnchair/overview/TaskOverlayFactoryImpl.kt:28`; `RecentsActionButtons.kt:27` |
| P24 | `1640-recents-fixes.patch` | About version subtitle | `BuildConfig.MAJOR_VERSION` | `BuildConfig.VERSION_DISPLAY_NAME` full version | same | `PreferencesDashboard.kt:110` |
| P25 | `1640-recents-fixes.patch` | `TaskCornerRadius.getTaskCornerRadius` | Override dimension if present else dialog corner | Helper overload uses same overridden radius and `Themes.getDialogCornerRadius` fallback | same | `quickstep/src/com/android/quickstep/util/TaskCornerRadius.java:36`; `RecentsCornerRadius.kt:11` |
| P26 | `1640-recents-fixes.patch` | `OverviewActionsView.setCallbacks` | Refreshes per-button gating on callback change | Same | same | `quickstep/src/com/android/quickstep/views/OverviewActionsView.java:228` |
| P27 | `1640-recents-fixes.patch` | `OverviewActionsView.updateHiddenFlags` | Refreshes per-button gating when tasks hidden/shown | Same | same | `OverviewActionsView.java:267` |
| P28 | `1640-recents-fixes.patch` | `OverviewActionsView.updateDisabledFlags` and accessors | Hook calls base gating; protected flag getters | Still calls gating hook (direct setViewEnabled then hook, final root/per-button state same); getters public for overlay | same | `OverviewActionsView.java:286`; `OverviewActionsView.java:289` |
| P29 | `1640-recents-fixes.patch` | `getActionsViewBottomMargin` | Height minus task bottom, top margin, actions height, then taskbar clearance | `bottomMarginPxForTask` computes same base and calls same clearance policy | same | `OverviewActionsView.java:429`; `RecentsActionBarLayout.kt:14`; `RecentsActionBarLayoutPolicyTest` |
| P30 | `1640-recents-fixes.patch` | `RecentsDismissUtils` scroll flag clear | Unconditional clear after both dismiss settle paths | Same two calls | same | `RecentsDismissUtils.kt:455`; `RecentsDismissUtils.kt:1316` |
| P31 | `1640-recents-fixes.patch` | `RecentsView.getTaskSize` fit | Offset task rect up by taskbar clearance | Fit through `RecentsChromeLayout.adjustTaskRect` including chrome/taskbar clearance | intended (`b34e8c1`) | `RecentsView.java:2459`; `RecentsChromeLayout.kt:85`; `RecentsChromeGeometryTest` |
| P32 | `1640-recents-fixes.patch` | `RecentsView` settle scroll gate | Clears `DISABLED_SCROLLING` when settled | Same call placed before thumbnail update | same | `RecentsView.java:5899` |
| P33 | `1640-recents-fixes.patch` | `TaskView` overlay refresh and scroll flag | Refreshes overlay when thumbnail arrives; clears scroll flag after update | Same two calls | same | `quickstep/src/com/android/quickstep/views/TaskView.kt:898`; `TaskView.kt:907` |
| P34 | `1650-recents-background.patch` | `QuickstepPreferences` background controls | Inserts `UpboxRecentsBackgroundControls(recentsActive)` | Same controls call | same | `QuickstepPreferences.kt:100` |
| P35 | `1650-recents-background.patch` | `LawnchairScrimView` bind | Binds Recents background layer in constructor | Same | same | `lawnchair/src/app/lawnchair/views/LawnchairScrimView.kt:21` |
| P36 | `1650-recents-background.patch` | `BaseDepthControllerImpl` blur adjust | Adjust overview blur before applying blur | Final stack calls same three-argument helper (depth included) as baseline | same | `quickstep/src/com/android/quickstep/util/BaseDepthControllerImpl.java:266`; `RecentsBackgroundHooks.kt:125` |
| P37 | `1660-recents-stability.patch` | `DeviceProfileOverrides` phone taskbar | Disables experimental phone taskbar | Same false value | same | `lawnchair/src/app/lawnchair/DeviceProfileOverrides.kt:133` |
| P38 | `1660-recents-stability.patch` | `PreferenceManager` corner radius prefs | Removes recreate triggers for live corner radius | Same constructors without recreate | same | `lawnchair/src/app/lawnchair/preferences/PreferenceManager.kt:130` |
| P39 | `1660-recents-stability.patch` | Corner radius slider range | Range 0..150 including sharp corners | Same | same | `QuickstepPreferences.kt:129` |
| P40 | `1660-recents-stability.patch` | Phone taskbar settings group | Hidden behind `&& false` | Same | same | `QuickstepPreferences.kt:135` |
| P41 | `1660-recents-stability.patch` | `LawnchairUtils.getWindowCornerRadius` | Custom clamped radius when override enabled | Helper clamps same preference radius | same | `lawnchair/src/app/lawnchair/util/LawnchairUtils.kt:145`; `RecentsCornerRadius.kt:32` |
| P42 | `1660-recents-stability.patch` | `ImageActionsApi` share and preview feedback | Shows missing-preview toast and share failure toast before callback | Helper `shareFailed` shows same toast then runs callback if nonnull | same | `quickstep/src/com/android/quickstep/ImageActionsApi.java:89`; `ImageActionsApi.java:101`; `RecentsActionFeedback.kt:58` |
| P43 | `1660-recents-stability.patch` | `ImageActionsApi.saveScreenshot` | Begin readiness gate then save, toast on failure | Begin gate unchanged; helper calls save with same args and toast on false | same | `ImageActionsApi.java:127`; `UpboxImageActionHooks.java:20` |
| P44 | `1660-recents-stability.patch` | `SystemUiProxy.takeScreenshot` | Boolean success, logs failure, false on missing proxy | Helper catches Throwable, logs same tag/message, returns false when null | same | `SystemUiProxy.kt:520`; `UpboxSystemUiHooks.java:13` |
| P45 | `1660-recents-stability.patch` | `TaskOverlayFactory.saveScreenshot` | Missing thumbnail shows preview toast and returns | Helper overload resolves view context and returns true, same branch | same | `quickstep/src/com/android/quickstep/TaskOverlayFactory.java:241`; `RecentsActionFeedback.kt:42` |
| P46 | `1660-recents-stability.patch` | `ImageActionUtils.saveScreenshot` | Returns false for null bitmap or thrown error; propagates service boolean | Same null check, return value and catch path | same | `quickstep/src/com/android/quickstep/util/ImageActionUtils.java:82`; `ImageActionUtils.java:84` |
| P47 | `1660-recents-stability.patch` | `ImageActionUtils.startShareIntent` feedback | Missing preview toast; failure callback shows share failed toast | Same two toasts on same paths | same | `ImageActionUtils.java:156`; `ImageActionUtils.java:161` |
| P48 | `1660-recents-stability.patch` | `DeviceProfile.isTaskBarEnabled` | Enabled only when not phone and pref cached true | Helper returns same boolean expression | same | `src/com/android/launcher3/DeviceProfile.java:403`; `UpboxDeviceProfileHooks.java:13` |
| P49 | `1670-recents-power-tools.patch` | `LawnchairOverviewActionsView` button bind | Binds one-time tips and long press for share, lock, screenshot | Helper finds same views by id and passes lambdas resolving current `mCallbacks` | same | `LawnchairOverviewActionsView.kt:43`; `RecentsLongPressActions.kt:32` |
| P50 | `1670-recents-power-tools.patch` | `LawnchairOverviewActionsView` clear-all listener | Wraps clear-all click with tip and long-press clear-others | Same helper call | same | `LawnchairOverviewActionsView.kt:102`; `RecentsLongPressActions.kt:87` |
| P51 | `1670-recents-power-tools.patch` | Long-press action subtitles | Replaces descriptions for screenshot/share/locked/clear-all | Same four strings | same | `QuickstepPreferences.kt:49`; `QuickstepPreferences.kt:55`; `QuickstepPreferences.kt:66`; `QuickstepPreferences.kt:72` |
| P52 | `1670-recents-power-tools.patch` | Power controls preference | Inserts `UpboxRecentsPowerControls(recentsActive)` | Same | same | `QuickstepPreferences.kt:101` |
| P53 | `1670-recents-power-tools.patch` | `RecentsDismissUtils` focused task plumbing | Optional `keepTaskView` reaches clear-all and partial clear | Same signatures and forwarding | same | `RecentsDismissUtils.kt:359`; `RecentsDismissUtils.kt:408` |
| P54 | `1670-recents-power-tools.patch` | `RecentsDismissUtils` global delete keep predicate | Snapshots `keepTaskIds` before async getTasks and skips matching groups | Restored snapshot and predicate; refactor had read live `keepTaskView.taskIds` in callback | regression fixed | `RecentsDismissUtils.kt:476`; `RecentsDismissUtils.kt:483`; `RefactorAuditTest.kt:31` |
| P55 | `1670-recents-power-tools.patch` | `RecentsView` window visibility info bar | Refreshes info bar on visible, hides progress outside | Same calls; info bar top margin uses status inset geometry (`b34e8c1`) | intended (`b34e8c1`) | `RecentsView.java:1246`; `RecentsInfoBar.kt:53`; `RecentsChromeGeometryTest` |
| P56 | `1670-recents-power-tools.patch` | `RecentsView` dismiss refresh | Schedules info bar refresh after recycling task views | Same call | same | `RecentsView.java:1364`; `RecentsInfoBar.kt:219` |
| P57 | `1670-recents-power-tools.patch` | `RecentsView.createAllTasksDismissAnimation` | Overload with excluded task; skips focused task and keeps animation end gating | Same overload, skip and end listener conditions | same | `RecentsView.java:4444`; `RecentsView.java:4454`; `RecentsView.java:4465` |
| P58 | `1670-recents-power-tools.patch` | `RecentsView.dismissAllTasksExceptFocused` | Iterates task views, skips focused/locked, runs 300 ms dismiss animation | Helper uses same loop, lock check, 300 ms duration and first match return | same | `RecentsView.java:4476`; `UpboxRecentsViewHooks.java:16` |
| P59 | `1670-recents-power-tools.patch` | `RecentsView` overview progress info bar fade | Calls `RecentsInfoBar.onOverviewProgress` with content alpha | Same position before visibility branch | same | `RecentsView.java:4689`; `RecentsInfoBar.kt:181` |
| P60 | `1670-recents-power-tools.patch` | `TaskView` card-header long press | Replaces stock task menu with quick actions popup | Helper resolves same icon anchor and task container then shows same menu | same | `TaskView.kt:1320`; `RecentsCardQuickActions.kt:28` |

## Recents UI 1700-1799

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| U1 | `1700-recents-bg-transition.patch` | `LawnchairScrimView.setBackgroundColor` | Super called with scrim color adjusted by background hook | Same wrap and super call | same | `LawnchairScrimView.kt:24`; `RecentsBackgroundHooks.kt:160` |
| U2 | `1700-recents-bg-transition.patch` | `AbsSwipeUpHandler` live swipe progress | Calls background `onSwipeUpProgress` with visibility/home/progress args before transition check | Same call, order and `max(shift, scroll progress)` | same | `AbsSwipeUpHandler.java:934` |
| U3 | `1700-recents-bg-transition.patch` | `AbsSwipeUpHandler.setEndTarget` | Clears live background on HOME end target | Same guard and call | same | `AbsSwipeUpHandler.java:1422` |
| U4 | `1700-recents-bg-transition.patch` | `AbsSwipeUpHandler.invalidateHandlerWithLauncher` | Clears live background when gesture settles or cancels | Same call at method start | same | `AbsSwipeUpHandler.java:2196` |
| U5 | `1700-recents-bg-transition.patch` | `BaseDepthControllerImpl.refreshDepthAndBlur` | Public method calls `applyDepthAndBlur()` | Same | same | `BaseDepthControllerImpl.java:223` |
| U6 | `1700-recents-bg-transition.patch` | `BaseDepthControllerImpl` overview blur hook | Passes depth to background blur policy | Same three-argument hook | same | `BaseDepthControllerImpl.java:266` |
| U7 | `1710-recents-onehanded-gestures.patch` | One-handed controls preference | Inserts `UpboxRecentsErgonomicsControls(recentsActive)` | Same | same | `QuickstepPreferences.kt:102` |
| U8 | `1710-recents-onehanded-gestures.patch` | `TaskViewLaunchTouchController.onInterceptTouchEvent` | Delegates swipe-down intercept before upstream checks | Same first call and return true | same | `TaskViewLaunchTouchController.kt:111` |
| U9 | `1710-recents-onehanded-gestures.patch` | `TaskViewLaunchTouchController.onControllerTouchEvent` | Delegates swipe-down touch before detector touch | Same short-circuit OR expression | same | `TaskViewLaunchTouchController.kt:137` |
| U10 | `1710-recents-onehanded-gestures.patch` | `TaskViewTouchControllerDeprecated.onInterceptTouchEvent` | Delegates swipe-down intercept before upstream checks | Same | same | `TaskViewTouchControllerDeprecated.java:142` |
| U11 | `1710-recents-onehanded-gestures.patch` | `TaskViewTouchControllerDeprecated.onControllerTouchEvent` | Delegates swipe-down touch and returns true early | Same | same | `TaskViewTouchControllerDeprecated.java:215` |
| U12 | `1710-recents-onehanded-gestures.patch` | `RecentsView` one-handed visibility | Calls `RecentsOneHanded.onVisibility` after info-bar visibility handling | Same call; helper uses fitted task bottom and strip clearance (`b34e8c1`) | intended (`b34e8c1`) | `RecentsView.java:1248`; `RecentsOneHanded.kt:186` |
| U13 | `1710-recents-onehanded-gestures.patch` | `RecentsView` one-handed overview progress | Calls `RecentsOneHanded.onOverviewProgress` after info bar | Call order restored to baseline (after icon strip); helper uses fitted bottom (`b34e8c1`, intended) | regression fixed | `RecentsView.java:4691`; `RefactorAuditTest.kt:48` |
| U14 | `1710-recents-onehanded-gestures.patch` | `RecentsView` one-handed layout | Calls `RecentsOneHanded.onLayout` at end of layout | Same call | same | `RecentsView.java:4877`; `RecentsOneHanded.kt:44` |
| U15 | `1710-recents-onehanded-gestures.patch` | `TaskView.upboxOneHandedOffsetY` | Field triggers `applyTranslationY` on change | Same field setter | same | `TaskView.kt:484` |
| U16 | `1710-recents-onehanded-gestures.patch` | `TaskView.upboxSwipeDownPullY` | Field triggers `applyTranslationY` on change | Same field setter | same | `TaskView.kt:486` |
| U17 | `1710-recents-onehanded-gestures.patch` | `TaskView.applyTranslationY` offsets | Adds one-handed and swipe-down offsets to persistent translation | Same three-term sum | same | `TaskView.kt:1893` |
| U18 | `1720-recents-icon-strip.patch` | `LawnchairOverviewActionsView.updateLockAction` | Refreshes lock badges in icon strip after lock state change | Same call | same | `LawnchairOverviewActionsView.kt:98`; `RecentsIconStrip.kt:76` |
| U19 | `1720-recents-icon-strip.patch` | `RecentsView` icon strip visibility | Calls `RecentsIconStrip.onVisibility` after one-handed visibility | Same; helper layout/action-bar translation updated by `b34e8c1` | intended (`b34e8c1`) | `RecentsView.java:1249`; `RecentsIconStrip.kt:49` |
| U20 | `1720-recents-icon-strip.patch` | `RecentsView` icon strip attach | Attaches strip controller after clear-all listener | Same call | same | `RecentsView.java:1263`; `RecentsIconStrip.kt:37` |
| U21 | `1720-recents-icon-strip.patch` | `RecentsView` dismiss tasks changed | Calls `RecentsIconStrip.onTasksChanged` after info bar schedule | Same | same | `RecentsView.java:1365`; `RecentsIconStrip.kt:69` |
| U22 | `1720-recents-icon-strip.patch` | `RecentsView` add task changed | Calls `RecentsIconStrip.onTasksChanged` after hidden flags clear | Same | same | `RecentsView.java:1402` |
| U23 | `1720-recents-icon-strip.patch` | `RecentsView` icon strip overview progress | Calls icon strip progress between info bar and one-handed | Restored this exact baseline order after `dc2db13` swapped lines | regression fixed | `RecentsView.java:4690`; `RefactorAuditTest.kt:48` |
| U24 | `1720-recents-icon-strip.patch` | `RecentsView` icon strip layout | Calls `RecentsIconStrip.onLayout` after one-handed layout | Same; helper reserves layout space in chrome (`b34e8c1`) | intended (`b34e8c1`) | `RecentsView.java:4878`; `RecentsIconStrip.kt:64`; `RecentsChromeGeometryTest` |
| U25 | `1720-recents-icon-strip.patch` | `RecentsView` page changed | Calls `RecentsIconStrip.onPageChanged` when settling page | Same | same | `RecentsView.java:5900` |
| U26 | `1730-recents-modes-search-sort.patch` | Layout controls preference | Inserts `UpboxRecentsLayoutControls(recentsActive)` before quick actions | Same | same | `QuickstepPreferences.kt:106` |
| U27 | `1730-recents-modes-search-sort.patch` | `RecentsView` alt overlay visibility | Calls `RecentsAltModeOverlay.onVisibility` after icon strip | Same; overlay add/chrome/search-window integrated by `b34e8c1`, `4761a89` | intended (`b34e8c1`, `4761a89`) | `RecentsView.java:1250`; `RecentsAltModeOverlay.kt:96` |
| U28 | `1730-recents-modes-search-sort.patch` | `RecentsView` alt overlay attach | Attaches overlay controller after icon strip attach | Same | same | `RecentsView.java:1264`; `RecentsAltModeOverlay.kt:74` |
| U29 | `1730-recents-modes-search-sort.patch` | `RecentsView` alt overlay overview progress | Calls alt overlay progress after three other chrome hooks | Same after restored order; helper chrome/search behavior from intended commits | intended (`b34e8c1`, `4761a89`) | `RecentsView.java:4692`; `RecentsAltModeOverlay.kt:103` |
| U30 | `1730-recents-modes-search-sort.patch` | `RecentsView` alt overlay layout | Calls `RecentsAltModeOverlay.onLayout` after icon strip layout | Same | same | `RecentsView.java:4879` |
| U31 | `1730-recents-modes-search-sort.patch` | `RecentsView` scroll changed | Calls alt overlay `onScroll` before remote handle scroll update | Same | same | `RecentsView.java:6895` |
| U32 | `1730-recents-modes-search-sort.patch` | `TaskView.upboxStyleScale` | Field triggers `applyScale` on change | Same | same | `TaskView.kt:488` |
| U33 | `1730-recents-modes-search-sort.patch` | `TaskView.upboxStyleTranslationX` | Field triggers `applyTranslationX` on change | Same | same | `TaskView.kt:490` |
| U34 | `1730-recents-modes-search-sort.patch` | `TaskView.upboxStyleTranslationY` | Field triggers `applyTranslationY` on change | Same | same | `TaskView.kt:492` |
| U35 | `1730-recents-modes-search-sort.patch` | `TaskView.upboxStyleAlpha` | MultiPropertyDelegate using new Alpha.UpboxStyle | Same delegate and enum entry | same | `TaskView.kt:499`; `TaskView.kt:2015` |
| U36 | `1730-recents-modes-search-sort.patch` | `TaskView.launchWithAnimation` | Calls `RecentsAltModeOverlay.beforeLaunch(recentsView)` before launch | Same call; overlay search window reset/reset task added by intended commits | intended (`4761a89`) | `TaskView.kt:1371`; `RecentsAltModeOverlay.kt:118` |
| U37 | `1730-recents-modes-search-sort.patch` | `TaskView.applyScale` | Multiplies scale by style scale | Same multiplication | same | `TaskView.kt:1873` |
| U38 | `1730-recents-modes-search-sort.patch` | `TaskView.applyTranslationX` | Adds style translation X to persistent X | Same sum | same | `TaskView.kt:1884` |
| U39 | `1730-recents-modes-search-sort.patch` | `TaskView.resetTask` | Resets style scale/translations/alpha and rotation in hook | Helper conditionally resets same six fields | same | `TaskView.kt:1983`; `RecentsHorizontalStyles.kt:88` |
| U40 | `1740-recents-preview-blur.patch` | Preview blur controls preference | Inserts `UpboxRecentsPreviewBlurControls(recentsActive)` | Same | same | `QuickstepPreferences.kt:103` |
| U41 | `1740-recents-preview-blur.patch` | `TaskView.onRecycle` clear | Clears per-app preview blur before task containers destroy | Same call (comment order only changed) | same | `TaskView.kt:733`; `RecentsPreviewBlur.clear` |
| U42 | `1740-recents-preview-blur.patch` | `TaskView.setOrientationState` apply | Applies preview blur after orientation state | Same | same | `TaskView.kt:1054` |
| U43 | `1750-recents-live-tile-recovery.patch` | `AbsSwipeUpHandler` cancel cleanup state mask | Runs cancel reset on launcher-present + gesture-cancelled without launcher-started | Same state mask | same | `AbsSwipeUpHandler.java:478` |
| U44 | `1750-recents-live-tile-recovery.patch` | `AbsSwipeUpHandler` canceled snapshot completion | Calls `onRecentsAnimationComplete` when snapshots null | Same call in onRecentsAnimationStart callback | same | `AbsSwipeUpHandler.java:584` |
| U45 | `1750-recents-live-tile-recovery.patch` | `AbsSwipeUpHandler.invalidateHandler` invisibility clear | Clears invisibility flags before launcher start unless launcher already started or container null | Helper checks same two guards | same | `AbsSwipeUpHandler.java:2177`; `UpboxRecentsHandlerHooks.java:14` |
| U46 | `1750-recents-live-tile-recovery.patch` | `AbsSwipeUpHandler.invalidateHandlerWithLauncher` pending invisibility | Keeps pending flag only for started launcher heading HOME | Helper returns early on null container then same predicate | same | `AbsSwipeUpHandler.java:2247`; `UpboxRecentsHandlerHooks.java:21` |
| U47 | `1750-recents-live-tile-recovery.patch` | `RecentsViewModel.onReset` | Clears running task ids and enables screenshot mode | Same two updates after visible tasks clear | same | `quickstep/src/com/android/quickstep/recents/viewmodel/RecentsViewModel.kt:72` |
| U48 | `1750-recents-live-tile-recovery.patch` | `LiveTileView.onDraw` | Skips clear punch when preview blur suppresses live tile | Same early return | same | `quickstep/src/com/android/quickstep/task/thumbnail/LiveTileView.kt:39` |
| U49 | `1750-recents-live-tile-recovery.patch` | `TaskThumbnailView` state change | Refreshes preview blur frost cover after drawing state | Same call | same | `quickstep/src/com/android/quickstep/task/thumbnail/TaskThumbnailView.kt:133` |
| U50 | `1750-recents-live-tile-recovery.patch` | `RecentsView.setRecentsAnimationTargets` recovery | Recovers static state when controller/targets cleared; reload snapshot from 1760 | Helper same decision, flags, screenshot mode and reload | same | `RecentsView.java:5971`; `UpboxRecentsViewHooks.java:28` |
| U51 | `1750-recents-live-tile-recovery.patch` | `RecentsView.switchToScreenshot` without controller | Forces screenshot mode before running finish callback | Same guard and call | same | `RecentsView.java:6585` |
| U52 | `1760-recents-deferred-reset-guard.patch` | `RecentsView.mUpboxResetRunnable` | Cancellable runnable field initialized to `this::onReset` | Same field | same | `RecentsView.java:726` |
| U53 | `1760-recents-deferred-reset-guard.patch` | Deferred reset scheduling | Removes pending reset then posts runnable on main executor | Same remove/post pair | same | `RecentsView.java:2820` |
| U54 | `1760-recents-deferred-reset-guard.patch` | `RecentsView.onReset` guard | Skips reset while gesture active | Same `shouldApplyDeferredReset(isGestureActive())` return | same | `RecentsView.java:2824`; `RecentsLiveTileRecoveryPolicyTest` |
| U55 | `1760-recents-deferred-reset-guard.patch` | `onGestureAnimationStart` cancel pending reset | Removes pending reset before new gesture state | Same | same | `RecentsView.java:2947` |
| U56 | `1760-recents-deferred-reset-guard.patch` | `showCurrentTask` cancel pending reset | Removes pending reset before showing running task | Same | same | `RecentsView.java:3091` |
| U57 | `1760-recents-deferred-reset-guard.patch` | `setRunningTaskViewShowScreenshot` visibility | Hook promoted private method to package/protected accessor | Same implementation, protected for overlay call | same | `RecentsView.java:3225` |
| U58 | `1760-recents-deferred-reset-guard.patch` | `setRecentsAnimationTargets` reload flag | Reloads snapshot after entering static screenshot mode | Passes true to same helper; baseline inline reloaded unconditionally inside recovery branch | same | `RecentsView.java:5971`; `UpboxRecentsViewHooks.java:28` |
| U59 | `1760-recents-deferred-reset-guard.patch` | `onRecentsAnimationComplete` snapshot reload | Reloads running task snapshot after forcing screenshot mode | Helper uses same running-task/thumbnail checks and flags refresh | same | `RecentsView.java:6104`; `UpboxRecentsViewHooks.java:47` |
| U60 | `1760-recents-deferred-reset-guard.patch` | `switchToScreenshot` snapshot reload | Reloads running task snapshot when controller null | Same helper call after forcing screenshot mode | same | `RecentsView.java:6586` |

## Questions for Dennis

None. Every baseline difference in the listed ranges was either unchanged
behaviour, a fix of a refactor regression, or one of the intended later changes
`b34e8c1`, `2f788e1` or `4761a89`.
