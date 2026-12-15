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
   - `SmartspacePreferences.kt`: add the "bitweather view" switch (default off)
     and runtime `READ_WEATHER` permission request.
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
- `overlay/upbox/src/app/upbox/weather/UpboxBitweather.kt` — provider client,
  settings, permission/availability checks, font/icon caches, observer.
- `overlay/upbox/src/app/upbox/weather/BitweatherSmartspaceView.kt` — native
  Views (TextViews, pixel icon view, taps, TalkBack, clock tick receiver).
- `overlay/upbox/src/app/upbox/weather/BitweatherPreferences.kt` — Compose
  settings row + runtime permission request.
- `overlay/upbox/res/values/strings.xml`, `overlay/upbox/res/values-de/strings.xml`
  — labels, TalkBack text, localized "veraltet".
- `overlay/upbox/tests/src/test/kotlin/app/upbox/weather/*Test.kt` — JVM tests
  for snapshot parsing, text-size selection and row migration.
- `docs/upbox/screenshots/` — emulator screenshots:
  - `01-bitweather-view.png` — active view on the first page (2 rows; Settings
    icon migrated to the first free cell below it).
  - `02-smartspace-permission-revoked.png` — original 1-row Smartspace after
    `pm revoke ... READ_WEATHER`; no crash.
  - `03-bitweather-time-changed.png` — view after changing the emulator clock
    via `cmd alarm set-time`: clock/date/forecast labels updated and the stale
    marker appeared (English locale).
  - `04-bitweather-german.png` — German app locale: `Di., 15. Dez.`,
    `Heute`, `Mi.`, `Do.`, … with the provider font.
  - `05-bitweather-german-time-changed.png` — German stale marker `veraltet`
    and `Heute` on the new day after the time change.

Patch (marked `upbox:` lines): `patches/1300-bitweather-smartspace.patch`
(54 changed lines; budget `1300 1399 smartspace 150` in `patches/BUDGETS`).

## Verification and remaining limits

Verified on the `upbox-nogms` AVD (Android 16, API 36, swiftshader, user-local
SDK) with the debug APK and bitweather 0.3.0:

- `scripts/apply.sh` applies the full stack including `1300` cleanly;
  `scripts/patch-stats.sh` passes all budgets.
- `scripts/test.sh` passes all JVM tests including the new
  `WeatherSnapshotParserTest`, `WeatherTextSizingTest` and
  `WeatherRowMigrationTest`.
- `assembleLawnWithQuickstepGithubDebug` builds the debug APK.
- With bitweather installed, `READ_WEATHER` granted via
  `adb shell pm grant app.lawnchair.upbox.debug
  org.upbox.weatherwidget.permission.READ_WEATHER`, a real bitweather cache
  snapshot and the setting enabled through the At a Glance UI, the bitweather
  view renders on the home screen in 2 rows.
- Taps on the AOSP emulator opened DeskClock (`SHOW_ALARMS`, after adding
  `SET_ALARM`), Calendar (`content://com.android.calendar/time/...`) and
  bitweather (Breezy not installed).
- A real model migration was exercised by placing Settings at `(0, 1)` in the
  first-page DB before launch: the launcher moved it to `(0, 2)` below the
  bitweather rows, persisted the move through `ModelWriter`, and the rendered
  bounds no longer overlap the view.
- `ContentObserver` reload was observed when bitweather's cache changed while
  the view was attached; `cmd alarm set-time` updated the clock/date/day labels
  and stale marker without restarting the launcher.
- `cmd locale set-app-locales app.lawnchair.upbox.debug --locales de-DE`
  produced the German date/forecast labels and stale marker `veraltet`.

Not verified on a real device: OEM clock/calendar/Breezy weather apps and their
intent resolution, the real Android permission dialog and denial flow (adb
grant/revoke was used), real-device font rasterization/TalkBack focus order,
and widgets/folders spanning larger areas on other grid sizes beyond the unit
tests (the planner does not shrink or drop them).
