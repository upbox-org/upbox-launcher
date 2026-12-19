# Wobblechair features

This document contains the detailed feature documentation for Wobblechair:
settings paths, preference keys, migrations, backup and privacy behavior, fonts,
gestures, search, fallback icons, folders and badges. For the
project overview see [README.md](../README.md); for the overlay architecture,
upstream hooks, patch budgets, building, releases and emulator details see
[development.md](development.md).

## Table of contents

- [No Google by default](#no-google-by-default)
- [Branding and About](#branding-and-about)
- [Recents screen and provider status](#recents-screen-and-provider-status)
- [Gestures](#gestures)
- [Swipe actions, webhooks and templates](#swipe-actions-webhooks-and-templates)
- [App drawer search bar](#app-drawer-search-bar)
- [App drawer organization](#app-drawer-organization)
- [Extended search](#extended-search)
- [Popup menus](#popup-menus)
- [Work profile badge](#work-profile-badge)
- [Fallback icons](#fallback-icons)
- [Folder and notification badge styling](#folder-and-notification-badge-styling)
- [Backup and restore](#backup-and-restore)
- [Automatic backups, settings file and privacy screen](#automatic-backups-settings-file-and-privacy-screen)
- [Fonts](#fonts)

## No Google by default

Wobblechair works without Google services and removes dead ends:

- **Search:** the QSB and the drawer web search default to Brave Search (`https://search.brave.com/search?q=...`). Remote live-information defaults cannot switch a fresh install to Google; existing user choices are kept, and Google remains selectable.
- **Store links:** Play Store web URLs and intents are gone. Download actions use `market://details?id=<package>` and are handled by any installed store (for example Aurora Store or F-Droid). If no app handles `market://`, the action is hidden instead of opening a browser.
- **Google modes:** At a Glance modes (`Google`, `Google Search`), the hotseat `Google search bar` mode and Lens are hidden when their required Google app is not installed; no disabled dead entries remain.
- **Default workspace:** fresh installs use a neutral layout without a Google folder or Play Store items. Existing installations are unchanged.
- **Cleanup:** unused GMS font certificates (`res/values/font_certs.xml`) are removed. The global ASI search entry checks for `SearchUiManager` and catches compatibility failures so it cannot crash on ROMs where Lawnchair is the recents provider but Android System Intelligence is missing.
- **Remaining:** the Google feed / minus-one integration (G1 in the [Google dependency audit](google-dependency-audit.md)) is intentionally unchanged and open.

## Branding and About

User-facing self-references now say **Wobblechair** instead of Lawnchair across the visible launcher strings: notification and permission hints, accessibility descriptions, onboarding, widget and mode labels, restart and bug-report labels, foldable grid text and QuickSwitch warnings. `overlay/upbox/res-branding` holds one branded resource override per locale, loaded through the `debug` and `release` source sets, so upstream localized files and their copyright headers stay untouched. English and German About-specific strings live in `overlay/upbox/res/values/strings.xml` and `overlay/upbox/res/values-de/strings.xml`. Provenance notes such as "Unofficial fork based on Lawnchair 16-dev" and "Inoffizieller Fork auf Basis von Lawnchair 16-dev" stay accurate, as do the `.lawnchairbackup` format, the legacy `Lawnchair_Backup` manual backup file name, upstream package and class names, copyright headers and the upstream licence text. Live information is off by default so upstream Lawnchair announcements and their links are not fetched; the switch remains available under **General > Updates**.

**Settings > About** presents Wobblechair as an independent fork: the Wobblechair icon and name, version information and the fork provenance note, with links only to `upbox-org/upbox-launcher` (GitHub and Issues). The upstream support, bug tracker, translation, donation, chat and social links are removed. Upstream Lawnchair core and support contributors remain listed under **Upstream: Lawnchair Team and Contributors**, with a note that they maintain and support Lawnchair upstream and not Wobblechair. Short credits for Fugueti Launcher, Pixelarticons and Fontsource are shown separately, and the open-source **Acknowledgements** licences screen stays unchanged. `AboutBrandingTest` covers contributor grouping, header links, string rules and override completeness.

## Recents screen and provider status

**Root access via KernelSU-Next or a Magisk-compatible root module is strictly required, and there is no non-root way to make Wobblechair the Recents provider on Android.** Android protects `android.permission.MANAGE_ACTIVITY_TASKS` with the `signature|recents` protection level and grants it only at boot to the package named by `config_recentsComponentName`; the boot-time static resource overlay and the `system_ext/priv-app` Wobblechair copy can only be supplied by a root module. The standalone [`upbox_recents`](../tools/kernelsu/upbox_recents/README.md) module provides both for Android 16, and its README covers installation, `customize.sh` permissions, live `module.prop` status, `action.sh`, `verify-device.sh` and rescue paths. The in-app status probe described below is read-only and works without root; it only reports whether the provider is active.

The **Recents screen** settings page (`QuickstepPreferences`, German **Zuletzt verwendet**) is always shown on the Settings dashboard, even when Wobblechair is not the active Android Recents provider. Its live subtitle shows **Active** plus the existing summary (`Clear all button, corner radius`) while active, or **Not active** while inactive. The dashboard status refreshes when the settings screen resumes.

At the top of the Recents screen a status card shows **Active** or **Not active** with the detected reason when inactive:

- **OVERLAY_MISSING:** `android:string/config_recentsComponentName` does not point to Wobblechair, is empty or malformed, or the framework resource is missing. The configured component value is shown as a diagnostic.
- **PERMISSION_MISSING:** the overlay points to Wobblechair, but `android.permission.MANAGE_ACTIVITY_TASKS` is not granted (for example because the boot-time static overlay is missing or a `/data/app` update shadows the system app).
- **SERVICE_INACTIVE:** the overlay matches and the permission is granted, but `LawnchairApp.isRecentsEnabled` is false, so Quickstep is not enabled for this package or Android version.

The card also lists the configured Recents component, `MANAGE_ACTIVITY_TASKS` (Granted / Not granted) and Quickstep status (Enabled / Disabled), and has a **Refresh** button. The probe reads the framework resource and permission through `checkSelfPermission` without requiring root, but making the provider active still requires the root module. The pure Kotlin state machine is `RecentsProviderEvaluator` in `upbox/src/app/upbox/recents/model/`, the Android probe is `RecentsStatusProbe.inspect(context)` in `upbox/src/app/upbox/recents/`, and all status card and notice composables are in `upbox/src/app/upbox/recents/ui/RecentsProviderUi.kt`. English and German strings live in `overlay/upbox/res/values/strings.xml` and `overlay/upbox/res/values-de/strings.xml`.

**Provider module live status:** the standalone root module refreshes `module.prop` `description=` through `status.sh` and shows the current state on its KernelSU-Next module card: `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`, `[WARN] Active, shadowed by /data/app update (backup + pm uninstall-system-updates)`, `[SKIP] Kill switch /data/local/tmp/upbox-recents-off present`, `[ERR] Overlay mount failed` or `[ERR] MANAGE_ACTIVITY_TASKS not granted`. Tapping the module's **Action** button runs the non-destructive `action.sh` report and refreshes `description=`. `customize.sh` sets `0755` on `action.sh`, `post-fs-data.sh` and `service.sh` and `0644` on `status.sh` during installation, clears a stale kill switch and warns about legacy QuickSwitch or `/data/app/` shadowing. `verify-device.sh` checks the complete device state from the host and can compare the installed APK SHA-256.

The Settings dashboard About subtitle uses the full `BuildConfig.VERSION_DISPLAY_NAME` (`Wobblechair 0.3.0-dev`) instead of splitting the major version from `VERSION`. The effective `values-en-rGB`, `values-de` and `values-de-rDE` resources keep no stray Lawnchair self references; localized overrides replace them with Wobblechair and the `AboutBrandingTest` audit checks every one of those locales.

The Recents action buttons stay reliable on the focused card. `Screenshot`, `Share` and `Lens` are the only actions gated by the scrolling, rotation and missing-thumbnail flags; stale scrolling and no-thumbnail flags are cleared when a page settles or the thumbnail binds and callbacks are refreshed for the focused task. `App locking` stays enabled for any focused task (even before its thumbnail exists), and `Clear all` stays enabled whenever tasks exist. On phone width the four enabled buttons switch to a compact equal-width, two-line layout so every label remains inside the screen without right-edge clipping. Both the compact and spaced rows use equal left and right outer padding, equal pill gaps and centered icon plus label gravity, so 1 to 4+ buttons sit visually centered with zero left bias (`RecentsActionButtonPolicy` and `RecentsActionButtonLayoutPolicy`, covered by JVM tests for button symmetry at several widths and densities).

**Long-press actions on the four Recents buttons (0.3.0-dev):** `Screenshot`, `Share`, `Lock/Unlock` and `Clear all` accept a long press with `LONG_PRESS` haptic feedback. `Clear all` closes all other unlocked apps while keeping the focused task and locked apps open (`RecentsView.dismissAllTasksExceptFocused`, filtered by `RecentsLongPressPolicy`; the partial clear and global cleanup in `RecentsDismissUtils` both skip the focused task). `Lock/Unlock` unlocks all locked apps in Recents and shows `Unlocked N apps` or `No apps locked`. `Screenshot` saves the focused preview bitmap through the cache FileProvider URI and launches `ACTION_EDIT` with `image/png` plus read and write URI grants, showing a localized fallback Toast when the preview is missing, saving fails or no editor exists. `Share` copies the same preview URI to the clipboard with `ClipboardManager.setPrimaryClip` and shows a Toast. Each of the four buttons draws a tiny low-opacity bottom-right triangle as a foreground drawable with zero layout shift, short-tapping one for the first time shows a one-time localized tip Toast (per-button flags in `RecentsPowerPrefs`), and the Quick action switches in Recents settings show concise `Long-press: ...` subtitles (English and German).

**Optional memory and app-count pill (0.3.0-dev):** **Show memory & app count** (default off) sits in the General group of the Recents settings page, disabled while Recents is not active. When enabled, a compact top-center pill below the status bar shows free and total RAM from `ActivityManager.MemoryInfo` plus open app counts, for example `3.8 / 8.0 GB free · 7 apps` and `· N locked` when locked tasks exist. It refreshes when Recents opens, after task dismissal, on lock or unlock and on Clear all, fades with Overview progress and hides outside Overview. The setting and one-time tip flags live in the backed-up main launcher SharedPreferences (`upbox_recents_show_info_bar`, `upbox_recents_tip_clear_all`, `upbox_recents_tip_lock`, `upbox_recents_tip_screenshot`, `upbox_recents_tip_share`) through the self-contained `RecentsPowerPrefs` store with listeners; `RecentsInfoBarPolicy` formats RAM and counts and `RecentsInfoBar` renders the pill. `PreferenceManager.kt` and `PreferenceManager2.kt` remain untouched.

**One-handed reach and swipe-down card gestures (0.3.0-dev):** In the General group of the Recents settings page, gated on active Recents, **One-handed reach** offers **Off** (default), **Follow Android one-handed mode** and **Always on**. When a mode other than Off is selected, **Offset height** reveals a slider from 0 to 140 dp (default 64 dp). Outside the settings page, One-handed reach shifts Overview task cards downward by the configured offset, clamped by `RecentsOneHandedPolicy` to the free space above the bottom action bar and the safe bottom bound so cards never overlap the action buttons or leave the screen; the offset fades with Overview content progress and resets cleanly when leaving Overview, swiping up to Home or launching an app. In Follow Android one-handed mode the launcher reads Android's `Settings.Secure` keys `one_handed_mode_activated` and `one_handed_mode_enabled` safely (missing values or exceptions default to off) and registers a `ContentObserver` while that mode is selected so toggling Android One-Handed Mode takes effect immediately. **Swipe down on card** offers **Off** (default), **Lock or unlock app** and **Split screen**. When an action is selected, dragging a task card down past the threshold shows a light damped pull and a tick haptic, snaps the card back and runs the action: **Lock or unlock app** toggles the task in the existing app-lock store, refreshes the Lock/Unlock action button and shows a brief localized Toast naming the app and its new lock state; **Split screen** calls `RecentsView.initiateSplitSelect` for that task and shows a localized fallback Toast when the task is not dockable, is excluded from Recents or the call fails. Normal swipe-up dismissal and horizontal card scrolling are untouched, and with **Off** the stock down-swipe behavior stays unchanged. Settings and listeners live in the self-contained `RecentsErgonomicsPrefs` store under the backed-up main launcher SharedPreferences keys `upbox_recents_one_handed_mode`, `upbox_recents_one_handed_offset_dp` and `upbox_recents_swipe_down_action`; `RecentsSwipeDownAction` uses stable storage keys so a future preview-blur action can be added without migrating stored values. `RecentsOneHandedPolicy` and `RecentsSwipeDownPolicy` are Android-free; the Android bridges are `RecentsOneHanded`, `RecentsOneHandedSystem`, `RecentsSwipeDownHooks` and `RecentsSwipeDownActions`, and the Compose controls are in `RecentsErgonomicsPreferences`. English and German labels and Toasts are localized in `overlay/upbox/res/values/strings.xml` and `overlay/upbox/res/values-de/strings.xml`; `PreferenceManager.kt` and `PreferenceManager2.kt` remain untouched. The upstream hooks live in `patches/1710-recents-onehanded-gestures.patch` (31 changed lines in the `recentsui` range 1700-1799, budget 280).

**App icon quick strip (0.3.0-dev):** In the General group of the Recents settings page, gated on active Recents, **App icon quick strip** (German **App-Symbol-Schnellleiste**, default off) adds a slim, horizontally scrollable rounded pill above the navigation bar at the bottom of Overview. It shows crisp app icons for all open tasks in current Recents order, with a subtle pill and ring highlight on the focused app and a tiny amber lock badge dot on locked apps. A single tap on another app smoothly snaps the card carousel to that task; tapping the already-focused icon launches that app. Long-pressing an icon opens the same compact **App info** / **Force stop** quick popup as the card header. The strip auto-scrolls horizontally to keep the focused icon centered as pages change, updates live on Recents open, page changes, task dismissal, lock or unlock and Clear all, fades with Overview progress and stays `GONE` and non-interactive outside Overview. When enabled, `OverviewActionsView` is lifted cleanly by the strip height plus a small gap and task cards shift up by the same amount; `RecentsOneHandedPolicy` reserves the strip headroom so cards and one-handed offsets never overlap the lifted action bar or strip. The strip is Recents-only: `DeviceProfile.isTaskbarPresent` stays false on phones and the home screen dock, QSB and App Drawer geometry are untouched. The setting uses `upbox_recents_show_icon_strip` in `RecentsPowerPrefs`; `PreferenceManager.kt` and `PreferenceManager2.kt` remain untouched. The pure policy is `RecentsIconStripPolicy` in `upbox/src/app/upbox/recents/model/`, the Android controller and `RecyclerView` pill are `RecentsIconStrip` and `RecentsIconStripView`, and the upstream hooks are in `patches/1720-recents-icon-strip.patch` (8 changed lines in the `recentsui` range 1700-1799, budget 280). JVM tests are in `RecentsIconStripPolicyTest`.

**Selectable Recents layouts, vertical stack, miniature grid and live search/sort (0.3.0-dev):** In a new **Layout & views** group on the Recents settings page (German **Layout & Ansichten**), gated on active Recents, **Layout style** selects `Standard` (default), `Carousel`, `Card fan`, `Compact stack`, `Vertical stack` or `Miniature grid`. The horizontal styles keep the stock AOSP `RecentsView` touch and lifecycle behavior and only apply pure scroll transforms from `RecentsCardTransformPolicy` (`scale`, `alpha`, rotation/rotationY and normalized translation): `Carousel` adds a 3D tilt plus depth scale, `Card fan` an angled deck/fan, and `Compact stack` a tighter horizontal overlap with subtle depth scale and no rotation. Transforms reset strictly to identity for `Standard`, before launching a task and when leaving Overview. `Vertical stack` and `Miniature grid` render a separate RecyclerView overlay layer (`RecentsAltModeOverlay`) inside Overview between the top status/info/search bars and the bottom action bar/icon strip, backed live by the stock task views, thumbnails, icons, titles, lock state and custom card corner radius. `Vertical stack` uses a top-to-bottom stacked Rolodex layout with slight overlap and depth scaling; `Miniature grid` honors **Miniature grid columns** (2 to 4, default 3), **Miniature grid visible rows** (2 to 4, default 3) and **Miniature grid card size** (70% to 100%, default 90%) through `RecentsGridLayoutPolicy`. Tapping a card launches the task, horizontal swipe dismisses unlocked tasks (locked tasks snap back with a localized Toast), and long-press opens the existing **App info** / **Force stop** quick popup. Clear all and Lock/Unlock stay synchronized because the overlay reads the live Recents task list and refreshes on lock changes. **Show search & sort bar** (default off) adds a compact top search + sort bar below the optional memory pill with zero overlap: a live case-insensitive label/package search field, a sort chip cycling `Recent`, `A-Z` and `Locked` (persisted as **Default sort order**) and a 1-tap `Grid` toggle chip that switches live between `Miniature grid` and the previous non-grid mode. In horizontal styles, a non-empty search or non-Recent sort shows the filtered/sorted tasks in the overlay cleanly without modifying the stock Recents cards. Settings live in the backed-up main launcher SharedPreferences under `upbox_recents_view_mode`, `upbox_recents_mini_grid_columns`, `upbox_recents_mini_grid_rows`, `upbox_recents_mini_grid_card_scale_pct`, `upbox_recents_show_search_and_sort` and `upbox_recents_default_sort_order` through the self-contained `RecentsViewPrefs` store; `PreferenceManager.kt` and `PreferenceManager2.kt` remain untouched. English and German labels and Toasts live in `overlay/upbox/res/values/strings.xml` and `overlay/upbox/res/values-de/strings.xml`. The upstream hooks are in `patches/1730-recents-modes-search-sort.patch` (50 changed lines in the `recentsui` range 1700-1799, budget 280). JVM tests are `RecentsCardTransformPolicyTest`, `RecentsQueryPolicyTest` and `RecentsGridLayoutPolicyTest`.

**Card-header long-press quick actions (0.3.0-dev):** long-pressing a task card header icon now fires `LONG_PRESS` haptic feedback and opens a compact popup with **App info** and **Force stop**; a normal tap still opens the stock task menu. **App info** opens `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` for the task package. **Force stop** calls `ActivityManager.forceStopPackage` when `android.permission.FORCE_STOP_PACKAGES` is granted (already declared in the launcher manifest, so `build-module.sh` includes it in the generated `privapp-permissions` XML), dismisses the card and shows a localized Toast. If the permission is missing, a `SecurityException` occurs or the call fails, it shows a localized Toast and falls back cleanly to **App info**. The `upbox:` hooks for this release are in `patches/1670-recents-power-tools.patch` (60 changed lines) and the Recents range budget is 324/340.

**Experimental phone taskbar:** the upstream experimental phone taskbar is disabled on phones to keep Recents animations, preview cards and the home-screen dock/QSB layout glitch-free. The Recents settings page hides the experimental taskbar toggle, and a stored `enable_taskbar_on_phone=true` preference is ignored on phones without wiping launcher data. `RecentsActionBarLayout` remains intact for tablets and foldables where a native taskbar exists; it is a clean no-op on phones.

The **Custom Recents card corner radius** switch and slider apply live to the Recents task cards as well as the swipe-up transition without recreating the launcher. The slider spans **0–150 px**, where 0 gives completely sharp square cards and transition corners; `RecentsCornerRadiusPolicy` clamps and maps the persisted value for both `TaskCornerRadius` and `RecentsCornerRadius.windowRadius`. Changes are observed by the existing `QuickStepContract` subscriptions and stored in the backed-up launcher preferences, so values persist across restarts and slider drags no longer kill the launcher.

**Screenshot and Share feedback:** when the task preview is not bound yet (null thumbnail), when the screenshot service is still starting during the first ~30 seconds after boot or the SystemUI proxy is unavailable/fails, or when sharing cannot start, a brief localized Toast explains that the preview, screenshot service or share is not ready yet and to try again in a moment. The readiness rules live in the pure `RecentsActionFeedbackPolicy` and the Toast helper in `RecentsActionFeedback`; the hooks in `ImageActionsApi`, `ImageActionUtils`, `TaskOverlayFactory` and `SystemUiProxy` also cover failed binder calls and missing share targets.

**Custom Recents background blur and image:** under the existing background opacity controls, **Custom background opacity** (German **Eigene Hintergrunddeckkraft**), **Custom background blur** (default off) reveals **Blur strength** (0% to 100%, step 5%, default 50%). While enabled and the launcher is in Overview, blur scales from 0% (sharp) to 100% (full stock overview blur) only in Overview states; home screen, app drawer and folder blur keep their stock behavior. When the switch is off, the stock overview blur is kept. With **Custom background image** enabled, **Choose image** opens the document picker for `image/*`, downsamples on a background thread to at most 2400 px on the longer side, applies EXIF orientation, and saves WebP to `filesDir/upbox_recents_bg.webp`, so no external URI permission is needed. **Remove image** deletes the file, the selected filename or status is shown as subtitle, and an unreadable pick shows an error instead of breaking the current background. The image is drawn behind Recents cards and the ScrimView opacity scrim still tints and dims it; it uses `CENTER_CROP` and gets a matching `RenderEffect.createBlurEffect` on Android 12+ (API 31+). The custom image, blur strength and scrim opacity apply from frame 1 of the Recents transition: `BACKGROUND_APP -> OVERVIEW` and an active swipe-up gesture from an app are immediately active at full target image alpha with the configured opacity and blur (including 0%), `NORMAL (Home) -> OVERVIEW` and `OVERVIEW -> NORMAL` track Overview progress smoothly and reset to 0 or stock on Home, `OVERVIEW -> BACKGROUND_APP` stays active until the app launch settles and then clears, and `ALL_APPS` or other non-Recents states stay strictly inactive so no wallpaper leaks onto Home or the app drawer. `RecentsBackgroundTransitionPolicy` in `upbox/src/app/upbox/recents/model/` resolves active state, target image alpha, scrim opacity override and blur override for every transition; 0% blur and 0% opacity are explicit 0f overrides rather than unset values. `RecentsBackgroundImage` keeps the decoded WebP bitmap in memory keyed by file path, `lastModified` and size so the first frame renders synchronously, and evicts or reloads it on image change, deletion or toggle off. Missing or corrupt files fall back to the stock background without crashing, including in the standalone Recents activity where the background blur is applied to the window. Settings live in the backed-up main launcher SharedPreferences under `upbox_recents_custom_blur_enabled`, `upbox_recents_blur_strength`, `upbox_recents_custom_image_enabled`, `upbox_recents_bg_filename` and `upbox_recents_bg_version`; the image file itself is not part of launcher backups. `RecentsBackgroundPrefs` is a self-contained SharedPreferences store with observable listeners, `PreferenceManager2.kt` is untouched, and the pure `RecentsBackgroundPolicy` plus `RecentsBackgroundTransitionPolicy` cover blur mapping, fallback, downsampling bounds, transition directions, 0% overrides and Home/All Apps isolation in JVM tests. The upstream hooks live in `patches/1650-recents-background.patch` (`BaseDepthControllerImpl`, `LawnchairScrimView`, `QuickstepPreferences`) and `patches/1700-recents-bg-transition.patch` (`BaseDepthControllerImpl`, `LawnchairScrimView`, `AbsSwipeUpHandler`, 34 changed lines in the `recentsui` range 1700-1799, budget 280). `RecentsBackgroundLayer.onViewDetachedFromWindow` still never calls `removeView`, preserving the safe-detach invariant. German Recents settings strings are audited with `Custom background opacity` translated as **Eigene Hintergrunddeckkraft** in `values-de`, `values-de-rDE` and the effective de-DE branding override (`res-branding/values-de-rDE`).

When the state is not **ACTIVE**, the customization controls remain visible but are visibly disabled with a concise explanation that they unlock when Wobblechair is the active Recents provider. This covers custom background opacity and its slider, custom background blur and its slider, custom background image with Choose image and Remove image, One-handed reach with its Offset height slider, Swipe down on card, Quick actions (Screenshot, Share, Lens when installed, App locking, Clear all), reordering and reset of Quick actions, **Layout & views** (layout style, miniature grid columns, visible rows, card size, Show search & sort bar and Default sort order), custom Recents card corner radius and its slider. When the state is **ACTIVE** they are enabled automatically without a restart after the status is refreshed or the screen resumes. The Quick action drag handles and Reset button are disabled as well while locked.

**Control audit:** the visible Quickstep options are the upstream custom background opacity switch and slider (**Eigene Hintergrunddeckkraft** in German, including the slider **Hintergrunddeckkraft**), the custom background blur switch and strength slider, the custom background image switch with Choose image and Remove image, **Show memory & app count** (gated on active Recents), **App icon quick strip** (gated on active Recents, German **App-Symbol-Schnellleiste**), **One-handed reach** with its **Offset height** slider, **Swipe down on card**, the five Quick action toggles with drag reordering and reset, the **Layout & views** group (German **Layout & Ansichten**: layout style with all six modes, miniature grid columns/rows/card size sliders, **Show search & sort bar** and **Default sort order**, gated on active Recents) and the custom Recents card corner radius switch and slider. All labels use localized Wobblechair wording or neutral Recents text; the German Recents settings strings were audited for leftover English labels. The upstream Lawnchair QuickSwitch warning is no longer used and its localized string already says Wobblechair. The Google-only **Lens** action is shown only when `com.google.ar.lens` has a launch intent, so no dead Google toggle appears on Google-free devices. The four long-press capable Quick action switches show their localized `Long-press: ...` subtitles. One-handed reach, swipe-down, App icon quick strip and the Layout & views labels and subtitles are localized in English and German.

## Gestures

All home-screen gestures were ported from [Fugueti Launcher](https://github.com/fugueti/launcher) (`upstream-fugueti.lock` pins `c08f34d` "Fugueti 16.0.8", GPL-3.0-or-later). The code lives in the overlay under `upbox/src/app/upbox/gestures`; only the unavoidable call sites are patches. The gestures themselves contain no drawer/search ordering, no pull-to-search, no feed bridge, no Nova import and no backup changes. The optional search bar position is its own topic, see [App drawer search bar](#app-drawer-search-bar).

**13 gestures:** swipe up/down/left/right, double tap, double tap + swipe up/down, two-finger swipe up/down, pinch in, pinch out, rotate clockwise and counterclockwise.

Each gesture can: do nothing, open the app drawer, app search, search, assistant, notifications, quick settings, lock the screen, recents, an app, an **app shortcut**, an **activity** or an **intent** (URI, e.g. `https://example.com` or `intent:#Intent;action=android.settings.WIFI_SETTINGS;end`). The last three actions are new; Lawnchair left the shortcut target empty before.

**Settings:** long-press home screen > home screen settings > gestures. The page is grouped by one-finger, double-tap, two-finger and button gestures. Under **Options** are vibrate on gesture, gesture sensitivity (low/medium/high) and **Test gestures**, a test surface that only recognizes the movement and displays it.

**Keys:** the eight new gestures use Fugueti's keys `fg_swipe_left`, `fg_swipe_right`, `fg_double_tap_swipe_up`, `fg_double_tap_swipe_down`, `fg_pinch_in`, `fg_pinch_out`, `fg_rotate_cw`, `fg_rotate_ccw`; plus `fg_gesture_haptics` and `fg_gesture_sensitivity`. Swipe up/down, double tap and two-finger swipe up/down keep Lawnchair's existing keys. All values live in the DataStore of `PreferenceManager2` and are therefore included in Lawnchair backups.

## Swipe actions, webhooks and templates

**Per-item swipe up:** long-press an app icon on the home screen or dock > **Customize** > **Gestures** > **Swipe up**. The row runs the same action picker as the home-screen gestures (app, shortcut, activity, intent, webhook, templates, work-profile toggle). The action is stored in the backed-up main launcher preferences under `upbox_item_swipe_up_<componentKey>`; an absent key falls back to Lawnchair's existing per-app swipe preference, and an explicit **Do nothing** overrides it. The optional small up-chevron hint is off by default and can be enabled under **Gestures > Options** (**Show swipe-up indicator**, key `upbox_swipe_hint_enabled`).

**Thresholds and disambiguation:** a swipe fires only above **100 px displacement and 100 px/s fling velocity** (`ItemSwipeDisambiguation`, shared with `DirectionalGestureListener`). A tap stays below those thresholds and still opens the app normally. A long press reaches the long-press timeout (500 ms) and starts drag & drop; the gesture detector suppresses the fling then, so reorder and drop still work. The home-screen swipe-up gesture is unchanged: `UpboxGestureTouchController` only backs off when the touched icon or folder has its own vertical swipe action; empty workspace and other icons still use the normal gesture.

**Folders:** **Customize folder** (or the folder long-press menu) has the per-folder switch **Tap opens first app, swipe up opens folder**. It toggles Lawnchair's existing cover-mode flag (`FolderInfo.FLAG_COVER_MODE`), default off: tapping launches the folder's first app, swiping up opens the folder, and long-press/drag still work.

**HTTP request (webhook):** URL, method GET/POST, optional body (sent for POST), timeout 1–60 s (default 10 s), and a **Test** button. HTTPS is required for every public address. Plain HTTP is accepted only for private network addresses (loopback, RFC1918, link-local, CGNAT, IPv6 ULA/link-local, `localhost`, `*.local`, `*.home.arpa`) and only after explicit opt-in; public HTTP stays rejected even with the checkbox. The action runs `HttpURLConnection` on `Dispatchers.IO` and shows a toast with the HTTP status on success or the failure reason (HTTP code, timeout, network error) on failure. The manifest allows cleartext traffic only because this action validates it (`0801-webhook-cleartext`).

**Templates:** the picker lists **Wi-Fi panel** (`android.settings.panel.action.WIFI`), **Bluetooth settings**, **Internet panel** (`android.settings.panel.action.INTERNET_CONNECTIVITY`), **Open a URL**, **Dial a number**, **Share text**, and **Home Assistant webhook** (`POST https://homeassistant.local:8123/api/webhook/your-webhook-id`, example JSON body). Choosing an intent template prefills the intent editor; the Home Assistant template prefills the webhook editor. App-specific intents (including **WG Tunnel**) were **skipped** because no verified public docs or manifest contract for them was found; only platform intents are shipped.

**Work profile:** **Pause/resume work profile** calls `UserManager.requestQuietModeEnabled` for the managed profile and shows a toast. The option appears in the picker only when a work profile exists; no gesture or icon uses it by default.

## App drawer search bar

The app drawer search bar can be shown at the bottom like in Fugueti: **App drawer settings > Search bar**. The switch sits next to "Show search bar". It is stored **not** in `PreferenceManager2` but in normal launcher preferences (`com.android.launcher3.prefs`, key `upbox_drawer_search_bar_at_bottom`, default `false`) and is therefore included in Lawnchair backups. Every change restarts the launcher. An existing value from the earlier file `upbox_drawer.xml` (`search_bar_at_bottom`) is migrated once on first access; the old file is deleted afterwards.

With "Search bar at bottom" the bar sits above the navigation bar and avoids the keyboard; even with the keyboard open it keeps its pill surface. With "Search bar at top" it sits at the top below the status bar inset. In both cases the Personal/Work tabs stay directly below the search bar at a fixed position regardless of scrolling, and the suggestion row collapses upward below them as in the original without overlapping an app row; with the search bar at the top, the first visible app row snaps flush below the tabs when scrolling out. When the effective tab count is one or zero (a mixed list without custom tabs, or a single-profile device without custom tabs), the whole tab bar is hidden with zero height and the recents header starts at the top inset with no empty tab gap; hiding tabs never offsets or clips the floating rows, so the recents row stays above the first grid row. During search transitions without a tab bar the header stays gone until the search results disappear, which avoids a transient recents overlay. The header state is recomputed from the list offset on every scroll callback, when scrolling becomes idle and when the list reaches offset 0, so the recents row returns to its rest position with full height and no clip even with "Remember scroll position" enabled; the pinned tabs do not move. When arriving from search and switching between Personal and Work, header resets also use the remembered list offset, and header setup restores the list to position 0 instead of passing a pixel offset to `scrollToPosition` as an adapter position; this keeps the recents row above the first grid row on every frame in both search-bar modes. The fast scroller ends above the bottom search bar. The "Pause work apps" button keeps its normal gap above the bottom bar even with the keyboard open.

IME insets are passed unchanged to sibling views, and Compose bottom sheets are capped between the status bar inset and the IME top with scrollable content (patch `0401-sheet-keyboard.patch`; budget and hook details are in [development.md](development.md#app-drawer-search-bar-hooks)). The app customize sheet (label and new tag fields), the folder rename sheet and other sheets with text fields scroll the focused field fully above the IME and stay on screen on 1080×2400 and 1080×1920 displays. Its content padding uses the stable navigation-bar/cutout sides rather than the animated navigation-bar bottom inset, which Compose drops to 0 during IME animations and restores at the end; short sheets therefore keep a constant height and the sheet top/bottom move monotonically without overshoot when opening or closing the keyboard from the app drawer in both search-bar modes and from the home screen. Debug builds log the focused field bounds against the IME top (`UpboxSheet`), per-frame sheet/IME geometry (`UpboxSheetTrace`) and drawer header/recents/grid bounds (`UpboxDrawer`).

The calculation logic for header, tab transformation, hidden-tab row offsets, grid top padding, settled row state, list padding, button spacing and sheet IME/scroll insets lives in `upbox/src/app/upbox/drawer/DrawerGeometry.java` and `upbox/src/app/upbox/drawer/model/SheetImeGeometry.kt` (pure JVM, seventeen + eleven tests); the Android binding in `DrawerLayoutHooks.java`, `SheetImeUi.kt`, `SheetImeProbe.kt` and `DrawerSearchBarPreferences.kt`. The preference migration is tested by `DrawerSearchBarStoreTest` (seven JVM tests). Pull-to-search, removing the drag handle, scrim opacity, status bar and list top gap were **not** ported. The `DrawerPortGuardTest` (part of `./scripts/test.sh`) allows only `isSearchBarAtBottom` and `drawerSearchBarAtBottom` from Fugueti's drawer and fails on `PullToSearch` or `NovaSettingsImporter`. Manual check:

```bash
! grep -RInE 'PullToSearch|NovaSettingsImporter' \
    work/upbox/src work/lawnchair/src/app/lawnchair/allapps \
    work/src/com/android/launcher3/allapps
```

## App drawer organization

**Existing Lawnchair features reused:** Lawnchair already provides app drawer folders (stored in its Room database), hidden apps, the Personal/Work tabs and the work-profile badge. This feature does not duplicate the folder database or hidden apps: tags and tabs are assignments independent of folders, hidden apps stay filtered out, and the existing tab strip, `AllAppsPagedView`, work-profile filter, work badge and `WorkUtilityView` are reused. The stock Personal/Work tabs remain unchanged when neither custom tabs nor the mixed list is enabled.

- **Tags:** long-press an app > **Customize** shows a **Tags** section with every existing tag as a toggle and a field to add a new tag. An app can have any number of tags. Keys are full `ComponentKey` strings (`component#userSerial`), so a work-profile copy of an app has separate tags from the personal copy. Tags work for both profiles.
- **Tag management:** **App drawer settings > Drawer organization** lists tags with their app count. Tapping a tag allows **Rename**, **Merge into another tag** and **Delete**; renaming, merging and deleting also update the tags referenced by custom tabs.
- **Custom tabs:** the same screen lists custom tabs with a visibility switch; tapping a tab edits its name, filter mode (**any selected tag**, **all selected tags** or **manual app list**) and tags or apps (the app picker lists both personal and work apps, with work apps labelled **(work)**). Tabs can be reordered with **Move up/Move down** and deleted. The **All** tab is always present whenever custom/mixed tabs are active and cannot be hidden.
- **Combination with Personal/Work:** without a work profile only **All** and enabled custom tabs appear. With a work profile and the mixed list off, the tabs are **All / Personal / Work / custom tabs**; custom tabs filter apps from both profiles and show the work badge on work apps. The **Work** tab keeps its stock behaviour and hides the profile badge.
- **Mixed list:** **Mixed personal and work list** (default off) replaces the separate Personal/Work tabs with one mixed **All** list (plus custom tabs if configured). When no custom tabs are enabled, only the **All** tab exists, so the entire tab bar is hidden and the space is returned to the grid and recents header. Adding a custom tab or turning the mixed list off immediately restores the tab bar without a restart. Work apps keep their work badge, and the **Pause work apps** button is shown on mixed/custom lists as well. While paused, work apps are hidden from those lists and the button becomes **Unpause**, so it stays reachable without a separate Work tab.
- **Pinned tabs:** custom and mixed tabs use the same `PersonalWorkSlidingTabStrip` inside `FloatingHeaderView` and the existing pinned-tab geometry. The bar is shown only for two or more effective tabs (Personal plus Work, or All plus at least one enabled custom tab); zero or one tab hides it completely. The recents row is never translated or clipped below a tab bar that is hidden. Pinned tabs keep working in both search-bar positions, including the recents row, scrolling snap, bottom-search-bar pause button spacing and search transitions.
- **Backup:** all settings live in the backed-up main launcher preferences (`com.android.launcher3.prefs`) under `upbox_drawer_tags` (tag catalog and app assignments JSON), `upbox_drawer_tabs` (tab definitions JSON) and `upbox_drawer_mixed_list` (boolean). Work-profile keys in tags and manual tab app lists are remapped during backup restore like `IconOverride` and `pref_appNameMap`; `PreferenceManager2.kt` is untouched. Missing keys mean stock behaviour.

The Android-free model is in `upbox/src/app/upbox/drawer/model/` (`DrawerTags.kt`, `DrawerTabs.kt`, `DrawerOrgStore.kt`); the Android binding is `UpboxDrawerOrgHooks.java` and the Compose UI is `DrawerOrgUi.kt`. Tests cover the tag model (assignments, work keys, rename/delete/merge, JSON), tab filtering (tags any/all, manual lists, profiles, work badges), mixed list tabs, tab bar visibility for zero/one versus two or more effective tabs, and the backup round trip through the preferences XML (`DrawerTagsTest`, `DrawerTabsTest`, `DrawerBackupRoundTripTest`).

## Extended search

Additional result types extend Lawnchair's on-device global search (`Search algorithm > Global search (on-device)`, the default). Each has its own switch under **App drawer settings > Search bar > Show search result types**. All new settings live in the backed-up main launcher preferences (`com.android.launcher3.prefs`) under `upbox_search_*` keys; `PreferenceManager2.kt` is untouched. All four switches default to off so a fresh install keeps stock search behaviour: `upbox_search_app_tags`, `upbox_search_nextcloud`, `upbox_search_conversions` and `upbox_search_calendar`; missing keys mean off.

- **App tags:** a query also matches the app tags assigned in [App drawer organization](#app-drawer-organization), including work-profile keys (`component#userSerial`). Any tag containing the query or starting with the query words matches; apps already found by name are not duplicated. Up to five extra tag matches are appended to the app results.
- **Nextcloud files:** enable **Nextcloud files**, enter the URL of a self-hosted Nextcloud server and choose **Connect with Nextcloud**. Account setup uses Login Flow v2: the app opens the login page in the browser and polls the token endpoint until the server returns a dedicated app password. The user password is never requested, seen or stored. The app password and account data are stored encrypted with an Android Keystore AES-256-GCM key in the separate private preferences file `upbox_search_nextcloud_credentials`; that file is not part of the backed-up main preferences, not included in Android's `backupscheme.xml`, and not included in Lawnchair `.lawnchairbackup` archives or any JSON export. Search queries the server's OCS unified search files provider (`/ocs/v2.php/search/providers/files/search?term=…&from=0&limit=5&format=json`) with Basic auth and `OCS-APIRequest: true`. Queries are debounced by 350 ms, connection/read timeouts are 5 s/8 s, and the whole lookup is limited to 10 s; changing or clearing the query cancels the pending request. No request is made while the switch is off or while no account is connected. Up to five results are shown; opening one uses the Nextcloud Android app (`com.nextcloud.client` or `com.owncloud.android`) when it handles the link, otherwise the browser.
- **Units and currency:** offline unit conversion supports length, mass, volume, temperature, speed, area and data size (`5 mi in km`, `100 c in f`, `1 GB in MB`, also aliases and commas). Currency conversion uses the ECB euro reference rates (`20 USD in EUR`); the result subtitle shows the ECB rate date. Rates are fetched at most once per UTC day, cached in `filesDir/upbox_search/ecb_rates.json`, and a failed fetch falls back to the last cached rates, so offline conversion keeps working; the fetch attempt itself is also limited to once per day.
- **Calendar events:** enabling the switch requests `READ_CALENDAR` only at that moment. Queries match event title, description and location through `CalendarContract.Events` and show up to five events with date/time (and location) under **Calendar events**; opening one hands the event URI to an installed calendar app.

**Hosts contacted by expanded search:** the user's own Nextcloud server (only while the Nextcloud switch is on, an account is connected and a search query is pending) and `www.ecb.europa.eu` (only for a currency query with conversions enabled, at most once per UTC day). No Google service is involved.

## Popup menus

Long-press menus on empty home screen and on app icons always remain fully usable. Placement keeps the popup inside the drag layer minus status and navigation bar insets: preferably above, otherwise below the target, otherwise centered in the usable area (without arrow). If the menu is still taller than the available height, the entries go into a scroll area with an always-visible scrollbar, fade edges at the clipped sides and a last entry that is only partly visible. Menus that fit stay unchanged and do not scroll. Stock open/close animations are preserved, accessibility order starts at the first entry, and TalkBack gets the scroll area's scroll actions.

The decision logic lives in `upbox/src/app/upbox/popup/model/PopupFit.java` (eleven JVM tests), the scroll area in `PopupScrollView.java` and the Android binding in `UpboxPopupHooks.java`. Upstream changes are only the call hooks in `ArrowPopup.java` and `PopupContainerWithArrow.java`.

## Work profile badge

The work badge is configurable under **Settings > General > Icons > Advanced icon settings > Work profile badge**. The UI shows a live preview on light and dark backgrounds and offers:

- **Style:** Stock, icon (Pixelarticons), dot, ring or own image.
- **Icon:** searchable grid with all 1036 free Pixelarticons; recently used icons appear at the top. The name is stored in `upbox_badge_icon`; if an icon disappears in a newer version, the badge falls back to stock. The suggested default is the Pixelarticons briefcase (`briefcase`).
- **Own image:** picked via Storage Access Framework (PNG/WebP). The image is copied to `filesDir/upbox_badge_custom.png` and downscaled to at most 128 px on the longer side; aspect ratio is preserved. Unreadable files produce an error message instead of a broken badge.
- **Tint:** the own image can be tinted with the foreground color; without tint the original colors are kept.
- **Colors:** foreground and background with alpha (hex field, opacity slider and presets including transparent) apply to every style, including stock. Its default colors produce exactly the stock badge; the stock icon is recolored from the same template.
- **Background circle:** can be toggled.
- **Reset to stock:** resets all fields (including icon and history list) and deletes the own image.

Settings live in normal launcher SharedPreferences (`com.android.launcher3.prefs`) under keys `upbox_badge_style`, `upbox_badge_fg_color`, `upbox_badge_bg_color`, `upbox_badge_bg_enabled`, `upbox_badge_tint_custom`, `upbox_badge_custom_path`, `upbox_badge_icon` and `upbox_badge_icon_recent`, so they are included in Lawnchair app backup. The image file in `filesDir` is **not** part of backup; it must be selected again after restore.

Old values are migrated once on read and written back: `case_pixel` becomes style icon with `briefcase`, `letter_w` becomes style icon with `letter-w` (the closest Pixelarticons letter; if missing, stock remains).

### Pixelarticons

The icons come from the free set by [Pixelarticons](https://github.com/halfmage/pixelarticons) (npm package `pixelarticons`, version **2.4.2**, MIT). Pro icons are not included. Origin, checksum and the full license text are in `upbox/third_party/pixelarticons/README.md`. `scripts/import-pixelarticons.sh` downloads the pinned version, verifies SHA-256, MIT license and the count of 1036 free icons, and generates the committed VectorDrawables `upbox/res/drawable/pixelart_*.xml` (24×24 viewport, no smoothing) plus the catalogs `PixelArtIconNames.kt` and `PixelArtResources.kt`. Normal builds need no network; `--check` verifies whether committed files match the pinned version.

Every change clears the icon memory cache and reloads the active model (same path as `ReloadHelper.reloadIcons()`); no restart needed. The override applies only to the work profile. Clone and private-space badges keep their stock icon. The app drawer's Work tab deliberately hides profile badges (upstream `BaseAllAppsAdapter`); they are visible on the home screen, in the recently used row and in search results.

## Fallback icons

Generated fallback icons fill apps that the **active icon pack** does not cover, so a pack does not break its style on missing apps. The feature is **off by default** (`upbox_fallback_mode = off`), intended for evaluation, and only applies while a third-party icon pack is selected (`pref_iconPackPackage` non-empty). Without a pack, with Off, or with a per-app override, the stock icon path is untouched.

**Detection:** `LawnchairIconProvider.getIcon` resolves the component and user from `appInfo.uid` (so work-profile apps are separate) and first checks the existing `IconOverride` database. Only when the override and the active pack lookup (`getCalendar`/`getIcon`) produce no entry, the overlay hook calls `UpboxFallbackIcons.getIcon`; therefore covered apps, overrides, and all stock behaviour are unchanged.

**Settings** (**General > Icons > Advanced icon settings > Fallback icons**):

- **Off**: stock icons, the default.
- **Tinted**: the app's monochrome layer (`AdaptiveIconDrawable.getMonochrome()`, Android 13+) is rendered tinted on a background matching the pack. If an app has no monochrome layer, a monogram of the first letter(s) is used instead.
- **Tinted + pixelated**: the same output downsampled to a 24×24 grid with nearest-neighbour scaling; monogram initials use the bundled Pixelarticons letter glyphs as the pixel font variant.
- **Monogram**: first letter(s) of the app label in the same colours, always as a normal sans-serif monogram.

The pack analysis samples up to 16 pack icons and extracts the dominant opaque palette colours (frequency buckets, near-colour merging) plus the typical background style (transparent glyphs, or circle/rounded square/square with the typical background colour). By default the first palette colour is used; the colour dialog offers the extracted palette colours and a custom ARGB hex field. Settings live in the backed-up main launcher preferences under `upbox_fallback_mode` and `upbox_fallback_color`; `PreferenceManager2.kt` is untouched. Changing a setting clears the icon memory cache and reloads the active model.

**Preview:** **Preview uncovered apps** lists every app across personal and work profiles that has no override and no entry in the active pack, showing the original and generated icon side by side (checkerboard behind transparent icons).

**Cache:** generated PNGs live in `cacheDir/upbox_fallback_icons/<settings hash>/<app hash>.png`; the key includes pack package, pack version/last-update timestamp, mode, resolved colour, detected style, component/user, label and app version. Old setting directories are removed, and the fallback fingerprint is appended to `getStateForApp` so the persistent icon cache refreshes when the pack or setting changes.

**Per-app override:** the existing icon picker (long-press app > Customize > icon) still stores a normal `IconOverride`, which takes precedence over generated fallback icons. It now also offers **Pixelarticons** (`app.upbox.pixelarticons`), backed by the bundled 1036 vectors, alongside installed icon packs and System icons.

The Android-free model lives in `upbox/src/app/upbox/fallback/model/` (`FallbackConfig.kt`, `FallbackPalette.kt`, `FallbackCacheKeys.kt`); the Android bindings, renderer, cache and settings/preview UI live in `upbox/src/app/upbox/fallback/` and `UpboxPixelArtIconPack.kt` in the icon picker package. `FallbackModelTest` covers palette extraction, pack style detection, 24×24 nearest-neighbour pixelation, monogram fallback, Off == stock defaults and cache keys.

## Folder and notification badge styling

Nova-style styling for folders and notification badges lives in
`upbox/src/app/upbox/style/`. Both settings screens show a live preview and apply changes at once
without a launcher restart:

- **Folder style** (**Folders** or **Dock** > Folder style): the single place for folder visual
  styling. Folder icon settings cover the closed folder icon shape (full app-icon shape list
  matching **General > Icon shape** plus **Follow app icon shape**: System, Circle, Sharp square,
  Squircle, Teardrop, custom shapes and the other Lawnchair presets), background color with alpha
  including transparent, border on/off with color and width, and folder icon preview (grid, stack,
  first app only). The opened folder has its own independent shape (**Square (sharp corners)**,
  **Rounded square**, **Oval** or **Circle**), background color/alpha and border; its shape is
  drawn as the background, clip path and border of real opened folders on the home screen, dock and
  app drawer and in the live preview. Changes re-layout all folder icons and opened folders
  immediately. The rounded-square corner radius is resolved freshly from the theme folder
  background drawable (with a 26 dp fallback) whenever the opened background is applied, so
  switching to Square, Oval or Circle and back to Rounded square never leaves sharp corners.
  Square, Rounded square, Oval and Circle opened folders morph their reveal clip path from the
  closed folder icon shape into the target shape for the whole open and close animation with no
  snap at the end. Oval and Circle add shape-aware padding and sizing from `FolderOpenGeometry`
  so the icon grid, child app labels and folder title stay inside the inscribed ellipse or circle.
  The opened folder title and child app labels share one text color: **Auto contrast** by default
  (black or white from the luminance of the resolved opened background, composited over the theme
  when translucent) or a manual color under **Opened folder text color**. Closed-folder labels on
  the home screen keep the launcher theme text color. The setting is stored in
  `upbox_folder_open_text_color`; a missing key means Auto contrast. The stack preview uses larger
  fanned icons with a clear diagonal offset and a subtle circular backdrop behind each icon so
  transparent icon packs stay recognizable. Labels name the target (home screen, dock, app drawer,
  folder icon, opened folder) and switches show their current on/off state as summary. The Folders
  screen no longer duplicates **Folder shape** or **Icon background color**; it links to
  **Folder style** instead, and **General > Icon shape** is app-icon-only. The existing upstream
  opacity sliders remain on the Folders screen.
  Folder close handoffs align the animated preview icons to the static closed preview for Stack and
  First app only within one pixel. The folder notification badge, including its custom background,
  border and number, fades and scales with the folder open/close animation for Grid, Stack and
  First app only instead of popping in after the handoff.
  README screenshots are in `docs/screenshots/` (`home-dark.png`, `drawer-dark.png`,
  `folder-style-light.png` and `badge-style-light.png`).
- **Labels and per-folder customize:** long-pressing a folder (home screen, dock or app drawer) >
  **Customize folder** offers **Hide folder label** (home screen, dock and app drawer), cover mode
  with on/off summary, a per-folder **Folder icon preview** (Use global preview, Grid, Stack, First
  app only) and a link to **All folder style settings** (the Folder style screen). For app icons,
  the Customize sheet links **Icon settings** to a hub with Icon pack, Themed icons, Icon shape and
  Advanced icon settings. The folder style screen also has **Hide all dock labels**, which hides
  all dock labels even when Dock > Show labels is enabled. The existing global label options are
  unchanged.
- **Notification badges** (**General** > Notification dots > Notification badges): one combined
  **Badge content** setting (**Dot only** = stock Lawnchair default, or **Number**); **Badge shape**
  **Circle (stock)**, **Pill** (widens for two or more characters/digits), **Rounded square** or
  **Square**, applied to both the badge background and border and working with number and dot;
  background from the existing launcher color, a custom color, or the app icon color; badge border
  on/off with color and width using the selected shape; badge number color. Counts above 99 are
  shown as `99+`; circle, rounded square and square shrink the label if needed. The existing
  Lawnchair notification dot/text color preferences remain the fallback when no new override is
  set.

**One badge content setting:** Lawnchair's old **Show notification counter** switch is hidden in
the UI but its DataStore key `show_notification_count` stays in storage untouched (so upstream
updates keep working). On first style read the new `upbox_badge_content` key is migrated once from
both old preferences without changing what the user saw: a valid old Wobblechair `upbox_badge_mode`
(`number`/`dot`) wins because it was what the overlay rendered; otherwise Lawnchair's
`show_notification_count` (`true` → Number, `false` → Dot only) applies; without either value the
stock Lawnchair default **Dot only** is used. The old `upbox_badge_mode` key stays in storage too.
The migration marker `upbox_badge_content_migrated` keeps a reset on the stock default instead of
migrating old values again. The new setting also drives Lawnchair's `DeviceProfile` `DotRenderer`
count mode via `StyleHooks.showNotificationCount`, so both code paths agree.

**Folder style settings and migration:** all new settings are stored in the main backed-up
launcher preferences (`com.android.launcher3.prefs`) under `upbox_` keys:
`upbox_folder_icon_bg_color`, `upbox_folder_icon_border_enabled`,
`upbox_folder_icon_border_color`, `upbox_folder_icon_border_width`, `upbox_folder_icon_shape`
(closed folder icon: `follow_icon`, an IconShape key such as `system`, `sharpSquare`, `squircle`,
`teardrop`, or a `v1|...` custom shape), `upbox_folder_open_shape` (`square`,
`rounded_square`, `oval`, `circle`), `upbox_folder_open_text_color` (missing = Auto contrast),
`upbox_folder_preview_style`, `upbox_folder_preview_style_overrides`,
`upbox_folder_open_bg_color`, `upbox_folder_open_border_enabled`,
`upbox_folder_open_border_color`, `upbox_folder_open_border_width`,
`upbox_hide_dock_labels`, `upbox_hidden_folder_labels`,
legacy `upbox_folder_shape` (read once for migration, never written any more),
`upbox_badge_content` (legacy `upbox_badge_mode` read once), `upbox_badge_shape`,
`upbox_badge_bg_source`, `upbox_badge_bg_color`, `upbox_badge_border_enabled`,
`upbox_badge_border_color`, `upbox_badge_border_width`, `upbox_badge_number_color`, and the
internal markers `upbox_folder_style_migrated` and `upbox_badge_content_migrated`. Missing keys
mean stock behavior (dot only, circle badge, System closed folder shape, rounded-square opened
folder); `PreferenceManager2.kt` is untouched.

The one-time folder migration reads the old Wobblechair `upbox_folder_shape` value and
Lawnchair's DataStore `folder_shape`/`folder_color` values without deleting or changing those
upstream keys. An explicit old Wobblechair shape wins over Lawnchair's folder shape:
`circle` → Circle, `rounded_square` → Rounded square, `square` → Sharp square,
`follow_icon` → Follow app icon shape, and `stock` → Lawnchair's folder shape (default System).
The opened shape is migrated separately from the legacy values: old `square`/`circle` /
`rounded_square` map to the corresponding opened shape, while `stock`/`follow_icon`/missing use
the stock Rounded square. If Lawnchair's `folder_color` is non-default, its resolved color is
imported into the missing folder icon background (with the preview opacity) and opened folder
background (with the folder background opacity); existing Wobblechair colors always win. The
marker prevents a reset from migrating old values again. The pure-Kotlin model, migration, closed
vs opened shape resolution, preview geometry, opened-shape radius/padding/reveal math, opened
folder text contrast and badge shape math are tested by `StyleStoreTest` (26 JVM tests),
`FolderOpenGeometryTest` (4 JVM tests), `FolderOpenTextTest` (5 JVM tests) and
`BadgeGeometryTest` (6 JVM tests). The preview tests cover hidden items beyond the active
stack/first-app count, the enlarged stack scales, the folder open/close animation anchor
coordinates, exact First app only final-frame scale equality without double scaling and the
shared badge reveal/fade curve for Grid, Stack and First app only.

## Backup and restore

Backup and restore logic is ported from [Fugueti Launcher](https://github.com/fugueti/launcher) (`upstream-fugueti.lock`, GPL-3.0-or-later) and lives in the overlay under `upbox/src/app/upbox/backup/`. It reads Lawnchair backups in format 1 and Fugueti backups in format 2 (`files/` with custom fonts, saved wallpapers and custom app icons). New backups are written as format 2.

Robustness comes from three parts:

- **Backup:** before copying, preferences are flushed with `commit()` and the `-wal` files of launcher and Room databases are folded into the main file via `PRAGMA wal_checkpoint(FULL)`; then the database files are copied.
- **Restore:** ZIP entries are first extracted into a cache staging folder. Preferences, DataStore and the Room database are replaced/imported through the app's running APIs, and `launcher.db` is stored as `restored.db` with the owner PID. The next process (`LawnchairApp`/`ModelDbController`) takes over `restored.db` before loading the model, deletes journal/WAL remnants of the old file and runs `RestoreDbTask`. On failure `restored.db*` is cleaned up again.
- **Profiles:** during manual restores `RestoreDbTask` maps each work-profile entry to an existing profile: same serial, otherwise the single managed profile, otherwise delete with a log message. The same mapping is applied to icon overrides (`IconOverride.target` with `#serial`) and the keys of `pref_appNameMap`; unmappable entries are removed and counted.

JVM tests under `upbox/tests` check with synthetic fixtures the profile mapping (same serial, single managed profile, none), rewriting of IconOverride/appNameMap keys, `-wal` folding, and parsing of formats 1 and 2.

## Automatic backups, settings file and privacy screen

These data features live in the overlay under `upbox/src/app/upbox/data/` and `upbox/src/app/upbox/privacy/`. Their settings use the backed-up main launcher preferences (`com.android.launcher3.prefs`) under `upbox_` keys; `PreferenceManager2.kt` is untouched. Every option defaults to stock behaviour (automatic backups and the privacy screen are off by default).

### Automatic backups

- **Off by default; SAF folder.** **Settings > Backup and restore > Automatic backups and settings file** enables automatic backups, picks a folder via the Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`, persisted read/write permission) and configures retention (default 10; 3, 5, 10, 20 or 50) and the debounce delay (default 10 minutes; 1, 5, 10, 30 or 60). Keys: `upbox_auto_backup_enabled` (default `false`), `upbox_auto_backup_folder`, `upbox_auto_backup_keep` (default 10), `upbox_auto_backup_delay_minutes` (default 10).
- **Change detection and debounce.** Changes to the main preferences, PreferenceManager2 DataStore, the launcher database (`launcher*.db`, `launcher*.db-wal`), the Room database (`preferences`, `preferences-wal`) and customization files (`customFonts/`, `wallpapers/`, `customIcons/`, `upbox_badge_custom.png`) mark a change. Every change moves the deadline to the configured delay after the last change; the pending deadline is persisted across process restarts. Launcher startup noise is ignored for 10 seconds when backups were already enabled, and events caused by the backup itself are suppressed.
- **Content hash.** Before writing, preferences are committed and database `-wal` files are folded as for manual backups. A SHA-256 over the files that make up the backup (launcher DB, preferences XML, Room DB, DataStore file and extra files) is compared with the last automatic backup; identical content writes nothing.
- **Naming and retention.** Automatic files are named `Wobblechair_Auto_Backup_<yyyy-MM-dd_HH-mm-ss>.lawnchairbackup` (the SAF provider appends `.zip`). Retention deletes only older files with this auto prefix; manual `Lawnchair_Backup …` files are never deleted.
- **Status line.** The settings screen shows the last automatic backup time, pending state, missing folder and errors. Status, last hash and pending deadline are stored in the private `upbox_auto_backup_state` preferences, not in the backed-up main preferences, so writing status cannot trigger another backup.

### Settings export and import (JSON)

**Export settings** writes readable, stable-ordered JSON with two sections: `preferences` (all values of the backed-up main launcher SharedPreferences, including tags/tabs, badge, drawer, styling, search, fallback, gesture and actions settings) and `datastore` (all PreferenceManager2 DataStore values, including `hidden_apps`). Each entry stores a type (`string`, `boolean`, `int`, `long`, `float`, `double`, `string_set`) and a value; keys, string-set values and top-level fields are sorted so repeated exports of the same settings are byte-identical. Credential-like keys (password/token/credential/secret/API key/cookie/oauth/bearer/private key) are filtered out, the Nextcloud credential file is never read, and the layout database is not included.

**Import settings** opens a JSON file through the Storage Access Framework, validates the format/version, every key and every value against its declared type, and rejects malformed files without changing anything. Known keys come from the current snapshot plus the catalog in `SettingsJson.kt`; unknown keys (including credential keys and unknown top-level fields) are ignored with a warning. Before applying, a dialog shows counts and a diff of added, changed and removed keys plus the ignored unknown keys. Applying replaces the main preferences and DataStore values with the imported snapshot and restarts the launcher; the layout database is untouched.

### Privacy screen for hidden apps

**Settings > App drawer > Privacy screen for hidden apps** is off by default. Enabling it requires acknowledging this warning: *"This is a privacy screen, not security: apps stay visible in system settings, via adb and other apps; app data is not protected."* (German: *"Dies ist ein Sichtschutz, keine Sicherheit: Apps bleiben in den Systemeinstellungen, über adb und in anderen Apps sichtbar; App-Daten sind nicht geschützt."*) Turning it off requires device authentication.

While active, hidden apps (Lawnchair's existing `hidden_apps` list) are excluded from the drawer (including drawer folders), from app search regardless of Lawnchair's "hidden apps in search" option, from the recents/prediction row and suggested apps, and from tag search results; the hidden-apps settings screen is locked. There is no icon, label or indicator on the home screen or in the drawer. The secret entry is configurable: a search keyword (key `upbox_privacy_keyword`, default `vault`; type it in the drawer search) and/or a home-screen gesture (key `upbox_privacy_gesture`, default none; any of the 13 gesture kinds, taking precedence over that gesture's normal action). Both open the non-exported `UpboxPrivacyVaultActivity`, which authenticates with `BiometricPrompt` (API 30+, `BIOMETRIC_STRONG or DEVICE_CREDENTIAL` fallback) or `KeyguardManager` device-credential confirmation (API 26–29), then lists the hidden apps and launches the chosen one. If no screen lock is configured, access is refused. Keys: `upbox_privacy_enabled`, `upbox_privacy_keyword`, `upbox_privacy_gesture`.

## Fonts

Google fonts are not loaded through the Google Play services font provider but from [Fontsource](https://fontsource.org). This also applies on devices with GMS so the launcher behaves the same everywhere. The font picker stays experimental (**Settings > General > Fonts**, enable it first under **Experimental features**).

Process:

1. The family name from `assets/google_fonts.json` is mapped to the Fontsource ID (lowercase, spaces to hyphens, e.g. `JetBrains Mono` → `jetbrains-mono`).
2. `GET https://api.fontsource.org/v1/fonts/<id>` checks the family and returns the TTF URLs of the required weights and styles. If the family is missing (HTTP 404), it stays visible in the picker and is marked "not on Fontsource".
3. Only TrueType files are loaded (no WOFF/WOFF2, Android cannot read those via `Typeface`), for `latin` and `latin-ext`. The URL contains the package version reported by the API (`@5.3.2`); a Fontsource update therefore causes a cache miss.
4. Each file is written as `.part`, structurally validated, loaded with `Typeface.createFromFile` and only then atomically renamed. Corrupt or truncated files are discarded and downloaded again.

**Hosts:** `api.fontsource.org` (metadata) and `cdn.jsdelivr.net` (TTF files). HTTPS only, timeouts 10 s/20 s, no telemetry and no new libraries (existing HTTP stack: `HttpURLConnection`).

**Cache:** `filesDir/upbox_fonts/` (not `cacheDir`) so fonts survive a restart and offline use. `meta/` holds API responses (fresh for 30 days, then renewed in the background; offline the old response stays in use). File names are `<id>-<weight>-<style>-<subset>@<version>.ttf`. Total size is limited to 32 MiB; the oldest files not used recently are deleted, the 24 newest stay. Preview in the picker and in General settings use the same downloader, start only when visible and show loading and error states.

Logic lives under `upbox/src/app/upbox/fonts/`; upstream changes are only the hooks in `FontCache.kt`, `FontSelectionPreference.kt` and `FontPreference.kt`. For Inter, Lora and JetBrains Mono (regular, `latin` + `latin-ext`) the six TTF files total 311,564 bytes (about 304 KiB).
