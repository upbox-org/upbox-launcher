# Wobblechair


A mostly vibe-coded Lawnchair fork. It works, mostly.

Most of the code is AI-generated; changes are reviewed and tested on a real device before release.

## Why Wobblechair?

Wobblechair is a personal, de-Googled Lawnchair 16-dev overlay and patch stack built for daily use on Android 16 (tested on iodeOS with microG). Upstream Lawnchair stays untouched, so new upstream commits remain easy to pin and test, while the launcher works without proprietary Google services and adds the features below.

**Added on top of Lawnchair 16-dev**

- **Work-profile badge:** configurable style with 1,000+ Pixelarticons, custom images, tinting and colors.
- **Gestures and actions:** 13 home-screen gestures plus app shortcuts, activities, intents and webhooks, including per-icon swipe-up actions.
- **App drawer:** optional bottom search bar with pinned tabs, app tags, custom tabs and a mixed personal/work list.
- **Folder and badge styling:** Nova-style folder shapes, colors, borders and previews, plus configurable notification badge content and shapes.
- **Search:** optional Nextcloud file search, offline unit conversion, ECB currency conversion and calendar results alongside app tags.
- **Fallback icons and fonts:** optional generated fallback icons for apps missing from an icon pack and Google-free Fontsource font downloads.
- **Privacy and data:** app privacy screen for hidden apps, automatic backups on change, JSON settings export/import and an optional bitweather Smartspace view.
- **Releases:** signed APK releases with deterministic versionCodes, compatible with Obtainium updates.

**Intentionally removed or disabled**

- The Google Play Services font provider is replaced by Fontsource, so font downloads do not depend on GMS.
- Google search defaults are replaced by Brave Search, and the feed/minus-one slot stays open to external feed bridges instead of relying on Google.
- Broken Google-only At a Glance modes are hidden when their Google app is missing, leaving no dead entries.
- Hardcoded Play Store web links are replaced by `market://` intents handled by any installed store (for example Aurora Store or F-Droid).

The goal is simple: a launcher that relies on nothing proprietary from Google, behaves the same on de-Googled devices, and keeps the patch surface small enough for routine upstream updates.

## Visual showcase

_Reserved for screenshots and short animated previews. Replace a slot with a Markdown image or GIF and a short caption when available._

| Home screen | App drawer | Folders and badges |
| :---: | :---: | :---: |
| Screenshot / preview slot | Screenshot / preview slot | Screenshot / preview slot |

| Gestures and search | Privacy and backups | Settings |
| :---: | :---: | :---: |
| Screenshot / preview slot | Screenshot / preview slot | Screenshot / preview slot |

Wobblechair is based on [Lawnchair](https://github.com/LawnchairLauncher/lawnchair), which in turn is based on Android's Launcher3. This repository (`upbox-launcher`) keeps Lawnchair upstream untouched and carries our changes as a new-file overlay plus small, marked hooks on a pinned commit. The package name, repo name and `upbox:` patch marker are kept for continuity.

German version (supplementary): [README.de.md](README.de.md).

Recents provider via QuickSwitch on Android 16 (research, setup, rollback and Overview map): [docs/quickswitch.md](docs/quickswitch.md).

## Concept

This repo does not contain launcher source code of its own. `upstream.lock` pins a commit from
[LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(branch `16-dev`). On top of it sit:

| Path | Content |
| --- | --- |
| `overlay/` | New files only: `upbox/src` (launcher code), `upbox/res` (resources), `upbox/tests` (JVM tests), `upbox/third_party` (origin and license of Pixelarticons) and the bridge `platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UpboxBadgeOverride.java` in the iconloaderlib submodule. |
| `patches/` | Ordered patch stack `NNNN-topic.patch`, applied in filename order. Every changed line carries `upbox:` or sits inside a marked block. `patches/BUDGETS` limits number ranges and changed-line budgets. A patch may touch files in the `platform_frameworks_libs_systemui` submodule; it is applied there with `git apply -pN --3way` and stored as its own commit. |
| `scripts/` | `apply.sh`, `update.sh`, `mkpatch.sh`, `patch-stats.sh`, `build.sh`, `test.sh`, `test-release-version.sh`, `emu.sh` and shared helpers. |
| `.github/workflows/` | Release build and weekly upstream check. |
| `VERSION` | Next version without leading `v` (strict SemVer); may end in `-dev` on `dev`; a release tag `v<VERSION>` requires no `-dev`. |
| `work/` | Throwaway checkout of the locked commit (gitignored). Never committed. |

New upstream commits are tested via `update.sh` and pinned only after a full PASS. Project rule: every feature must work on devices without Google services, including de-Googled ROMs and microG.

## No Google by default

Wobblechair works without Google services and removes dead ends:

- **Search:** the QSB and the drawer web search default to Brave Search (`https://search.brave.com/search?q=...`). Remote live-information defaults cannot switch a fresh install to Google; existing user choices are kept, and Google remains selectable.
- **Store links:** Play Store web URLs and intents are gone. Download actions use `market://details?id=<package>` and are handled by any installed store (for example Aurora Store or F-Droid). If no app handles `market://`, the action is hidden instead of opening a browser.
- **Google modes:** At a Glance modes (`Google`, `Google Search`), the hotseat `Google search bar` mode and Lens are hidden when their required Google app is not installed; no disabled dead entries remain.
- **Default workspace:** fresh installs use a neutral layout without a Google folder or Play Store items. Existing installations are unchanged.
- **Cleanup:** unused GMS font certificates (`res/values/font_certs.xml`) are removed. The global ASI search entry checks for `SearchUiManager` and catches compatibility failures so it cannot crash on ROMs where Lawnchair is the recents provider but Android System Intelligence is missing.
- **Remaining:** the Google feed / minus-one integration (G1 in `docs/google-dependency-audit.md`) is intentionally unchanged and open.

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

`test.sh` first runs `scripts/test-release-version.sh` (versionCode formula table, limits, ordering, invalid pre-release labels, tag matching and the `-dev` rule), then the JVM tests in `work/upbox/tests` (badge: defaults with empty preferences, roundtrip, reset, migration of old styles, unknown fallback, icon search, recently used icons, image downscaling, ARGB parsing; styling: stock defaults (dot only, circle, System closed shape and rounded-square opened shape), full roundtrip, transparent colors, reset, unknown enum fallback, independent closed/opened folder shape resolution, folder shape and Lawnchair color migration with reset precedence, migration for every combination of both old counter preferences and reset precedence, badge shape persistence and pill-width/corner geometry for 1, 2, 3 digits and 99+, per-folder hidden labels, border color persistence, per-folder preview style resolution, style change propagation and preview geometry; gestures: 35 state and recognition tests for all 13 gestures plus three group and language tests; actions: seven webhook validation tests, four template resolution tests and six swipe/tap/drag disambiguation tests; drawer: fifteen layout/tab/settled-row tests, eleven sheet IME/scroll and monotonic transition geometry tests, seven preference migration tests and one port guard; drawer organization: eight tag model tests, fifteen tab/filter/mixed-list tests and two backup round-trip tests; search: tag matching, unit parser and conversions for all dimensions, ECB XML parsing, daily rate caching and offline fallback, Nextcloud Login Flow v2 and OCS search parsing from a recorded fixture, and search switch defaults; fonts: ID mapping, URL selection from a Fontsource API response, cache hit/miss and rejection of corrupt TTF files; popup: eleven placement and scroll decision tests for screen heights, insets and item counts; fallback icons: Off defaults, settings round trip, pack palette extraction, pack shape detection, 24x24 nearest-neighbour pixelation, monogram initials and pixel font, and cache keys; no-Google: search default and remote fallback, Brave search URL encoding, `market://` URI resolution, hiding of store actions without a handler, and hiding of Google modes and Lens; data: automatic backup debounce, content hash, naming and retention with manual backups untouched, settings JSON stable export, round trip, diff, unknown-key warning, validation errors, and hidden-app privacy filtering/secret entry rules). The test build compiles only the Android-free files from `upbox/src/app/upbox/badge/model`, `upbox/src/app/upbox/style/model`, `upbox/src/app/upbox/gestures/engine`, `upbox/src/app/upbox/actions/model`, `upbox/src/app/upbox/drawer/model`, `upbox/src/app/upbox/search/model`, `upbox/src/app/upbox/fonts/model`, `upbox/src/app/upbox/popup/model`, `upbox/src/app/upbox/fallback/model`, `upbox/src/app/upbox/nogoogle/model`, `upbox/src/app/upbox/data/model`, `upbox/src/app/upbox/privacy/model`, `upbox/src/app/upbox/weather/model` and `upbox/src/app/upbox/drawer/DrawerGeometry.java`; an earlier `apply.sh` is required. The weather model tests cover provider snapshot parsing, integer `nativePx` text-size selection and the occupied-row migration planner.

The Robolectric test for `MotionEventAdapter` (four tests with real `MotionEvent` objects) runs in the app module because it needs Android classes:

```bash
cd work && ./gradlew testLawnWithQuickstepGithubDebugUnitTest --tests 'app.upbox.gestures.*'
```

## Releases and Obtainium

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

## Gestures

All home-screen gestures were ported from [Fugueti Launcher](https://github.com/fugueti/launcher) (`upstream-fugueti.lock` pins `c08f34d` "Fugueti 16.0.8", GPL-3.0-or-later). The code lives in the overlay under `upbox/src/app/upbox/gestures`; only the unavoidable call sites are patches. The gestures themselves contain no drawer/search ordering, no pull-to-search, no feed bridge, no Nova import and no backup changes. The optional search bar position is its own topic, see [App drawer search bar](#app-drawer-search-bar).

**13 gestures:** swipe up/down/left/right, double tap, double tap + swipe up/down, two-finger swipe up/down, pinch in, pinch out, rotate clockwise and counterclockwise.

Each gesture can: do nothing, open the app drawer, app search, search, assistant, notifications, quick settings, lock the screen, recents, an app, an **app shortcut**, an **activity** or an **intent** (URI, e.g. `https://example.com` or `intent:#Intent;action=android.settings.WIFI_SETTINGS;end`). The last three actions are new; Lawnchair left the shortcut target empty before.

**Settings:** long-press home screen > home screen settings > gestures. The page is grouped by one-finger, double-tap, two-finger and button gestures. Under **Options** are vibrate on gesture, gesture sensitivity (low/medium/high) and **Test gestures**, a test surface that only recognizes the movement and displays it.

**Keys:** the eight new gestures use Fugueti's keys `fg_swipe_left`, `fg_swipe_right`, `fg_double_tap_swipe_up`, `fg_double_tap_swipe_down`, `fg_pinch_in`, `fg_pinch_out`, `fg_rotate_cw`, `fg_rotate_ccw`; plus `fg_gesture_haptics` and `fg_gesture_sensitivity`. Swipe up/down, double tap and two-finger swipe up/down keep Lawnchair's existing keys. All values live in the DataStore of `PreferenceManager2` and are therefore included in Lawnchair backups.

### Upstream hooks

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

Together 169 changed lines (budget 450). The gesture unit tests run with `./scripts/test.sh` (engine) and the Gradle command above (MotionEvent adapter). What only a device can check is in the [Emulator](#emulator) section.

## Swipe actions, webhooks and templates

**Per-item swipe up:** long-press an app icon on the home screen or dock > **Customize** > **Gestures** > **Swipe up**. The row runs the same action picker as the home-screen gestures (app, shortcut, activity, intent, webhook, templates, work-profile toggle). The action is stored in the backed-up main launcher preferences under `upbox_item_swipe_up_<componentKey>`; an absent key falls back to Lawnchair's existing per-app swipe preference, and an explicit **Do nothing** overrides it. The optional small up-chevron hint is off by default and can be enabled under **Gestures > Options** (**Show swipe-up indicator**, key `upbox_swipe_hint_enabled`).

**Thresholds and disambiguation:** a swipe fires only above **100 px displacement and 100 px/s fling velocity** (`ItemSwipeDisambiguation`, shared with `DirectionalGestureListener`). A tap stays below those thresholds and still opens the app normally. A long press reaches the long-press timeout (500 ms) and starts drag & drop; the gesture detector suppresses the fling then, so reorder and drop still work. The home-screen swipe-up gesture is unchanged: `UpboxGestureTouchController` only backs off when the touched icon or folder has its own vertical swipe action; empty workspace and other icons still use the normal gesture.

**Folders:** **Customize folder** (or the folder long-press menu) has the per-folder switch **Tap opens first app, swipe up opens folder**. It toggles Lawnchair's existing cover-mode flag (`FolderInfo.FLAG_COVER_MODE`), default off: tapping launches the folder's first app, swiping up opens the folder, and long-press/drag still work.

**HTTP request (webhook):** URL, method GET/POST, optional body (sent for POST), timeout 1–60 s (default 10 s), and a **Test** button. HTTPS is required for every public address. Plain HTTP is accepted only for private network addresses (loopback, RFC1918, link-local, CGNAT, IPv6 ULA/link-local, `localhost`, `*.local`, `*.home.arpa`) and only after explicit opt-in; public HTTP stays rejected even with the checkbox. The action runs `HttpURLConnection` on `Dispatchers.IO` and shows a toast with the HTTP status on success or the failure reason (HTTP code, timeout, network error) on failure. The manifest allows cleartext traffic only because this action validates it (`0801-webhook-cleartext`).

**Templates:** the picker lists **Wi-Fi panel** (`android.settings.panel.action.WIFI`), **Bluetooth settings**, **Internet panel** (`android.settings.panel.action.INTERNET_CONNECTIVITY`), **Open a URL**, **Dial a number**, **Share text**, and **Home Assistant webhook** (`POST https://homeassistant.local:8123/api/webhook/your-webhook-id`, example JSON body). Choosing an intent template prefills the intent editor; the Home Assistant template prefills the webhook editor. App-specific intents (including **WG Tunnel**) were **skipped** because no verified public docs or manifest contract for them was found; only platform intents are shipped.

**Work profile:** **Pause/resume work profile** calls `UserManager.requestQuietModeEnabled` for the managed profile and shows a toast. The option appears in the picker only when a work profile exists; no gesture or icon uses it by default.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `DirectionalGestureListener.kt` | 36–39 | shared swipe thresholds from `ItemSwipeDisambiguation` |
| `IconGestureListener.kt` | 34–36, 117–121, 166–172 | refresh cache and resolve per-item swipe-up from `upbox_` prefs |
| `CustomizeDialog.kt` | 206–208 | swipe-up row replaced by overlay picker preference |
| `BubbleTextView.java` | 931–936 | draws the optional swipe-up hint |
| `AndroidManifest.xml` | 63–65 | cleartext allowed for validated private-network webhooks |

Together 35 changed lines (budget 120).

## App drawer search bar

The app drawer search bar can be shown at the bottom like in Fugueti: **App drawer settings > Search bar**. The switch sits next to "Show search bar". It is stored **not** in `PreferenceManager2` but in normal launcher preferences (`com.android.launcher3.prefs`, key `upbox_drawer_search_bar_at_bottom`, default `false`) and is therefore included in Lawnchair backups. Every change restarts the launcher. An existing value from the earlier file `upbox_drawer.xml` (`search_bar_at_bottom`) is migrated once on first access; the old file is deleted afterwards.

With "Search bar at bottom" the bar sits above the navigation bar and avoids the keyboard; even with the keyboard open it keeps its pill surface. With "Search bar at top" it sits at the top below the status bar inset. In both cases the Personal/Work tabs stay directly below the search bar at a fixed position regardless of scrolling, and the suggestion row collapses upward below them as in the original without overlapping an app row; with the search bar at the top, the first visible app row snaps flush below the tabs when scrolling out. The header state is recomputed from the list offset on every scroll callback, when scrolling becomes idle and when the list reaches offset 0, so the recents row returns to its rest position with full height and no clip even with "Remember scroll position" enabled; the pinned tabs do not move. When arriving from search and switching between Personal and Work, header resets also use the remembered list offset, and header setup restores the list to position 0 instead of passing a pixel offset to `scrollToPosition` as an adapter position; this keeps the recents row above the first grid row on every frame in both search-bar modes. The fast scroller ends above the bottom search bar. The "Pause work apps" button keeps its normal gap above the bottom bar even with the keyboard open.

IME insets are passed unchanged to sibling views, and Compose bottom sheets are capped between the status bar inset and the IME top with scrollable content (patch `0401-sheet-keyboard.patch`, 43 changed lines; popup budget together with `0400`: 49/60). The app customize sheet (label and new tag fields), the folder rename sheet and other sheets with text fields scroll the focused field fully above the IME and stay on screen on 1080×2400 and 1080×1920 displays. Its content padding uses the stable navigation-bar/cutout sides rather than the animated navigation-bar bottom inset, which Compose drops to 0 during IME animations and restores at the end; short sheets therefore keep a constant height and the sheet top/bottom move monotonically without overshoot when opening or closing the keyboard from the app drawer in both search-bar modes and from the home screen. Debug builds log the focused field bounds against the IME top (`UpboxSheet`), per-frame sheet/IME geometry (`UpboxSheetTrace`) and drawer header/recents/grid bounds (`UpboxDrawer`).

The calculation logic for header, tab transformation, settled row state, list padding, button spacing and sheet IME/scroll insets lives in `upbox/src/app/upbox/drawer/DrawerGeometry.java` and `upbox/src/app/upbox/drawer/model/SheetImeGeometry.kt` (pure JVM, fifteen + eleven tests); the Android binding in `DrawerLayoutHooks.java`, `SheetImeUi.kt`, `SheetImeProbe.kt` and `DrawerSearchBarPreferences.kt`. The preference migration is tested by `DrawerSearchBarStoreTest` (seven JVM tests). Pull-to-search, removing the drag handle, scrim opacity, status bar and list top gap were **not** ported. The `DrawerPortGuardTest` (part of `./scripts/test.sh`) allows only `isSearchBarAtBottom` and `drawerSearchBarAtBottom` from Fugueti's drawer and fails on `PullToSearch` or `NovaSettingsImporter`. Manual check:

```bash
! grep -RInE 'PullToSearch|NovaSettingsImporter' \
    work/upbox/src work/lawnchair/src/app/lawnchair/allapps \
    work/src/com/android/launcher3/allapps
```

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `AppDrawerPreferences.kt` | 55, 93 | switch calls the overlay |
| `ActivityAllAppsContainerView.java` | 833–834, 855–857, 878–885, 915, 1081–1099, 1415, 1459–1462, 1500–1512 | position, top header, pinned tabs, list reset, padding, visibility, insets to siblings, search debug trace |
| `AllAppsSearchInput.kt` | 18, 34–35, 130–133, 202–205, 443, 543–614 | bottom margin, keyboard offset, pill surface, passed-through insets |
| `AllAppsRecyclerView.java` | 176 | first app row snaps flush when scrolling out |
| `FloatingHeaderView.java` | 64–110, 139–144, 165–170, 293–330, 393–456, 477–502 | scroll/idle header refresh, page/reset traces, tab transformation, suggestion row and settled remembered offset |
| `WorkUtilityView.java` | 193–198 | button spacing above the bottom bar |

Together 248 changed lines (budget 250); the sheet patch `0401-sheet-keyboard.patch` adds `ComposeBottomSheet.kt` 27, `CustomizeDialog.kt` 10 and `AppDrawerFoldersPreference.kt` 6 changed lines in the popup range (49/60 with `0400`). Emulator screenshots with work profile: `out/screens/drawer-top-{personal,work}-{mid-scroll,end}.png` and `out/screens/sheet-rename-{top,bottom}-keyboard.png` (not committed).

## App drawer organization

**Existing Lawnchair features reused:** Lawnchair already provides app drawer folders (stored in its Room database), hidden apps, the Personal/Work tabs and the work-profile badge. This feature does not duplicate the folder database or hidden apps: tags and tabs are assignments independent of folders, hidden apps stay filtered out, and the existing tab strip, `AllAppsPagedView`, work-profile filter, work badge and `WorkUtilityView` are reused. The stock Personal/Work tabs remain unchanged when neither custom tabs nor the mixed list is enabled.

- **Tags:** long-press an app > **Customize** shows a **Tags** section with every existing tag as a toggle and a field to add a new tag. An app can have any number of tags. Keys are full `ComponentKey` strings (`component#userSerial`), so a work-profile copy of an app has separate tags from the personal copy. Tags work for both profiles.
- **Tag management:** **App drawer settings > Drawer organization** lists tags with their app count. Tapping a tag allows **Rename**, **Merge into another tag** and **Delete**; renaming, merging and deleting also update the tags referenced by custom tabs.
- **Custom tabs:** the same screen lists custom tabs with a visibility switch; tapping a tab edits its name, filter mode (**any selected tag**, **all selected tags** or **manual app list**) and tags or apps (the app picker lists both personal and work apps, with work apps labelled **(work)**). Tabs can be reordered with **Move up/Move down** and deleted. The **All** tab is always present whenever custom/mixed tabs are active and cannot be hidden.
- **Combination with Personal/Work:** without a work profile only **All** and enabled custom tabs appear. With a work profile and the mixed list off, the tabs are **All / Personal / Work / custom tabs**; custom tabs filter apps from both profiles and show the work badge on work apps. The **Work** tab keeps its stock behaviour and hides the profile badge.
- **Mixed list:** **Mixed personal and work list** (default off) replaces the separate Personal/Work tabs with one mixed **All** list (plus custom tabs if configured). Work apps keep their work badge, and the **Pause work apps** button is shown on mixed/custom lists as well. While paused, work apps are hidden from those lists and the button becomes **Unpause**, so it stays reachable without a separate Work tab.
- **Pinned tabs:** custom and mixed tabs use the same `PersonalWorkSlidingTabStrip` inside `FloatingHeaderView` and the existing pinned-tab geometry. They keep working in both search-bar positions, including the recents row, scrolling snap and bottom-search-bar pause button spacing.
- **Backup:** all settings live in the backed-up main launcher preferences (`com.android.launcher3.prefs`) under `upbox_drawer_tags` (tag catalog and app assignments JSON), `upbox_drawer_tabs` (tab definitions JSON) and `upbox_drawer_mixed_list` (boolean). Work-profile keys in tags and manual tab app lists are remapped during backup restore like `IconOverride` and `pref_appNameMap`; `PreferenceManager2.kt` is untouched. Missing keys mean stock behaviour.

The Android-free model is in `upbox/src/app/upbox/drawer/model/` (`DrawerTags.kt`, `DrawerTabs.kt`, `DrawerOrgStore.kt`); the Android binding is `UpboxDrawerOrgHooks.java` and the Compose UI is `DrawerOrgUi.kt`. Tests cover the tag model (assignments, work keys, rename/delete/merge, JSON), tab filtering (tags any/all, manual lists, profiles, work badges), mixed list tabs and the backup round trip through the preferences XML (`DrawerTagsTest`, `DrawerTabsTest`, `DrawerBackupRoundTripTest`).

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairApp.kt` | 77 | installs the `upbox_drawer_*` preferences listener |
| `LawnchairLauncher.kt` | 477 | refreshes the open drawer after settings changes |
| `CustomizeDialog.kt` | 203–205 | app tags section in the customize sheet |
| `AppDrawerPreferences.kt` | 94–100 | **Drawer organization** settings entry |
| `PreferenceRoutes.kt` | 200–205 | route for the settings screen |
| `PreferenceNavigation.kt` | 192–196 | registers the settings screen |
| `ActivityAllAppsContainerView.java` | 680, 769, 1290, 1517–1531, 1539–1543, 1929–1935 | page changes, tab binding, list updates, null-safe stock tab ids, tab bar visibility, work FAB padding |
| `WorkProfileManager.java` | 122–132 | defers work-button inflation until attached and keeps the button reachable in mixed/custom lists |
| `PersonalWorkSlidingTabStrip.java` | 77–83 | selects the active custom tab instead of the pager page index |

Together 71 changed lines (budget 200).

## Extended search

Additional result types extend Lawnchair's on-device global search (`Search algorithm > Global search (on-device)`, the default). Each has its own switch under **App drawer settings > Search bar > Show search result types**. All new settings live in the backed-up main launcher preferences (`com.android.launcher3.prefs`) under `upbox_search_*` keys; `PreferenceManager2.kt` is untouched. All four switches default to off so a fresh install keeps stock search behaviour: `upbox_search_app_tags`, `upbox_search_nextcloud`, `upbox_search_conversions` and `upbox_search_calendar`; missing keys mean off.

- **App tags:** a query also matches the app tags assigned in [App drawer organization](#app-drawer-organization), including work-profile keys (`component#userSerial`). Any tag containing the query or starting with the query words matches; apps already found by name are not duplicated. Up to five extra tag matches are appended to the app results.
- **Nextcloud files:** enable **Nextcloud files**, enter the URL of a self-hosted Nextcloud server and choose **Connect with Nextcloud**. Account setup uses Login Flow v2: the app opens the login page in the browser and polls the token endpoint until the server returns a dedicated app password. The user password is never requested, seen or stored. The app password and account data are stored encrypted with an Android Keystore AES-256-GCM key in the separate private preferences file `upbox_search_nextcloud_credentials`; that file is not part of the backed-up main preferences, not included in Android's `backupscheme.xml`, and not included in Lawnchair `.lawnchairbackup` archives or any JSON export. Search queries the server's OCS unified search files provider (`/ocs/v2.php/search/providers/files/search?term=…&from=0&limit=5&format=json`) with Basic auth and `OCS-APIRequest: true`. Queries are debounced by 350 ms, connection/read timeouts are 5 s/8 s, and the whole lookup is limited to 10 s; changing or clearing the query cancels the pending request. No request is made while the switch is off or while no account is connected. Up to five results are shown; opening one uses the Nextcloud Android app (`com.nextcloud.client` or `com.owncloud.android`) when it handles the link, otherwise the browser.
- **Units and currency:** offline unit conversion supports length, mass, volume, temperature, speed, area and data size (`5 mi in km`, `100 c in f`, `1 GB in MB`, also aliases and commas). Currency conversion uses the ECB euro reference rates (`20 USD in EUR`); the result subtitle shows the ECB rate date. Rates are fetched at most once per UTC day, cached in `filesDir/upbox_search/ecb_rates.json`, and a failed fetch falls back to the last cached rates, so offline conversion keeps working; the fetch attempt itself is also limited to once per day.
- **Calendar events:** enabling the switch requests `READ_CALENDAR` only at that moment. Queries match event title, description and location through `CalendarContract.Events` and show up to five events with date/time (and location) under **Calendar events**; opening one hands the event URI to an installed calendar app.

**Hosts contacted by expanded search:** the user's own Nextcloud server (only while the Nextcloud switch is on, an account is connected and a search query is pending) and `www.ecb.europa.eu` (only for a currency query with conversions enabled, at most once per UTC day). No Google service is involved.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairLocalSearchAlgorithm.kt` | 63, 68, 202 | overlay providers, tag matches and overlay result targets |
| `DrawerSearchPreferences.kt` | 216 | search switches and Nextcloud account setup in the local search settings |
| `AndroidManifest.xml` | 29 | `READ_CALENDAR` permission, requested at runtime only when enabled |

Together 8 changed lines (budget 150). The Android-free model is in `upbox/src/app/upbox/search/model/` (settings, tag matching, units, ECB parser/cache, Nextcloud parsing); Android clients and Compose UI are in `upbox/src/app/upbox/search/`. Tests cover tag matching, unit and currency conversion, ECB XML parsing and daily caching/offline fallback, Nextcloud Login Flow v2/OCS fixture parsing and the switch defaults (`TagSearchTest`, `UnitConversionTest`, `EcbRatesTest`, `NextcloudSearchTest`, `SearchSettingsTest`).

## Popup menus

Long-press menus on empty home screen and on app icons always remain fully usable. Placement keeps the popup inside the drag layer minus status and navigation bar insets: preferably above, otherwise below the target, otherwise centered in the usable area (without arrow). If the menu is still taller than the available height, the entries go into a scroll area with an always-visible scrollbar, fade edges at the clipped sides and a last entry that is only partly visible. Menus that fit stay unchanged and do not scroll. Stock open/close animations are preserved, accessibility order starts at the first entry, and TalkBack gets the scroll area's scroll actions.

The decision logic lives in `upbox/src/app/upbox/popup/model/PopupFit.java` (eleven JVM tests), the scroll area in `PopupScrollView.java` and the Android binding in `UpboxPopupHooks.java`. Upstream changes are only the call hooks in `ArrowPopup.java` and `PopupContainerWithArrow.java`.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `ArrowPopup.java` | 330, 559 | fit/scroll before the arrow, first TalkBack focus |
| `PopupContainerWithArrow.java` | 144 | pass scroll gesture through to the scroll area |

Together 6 changed lines (budget 60).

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

- **Off** — stock icons, the default.
- **Tinted** — the app's monochrome layer (`AdaptiveIconDrawable.getMonochrome()`, Android 13+) is rendered tinted on a background matching the pack. If an app has no monochrome layer, a monogram of the first letter(s) is used instead.
- **Tinted + pixelated** — the same output downsampled to a 24×24 grid with nearest-neighbour scaling; monogram initials use the bundled Pixelarticons letter glyphs as the pixel font variant.
- **Monogram** — first letter(s) of the app label in the same colours, always as a normal sans-serif monogram.

The pack analysis samples up to 16 pack icons and extracts the dominant opaque palette colours (frequency buckets, near-colour merging) plus the typical background style (transparent glyphs, or circle/rounded square/square with the typical background colour). By default the first palette colour is used; the colour dialog offers the extracted palette colours and a custom ARGB hex field. Settings live in the backed-up main launcher preferences under `upbox_fallback_mode` and `upbox_fallback_color`; `PreferenceManager2.kt` is untouched. Changing a setting clears the icon memory cache and reloads the active model.

**Preview:** **Preview uncovered apps** lists every app across personal and work profiles that has no override and no entry in the active pack, showing the original and generated icon side by side (checkerboard behind transparent icons).

**Cache:** generated PNGs live in `cacheDir/upbox_fallback_icons/<settings hash>/<app hash>.png`; the key includes pack package, pack version/last-update timestamp, mode, resolved colour, detected style, component/user, label and app version. Old setting directories are removed, and the fallback fingerprint is appended to `getStateForApp` so the persistent icon cache refreshes when the pack or setting changes.

**Per-app override:** the existing icon picker (long-press app > Customize > icon) still stores a normal `IconOverride`, which takes precedence over generated fallback icons. It now also offers **Pixelarticons** (`app.upbox.pixelarticons`), backed by the bundled 1036 vectors, alongside installed icon packs and System icons.

The Android-free model lives in `upbox/src/app/upbox/fallback/model/` (`FallbackConfig.kt`, `FallbackPalette.kt`, `FallbackCacheKeys.kt`); the Android bindings, renderer, cache and settings/preview UI live in `upbox/src/app/upbox/fallback/` and `UpboxPixelArtIconPack.kt` in the icon picker package. `FallbackModelTest` covers palette extraction, pack style detection, 24×24 nearest-neighbour pixelation, monogram fallback, Off == stock defaults and cache keys.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairIconProvider.kt` | 164–175, 252 | fallback icons after an uncovered pack lookup; cache state fingerprint |
| `IconPackProvider.kt` | 30–32 | Pixelarticons pseudo-pack for the picker |
| `SelectIconPreference.kt` | 94 | Pixelarticons entry in the existing icon picker |
| `AdvancedIconPreferences.kt` | 68–71 | **Fallback icons** settings entry |
| `PreferenceRoutes.kt` | 150–157 | settings and preview routes |
| `PreferenceNavigation.kt` | 62–63, 140–145 | registers both screens |

Together 39 changed lines (budget 80).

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
  immediately. The stack preview uses larger fanned icons with a clear diagonal offset and a subtle
  circular backdrop behind each icon so transparent icon packs stay recognizable. Labels name the
  target (home screen, dock, app drawer, folder icon, opened folder) and switches show their
  current on/off state as summary. The Folders screen no longer duplicates **Folder shape** or
  **Icon background color**; it links to **Folder style** instead, and **General > Icon shape** is
  app-icon-only. The existing upstream opacity sliders remain on the Folders screen.
  Emulator screenshots are in `docs/upbox/screenshots/folder-style/` (Folders and Folder style in
  English and German, plus opened folders on the home screen in all four opened shapes with a
  visible border).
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
`rounded_square`, `oval`, `circle`), `upbox_folder_preview_style`,
`upbox_folder_preview_style_overrides`, `upbox_folder_open_bg_color`,
`upbox_folder_open_border_enabled`, `upbox_folder_open_border_color`,
`upbox_folder_open_border_width`, `upbox_hide_dock_labels`, `upbox_hidden_folder_labels`,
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
vs opened shape resolution, preview geometry and badge shape math are tested by `StyleStoreTest`
(26 JVM tests) and `BadgeGeometryTest` (6 JVM tests). The preview tests cover hidden items beyond
the active stack/first-app count, the enlarged stack scales and the folder open/close animation
anchor coordinates.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `LawnchairApp.kt` | 76 | installs the style prefs listener |
| `LawnchairUtils.kt` | 220–222, 237–239 | folder icon/open folder color overrides for animations |
| `PreviewBackground.java` | 279–282, 299–302, 387–392 | icon background color, shape, border |
| `ClippedFolderIconLayoutRule.java` | 32–38, 100–106, 138–144 | per-folder preview id, stack/first-app preview and spring animation layout |
| `FolderIcon.java` | 240–242, 710–722, 743–747 | folder id for per-folder preview, badges, per-folder label visibility |
| `BubbleTextView.java` | 945–950, 1205–1209, 1225–1232 | badges and dock/folder labels |
| `PreviewItemManager.java` | 170, 210–213 | skip hidden stack/first-app preview items; subtle backdrop behind stacked preview icons |
| `Folder.java` | 345, 985–992, 2055–2058, 2069–2079 | opened folder background/color/shape, clip path and border; custom shape and animated border |
| `FolderAnimationManager.java` | 246–251, 398–419 | custom shape and per-item preview scale/center anchors for the non-spring folder animation |
| `IconAnimationData.kt` | 76–79, 103, 112 | per-item preview scale/center anchors for the spring folder animation |
| `ShapeDelegate.kt` | 298–300, 328–330, 358–360 | clip progress hooks for the animated border |
| `PathShapeDelegate.kt` | 202–204, 227–229, 257–259 | clip progress hooks for path-shaped custom folder shapes |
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

Together 262 changed lines (budget 310; raised from 120 -> 200 -> 260 -> 310 for per-folder
preview styles, live re-layout of cached previews, animated folder borders/shapes, hidden
stack/first-app preview items, center-anchored per-item folder open/close animation, and the
consolidated folder style: hidden duplicate Folders rows, app-icon-only Icon shape screen and
opened-folder shape background/clip/border hooks).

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

### Upstream hooks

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

Together 39 changed lines (budget 150). JVM tests (`AutoBackupPolicyTest`, `SettingsJsonTest`, `PrivacyPolicyTest`) cover change debounce/reset, content hashing, backup naming and retention (manual backups untouched), stable JSON export, round trip, diff, unknown-key warnings, validation errors and hidden-app filtering/secret entry rules.

## Fonts

Google fonts are not loaded through the Google Play services font provider but from [Fontsource](https://fontsource.org). This also applies on devices with GMS so the launcher behaves the same everywhere. The font picker stays experimental (**Settings > General > Fonts**, enable it first under **Experimental features**).

Process:

1. The family name from `assets/google_fonts.json` is mapped to the Fontsource ID (lowercase, spaces to hyphens, e.g. `JetBrains Mono` → `jetbrains-mono`).
2. `GET https://api.fontsource.org/v1/fonts/<id>` checks the family and returns the TTF URLs of the required weights and styles. If the family is missing (HTTP 404), it stays visible in the picker and is marked "not on Fontsource".
3. Only TrueType files are loaded (no WOFF/WOFF2, Android cannot read those via `Typeface`), for `latin` and `latin-ext`. The URL contains the package version reported by the API (`@5.3.2`); a Fontsource update therefore causes a cache miss.
4. Each file is written as `.part`, structurally validated, loaded with `Typeface.createFromFile` and only then atomically renamed. Corrupt or truncated files are discarded and downloaded again.

**Hosts:** `api.fontsource.org` (metadata) and `cdn.jsdelivr.net` (TTF files). HTTPS only, timeouts 10 s/20 s, no telemetry and no new libraries (existing HTTP stack: `HttpURLConnection`).

**Cache:** `filesDir/upbox_fonts/` (not `cacheDir`) so fonts survive a restart and offline use. `meta/` holds API responses (fresh for 30 days, then renewed in the background; offline the old response stays in use). File names are `<id>-<weight>-<style>-<subset>@<version>.ttf`. Total size is limited to 32 MiB; the oldest files not used recently are deleted, the 24 newest stay. Preview in the picker and in General settings use the same downloader, start only when visible and show loading and error states.

Logic lives under `upbox/src/app/upbox/fonts/`; upstream changes are only the hooks in `FontCache.kt`, `FontSelectionPreference.kt` and `FontPreference.kt`. Together 89 changed lines (budget 120). For Inter, Lora and JetBrains Mono (regular, `latin` + `latin-ext`) the six TTF files total 311,564 bytes (about 304 KiB).

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `FontCache.kt` | 33–35, 500–508, 520–524 | `GoogleFont.load` loads via Fontsource; preview family without GMS provider |
| `FontPreference.kt` | 29–36 | description of selected font uses Fontsource preview |
| `FontSelectionPreference.kt` | 224–230, 326–332 | picker preview with loading, error and missing states |

## bitweather view

**Settings > At a Glance > bitweather view** (default off, backed-up key
`upbox_bitweather_view_enabled`) replaces the Lawnchair Smartspace with a
native-View bitweather clock, date, current weather and 5-day forecast. The
app declares `org.upbox.weatherwidget.permission.READ_WEATHER`, requests it at
runtime when switched on, and declares `<queries>` for bitweather, Breezy
Weather and the alarm-clock/calendar intents. If the setting is off, bitweather
is missing, the permission is denied, or the provider snapshot is empty/invalid,
the original Smartspace stays unchanged and the launcher does not crash.
The implementation is in `overlay/upbox/src/app/upbox/weather/`; see
[`docs/upbox/SMARTSPACE.md`](docs/upbox/SMARTSPACE.md) for the full upstream
investigation and integration details.

- **Native view:** real `TextView`s in three rows (row 1: `HH:mm` clock left and
  current icon right; row 2: locale-aware date left and `<place> <temp>°` right;
  row 3: five forecast columns with today/short weekday, day icon and
  `max°/min°`). Text uses the provider TTF loaded with `Typeface.Builder` from
  the provider's file descriptor and cached; every text size is an integer
  multiple of the snapshot's `font.nativePx`. Icons are 16×16 provider PNGs
  drawn at integer scale with filtering and antialiasing off (nearest neighbour).
- **Past days and placeholders:** before rendering, daily entries before today
  in the device's local time zone are dropped and the first five remaining
  entries are shown, so column 1 is today (`Heute`/`Today`) whenever today's
  entry exists. Fewer than five future entries leave `--` placeholders in the
  remaining columns without gaps or crashes. The filter is re-evaluated on
  `ACTION_DATE_CHANGED`, `TIME_SET`, `TIMEZONE_CHANGED` and when midnight
  passes during `ACTION_TIME_TICK`.
- **Live updates and swap:** clock updates from `ACTION_TIME_TICK`, `TIME_SET`
  and `TIMEZONE_CHANGED` (receiver registered on attach, unregistered on
  detach; no alarms), and weather data reloads from a `ContentObserver` on
  `content://org.upbox.weatherwidget.data/v1`. The stale marker is localized
  (`veraltet` in German) and the root has a full TalkBack `contentDescription`.
  While the original Smartspace is shown because the permission is missing or
  the snapshot is empty, `UpboxBitweatherSmartspaceHost` keeps observing the
  provider, re-checks the permission on launcher resume, listens for setting
  changes and package-removal broadcasts, and swaps to the bitweather view in
  place as soon as the setting is on, `READ_WEATHER` is granted and a non-empty
  snapshot exists; it swaps back to the original Smartspace when the permission
  is revoked or bitweather is removed. No launcher restart is triggered from
  the setting screen. The pinned item changes between 1 and 2 grid rows in
  place; the row-2 migration is guarded per page and idempotent.
- **Taps:** clock opens `AlarmClock.ACTION_SHOW_ALARMS`, date opens
  `ACTION_VIEW content://com.android.calendar/time/<epoch ms>`, weather opens
  Breezy Weather if installed, otherwise bitweather. Unresolvable intents do
  nothing; no crash.
- **Height and migration:** when active, the pinned item spans 2 grid rows on the
  first page. Before workspace items are bound (and once when a live swap grows
  the pinned view from 1 to 2 rows), items intersecting those two rows are moved
  (keeping their span) to the first free cells below the reserved rows on the
  first page, then later pages, creating a new page via the launcher model if
  needed. Moves are persisted with `ModelWriter.moveItemInDatabase`
  (`UpboxBitweatherMigration`), so user items are never dropped or overlapped;
  repeating the migration for the same page is a no-op.
- **Tests and evidence:** `scripts/test.sh` runs `WeatherSnapshotParserTest`,
  `WeatherTextSizingTest`, `WeatherRowMigrationTest`, `WeatherDailyFilterTest`,
  `BitweatherSwapStateMachineTest` and `WeatherRowMigrationIdempotenceTest`.
  Emulator screenshots are in [`docs/upbox/screenshots/`](docs/upbox/screenshots/):
  permission granted through the real dialog, next-day `Heute`, empty cache
  before and after a bitweather refresh, and original Smartspace after
  permission revoke, each described in one line in
  `docs/upbox/SMARTSPACE.md`. The emulator also verified taps, a real row-2
  item migration through the launcher model, same-PID live swaps and date
  filtering. Real-device behaviour (OEM clock/calendar/Breezy apps, font
  rendering and TalkBack) is not verified.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `Workspace.java` | 693–699, 716–717 | inflate bitweather container when active; use 2-row span |
| `ModelCallbacks.kt` | 505–511 | run occupied-row migration before binding |
| `SmartspaceViewContainer.kt` | 28–38 | delegate bitweather/original view and live swap to the overlay host |
| `LawnchairLauncher.kt` | 478 | re-check bitweather permission and snapshot on launcher resume |
| `SmartspacePreferences.kt` | 98–102 | bitweather view setting + runtime permission request |
| `AndroidManifest.xml` | 30–47 | `READ_WEATHER`, `SET_ALARM`, bitweather/Breezy/clock/calendar `<queries>` |

Together 55 changed lines (budget 150).

## App icon

The launcher icon is Dennis's 54×54 pixel-art W (`art/icon/foreground.png`, palette `art/icon/wobblechair.gpl`, drawing guide `art/icon/guide-54.png`), converted into pixel-sharp Android VectorDrawables (1 px = 2 dp in the 108 dp adaptive canvas) in `overlay/upbox/res`: `upbox_ic_launcher_foreground`, `upbox_ic_launcher_monochrome`, colour `upbox_ic_launcher_background` and the adaptive icons `upbox_ic_launcher` / `upbox_ic_launcher_round` with background, foreground and monochrome layers. `scripts/icon/regenerate.sh` regenerates these resources from `art/icon/foreground.png` and fails on semi-transparency or safe-zone warnings; the generator scripts (`png2vd.py`, `preview.py`, `make_guide.py`) live in `scripts/icon/`, and the drawing guide/README is in `art/icon/README.md` (German original: `art/icon/README.de.md`).

The manifest points `android:icon` to `@mipmap/upbox_ic_launcher` and `android:roundIcon` to `@mipmap/upbox_ic_launcher_round`. `minSdk` is 26, so adaptive icons need no legacy PNG fallback; debug builds use the same manifest/resources and differ only by their `.debug` package suffix. Upstream Lawnchair icon files are kept untouched. Patch `1400-branding` also replaces the Lawnchair logo shown as the app's own identity on the About screen, settings/shortcut activities, System icons pack placeholder, market search result and gesture action icons; Lawnchair attribution text and licence notices are unchanged. The unbuilt `nightly`/`go` source sets and the legacy root `AndroidManifest.xml` keep their upstream icon references.

### Upstream hooks

| File | Lines | Content |
| --- | --- | --- |
| `AndroidManifest-common.xml` | 77, 85–86, 92 | `icon`/`roundIcon` to the `upbox_` adaptive icon |
| `quickstep/AndroidManifest-launcher.xml` | 34, 41, 47 | `icon` to the `upbox_` adaptive icon |
| `quickstep/AndroidManifest.xml` | 59, 65, 71 | `icon` to the `upbox_` adaptive icon |
| `lawnchair/AndroidManifest.xml` | 90, 96, 100, 114, 117, 121 | settings and shortcut activity icons |
| `About.kt` | 115 | About header uses `upbox_ic_launcher_comp` |
| `PreferenceViewModel.kt` | 60, 86 | System icons pack placeholder uses `upbox_ic_launcher` |
| `SearchTargetFactory.kt` | 222 | market search result icon |
| `GestureHandlerConfig.kt` | 40 | default gesture handler icon |
| `GestureHandlerOption.kt` | 37 | Open app gesture option icon |

Together 33 changed lines (budget 40).

## Patch stack

Patches form an ordered stack. The filename `patches/NNNN-topic.patch` is authoritative; they are applied lexicographically. One topic may have multiple patches (`0010-badge-drawable`, `0011-badge-...`). Each patch may change any upstream file, even if other patches already touched the same file.

| Numbers | Topic | Budget (changed lines) |
| --- | --- | --- |
| `0001`–`0009` | build | 15 |
| `0010`–`0099` | badge | 100 |
| `0100`–`0199` | gestures | 450 |
| `0200`–`0299` | drawer | 250 |
| `0300`–`0399` | fonts | 120 |
| `0400`–`0499` | popup | 60 |
| `0500`–`0599` | backup | 200 |
| `0600`–`0699` | nogoogle | 150 |
| `0700`–`0799` | styling | 310 |
| `0800`–`0899` | actions | 120 |
| `0900`–`0999` | drawerorg | 200 |
| `1000`–`1099` | search | 150 |
| `1100`–`1199` | fallbackicons | 80 |
| `1200`–`1299` | data | 150 |
| `1300`–`1399` | smartspace | 150 |
| `1400`–`1499` | branding | 40 |

`patches/BUDGETS` contains these ranges. `mkpatch.sh` rejects names outside the ranges and empty diffs; `patch-stats.sh` checks the budgets.

**Marker rule:** every added line contains `upbox:`. Contiguous blocks may instead sit between block markers:

```java
// upbox: begin
... arbitrary code without individual markers ...
// upbox: end
```

In XML use `<!-- upbox: begin -->` and `<!-- upbox: end -->`. Removed lines need no marker. `mkpatch.sh` checks every generated patch and aborts on an unmarked line.

Patches in the `platform_frameworks_libs_systemui` submodule carry full paths in the diff (for example `platform_frameworks_libs_systemui/iconloaderlib/src/...`). `apply.sh` detects the submodule, applies the patch there with `-pN --3way` and creates a commit `upbox-patch: <file>` in the submodule; an empty marker commit is also created in the superproject so patch order stays visible in `work/`. The superproject gitlink is not changed. New files in the submodule live under the mirrored `overlay/` path and stay untracked like all overlay files.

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

## Emulator

Headless emulator (Android 16, API 36) for visual checks: screenshots of the home screen, the app drawer with Personal/Work tabs and launcher settings. Everything runs in user context (`~/.android`, `~/.android/avd`, SDK under `$ANDROID_SDK_ROOT`); no `sudo`, no system-wide installations.

### Requirements

- `/dev/kvm` must be readable and writable for the user (group `kvm`). One-time setup by the VM owner: `sudo usermod -aG kvm "$USER"`, then log in again. Check: `test -r /dev/kvm && test -w /dev/kvm && echo ok` and `emulator -accel-check` ("KVM … is installed and usable"). Without KVM the x86_64 image does not start.
- At least 6 GB available RAM (`MemAvailable` in `/proc/meminfo`, not the `free` column) and 15 GB free disk space.
- JDK 21 and Android SDK as described in "Requirements", plus:

  ```bash
  export ANDROID_SDK_ROOT=${ANDROID_SDK_ROOT:-$HOME/opt/android-sdk}
  "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --install \
      emulator platform-tools "system-images;android-36;google_apis;x86_64"
  ```

### Image and AVD

By default `system-images;android-36;google_apis;x86_64` (Android 16, x86_64, without Google Play) is used. Play images are locked down (no `adb root`, no free profile management) and need more resources. For checks without Google services — for example behaviour on a de-Googled device with microG — there is also the AOSP `default` image without GMS:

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
| `drawer` | Opens the app drawer (multi-step gesture, see limits) and checks the tabs via `uiautomator`. |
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

State (installed APK, work profile, HOME role) survives `stop`/`start` in userdata. `out/` is gitignored; screenshots are not committed.

### RAM and disk usage

- Guest: 4 GB (AVD setting).
- Host: about 5.3 GB RSS for `qemu-system-x86_64-headless`, measured with `ps -o rss= -p $(pgrep -f 'qemu-system.*upbox-test')`. `MemAvailable` dropped from 35.8 GB to 28.8 GB with the emulator running.
- Disk: system image 4.3 GB, emulator 0.9 GB, AVD userdata about 2 GB.
- Measured boot times (cold boot, KVM): first start 74 s, later starts 43–50 s; home screen appearing after `boot_completed` took between 0 and about 20 s.

### Known limits

- No real device sensors: accelerometer, gyroscope, light and GPS are emulated or return fixed values; the camera is disabled. Sensor and camera UI can only be checked in a limited way.
- Gestures via `adb shell input` are not real multi-touch events: speed, duration and number of move events differ; the launcher decides flings differently than with a real finger. `drawer` therefore drags in several steps (`input motionevent`) with a short hold phase and checks the result via `uiautomator` instead of waiting blindly.
- Pinch, two-finger gestures and multi-pointer drag cannot be reproduced reliably via `adb`; check such gestures manually at the end.
- No audio, no window, no snapshot: every `start` is a cold boot. Above the tab bar the drawer shows a row of recently used apps whose content varies with usage.
- In `google_apis` images the Pixel Launcher reclaims the HOME role after a cold boot; `install` therefore disables it in the test AVD.

## Resolving patch conflicts

If `update.sh` ends with `FAIL`:

1. `upstream.lock` stays unchanged; `work/` remains on the new commit. `work/.upbox-state` names the failed patch, for example `0099-selftest.patch`.
2. Resolve conflict markers in the affected files in `work/`. The marker rule also applies to the resolution: new lines need `upbox:` or must sit between `upbox: begin`/`upbox: end`.
3. `./scripts/update.sh --continue` checks that no conflict markers remain, regenerates the failed patch (same marker check as `mkpatch.sh`), re-applies the complete stack and writes `upstream.lock` only on a full PASS.
4. If the rerun aborts again, the new state remains in `work/` and `--continue` can be run again.
5. To discard, `./scripts/apply.sh` is enough: it resets `work/` to the old locked commit; patch files stay unchanged.

`mkpatch.sh` creates the patch as a diff from the commit below the target patch to the working tree, so changes staged by `git apply --3way` are included too.

## CI

Both workflows run on `ubuntu-latest`. The repo is public, so it is free; times are wall clock per run.

### `build.yml`

- Trigger: **only** `workflow_dispatch` and tags `v*.*.*` — no build per push.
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

**Important:** keep the JKS and the passwords separately and safely backed up (for example a password manager plus an offline backup). Android only accepts updates signed with the same key. Without a backup, losing the keystore means no further update of the installed app is possible — only uninstalling and reinstalling, with data loss. Keystore files and passwords must never enter the repository or a CI artifact.

## License

Wobblechair is based on [Lawnchair](https://github.com/LawnchairLauncher/lawnchair), which is based on Android's Launcher3 and licensed under the Apache License 2.0 (see the upstream `LICENSE.txt` in the Lawnchair checkout in `work/`). Our overlay and patches are provided under the same terms unless a file says otherwise.

Portions ported from [Fugueti Launcher](https://github.com/fugueti/launcher) (home-screen gestures and backup/restore) are licensed under GPL-3.0-or-later. The Pixelarticons set used by the work-profile badge is MIT-licensed; origin and full license text are in `overlay/upbox/third_party/pixelarticons/README.md`. Fonts downloaded through Fontsource remain under their respective upstream licenses, mostly SIL OFL 1.1.

This is an independent community fork and is not affiliated with or endorsed by the Lawnchair or Android projects.
