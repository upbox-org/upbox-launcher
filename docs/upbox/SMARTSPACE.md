# Lawnchair Smartspace investigation and bitweather replacement

This document records how Lawnchair 16-dev implements the Smartspace / "At a Glance"
area inside the pinned upstream tree (`work/`) before any code was changed, and the
planned patch-overlay replacement with the bitweather native view.

## Where Smartspace lives

All upstream paths are relative to `work/` after `scripts/apply.sh`.

### Settings and mode selection

- `lawnchair/src/app/lawnchair/ui/preferences/destinations/SmartspacePreferences.kt`
  — the **At a Glance** settings screen (`SmartspacePreferences`), including
  `SmartspacePreview()` (a Compose `AndroidView` around `SmartspaceViewContainer` in
  preview mode with a fixed height of `R.dimen.enhanced_smartspace_height`) and the
  mode picker (`SmartspaceProviderPreference`).
- `lawnchair/src/app/lawnchair/smartspace/model/SmartspaceMode.kt` — sealed
  `SmartspaceMode` with `LawnchairSmartspace` (default), `GoogleSmartspace`,
  `GoogleSearchSmartspace`, `Smartspacer`. Each mode supplies `layoutResourceId`
  and `isAvailable(context)`.
  - `LawnchairSmartspace` uses `R.layout.smartspace_container`
    (`lawnchair/res/layout/smartspace_container.xml`): a
    `SmartspaceViewContainer` (`FrameLayout`, id `search_container_workspace`,
    `layout_width="match_parent"`, `layout_height="0dp"`).
  - `GoogleSearchSmartspace` uses `R.layout.search_container_workspace` and
    `GoogleSmartspace` uses `R.layout.smartspace_legacy` (both need the Google app,
    hidden by the upbox no-Google policy on devices without it).
  - `Smartspacer` uses `R.layout.smartspace_smartspacer`.
- `lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt` — DataStore
  preference `enable_smartspace` (`enableSmartspace`, default
  `config_default_enable_smartspace = true`) and `smartspace_mode` (default
  `lawnchair`).
- `lawnchair/src/app/lawnchair/smartspace/SmartspaceViewContainer.kt` — container
  class. Its `init` inflates `R.layout.smartspace_enhanced` (`BcSmartspaceView`),
  copies the device profile's widget left/right padding onto it, sets the
  container long-click listener to open the customize options, and adds it as a
  child. `BcSmartspaceView` (`lawnchair/src/app/lawnchair/smartspace/BcSmartspaceView.kt`)
  hosts the ViewPager/cards and, in `onMeasure`, scales the fixed
  `enhanced_smartspace_height` layout to the measured cell height.

### How it occupies the first row of the first page

- `src/com/android/launcher3/Workspace.java`, method
  `bindAndInitFirstWorkspaceScreen()` (around lines 686–716):
  1. Always inserts the first page with screen id `Workspace.FIRST_SCREEN_ID` (`0`)
     via `insertNewWorkspaceScreen(Workspace.FIRST_SCREEN_ID, ...)`.
  2. If `enableSmartspace` is false it clears `mFirstPagePinnedItem` and returns.
  3. Otherwise it inflates the selected `SmartspaceMode` layout as
     `mFirstPagePinnedItem`.
  4. It creates `CellLayoutLayoutParams lp = new CellLayoutLayoutParams(0, 0,
     cellHSpan, 1)` where `cellHSpan = mLauncher.getDeviceProfile().inv.numColumns`
     and `lp.canReorder = false`.
  5. It calls `firstPage.addViewToCellLayout(mFirstPagePinnedItem, 0,
     R.id.search_container_workspace, lp, true)` — the special child id
     `R.id.search_container_workspace` identifies the pinned item.
- `src/com/android/launcher3/Workspace.java` also uses `mFirstPagePinnedItem` in
  `removeAllWorkspaceScreens()` (remove/recycle), touch/drag checks
  (`updateIsBeingDraggedOnTouchDown`, `isDragObjectOverSmartSpace`), and
  `onViewAdded`.
- `src/com/android/launcher3/ShortcutAndWidgetContainer.java` treats any child
  whose id is `R.id.search_container_workspace` as QSB/Smartspace
  (`isChildQsb`): it gets no icon cell padding and is measured EXACTLY to its
  `CellLayoutLayoutParams` width/height.

### How the height is set

There is no layout XML height for the home-screen instance. The height comes from
the grid cell layout:

- `CellLayoutLayoutParams` (`src/com/android/launcher3/celllayout/CellLayoutLayoutParams.java`)
  stores `cellX`, `cellY`, `cellHSpan`, `cellVSpan`; for the Smartspace it is
  cell `(0, 0)` spanning all columns and **1 row**.
- `ShortcutAndWidgetContainer.measureChild()` calls
  `lp.setup(mCellWidth, mCellHeight, ...)` and then measures the child with
  `MeasureSpec.EXACTLY` using `lp.width` and `lp.height`. `lp.setup` converts the
  cell spans and cell dimensions/border spacing into pixel bounds, so
  `cellVSpan = 1` gives one grid row of height, `cellVSpan = 2` gives two rows.
- `lawnchair/res/layout/smartspace_container.xml` declares `layout_height="0dp"`
  but it is overridden by `CellLayoutLayoutParams`; `smartspace_enhanced.xml`
  uses `wrap_content`, and `BcSmartspaceView.onMeasure()` scales the 104 dp
  `enhanced_smartspace_height` design height down/up to the measured cell box.
- In the settings preview, `SmartspacePreferences.kt` sets an explicit
  `ViewGroup.LayoutParams(MATCH_PARENT, R.dimen.enhanced_smartspace_height)`.

### Model, grid and migration interactions

Because the pinned item is not a database item, the Launcher3 model reserves its
cells in several places:

- `src/com/android/launcher3/model/LoaderCursor.java`
  (`checkItemPlacement`): on `FIRST_SCREEN_ID`, when smartspace is enabled, marks
  `(0, 0, mIDP.numSearchContainerColumns, 1)` occupied in the load-time
  `GridOccupancy`. Anything overlapping is treated as an overlapping item
  (`markDeleted`).
- `src/com/android/launcher3/model/GridSizeMigrationLogic.kt`
  (`solveGridPlacement`): automatic placement on screen 0 starts at `(0, 1)` when
  smartspace is enabled; `canKeepOriginalPlacement` rejects row 0.
- `src/com/android/launcher3/model/WorkspaceItemSpaceFinder.java`: excludes the
  first screen from automatic new-item placement when smartspace is enabled.
- `src/com/android/launcher3/model/data/WorkspaceData.kt`
  (`collectWorkspaceScreens`): keeps `FIRST_SCREEN_ID` when smartspace is enabled.
- `src/com/android/launcher3/Workspace.java`: `FIRST_SCREEN_ID` cannot be removed
  while smartspace is enabled (around line 1145).
- `src/com/android/launcher3/Launcher.java` (`bindInflatedItems`): before adding
  an inflated item, checks `cl.isOccupied(x, y)`; a collision causes the item view
  to be logged and skipped. `WorkspaceLayoutManager.addInScreen` adds the view
  via `CellLayout.addViewToCellLayout` with `markCellsAsOccupied`.
- `src/com/android/launcher3/ModelCallbacks.kt`
  (`bindCompleteModelAsync`): builds the workspace screens with
  `WorkspaceData.collectWorkspaceScreens`, partitions current/other items,
  sorts them spatially, binds screens and items. This is the point before item
  views are added where item model positions can be migrated.
- `src/com/android/launcher3/model/ModelWriter.java` is the launcher's own model
  API for moving items: `moveItemInDatabase(item, container, screenId, cellX,
  cellY)` updates `ItemInfo` and enqueues the database update; `moveItemsInDatabase`
  / `modifyItemInDatabase` are also available. `Launcher.getModelWriter()`
  returns the activity's writer; `LauncherModel.getWriter(...)` creates a writer
  without UI callbacks.

### Manifest and settings

- The effective manifest for the launcher build is
  `lawnchair/AndroidManifest.xml` (merged with `AndroidManifest-common.xml` and
  `quickstep/AndroidManifest-launcher.xml`). It currently has no `<queries>`
  block and no bitweather permission.
- Existing upbox settings are exposed as entries inside the launcher settings
  screens (e.g. `SmartspacePreferences.kt` is the At a Glance screen; other
  upbox features hook into their relevant preference destinations and store
  values in the backed-up main SharedPreferences `com.android.launcher3.prefs`
  under `upbox_*` keys, defaulting to stock behaviour).

## Replacement feasibility (patch-overlay)

Replacing Smartspace with the bitweather native view is feasible within the
overlay + marked-patch model:

1. New code and resources live under `overlay/upbox/src/app/upbox/weather/` and
   `overlay/upbox/res/` (plain-JVM model for snapshot parsing, integer text sizing
   and row migration; Android view/controller for the provider client, font/icon
   cache, real TextViews/icon views and ContentObserver).
2. Small marked upstream patches connect the hooks:
   - `smartspace/SmartspaceViewContainer.kt`: choose the bitweather view when the
     setting is on and the provider has a usable snapshot, otherwise keep the
     original `smartspace_enhanced` view.
   - `Workspace.java`: use `cellVSpan = 2` when the bitweather view is active.
   - `ModelCallbacks.kt`: before binding items, migrate items occupying row 2 of
     the first page to free cells (first page below the reserved rows, then later
     pages, creating a page id if needed) through `ModelWriter`, so items are
     neither dropped nor overlapped.
   - `SmartspacePreferences.kt`: add the "bitweather view replaces At a Glance"
     switch (default off), its runtime `READ_WEATHER` permission request, the
     under-toggle note, and live hiding of the replaced **What to show** and
     **Date and time** sections while it is on (`1303-bitweather-settings-hide.patch`).
   - `lawnchair/AndroidManifest.xml`: add the `READ_WEATHER` permission,
     `com.android.alarm.permission.SET_ALARM` (needed by AOSP DeskClock for
     `SHOW_ALARMS`) and `<queries>` for bitweather/Breezy and the
     clock/calendar intents.
3. The bitweather view keeps the existing container id
   `R.id.search_container_workspace`, long-press options and workspace
   touch/drag behavior continue to work through `SmartspaceViewContainer` and
   `Workspace`.

### Height and occupied-row migration strategy

- The bitweather view is active only when the setting is on, bitweather
  (`org.upbox.weatherwidget`) is installed, `READ_WEATHER` is granted, and the
  provider's snapshot URI returns a valid non-empty v1 snapshot (font parse and
  icon availability are checked/handled gracefully). Otherwise the original
  Smartspace remains and height stays 1 row.
- When active, the pinned view uses `CellLayoutLayoutParams(0, 0, numColumns, 2)`.
  Row 0 and row 1 of the first page are therefore occupied by the view.
- Before binding workspace items, a pure migration planner examines all
  `CONTAINER_DESKTOP` items on the first page whose rectangle intersects the
  reserved rows 0–1. Each such item keeps its span and is assigned the first free
  cell, scanning the rest of the first page (rows 2..numRows-1) left-to-right,
  top-to-bottom, then the subsequent existing workspace pages in screen order;
  if none of those pages has a free region large enough, a new screen id is
  requested from the launcher model's database controller. Items that do not
  intersect the reserved rows keep their position. The planner marks placed
  items occupied as it goes, so moved items never overlap each other or existing
  items, never change size, and are never dropped.
- The resulting moves are applied to the `ItemInfo` objects in the model and
  persisted with `ModelWriter.moveItemInDatabase` (the launcher's own model API)
  before item views are bound. The ordered screen list passed to `bindScreens`
  includes any newly created screen id.

## Files added / changed

Overlay (new files only):

- `overlay/upbox/src/app/upbox/weather/model/WeatherSnapshot.kt` — v1 snapshot
  model and parser.
- `overlay/upbox/src/app/upbox/weather/model/WeatherTextSizing.kt` — integer
  `nativePx` multiple text-size selection.
- `overlay/upbox/src/app/upbox/weather/model/WeatherRowMigration.kt` — pure
  occupied-row migration planner.
- `overlay/upbox/src/app/upbox/weather/model/WeatherDailyFilter.kt` — local-date
  filtering of daily entries, first five future days and `--` placeholders.
- `overlay/upbox/src/app/upbox/weather/model/WeatherLabels.kt` — locale-aware
  clock, date and weekday label formatting (de-DE/en-US/en-GB tested).
- `overlay/upbox/src/app/upbox/weather/model/WeatherDetail.kt` — Android-free
  detail-row model: additive provider keys, metric contents, compass sectors,
  Beaufort scale, precipitation text, slot settings/defaults and the integer
  slot layout planner that hides the fifth slot when five do not fit.
- `overlay/upbox/src/app/upbox/weather/model/BreezyForecastIntents.kt` —
  date-mapped Breezy `DAILY_INDEX` targets, package resolution and distinct
  per-column request codes (see `docs/upbox/BREEZY_INTENTS.md`).
- `overlay/upbox/src/app/upbox/weather/model/BitweatherSwapStateMachine.kt` —
  pure original/bitweather swap state machine.
- `overlay/upbox/src/app/upbox/weather/UpboxBitweather.kt` — provider client,
  settings, permission/availability checks, font/icon caches, observer.
- `overlay/upbox/src/app/upbox/weather/UpboxBitweatherSmartspaceHost.kt` —
  live in-place swap host, ContentObserver, permission check on resume,
  package-removed receiver, runtime row-migration coordination and preview-host
  registration so the settings preview card also swaps live.
- `overlay/upbox/src/app/upbox/weather/BitweatherSmartspaceView.kt` — native
  Views (TextViews, pixel icon view, taps, TalkBack, clock tick receiver,
  local-date re-filtering on date/time/timezone changes and midnight ticks).
  All labels use the launcher configuration locale (`resources.configuration`
  or `onConfigurationChanged`), dates use `DateFormat.getBestDateTimePattern`,
  and the view re-renders on `ACTION_LOCALE_CHANGED` and configuration changes
  without recreating the launcher. A small `StatefulActivity` hook reloads the
  launcher model on locale changes, so cached home-screen app labels switch
  together with the view.
- `overlay/upbox/src/app/upbox/weather/BitweatherPreferences.kt` — Compose
  settings row, live preference state listener, replaces-At-a-Glance
  title/summary and under-toggle note without launcher recreate; toggling on
  hides the replaced At a Glance sections and swaps the preview card in place.
- `overlay/upbox/res/values/strings.xml`, `overlay/upbox/res/values-de/strings.xml`
  — labels, TalkBack text, localized "veraltet".
- `overlay/upbox/tests/src/test/kotlin/app/upbox/weather/*Test.kt` — JVM tests
  for snapshot parsing, text-size selection, row migration, date filtering,
  locale label formatting for de-DE/en-US/en-GB, detail metrics (sector borders,
  Beaufort thresholds, precipitation text, de/en direction labels, slot defaults,
  fifth-slot hiding, old snapshot with `--` placeholders) and all swap state
  transitions.
- `docs/upbox/screenshots/` — emulator screenshots from the fix verification:
  - `a-bitweather-permission-granted.png` — German system locale after permission grant: date `Do., 17. Dez.`, columns `Heute`, `Fr.`, `Sa.`, `So.`, `Mo.`; all labels German.
  - `b-bitweather-next-day-heute.png` — German system locale after advancing to Fri, 18 Dec via `cmd alarm set-time`: stale marker `veraltet`, date `Fr., 18. Dez.`, columns `Heute`, `Sa.`, `So.`, `Mo.`, `Di.`; all labels German.
  - `c-before-bitweather-empty.png` — English system locale: original 1-row Lawnchair Smartspace with no forecast column while bitweather's cache is empty; all UI labels English.
  - `c-after-bitweather-refresh.png` — English system locale after bitweather's Refresh now without restarting the launcher: date `Thu, Dec 17`, columns `Today`, `Fri`, `Sat`, `Sun`, `Mon`; all labels English.
  - `d-smartspace-permission-revoked.png` — English system locale: original 1-row Smartspace after `pm revoke ... READ_WEATHER`; all UI labels English.
  - `e-breezy-friday-column.png` — tapping the `Fr.` column opens Breezy on Friday, 18 December (`Morg. 18 Dez`).
  - `f-breezy-saturday-column.png` — tapping the `Sa.` column opens Breezy on Saturday, 19 December (`Sa. 19 Dez`).
  - `g-at-a-glance-bitweather-on.png` — English launcher locale, bitweather on, top of the At a Glance screen: **Show on home screen**, bitweather **Preview**, **At a Glance provider**, **bitweather view replaces At a Glance** toggle with the note `bitweather replaces At a Glance. Its options are hidden while it is on.`; **What to show** and **Date and time** are hidden.
  - `h-at-a-glance-bitweather-off-top.png` — English launcher locale, bitweather off, top: **Show on home screen**, original Smartspace **Preview**, **At a Glance provider**, bitweather toggle (off), start of **What to show**.
  - `i-at-a-glance-bitweather-off-sections.png` — same bitweather-off screen scrolled down: **What to show** (Battery status, Flashlight status, Now playing, Onboarding) and **Date and time** (Date, Calendar Gregorian, Time, Time format Follow system) all visible.
  - `j-bitweather-detail-default.png` — English system locale, detail row on with defaults (`upbox-nogms`, bitweather 0.5.0). Visible texts: status clock `06:54`; row 1 `06:54`; row 2 `Thu, Dec 17`, `Berlin 4°`; detail row `0` (thermometer), `93%` (drop), `S 10` (south arrow and speed), `6%` (precipitation), `1014` (pressure gauge, fifth slot visible because all five fit); forecast `Today 8°/4°`, `Fri 5°/3°`, `Sat 6°/4°`, `Sun 6°/4°`, `Mon 6°/4°`. No clipped or overlapping text.
  - `k-bitweather-detail-slot3-pressure.png` — same screen with slot 3 changed to Pressure using the settings picker. Visible texts: status/row 1 `06:50`; date `Thu, Dec 17`; `Berlin 4°`; detail row `0`, `93%`, `1014`, `6%`, `1014`; forecast `Today 8°/4°`, `Fri 5°/3°`, `Sat 6°/4°`, `Sun 6°/4°`, `Mon 6°/4°`. No clipped or overlapping text.
  - `l-bitweather-detail-row-off.png` — same screen with **Detail row** switched off. Visible texts: status/row 1 `06:54`; date `Thu, Dec 17`; `Berlin 4°`; forecast `Today 8°/4°`, `Fri 5°/3°`, `Sat 6°/4°`, `Sun 6°/4°`, `Mon 6°/4°`. The detail row is absent and the three-row layout keeps the pre-change bounds; no clipped or overlapping text.
  - `m-bitweather-detail-settings.png` — At a Glance settings with bitweather view on (captured at 85% system font scale to fit the complete detail section in one frame). Visible texts: `At a Glance`; `bitweather view replaces At a Glance` with its description and the note `bitweather replaces At a Glance. Its options are hidden while it is on.`; `Detail row` switch and description; `Slot 1`/`Feels like`, `Slot 2`/`Humidity`, `Slot 3`/`Wind`, `Slot 4`/`Precipitation`, `Slot 5`/`Pressure`; `Wind unit`/`km/h`. No clipped or overlapping text.

Patch (marked `upbox:` lines): `patches/1300-bitweather-smartspace.patch`,
`patches/1301-bitweather-locale-config.patch`,
`patches/1302-locale-label-refresh.patch` and
`patches/1303-bitweather-settings-hide.patch` (109 changed lines together;
budget `1300 1399 smartspace 150` in `patches/BUDGETS`).

## Verification and remaining limits

Verified on the `upbox-nogms` AVD (Android 16, API 36, swiftshader, user-local
SDK) with the debug APK and bitweather 0.3.0:

- `scripts/apply.sh` applies the full stack including `1300` cleanly;
  `scripts/patch-stats.sh` passes all budgets.
- `scripts/test.sh` passes all JVM tests including the new
  `WeatherSnapshotParserTest`, `WeatherTextSizingTest`, `WeatherRowMigrationTest`,
  `WeatherDailyFilterTest`, `WeatherLabelsTest`, `BitweatherSwapStateMachineTest`
  and `WeatherRowMigrationIdempotenceTest`.
- The local `assembleLawnWithQuickstepGithubDebug` task builds the debug APK.
- Fresh launcher state with the setting off, bitweather installed and
  `READ_WEATHER` not granted: enabling **bitweather view** showed the real
  AOSP permission dialog (`Allow Wobblechair to ...`); it was accepted via
  `uiautomator dump` + `input tap` on `ALLOW` (no `adb grant`), and the
  launcher process stayed the same PID while the Smartspace swapped in place
  to the 2-row bitweather view showing `Heute` in column 1.
- With stale cache data starting on 15 Dec, setting the clock to 16 Dec kept
  column 1 on `Heute`; setting it to Thu, 17 Dec via `cmd alarm set-time`
  updated column 1 to `Heute` (4°/-3°) and rendered the fifth column as `--`.
- With an empty bitweather cache the original 1-row Smartspace returned; tapping
  **Refresh now** in bitweather populated the cache and the
  ContentObserver swapped the view to bitweather while the bitweather activity
  was in front, with the same launcher PID (screenshots before/after).
- `pm revoke app.lawnchair.upbox.debug
  org.upbox.weatherwidget.permission.READ_WEATHER` made the original 1-row
  Smartspace appear again automatically without a manual restart (on this AVD
  Android killed and recreated the launcher process because its runtime
  permission was revoked; the launcher's resume check handles both that case and
  an in-process permission loss).
- Taps on the AOSP emulator opened DeskClock (`SHOW_ALARMS`, after adding
  `SET_ALARM`), Calendar (`content://com.android.calendar/time/...`) and
  bitweather (Breezy not installed).
- A real model migration was exercised earlier by placing Settings at `(0, 1)`
  in the first-page DB before launch: the launcher moved it to `(0, 2)` below
  the bitweather rows, persisted the move through `ModelWriter`, and the
  rendered bounds no longer overlap the view. Runtime migration is guarded per
  container and covered as an idempotent no-op by the migration tests.
- Locale regression cause: `BitweatherSmartspaceView.updateClockAndDate()`
  formatted date and weekdays with `Locale.getDefault()` while `Heute`/`Today`
  came from `context.getString` (launcher configuration). A stale process
  default after a system-locale switch therefore produced English date/weekdays
  next to German `Heute`.
- Locale regression check with the same AVD and bitweather 0.3.0: switched the
  system language German -> English -> German through Android's Languages
  settings without restarting the launcher. The launcher PID stayed unchanged
  (3154) and the view and cached home-screen app labels re-rendered in place
  on every change: German `Do., 17. Dez.` / `Heute` / `Fr.` / `Sa.` / `So.` /
  `Mo.` with `Einstellungen` / `Galerie`, English `Thu, Dec 17` / `Today` /
  `Fri` / `Sat` / `Sun` / `Mon` with `Settings` / `Gallery`, then German again.
  Setting and clearing the per-app locale override also switched the view live
  between English and German without a PID change. The view contains no
  `Locale.US`, `Locale.ROOT`, `Locale.getDefault` or hard-coded English UI
  strings.
- Screenshot audit: `a` and `b` now show German dates/weekdays in the German
  system locale; `c-before`, `c-after` and `d` show English-only UI in the
  English system locale. No committed screenshot contains mixed languages.
- Detail row verification on `upbox-nogms` with bitweather 0.5.0 debug and the
  debug launcher: default row showed the provider values `0`, `93%`, `S 10`,
  `6%`, `1014` with all five slots fit (16 px text = 2× nativePx, 32 px icons
  = 4× 8 px nearest-neighbour); switching slot 3 to Pressure through the
  settings picker updated the home view live to `1014`; switching Detail row
  off restored the exact pre-change three-row bounds; switching it back on
  restored the detail row live. Existing taps still resolved: forecast column
  opened Breezy `DetailsActivity`, date opened `com.android.calendar`, clock
  opened `com.android.deskclock`, and the current weather icon opened Breezy.
  The snapshot also contained `precip` with null times (showing `6%` only) and
  unit tests cover later/ongoing/12-hour/window-end precipitation cases,
  Beaufort thresholds, de/en direction labels, sector borders, slot defaults,
  fifth-slot hiding and old snapshots without new keys (`--` row).
- At a Glance settings check on the same AVD (English launcher locale via the
  per-app locale, bitweather active with 0.3.0): with the view off, the screen
  shows the original Smartspace preview plus **What to show** (Battery status,
  Flashlight status, Now playing, Onboarding) and **Date and time** (Date,
  Calendar, Time, Time format). Tapping the bitweather switch on the same
  screen (launcher PID unchanged) hid both sections immediately, showed the
  note, and swapped both the home view and the preview card to bitweather;
  tapping it off restored the original preview and the full original screen.
  The German launcher locale showed `bitweather-Ansicht ersetzt „Auf einen
  Blick“` and the German note. Preview-mode hosts now register for refreshes so
  the preview swaps live too.

Not verified on a real device: OEM clock/calendar/Breezy weather apps and their
intent resolution, real-device font rasterization/TalkBack focus order, and
widgets/folders spanning larger areas on other grid sizes beyond the unit tests
(the planner does not shrink or drop them). An in-process uninstall swap was
not observed live on the AVD because uninstalling bitweather also removed the
permission definition and made Android kill and recreate the launcher process;
the package-removed receiver path is covered by the state-machine tests and
code inspection. The detail row was not exercised on a real device; a snapshot
without any new key was verified by unit test/model contents rather than by
injecting an old snapshot into the emulator, and the fifth-slot hiding was
covered by the layout planner unit test (the emulator screen shows all five
slots). The settings screenshot was taken at 85% system font scale so the whole
detail section fits one frame; the controls themselves were also exercised at
100% font scale.
