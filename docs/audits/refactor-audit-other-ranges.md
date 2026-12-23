# Refactor audit: build, fonts, popup, backup, nogoogle, styling, actions, search, fallback icons, data, branding and direct boot

Date: 2026-12-23
Baseline: `7f63e6c` (`dc2db13^`), applied in a separate `/tmp` worktree with its own overlay and patch stack.
Current: branch `dev`, patches regenerated after the audit fixes.
Ranges compared: `0001-0099` build/badge, `0300-0399` fonts, `0400-0499` popup, `0500-0599` backup, `0600-0699` nogoogle, `0700-0799` styling, `0800-0899` actions, `1000-1099` search, `1100-1199` fallback icons, `1200-1299` data, `1400-1499` branding, `1500-1599` direct boot.

## Method

The baseline patch stack was applied to a `/tmp` worktree. Every upstream file touched by the listed ranges was copied from the baseline and current applied trees and diffed file by file. Every overlay helper that replaced inline baseline code was followed and compared against the inline code it replaced. Changes from the intended later commits `b34e8c1`, `2f788e1` and `4761a89` were separated from refactor changes; those commits touch none of these ranges except for the excluded drawer and Recents work.

Regressions found and fixed:

1. `0700`: `IconAnimationData.kt` had lost the per-item spring preview anchor, per-item preview offset and pivot-center scale correction; the source had fallen back to `scaleForItem` and the stock offset/pivot formulas. Restored through `UpboxFolder.computeSpringParams` and the baseline formulas.
2. `0600`: `AsiSearchGuard.checkCompatibility` kept the baseline `UI_HELPER_EXECUTOR.execute` wrapper while its caller already ran inside `UI_HELPER_EXECUTOR.execute`, adding a second queued task and delaying the compatibility check. `takeOverAndCheckCompatibility` now runs the check inline in the caller task.
3. `0700`: `DeviceProfile` read the legacy `showNotificationCount` preference before overwriting it with the unified badge setting. Restored the baseline direct read of `StyleHooks.showNotificationCount`.
4. `1400`: `AboutViewModel` passed the upstream support, community and donation link lists into `AboutUiState` again. Removed those constructor arguments so the state matches baseline again.

`RefactorAuditOtherRangesTest` has one JVM test per fix. All four tests failed on the refactored version before the fixes (`4 tests completed, 4 failed`) and pass after the fixes.

## Verdict summary

| Verdict | Hooks |
| --- | ---: |
| same | 198 |
| regression fixed | 6 |
| intended | 0 |
| question | 2 |
| **hooks compared** | **206** |

Four real regressions were fixed. Six hook rows carry the regression-fixed verdict because the `IconAnimationData` fix covers three hook call sites.

Rows below are one row per upstream hook or helper call site in the listed ranges. Baseline and current line references are to the applied upstream source or overlay file.

## build/badge 0001-0099

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| BU1 | `0001-upbox-hooks.patch` | build.gradle applicationIdSuffix | applicationIdSuffix .upbox in defaultConfig | same suffix applied from overlay/upbox/build.gradle | same | overlay/upbox/build.gradle:4 |
| BU2 | `0001-upbox-hooks.patch` | build.gradle overlay source/res dirs | main res, java and kotlin source dirs include upbox/res and upbox/src | same dirs configured by overlay/upbox/build.gradle | same | overlay/upbox/build.gradle:8; overlay/upbox/build.gradle:11 |
| BU3 | `0001-upbox-hooks.patch` | build.gradle overlay apply | inline build configuration in build.gradle | apply from upbox/build.gradle plus unit and screenshot gradle files | same | patches/0001-upbox-hooks.patch:9 |
| BU4 | `0002-upbox-version.patch` | versionDisplayName from UPBOX_VERSION_NAME | required env value or GradleException | same env value and exception, wrapped over three lines | same | patches/0002-upbox-version.patch:10 |
| BU5 | `0002-upbox-version.patch` | versionCode from UPBOX_VERSION_CODE | required env integer or GradleException | same env integer and exception, wrapped over three lines | same | patches/0002-upbox-version.patch:21 |
| BU6 | `0010-badge-drawable.patch` | UserBadgeDrawable mTintEnabled state | mTintEnabled true default, carried in constructor and ConstantState | same field and state propagation through resolve/Override | same | work/platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UserBadgeDrawable.java:63 |
| BU7 | `0010-badge-drawable.patch` | UserBadgeDrawable custom badge apply | applies registered badge only when appliesTo and foreground non-null | UpboxBadgeOverride.resolve checks badge, appliesTo and foreground; same fields, tint and return | same | work/platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UserBadgeDrawable.java:82; overlay/platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UpboxBadgeOverride.java:80 |
| BU8 | `0010-badge-drawable.patch` | UserBadgeDrawable untinted own image | setColorFilter(null) restores mBaseColor only when tint enabled | same mTintEnabled branch | same | work/platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UserBadgeDrawable.java:144 |
| BU9 | `0010-badge-drawable.patch` | UserBadgeDrawable ConstantState/newDrawable | passes tintEnabled to all newDrawable overloads | same constructor and three newDrawable overloads | same | work/platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UserBadgeDrawable.java:175 |
| BU10 | `0011-badge-settings.patch` | LawnchairApp install badge controller | UpboxBadgeController.install(this) in onCreate | same call at same point | same | work/lawnchair/src/app/lawnchair/LawnchairApp.kt:76 |
| BU11 | `0011-badge-settings.patch` | AdvancedIconPreferences badge entry | NavigationActionPreference to GeneralWorkBadge | WorkBadgeEntry renders same label and destination | same | work/upbox/src/app/upbox/badge/WorkBadgePreferences.kt:696; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/AdvancedIconPreferences.kt:61 |
| BU12 | `0011-badge-settings.patch` | PreferenceNavigation badge route | composable GeneralWorkBadge opens WorkBadgePreferences | upboxWorkBadgeRoutes registers same route and screen | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:68 |
| BU13 | `0011-badge-settings.patch` | PreferenceRoutes GeneralWorkBadge | serializable route deepLink lawnchair://settings/general-work-badge | same route and deep link in UpboxPreferenceRoutes | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:19 |

## fonts 0300-0399

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| FO1 | `0300-fonts-fontsource.patch` | FontCache GoogleFont composeFontFamily | FontFamily from cached Fontsource typeface or Typeface.DEFAULT | UpboxFontsource.composeFamily returns same FontFamily | same | work/lawnchair/src/app/lawnchair/font/FontCache.kt:208; work/upbox/src/app/upbox/fonts/UpboxFontsource.kt:85 |
| FO2 | `0300-fonts-fontsource.patch` | FontCache GoogleFont load | loads through UpboxFontsource.load(context, family, variant) | same call and fallback | same | work/lawnchair/src/app/lawnchair/font/FontCache.kt:519 |
| FO3 | `0300-fonts-fontsource.patch` | FontCache GMS provider removal | removes GMS FontRequest/provider code | same effective load path; only unused GMS imports remain | same | work/lawnchair/src/app/lawnchair/font/FontCache.kt:491 |
| FO4 | `0300-fonts-fontsource.patch` | FontPreference selected font preview | PreviewText(font, fullDisplayName) | same PreviewText call with positional arguments | same | work/lawnchair/src/app/lawnchair/ui/preferences/components/FontPreference.kt:29 |
| FO5 | `0300-fonts-fontsource.patch` | FontSelectionPreference family preview | PreviewText(family.default, family.displayName) | same PreviewText call | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/FontSelectionPreference.kt:226 |
| FO6 | `0300-fonts-fontsource.patch` | FontSelectionPreference variant preview | PreviewText(font, removeFamilyPrefix(...)) | same PreviewText call | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/FontSelectionPreference.kt:323 |
| FO7 | `0300-fonts-fontsource.patch` | UpboxFontsource compose helper | cached typeface or default typeface | same cachedTypeface fallback and FontFamily | same | work/upbox/src/app/upbox/fonts/UpboxFontsource.kt:86 |
| FO8 | `0300-fonts-fontsource.patch` | UpboxFontsource replaces GMS flag | no explicit replacesGmsFonts at baseline | helper returns true; no caller behavior change | same | work/upbox/src/app/upbox/fonts/UpboxFontsource.kt:76 |

## popup 0400-0499

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| PO1 | `0400-popup-fit-scroll.patch` | ArrowPopup show prepare | UpboxPopupHooks.prepare before addArrow | same call and order | same | work/src/com/android/launcher3/popup/ArrowPopup.java:330 |
| PO2 | `0400-popup-fit-scroll.patch` | ArrowPopup initial focus view | UpboxPopupHooks.initialFocusView(this) | same helper call | same | work/src/com/android/launcher3/popup/ArrowPopup.java:559 |
| PO3 | `0400-popup-fit-scroll.patch` | PopupContainerWithArrow scroll guard | returns false when popup has scrolling container; otherwise touch slop check | same boolean expression, only split across two lines | same | work/src/com/android/launcher3/popup/PopupContainerWithArrow.java:144 |
| PO4 | `0401-sheet-keyboard.patch` | CustomizeDialog content padding | upboxSheetContentPadding stable nav/cutout padding | same modifier call | same | work/lawnchair/src/app/lawnchair/override/CustomizeDialog.kt:51 |
| PO5 | `0401-sheet-keyboard.patch` | CustomizeDialog label field probe | upboxSheetFieldProbe(label) | same probe on same modifier chain | same | work/lawnchair/src/app/lawnchair/override/CustomizeDialog.kt:52 |
| PO6 | `0401-sheet-keyboard.patch` | AppDrawerFoldersPreference field probe | upboxSheetFieldProbe(folder_label) | same probe on same modifier chain | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerFoldersPreference.kt:42 |
| PO7 | `0401-sheet-keyboard.patch` | ComposeBottomSheet IME shift | upboxSheetIme computes shift and caps height | same modifier call and callback | same | work/lawnchair/src/app/lawnchair/views/ComposeBottomSheet.kt:40 |
| PO8 | `0401-sheet-keyboard.patch` | ComposeBottomSheet scrollable content | UpboxSheetScrollableContent wraps sheet content | same wrapper | same | work/lawnchair/src/app/lawnchair/views/ComposeBottomSheet.kt:39 |
| PO9 | `0401-sheet-keyboard.patch` | ComposeBottomSheet unused imports | baseline removed WindowInsets/LocalDensity imports | current keeps unused imports only | same | work/lawnchair/src/app/lawnchair/views/ComposeBottomSheet.kt:14 |

## backup 0500-0599

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| BA1 | `0500-backup-restore.patch` | LawnchairApp hasRestoredDbToTake wrapper | delegates to UpboxBackupHooks.hasRestoredDbToTake | helper called directly from ModelDbController; wrapper removed | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:279; work/src/com/android/launcher3/model/ModelDbController.java:129 |
| BA2 | `0500-backup-restore.patch` | LawnchairApp renameRestoredDb wrapper | owner-aware rename, deletes old db journals and returns bool | UpboxBackupBridge/UpboxBackupHooks.renameRestoredDb does same from ModelDbController | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:291; work/src/com/android/launcher3/backup/UpboxBackupBridge.java |
| BA3 | `0500-backup-restore.patch` | LawnchairApp cleanUpDatabases openDbName | deletes launcher dbs except grid and open db | UpboxBackupHooks.cleanUpDatabases has same condition and context | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:115 |
| BA4 | `0500-backup-restore.patch` | LawnchairBackup restore overlay path | calls UpboxBackupHooks.restore and stages restored.db | handleRestore returns true after same restore; retained upstream fallback is unreachable | same | work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:61; work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:128 |
| BA5 | `0500-backup-restore.patch` | LawnchairBackup BACKUP_VERSION | writes format version 2 | same version 2 | same | work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:110 |
| BA6 | `0500-backup-restore.patch` | LawnchairBackup create prepareForBackup | flushes prefs and folds WAL before zip | same call now carried by 0600 patch | same | work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:164 |
| BA7 | `0500-backup-restore.patch` | LawnchairBackup create extra files | writes customFonts/wallpapers/customIcons entries | BackupStore.writeExtraFiles writes same entries | same | work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:190; work/upbox/src/app/upbox/backup/BackupStore.kt:79 |
| BA8 | `0500-backup-restore.patch` | ModelDbController prepare staged restored db | hasRestoredDbToTake selects idp.dbFile, writes grid state and DB_FILE | prepareRestoredDbToOpen returns same file and writes same prefs | same | work/src/com/android/launcher3/model/ModelDbController.java:129; work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:68 |
| BA9 | `0500-backup-restore.patch` | ModelDbController finish pending restore | runs RestoreDbTask.performRestore when pending flag set | finishPendingRestore removes controller from set and runs same task | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:106 |
| BA10 | `0500-backup-restore.patch` | ModelDbController onDatabaseOpened | renameRestoredDb true clears empty-db key and marks pending | onDatabaseOpened does same and records controller in pending set | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:92 |
| BA11 | `0500-backup-restore.patch` | ModelDbController cleanUpDatabases open db | keeps open database name when cleaning grid dbs | helper receives mOpenHelper.getDatabaseName() with same condition | same | work/src/com/android/launcher3/model/ModelDbController.java:630 |
| BA12 | `0500-backup-restore.patch` | RestoreDbTask managed profile mapping | maps old managed profile via ProfileMapper and ancestral serial | UpboxRestoreHooks.mapProfile computes same ancestral and calls same mapper | same | work/src/com/android/launcher3/provider/RestoreDbTask.java:260; work/upbox/src/com/android/launcher3/provider/UpboxRestoreHooks.kt:11 |
| BA13 | `0500-backup-restore.patch` | RestoreDbTask unmatched profile log | logs dropping items for unmatched profile | same FileLog.w text | same | work/src/com/android/launcher3/provider/RestoreDbTask.java:268 |
| BA14 | `0500-backup-restore.patch` | UpboxBackupHooks emptyDbCreatedKey | key EMPTY_DATABASE_CREATED or suffixed with db name | same key construction and backedUpItem encryption | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:81 |
| BA15 | `0500-backup-restore.patch` | UpboxBackupHooks handleRestore wrapper | always handled by overlay restore | handlesRestore true then restore then true | same | work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:55 |
| BA16 | `0500-backup-restore.patch` | Old format 1 backup files handling | format <= 1 is FORMAT_1 and ignores files/ entries | same formatForVersion and FORMAT_2 gate | same | work/upbox/src/app/upbox/backup/model/BackupArchive.kt:49; work/upbox/src/app/upbox/backup/UpboxBackupHooks.kt:138 |

## nogoogle 0600-0699

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| NO1 | `0600-nogoogle-search.patch` | config default QSB provider | Brave Search default | same string brave | same | work/lawnchair/res/values/config.xml:65 |
| NO2 | `0600-nogoogle-search.patch` | config default web suggestion provider | Brave Search default | same string brave | same | work/lawnchair/res/values/config.xml:103 |
| NO3 | `0600-nogoogle-search.patch` | PreferenceManager2 hotseatQsbProvider default | NoGoogleDefaults.resolveDefault ignores Google remote, uses configured brave | NoGooglePrefs.resolveQsb delegates same | same | work/lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt:323; work/upbox/src/app/upbox/nogoogle/NoGooglePrefs.kt:12 |
| NO4 | `0600-nogoogle-search.patch` | PreferenceManager2 webSuggestionProvider default | NoGoogleDefaults.resolveDefault remote/config | NoGooglePrefs.resolveWebSuggestion delegates same | same | work/lawnchair/src/app/lawnchair/preferences2/PreferenceManager2.kt:642; work/upbox/src/app/upbox/nogoogle/NoGooglePrefs.kt:19 |
| NO5 | `0600-nogoogle-search.patch` | QsbSearchProvider createWebsiteIntent store URI | baseline provider website fields were market://details URIs | StoreLinks.websiteUri maps Play details URL to same market://details URI | same | work/lawnchair/src/app/lawnchair/qsb/providers/QsbSearchProvider.kt:75; work/upbox/src/app/upbox/nogoogle/StoreLinks.kt:44 |
| NO6 | `0600-nogoogle-search.patch` | QsbSearchProvider launchOnAppMarket | StoreLinks.openMarket only, no Play fallback | StoreLinks.launchOnAppMarket returns true after same openMarket | same | work/lawnchair/src/app/lawnchair/qsb/providers/QsbSearchProvider.kt:94; work/upbox/src/app/upbox/nogoogle/StoreLinks.kt:55 |
| NO7 | `0600-nogoogle-search.patch` | QsbSearchProvider resolveDefault usable provider | resolved or WEBSITE or resolvable website intent | StoreLinks.isUsableDefaultProvider same OR expression | same | work/lawnchair/src/app/lawnchair/qsb/providers/QsbSearchProvider.kt:171; work/upbox/src/app/upbox/nogoogle/StoreLinks.kt:61 |
| NO8 | `0600-nogoogle-search.patch` | LawnchairASISearchAlgorithm createSearchSession guard | returns null on missing service or create failure | AsiSearchGuard.createSession same two guards | same | work/lawnchair/src/app/lawnchair/search/algorithms/LawnchairASISearchAlgorithm.kt:97; work/upbox/src/app/upbox/nogoogle/AsiSearchGuard.kt:23 |
| NO9 | `0600-nogoogle-search.patch` | LawnchairASISearchAlgorithm checkSearchCompatibility executor | runs compatibility check in caller UI_HELPER_EXECUTOR task | takeOverAndCheckCompatibility now runs runCompatibilityCheck inline; extra execute removed | regression fixed | RefactorAuditOtherRangesTest > asi compatibility check runs inside the caller executor task; work/upbox/src/app/upbox/nogoogle/AsiSearchGuard.kt:28 |
| NO10 | `0600-nogoogle-search.patch` | LawnchairSearchAlgorithm isASISearchEnabled service check | returns false when SearchUiManager service missing | AsiSearchGuard.isServiceAvailable same null check | same | work/lawnchair/src/app/lawnchair/search/algorithms/LawnchairSearchAlgorithm.kt:230; work/upbox/src/app/upbox/nogoogle/AsiSearchGuard.kt:20 |
| NO11 | `0600-nogoogle-search.patch` | CustomWebSearchProvider fallback | Brave search URL when template blank | same braveSearchUrl fallback | same | work/lawnchair/src/app/lawnchair/search/algorithms/engine/provider/web/CustomWebSearchProvider.kt:88 |
| NO12 | `0600-nogoogle-search.patch` | WebSearchProvider values | Brave provider first in list | same first entry | same | work/lawnchair/src/app/lawnchair/search/algorithms/engine/provider/web/WebSearchProvider.kt:52 |
| NO13 | `0600-nogoogle-search.patch` | WebSearchProvider fromString | brave maps Brave, unknown falls back Brave | same mapping | same | work/lawnchair/src/app/lawnchair/search/algorithms/engine/provider/web/WebSearchProvider.kt:62 |
| NO14 | `0600-nogoogle-search.patch` | LawnchairBackup prepareForBackup/extra files | backup prepare and extra files hooks moved from 0500 to 0600 | same source calls and helper behavior | same | work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:164; work/lawnchair/src/app/lawnchair/backup/LawnchairBackup.kt:190 |
| NO15 | `0600-nogoogle-search.patch` | ModelDbController cleanUpDatabases hook | cleanup hook moved from 0500 to 0600 | same helper call | same | work/src/com/android/launcher3/model/ModelDbController.java:630 |
| NO16 | `0610-nogoogle-store-links.patch` | Five QSB provider website fields | Firefox, FirefoxBeta, FirefoxNightly, PixelSearch and Sesame use market://details | fields stay Play URLs but createWebsiteIntent maps each to same market://details | same | work/lawnchair/src/app/lawnchair/qsb/providers/Firefox.kt:16; work/lawnchair/src/app/lawnchair/qsb/providers/Sesame.kt:13 |
| NO17 | `0610-nogoogle-store-links.patch` | SearchProviderPreferences marketAvailable | StoreLinks.canOpenMarket controls store actions | same call | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SearchProviderPreferences.kt:46 |
| NO18 | `0610-nogoogle-store-links.patch` | SearchProviderPreferences showProvider | hide app-only entries without app or market | NoGooglePrefs.showProvider passes type==APP to same policy | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SearchProviderPreferences.kt:59; work/upbox/src/app/upbox/nogoogle/NoGooglePrefs.kt:26 |
| NO19 | `0610-nogoogle-store-links.patch` | SearchProviderPreferences showDownloadButton | download action hidden when installed or no market | NoGooglePrefs.showDownload same policy | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SearchProviderPreferences.kt:60; work/upbox/src/app/upbox/nogoogle/NoGooglePrefs.kt:37 |
| NO20 | `0610-nogoogle-store-links.patch` | SearchProviderPreferences segmented download button | showAppDownloadButton false without market | same condition | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SearchProviderPreferences.kt:90 |
| NO21 | `0610-nogoogle-store-links.patch` | IconPackPreferences store entry guard | Get more icons shown only when market://search has handler | inline StoreLinks.canOpenUri same URI | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/IconPackPreferences.kt:179 |
| NO22 | `0610-nogoogle-store-links.patch` | IconPackPreferences market search URI | opens market://search?q=icon+pack&c=apps | same URI | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/IconPackPreferences.kt:179 |
| NO23 | `0640-nogoogle-cleanup.patch` | QsbSearchProvider unused imports | baseline removed ActivityNotFoundException and Toast imports | current keeps unused imports after folding into 0600 | same | work/lawnchair/src/app/lawnchair/qsb/providers/QsbSearchProvider.kt:3 |
| NO24 | `0660-store-search-guard.patch` | IconPackPreferences canOpenUri guard | checks market://search URI handler before store entry | same guard folded into 0610 | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/IconPackPreferences.kt:179 |
| NO25 | `0620-nogoogle-modes-workspace.patch` | lawnchair device_profiles default workspaces | four grid layouts use default_workspace_upbox | same four replacements | same | work/lawnchair/res/xml/device_profiles.xml:29 |
| NO26 | `0620-nogoogle-modes-workspace.patch` | res device_profiles default workspaces | five grid layouts use default_workspace_upbox | same five replacements | same | work/res/xml/device_profiles.xml:29 |
| NO27 | `0620-nogoogle-modes-workspace.patch` | res spec_col_count_3_row default workspaces | two grid specs use default_workspace_upbox | same two replacements | same | work/res/xml/spec_col_count_3_row.xml:22 |
| NO28 | `0620-nogoogle-modes-workspace.patch` | DockSearchPreferences HotseatMode filter | hides unavailable Google modes via NoGoogleModes.showGoogleMode | same filter | same | work/lawnchair/src/app/lawnchair/ui/preferences/components/search/DockSearchPreferences.kt:241 |
| NO29 | `0620-nogoogle-modes-workspace.patch` | SmartspacePreferences SmartspaceMode filter | hides unavailable Google modes via NoGoogleModes.showGoogleMode | same filter | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SmartspacePreferences.kt:156 |
| NO30 | `0630-remove-gms-font-certs.patch` | res/values/font_certs.xml removal | GMS font certs deleted | file deleted by patch | same | patches/0630-remove-gms-font-certs.patch:2 |
| NO31 | `0650-wobblechair-name.patch` | build.gradle derived_app_name | debug and release use @string/upbox_app_name | same replacements | same | patches/0650-wobblechair-name.patch:10 |

## styling 0700-0799

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| ST1 | `0700-style-hooks.patch` | LawnchairApp install style hooks | StyleHooks.install(this) in onCreate | same call | same | work/lawnchair/src/app/lawnchair/LawnchairApp.kt:77 |
| ST2 | `0700-style-hooks.patch` | FolderLongPress customize option | UpboxFolderCustomize.option appended | same call | same | work/lawnchair/src/app/lawnchair/folder/FolderLongPress.kt:55 |
| ST3 | `0700-style-hooks.patch` | PathShapeDelegate clip progress animation update | sets clip progress after setClipPath | same two statements on one line | same | work/lawnchair/src/app/lawnchair/icons/shape/PathShapeDelegate.kt:201 |
| ST4 | `0700-style-hooks.patch` | PathShapeDelegate clip progress spring update | sets clip progress in spring builder | same | same | work/lawnchair/src/app/lawnchair/icons/shape/PathShapeDelegate.kt:201 |
| ST5 | `0700-style-hooks.patch` | PathShapeDelegate clip progress animator start | sets clip progress before animator | same | same | work/lawnchair/src/app/lawnchair/icons/shape/PathShapeDelegate.kt:201 |
| ST6 | `0700-style-hooks.patch` | CustomizeDialog icon settings group | ClickablePreference group opens UpboxIconSettings | UpboxIconSettingsGroup same label, subtitle and navigation | same | work/upbox/src/app/upbox/style/StyleUiHooks.kt:20; work/lawnchair/src/app/lawnchair/override/CustomizeDialog.kt:225 |
| ST7 | `0700-style-hooks.patch` | LawnchairShortcut customize folder option | UpboxFolderCustomize.option appended | same call | same | work/lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt:87 |
| ST8 | `0700-style-hooks.patch` | DockPreferences folder style entry | NavigationActionPreference to UpboxFolderStyle | UpboxFolderStyleEntry same label and destination | same | work/upbox/src/app/upbox/style/StyleUiHooks.kt:44; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/DockPreferences.kt:89 |
| ST9 | `0700-style-hooks.patch` | FolderPreferences folder style entry | NavigationActionPreference to UpboxFolderStyle with description | UpboxFolderStyleDetailedEntry same label, subtitle and destination; extra unused upstream vars remain | same | work/upbox/src/app/upbox/style/StyleUiHooks.kt:52; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/FolderPreferences.kt:55 |
| ST10 | `0700-style-hooks.patch` | GeneralPreferences badge style entry | NavigationActionPreference to UpboxBadgeStyle | UpboxBadgeStyleEntry same label and destination | same | work/upbox/src/app/upbox/style/StyleUiHooks.kt:61; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/GeneralPreferences.kt:197 |
| ST11 | `0700-style-hooks.patch` | GeneralPreferences legacy count switch | legacy show notification count switch removed; color/warning visible with dots | same visibility and switch removal | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/GeneralPreferences.kt:180 |
| ST12 | `0700-style-hooks.patch` | IconShapePreference app-icon-only branch | APP_SHAPE uses PreferenceLayout with ShapeTabContent | UpboxShapeScreen same layout and content | same | work/upbox/src/app/upbox/style/StyleUiHooks.kt:35; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/IconShapePreference.kt:107 |
| ST13 | `0700-style-hooks.patch` | PreferenceNavigation style routes | registers UpboxFolderStyle, UpboxBadgeStyle, UpboxIconSettings | upboxStyleRoutes registers same three screens | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:72 |
| ST14 | `0700-style-hooks.patch` | PreferenceRoutes style deep links | three routes with upbox-folder-style, upbox-badge-style, upbox-icon-settings | same routes in UpboxPreferenceRoutes | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:24 |
| ST15 | `0700-style-hooks.patch` | LawnchairUtils preview color override | StyleHooks.folderPreviewColor returns custom preview color | same inline helper call | same | work/lawnchair/src/app/lawnchair/util/LawnchairUtils.kt:220 |
| ST16 | `0700-style-hooks.patch` | LawnchairUtils open folder background override | StyleHooks.openFolderBackgroundColor returns custom open color | same inline helper call | same | work/lawnchair/src/app/lawnchair/util/LawnchairUtils.kt:235 |
| ST17 | `0700-style-hooks.patch` | BubbleTextView badge drawing | StyleHooks.drawNotificationBadge with dot info count | StyleHooks.drawBubbleBadge same context, renderer, count, icon size and color | same | work/upbox/src/app/upbox/style/StyleHooks.kt:647; work/src/com/android/launcher3/BubbleTextView.java:947 |
| ST18 | `0700-style-hooks.patch` | BubbleTextView shouldShowText dock/folder label | hideDockLabel early false before hotseat check | same early false check | same | work/src/com/android/launcher3/BubbleTextView.java:1202 |
| ST19 | `0700-style-hooks.patch` | BubbleTextView setTextVisibility label | hides text when hideDockLabel for folder/dock tag | StyleHooks.bubbleTextVisible same parent/tag logic | same | work/upbox/src/app/upbox/style/StyleHooks.kt:80; work/src/com/android/launcher3/BubbleTextView.java:1218 |
| ST20 | `0700-style-hooks.patch` | DeviceProfile unified badge count | reads StyleHooks.showNotificationCount only | direct StyleHooks.showNotificationCount call, legacy pref read removed | regression fixed | RefactorAuditOtherRangesTest > device profile reads unified badge setting directly; work/src/com/android/launcher3/DeviceProfile.java:737 |
| ST21 | `0700-style-hooks.patch` | ClippedFolderIconLayoutRule folder id | stores per-folder preview id | same mId field and setFolderId | same | work/src/com/android/launcher3/folder/ClippedFolderIconLayoutRule.java:31 |
| ST22 | `0700-style-hooks.patch` | ClippedFolderIconLayoutRule preview layout apply | calls UpboxFolder.apply after stock drawing params | same call and return | same | work/src/com/android/launcher3/folder/ClippedFolderIconLayoutRule.java:94 |
| ST23 | `0700-style-hooks.patch` | ClippedFolderIconLayoutRule spring layout apply | calls UpboxFolder.apply for page 0 after params | same call and return | same | work/src/com/android/launcher3/folder/ClippedFolderIconLayoutRule.java:126 |
| ST24 | `0700-style-hooks.patch` | Folder applyOpenFolderBackground | StyleHooks.applyOpenFolderBackground after background alpha | same call | same | work/src/com/android/launcher3/folder/Folder.java:345 |
| ST25 | `0700-style-hooks.patch` | Folder folderShape fallback | StyleHooks.folderShape else ThemeManager folderShape | StyleHooks.folderShapeOrStock same fallback | same | work/upbox/src/app/upbox/style/StyleHooks.kt:76; work/src/com/android/launcher3/folder/Folder.java:987 |
| ST26 | `0700-style-hooks.patch` | Folder animated folder border | StyleHooks.drawFolderAnimationBorder with clip path | same call on one line | same | work/src/com/android/launcher3/folder/Folder.java:2050 |
| ST27 | `0700-style-hooks.patch` | Folder opened folder clip/background/border | clip, draw custom background or stock, draw border | StyleHooks.drawOpenFolder same three steps in order | same | work/upbox/src/app/upbox/style/StyleHooks.kt:87; work/src/com/android/launcher3/folder/Folder.java:2061 |
| ST28 | `0700-style-hooks.patch` | Folder restore opened folder clip | StyleHooks.restoreOpenFolderClip after dispatchDraw | same call | same | work/src/com/android/launcher3/folder/Folder.java:2063 |
| ST29 | `0700-style-hooks.patch` | Folder update opened folder style | StyleHooks.updateOpenFolderStyle then center if open | UpboxFolder.updateStyle same order | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:130; work/src/com/android/launcher3/folder/Folder.java:855 |
| ST30 | `0700-style-hooks.patch` | Folder getters for style hooks | getUpboxFolderName and getUpboxFooterHeight | same getters | same | work/src/com/android/launcher3/folder/Folder.java:2073 |
| ST31 | `0700-style-hooks.patch` | FolderAnimationManager folder shape | StyleHooks.folderShape else ThemeManager | StyleHooks.folderShapeOrStock same | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:246 |
| ST32 | `0700-style-hooks.patch` | FolderAnimationManager reveal animator background | StyleHooks.createOpenFolderRevealAnimator(mContext, mFolder, shapeDelegate...) | UpboxFolder.reveal delegates same arguments | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:248; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:153 |
| ST33 | `0700-style-hooks.patch` | FolderAnimationManager reveal animator content | same helper with mFolder.getContent target | UpboxFolder.revealContent delegates same target | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:265; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:159 |
| ST34 | `0700-style-hooks.patch` | FolderAnimationManager per-item preview scale | computePreviewItemDrawingParams then previewScale = mTmpParams.scale | same source | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:393 |
| ST35 | `0700-style-hooks.patch` | FolderAnimationManager preview icon offset | uses vLp.width * folderScale - previewSize | same formula | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:406 |
| ST36 | `0700-style-hooks.patch` | FolderAnimationManager preview vertical pivot | adds v.getPivotY() * (iconScale - folderScale) | same pivot term | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:411 |
| ST37 | `0700-style-hooks.patch` | FolderIcon setFolderId | sets preview layout rule folder id | same call | same | work/src/com/android/launcher3/folder/FolderIcon.java:240 |
| ST38 | `0700-style-hooks.patch` | FolderIcon cover badge | StyleHooks.drawNotificationBadge with cover dot count | UpboxFolder.drawCoverBadge same count, size and color | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:110; work/src/com/android/launcher3/folder/FolderIcon.java:708 |
| ST39 | `0700-style-hooks.patch` | FolderIcon folder badge | StyleHooks.drawFolderNotificationBadge with folder dot count | UpboxFolder.drawFolderBadge same count, size and info | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:117; work/src/com/android/launcher3/folder/FolderIcon.java:711 |
| ST40 | `0700-style-hooks.patch` | FolderIcon label visibility | StyleHooks.folderLabelVisible controls text visibility | same helper result | same | work/src/com/android/launcher3/folder/FolderIcon.java:734 |
| ST41 | `0700-style-hooks.patch` | IconAnimationData per-item spring preview anchor/scale | computeSpringAnimationItemParams before previewIconScale from mTmpParams.scale | UpboxFolder.computeSpringParams then mTmpParams.scale; wrong page-wide scale removed | regression fixed | RefactorAuditOtherRangesTest > spring folder animation keeps per-item preview anchors scale and pivot; work/src/com/android/launcher3/folder/IconAnimationData.kt:76 |
| ST42 | `0700-style-hooks.patch` | IconAnimationData preview icon offset | uses iconLayoutParams.width * folderScale - previewIconSize | same per-item preview formula restored | regression fixed | RefactorAuditOtherRangesTest > spring folder animation keeps per-item preview anchors scale and pivot; work/src/com/android/launcher3/folder/IconAnimationData.kt:101 |
| ST43 | `0700-style-hooks.patch` | IconAnimationData preview vertical pivot | adds currentIcon.pivotY * (iconScale - folderScale) | same pivot correction restored | regression fixed | RefactorAuditOtherRangesTest > spring folder animation keeps per-item preview anchors scale and pivot; work/src/com/android/launcher3/folder/IconAnimationData.kt:111 |
| ST44 | `0700-style-hooks.patch` | PreviewBackground preview color | StyleHooks.folderPreviewColor else mBgColor | StyleHooks.folderPreviewColorOrStock same | same | work/upbox/src/app/upbox/style/StyleHooks.kt:72; work/src/com/android/launcher3/folder/PreviewBackground.java:279 |
| ST45 | `0700-style-hooks.patch` | PreviewBackground folder shape | StyleHooks.folderShape else ThemeManager folderShape | StyleHooks.folderShapeOrStock same | same | work/src/com/android/launcher3/folder/PreviewBackground.java:295 |
| ST46 | `0700-style-hooks.patch` | PreviewBackground custom border | StyleHooks.drawFolderBorder early return | UpboxFolder.drawBorder same early return | same | work/src/com/android/launcher3/folder/PreviewBackground.java:379 |
| ST47 | `0700-style-hooks.patch` | PreviewItemManager hidden preview skip | skips p.hidden or UpboxFolderStyle.isHidden | UpboxFolder.isHidden same WeakHashMap check | same | work/src/com/android/launcher3/folder/PreviewItemManager.java:170 |
| ST48 | `0700-style-hooks.patch` | PreviewItemManager stack backdrop | StyleHooks.drawPreviewItemBackdrop per item | same call | same | work/src/com/android/launcher3/folder/PreviewItemManager.java:210 |
| ST49 | `0700-style-hooks.patch` | ShapeDelegate clip progress animation update | sets clip progress after setClipPath | same two statements on one line | same | work/src/com/android/launcher3/graphics/ShapeDelegate.kt:297 |
| ST50 | `0700-style-hooks.patch` | ShapeDelegate clip progress spring update | sets clip progress in spring builder | same | same | work/src/com/android/launcher3/graphics/ShapeDelegate.kt:297 |
| ST51 | `0700-style-hooks.patch` | ShapeDelegate clip progress animator start | sets clip progress before animator | same | same | work/src/com/android/launcher3/graphics/ShapeDelegate.kt:297 |
| ST52 | `0700-style-hooks.patch` | UpboxFolderStyle.applyPreviewLayout move | stack/first-app preview placement and hidden WeakHashMap | UpboxFolder.apply identical implementation | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:43 |
| ST53 | `0700-style-hooks.patch` | UpboxFolderStyle.isHidden move | WeakHashMap hidden preview flag | UpboxFolder.isHidden identical | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:39 |
| ST54 | `0710-folder-close-animation.patch` | BubbleTextView animation backdrop | StyleHooks.drawFolderAnimationBackdrop before super.onDraw | same call and order | same | work/src/com/android/launcher3/BubbleTextView.java:928 |
| ST55 | `0710-folder-close-animation.patch` | ShortcutAndWidgetContainer drawing order enable state | setUpboxDrawingOrderEnabled/isUpboxDrawingOrderEnabled wrap framework flag | setOrder/isOrder same wrapper | same | work/src/com/android/launcher3/ShortcutAndWidgetContainer.java:219 |
| ST56 | `0710-folder-close-animation.patch` | ShortcutAndWidgetContainer child drawing order | StyleHooks.folderChildDrawingOrder | StyleHooks.drawOrder delegates same | same | work/src/com/android/launcher3/ShortcutAndWidgetContainer.java:220; work/upbox/src/app/upbox/style/StyleHooks.kt:563 |
| ST57 | `0710-folder-close-animation.patch` | FolderAnimationManager legacy preview alignment | alignLegacyIcon else previewPos/initialScale defaults | UpboxFolder.fitLegacy returns same defaults and applies scale on opening | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:415; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:100 |
| ST58 | `0710-folder-close-animation.patch` | FolderAnimationManager scale animator start | uses aligned upboxScale | same upboxScale start | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:429 |
| ST59 | `0710-folder-close-animation.patch` | FolderAnimationManager reset scale after animation | sets upboxScale on opening | same upboxScale reset | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:417 |
| ST60 | `0710-folder-close-animation.patch` | FolderPagedView resetView before recycle | UpboxFolderCloseAnimation.resetView clears alpha/backdrop | same call before setVisibility | same | work/src/com/android/launcher3/folder/FolderPagedView.java:288 |
| ST61 | `0710-folder-close-animation.patch` | FolderSpringAnimatorSet icon animators | UpboxFolderCloseAnimation.addIconAnimators controls alpha | UpboxFolder.addAnimators delegates same | same | work/src/com/android/launcher3/folder/FolderSpringAnimatorSet.kt:462; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:106 |
| ST62 | `0710-folder-close-animation.patch` | IconAnimationData exact preview target alignment | UpboxFolderCloseAnimation.alignIcon fallback defaults | UpboxFolder.fit returns alignIconOrDefault same defaults | same | work/src/com/android/launcher3/folder/IconAnimationData.kt:116; work/upbox/src/com/android/launcher3/folder/UpboxFolderCloseAnimation.java:446 |
| ST63 | `0711-folder-badge-animation.patch` | Folder consume badge close reveal | skips stock dot scale reveal when animated reveal consumed | same consumeBadgeCloseReveal guard | same | work/src/com/android/launcher3/folder/Folder.java:1132 |
| ST64 | `0711-folder-badge-animation.patch` | Folder draw animated badge | StyleHooks.drawFolderAnimationBadge with optional clip path | UpboxFolder.drawAnimBadge same null check and call | same | work/src/com/android/launcher3/folder/Folder.java:2065; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:137 |
| ST65 | `0711-folder-badge-animation.patch` | FolderIcon cover mode check | returns mCoverDrawable != null | same | same | work/src/com/android/launcher3/folder/FolderIcon.java:716 |
| ST66 | `0711-folder-badge-animation.patch` | FolderIcon draw badge during animation | sets mDotScale, alpha, drawDot, restores alpha and scale | UpboxFolder.badge sets alpha, draws, restores alpha; mDotScale restored after call | same | work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:142; work/src/com/android/launcher3/folder/FolderIcon.java:717 |
| ST67 | `0720-folder-shape-text.patch` | Folder install open folder style | StyleHooks.installOpenFolderStyle(this) | same call | same | work/src/com/android/launcher3/folder/Folder.java:376 |
| ST68 | `0720-folder-shape-text.patch` | Folder refresh open folder style after bindItems | updateUpboxOpenFolderStyle before centerAboutIcon | same call and order | same | work/src/com/android/launcher3/folder/Folder.java:855 |
| ST69 | `0720-folder-shape-text.patch` | Folder update open style method | updateOpenFolderStyle then centerAboutIcon if open | UpboxFolder.updateStyle same | same | work/src/com/android/launcher3/folder/Folder.java:2072 |
| ST70 | `0720-folder-shape-text.patch` | Folder get folder name | returns mFolderName | same getter | same | work/src/com/android/launcher3/folder/Folder.java:2073 |
| ST71 | `0720-folder-shape-text.patch` | Folder get footer height | returns mFooterHeight | same getter | same | work/src/com/android/launcher3/folder/Folder.java:2074 |
| ST72 | `0720-folder-shape-text.patch` | FolderAnimationManager reveal background morph | StyleHooks.createOpenFolderRevealAnimator for folder | UpboxFolder.reveal delegates same | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:248 |
| ST73 | `0720-folder-shape-text.patch` | FolderAnimationManager reveal content morph | StyleHooks.createOpenFolderRevealAnimator for content | UpboxFolder.revealContent delegates same | same | work/src/com/android/launcher3/folder/FolderAnimationManager.java:265 |
| ST74 | `0720-folder-shape-text.patch` | FolderPagedView opened folder item text color | StyleHooks.applyOpenFolderItemTextColor after layout params | same call | same | work/src/com/android/launcher3/folder/FolderPagedView.java:379 |
| ST75 | `0720-folder-shape-text.patch` | FolderSpringAnimatorSet reveal background morph | StyleHooks.createOpenFolderRevealAnimator for folder | UpboxFolder.revealBackground delegates same | same | work/src/com/android/launcher3/folder/FolderSpringAnimatorSet.kt:360; work/upbox/src/com/android/launcher3/folder/UpboxFolder.java:165 |
| ST76 | `0720-folder-shape-text.patch` | FolderSpringAnimatorSet reveal content morph | StyleHooks.createOpenFolderRevealAnimator for folder.content | UpboxFolder.revealContent delegates same | same | work/src/com/android/launcher3/folder/FolderSpringAnimatorSet.kt:364 |

## actions 0800-0899

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| AC1 | `0800-swipe-actions.patch` | DirectionalGestureListener shouldReactToSwipe | ItemSwipeDisambiguation.reactsToSwipe thresholds | UpboxGestureHooks.reactsToSwipe delegates same thresholds | same | work/lawnchair/src/app/lawnchair/gestures/DirectionalGestureListener.kt:36; work/upbox/src/app/upbox/gestures/UpboxGestureHooks.kt:28 |
| AC2 | `0800-swipe-actions.patch` | IconGestureListener swipe revision field | cachedUpboxSwipeRevision initialized Long.MIN_VALUE | same field and initial value | same | work/lawnchair/src/app/lawnchair/gestures/IconGestureListener.kt:34 |
| AC3 | `0800-swipe-actions.patch` | IconGestureListener configured gestures refresh | refreshes when DataStore or swipe revision changes | same condition and revision update | same | work/lawnchair/src/app/lawnchair/gestures/IconGestureListener.kt:116 |
| AC4 | `0800-swipe-actions.patch` | IconGestureListener per-item swipe override | SWIPE_UP reads stored override; NoOp suppresses fallback | UpboxItemSwipe.resolveOverride returns same SwipeOverride semantics | same | work/lawnchair/src/app/lawnchair/gestures/IconGestureListener.kt:162; work/upbox/src/app/upbox/actions/UpboxItemSwipe.kt:104 |
| AC5 | `0800-swipe-actions.patch` | CustomizeDialog per-item swipe picker | UpboxItemSwipePreference replaces SWIPE_UP row | same placement and replacement | same | work/lawnchair/src/app/lawnchair/override/CustomizeDialog.kt:211 |
| AC6 | `0800-swipe-actions.patch` | BubbleTextView swipe-up hint | draws hint for ItemInfo tags after indicators | same tag check and drawHint call | same | work/src/com/android/launcher3/BubbleTextView.java:932 |
| AC7 | `0801-webhook-cleartext.patch` | AndroidManifest cleartext traffic | usesCleartextTraffic true for validated private HTTP webhooks | same manifest attribute | same | work/lawnchair/AndroidManifest.xml:66 |

## search 1000-1099

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| SE1 | `1000-search-hooks.patch` | AndroidManifest calendar permission | READ_CALENDAR permission | same permission | same | work/lawnchair/AndroidManifest.xml:29 |
| SE2 | `1000-search-hooks.patch` | LawnchairLocalSearchAlgorithm providers | adds UpboxSearchProviders.all() | same provider list append | same | work/lawnchair/src/app/lawnchair/search/algorithms/LawnchairLocalSearchAlgorithm.kt:63 |
| SE3 | `1000-search-hooks.patch` | LawnchairLocalSearchAlgorithm app results tags | UpboxSearchHooks.withTagResults wraps app search | same call | same | work/lawnchair/src/app/lawnchair/search/algorithms/LawnchairLocalSearchAlgorithm.kt:68 |
| SE4 | `1000-search-hooks.patch` | LawnchairLocalSearchAlgorithm overlay targets | appends UpboxSearchHooks.targets | same append | same | work/lawnchair/src/app/lawnchair/search/algorithms/LawnchairLocalSearchAlgorithm.kt:202 |
| SE5 | `1000-search-hooks.patch` | DrawerSearchPreferences search settings | adds UpboxSearchSettings composable | same entry | same | work/lawnchair/src/app/lawnchair/ui/preferences/components/search/DrawerSearchPreferences.kt:216 |

## fallback icons 1100-1199

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| FA1 | `1100-fallback-icons.patch` | LawnchairIconProvider fallback lookup | UpboxFallbackIcons.getIcon after base icon, only when pack misses | same arguments and return | same | work/lawnchair/src/app/lawnchair/icons/LawnchairIconProvider.kt:163 |
| FA2 | `1100-fallback-icons.patch` | LawnchairIconProvider cache state fingerprint | adds fallback stateFingerprint to theme data key | same fingerprint suffix | same | work/lawnchair/src/app/lawnchair/icons/LawnchairIconProvider.kt:242 |
| FA3 | `1100-fallback-icons.patch` | IconPackProvider Pixelarticons pseudo-pack | returns UpboxPixelArtIconPack for its package id | same early return | same | work/lawnchair/src/app/lawnchair/icons/iconpack/IconPackProvider.kt:30 |
| FA4 | `1100-fallback-icons.patch` | SelectIconPreference Pixelarticons entries | appends UpboxPixelArtPicker.entries to icon packs | same list append | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/SelectIconPreference.kt:94 |
| FA5 | `1100-fallback-icons.patch` | AdvancedIconPreferences fallback entry | NavigationActionPreference to GeneralFallbackIcons | FallbackIconsEntry same label and destination | same | work/upbox/src/app/upbox/fallback/ui/FallbackIconsPreferences.kt:487; work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/AdvancedIconPreferences.kt:62 |
| FA6 | `1100-fallback-icons.patch` | PreferenceNavigation fallback routes | registers FallbackIconsPreferences and preview screen | upboxFallbackRoutes registers same two screens | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:90 |
| FA7 | `1100-fallback-icons.patch` | PreferenceRoutes fallback deep links | GeneralFallbackIcons and Preview routes | same routes in UpboxPreferenceRoutes | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:44 |

## data 1200-1299

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| DA1 | `1200-data.patch` | AndroidManifest biometric permission | USE_BIOMETRIC permission | same permission | same | work/lawnchair/AndroidManifest.xml:30 |
| DA2 | `1200-data.patch` | AndroidManifest privacy vault activity | non-exported UpboxPrivacyVaultActivity | same activity attributes | same | work/lawnchair/AndroidManifest.xml:138 |
| DA3 | `1200-data.patch` | LawnchairApp install data hooks | UpboxDataHooks.install(this) in onCreate | same call and order | same | work/lawnchair/src/app/lawnchair/LawnchairApp.kt:79 |
| DA4 | `1200-data.patch` | AllAppsSearchInput privacy keyword | UpboxPrivacyHooks.onSearchQuery(context, it) before empty check | same call and order | same | work/lawnchair/src/app/lawnchair/allapps/AllAppsSearchInput.kt:333 |
| DA5 | `1200-data.patch` | LawnchairAlphabeticalAppsList folder filtering | filterDrawerApps on resolved folder apps | same let call | same | work/lawnchair/src/app/lawnchair/allapps/LawnchairAlphabeticalAppsList.kt:115 |
| DA6 | `1200-data.patch` | SearchUtils hidden app search filter | privacy blocks hidden apps before hiddenAppsInSearch mode | filterHiddenInSearch returns same filtered sequence or null | same | work/lawnchair/src/app/lawnchair/search/algorithms/SearchUtils.kt:58; work/upbox/src/app/upbox/privacy/UpboxPrivacyHooks.kt:125 |
| DA7 | `1200-data.patch` | AppDrawerPreferences privacy entry | UpboxPrivacySettingsEntry in app drawer settings | same entry | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/AppDrawerPreferences.kt:93 |
| DA8 | `1200-data.patch` | BackupAndRestorePreference data entries | UpboxBackupDataEntries in backup group | same entry | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/BackupAndRestorePreference.kt:36 |
| DA9 | `1200-data.patch` | HiddenAppsPreferences privacy lock | enabled privacy shows locked screen and returns | UpboxPrivacyGate returns false/true and renders same locked screen | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/HiddenAppsPreferences.kt:57; work/upbox/src/app/upbox/privacy/ui/UpboxPrivacyPreferences.kt:197 |
| DA10 | `1200-data.patch` | PreferenceNavigation data privacy routes | registers UpboxData and UpboxPrivacy screens | upboxDataPrivacyRoutes registers same two screens | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:105 |
| DA11 | `1200-data.patch` | PreferenceRoutes data privacy deep links | UpboxData and UpboxPrivacy routes | same routes in UpboxPreferenceRoutes | same | work/upbox/src/app/lawnchair/ui/preferences/navigation/UpboxPreferenceRoutes.kt:59 |
| DA12 | `1200-data.patch` | PredictionRowView predicted apps filter | filterPredictedItems on predicted apps list | same call before filtering | same | work/quickstep/src/com/android/launcher3/appprediction/PredictionRowView.java:200 |
| DA13 | `1200-data.patch` | QuickstepLauncher predicted container filter | filterPredicted before super.bindPredictedContainerInfo | same call and order | same | work/quickstep/src/com/android/launcher3/uioverrides/QuickstepLauncher.java:615 |

## branding 1400-1499

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| BR1 | `1400-branding.patch` | AndroidManifest-common launcher icon | upbox adaptive icon and roundIcon | same attributes | same | work/AndroidManifest-common.xml:85 |
| BR2 | `1400-branding.patch` | lawnchair AndroidManifest settings icon | PreferenceActivity uses upbox launcher icon | same icon | same | work/lawnchair/AndroidManifest.xml:74 |
| BR3 | `1400-branding.patch` | lawnchair AndroidManifest shortcut icon | LawnchairShortcutActivity uses upbox launcher icon | same icon | same | work/lawnchair/AndroidManifest.xml:98 |
| BR4 | `1400-branding.patch` | config live information default | config_default_live_information_enabled false | same false value | same | work/lawnchair/res/values/config.xml:158 |
| BR5 | `1400-branding.patch` | GestureHandlerConfig default icon | iconRes default upbox launcher mipmap | same resource | same | work/lawnchair/src/app/lawnchair/gestures/config/GestureHandlerConfig.kt:40 |
| BR6 | `1400-branding.patch` | GestureHandlerOption OpenApp icon | OpenApp option uses upbox launcher mipmap | same resource | same | work/lawnchair/src/app/lawnchair/gestures/config/GestureHandlerOption.kt:37 |
| BR7 | `1400-branding.patch` | SearchTargetFactory market result icon | market search target uses upbox launcher icon | same resource | same | work/lawnchair/src/app/lawnchair/search/adapter/SearchTargetFactory.kt:222 |
| BR8 | `1400-branding.patch` | PreferenceViewModel default icon pack | System icons placeholder uses upbox launcher icon | same two occurrences | same | work/lawnchair/src/app/lawnchair/ui/preferences/PreferenceViewModel.kt:60 |
| BR9 | `1400-branding.patch` | About.kt rename to LawnchairAbout | upstream About renamed; overlay UpboxAbout provides About | same rename and overlay route | same | work/lawnchair/src/app/lawnchair/ui/preferences/about/About.kt:67; work/upbox/src/app/lawnchair/ui/preferences/about/UpboxAbout.kt:41 |
| BR10 | `1400-branding.patch` | About.kt commit URL | long-press version opens upbox-launcher repository | dead LawnchairAbout still uses upstream commit URL | question | work/lawnchair/src/app/lawnchair/ui/preferences/about/About.kt:153 |
| BR11 | `1400-branding.patch` | About.kt privacy policy URL | privacy link points to upbox-launcher repository | dead LawnchairAbout still uses lawnchair.app privacy URL | question | work/lawnchair/src/app/lawnchair/ui/preferences/about/About.kt:274 |
| BR12 | `1400-branding.patch` | AboutViewModel upstream link state | AboutUiState does not receive topLinks/bottomLinks | constructor arguments removed again; state empty; unused private list definitions remain | regression fixed | RefactorAuditOtherRangesTest > about view model leaves upstream link lists empty; work/lawnchair/src/app/lawnchair/ui/preferences/about/AboutViewModel.kt:47 |
| BR13 | `1400-branding.patch` | FeatureFlagsPreference workspace hint | hint says Wobblechair backup and restore system | same string | same | work/lawnchair/src/app/lawnchair/ui/preferences/destinations/FeatureFlagsPreference.kt:83 |
| BR14 | `1400-branding.patch` | quickstep launcher manifest icon | upbox adaptive icon | same attribute | same | work/quickstep/AndroidManifest-launcher.xml:41 |
| BR15 | `1400-branding.patch` | quickstep manifest icon | upbox adaptive icon | same attribute | same | work/quickstep/AndroidManifest.xml:65 |
| BR16 | `1400-branding.patch` | build.gradle branding res dirs | debug and release include upbox/res-branding | same source dirs configured in overlay/upbox/build.gradle | same | overlay/upbox/build.gradle:18 |

## direct boot 1500-1599

| ID | Patch file | Hook | Baseline behaviour | Current behaviour | Verdict | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| DI1 | `1500-direct-boot.patch` | LawnchairApp baseline profile install defer | LockedUserState.runOnUserUnlocked wraps scheduleBaselineProfileInstall | same call and order | same | work/lawnchair/src/app/lawnchair/LawnchairApp.kt:85 |
| DI2 | `1500-direct-boot.patch` | LawnchairProcessInitializer bug reporter defer | LockedUserState.runOnUserUnlocked wraps LawnchairBugReporter.INSTANCE.get | same wrapper and context | same | work/lawnchair/src/app/lawnchair/LawnchairProcessInitializer.kt:15 |
| DI3 | `1500-direct-boot.patch` | MainProcessInitializer FileLog defer | LockedUserState.runOnUserUnlocked sets FileLog dir to dataDir/files | UpboxDebugHooks.deferFileLog uses same lock, path and FileLog.setDir | same | work/src/com/android/launcher3/MainProcessInitializer.java:85; work/upbox/src/app/upbox/debug/UpboxDebugHooks.kt:39 |
| DI4 | `1501-debug-strictmode.patch` | MainProcessInitializer StrictMode install | debug builds call UpboxDebugHooks.install(context) | same BuildConfig.DEBUG guard and call | same | work/src/com/android/launcher3/MainProcessInitializer.java:67 |
| DI5 | `1500-direct-boot.patch` | UpboxDebugHooks deferFileLog helper | uses applicationInfo.dataDir/files after unlock | same dataDir/files path and lock | same | DirectBootGuardTest; work/upbox/src/app/upbox/debug/UpboxDebugHooks.kt:41 |


## Questions for Dennis

`About.kt` still contains the dead upstream `LawnchairAbout` composable with the
upstream commit and privacy URLs, and `AboutViewModel.kt` still defines the two
unused private link lists. The routed About screen is the overlay `UpboxAbout.kt`,
which is unchanged. Restoring the dead-code removal needs about 50 more changed
lines in `patches/1400-branding.patch`, which is at 39/40 lines; should that
budget be raised or is dropping dead-code cleanup intended?
