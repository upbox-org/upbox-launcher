# Wobblechair development guide

This guide covers the overlay and patch stack, local workflow, release and
versioning scheme, upstream hook map, app icon, emulator, CI and maintenance
details. For feature manuals see [features.md](features.md); for the project
overview and license see [README.md](../README.md).

## Table of contents

- [Architecture](#architecture)
- [Requirements](#requirements)
- [Local workflow](#local-workflow)
- [Recents provider module](#recents-provider-module)
- [Releases, Obtainium and versioning](#releases-obtainium-and-versioning)
- [Upstream hook map](#upstream-hook-map)
- [App icon](#app-icon)
- [Patch stack](#patch-stack)
- [Resolving patch conflicts](#resolving-patch-conflicts)
- [Emulator](#emulator)
  - [Widgets on the emulator](#widgets-on-the-emulator)
  - [Testing Recents on the emulator](#testing-recents-on-the-emulator)
  - [Maestro UI tests](#maestro-ui-tests)
  - [Screenshot regression tests](#screenshot-regression-tests)
- [CI](#ci)
- [Secrets](#secrets)
- [Keystore backup](#keystore-backup)

## Architecture

This repo does not contain launcher source code of its own. `upstream.lock` pins a commit from
[LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(branch `16-dev`). Wobblechair is based on Lawnchair, which in turn is based on Android's Launcher3. This repository (`upbox-launcher`) keeps Lawnchair upstream untouched and carries our changes as a new-file overlay plus small, marked hooks on a pinned commit. The package name, repo name and `upbox:` patch marker are kept for continuity. On top of the pinned commit sit:

| Path | Content |
| --- | --- |
| `overlay/` | New files only: `upbox/src` (launcher code), `upbox/res` (resources), `upbox/res-branding` (localized Wobblechair branding overrides), `upbox/tests` (JVM tests), `upbox/third_party` (origin and license of Pixelarticons) and the bridge `platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UpboxBadgeOverride.java` in the iconloaderlib submodule. |
| `patches/` | Ordered patch stack `NNNN-topic.patch`, applied in filename order. Every changed line carries `upbox:` or sits inside a marked block. `patches/BUDGETS` limits number ranges and changed-line budgets. A patch may touch files in the `platform_frameworks_libs_systemui` submodule; it is applied there with `git apply -pN --3way` and stored as its own commit. |
| `scripts/` | `apply.sh`, `update.sh`, `mkpatch.sh`, `patch-stats.sh`, `build.sh`, `test.sh`, `test-release-version.sh`, `test-module-update.sh`, `test-launcher-crashes.py`, `emu.sh`, `emu-recents.sh`, `launcher_crashes.py` and shared helpers. |
| `maestro/` | Maestro UI flows for home, drawer, folders, settings, badges and Recents, driven by `scripts/ui-test.sh`. |
| `.github/workflows/` | Release build and weekly upstream check. |
| `VERSION` | Next version without leading `v` (strict SemVer); may end in `-dev` on `dev`; a release tag `v<VERSION>` requires no `-dev`. |
| `work/` | Throwaway checkout of the locked commit (gitignored). Never committed. |

New upstream commits are tested via `update.sh` and pinned only after a full PASS. Project rule: every feature must work on devices without Google services, including de-Googled ROMs and microG.

## Requirements

- JDK 21 (required by Lawnchair 16-dev)
- Android SDK with platform 37.2 and build-tools 37.0.0, reachable via `ANDROID_HOME` or `ANDROID_SDK_ROOT`
- Signing file `~/.config/upbox-launcher/keystore.properties` with keys `storeFile`, `storePassword`, `keyAlias`, `keyPassword`; `storeFile` may be absolute. Default path can be overridden with `UPBOX_KEYSTORE_PROPERTIES`.
- Reachable `github.com/LawnchairLauncher/lawnchair` (HTTPS or `UPSTREAM_URL`); submodules are initialized automatically.

## Local workflow

```bash
# optional: test and pin a new upstream state
./scripts/update.sh                 # default: 16-dev HEAD
./scripts/update.sh <sha|branch|tag>

./scripts/apply.sh                  # fresh work/ from upstream.lock + overlay + patch stack
./scripts/apply.sh --upto 0001      # only through patch 0001
./scripts/build.sh                  # signed APK using VERSION -> out/upbox-<shortsha>.apk
UPBOX_RELEASE_TAG=v0.1.0-beta.1 ./scripts/build.sh  # release names; tag must match VERSION
adb install -r out/upbox-<shortsha>.apk
```

`apply.sh` hard-resets `work/` to the locked commit, initializes upstream submodules, copies `overlay/` (refusing to overwrite upstream files), links `keystore.properties` and applies patches in filename order with `git apply --3way`. After each patch a local commit `upbox-patch: <file>` is created in `work/`; overlay files stay untracked. Output is `PASS`/`FAIL` per patch. On error the run stops, `work/` is kept with conflict markers, `work/.upbox-state` names the failing patch, and the script exits 1. Ignored build caches in `work/` are preserved.

`build.sh` builds `assembleLawnWithQuickstepGithubRelease` (the official GitHub release task, determined via `./gradlew tasks --all`) with `--max-workers=2` and verifies the signature with `apksigner`. Every build reads `VERSION` (or validates `UPBOX_RELEASE_TAG` against it) and passes `versionName` and `versionCode` to Gradle through the `upbox:` hook in `patches/0002-upbox-version.patch`; Gradle fails if those values are missing, so there is no upstream versionCode fallback. This applies to local builds, `workflow_dispatch` runs and tag builds alike. Without a release tag the APK goes to `out/upbox-<shortsha>.apk`; with `UPBOX_RELEASE_TAG=vX.Y.Z` it goes to `out/wobblechair-vX.Y.Z.apk` plus `out/wobblechair-vX.Y.Z.apk.sha256`. Only the certificate SHA-256 is printed.

`test.sh` first runs `scripts/check-docs.py`, `scripts/check-strings.py` (German completeness, placeholder parity and stray Lawnchair branding in Wobblechair strings; allowlist in `scripts/strings-allowlist.txt`) and `scripts/test-release-version.sh` (versionCode formula table, limits, ordering, invalid pre-release labels, tag matching and the `-dev` rule) and `scripts/test-module-update.sh` (stub tests without a device: package cache and compile stamps of the module, `device-check.sh` hints, backup choice and restore of `device-install.sh`) and `scripts/test-launcher-crashes.py` (which launcher crashes of an emulator are a `WARN` and which a `FAIL`), then the JVM tests in `work/upbox/tests` (badge: defaults with empty preferences, roundtrip, reset, migration of old styles, unknown fallback, icon search, recently used icons, image downscaling, ARGB parsing; styling: stock defaults (dot only, circle, System closed shape and rounded-square opened shape), full roundtrip, transparent colors, reset, unknown enum fallback, independent closed/opened folder shape resolution, folder shape and Lawnchair color migration with reset precedence, migration for every combination of both old counter preferences and reset precedence, badge shape persistence and pill-width/corner geometry for 1, 2, 3 digits and 99+, per-folder hidden labels, border color persistence, per-folder preview style resolution, style change propagation and preview geometry, rounded-square radius stability across shape switches, oval/circle inscribed padding and reveal target geometry, and opened-folder auto contrast plus manual override; gestures: 35 state and recognition tests for all 13 gestures plus three group and language tests; actions: seven webhook validation tests, four template resolution tests and six swipe/tap/drag disambiguation tests; drawer: seventeen layout/tab/settled-row tests, eleven sheet IME/scroll and monotonic transition geometry tests, seven preference migration tests and one port guard; drawer organization: eight tag model tests, sixteen tab/filter/mixed-list tests and two backup round-trip tests; search: tag matching, unit parser and conversions for all dimensions, ECB XML parsing, daily rate caching and offline fallback, Nextcloud Login Flow v2 and OCS search parsing from a recorded fixture, and search switch defaults; fonts: ID mapping, URL selection from a Fontsource API response, cache hit/miss and rejection of corrupt TTF files; popup: eleven placement and scroll decision tests for screen heights, insets and item counts; fallback icons: Off defaults, settings round trip, pack palette extraction, pack shape detection, 24x24 nearest-neighbour pixelation, monogram initials and pixel font, and cache keys; no-Google: search default and remote fallback, Brave search URL encoding, `market://` URI resolution, hiding of store actions without a handler, and hiding of Google modes and Lens; data: automatic backup debounce, content hash, naming and retention with manual backups untouched, settings JSON stable export, round trip, diff, unknown-key warning, validation errors, and hidden-app privacy filtering/secret entry rules; branding: About credit grouping, header link policy, provenance and format exceptions, English/German About strings and completeness of the localized branding overrides; recents: six `RecentsProviderEvaluator` tests covering all four states, priority ordering, short component syntax and malformed or empty component strings, `RecentsCornerRadiusPolicy` tests covering the 0..150 px range with 0 as square corners for task cards and window transitions, `RecentsActionButtonPolicy` tests for per-button gating and stale-flag recovery, `RecentsActionButtonLayoutPolicy` tests for symmetric 1 to 5 button rows and equal padding/gaps, `RecentsInfoBarPolicy` tests for free/total RAM formatting, open and locked app counts and Overview fade alpha, `RecentsLongPressPolicy` tests for clear-others filtering (focused and locked stay open) and one-time tip gating, `RecentsActionBarLayoutPolicy` tests for the compact phone layout and taskbar clearance, `RecentsBackgroundPolicy` tests for blur mapping, fallback and downsampling bounds, `RecentsBackgroundTransitionPolicy` tests for every transition direction, 0% blur and opacity overrides, Home/All Apps isolation and frame-1 activation, `RecentsBackgroundLifecycle` tests for safe repeated detach/reattach plus a source guard that the background layer, info bar, icon strip and alternate-mode overlay detach, unbind and rebind paths never call `removeView` or `removeAllViews`, `RecentsActionFeedbackPolicy` readiness tests, `RecentsAnimationStartParcel` tests for compact/legacy AIDL layouts, `RecentsRecoveryPolicy` tests, `UpboxProtoLogGuard` tests, `RecentsOneHandedPolicy` tests for all three modes, offset clamping, action-bar and safe-bottom clearance and Overview progress fade, `RecentsSwipeDownPolicy` tests for drag classification, threshold action resolution, damped pull and storage-key fallback, `RecentsCardTransformPolicy` tests for identity on `STANDARD`, offset clamping, Overview-progress weighting of every transform component, density-scaled camera distance, balanced non-clipping angles/offsets and the Carousel, Card fan and Compact stack transforms including no rotation on Compact stack, `RecentsAndroidVersionPolicyTest` tests Android 16.0 detection through `SDK_INT_FULL` 3600000 versus 3600001, the `ro.build.version.sdk_full` property fallback, fingerprint fallbacks and compact layout selection, and `RecentsChromeGeometryTest` tests info bar top, search bar placement, content bounds, task rect fit scaling and clearing across chrome combinations and screen sizes, idempotent task rect adjustment for every chrome combination and taskbar clearance, the unchanged upstream rect with all extras off and no clearance, and aspect ratio preservation within one pixel; `RecentsOverlayActivationPolicy` tests that only the vertical stack and grid presentations show the overlay and that it only cross-fades at progress >= 0.85 without hiding stock cards mid-swipe, `RecentsSession` tests for every combination of layout, order, query and session reset (the presentation never depends on the order, the order never on the layout or query) and for the point at which the cards of a visit are sorted, `RecentsCardOrderPolicy` tests for the row positions including fixed tiles, the large tablet tile and unknown tasks, `RecentsQueryPolicy` tests for case-insensitive label/package filtering and deterministic `RECENT`, `ALPHA_ASC` (umlauts next to their base letter) and `LOCKED_FIRST` sorting with recency tie-breakers, and `RecentsGridLayoutPolicy` tests for clamping columns, rows and card scale, per-card sizing and visible card count, `RecentsLiveTileRecoveryPolicy` tests for empty targets, canceled recovery, invisibility flag guards, deferred-reset guarding, normal-swipe live-tile preservation and snapshot reload recovery transitions, `RecentsBackgroundRenderCache` tests for image key refresh, blur quantization/deduplication, scrim and window blur deduplication, `RecentsPreviewBlurPolicy` tests for live-tile suppression and frosted overlay rules, `UpboxDefaultOffTest` source and store checks that every `upbox_*` preference defaults off or to its stock value with a small justified allowlist, and `ViewTreeMutationGuardTest` source guards that no overlay attach, layout, draw or dispatch callback calls `addView`, `removeView`, `addOnAttachStateChangeListener` or `bringChildToFront` without post, that sorting the Recents cards waits for the end of a layout pass and that the Recents list is never rebuilt within one). The test build compiles only the Android-free files from `upbox/src/app/upbox/badge/model`, `upbox/src/app/upbox/style/model`, `upbox/src/app/upbox/gestures/engine`, `upbox/src/app/upbox/actions/model`, `upbox/src/app/upbox/drawer/model`, `upbox/src/app/upbox/search/model`, `upbox/src/app/upbox/fonts/model`, `upbox/src/app/upbox/popup/model`, `upbox/src/app/upbox/fallback/model`, `upbox/src/app/upbox/nogoogle/model`, `upbox/src/app/upbox/data/model`, `upbox/src/app/upbox/privacy/model`, `upbox/src/app/upbox/branding/model`, `upbox/src/app/upbox/recents/model` and `upbox/src/app/upbox/drawer/DrawerGeometry.java`; an earlier `apply.sh` is required.

The Robolectric test for `MotionEventAdapter` (four tests with real `MotionEvent` objects) runs in the app module because it needs Android classes:

```bash
cd work && ./gradlew testLawnWithQuickstepGithubDebugUnitTest --tests 'app.upbox.gestures.*'
```

## Recents provider module

**Root access via a KernelSU-Next or Magisk-compatible root module is strictly required, and there is no non-root way to make Wobblechair the Recents provider on Android.** Android protects `MANAGE_ACTIVITY_TASKS` as `signature|recents` and grants it at boot only to the package named by `config_recentsComponentName`; a root module must mount the boot-time static overlay and the `system_ext/priv-app` Wobblechair copy. Full device setup (KernelSU-Next custom profile with **Umount modules** off for `app.lawnchair.upbox`, migration from QuickSwitch plus `upbox_recents_overlay`, `/data/app/` shadow recovery, verification and rescue paths) is in [`tools/kernelsu/upbox_recents/README.md`](../tools/kernelsu/upbox_recents/README.md).

Build the standalone module zip from a signed APK:

```bash
./scripts/apply.sh
./scripts/build.sh
./tools/kernelsu/upbox_recents/build-module.sh out/upbox-<shortsha>.apk
```

The builder writes `out/upbox-recents-ksu-module.zip` (gitignored; override with `UPBOX_MODULE_ZIP`) after verifying the overlay manifest and signature, the Wobblechair package and `MANAGE_ACTIVITY_TASKS`, the APK `versionName`/`versionCode`, the generated privapp-permissions and hidden-API whitelist XMLs, and the zip entry list. The packaged `module.prop` gets `version=v<versionName>` and `versionCode=<versionCode>` derived automatically from the bundled Wobblechair APK (for example `version=v0.2.0-dev`, `versionCode=1700200100`), while the tracked `module.prop` stays untouched and supplies `id`, `name`, `author` and `description`. The module bundles `module.prop`, `customize.sh`, `post-fs-data.sh`, `service.sh`, `action.sh`, `status.sh`, `QuickSwitchOverlay.apk`, the privileged Wobblechair APK under `system/system_ext/priv-app/Wobblechair/` and both XML files under `system/system_ext/etc/`. `customize.sh` sets `0755` on `action.sh`, `post-fs-data.sh` and `service.sh` and `0644` on `status.sh`, clears a stale `/data/local/tmp/upbox-recents-off` kill switch and warns about a leftover `quickswitch` module or `/data/app/` `UPDATED_SYSTEM_APP` shadow. `status.sh` atomically updates `module.prop` `description=` while preserving `version=` and `versionCode=`; `post-fs-data.sh` deletes the stale PackageManager cache entries once per module install and reports early `[SKIP]`/`[ERR]` states, `service.sh` refreshes the complete post-boot state, disables the legacy fabricated overlay and compiles Wobblechair once per module install, and `action.sh` provides the KernelSU-Next **Action** button report. `verify-device.sh` checks the log, mount, kill switch, `MANAGE_ACTIVITY_TASKS`, active static and legacy overlays, `codePath`, update shadow, `TouchInteractionService`, installed script modes, dynamic status and an optional APK SHA-256 plus `module.prop` version/versionCode match.

## Releases, Obtainium and versioning

Releases are public GitHub releases on `upbox-org/upbox-launcher`, built from immutable `vX.Y.Z` tags.

### Install with Obtainium

Add the repository URL as a GitHub source in Obtainium:

- Repository URL: `https://github.com/upbox-org/upbox-launcher`
- APK filter regex: `^wobblechair-v.*\.apk$` (excludes the `.apk.sha256` asset)
- Enable "Include prereleases" only if you also want `-alpha`, `-beta` or `-rc` builds.

Obtainium follows the published release tags `vX.Y.Z`; each release ships `wobblechair-vX.Y.Z.apk` and `wobblechair-vX.Y.Z.apk.sha256`.

All release APKs are signed with the same key (certificate DN `CN=upbox-org`). Verify a download with:

- Certificate SHA-256: `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- `apksigner verify --print-certs wobblechair-vX.Y.Z.apk` (compare `certificate SHA-256 digest`)
- `sha256sum -c wobblechair-vX.Y.Z.apk.sha256` (run in the directory containing the APK)

Android also only installs an update signed with the same key; a mismatching signature means the file did not come from this project.

### Versioning

`VERSION` contains the version without the leading `v` (strict [SemVer 2.0.0](https://semver.org/)). On `dev` during development it may carry the exact pre-release suffix `-dev` (for example `0.2.0-dev`); tag builds require a `VERSION` without `-dev`. The git tag must be `v` followed by exactly the content of `VERSION`; release builds fail if the tag is not valid SemVer or does not match `VERSION`. `versionName` is the tag without `v`. Every build derives `versionName` and `versionCode` from `VERSION` (local `scripts/build.sh` and `workflow_dispatch` included); Gradle fails if the values are missing, so the upstream default `versionCode` can no longer be built.

`versionCode` is derived deterministically from `versionName`:

```text
versionCode = 1_700_000_000 + MAJOR * 10_000_000 + MINOR * 100_000 + PATCH * 1_000 + RANK
```

- `MAJOR` 0–39, `MINOR` 0–99, `PATCH` 0–99 (the build fails outside these ranges).
- `RANK`:
  - `dev` (local/dev builds only): `100`.
  - `alpha.N`: `200 + N`; `beta.N`: `400 + N`; `rc.N`: `600 + N`, with `N` 0–198.
  - Stable release (no pre-release suffix): `999`.
  - Any other pre-release label fails the build.
- Build metadata after `+` stays in `versionName` but does not affect `versionCode` (SemVer precedence ignores it).
- The base `1_700_000_000` is above upstream Lawnchair's `versionCode` `1_600_020_100` used by earlier Wobblechair builds, so releases install as updates without changing the package name. The maximum valid `versionCode` is `2_099_999_999` (< `2_100_000_000`).
- Within a core version the channels are strictly ordered (`dev` < `alpha.0` < `alpha.1` … < `alpha.198` < `beta.0` … < `rc.198` < stable); `N` is compared numerically like SemVer numeric identifiers, and each minor/patch step outranks every pre-release and stable build of the previous core version.

Examples: `0.1.0-dev` → `1700100100`, `0.1.0-alpha.0` → `1700100200`, `0.1.0-beta.1` → `1700100401`, `0.1.0-rc.1` → `1700100601`, `0.1.0` → `1700100999`, `0.2.0-dev` → `1700200100`, `0.2.0` → `1700200999`, `39.99.99` → `2099999999`.

Check and generate notes locally:

```bash
./scripts/release-version.sh "v$(cat VERSION)"
./scripts/release-notes.sh v0.1.0-beta.1
```

`release-notes.sh` groups commits since the previous reachable release tag into Features (`feat`), Fixes (`fix`), Documentation (`docs`) and Other, then adds the pinned Lawnchair commit from `upstream.lock` and the Fugueti reference from `upstream-fugueti.lock`.

### Release process

Dennis creates the tags and releases only after testing; `main` is never touched.

1. While developing on `dev`, keep `VERSION` at the next version with the exact `-dev` suffix (for example `0.2.0-dev`). To prepare a release, set `VERSION` to the release version without `-dev` (for example `0.2.0-beta.1` or `0.2.0`), commit and push the commit. Do not tag yet.
2. Test the exact commit: `./scripts/apply.sh`, `./scripts/test.sh`, build/install on the device/emulator (`./scripts/build.sh`), and check `./scripts/release-version.sh "v$(cat VERSION)"`.
3. Make sure `HEAD == origin/dev` and the working tree is clean, then create the immutable annotated tag: `git tag -a v0.2.0-beta.1 -m "Wobblechair v0.2.0-beta.1"`.
4. Push only the tag: `git push origin v0.2.0-beta.1`.
5. `build.yml` validates the tag against `VERSION` (without `-dev`), builds the signed APK, generates the release notes and creates the published release **Wobblechair v0.2.0-beta.1** (with `--prerelease` for a suffix) containing `wobblechair-v0.2.0-beta.1.apk` and `wobblechair-v0.2.0-beta.1.apk.sha256`.
6. After the release succeeds, bump `VERSION` on `dev` to the next minor or patch with `-dev` so dev builds stay above the last release's versionCode: after `v0.1.0-beta.1` use `0.2.0-dev`, commit and push. Labels like `0.1.0-beta.2-dev` are invalid because only the exact pre-release label `dev` is accepted.

Never move, delete or force-push a release tag, and never overwrite a release or asset: the workflow fails if the release already exists. If a build or release fails, leave the tag and any partial release untouched, fix the problem on `dev` and release with a new version and tag (for example `v0.1.0-beta.2`). Manual `workflow_dispatch` runs only build the APK from `VERSION` and upload it as an artifact; they never create a release.

## Upstream hook map

All line numbers refer to the respective upstream files in `work/` after
`./scripts/apply.sh`; changed-line budgets are checked by
`./scripts/patch-stats.sh` against `patches/BUDGETS`.

### Gestures

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairLauncher.kt` | 311–314 | gesture controller replaces `VerticalSwipeTouchController` first |
| `WorkspaceTouchListener.java` | 103–105 | remembers ACTION_DOWNs on empty workspace |
| `WorkspaceTouchListener.java` | 264–266 | double-tap action comes from the gesture controller |
| `PreferenceManager2.kt` | 890–936 | eight `fg_*` settings, haptics, sensitivity |
| `OpenAppGestureHandler.kt` | 33–46 | launch app shortcuts (`LauncherApps.startShortcut`) |
| `GesturePreferences.kt` | 5–13 | settings page invokes the overlay |
| `PreferenceRoutes.kt` | 90–96 | route for the test surface |
| `PreferenceNavigation.kt` | 42, 208–212 | test surface in the navigation graph |
| `build.gradle` | 291–295, 310–316, 492–497, 522–525 | Robolectric test sources and dependencies, `upbox/unit-tests.gradle` |

Together 58 changed lines (budget 60). The gesture unit tests run with `./scripts/test.sh` (engine) and the Gradle command above (MotionEvent adapter). What only a device can check is in the [Emulator](#emulator) section.

### Swipe actions, webhooks and templates hooks

| File | Lines | Content |
| --- | --- | --- |
| `DirectionalGestureListener.kt` | 36–39 | shared swipe thresholds from `ItemSwipeDisambiguation` |
| `IconGestureListener.kt` | 34–36, 117–121, 166–172 | refresh cache and resolve per-item swipe-up from `upbox_` prefs |
| `CustomizeDialog.kt` | 206–208 | swipe-up row replaced by overlay picker preference |
| `BubbleTextView.java` | 931–936 | draws the optional swipe-up hint |
| `AndroidManifest.xml` | 63–65 | cleartext allowed for validated private-network webhooks |

Together 15 changed lines (budget 20).

### App drawer search bar hooks

| File | Lines | Content |
| --- | --- | --- |
| `AppDrawerPreferences.kt` | 55, 93 | switch calls the overlay |
| `ActivityAllAppsContainerView.java` | 833–836, 855–871, 876–883, 922–924, 1088–1108, 1423–1425, 1467–1472, 1497–1508, 1510–1514 | position, top header, pinned tabs, bottom-bar row visibility, list reset, padding, visibility, insets to siblings, search debug trace |
| `AllAppsSearchInput.kt` | 18, 34–35, 130–133, 202–205, 443, 543–614 | bottom margin, keyboard offset, pill surface, passed-through insets |
| `AllAppsRecyclerView.java` | 176 | first app row snaps flush when scrolling out |
| `FloatingHeaderView.java` | 64–110, 139–144, 165–170, 293–298, 327–330, 394–438, 456–458, 481–504 | scroll/idle header refresh, page/reset traces, effective pinned-tab state, hidden-tab row offsets, suggestion row and settled remembered offset |
| `SearchTransitionController.java` | 69–75 | keep the no-tab header hidden during search transitions (`0201-drawer-single-tab.patch`) |
| `WorkUtilityView.java` | 193–198 | button spacing above the bottom bar |

Together patch `0200-drawer-bottom-search.patch` has 67 changed lines and patch `0201-drawer-single-tab.patch` 4 changed lines (drawer range 71/80); the sheet patch `0401-sheet-keyboard.patch` adds 22 changed lines: `ComposeBottomSheet.kt` 11, `CustomizeDialog.kt` 3 and `AppDrawerFoldersPreference.kt` 2 in the popup range (27/30 with `0400`). Emulator screenshots with work profile: `out/screens/drawer-top-{personal,work}-{mid-scroll,end}.png` and `out/screens/sheet-rename-{top,bottom}-keyboard.png` (not committed).

### App drawer organization hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairApp.kt` | 77 | installs the `upbox_drawer_*` preferences listener |
| `LawnchairLauncher.kt` | 477 | refreshes the open drawer after settings changes |
| `CustomizeDialog.kt` | 203–205 | app tags section in the customize sheet |
| `AppDrawerPreferences.kt` | 94–100 | **Drawer organization** settings entry |
| `PreferenceRoutes.kt` | 200–205 | route for the settings screen |
| `PreferenceNavigation.kt` | 192–196 | registers the settings screen |
| `ActivityAllAppsContainerView.java` | 680, 769, 1297, 1525–1539, 1547–1549, 1934–1940 | page changes, tab binding, list updates, null-safe stock tab ids, effective tab bar visibility, work FAB padding |
| `WorkProfileManager.java` | 122–132 | defers work-button inflation until attached and keeps the button reachable in mixed/custom lists |
| `PersonalWorkSlidingTabStrip.java` | 77–83 | selects the active custom tab instead of the pager page index |

Together 19 changed lines (budget 20). Overlay hooks `UpboxDrawerOrgHooks.shouldShowTabs` and `buildTabStrip` use `DrawerTabs.shouldShowTabBar` to hide the strip (GONE, zero height) when zero or one tab is effective; the preference listener rebinds the open drawer immediately when a custom tab is added or the mixed list is turned off. Work-utility inflation is posted with an `isAttachedToWindow` guard from both `WorkProfileManager` and `UpboxDrawerOrgHooks`, so page-change and layout passes never add a child to the drawer container mid-dispatch.

### Extended search hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairLocalSearchAlgorithm.kt` | 63, 68, 202 | overlay providers, tag matches and overlay result targets |
| `DrawerSearchPreferences.kt` | 216 | search switches and Nextcloud account setup in the local search settings |
| `AndroidManifest.xml` | 29 | `READ_CALENDAR` permission, requested at runtime only when enabled |

Together 8 changed lines (budget 10). The Android-free model is in `upbox/src/app/upbox/search/model/` (settings, tag matching, units, ECB parser/cache, Nextcloud parsing); Android clients and Compose UI are in `upbox/src/app/upbox/search/`. Tests cover tag matching, unit and currency conversion, ECB XML parsing and daily caching/offline fallback, Nextcloud Login Flow v2/OCS fixture parsing and the switch defaults (`TagSearchTest`, `UnitConversionTest`, `EcbRatesTest`, `NextcloudSearchTest`, `SearchSettingsTest`).

### Popup menus hooks

| File | Lines | Content |
| --- | --- | --- |
| `ArrowPopup.java` | 330, 559 | fit/scroll before the arrow, first TalkBack focus |
| `PopupContainerWithArrow.java` | 144 | pass scroll gesture through to the scroll area |

Together 5 changed lines (range budget 30 with `0401`).

### Fallback icons hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairIconProvider.kt` | 164–175, 252 | fallback icons after an uncovered pack lookup; cache state fingerprint |
| `IconPackProvider.kt` | 30–32 | Pixelarticons pseudo-pack for the picker |
| `SelectIconPreference.kt` | 94 | Pixelarticons entry in the existing icon picker |
| `AdvancedIconPreferences.kt` | 68–71 | **Fallback icons** settings entry |
| `PreferenceRoutes.kt` | 150–157 | settings and preview routes |
| `PreferenceNavigation.kt` | 62–63, 140–145 | registers both screens |

Together 8 changed lines (budget 10).

### Folder and notification badge styling hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairApp.kt` | 77 | installs the style prefs listener |
| `LawnchairUtils.kt` | 220, 235 | folder icon/open folder color overrides for animations |
| `PreviewBackground.java` | 279, 295, 379 | icon background color, shape, border |
| `ClippedFolderIconLayoutRule.java` | 31, 94 | per-folder preview id and stack/first-app preview layout |
| `FolderIcon.java` | 240, 708, 711, 716-717, 734 | folder id for per-folder preview, badges, per-folder label visibility, badge overlay during folder open/close |
| `BubbleTextView.java` | 928, 947, 1202, 1218 | badges, dock/folder labels and the Stack disc behind the icons of a moving folder |
| `ShortcutAndWidgetContainer.java` | 218-219 | drawing order of the icons while a folder opens or closes |
| `PreviewItemManager.java` | 170, 210 | skip hidden stack/first-app preview items; subtle backdrop behind stacked preview icons |
| `Folder.java` | 345, 376, 853, 856, 988, 1017, 1134, 2052, 2063-2083, 2088-2090 | opened folder background/color/shape and text contrast, shape-aware padding, clip path and border; custom shape and animated border; animated badge overlay and handoff reveal; separate clip for the icons and the footer of a moving folder; touches and pressed icons of a closing folder |
| `FolderAnimationManager.java` | 246-248, 265, 351 | reveal clip morph into the configured opened shape and the icon motion of Stack and First app only for the non-spring folder animation |
| `FolderSpringAnimatorSet.kt` | 96, 361-365 | the same two hooks for the spring folder animation |
| `FolderPagedView.java` | 378 | opened-folder item text contrast |
| `ShapeDelegate.kt` | 297, 324, 351 | clip progress hooks for the animated border |
| `PathShapeDelegate.kt` | 201, 223, 250 | clip progress hooks for path-shaped custom folder shapes |
| `CustomizeDialog.kt` | 229–241 | **Icon settings** link in the app Customize sheet |
| `LawnchairShortcut.kt` | 87 | **Customize folder** in the app-drawer folder menu |
| `FolderLongPress.kt` | 55 | **Customize folder** entry in the folder menu |
| `FolderPreferences.kt` | 46–52 | Folder style link replaces duplicate folder shape/background rows |
| `IconShapePreference.kt` | 107–118 | General > Icon shape is app-icon-only (Folder tab hidden) |
| `DockPreferences.kt` | 89–94 | folder style settings link |
| `GeneralPreferences.kt` | 188, 191, 197–202 | badge style link; legacy count switch removed |
| `DeviceProfile.java` | 737–738 | unified badge content drives `DotRenderer` count mode |
| `PreferenceRoutes.kt` | 161–172 | routes for both style screens and icon settings |
| `PreferenceNavigation.kt` | 139–153 | registers both style screens and icon settings |

Together 133 changed lines (styling range budget 165): `0700-style-hooks.patch` 75,
`0710-folder-close-animation.patch` 21, `0711-folder-badge-animation.patch` 5 and
`0720-folder-shape-text.patch` 32.

Patch `0720-folder-shape-text.patch` is the opened-folder shape/text fix: it leads the reveal clip
path to every opened shape, keeps the rounded-square radius resolved from the theme, refreshes the
opened-folder style and applies opened-folder contrast text and item hooks. The overlay contains
the Android-free `FolderOpenGeometry` and `FolderOpenFitGeometry` plus `FolderOpenTextColor`
models, the `OpenFolderReveal` clip and the settings UI (`Opened folder text color`, Auto contrast
default or manual picker). `FolderOpenFitGeometry` computes the smallest enclosing circle or
minimum-area axis-aligned oval for the real `FolderOpenRect` content: occupied cells from every
page with their measured icon and label bounds, the folder name by its painted text width and the
page indicator by its measured bounds. It keeps an 8 to 12 dp target margin (10 dp nominal, 4 dp
minimum after spacing reduction), can move the shape centre off the content block centre, and
limits the shape to the absolute open-folder bounds from `DeviceProfile` (insets and stock edge
margin). It first reduces margin and footer gaps, then scales the app grid pages uniformly around
their bottom centre; the footer title and indicator stay unscaled so the title can be ellipsized
and the indicator remains usable. The title is laid out in a vertical footer centred horizontally
for elliptical shapes; for single-page folders it stays centred as in stock. `StyleHooks` applies
the computed paddings, page scale and footer layout and restores the captured stock paddings,
footer layout and unscaled pages for Square and Rounded square. The shape margins and horizontal
grid centring live in the folder content padding, while the folder left, top and right padding
keep their stock values (only the folder bottom extends the bounds). That way the stock
`FolderAnimationManager` and `FolderAnimationData` coordinates, the content scale pivot and the
closed preview icon offsets line up without extra hooks. For circle and oval folders the content
reveal clip follows the current background outline in content coordinates, including content
scale and scroll, with a small outward margin, so first-page icons and labels are not cut inside
the shape and other pages stay invisible while the folder animates. The first opening of a
multi-page ellipse keeps its already centred title at zero translation, and renaming updates the
fit, shape and footer from the text watcher while the folder stays open. The stored shape
dimensions are used by the clip path, border, background and `OpenFolderReveal`, while
`FolderVisibleOutlineTest` keeps testing the unchanged animation shapes.

**Open and close motion:** Grid keeps the stock icon animation. For Stack and First app only the
hooks `UpboxFolder.stockIcons` (spring animation) and `UpboxFolder.animateLegacy` (animation
without springs) hand the icons to the overlay instead:

- `FolderMotion` in `model/` is the Android-free part, with one subclass per style (`StackMotion`
  and `FirstAppMotion`). It computes delay, center, size, opacity and drawing order of every icon
  for one point in time. Icons that the closed preview hides wait behind a visible one. The longest
  wait between the first and the last icon is 80 ms for any number of icons, and closing runs the
  same way back.
- `UpboxFolderMotion` is the Android part. While a folder moves, its pre-draw listener reads the
  current cells and the folder outline and writes scale, translation, opacity and clip to the icon
  views. Right before a frame is drawn all animators have their values and an opening folder has
  its layout, so neither order nor timing matters. The duration comes from the stock springs: all
  preview styles take equally long and follow the folder speed setting.
- The closed preview is always made of icons from the first page. If the folder opens or closes on
  another page, even an empty one under a dragged icon, they fly out of or in from that side.
- `Folder.drawChild` clips the parts of a moving folder one by one. The footer gets the exact folder
  outline. The icons get the outline plus a small window for every visible preview icon as long as
  the folder is small, because the closed preview is not cut to its shape either. The border lies
  above the icons, as on the closed icon, and the folder background is a plain rectangle until the
  folder is open, so that only the outline shapes it.
- When the animation ends or is cancelled, all icon views return to the state of an open folder,
  because they are used again for the next folder.

**Outline while a folder moves:** `OpenFolderReveal` runs the stock reveal animation of the closed
shape (`ShapeDelegate.createRevealAnimator`) on a stand-in view and hands every path on to the
folder, so the outline is the stock one at every moment. The progress hooks in `ShapeDelegate.kt` and
`PathShapeDelegate.kt` tell the stand-in which progress a path belongs to. An open square is a stock
folder without corner radius. An open circle or oval is a stock square with the largest radius, fitted
into the bounds of the open folder. Circle and oval backgrounds remain rectangular drawables because
the clip alone supplies their ellipse; an oval drawable would otherwise be a second full-size clip
and cut the moving outline near the closed icon. `FolderVisibleOutlineTest` renders the real folder
for every open shape, three closed shapes, both directions, all progress steps and both screen edges.

**Clip and touches while a folder closes:** For all preview styles `OpenFolderReveal` keeps the clip,
and while closing also the lowered elevation, when the outline comes to rest. The spring that moves
the folder rests a little later, and without the clip the folder would flash up in full size.
`FolderOpenCloseAnimationListener` clears both when the whole animation has ended. Only the
animation without springs, where everything ends at once, clears the clip itself.

A closing folder still covers the area of the open one, but for the launcher it is already gone.
`Folder.dispatchTouchEvent` asks `UpboxFolderTouch`, and the pure `ClosingFolderTouch` decides:

- A tap on the visible part of the closing folder is ignored. It starts no app, presses no icon and
  opens no popup.
- A tap on the folder icon or beside the visible part goes to what lies below. The folder icon opens
  the folder again. `Folder.animateOpen` first ends every running close animation, because its late
  end would close the new folder or take the dimmed background away.
- When a folder starts to close, a finger that still rests on it loses its gesture and all icons are
  released. Icon views are used again for the next folder, and a pressed one would come back enlarged.

`UpboxFolderBadge` draws the folder notification badge (custom background, border and number) as a
scaled and faded overlay during folder open and close for all three styles. When that overlay ran,
the stock post-handoff dot scale reveal is skipped, so the last animated badge frame matches the
static FolderIcon badge.

The JVM tests `FolderMotionTest`, `FolderBadgeAnimationTest`, `FolderOpenGeometryTest`,
`FolderOpenFitTest`, `FolderOpenTextTest` and `StyleStoreTest` cover the motion for 1 to 40 icons
(covered hidden icons, exact preview and cell positions, stagger limit, drawing order, closing as
the mirror of opening), the touch rules of a closing folder (`ClosingFolderTouchTest`), the badge
reveal/fade curves, rounded-square radius stability across shape switches, reveal target geometry,
and opened-folder auto contrast plus manual override. `FolderOpenFitTest` covers circle and oval
fits for 1, 3, 5, 9, 12 and 16 apps, 3 and 4 columns, short and long folder names, narrow and wide
screens, font scale 1.0 and 1.5 and the spacing-before-scaling rule. The real-view
`FolderOpenFitViewTest` opens real folders with 3, 9 and 12 apps for circle and oval and checks
the fitted shape, icon and label bounds, the centred complete folder name and the page indicator.
`FolderOpenFitAnimationTest` drives real folders with 9 and 12 apps at the exact animation
progress values 0, 0.25, 0.5, 0.75 and 1: it checks stock folder padding, the closed preview icon
positions inside the revealed background, that the content reveal clips no first-page icon inside
the background, that another page is not visible, that the first multi-page opening keeps the
name centred and that an open folder accepts and fits a longer name while renaming.

### Automatic backups, settings file and privacy hooks

| File | Lines | Content |
| --- | --- | --- |
| `AndroidManifest.xml` | 30, 135–141 | `USE_BIOMETRIC` permission; non-exported vault activity |
| `LawnchairApp.kt` | 78 | installs automatic backup and privacy hooks |
| `AllAppsSearchInput.kt` | 342 | drawer search calls the privacy secret-keyword hook |
| `LawnchairAlphabeticalAppsList.kt` | 115 | filters hidden apps from drawer folders in privacy mode |
| `SearchUtils.kt` | 58 | privacy mode forces hidden apps out of search |
| `AppDrawerPreferences.kt` | 94 | privacy screen settings entry |
| `BackupAndRestorePreference.kt` | 36 | automatic backups and settings file entry |
| `HiddenAppsPreferences.kt` | 57–62 | locks the hidden apps screen in privacy mode |
| `PreferenceNavigation.kt` | 204–209 | routes for data/settings and privacy screens |
| `PreferenceRoutes.kt` | 213–220 | `UpboxData` and `UpboxPrivacy` routes |
| `PredictionRowView.java` | 200 | filters hidden apps from the recents/suggestions row |
| `QuickstepLauncher.java` | 615–617 | filters predicted containers (recents row, suggestions) |

Together 13 changed lines (budget 20). JVM tests (`AutoBackupPolicyTest`, `SettingsJsonTest`, `PrivacyPolicyTest`) cover change debounce/reset, content hashing, backup naming and retention (manual backups untouched), stable JSON export, round trip, diff, unknown-key warnings, validation errors and hidden-app filtering/secret entry rules.

### Widget permission dialog and install queue hooks

Without `BIND_APPWIDGET` (the normal APK, not the module) Android shows a dialog before it binds a widget. Upstream starts that dialog without the size options and never stores them afterwards, so the widget reports 0 x 0 until the workspace is loaded again. A widget that an app pinned while the home screen was not loaded waits in `ItemInstallQueue`, and the loader deleted its id as a ghost widget.

| File | Lines | Content |
| --- | --- | --- |
| `LauncherWidgetHolder.java` | 355, 365 | `startBindFlow` takes the size options and sends them to the dialog |
| `WidgetAddFlowHandler.java` | 60-61 | options for widgets from the picker, dragged from the pin sheet or restored from a backup |
| `AddItemActivity.java` | 377, 411 | options for a pinned widget, stored again before the app is told about it |
| `Launcher.java` | 846 | stores the size after the dialog and frees the id of a canceled pick |
| `DatabaseHelper.java` | 334 | the ghost widget cleanup keeps the widgets in the install queue |

The logic is in `UpboxWidgetHooks`. A vendor dialog may ignore `EXTRA_APPWIDGET_OPTIONS`, so the launcher compares the stored options after the dialog and writes them only when they differ, because every change wakes up the app of the widget. The spans come from the item, so a widget that was dropped smaller than its default gets the size of its cells. `QsbContainerView` starts its own dialog and already compares the options when it creates its view.

`addQueuedWidgets` reads `apps_to_install.xml`, the file of the queue. The queue writes it together with its list on the model thread, where the cleanup runs too. Once the queue is flushed the widget is in the database and the file is gone, so real ghosts are still removed. `WidgetBindTest` checks the dialog options and `WidgetQueueTest` the cleanup with the real queue, and both fail without the patch. `WidgetSizeAfterDialogTest` checks a dialog that ignored the options and canceled ones. [Widgets on the emulator](#widgets-on-the-emulator) describes the check with a real app.

Together 13 changed lines in `1210-widget-bind.patch`.

### Fonts hooks

| File | Lines | Content |
| --- | --- | --- |
| `FontCache.kt` | 33–35, 500–508, 520–524 | `GoogleFont.load` loads via Fontsource; preview family without GMS provider |
| `FontPreference.kt` | 29–36 | description of selected font uses Fontsource preview |
| `FontSelectionPreference.kt` | 224–230, 326–332 | picker preview with loading, error and missing states |

Together 66 changed lines (budget 70).

### Direct Boot hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairApp.kt` | 84–88 | defers baseline profile install (CE files dir) until unlock |
| `LawnchairProcessInitializer.kt` | 15–19 | defers bug reporter (CE cache dir) until unlock |
| `MainProcessInitializer.java` | 80–83 | defers FileLog directory setup (CE files dir) until unlock |
| `TouchInteractionService.java` | 945, 967, 979, 1044, 1354 | ignore SystemUI flags, assistant changes, gestures, configuration changes and `onDestroy` cleanup until `onUserUnlocked` has created the Overview objects |

Together 17 changed lines (budget 20). `LockedUserState` can already report an unlocked
user while its queued `onUserUnlocked` call has not run yet, so
`1502-direct-boot-unlock-race.patch` asks for the object itself instead of the user state.
The overlay files `StyleRepository.kt`,
`AutoBackupManager.kt` and `UpboxDrawerOrgHooks.java` defer their credential-
encrypted preference/DataStore/file initialization through the same
`LockedUserState.runOnUserUnlocked` mechanism. Details and the device test are
in [direct-boot.md](direct-boot.md).

### Recents screen hooks

**Root access is strictly required for the provider itself and there is no non-root path; the hooks below only expose the read-only status and locked controls inside the launcher.** The Android-free provider state machine lives in `upbox/src/app/upbox/recents/model/RecentsProviderState.kt` and `RecentsProviderEvaluator.kt`; `upbox/src/app/upbox/recents/RecentsStatusProbe.kt` reads the framework resource and permission without requiring root; `upbox/src/app/upbox/recents/ui/RecentsProviderUi.kt` holds all status card and locked notice composables.

| File | Lines | Content |
| --- | --- | --- |
| `PreferencesDashboard.kt` | 90, 203–213 | always show the Recents screen entry with a live Active / Not active subtitle |
| `QuickstepPreferences.kt` | 29–36, 56, 62, 73, 79, 83–87, 92–100, 106, 115, 118–123, 126, 130, 142, 149–150, 155, 162 | status handle, provider status card, inactive notice, disabled gating, long-press subtitles, background, info-bar, preview-blur and Layout & views controls, hidden phone taskbar section |
| `DeviceProfileOverrides.kt` | 133 | experimental phone taskbar option forced off |
| `DeviceProfile.java` | 403 | experimental phone taskbar disabled on phones regardless of stored `enable_taskbar_on_phone` |
| `QuickActionsPreferences.kt` | 32, 39, 49, 64, 75, 81 | `enabled` parameter passed to reorderable switches and drag handles |
| `ReorderablePreference.kt` | 49, 136 | `enabled` parameter and hidden Reset while disabled |
| `ReorderablePreferenceDefaults.kt` | 158–167 | disabled drag handle does not attach long-press dragging |
| `PreferencesDashboard.kt` | 110 | About subtitle uses the full `VERSION_DISPLAY_NAME` |
| `OverviewActionsView.java` | 228, 267, 284–301, 439–445 | per-button enablement hook, flag accessors and taskbar-aware bottom margin |
| `LawnchairOverviewActionsView.kt` | 43, 53, 76–87, 104, 108 | compact equal-width 4-button layout, Lock/Clear all decoupling, tip and long-press binding, info-bar attach, icon-strip lock badge refresh |
| `TaskOverlayFactoryImpl.kt` | 7, 29–35 | callbacks and lock bind before a thumbnail exists |
| `TaskCornerRadius.java` | 36–37 | task cards honor the custom corner radius preference |
| `RecentsView.java` | 726, 1246-1250, 1263-1264, 1364-1365, 1402, 2066, 2820-2824, 2947, 3091, 3225, 4444-4476, 4534, 4689-4692, 4770, 4878-4880, 5900-5901, 5972-5975, 6105, 6586-6587, 6896 | info bar, icon strip and alt overlay refresh/fade/visibility/layout/scroll hooks, cards in the chosen order with quick switch by recency, dismiss except focused for long-press Clear all, taskbar-aware geometry, settle flags, canceled deferred reset cancellation/guard, cleared-target live-tile recovery with snapshot reload and static screenshot fallback |
| `AbsSwipeUpHandler.java` | 478, 584, 794, 935-936, 1055, 1423, 2178, 2197, 2248 | cancel completion without snapshots, sorting the cards before they slide in, live swipe progress for the Recents background, home invisibility cleanup before launcher start and guarded handler visibility flags |
| `RecentsViewModel.kt` | 72–73 | reset running task ids and restore static screenshot mode on reset |
| `TaskThumbnailView.kt` | 133 | refresh preview blur frost cover after thumbnail state changes |
| `LiveTileView.kt` | 39 | suppress clear-punch drawing for marked preview-blur packages |
| `TaskView.kt` | 501–528, 763, 927, 936–940, 1087, 1353, 1404, 1906–1907, 1918–1919, 1928–1931, 2021–2028, 2060 | preview blur apply on bind and clear on recycle, clear stale scroll flag on settle, refresh overlay on thumbnail bind and card-header quick-actions long press, horizontal card style transforms, alpha channel and launch reset |
| `RecentsDismissUtils.kt` | 359, 362, 366–367, 408, 414, 471, 476, 483, plus earlier 452, 1308 | keep the focused task open during long-press Clear all and clear scrolling flag after dismissal settles |

Patches `1600`-`1690` form the recents range (183/185 changed lines). Patches `1700`-`1799` form the separate `recentsui` range for 0.3.0-dev Recents UI work (90/90 changed lines):

- `1600-recents-animation-start.patch` (8 lines) adds `Compatibility.kt` and `SystemUiProxy.kt` hooks using `RecentsAnimationStartCompat` for the compact Android 16 QPR / API 37 layout and the legacy 36.0 `onAnimationStart` parcel layout. Android 16.0 is detected by `RecentsAndroidVersionPolicy` through `SDK_INT_FULL == 3600000`, the `ro.build.version.sdk_full` property as fallback and the build fingerprint as last fallback, so Fairphone 6 on 36.1 and the AOSP 36.1 emulator keep the compact path. The AOSP 16.0 `startRecentsTransition` binder code is `FIRST_CALL_TRANSACTION + 5` (AIDL id 5) instead of the upstream `+ 4` value, so the legacy initial-release transaction reaches `SystemUI` instead of another framework method on the emulator.
- `1610-protolog-guard.patch` (3 lines) guards `ActiveGestureProtoLogProxy` and `QuickstepProtoLogGroup` when ProtoLog is unavailable.
- `1620-recents-recovery.patch` (17 lines) touches `AbsSwipeUpHandler.java`, `InputConsumerUtils.kt` and `TaskAnimationManager.java` to clear queued gesture callbacks, recover a visible home/overview after an aborted transition, notify cancellation and ignore stale start timeouts through `RecentsRecoveryPolicy`.
- `1630-recents-status.patch` (24 lines) adds the status page, provider status card, inactive notice, disabled customization controls and compact action preference reordering.
- `1640-recents-fixes.patch` (33 lines) adds per-button action gating with stale flag recovery, the compact four-button phone layout, phone taskbar clearance, chrome-aware task rect fitting through `RecentsChromeLayout.adjustTaskRect` called once at the end of `BaseContainerInterface.calculateTaskSize`, working task-card corner radius and the full About version subtitle. Adjusting the task rect at that single source of truth keeps the `RecentsView` layout, `TaskViewSimulator` live tile, swipe-up length, shelf tracking and resistance animation on the same rect while clearing the info bar, search bar, action bar and icon strip; the pure `RecentsChromeGeometry.adjustTaskRect` step is idempotent and leaves the upstream rect unchanged when all extras and taskbar clearance are off. The hook also passes the orientation handler: while the content is rotated for a landscape app, `RecentsRotatedChromePolicy` keeps the upstream rect without extras and otherwise fits the card between the info bar at the upper and the icon strip at the lower display edge.
- `1650-recents-background.patch` (3 lines) touches `QuickstepPreferences.kt`, `LawnchairScrimView.kt` and `BaseDepthControllerImpl.java` to expose the custom Recents background controls and apply the custom blur and image layer.
- `1660-recents-stability.patch` (37 lines) touches `PreferenceManager.kt` (live radius prefs without `recreate`), `LawnchairUtils.kt` (clamped window radius), `QuickstepPreferences.kt` (`0..150` slider and hidden taskbar section), `DeviceProfileOverrides.kt` and `DeviceProfile.java` (experimental phone taskbar disabled on phones), `ImageActionsApi.java`, `ImageActionUtils.java`, `TaskOverlayFactory.java` and `SystemUiProxy.kt` (preview/service/share failure feedback); the Task 47 home/drawer taskbar isolation hunks are reverted.
- `1670-recents-power-tools.patch` (41 lines) touches `QuickstepPreferences.kt` (four long-press subtitles and info-bar switch), `LawnchairOverviewActionsView.kt` (tip/long-press binding and info-bar attach), `TaskView.kt` (card-header long-press quick actions), `RecentsView.java` (info-bar refresh/fade hooks and dismiss-all-except-focused for long-press Clear all) and `RecentsDismissUtils.kt` (partial clear keeps the focused task in both local and global cleanup).
- `1680-recents-app-locks.patch` (8 lines) touches `LawnchairLockedStateController.kt`. Upstream loads the saved locks only when the application id contains `launcher`, which ours does not, so every restart forgot them. The locks are now loaded for every id, after the first unlock of a boot (`RecentsLockLoader`), into an own copy without damaged entries (`RecentsLockList`), because SharedPreferences may return a read-only set.
- `1685-recents-stay-on-kept-card.patch` (2 lines) touches `RecentsDismissUtils.kt`. After a long press on Clear all the row stays on the kept card. It used to jump to the last card, which can be a locked app.
- `1690-taskbar-icon-scale.patch` (2 lines) touches `TaskbarViewController.java`. `TaskbarManagerImpl` creates a taskbar window even when the taskbar is off, and its icons then have size 0. On a tablet-size display the icon alignment divided by that size and crashed. `TaskbarIconScale` replaces such a scale with 1.
- `1695-recents-app-pictures.patch` (2 lines) touches `RecentsDependencies.kt`. It creates `UpboxTasksRepository` instead of `TasksRepository`, see [Pictures of the Recents cards](#pictures-of-the-recents-cards).
- `1700-recents-bg-transition.patch` (8 lines, `recentsui` 1700-1799) touches `LawnchairScrimView.kt` (scrim color override so custom opacity including 0% applies from frame 1), `BaseDepthControllerImpl.java` (depth-aware custom blur hook and public blur reapply) and `AbsSwipeUpHandler.java` (live swipe-up progress, Home target cleanup and handler invalidation cleanup). The overlay `RecentsBackgroundHooks` receives state transition start/progress/end and live swipe updates, `RecentsBackgroundTransitionPolicy` resolves active state, target image alpha, scrim opacity override and blur override for `BACKGROUND_APP -> OVERVIEW`, `NORMAL -> OVERVIEW`, `OVERVIEW -> NORMAL`, `OVERVIEW -> BACKGROUND_APP` and inactive/All Apps states, and `RecentsBackgroundImage` caches the decoded WebP bitmap in memory keyed by file path, `lastModified` and size with eviction on image change or toggle off. The German `Custom background opacity` label is translated as **Eigene Hintergrunddeckkraft** in `overlay/upbox/res/values-de/strings.xml`, `overlay/upbox/res/values-de-rDE/strings.xml` and the build-type override `overlay/upbox/res-branding/values-de-rDE/strings.xml` (which wins over the upstream flavor resource at de-DE).
- `1710-recents-onehanded-gestures.patch` (15 lines, `recentsui` 1700-1799) touches `QuickstepPreferences.kt` (controls entry), `RecentsView.java` (window visibility, layout and Overview content-alpha hooks), `TaskView.kt` (One-handed and swipe-down vertical offsets in `applyTranslationY`) and `TaskViewLaunchTouchController.kt` / `TaskViewTouchControllerDeprecated.java` (downward card-drag delegate hooks). The overlay adds the self-contained `RecentsErgonomicsPrefs` store (`upbox_recents_one_handed_mode`, `upbox_recents_one_handed_offset_dp`, `upbox_recents_swipe_down_action`) and `RecentsErgonomicsPreferences` controls, `RecentsOneHanded` with clamped Overview card offsets and the `RecentsOneHandedSystem` `Settings.Secure` reader plus `ContentObserver` for `one_handed_mode_activated` / `one_handed_mode_enabled`, and `RecentsSwipeDownHooks` / `RecentsSwipeDownActions` for damped pull, threshold haptic, snap-back, lock toggling with action-button refresh and split-screen selection with fallback Toast. `RecentsOneHandedPolicy` resolves `OFF`/`AUTO`/`ALWAYS`, clamps 0 to 140 dp and keeps cards clear of the bottom action bar and safe bottom edge; `RecentsSwipeDownPolicy` classifies drags, checks the threshold, returns storage-keyed actions and computes damped pull. English and German strings live in the existing overlay string files; `PreferenceManager.kt` and `PreferenceManager2.kt` are untouched. JVM tests are `RecentsOneHandedPolicyTest` and `RecentsSwipeDownPolicyTest`.
- `1720-recents-icon-strip.patch` (8 lines, `recentsui` 1700-1799) touches `RecentsView.java` (strip attach, window visibility, Overview content-alpha fade, layout, task add/remove and page-switch focus hooks) and `LawnchairOverviewActionsView.kt` (refresh lock badges after lock action updates). The overlay adds `RecentsIconStripPolicy` (pure open-task mapping with focus and lock state, strip height and navigation-bar margins, action bar lift, safe card bottom, one-handed headroom, pill width and centering math), the `showIconStrip` preference (`upbox_recents_show_icon_strip`, default off) in `RecentsPowerPrefs` with the **App icon quick strip** switch in `UpboxRecentsPowerControls`, the `RecentsIconStrip` controller and the `RecentsIconStripView` RecyclerView pill with cached app icon loading, the order of the Standard cards in every layout from the RecentsView orientation handler and RTL state, focused pill/ring highlight, fully visible padlock mark, optional per app and per profile notification badges drawn with `NotificationBadgePainter` from the home badge style, single-tap snap or launch, long-press `App info` / `Force stop` popup, auto-centering and clean Overview fade. The controller keeps `OverviewActionsView` at its layout position instead of applying a view translation; the shared `RecentsChromeGeometry` reserves the strip height and gap below the task cards and action bar, and `RecentsChromeLayout.adjustTaskRect` runs once in `BaseContainerInterface.calculateTaskSize` so the layout task rect and the running app live tile stay aligned above the action bar and strip. The strip view is attached to the drag layer with `RecentsDragLayerLayout.create`, which builds a `BaseDragLayer.LayoutParams` when the parent is a `BaseDragLayer` (falling back to `InsettableFrameLayout.LayoutParams`) carrying `ignoreInsets = true` and `Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL`, because BaseDragLayer's layout-param copy path otherwise drops gravity; margins derive from the root insets with a bottom margin above `navBarInset`, so it anchors cleanly at the bottom instead of landing at y=0 over the status bar. The same helper keeps the search bar and info pill gravity intact. `RecentsOneHanded` clamps offsets against the fitted task bottom and the strip top, and `RecentsOneHandedPolicy` gained optional `bottomClearancePx` so One-handed offsets stay clear of both bottom bars. The strip is Recents-only: `DeviceProfile.isTaskbarPresent` stays false on phones and the home screen dock, QSB and App Drawer remain untouched. English and German strings live in the existing overlay string files; JVM tests are `RecentsIconStripPolicyTest`, `RecentsIconStripBadgePolicyTest` and `RecentsStripNotificationsTest`. `PreferenceManager.kt` and `PreferenceManager2.kt` are untouched.
- `1730-recents-modes-search-sort.patch` (23 lines, `recentsui` 1700-1799) touches `QuickstepPreferences.kt` (import and **Layout & views** group entry), `RecentsView.java` (alt overlay attach, visibility, Overview progress, layout and scroll hooks) and `TaskView.kt` (horizontal style scale, translation and alpha fields, identity reset, `UpboxStyle` alpha channel and launch reset hook). The overlay adds the Android-free `RecentsViewMode`, `RecentsSortOrder` and `RecentsViewConfig`, `RecentsCardTransformPolicy` (Carousel 3D tilt plus depth scale, Card fan angle, Compact stack overlap with no rotation, strict identity for Standard, clamped [-1, 1] offsets, smooth Overview-progress weighting of every transform component, density-scaled 12000x camera distance and balanced non-clipping angles/offsets), `RecentsOverlayActivationPolicy` (overlay only for the vertical stack and grid presentations of `RecentsSession`, which include the search results of the horizontal modes but never a sort order, with cross-fade alpha from progress 0.85 and stock-hide only at full settle), `RecentsStackLayoutPolicy` (portrait card aspect ratio, row overlap and focus-aware elevation/z-order math), `RecentsQueryPolicy` (case-insensitive label/package search and deterministic sorting by recency, name and lock state in both directions, with newest-first tie-breakers) and `RecentsGridLayoutPolicy` (clamped 2..4 columns, 2..4 rows, 70..100% card scale, per-card size and visible count). The Android bridge adds `RecentsViewPrefs` (`upbox_recents_view_mode`, `upbox_recents_mini_grid_columns`, `upbox_recents_mini_grid_rows`, `upbox_recents_mini_grid_card_scale_pct`, `upbox_recents_show_search_and_sort`, `upbox_recents_default_sort_order`), `RecentsHorizontalStyles` for progress-weighted scroll/layout transforms, cameraDistance setup before rotationY, `switchToScreenshot` on settle/scroll, and identity reset on Standard, launch and exit, `RecentsAltModeOverlay` with `RecentsAltModeViews` for the live vertical stack / miniature grid RecyclerView overlay (settled cross-fade, `switchToScreenshot`, unconditional stock restore on Standard/launch/exit, portrait stack layout, focus-aware elevation/z-order, robust thumbnail loading, icons, titles, custom corner radius, lock badges, tap launch, vertical scrolling that `RecentsAltModeHost` keeps away from the touch controllers of the hidden stock cards, horizontal swipe dismissal with locked feedback, long-press App info / Force stop, Clear all and Lock synchronization) and `RecentsLayoutPreferences` (`UpboxRecentsLayoutControls`). Selecting Standard immediately restores VISIBLE stock cards with identity transforms, clears hidden stock, hides the overlay and resets horizontal styles. The sort chip opens the sort menu (see `1770-recents-card-order.patch`) and never writes `setDefaultSortOrder`; clearing the query keeps the order, and leaving Overview resets search and order together. The search field sets `isFocusable` and `isFocusableInTouchMode`, requests focus, calls `parent?.requestDisallowInterceptTouchEvent(true)` on touch, and uses `RecentsSearchWindow`, a small `TYPE_APPLICATION_OVERLAY` window positioned by `RecentsChromeGeometry`. On Android 16 an Overview opened by swiping up from an app runs in the transiently launched Launcher activity, and WindowManager rejects transient-launch windows as IME targets, so the search bar lives in its own window that has no ActivityRecord. `RecentsSearchWindowPolicy` holds the pure flag save/restore state: activation clears `FLAG_NOT_FOCUSABLE` and `FLAG_ALT_FOCUSABLE_IM`, and the exact saved flags are restored on blur, exit, launch, Home and rotation. The IME is requested with `WindowInsetsController.show(WindowInsets.Type.ime())` and an `InputMethodManager.showSoftInput` fallback, while the sort and Grid chips stay in the same window and remain usable while typing. When the keyboard closes, `RecentsSearchWindow.onApplyWindowInsets` reports it and the field gives up its focus (Android 11 and newer), because a focused field without a keyboard would swallow the next Back. `RecentsInfoBar.visibleBounds` lets the compact search + sort bar sit below the optional memory pill with zero overlap; the Grid chip toggles miniature grid live and is filled while the grid is the chosen layout, and the horizontal modes use the overlay only for search results, as the miniature grid. English and German strings live in the overlay string files; `PreferenceManager.kt` and `PreferenceManager2.kt` are untouched. JVM tests are `RecentsCardTransformPolicyTest`, `RecentsOverlayActivationPolicyTest`, `RecentsQueryPolicyTest`, `RecentsGridLayoutPolicyTest` and `RecentsSearchWindowPolicyTest`.
- `1740-recents-preview-blur.patch` (3 lines, `recentsui` 1700-1799) touches `QuickstepPreferences.kt` (import and controls entry) and `TaskView.kt` (apply preview blur on bind and clear it on recycle). The overlay adds the Android-free `RecentsPreviewBlurPolicy` (master switch off always false, blank/null package safety, immutable add/remove/toggle helpers, normalized package sets, deterministic sorted package and resolved-label display order), the self-contained `RecentsPreviewBlurPrefs` store (`upbox_recents_blur_previews_enabled`, default false, and `upbox_recents_blurred_packages`, default empty) with listeners, the `RecentsPreviewBlur` renderer (`RenderEffect.createBlurEffect` on API 31+, neutral tinted scrim fallback on older APIs, thumbnail-only target with clear on recycle/toggle off, subtle crossed-eye indicator, safe preservation of existing foregrounds) and `RecentsPreviewBlurPreferences` controls (master switch, subtitle and compact marked-app list with resolved labels, remove buttons and `No apps marked yet` empty state). The card-header quick-actions popup gains **Blur preview** / **Unblur preview** when the master switch is on, `RecentsSwipeDownAction.BLUR_PREVIEW` adds **Blur or unblur preview** and auto-enables the master switch with a localized Toast when triggered while off, and `RecentsAltModeViews` / `RecentsAltModeOverlay` apply and refresh blur in the vertical stack and miniature grid overlay cards. English and German strings live in `overlay/upbox/res/values/strings.xml` and `overlay/upbox/res/values-de/strings.xml`; `PreferenceManager.kt` and `PreferenceManager2.kt` are untouched. JVM tests are `RecentsPreviewBlurPolicyTest`.
- `1750-recents-live-tile-recovery.patch` (14 lines, `recentsui` 1700-1799) touches `AbsSwipeUpHandler.java` (complete canceled recents animations without snapshots, clear stuck home invisibility before launcher start and keep the pending visibility flag only when a started launcher heads home), `RecentsView.java` (skip marking animation running without targets, recover static snapshots when Shell clears controller and targets, and force screenshot mode without a controller), `RecentsViewModel.kt` (reset running task ids and screenshot mode), `TaskThumbnailView.kt` and `LiveTileView.kt` (refresh preview-blur frost cover on state changes and suppress LiveTile clear-punching for marked packages). The overlay adds `RecentsLiveTileRecoveryPolicy` for the pure cancellation, target, screenshot and invisibility-flag rules; `RecentsPreviewBlur` now tracks marked containers, suppresses live-tile drawing, adds an opaque frosted overlay above the thumbnail whenever a live tile is visible or no snapshot bitmap is drawn, clearing cleanly on unmark, master switch off and recycle while keeping icons, titles, lock badges and the crossed-eye indicator sharp, and invalidates a live tile only when its suppression state changes so an active card redraws immediately without waiting for a scroll; `RecentsBackgroundLayer` now caches image key/availability through `RecentsBackgroundRenderCache` and only stats on attach, preference change or image version change, reads `prefs.snapshot()` once per render, passes config to `resolvePolicy(config)`, quantizes and deduplicates blur RenderEffect updates, skips redundant scrim color refreshes and Recents window blur assignments, and clears blur once when hidden. JVM tests are `RecentsLiveTileRecoveryPolicyTest`, `RecentsBackgroundRenderCacheTest` and the extended `RecentsPreviewBlurPolicyTest`.
- `1760-recents-deferred-reset-guard.patch` (12 lines, `recentsui` 1700-1799) touches `RecentsView.java` (cancel a pending deferred `onReset` when a new gesture starts or `showCurrentTask()` runs, hold `onReset()` back while a gesture is active and run it afterwards unless Recents is open by then, reload task and thumbnail data when live-tile recovery exits without a running-task snapshot, and use the pure exit-recovery decision for cleared targets). The overlay extends `RecentsLiveTileRecoveryPolicy` with deferred-reset guarding (`shouldApplyDeferredReset`, `shouldCancelDeferredReset`, `applyDeferredReset`, `deferredReset`), live-tile recovery exit and snapshot reload rules, and adds JVM coverage in `RecentsLiveTileRecoveryPolicyTest` for deferred-reset guarding and recovery state transitions, including a reset applied after a swipe to Home while a running task exists and a reset skipped during an active gesture. `RecentsBackgroundLayer` marks content behind Launcher on frame 1 of an app-to-Recents swipe so the live app SurfaceFlinger leash is never hidden behind an opaque Launcher surface, and `RecentsPreviewBlur` stores the blurred state for every container and re-applies or clears live-tile suppression and frost overlays on every `TaskThumbnailView` state change, so unmarked apps are never suppressed or covered after recycling; its frost overlay and indicator insertions are posted with an `isAttachedToWindow` guard so the `TaskThumbnailView` hook never mutates the thumbnail child list during `TaskView.onAttachedToWindow` or layout.
- `1770-recents-card-order.patch` (3 lines, `recentsui` 1700-1799) touches `RecentsView.java` (sort a new task list in `applyLoadPlan`, and keep the next app of a quick switch by recency in `getNextTaskView`) and `AbsSwipeUpHandler.java` (sort in `maybeUpdateRecentsAttachedState`, right before the neighbour cards slide in). `RecentsSession` holds one visit to Recents (layout, default order, picked order, query and phase) and derives how the apps are drawn and in which order; the layout never depends on the order and the order never on the layout. Its phases keep the cards in recency order while a swipe can still end as a quick switch, and keep `RECENT` for the whole visit in the horizontal layouts when the neighbour cards were visible before Recents was the target. `RecentsCardOrder` applies the order to the stock cards: `RecentsCardOrderPolicy` computes the positions and `UpboxRecentsViewHooks.arrangeCards` moves the children with `bringChildToFront`. No card is bound again, recycled or detached, so the live tile, dismissing, app locks and page snapping stay stock; Clear all, desktop tiles, tiles of other displays and the stub of another home app keep their place. Cards never move in a layout, attach or draw callback, which `ViewTreeMutationGuardTest` checks. Opening Recents from Home is sorted in a `StateManager.StateListener` before the first visible frame. `RecentsView` opens a new row without a running app at its first card, which is the oldest app in `OLDEST_FIRST`, so `RecentsCardOrder.onLayout` shows the newest one at the end of the same layout pass. `RecentsSortMenu` is a `PopupWindow` below the sort chip in the window of the search bar and only borrows its focus, and `RecentsAppLabels` caches the activity labels for searching and sorting and loads them in the background. Drawing the horizontal styles in the overlay instead was rejected: it would need its own live tile, dismiss, lock and focus handling. JVM tests are `RecentsSessionTest`, `RecentsSortOrderTest`, `RecentsCardOrderPolicyTest` and `RecentsQueryPolicyTest`, and `RecentsSortMenuTest` runs under Robolectric.
- `1780-recents-picture-wait.patch` (2 lines, `recentsui` 1700-1799) touches `RecentsViewModel.kt`. The end of a gesture hands its last pictures to the cards through `UpboxTasksRepository.showNow` and waits at most half a second for them. Upstream waits without a limit for a picture id that an empty picture never gets.

`PreferenceManager2.kt` remains untouched. The Android-free policy helpers live in `overlay/upbox/src/app/upbox/recents/model/` (`RecentsActionButtonPolicy`, `RecentsActionButtonLayoutPolicy`, `RecentsCornerRadiusPolicy`, `RecentsActionBarLayoutPolicy`, `RecentsBackgroundPolicy`, `RecentsBackgroundTransitionPolicy`, `RecentsBackgroundLifecycle`, `RecentsBackgroundRenderCache`, `RecentsActionFeedbackPolicy`, `RecentsInfoBarPolicy`, `RecentsLongPressPolicy`, `RecentsOneHandedPolicy`, `RecentsSwipeDownPolicy`, `RecentsIconStripPolicy`, `RecentsPreviewBlurPolicy`, `RecentsLiveTileRecoveryPolicy`, `RecentsErgonomicsConfig`, `RecentsViewConfig`, `RecentsCardTransformPolicy`, `RecentsOverlayActivationPolicy`, `RecentsStackLayoutPolicy`, `RecentsQueryPolicy`, `RecentsSession`, `RecentsCardOrderPolicy`, `RecentsGridLayoutPolicy`, `RecentsChromeGeometry`, `RecentsRotatedChromePolicy`, `RecentsAndroidVersionPolicy`, `RecentsAnimationStartParcel`, `RecentsRecoveryPolicy`, `UpboxProtoLogGuard`) and the Android bindings in `overlay/upbox/src/app/upbox/recents/` (`RecentsActionButtons`, `RecentsCornerRadius`, `RecentsActionBarLayout`, `RecentsChromeLayout`, `RecentsBackgroundPrefs`, `RecentsBackgroundHooks`, `RecentsBackgroundImage`, `RecentsBackgroundLayer`, `RecentsActionFeedback`, `RecentsAnimationStartCompat`, `RecentsPowerPrefs`, `RecentsErgonomicsPrefs`, `RecentsPreviewBlurPrefs`, `RecentsPreviewBlur`, `RecentsOneHanded`, `RecentsOneHandedSystem`, `RecentsSwipeDownHooks`, `RecentsSwipeDownActions`, `RecentsInfoBar`, `RecentsLongPressActions`, `RecentsCardQuickActions`, `RecentsIconStrip`, `RecentsIconStripView`, `RecentsViewPrefs`, `RecentsHorizontalStyles`, `RecentsAltModeOverlay`, `RecentsAltModeViews`, `RecentsCardOrder`, `RecentsSortMenu`, `RecentsAppLabels`) plus the Compose controls in `recents/ui/` (`RecentsBackgroundPreferences`, `RecentsPowerPreferences`, `RecentsErgonomicsPreferences`, `RecentsPreviewBlurPreferences`, `RecentsLayoutPreferences`, `RecentsProviderUi`). `RecentsBackgroundLayer.onViewDetachedFromWindow`, `RecentsInfoBar.unbind`, `RecentsIconStrip.unbind` and `RecentsAltModeOverlay.unbind` only cancel jobs, remove listeners and hide or clear their own views; none calls `removeView` on a parent during detach or rebind, avoiding the `dispatchDetachedFromWindow` NPE during Activity relaunch. Every overlay attach listener, including the horizontal-style, one-handed and background-hook bindings, posts binding with an `isAttachedToWindow` guard, and the parent-attachment helpers post DragLayer insertion until after the window-attached dispatch finishes, so adding the background image, icon strip, info pill, alternate-mode overlay or search bar never shifts Launcher's remaining children out of the attach loop, keeping the App Drawer view attached. `RecentsPreviewBlur` posts frost-overlay and indicator `addView` calls with the same guard, and `ViewTreeMutationGuardTest` enforces this invariant across all overlay callbacks. `RecentsPreviewBlur.setLiveTileSuppressed` invalidates the live tile only when its suppression state changes so an active card redraws immediately without waiting for a scroll, and `RecentsPreviewBlur.onThumbnailStateChanged` always re-derives suppression and frost-overlay visibility from the stored blurred state so unmarked apps stay visible across TaskView recycling. `RecentsBackgroundLayer.onSwipeUpProgress` marks content behind Launcher on frame 1 of an app-to-Recents swipe so the live app SurfaceFlinger leash is never hidden behind an opaque Launcher surface while custom background blur, scrim and image updates run. JVM tests cover button flag gating, symmetric button layout for 1 to 5 buttons, RAM and app-count formatting, clear-others filtering and tip gating, corner-radius mapping (0..150, 0 square), taskbar geometry, background blur/fallback/downsampling, background transition directions and 0% overrides, safe detach/reattach lifecycle, screenshot/share readiness, animation parcel layouts, recovery policy, live-tile cancel and empty-target recovery, handler invisibility flag guards, deferred-reset guarding, normal-swipe live-tile preservation and snapshot reload recovery transitions, One-handed mode resolution, clamping and clearance, icon strip task mapping with focus/lock state, strip/action-bar/one-handed clearance, pill width and centering and Overview fade, swipe-down drag classification, threshold, damped pull and storage-key fallback, preview blur master off/on resolution, per-app add/remove/toggle, live-tile suppression and frosted overlay rules, deterministic display order and blank/recycled-card safety, background image key refresh, blur quantization/deduplication, scrim and window blur deduplication, horizontal card transform identity and style transforms including Compact stack, query filtering and deterministic sort orders, and grid clamping, card sizes and visible count. `android.permission.FORCE_STOP_PACKAGES` is already declared in the launcher manifest and is auto-whitelisted by `tools/kernelsu/upbox_recents/build-module.sh` in its generated privapp-permissions XML. Emulator screenshots from the inactive, active, radius (0/75/150), phone-taskbar-disabled, Layout & views EN/DE, preview blur EN/DE and swipe-down dropdown checks are in ignored `out/screens/recents-*.png` and `out/screens/emu-*.png`.

### Pictures of the Recents cards

Android deletes the picture of an app while the app is on screen and takes a new one when the app leaves the screen. A request in between gets an empty answer. Upstream keeps that answer and draws nothing, so the card is a hole.

- **Second listener.** Android 16 QPR2 (API 36.1, flag `reduce_task_snapshot_memory_usage`) no longer calls `ITaskStackListener.onTaskSnapshotChanged`. It only tells listeners registered with `TaskSnapshotManager`. `RecentsSnapshotListener` registers there and passes everything on to the old listener in `TaskStackChangeListeners`, so both ways end in the same code. Older versions do not have the class and keep the old way. `overlay/hidden-api/src/main/java/android/window/TaskSnapshotListener.java` is a stub for compiling and never gets into the APK. Its methods are called by name, which is why `proguard-upbox.pro` keeps them.
- **Asking again.** `UpboxTasksRepository` wraps the upstream `TasksRepository`. An empty picture counts as none. While a card without a picture is visible it asks again after 150, 350, 700, 1500 and 3000 ms, and from the third request on the system may take a new picture. An empty answer never replaces a good picture. The one exception is an invalidated picture: Android deletes those of apps with sensitive content while the screen is shared, so they must go.
- **Plate.** Until there is a picture, `RecentsCardPlate` fills the card from its first drawn frame on with the background colour of the app, or of the theme, and shows the app icon on it a moment later. It never covers the live app.
- **Reset.** A quick swipe to Home resets the cards after the swipe. `UpboxRecentsViewHooks.holdReset` runs a reset that meets an active gesture later. It used to be dropped, and empty answers from the middle of the swipe stayed.

The timing and the rules are in `RecentsThumbnailPolicy` and `RecentsLiveTileRecoveryPolicy.deferredReset`. `RecentsPicturesTest` runs the repository with a source that is empty first and real later.

### Recents search overlay window permission

`RecentsSearchWindow` adds a `TYPE_APPLICATION_OVERLAY` window titled `UpboxRecentsSearch`. On the
`upbox-recents` AVD (Android 16, API 36, AOSP `default/x86_64`), `dumpsys package` reports:

- `android.permission.INTERNAL_SYSTEM_WINDOW`: `prot=signature|recents|module`, and
  `dumpsys package app.lawnchair.upbox` lists `android.permission.INTERNAL_SYSTEM_WINDOW: granted=true`
  under install permissions.
- `android.permission.SYSTEM_APPLICATION_OVERLAY`: `prot=signature|installer|recents|role`, and
  `dumpsys package app.lawnchair.upbox` lists `android.permission.SYSTEM_APPLICATION_OVERLAY: granted=true`
  under install permissions.
- `android.permission.SYSTEM_ALERT_WINDOW` is not requested and its app op stays `default`.

Android 16 `PhoneWindowManager.checkAddPermission` routes `TYPE_APPLICATION_OVERLAY` through the
system alert window path and accepts it when the caller holds `SYSTEM_APPLICATION_OVERLAY`;
otherwise it falls back to the `SYSTEM_ALERT_WINDOW` app op. `INTERNAL_SYSTEM_WINDOW` is required for
the other system window types and rounded-corner overlays, and both permissions are granted to the
`/system_ext` Recents priv-app. No `SYSTEM_ALERT_WINDOW` permission is added.
`scripts/device-check.sh` checks the granted state of both permissions.

If `WindowManager.addView` fails, `RecentsSearchWindow` logs one warning and falls back to the
previous in-overlay search field attached to the Recents drag layer. The pure decision
`RecentsSearchWindowPolicy.hostForAddResult` is covered by `RecentsSearchWindowPolicyTest`.

### Selectable Recents info bar and optional load metrics

The Recents info bar remains entirely in `overlay/upbox/src/app/upbox/recents/` with zero upstream patch lines. `RecentsInfoBarStyle` and the pure rules in `RecentsInfoBarPolicy` cover `MINIMAL` (the existing text pill and default), `ICONS_PILL` (tinted pixelarticons for RAM, apps and optional CPU/GPU plus a RAM pressure accent), `BAR_METER` (inline RAM usage bar with green, amber and red pressure thresholds in dark and light themes) and `DASHBOARD_MINI` (mini ring gauges for RAM, optional CPU and GPU plus an app count badge). `RecentsInfoBarView` is one custom-drawn view per host, so style changes never add or remove children; `RecentsInfoBar.unbind` and every rebind path still hide the view only and keep the `RecentsBackgroundLifecycleTest` source guard green. `RecentsInfoBar.updatePlacement` places the pill below the status-bar inset plus 8 dp from `RecentsChromeGeometry.infoBarTopPx`, so all four styles stay clear of the status bar and clock. `RecentsRotatedChromePolicy` (pure, tested by `RecentsRotatedChromePolicyTest`) covers Recents opened from a landscape app while Launcher itself stays in portrait: the launcher layout is then turned by 90 degrees on the display, but the search bar lives in a separate window in display coordinates. The policy hides the search bar while the content is rotated or while the launcher window and the display disagree about portrait and landscape, and it returns the bands for the other bars. `RecentsDragLayerLayout.placeBar` turns the info bar and the icon strip upright for the user and moves them to the upper and lower display edge. `RecentsView` passes the task size to the action bar only with new insets, so `RecentsChromeLayout` refreshes the bar once the content is upright again. `RecentsInfoBar.visibleBounds` returns the measured bounds for all four styles and `RecentsAltModeOverlay` uses the shared `RecentsChromeGeometry.chromeMetrics` (with measured info-bar height and search-bar height) so the search bar below the info bar and the overlay content area stay clear. `RecentsChromeLayout` applies the same geometry to the stock task rect through `BaseContainerInterface.calculateTaskSize` and refreshes the insets when the relevant Recents preferences change, while the alternate-mode overlay clips its host and RecyclerView so vertical stack and miniature grid cards cannot draw behind the action bar or icon strip. When the overlay hides the stock task cards (vertical stack, miniature grid, or an active search/sort query in a horizontal style), it switches the running task to a static snapshot and sets the remote target alpha to 0 through `TransformParams` plus `redrawLiveTile`, restoring alpha 1 when the stock cards return or before a launch, so the live app surface does not show through the overlay gaps.

`RecentsPowerPrefs` persists `upbox_recents_info_bar_style` (default `minimal`), `upbox_recents_show_cpu_load` (default off) and `upbox_recents_show_gpu_load` (default off) and exposes `setInfoBarStyle`, `setShowCpuLoad` and `setShowGpuLoad`; `UpboxRecentsPowerControls` shows the style selector and both CPU/GPU switches only while the info bar is enabled and disables them together with the other Recents controls when Recents is inactive. `RecentsLoadMetrics` samples on one daemon background executor at a 1500 ms interval only while Overview is visible, cancelling pending callbacks and interrupting in-flight reads on hide, detach or toggle off; it reads only the aggregate first line of `/proc/stat` and the `/sys/class/kgsl/kgsl-3d0/gpubusy` node, catching access errors and omitting unavailable metrics; a metric that was never readable stays hidden with no placeholder or reserved width, while a readable metric without a value yet or unreadable for about 10 s after a readable sample shows a neutral placeholder in the same width, without a shell. Pure JVM tests in `RecentsInfoBarPolicyTest` cover all four styles, RAM pressure tiers and colors, `/proc/stat` parsing and delta edge cases and kgsl `gpubusy` malformed or unreadable input.

## App icon

The launcher icon is Dennis's 54×54 pixel-art W (`art/icon/foreground.png`, palette `art/icon/wobblechair.gpl`, drawing guide `art/icon/guide-54.png`), converted into pixel-sharp Android VectorDrawables (1 px = 2 dp in the 108 dp adaptive canvas) in `overlay/upbox/res`: `upbox_ic_launcher_foreground`, `upbox_ic_launcher_monochrome`, colour `upbox_ic_launcher_background` and the adaptive icons `upbox_ic_launcher` / `upbox_ic_launcher_round` with background, foreground and monochrome layers. `scripts/icon/regenerate.sh` regenerates these resources from `art/icon/foreground.png` and fails on semi-transparency or safe-zone warnings; the generator scripts (`png2vd.py`, `preview.py`, `make_guide.py`) live in `scripts/icon/`, and the drawing guide/README is in [art/icon/README.md](../art/icon/README.md) (German original: [art/icon/README.de.md](../art/icon/README.de.md)).

The manifest points `android:icon` to `@mipmap/upbox_ic_launcher` and `android:roundIcon` to `@mipmap/upbox_ic_launcher_round`. `minSdk` is 26, so adaptive icons need no legacy PNG fallback; debug builds use the same manifest and resources and differ only by their `.debug` package suffix. Upstream Lawnchair icon files are kept untouched.

Patch `1400-branding` also covers brand identity and the About screen: settings and shortcut activities, the System icons pack placeholder, the market search result and gesture action icons use the Wobblechair icon; the upstream `About` composable is renamed to `LawnchairAbout` and its upstream support, community and donation link lists are no longer passed into `AboutUiState`, while the new independent About screen lives in `overlay/upbox/src/app/lawnchair/ui/preferences/about/UpboxAbout.kt`. Visible self-references are replaced by localized resource overrides in `overlay/upbox/res-branding` (added to the `debug` and `release` source sets in `build.gradle`), so upstream localized files and copyright headers stay untouched. The debug workspace hint in `FeatureFlagsPreference.kt` also says Wobblechair. Fork provenance notes, the `.lawnchairbackup` format, legacy `Lawnchair_Backup` manual backup names, upstream package and class names, copyright headers and `LICENSE.txt` remain unchanged. The unbuilt `nightly`/`go` source sets and the legacy root `AndroidManifest.xml` keep their upstream icon references.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `AndroidManifest-common.xml` | 77, 85-86, 92 | `icon`/`roundIcon` to the `upbox_` adaptive icon |
| `quickstep/AndroidManifest-launcher.xml` | 34, 41, 47 | `icon` to the `upbox_` adaptive icon |
| `quickstep/AndroidManifest.xml` | 59, 65, 71 | `icon` to the `upbox_` adaptive icon |
| `lawnchair/AndroidManifest.xml` | 90, 96, 100, 114, 117, 121 | settings and shortcut activity icons |
| `build.gradle` | 316-320 | `debug`/`release` source sets include `upbox/res-branding` |
| `About.kt` | 67 | upstream `About` renamed to `LawnchairAbout`; overlay `UpboxAbout.kt` provides `About` |
| `AboutViewModel.kt` | 47 | upstream support, community and donation link lists omitted from `AboutUiState` |
| `FeatureFlagsPreference.kt` | 83 | workspace backup hint says Wobblechair |
| `lawnchair/res/values/config.xml` | 158 | live information off by default so upstream announcements are not fetched |
| `PreferenceViewModel.kt` | 60, 86 | System icons pack placeholder uses `upbox_ic_launcher` |
| `SearchTargetFactory.kt` | 222 | market search result icon |
| `GestureHandlerConfig.kt` | 40 | default gesture handler icon |
| `GestureHandlerOption.kt` | 37 | Open app gesture option icon |

Together 39 changed lines (budget 40). The `managed_by_lawnchair` string reads `Managed by Wobblechair` / `Von Wobblechair verwaltet` in the Home screen text-color setting through the localized branding overrides. Other user-facing Lawnchair self-references use the same override set, while fork provenance notes, backup format names and upstream copyright and licence notices stay untouched.

## Patch stack

Rule: agents must STOP and report instead of raising a budget. Only Dennis raises budgets.
Rule: every added patch line is at most 160 characters; never squash logic into one line to fit a budget.

Patches form an ordered stack. The filename `patches/NNNN-topic.patch` is authoritative; they are applied lexicographically. One topic may have multiple patches (`0010-badge-drawable`, `0011-badge-...`). Each patch may change any upstream file, even if other patches already touched the same file.

| Numbers | Topic | Budget (changed lines) |
| --- | --- | --- |
| `0001`-`0009` | build | 25 |
| `0010`-`0099` | badge | 45 |
| `0100`-`0199` | gestures | 75 |
| `0200`-`0299` | drawer | 95 |
| `0300`-`0399` | fonts | 70 |
| `0400`-`0499` | popup | 30 |
| `0500`-`0599` | backup | 20 |
| `0600`-`0699` | nogoogle | 115 |
| `0700`-`0799` | styling | 165 |
| `0800`-`0899` | actions | 20 |
| `0900`-`0999` | drawerorg | 35 |
| `1000`-`1099` | search | 10 |
| `1100`-`1199` | fallbackicons | 25 |
| `1200`-`1299` | data | 35 |
| `1400`-`1499` | branding | 40 |
| `1500`-`1599` | directboot | 20 |
| `1600`-`1699` | recents | 185 |
| `1700`-`1799` | recentsui | 90 |
| `1900`-`1999` | testdev | 80 |

`patches/BUDGETS` contains these ranges. `mkpatch.sh` rejects names outside the ranges and empty diffs; `patch-stats.sh` checks the budgets.

**Marker rule:** every added line contains `upbox:`. Contiguous blocks may instead sit between block markers:

```java
// upbox: begin
... arbitrary code without individual markers ...
// upbox: end
```

In XML use `<!-- upbox: begin -->` and `<!-- upbox: end -->`. Removed lines need no marker. `mkpatch.sh` checks every generated patch and aborts on an unmarked line.

Patches in the `platform_frameworks_libs_systemui` submodule carry full paths in the diff (for example `platform_frameworks_libs_systemui/iconloaderlib/src/...`). `apply.sh` detects the submodule, applies the patch there with `-pN --3way` and creates a commit `upbox-patch: <file>` in the submodule; an empty marker commit is also created in the superproject so patch order stays visible in `work/`. The superproject gitlink is not changed. New files in the submodule live under the mirrored `overlay/` path and stay untracked like all overlay files.

### Classes that SystemUI sends by name

R8 may rename every class that nothing in the APK looks up by name. A few Parcelables arrive from SystemUI with their class name, for example `SplitBounds` with the Recents animation of a split screen pair, and Android then looks for exactly that name and a static `CREATOR` field. `overlay/upbox/proguard-upbox.pro` keeps these classes and nothing else; `overlay/upbox/build.gradle` adds it to the release build without a patch.

Two checks guard them. `ParcelableNamesGuardTest` searches the sources for classes of the shared Shell library that are read by name and compares them with the rules. `scripts/check-r8-names.py <apk>` has its own list and reads the class names from the finished APK; `scripts/build.sh` runs it on every release build and fails when a name or `CREATOR` is gone. A new class needs a line in both files.

### Creating a new topic

```bash
./scripts/apply.sh
# edit files in work/, set markers
./scripts/mkpatch.sh 0010-badge-drawable
./scripts/apply.sh                  # re-check the complete stack
```

If a patch needs to be inserted between existing patches, first apply only through its predecessor, for example `./scripts/apply.sh --upto 0009`, then `mkpatch.sh 0010-...`, then the full `apply.sh` again.

### Changing an older patch

```bash
./scripts/apply.sh --upto 0001
# edit work/
./scripts/mkpatch.sh 0001           # or unambiguous: mkpatch.sh 0001-...
./scripts/apply.sh                  # re-check all later patches
```

`mkpatch.sh` requires the patch to be the top commit in `work/` and rewrites it as a diff against the commit below; it amends the `work/` commit. If this changes the context of a later patch, that patch must be regenerated as above.

### Checking budgets

```bash
./scripts/patch-stats.sh
```

The script prints changed lines per patch and file, sums per `BUDGETS` range and outputs `PASS`/`FAIL`. Exit code is 1 as soon as a patch or a sum exceeds its budget.

## Resolving patch conflicts

If `update.sh` ends with `FAIL`:

1. `upstream.lock` stays unchanged; `work/` remains on the new commit. `work/.upbox-state` names the failed patch, for example `0099-selftest.patch`.
2. Resolve conflict markers in the affected files in `work/`. The marker rule also applies to the resolution: new lines need `upbox:` or must sit between `upbox: begin`/`upbox: end`.
3. `./scripts/update.sh --continue` checks that no conflict markers remain, regenerates the failed patch (same marker check as `mkpatch.sh`), re-applies the complete stack and writes `upstream.lock` only on a full PASS.
4. If the rerun aborts again, the new state remains in `work/` and `--continue` can be run again.
5. To discard, `./scripts/apply.sh` is enough: it resets `work/` to the old locked commit; patch files stay unchanged.

`mkpatch.sh` creates the patch as a diff from the commit below the target patch to the working tree, so changes staged by `git apply --3way` are included too.

## Emulator

Headless emulator (Android 16, API 36) for visual checks: screenshots of the home screen, the app drawer with Personal/Work tabs and launcher settings. Everything runs in user context (`~/.android`, `~/.android/avd`, SDK under `$ANDROID_SDK_ROOT`); no `sudo`, no system-wide installations.

### Requirements

- `/dev/kvm` must be readable and writable for the user (group `kvm`). One-time setup by the VM owner: `sudo usermod -aG kvm "$USER"`, then log in again. Check: `test -r /dev/kvm && test -w /dev/kvm && echo ok` and `emulator -accel-check` ("KVM … is installed and usable"). Without KVM the x86_64 image does not start.
- At least 6 GB available RAM (`MemAvailable` in `/proc/meminfo`, not the `free` column) and 15 GB free disk space.
- JDK 21 and Android SDK as described in [Requirements](#requirements), plus:

  ```bash
  export ANDROID_SDK_ROOT=${ANDROID_SDK_ROOT:-$HOME/opt/android-sdk}
  "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --install \
      emulator platform-tools "system-images;android-36;google_apis;x86_64"
  ```

### Image and AVD

By default `system-images;android-36;google_apis;x86_64` (Android 16, x86_64, without Google Play) is used. Play images are locked down (no `adb root`, no free profile management) and need more resources. For checks without Google services (for example behaviour on a de-Googled device with microG) there is also the AOSP `default` image without GMS:

```bash
"$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --install \
    "system-images;android-36;default;x86_64"
```

The AVDs `upbox-test` (Pixel 7 profile) and `upbox-nogms` (AOSP, same profile) are created by `emu.sh create-avd`; the script also writes the test settings:

```bash
./scripts/emu.sh create-avd upbox-test \
    "system-images;android-36;google_apis;x86_64"
UPBOX_AVD=upbox-nogms ./scripts/emu.sh create-avd upbox-nogms \
    "system-images;android-36;default;x86_64"
```

Without arguments `create-avd` uses `UPBOX_AVD` (default `upbox-test`) and `UPBOX_SYSTEM_IMAGE` (default `system-images;android-36;google_apis;x86_64`). An existing AVD is not overwritten.

| Property | Value |
| --- | --- |
| Resolution / density | 1080 × 2400, 420 dpi |
| RAM | 4 GB (`hw.ramSize=4096M`) |
| Cores | 2 (`hw.cpu.ncore=2`) |
| GPU | `swiftshader_indirect` (software rendering, headless) |
| Userdata | 6 GB (`disk.dataPartition.size=6G`) |
| Boot | cold boot, no snapshots |

Both AVDs can run in parallel when they use different ports:

```bash
UPBOX_AVD=upbox-nogms UPBOX_AVD_PORT=5556 ./scripts/emu.sh start
```

Three-button navigation is intentionally configured (`settings put secure navigation_mode 0` or `cmd overlay enable-exclusive --category com.android.internal.systemui.navbar.threebutton`): with gesture navigation SystemUI takes over the swipe from the bottom edge and converts it into a home gesture; the drawer is then not reliably reproducible via `adb input`.

For drawer checks with gesture navigation (especially the bottom search bar), the AVD can be switched:

```bash
adb shell cmd overlay enable-exclusive --category \
    com.android.internal.systemui.navbar.gestural
adb shell settings put secure navigation_mode 2
adb shell am start -a android.intent.action.ALL_APPS \
    -n app.lawnchair.upbox.debug/app.lawnchair.LawnchairLauncher
```

`dummyapps` creates the many entries needed for this: `./scripts/emu.sh dummyapps 100 --work 20`.

### Commands

`scripts/emu.sh` prints `PASS` or `FAIL` for every subcommand.

| Command | Effect |
| --- | --- |
| `create-avd [name] [image]` | Creates an AVD with a Pixel 7 profile and writes test settings (`hw.ramSize`, GPU, cold boot, data partition). Existing AVDs are not overwritten. |
| `start` | Starts `-no-window -no-audio -no-boot-anim -no-snapshot-save -no-metrics`, waits for `sys.boot_completed` (timeout 300 s, `UPBOX_BOOT_TIMEOUT`), reports boot time and waits until the home screen has focus. |
| `stop` | `adb emu kill`, waits for process exit, terminates leftovers of this AVD via TERM/KILL and removes AVD locks. |
| `install <apk>` | `adb install -r`, disables the image's Pixel Launcher, sets `cmd package set-home-activity` and checks the HOME role, presses HOME. |
| `workprofile [apk]` | Creates a managed profile if needed (`pm create-user --profileOf 0 --managed work`), starts it, installs a test APK (`adb install --user <id>`, default latest `out/*.apk`) and checks the drawer tabs. |
| `dummyapps <n> [--work <m>]` | Builds `n` minimal launcher APKs with own names/colors locally using `aapt2`/`d8`/`apksigner` (no network) into `out/dummyapps/` and installs them in user 0; with `--work <m>` additionally `m` more into the work profile. |
| `shot <name>` | `adb exec-out screencap -p` to `out/screens/<name>.png`, checks PNG signature. |
| `drawer` | Opens the app drawer (multi-step gesture, see limits) and checks the drawer via `uiautomator` resource ids (`apps_list_view`, `all_apps_tabs_view_pager`, `tab_personal`), so the check is locale independent. |
| `home` | Presses HOME. |
| `settings` | Opens `app.lawnchair.ui.preferences.PreferenceActivity`. |
| `status` | Emulator running yes/no, booted yes/no, launcher package and version, HOME component, user profiles. |

Variables: `UPBOX_AVD` (default `upbox-test`), `UPBOX_AVD_PORT` (default `5554`), `UPBOX_BOOT_TIMEOUT` (default `300`), `UPBOX_SYSTEM_IMAGE` (default `system-images;android-36;google_apis;x86_64`).

Typical flow:

```bash
./scripts/emu.sh start
./scripts/build.sh
./scripts/emu.sh install out/upbox-<shortsha>.apk
./scripts/emu.sh workprofile
./scripts/emu.sh drawer && ./scripts/emu.sh shot setup-drawer-tabs
./scripts/emu.sh home && ./scripts/emu.sh shot setup-home
./scripts/emu.sh settings && ./scripts/emu.sh shot setup-settings
./scripts/emu.sh stop
```

State (installed APK, work profile, HOME role) survives `stop`/`start` in userdata. `out/` is gitignored; emulator screenshots in `out/screens` are not committed, while the small regression goldens live in the committed `screenshots/` folder.

### RAM and disk usage

- Guest: 4 GB (AVD setting).
- Host: about 5.3 GB RSS for `qemu-system-x86_64-headless`, measured with `ps -o rss= -p $(pgrep -f '^[^ ]*qemu-system[^ ]* .*-avd upbox-test')`. `MemAvailable` dropped from 35.8 GB to 28.8 GB with the emulator running.
- Disk: system image 4.3 GB, emulator 0.9 GB, AVD userdata about 2 GB.
- Measured boot times (cold boot, KVM): first start 74 s, later starts 43–50 s; home screen appearing after `boot_completed` took between 0 and about 20 s.

### Known limits

- No real device sensors: accelerometer, gyroscope, light and GPS are emulated or return fixed values; the camera is disabled. Sensor and camera UI can only be checked in a limited way.
- Gestures via `adb shell input` are not real multi-touch events: speed, duration and number of move events differ; the launcher decides flings differently than with a real finger. `drawer` therefore drags in several steps (`input motionevent`) with a short hold phase and checks the result via `uiautomator` instead of waiting blindly.
- Pinch, two-finger gestures and multi-pointer drag cannot be reproduced reliably via `adb`; check such gestures manually at the end.
- No audio, no window, no snapshot: every `start` is a cold boot. Above the tab bar the drawer shows a row of recently used apps whose content varies with usage.
- In `google_apis` images the Pixel Launcher reclaims the HOME role after a cold boot; `install` therefore disables it in the test AVD.

### Widgets on the emulator

`scripts/pin_widget_check.py` checks widgets on a running emulator with adb root, for example a started `upbox-test` with the APK installed by `scripts/emu.sh install`. It builds and installs `org.upbox.dummy.widget` (`scripts/build-widget-dummy.sh`), an app with one resizable widget that shows its id, its size and its taps, and asks the launcher to pin it with `requestPinAppWidget`.

```bash
./scripts/pin_widget_check.py                       # all scenarios
./scripts/pin_widget_check.py dialog killed         # only these
```

The script takes the bind permission away with `appwidget revokebind --package app.lawnchair.upbox --user 0` to get the dialog and grants it to do without. It first measures the size without the dialog and then compares the ids and sizes in `/data/system/users/0/appwidgets.xml`, the launcher database and the text on the screen: pinned, from the picker and restored, after the dialog, at home and after a launcher restart, with the launcher killed once or twice, canceled, and resized. At the end it removes the test app and restores the permission. Screenshots go to `out/pin-widget/screens/`.

### Testing Recents on the emulator

Recents provider checks use their own AVD `upbox-recents` (AOSP image `system-images;android-36;default;x86_64`, adb root and writable system partitions). The stock `upbox-test`, `upbox-nogms` and `upbox-upgrade` AVDs are not changed. `scripts/emu-recents.sh` does not need KernelSU: it pushes the module contents to the writable emulator partitions and removes them again on reset.

```bash
./scripts/emu-recents.sh setup
./scripts/emu-recents.sh verify
./scripts/emu-recents-smoke.sh
./scripts/emu-recents.sh reset
UPBOX_AVD=upbox-recents ./scripts/emu.sh stop
```

- `setup` builds or reuses `out/upbox-recents-ksu-module.zip`, extracts it to `out/emu-recents/`, starts `upbox-recents` with `-writable-system`, pushes `Wobblechair.apk` to `/system_ext/priv-app/Wobblechair/`, the privapp-permissions and hidden-API XMLs to `/system_ext/etc/`, and `QuickSwitchOverlay.apk` to `/product/overlay/QuickSwitchOverlay/` (owner `0:0`, modes `0755`/`0644`, `restorecon`), enables gesture navigation, sets Wobblechair as HOME and reboots. After the last reboot it compiles the launcher with `pm compile -m speed -f`, as the module does on the phone, unless its dexopt status is `speed` already, and fails if it is not `speed` afterwards. A `/data/app` update shadow is removed with `pm uninstall-system-updates`. Bluetooth is disabled on this AVD because the AOSP image crashes its Bluetooth stack on boot and would otherwise pollute the crash log check.
- `verify` prints PASS/FAIL for `config_recentsComponentName`, `MANAGE_ACTIVITY_TASKS: granted=true`, `codePath` under `/system_ext`, Wobblechair as HOME and an empty `logcat -b crash` buffer since boot. It also lists every launcher crash that the DropBox of the AVD kept since the last `setup` began, older boots included, see [Launcher crashes while the emulator reboots](#launcher-crashes-while-the-emulator-reboots).
- `scripts/emu-recents-smoke.sh` checks gesture navigation and the active provider, opens Settings and swipes up to Overview ten times with `input swipe`, saving screenshots `overview-01.png` to `overview-10.png` in `out/emu-recents/`. It fails on a flat single-colour running-app card area or a launcher crash. Then it swipes to Home five times and checks that Overview reopens on the running-task page (`reopen-01.png` to `reopen-05.png`). It detects Home and Overview through `uiautomator` resource ids. Overview only counts once the action buttons (`action_screenshot`) are visible, because the panel is there in the middle of a swipe already. After every launcher restart the script waits until SystemUI has finished reconnecting. It retries one ignored Overview swipe while Settings is still in the foreground. Finally it rewrites the launcher SharedPreferences for each info bar style (minimal, icons pill, bar meter, mini dashboard), the search and sort bar, the icon strip, all chrome combined, every non-standard layout style and a final Standard reset, saving a real swipe capture and Home cycle for each scenario as `out/emu-recents/scenario-*.png`. It also launches the two dummy apps `org.upbox.dummy.p001` and `p002` with dark action bars, swipes up to Overview and waits for the transition to settle, then compares the running app live tile top edge, height and visible width with the neighbour task card using a 2 px tolerance for no extras, every info bar style, search, the icon strip and all chrome combined; screenshots are saved as `out/emu-recents/alignment-*.png` and `scripts/emu-recents-smoke.sh alignment` runs only that matrix. The full-screen checks (`scripts/emu-recents-smoke.sh fullscreen` runs only these) set a solid magenta home wallpaper through `scripts/build-wallpaper-dummy.sh` and a solid green square Recents image without scrim and blur. In portrait, landscape and seascape the first and last five pixel rows and columns must show the image, and Home must not show it. Each picture is taken once two screenshots in a row are the same, because a card that still fades in has other colours. With no extras, the icon strip and all extras, `scripts/recents_chrome_check.py` verifies that the bars stay on screen and clear of the cards and that the search bar is hidden while the content is rotated. These checks need the dummy apps `p001` to `p003` and reset the wallpaper of the AVD to the default at the end. `scripts/emu-recents-smoke.sh matrix` runs only the ten swipes, the five Home cycles and the configuration matrix. On the shared VM (load 20 to 24) `matrix` took 21 minutes, `alignment` 15, `fullscreen` 17, `others` 22, `split` 4, `tablet` 2 and `locks` 13, so run them one by one when the emulator slot is short. The full run ends with four checks that can also be run alone. `split` puts two dummy apps in split screen, swipes up from the pair five times and expects one card that opens both apps again. `others` presses **Clear all** for long in all six layouts, right after opening Recents and again after scrolling and sorting: only the app the action buttons work with and the locked app may stay open. `tablet` changes the running display to 1600x2560 at 240 dpi and back. `locks` locks and unlocks an app and expects the same state after a restart of the launcher and after a reboot of the emulator. `scripts/emu-recents-smoke.sh sort` is not part of the full run because it takes up to two hours. For all six layouts it opens the dummy apps `p001` to `p006`, locks `p006`, picks each of the three rows in the sort menu and reverses each of them in the open menu, so all six orders are checked. `scripts/recents_chrome_check.py order` compares every dump of all windows with the expected state: how the apps are drawn (stock cards, stack or grid), the chip, the order of the cards and of the icon strip, whose first app is at the right end in every layout, and the focused icon, whose card has to stand exactly in the middle. Then the check opens an app through its card, dismisses one with a swipe while the locked one must stay, searches and clears the query, and opens Recents with A to Z as default order, with a swipe and, after an app was opened anew, with the Recents key, and with Oldest first from an app and from Home. Using the Grid chip twice and turning the phone to both sides and back must leave every card in its order, place and size. In the stack, the grid and the search results it also drags the list up and down, which must scroll it and leave every app alone. Ten visits in a row per layout end with Home, Back or the running app and must each start in the default order, in `Standard` with the running app live. In half of them the finger rests before it lifts, and in the stack and the grid nothing of the running app's window may be left beside the cards. Screenshots are `out/emu-recents/sort-*.png`, and `SORT_LAYOUTS="standard carousel"` limits the layouts.
- `reset` removes the pushed files and reboots `upbox-recents` to the stock Recents provider.

#### Launcher crashes while the emulator reboots

`verify` reports the launcher crashes since the last `setup` began with time and cause. Two causes come from the test setup and are a `WARN`, every other crash is a `FAIL`:

- **SurfaceFlinger already stopped.** `adb reboot` goes straight to `init`, which ends SurfaceFlinger while system_server and the apps still run. A launcher that opens a window or registers its input consumer in these seconds crashes with `bad array lengths` or `InputChannel is not initialized`, on QPR2 with `IllegalStateException: DEAD_OBJECT`. `setup` reboots right after the boot, just when the launcher starts up. The log of 2 January 2027 on `upbox-recents`, shortened:

  ```text
  init: Received sys.powerctl='reboot,shell'
  init: Sending signal 15 to service 'surfaceflinger'
  system_server: SurfaceComposerClient::createSurface error Broken pipe
  system_server: JavaBinder: *** Uncaught remote exception! [...] Surface$OutOfResourcesException: DEAD_OBJECT
                   at [...] InputConsumerImpl.<init> / Session.addToDisplayAsUser
  launcher: FATAL EXCEPTION [...] InputChannel is not initialized. / bad array lengths
  ```

  Binder on Android 16.0 cannot send this exception, so the launcher reads an empty reply. Neither our code nor Lawnchair is the cause: SystemUI and system_server crash in the same way, and the launcher starts normally after the reboot. `verify` accepts this cause only if the crash lies between the start of the shutdown and the restart in the kernel log that the next boot put into the DropBox (`SYSTEM_LAST_KMSG`).
- **Missing APK.** `setup` replaces the APK while Android starts the launcher. That gives a `NullPointerException` in `ConfigurationController.updateLocaleListFromAppContext` and only counts for a process that lived during the push. `setup` notes these times in `/data/local/tmp/upbox-recents-setup` on the AVD.

Of 22 logged boots on that day (13 on `upbox-recents`, 9 on `upbox-qpr2`), the 16 that ran for three minutes had no launcher crash, except two provoked with `am crash`. Three of the other six, all ended early by a reboot, lost the launcher during the shutdown. `scripts/launcher_crashes.py` judges the entries and `scripts/test-launcher-crashes.py` tests it. If system_server dies in the same shutdown, no entry is written.

#### Android 16 QPR2

`upbox-recents` runs Android 16.0. Phones with QPR2 (API 36.1) announce new app pictures in another way, so Recents also needs a test there. The AVD `upbox-qpr2` uses the same scripts with two variables. The second one only matters when the AVD does not exist yet:

```bash
export UPBOX_RECENTS_AVD=upbox-qpr2
export UPBOX_RECENTS_IMAGE="system-images;android-36.1;google_apis;x86_64"
./scripts/emu-recents.sh setup
./scripts/emu-recents.sh verify
./scripts/ui-test.sh --recents
UPBOX_AVD=upbox-qpr2 UPBOX_AVD_PORT=5558 ./scripts/emu.sh stop
```

`adb shell "aflags list | grep reduce_task_snapshot_memory_usage"` must say `enabled`. Otherwise the AVD does not behave like the phone.

### Maestro UI tests

Maestro CLI 2.14.0 is installed for user `dennis` outside the repository under `~/.maestro` (`~/.maestro/bin/maestro`). It runs with the installed OpenJDK 21.0.12.1 (Temurin), which satisfies Maestro's Java 17 or newer requirement. CLI analytics and telemetry are disabled with Maestro's documented opt-out `MAESTRO_CLI_NO_ANALYTICS=1` (see `https://docs.maestro.dev/maestro-cli/environment-variables`): the variable is exported in `~/.bashrc` and `~/.zshrc` and set again by `scripts/ui-test.sh`, which also sets `MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true`. `~/.maestro/analytics.json` records `"enabled": false`.

```bash
./scripts/ui-test.sh                    # upbox-test, all stock flows
./scripts/ui-test.sh drawer_tabs        # one stock flow
./scripts/ui-test.sh --recents          # upbox-recents, all Recents flows
./scripts/ui-test.sh --recents recents_layouts
```

Without options the script boots `upbox-test` through `scripts/emu.sh`, installs `out/upbox-<upstream short sha>.apk` (or the newest `out/upbox-*.apk` when that file is absent) and runs the stock flows. With `--recents` it selects the same APK, rebuilds `out/upbox-recents-ksu-module.zip` when its embedded APK differs, runs `scripts/emu-recents.sh setup` and `verify`, and checks that `pm path app.lawnchair.upbox` points under `/system_ext/priv-app/Wobblechair/` (never `/data/app`). It prints `PASS` or `FAIL` for every flow, keeps going after a failure, exits nonzero if any flow failed and stops the emulator on exit, including failures. The script is not wired into `scripts/test.sh` because a full run takes several minutes.

Output goes to `out/maestro/`: per-flow JUnit XML in `junit-<flow>.xml`, Maestro logs in `logs/<flow>.log`, raw Maestro artifacts in `artifacts/<flow>/` and normalized screenshot copies in `screens/<flow>/`. The stock flows expect the prepared `upbox-test` state with dummy apps (`./scripts/emu.sh dummyapps 100 --work 20`, work profile and the existing home-screen folder for `folder_open_close`) and the English system language. The Recents flows use the dummy apps `org.upbox.dummy.p001` to `p003` on the dedicated `upbox-recents` AVD. `recents_icon_strip`, `recents_search_ime` and `recents_sort_menu` clear the launcher state at the start and enable their switches explicitly, so they do not depend on leftover preferences.

| Flow | What it exercises |
| --- | --- |
| `home_scroll` | Home screen horizontal swipes with workspace and hotseat assertions. |
| `drawer_open_scroll_search` | Drawer open gesture, list scroll to `Upbox Dummy 077` and search for `Upbox Dummy 042` with the search bar at the top and at the bottom, switching **Bottom search bar background** between Transparent and Pill. Screenshot checks require the top pill, no bottom pill in Transparent mode and a visible bottom pill above the keyboard in Pill mode. |
| `drawer_tabs` | Mixed personal/work list toggled on and off, tab bar visibility and a work app search. |
| `folder_open_close` | Folder long-press menu, preview styles Grid, Stack and First app only, opening and closing the folder for each style and restoring the global preview. |
| `settings_en_de` | App locale switch through the system App language picker, the main settings pages in English, the dashboard, General and App drawer pages in German and returning to System default English. |
| `badge_settings` | Notification badge content (Number), shape (Rounded square), border on/off and reset to stock. |
| `recents_swipe_up` | Ten app-to-Overview swipes from dummy apps, checking Overview visibility on each swipe. A screenshot check rejects a flat blank running-app card. |
| `recents_home_return` | Overview, swipe home, relaunch the app and reopen Overview on the running-task page, with a blank-card screenshot check. |
| `recents_layouts` | Carousel, Card fan, Compact stack, Vertical stack and Miniature grid on Overview, then Standard restores the stock cards. |
| `recents_icon_strip` | Enables the App icon quick strip with Vertical stack and the search bar enabled, checks from the UI hierarchy that its bounds sit in the lower half above the navigation bar and not at y=0, captures the fallback overview golden, restores Standard and reopens Overview so the icon strip hierarchy check runs in Standard. |
| `recents_search_ime` | Enables the search and sort bar, taps the search field, types a non-matching query to assert the empty result, filters to `Upbox Dummy 001`, picks A to Z in the sort menu, taps the Grid chip and requires the keyboard to be really shown (`mInputShown=true`). |
| `recents_sort_menu` | Opens the sort menu in Standard, checks its three rows and the marked one, reverses all three orders in the open menu, picks A to Z and Locked first with the stock cards staying in place, closes only the menu with Back and checks that Home ends the session, so the next swipe starts with Newest first. |

A flow that fails a UI assertion, a screenshot check or an emulator state check is reported as `FAIL` with its screenshot path; flows are not weakened to hide app bugs.

### Screenshot regression tests

Roborazzi 1.82.0 with Robolectric Native Graphics (SDK 36) renders Wobblechair's own screens without an emulator. The tests live in `overlay/upbox/screenshottestsrc/app/upbox/screenshot/` and run in the launcher debug unit test source set, wired by `overlay/upbox/screenshot-tests.gradle` and patch `1900-screenshot-tests.patch` in the `testdev` range `1900`-`1999`.

Covered Compose settings screens in light and dark, English and German:

- Recents settings (`QuickstepPreferences` with provider status, background, info bar and icon strip controls, one-handed and swipe-down controls, preview blur, Layout & views, quick actions and card corner radius)
- Notification badge style and work profile badge screens
- Folder style and drawer organization screens
- Wobblechair search settings (inside the search result types group)
- Font selection with a seeded Fontsource cache, so preview rows render real cached typefaces without network access
- About with a deterministic mocked view model (header, fork note, links, credits and legal entries; no GitHub contributor request)

Isolated views hosted by Robolectric: real `FolderIcon` previews for Grid, Stack and First app only; the notification badge renderer (`StyleHooks.drawNotificationBadge`); work profile badges (`UserBadgeDrawable` with `UpboxBadgeController`); `RecentsInfoBarView` in all four styles; and `RecentsIconStripView` with stubbed `TaskContainer` tasks. `FolderClosingTest` has no goldens: it opens and closes a real `Folder` in a bare drag layer and checks (with the launcher flags of the app, because the Android jar of Robolectric brings an old copy) for every preview style and opened shape that the painted area never grows while closing, that touches on the closing folder start and press nothing, and that the folder icon opens it again. `FolderOutlineTest` has none either: it compares the outline of a moving folder with the stock reveal animation for nine closed shapes, and checks its first and last frame and the other opened shapes. `FolderOpenFitViewTest` checks real opened folders with circle and oval for 3, 9 and 12 apps: the shape stays in the usable bounds and folder bounds, every visible icon and label as well as the complete centred name and visible page indicator lie inside the outline. `FolderOpenFitAnimationTest` steps real folder animations with 9 and 12 apps at exact progress values, covering the animation coordinates, content reveal clip, hidden later pages, first multi-page title centring and renaming while open. Launcher views that require a live workspace or Quickstep host are not faked: the full workspace folder open and close flow and the live Recents overview with the icon strip are compared against the existing Maestro flows `folder_open_close` and `recents_icon_strip` using `scripts/screenshots_diff.py`, a standard-library-only perceptual diff over a 64 by 142 RGB grid. The Maestro comparison runs when `out/maestro/screens` exists (for example after `scripts/ui-test.sh`); a clean clone without emulator output reports those checks as skipped and still passes verify.

Goldens are committed as small PNGs in `screenshots/roborazzi/` and `screenshots/maestro/`. Record and verify with:

```bash
./scripts/screenshots.sh record
./scripts/screenshots.sh verify
```

`record` runs the Roborazzi tests in record mode and refreshes the downscaled Maestro fallback goldens from `out/maestro/screens`. `verify` runs the tests in verify mode, writes Roborazzi `*_compare.png` and `*_actual.png` images plus Maestro diff images to `out/screenshots/` on mismatch and is part of `scripts/test.sh`.

Re-recording rule: change screenshot goldens only when the visual change is intended. Run `scripts/screenshots.sh record` for an intended UI change and list every changed image in the report. Never re-record goldens just to make a failing verify pass for an unintended change.

## CI

Both workflows run on `ubuntu-latest`. The repo is public, so it is free; times are wall clock per run.

### `build.yml`

- Trigger: **only** `workflow_dispatch` and tags `v*.*.*`, no build per push.
- JDK 21, Gradle cache, Android SDK 37.2, timeout 60 minutes, concurrency with `cancel-in-progress`; full history/tags are fetched for release notes.
- Signed with repo secrets. A manual run builds from `VERSION` (including a `-dev` suffix), uploads the APK as an artifact for 7 days and never creates a release. A tag run validates strict SemVer and the `VERSION` match (without `-dev`), then creates a published (non-draft, and `--prerelease` for pre-release tags) release **Wobblechair vX.Y.Z** with `wobblechair-vX.Y.Z.apk`, `wobblechair-vX.Y.Z.apk.sha256` and grouped release notes (including the pinned Lawnchair and Fugueti commits). It fails instead of overwriting an existing release or asset.
- Runtime: about 15–25 minutes full, much shorter with a warm cache.

### `upstream-sync.yml`

- Trigger: weekly (Monday 03:17 UTC) plus `workflow_dispatch`; runs only `scripts/update.sh`, no Gradle build.
- PASS and new SHA: branch `upstream/<shortsha>` with lock bump, commit as `upbox-org`, pull request against `dev`.
- FAIL: opens or updates an open issue "Upstream patch conflict" with the failed patches; the run turns red.
- Runtime: about 1–3 minutes, so about 4–12 minutes per month.
- Minimal permissions: `contents`, `pull-requests` and `issues` each `write`.

The default branch is `dev` because GitHub only runs `schedule` and the first `workflow_dispatch` for workflows on the default branch. `main` stays untouched.

## Secrets

| Secret | Content |
| --- | --- |
| `UPBOX_KEYSTORE_B64` | Base64 of the release JKS, e.g. `base64 -w0 ~/.config/upbox-launcher/upbox-release.jks` |
| `UPBOX_KEYSTORE_PASSWORD` | Keystore password |
| `UPBOX_KEY_ALIAS` | Key alias |
| `UPBOX_KEY_PASSWORD` | Key password |

Never print these values, write them to files in the repo, or commit them. The workflow only stores them temporarily under `$RUNNER_TEMP`.

## Keystore backup

**Important:** keep the JKS and the passwords separately and safely backed up (for example a password manager plus an offline backup). Android only accepts updates signed with the same key. Without a backup, losing the keystore means no further update of the installed app is possible, only uninstalling and reinstalling, with data loss. Keystore files and passwords must never enter the repository or a CI artifact.
