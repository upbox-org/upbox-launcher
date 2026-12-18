# Wobblechair

Independent, de-Googled fork and overlay of Lawnchair 16-dev for Android 16. Not affiliated with or endorsed by the Lawnchair or Android projects.

Most of the code is AI-generated; changes are reviewed and tested on a real device before release.

German version: [README.de.md](README.de.md)

## Overview

Wobblechair is an independent community fork and overlay of [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev (built on Android's Launcher3). This repository keeps upstream Lawnchair untouched: `upstream.lock` pins a commit, `overlay/` adds new files and `patches/` carries small, marked `upbox:` hooks. The launcher works without proprietary Google services and is developed and tested on Android 16 (iodeOS with microG).

The goal is a launcher that relies on nothing proprietary from Google, behaves the same with or without GMS, and keeps the patch surface small enough for routine upstream updates.

Wobblechair bundles no weather widget. The standalone `bitweather` app is an optional separate companion if you want one; it is not required and is not built into this repository.

**Design goals**

- Rely on nothing proprietary from Google and behave the same with or without GMS.
- Keep the upstream Lawnchair tree untouched, with additions in `overlay/` and small marked hooks in `patches/`.
- Keep the patch surface small enough for routine upstream updates.
- Work on de-Googled ROMs and microG setups (project rule: every feature works without Google services).

## Highlights

- **Full Wobblechair branding:** visible strings, notifications, permission hints, onboarding, labels, QuickSwitch warnings and the app icon identify the launcher as Wobblechair. **Settings > About** is an independent Wobblechair screen with fork provenance and only repository/issues links, upstream Lawnchair contributors under an upstream heading, and short credits for Fugueti Launcher, Pixelarticons and Fontsource; the open-source Acknowledgements licences screen is unchanged.
- **Recents provider status and customization (root-only):** live in-app provider status card and diagnostics with Active/Not active and Refresh, always-visible Recents settings page, reliable per-button actions (Screenshot, Share, Lens only when installed, App locking, Clear all), compact phone button layout, subtle readiness feedback when preview, screenshot service or share is not ready, live custom Recents card corner radius from 0 to 150 px (0 gives square corners), custom background opacity, custom background blur (0% to 100% strength in Overview only), custom background image (WebP, EXIF rotation applied, at most 2400 px, local storage), experimental phone taskbar clearance, and Direct Boot resilience before first unlock.
- **Folder and notification badge styling:** closed folder shapes, colors, borders and previews; independent opened-folder shapes (Square with sharp corners, Rounded square, Oval, Circle) with animated reveal clip, shape-aware padding and auto-contrast text or a manual text color; per-folder label and preview overrides; hidden dock labels; unified badge content (Dot only or Number); badge shapes, colors, borders and number color.
- **Gestures and actions:** 13 home-screen gestures ported from Fugueti Launcher, app shortcuts, activities, intents and HTTP webhooks as action targets, per-icon swipe-up actions, folder cover mode, action templates, and work-profile pause/resume.
- **App drawer:** optional bottom search bar with pinned Personal/Work tabs, app tags, custom tabs, a mixed personal/work list, correct single-tab hiding, header alignment and the recents row above the grid.
- **Extended search:** app tags, optional Nextcloud file search, offline unit conversion, ECB currency conversion and calendar results. All extended result types default to off.
- **Fallback icons and fonts:** optional generated fallback icons (Tinted, Tinted + pixelated, Monogram) for apps missing from the active icon pack, plus Google-free Fontsource font downloads with local cache.
- **Privacy and data:** privacy screen for hidden apps with keyword or gesture entry and device authentication, automatic backups on change with retention and debounce, JSON settings export/import with diff preview and credential filtering.
- **Releases:** signed APK releases with deterministic versionCodes, compatible with Obtainium updates and alpha, beta and rc pre-releases.

**Intentionally removed or disabled**

- The Google Play Services font provider is replaced by Fontsource, so font downloads do not depend on GMS.
- Google search defaults are replaced by Brave Search, and the feed/minus-one slot stays open to external feed bridges instead of relying on Google.
- Broken Google-only At a Glance modes are hidden when their Google app is missing, leaving no dead entries.
- Hardcoded Play Store web links are replaced by `market://` intents handled by any installed store (for example Aurora Store or F-Droid).

The remaining Google feed / minus-one integration (G1) is intentionally unchanged and tracked in [docs/google-dependency-audit.md](docs/google-dependency-audit.md).

## Screenshots

Current UI in dark and light themes (optimized images from `docs/screenshots/`):

| Home screen (dark) | App drawer (dark) | Folder style (light) | Badge style (light) |
| :---: | :---: | :---: | :---: |
| ![Wobblechair home screen in dark theme](docs/screenshots/home-dark.png) | ![Wobblechair app drawer in dark theme](docs/screenshots/drawer-dark.png) | ![Wobblechair folder style settings in light theme](docs/screenshots/folder-style-light.png) | ![Wobblechair work-profile badge settings in light theme](docs/screenshots/badge-style-light.png) |
| Dark theme: home screen | Dark theme: app drawer | Light theme: folder style | Light theme: badge style |

## Installation

Releases are published on [GitHub Releases](https://github.com/upbox-org/upbox-launcher/releases), including `-alpha`, `-beta` and `-rc` pre-releases built from immutable `vX.Y.Z` tags. Every release ships `wobblechair-vX.Y.Z.apk` and `wobblechair-vX.Y.Z.apk.sha256`, signed with the project certificate (`CN=upbox-org`, SHA-256 `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`).

### Obtainium

Add the repository as a GitHub source in Obtainium:

- Repository URL: `https://github.com/upbox-org/upbox-launcher`
- APK filter regex: `^wobblechair-v.*\.apk$` (excludes the `.apk.sha256` asset)
- Enable "Include prereleases" to receive `-alpha`, `-beta` and `-rc` builds as well.

Obtainium follows the published `vX.Y.Z` release tags.

### Verify a download

- Certificate SHA-256: `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- `apksigner verify --print-certs wobblechair-vX.Y.Z.apk` (compare `certificate SHA-256 digest`)
- `sha256sum -c wobblechair-vX.Y.Z.apk.sha256` (run in the directory containing the APK)

Android only installs an update signed with the same key; a mismatching signature means the file did not come from this project. Full signing and release details live in [docs/development.md](docs/development.md#releases-obtainium-and-versioning).

### Compatibility

Wobblechair is developed and tested on Android 16 (iodeOS with microG) and requires Android 8.0 or newer (`minSdk` 26). Making it the Android Recents provider is a separate, root-only setup for Android 16 described below. The repository also includes a headless API 36 emulator workflow for visual checks; see [docs/development.md](docs/development.md#emulator).

## Recents provider

> **Root access via a KernelSU-Next or Magisk-compatible root module is strictly required. There is no non-root way to make Wobblechair the Recents provider on Android.** Android restricts `android.permission.MANAGE_ACTIVITY_TASKS` to the `signature|recents` protection level and grants it at boot only to the package named by `config_recentsComponentName`. A normal app, ADB or any non-root tool cannot persist that grant: Wobblechair needs a root module that mounts the boot-time static resource overlay and supplies the `system_ext/priv-app` Wobblechair copy.

On Android 16, Wobblechair uses the standalone KernelSU-Next module [`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md). It packages the signed Wobblechair APK as a systemless privileged app, generates the privapp-permissions and hidden-API whitelist XMLs, mounts the static `QuickSwitchOverlay` at boot and replaces both QuickSwitch and the earlier `upbox_recents_overlay` workaround. The module scripts follow the KernelSU-Next and Magisk-compatible module layout; the tested setup is KernelSU-Next with a working Magic Mount-rs metamodule. Full failure modes, update workflow, live status details and rescue paths (disable, kill switch, KernelSU Safe Mode) are in the [module README](tools/kernelsu/upbox_recents/README.md).

### Setup with `upbox-recents-ksu-module.zip`

1. **Back up and prepare.** Create a current Wobblechair settings backup, keep a stock launcher installed and enabled as fallback, and prepare root (KernelSU-Next with a working Magic Mount-rs metamodule, or a compatible root module setup). Build the module zip from the current signed APK:

   ```bash
   ./scripts/apply.sh
   ./scripts/build.sh
   ./tools/kernelsu/upbox_recents/build-module.sh out/upbox-<shortsha>.apk
   ```

   The builder verifies the overlay, APK package and permissions, and zip integrity, and writes `out/upbox-recents-ksu-module.zip` (gitignored).

2. **Disable module unmounting for Wobblechair.** In KernelSU-Next Manager open the custom app profile for `app.lawnchair.upbox` and turn **Umount modules** off. Apply the profile before the next launcher start or reboot; otherwise the launcher process may not see the `system_ext` priv-app copy, permission XMLs or overlay mount. Other apps keep their default profile.

3. **Install the module.** Remove any old `quickswitch` and `upbox_recents_overlay` modules (in KernelSU-Next Manager or with `ksud module uninstall`), then install `out/upbox-recents-ksu-module.zip` and reboot. With `ksud`:

   ```bash
   adb push out/upbox-recents-ksu-module.zip /data/local/tmp/upbox-recents-ksu-module.zip
   adb shell su -c 'ksud module install /data/local/tmp/upbox-recents-ksu-module.zip'
   adb shell su -c reboot
   ```

   KernelSU-Next Manager can install the same zip directly. Do not run the QuickSwitch script again. During installation `customize.sh` clears a stale kill switch, sets executable modes on `action.sh`, `post-fs-data.sh` and `service.sh` (and readable `status.sh`), and warns about a leftover QuickSwitch module or an update shadow.

4. **Avoid a `/data/app/` update shadow.** Check `adb shell pm path app.lawnchair.upbox`; once the module is active it should print `package:/system_ext/priv-app/Wobblechair/Wobblechair.apk`. If it shows `/data/app/...`, a user install is shadowing the system app as `UPDATED_SYSTEM_APP`: back up Wobblechair first, then run `adb shell su -c 'pm uninstall-system-updates app.lawnchair.upbox'` and reboot. Rebuild and reinstall the module when Wobblechair changes; do not install a normal user APK over the module copy.

5. **Verify.** The KernelSU-Next module card reads the live `module.prop` status (expected `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`); tap **Action** to run `action.sh` and refresh the report. From the host, run:

   ```bash
   ./tools/kernelsu/upbox_recents/verify-device.sh
   ./tools/kernelsu/upbox_recents/verify-device.sh out/upbox-<shortsha>.apk
   ```

   The host script checks the overlay mount and log, kill switch, `MANAGE_ACTIVITY_TASKS`, legacy overlay, `codePath`, update shadow, `TouchInteractionService`, script modes, dynamic status and (with the APK argument) the installed APK SHA-256. Inside Wobblechair, **Settings > Recents screen** is always shown and has a live **Recents provider status** card with Active/Not active, inactive reason diagnostics, component/permission/Quickstep state and Refresh; customization controls unlock once the state is Active. Status values `[WARN]`, `[SKIP]` or `[ERR]` and rescue steps are documented in the module README. Direct Boot background and device test are in [docs/direct-boot.md](docs/direct-boot.md); QuickSwitch research and rollback history are in [docs/quickswitch.md](docs/quickswitch.md).

## Building locally

Requirements (JDK 21, Android SDK 37.2, signing keystore), the keystore backup warning, emulator setup, tests and CI are documented in [docs/development.md](docs/development.md).

```bash
./scripts/apply.sh
./scripts/test.sh
./scripts/build.sh
adb install -r out/upbox-<shortsha>.apk
UPBOX_RELEASE_TAG=v0.2.0-beta.1 ./scripts/build.sh
```

| Command | Purpose |
| --- | --- |
| `./scripts/apply.sh` | Resets `work/` to the pinned upstream commit, copies `overlay/` and applies `patches/`. |
| `./scripts/test.sh` | Runs release-version checks and the JVM tests. |
| `./scripts/build.sh` | Builds and signs the release APK into `out/`. |
| `./scripts/update.sh` | Tests a new upstream commit or branch before pinning it in `upstream.lock`. |
| `./scripts/mkpatch.sh` | Writes a marked overlay change in `work/` as a new patch file. |
| `./scripts/patch-stats.sh` | Checks patch ranges and changed-line budgets in `patches/BUDGETS`. |
| `./scripts/emu.sh` | Manages the headless Android 16 emulator for screenshots and device checks. |
| `./tools/kernelsu/upbox_recents/build-module.sh <apk>` | Builds `out/upbox-recents-ksu-module.zip` for the root-only Recents provider. |

## Documentation

| Document | Contents |
| --- | --- |
| [docs/features.md](docs/features.md) | Detailed feature manuals: branding, Recents provider status and customization, gestures, swipe actions, app drawer, search, badges, folders, backups, privacy and fonts. |
| [docs/development.md](docs/development.md) | Overlay and patch stack, requirements, local workflow, Recents provider module, releases, upstream hook map, emulator, CI, secrets and app icon. |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Google dependency audit and de-Googling status. |
| [docs/quickswitch.md](docs/quickswitch.md) | QuickSwitch research, rollback history and Overview map on Android 16, background for the standalone [upbox_recents module](tools/kernelsu/upbox_recents/README.md). |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct Boot fix for the Recents provider crash loop before first unlock, including the on-device test. |
| [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) | Root-only standalone Android 16 Recents provider module: build, install, live status, verification, updates and rescue paths. |
| [art/icon/README.md](art/icon/README.md) | App icon pixel-art template, grid and regeneration workflow. |

Suggested reading paths:

- New install or feature question: start with [docs/features.md](docs/features.md).
- Building, patching or releasing: read [docs/development.md](docs/development.md).
- Recents provider on Android 16: see [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) and [docs/direct-boot.md](docs/direct-boot.md); background in [docs/quickswitch.md](docs/quickswitch.md).

## Credits and License

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair), GPL-3.0, which builds on Android's Launcher3. The pinned upstream checkout's `LICENSE.txt` carries the Apache License 2.0 for the Lawnchair/Launcher3 base.
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher), GPL-3.0-or-later; home-screen gestures and backup/restore are ported from it.
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2, MIT; origin and license text are in `overlay/upbox/third_party/pixelarticons/README.md`.
- **Fontsource:** [fontsource.org](https://fontsource.org); downloaded fonts remain under their respective upstream licenses, mostly SIL OFL 1.1.
- **Repository license:** the overlay and patches are provided under the same terms as Lawnchair unless a file says otherwise; see the upstream `LICENSE.txt` in the Lawnchair checkout in `work/`.

Wobblechair is an independent community fork and is not affiliated with or endorsed by the Lawnchair or Android projects.
