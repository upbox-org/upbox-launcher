# Wobblechair

An independent, de-Googled fork of [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev for Android.

Not affiliated with or endorsed by the Lawnchair or Android projects. Most of the code is AI-generated; changes are reviewed and tested on a real device (Android 16, iodeOS with microG) before release.

Deutsche Version: [README.de.md](README.de.md)

| Home | Folder | Recents | App drawer |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/en/home-dark.webp" alt="Wobblechair home screen in dark theme with three folders, four apps and a four-icon dock on a pixel-art night street" width="220"> | <img src="docs/screenshots/en/folder-open-dark.webp" alt="Open folder in dark theme with nine apps in a rounded rectangle with a thin cyan border over the home screen wallpaper" width="220"> | <img src="docs/screenshots/en/recents-standard-dark.webp" alt="Standard Recents screen with the map card centred, memory info pill, four quick actions and a quick strip with number badges and a padlock" width="220"> | <img src="docs/screenshots/en/drawer-dark.webp" alt="App drawer in dark theme with bottom search bar, All, Personal, Work and Media tabs, and a four-column app grid" width="220"> |

## Contents

- [What Wobblechair adds to Lawnchair](#what-wobblechair-adds-to-lawnchair)
  - [Recents](#recents)
  - [Folders and badges](#folders-and-badges)
  - [App drawer and search](#app-drawer-and-search)
  - [Gestures and swipe-up actions](#gestures-and-swipe-up-actions)
  - [Icons and fonts](#icons-and-fonts)
  - [Backups and privacy](#backups-and-privacy)
  - [No Google by default](#no-google-by-default)
- [Compared with Lawnchair](#compared-with-lawnchair)
- [Installation](#installation)
- [Recents Provider (Root Required)](#recents-provider-root-required)
- [Device check and upgrade](#device-check-and-upgrade)
- [Building Locally](#building-locally)
- [Documentation](#documentation)
- [Credits & License](#credits--license)

## What Wobblechair adds to Lawnchair

**Release status:** [v0.2.0](https://github.com/upbox-org/upbox-launcher/releases/tag/v0.2.0) is the latest published release. Features marked **(0.3.0)** are only in the current development version `0.3.0-dev`. No release date is announced.

### Recents

Root access is required to replace the Android Recents screen.

| Custom background | Miniature grid | Search | Sort |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/en/recents-background-dark.webp" alt="Recents screen with a blurred pink valley wallpaper and six loaded app cards" width="220"> | <img src="docs/screenshots/en/recents-grid-dark.webp" alt="Miniature grid filling the screen with eight loaded app cards and readable titles" width="220"> | <img src="docs/screenshots/en/recents-search-dark.webp" alt="Recents search for cal with the three matching cards Calculator++, Calculator and Calendar" width="220"> | <img src="docs/screenshots/en/recents-sort-dark.webp" alt="Open sort menu with Newest first and its blue arrow, A to Z and Locked first above the miniature grid" width="220"> |

- **Layouts (0.3.0):** Standard plus several experimental views, for example the miniature grid.
- **Own background:** use your own picture with optional blur. **Info bar (0.3.0):** free memory and open apps.
- **Quick strip:** off by default; notification dots or numbers optional in three sizes; padlock on locked apps. **(0.3.0)**
- **Search and sort (0.3.0):** find an open app by part of its name, and sort the cards by last use, name or lock, each in both directions. Off by default; turn it on with **Settings > Recents screen > Layout & views > Show search & sort bar**.
- **Reach (0.3.0):** use one-handed reach and swipe down for card actions.

More: [Recents screen and provider status](docs/features.md#recents-screen-and-provider-status)

### Folders and badges

Folders, badges and labels can all be styled to match your home screen.

| Folder style (light) | Notification badges (light) |
| :---: | :---: |
| <img src="docs/screenshots/en/folder-style-light.webp" alt="Folder style settings in light theme with live preview of a closed squircle folder and an open rounded rectangle folder" width="300"> | <img src="docs/screenshots/en/badges-light.webp" alt="Notification badges settings in light theme with live preview of pill badges showing 12 on light and dark backgrounds" width="300"> |

- **Folder style:** closed and opened folders get their own shape, colour, border and preview.
- **Preview and labels:** grid, stack or first app only; folder and dock labels can be hidden.
- **Notification badges:** show a dot or a number in different shapes and colours.
- **Work profile badge:** stock, icon, dot, ring or your own tinted picture.

More: [Folder and badge styling](docs/features.md#folder-and-notification-badge-styling)

### App drawer and search

Find apps your way with a bottom search bar, custom tabs and extra search results; the button to pause work apps is optional and off by default **(0.3.0)**.

| Unit conversion | Nextcloud files |
| :---: | :---: |
| <img src="docs/screenshots/en/search-conversion-dark.webp" alt="Drawer search for 5 mi in km showing the conversion 8.04672 km along with Brave web suggestions" width="220"> | <img src="docs/screenshots/en/search-nextcloud-dark.webp" alt="Drawer search for trip showing three own files from Nextcloud: Trip plan 2027.ods, Packing list trip.md and Trip costs.pdf" width="220"> |

- **Bottom search bar:** pill or transparent background (0.3.0); the Personal and Work tabs stay at the top while scrolling.
- **Tags and tabs:** group apps with tags, add your own tabs and mix Personal and Work.
- **Extra search (off by default):** app tags, unit and currency conversion, calendar events and your own Nextcloud files.
- **Cleaner menus:** popup menus stay inside the screen and sheets stay above the keyboard.

More: [App drawer and search](docs/features.md#app-drawer-search-bar)

### Gestures and swipe-up actions

Set what your home screen and icons do when you swipe, tap, pinch or rotate.

| Gestures | Per-icon webhook editor |
| :---: | :---: |
| <img src="docs/screenshots/en/gestures-dark.webp" alt="Gestures settings page with swipe up, swipe down, swipe left, swipe right and double tap actions assigned" width="220"> | <img src="docs/screenshots/en/swipe-webhook-dark.webp" alt="Webhook editor for a per-icon swipe-up action with name Good night, example.org URL, POST method and timeout" width="220"> |

- **13 gestures:** five from Lawnchair plus eight new swipes, double-tap swipes, pinch and rotate gestures.
- **Any action:** open an app, shortcut or web request, use a template or switch the work profile.
- **Per-icon swipe-up:** give each home or dock icon its own swipe-up action and optional arrow hint.
- **Tune it:** vibration, sensitivity, the arrow hint switch and a test area for gestures.

More: [Gestures](docs/features.md#gestures)

### Icons and fonts

Complete your icon pack and choose fonts without Google services.

| Fallback icons |
| :---: |
| <img src="docs/screenshots/en/fallback-icons-dark.webp" alt="Preview uncovered apps screen showing original and generated pixelated icons side by side" width="300"> |

- **Fallback icons:** off by default; Tinted, Tinted + pixelated or Monogram fill apps your icon pack misses.
- **Your choice wins:** a custom icon for one app still overrides the generated icon.
- **Pixelarticons:** 1,036 free icons included for badges, fallbacks and the icon picker.
- **Fonts:** the experimental font picker loads fonts from Fontsource without Google services.

More: [Fallback icons](docs/features.md#fallback-icons)

### Backups and privacy

Back up your setup and keep selected apps out of sight.

| Privacy screen settings |
| :---: |
| <img src="docs/screenshots/en/privacy-dark.webp" alt="Privacy screen for hidden apps settings with enabled toggle, search keyword field and gesture selector" width="300"> |

- **Manual backups:** save and restore fonts, wallpapers and custom icons; older Lawnchair backups still import.
- **Automatic backups:** off by default; choose a folder, delay and how many backups to keep.
- **Settings file:** export and import your settings with a preview before anything changes.
- **Privacy screen:** hide apps behind a keyword or gesture and your screen lock.

More: [Backups and privacy](docs/features.md#automatic-backups-settings-file-and-privacy-screen)

### No Google by default

Wobblechair works without Google apps or services.

- **Search:** Brave Search is the default for the search bar and drawer web results; Google remains selectable.
- **Any app store:** store links open your installed store, and download buttons disappear when no store exists.
- **Hidden Google modes:** At a Glance Google modes, the Google search bar and Lens disappear when Google apps are missing.
- **Fresh start:** new installs have no Google folder or Play Store shortcuts.

More: [No Google by default](docs/features.md#no-google-by-default)

## Compared with Lawnchair

| Area | Lawnchair | Wobblechair |
| --- | --- | --- |
| Recents | Stock cards, background opacity, quick actions, corner radius | Own layouts, info bar, quick strip and search (0.3.0); background (with root) |
| Gestures and swipe actions | Five home gestures, built-in actions, work-profile button | Eight more gestures, webhooks, templates, per-icon swipe-up actions |
| App drawer and search | Personal/Work tabs, hidden apps, app folders, on-device search | Bottom search bar, custom tabs and tags, extra search results |
| Folders and badges | Folder shape, colour and opacity, notification dots | Borders, preview styles, custom badge styles |
| Icons and fonts | Icon packs, themed icons, Google font provider | Fallback icons, 1,036 bundled icons, Fontsource without Google |
| Backups | Manual backup, Nova import | New backup format, automatic backups, JSON export and import |
| Privacy | Hidden apps list, hidden apps in search | Privacy screen with keyword or gesture and device authentication |
| Google by default | Google search, Play Store links, Google-only modes | Brave default, any app store, Google-only modes hidden |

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

The device check and install scripts come with 0.3.0 (currently `0.3.0-dev`); they are not in v0.2.0.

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

Wobblechair extends Lawnchair without changing the upstream repository: `upstream.lock` pins the base commit, new code lives in `overlay/` and `patches/` holds small `upbox:` hooks.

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
- **Screenshots:** Icons and wallpaper in the screenshots: Retro Mode - Icon Pack (Neon) by Moertel Pixel Art (Stefanie Grunwald), a paid app from [Google Play](https://play.google.com/store/apps/details?id=app.moertel.retro.iconpack.neon). It is not part of Wobblechair.
- **Repository license:** Overlay and patches follow Lawnchair's license terms unless a file states otherwise.
