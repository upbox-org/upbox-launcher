# Wobblechair

An independent, de-Googled fork and overlay of [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev for Android. Not affiliated with or endorsed by the Lawnchair or Android projects.

Most of the code is AI-generated; changes are reviewed and tested on a real device (Android 16, iodeOS with microG) before release.

Deutsche Version: [README.de.md](README.de.md)

## Contents

- [Overview](#overview)
- [Features](#features)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Recents Provider (Root Required)](#recents-provider-root-required)
- [Device check and upgrade](#device-check-and-upgrade)
- [Building Locally](#building-locally)
- [Documentation](#documentation)
- [Credits & License](#credits--license)

## Overview

Wobblechair extends Lawnchair without modifying the upstream repository directly: `upstream.lock` pins the base commit, new functionality lives in `overlay/`, and `patches/` holds small `upbox:` hooks so upstream updates stay manageable.

The launcher is designed to work without Google Play Services and behave identically on de-Googled ROMs and microG setups.

## Features

- **Recents customization (root required):** Live provider status and diagnostics in Settings, customizable quick actions (Screenshot, Share, App locking, Clear all), live card corner radius (`0` to `150` px), background opacity, background blur (`0%` to `100%` in Recents only), and optional custom background image.
- **Folder & badge styling:** Independent shapes, colors, borders and previews for closed and opened folders (Square, Rounded square, Oval, Circle) with auto-contrast or manual text color, per-folder label and preview overrides, hidden dock labels, and customizable notification badges (dot or count).
- **Gestures & actions:** 13 home-screen gestures ported from Fugueti Launcher, per-icon swipe-up actions, folder cover mode, action templates, work-profile pause/resume, and app shortcuts, activities, intents or HTTP webhooks as targets.
- **App drawer:** Optional bottom search bar with pinned Personal/Work tabs, mixed Personal/Work list, app tags, custom tabs and a recent-apps row above the grid.
- **Extended search (opt-in):** App tags, Nextcloud file search, offline unit conversion, ECB currency conversion and calendar results (all disabled by default).
- **Fallback icons & fonts:** Generated fallback icons (Tinted, Tinted + pixelated, Monogram) for apps missing from the active icon pack, plus Google-free font downloads via Fontsource with local caching.
- **Privacy & backups:** Hidden-apps screen with keyword or gesture entry and device authentication, automatic backups on change with retention, and JSON settings export/import with diff preview and credential filtering.

### De-Googling Changes

- **Fonts:** Google Play Services font provider replaced by Fontsource.
- **Search & feed:** Default search changed to Brave Search; the minus-one feed slot remains open for external feed bridges.
- **At a Glance & store links:** Google-only At a Glance modes are hidden when their companion apps are absent; hardcoded Play Store web links are replaced by `market://` intents (works with Aurora Store, F-Droid, etc.).

The existing minus-one feed bridge (`G1`) is intentionally kept so third-party feed apps continue to work; full status is tracked in [docs/google-dependency-audit.md](docs/google-dependency-audit.md).

## Screenshots

| Home screen (dark) | App drawer (dark) | Folder style (light) | Badge style (light) |
| :---: | :---: | :---: | :---: |
| ![Wobblechair home screen in dark theme](docs/screenshots/home-dark.png) | ![Wobblechair app drawer in dark theme](docs/screenshots/drawer-dark.png) | ![Wobblechair folder style settings in light theme](docs/screenshots/folder-style-light.png) | ![Wobblechair work-profile badge settings in light theme](docs/screenshots/badge-style-light.png) |

## Installation

Releases (including `-alpha`, `-beta` and `-rc` pre-releases) are published on [GitHub Releases](https://github.com/upbox-org/upbox-launcher/releases). Requires **Android 8.0+** (`minSdk 26`); developed and tested on Android 16.

Choose one of two install paths depending on whether you want Wobblechair as your Android Recents provider:

- **Standard install (no root, launcher only):** Install `wobblechair-vX.Y.Z.apk` directly or track updates with Obtainium.
- **Rooted install (with Recents provider):** Install and update Wobblechair exclusively through the KernelSU-Next / Magisk module zip below. **Do not** install regular APKs or enable Obtainium auto-updates on top of the module, or Android will create a `/data/app/` update shadow that overrides the systemless `priv-app` copy.

### Obtainium (Standard Non-Root Install Only)

Add this repository as a GitHub source in Obtainium:

- **URL:** `https://github.com/upbox-org/upbox-launcher`
- **APK filter regex:** `^wobblechair-v.*\.apk$`
- Enable **Include prereleases** if you want `-alpha`, `-beta` or `-rc` builds.

### Verify a Download

Every release APK is signed with `CN=upbox-org` and paired with a `.sha256` file:

- **Certificate SHA-256:** `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- Verify signature: `apksigner verify --print-certs wobblechair-vX.Y.Z.apk`
- Verify checksum: `sha256sum -c wobblechair-vX.Y.Z.apk.sha256`

Full signing, release and versioning details are in [docs/development.md](docs/development.md#releases-obtainium-and-versioning).

## Recents Provider (Root Required)

> **Root access is strictly required. There is no non-root way to make Wobblechair the Recents provider on Android.**
>
> Android restricts `android.permission.MANAGE_ACTIVITY_TASKS` to `signature|recents` and grants it at boot only to the package configured in `config_recentsComponentName`. Regular apps and ADB cannot grant this permission. You need a root module that mounts a boot-time static overlay and installs Wobblechair as a `system_ext/priv-app`.

Wobblechair provides a standalone KernelSU-Next / Magisk-compatible module under [`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md) (tested on Android 16 with KernelSU-Next and Magic Mount-rs). It replaces QuickSwitch and bundles the signed APK, `privapp-permissions`, hidden-API whitelist and static overlay in a single zip.

### Setup

1. **Back up & prepare:** Export a Wobblechair settings backup (if upgrading) and keep your stock launcher enabled as a fallback. Download the matching module zip from the release or build it locally from a signed Wobblechair APK:

   ```bash
   ./tools/kernelsu/upbox_recents/build-module.sh path/to/wobblechair.apk
   ```

2. **Install & reboot:** Remove any legacy `quickswitch` module, install the module zip in KernelSU-Next Manager (or via `ksud module install`), and reboot.
3. **Disable module unmounting:** In KernelSU-Next Manager, open the custom app profile for `app.lawnchair.upbox`, turn **Umount modules** off, and reboot once more if Wobblechair does not yet report active status.
4. **Clear any `/data/app/` update shadow (when switching from a normal APK install):** Run `adb shell pm path app.lawnchair.upbox`. It should point to `/system_ext/priv-app/Wobblechair/Wobblechair.apk`. If it shows `/data/app/...`, back up Wobblechair first, run `adb shell "su -c 'pm uninstall-system-updates app.lawnchair.upbox'"`, and reboot.
5. **Verify:**
   - **KernelSU-Next:** The module description reads `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`; tap **Action** for a live status check.
   - **Wobblechair:** Open **Settings > Recents screen**; the status card reads **Active** and unlocks all Recents options.
   - **Host (ADB):** Run `./tools/kernelsu/upbox_recents/verify-device.sh [path/to/wobblechair.apk]`.

Full troubleshooting, update steps and rescue paths (kill switch, KernelSU Safe Mode) are in [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md).

> **Warning: KernelSU-Next resets the app profile.** After `pm uninstall`, `pm uninstall-system-updates`, a downgrade or a reinstall, KernelSU-Next resets the `app.lawnchair.upbox` app profile and turns **Umount modules** back on.
>
> - **Symptom:** startup crash loop with `NullPointerException ... Resources.getConfiguration()` in `ConfigurationController.updateLocaleListFromAppContext`, because `/system_ext/priv-app/Wobblechair` is unmounted for the process.
> - **Recovery:** run `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1` (opens KernelSU-Next when Home is broken), set **Superuser > Wobblechair > Custom > Umount modules** to OFF, then run `adb shell am force-stop app.lawnchair.upbox`.
> - Do not install a regular `/data/app` APK over the module copy (creates an updated-system-app shadow); remove it with `adb shell pm uninstall-system-updates app.lawnchair.upbox`, then re-check the profile.

## Device check and upgrade

Two host scripts cover the rooted Fairphone 6 workflow. Both respect `ANDROID_SERIAL` and only touch the selected device.

```bash
# Read-only health check (PASS/FAIL/SKIP/MANUAL, exit 0 only without FAIL)
./scripts/device-check.sh

# Guided module install or upgrade, with host backup and optional rollback
./scripts/device-install.sh out/upbox-recents-ksu-module.zip
./scripts/device-install.sh out/upbox-recents-ksu-module.zip --rollback out/upbox-recents-old.zip
```

`device-check.sh` verifies reachability, `ksud`, the `upbox_recents` module directory, absence of the disable file and kill switch, the `module.prop` version and `versionCode` match with the installed package (on a mismatch it prints the likely cause and the exact command to delete the stale package cache entries), the dexopt status (`WARN` when Wobblechair is not compiled), the `/system_ext` `codePath` without `UPDATED_SYSTEM_APP`, the boot-time Recents overlay lookup, `MANAGE_ACTIVITY_TASKS: granted=true`, a `PASS: overlay mounted` line in the module log, a clean crash buffer since boot for `app.lawnchair.upbox`, and the KernelSU-Next `Umount modules` state through the documented `ksud profile get app.lawnchair.upbox` command (falling back to `MANUAL` with the menu path `Superuser > Wobblechair > Custom > Umount modules` when the command is unavailable). Checks that need `ksud` print `SKIP` on the emulator.

`device-install.sh` shows its plan and asks for `y/N`, backs up `/data/data/app.lawnchair.upbox` (`databases`, `shared_prefs`, `files`) with root tar to `~/wobblechair-backups/<date>/` on the host (never inside the repository), removes a stale kill switch, asks before removing a `/data/app` update shadow with `pm uninstall-system-updates`, installs the zip with `ksud module install`, deletes the stale package cache entries, reboots and waits for `sys.boot_completed=1`, prints the KernelSU-Next profile reset reminder with `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1`, and runs `device-check.sh`. With `--rollback <old.zip>` the older zip is installed instead. After a separate explicit `y/N` confirmation the app data is then replaced with the newest backup made before an upgrade whose data is not newer than the older zip; `--data <app-data.tar>` selects another backup. The backup of the newer data made in the same run is always kept.

Details and the emulator test path are in [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md).

## Building Locally

Requires JDK 21, Android SDK 37.2 and a signing keystore. See [docs/development.md](docs/development.md) for setup, patch budgets, emulator workflow and keystore backup notes.

```bash
./scripts/apply.sh
./scripts/test.sh
./scripts/build.sh
# Non-root install only (for rooted Recents, build and install the module zip instead):
adb install -r out/upbox-<shortsha>.apk
```

| Command | Purpose |
| --- | --- |
| `./scripts/apply.sh` | Checks out the pinned upstream commit in `work/`, copies `overlay/` and applies `patches/`. |
| `./scripts/test.sh` | Runs documentation and string checks, release-version checks and JVM unit tests. |
| `./scripts/build.sh` | Builds and signs the release APK into `out/` (supports `UPBOX_RELEASE_TAG=vX.Y.Z`). |
| `./scripts/update.sh` | Tests a newer upstream Lawnchair commit before updating `upstream.lock`. |
| `./scripts/mkpatch.sh` | Exports marked changes in `work/` to a patch file. |
| `./scripts/patch-stats.sh` | Checks patch ranges and changed-line budgets in `patches/BUDGETS`. |
| `./scripts/emu.sh` | Manages the headless Android 16 emulator for visual and device checks. |
| `./scripts/device-check.sh` | Read-only host health check for the rooted Wobblechair module and device state. |
| `./scripts/device-install.sh <module.zip> [--rollback <old.zip> [--data <app-data.tar>]]` | Guided module install or upgrade with host backup, reboot wait, profile reminder and rollback to the app data from before the upgrade. |
| `./tools/kernelsu/upbox_recents/build-module.sh <apk>` | Builds `out/upbox-recents-ksu-module.zip` with APK-derived version metadata. |

## Documentation

| Document | Contents |
| --- | --- |
| [docs/features.md](docs/features.md) | Complete feature guide (Recents, gestures, drawer, search, styling, backups, privacy, fonts). |
| [docs/development.md](docs/development.md) | Architecture, local setup, patch stack, release process, emulator and CI. |
| [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) | Root-only Android 16 Recents module: build, install, live status, verification and recovery. |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct Boot fix for Recents before first unlock. |
| [docs/quickswitch.md](docs/quickswitch.md) | Android 16 QuickSwitch research and rollback background. |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Audit of Google dependencies and de-Googling status. |
| [docs/upstream-drift.md](docs/upstream-drift.md) | Upstream 16-dev drift report: pinned vs newest commit, patch compatibility and rebase effort. |
| [art/icon/README.md](art/icon/README.md) | Pixel-art app icon source and regeneration workflow. |

## Credits & License

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair) (GPL-3.0; the pinned upstream checkout's `LICENSE.txt` carries Apache-2.0 for the Lawnchair/Launcher3 base).
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher) (GPL-3.0-or-later; source of home-screen gestures and backup/restore).
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2 (MIT; see `overlay/upbox/third_party/pixelarticons/README.md`).
- **Fontsource:** [fontsource.org](https://fontsource.org) (downloaded fonts remain under their respective upstream licenses, mostly SIL OFL 1.1).
- **Repository license:** Overlay and patches follow Lawnchair's license terms unless a file states otherwise.
