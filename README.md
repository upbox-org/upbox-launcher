# Wobblechair

A mostly vibe-coded Lawnchair fork. It works, mostly.

Most of the code is AI-generated; changes are reviewed and tested on a real device before release.

German version: [README.de.md](README.de.md)

## Why Wobblechair?

Wobblechair is a personal, de-Googled Lawnchair 16-dev overlay and patch stack built for daily use on Android 16 (tested on iodeOS with microG). Upstream Lawnchair stays untouched, so new upstream commits remain easy to pin and test, while the launcher works without proprietary Google services and adds the features below.

The goal is simple: a launcher that relies on nothing proprietary from Google, behaves the same on de-Googled devices, and keeps the patch surface small enough for routine upstream updates.

**Design goals**

- Rely on nothing proprietary from Google and behave the same with or without GMS.
- Keep the upstream Lawnchair tree untouched, with additions in `overlay/` and small marked hooks in `patches/`.
- Keep the patch surface small enough for routine upstream updates.
- Work on de-Googled ROMs and microG setups (project rule: every feature works without Google services).

**Added on top of Lawnchair 16-dev**

- **Work-profile badge**
  - Configurable style with 1,000+ Pixelarticons, dot, ring, stock or a custom image.
  - Colors with alpha, tinting, background toggle and searchable icon picker.
- **Gestures and actions**
  - 13 home-screen gestures ported from Fugueti Launcher.
  - App shortcuts, activities, intents and HTTP webhooks as gesture targets.
  - Per-icon swipe-up actions, folder cover mode and action templates.
- **App drawer**
  - Optional bottom search bar with pinned Personal/Work tabs.
  - App tags, custom tabs, tag management and a mixed personal/work list.
  - Popup menus that stay usable on small screens.
- **Folder and badge styling**
  - Nova-style folder shapes, colors, borders and preview styles.
  - Independent opened-folder shapes and per-folder label/preview options.
  - Configurable notification badge content, shapes, colors and borders.
- **Search**
  - App tags plus optional Nextcloud file search, offline unit conversion, ECB currency conversion and calendar results.
  - All extended result types default to off (stock Lawnchair behavior).
- **Fallback icons and fonts**
  - Optional generated fallback icons for apps missing from an icon pack (tinted, tinted + pixelated or monogram).
  - Google-free Fontsource font downloads with local cache.
- **Privacy and data**
  - Privacy screen for hidden apps with keyword or gesture entry and device authentication.
  - Automatic backups on change with retention and debounce.
  - JSON settings export/import with diff preview and credential filtering.
  - Optional bitweather Smartspace view replacing At a Glance on the first page.
- **Releases**
  - Signed APK releases with deterministic versionCodes.
  - Compatible with Obtainium updates and alpha, beta and rc pre-releases.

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

Wobblechair is developed and tested on Android 16 (iodeOS with microG) and requires Android 8.0 or newer (`minSdk` 26). The repository also includes a headless API 36 emulator workflow for visual checks; see [docs/development.md](docs/development.md#emulator).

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

## Documentation

| Document | Contents |
| --- | --- |
| [docs/features.md](docs/features.md) | Detailed feature manuals: gestures, swipe actions, app drawer, search, badges, folders, backups, privacy, fonts and bitweather. |
| [docs/development.md](docs/development.md) | Overlay and patch stack, requirements, local workflow, releases, upstream hook map, emulator, CI, secrets and app icon. |
| [docs/upbox/SMARTSPACE.md](docs/upbox/SMARTSPACE.md) | bitweather Smartspace upstream research and integration details. |
| [docs/upbox/BREEZY_INTENTS.md](docs/upbox/BREEZY_INTENTS.md) | Breezy Weather daily-forecast intent contract and verification. |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Google dependency audit and de-Googling status. |
| [docs/quickswitch.md](docs/quickswitch.md) | QuickSwitch recents provider research, rollback and Overview map on Android 16, background for the combined [upbox_recents module](tools/kernelsu/upbox_recents/README.md). |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct Boot fix for the Recents provider crash loop before first unlock, including the on-device test. |
| [art/icon/README.md](art/icon/README.md) | App icon pixel-art template, grid and regeneration workflow. |

Suggested reading paths:

- New install or feature question: start with [docs/features.md](docs/features.md).
- Building, patching or releasing: read [docs/development.md](docs/development.md).
- Recents provider on Android 16: see [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) and [docs/direct-boot.md](docs/direct-boot.md); background in [docs/quickswitch.md](docs/quickswitch.md).

## Recents provider

Wobblechair as Recents provider on Android 16 uses the single standalone KernelSU-Next module
[`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md), which replaces QuickSwitch
plus the earlier `upbox_recents_overlay` workaround. The module README covers the reproducible build,
migration from QuickSwitch + `upbox_recents_overlay`, the KernelSU-Next custom profile
(`Umount modules` off for `app.lawnchair.upbox`), verification, updates and rescue paths. Direct Boot
background and the on-device test are in [docs/direct-boot.md](docs/direct-boot.md); QuickSwitch
research and rollback history remain in [docs/quickswitch.md](docs/quickswitch.md).

## Credits and License

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair), GPL-3.0, which builds on Android's Launcher3. The pinned upstream checkout's `LICENSE.txt` carries the Apache License 2.0 for the Lawnchair/Launcher3 base.
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher), GPL-3.0-or-later; home-screen gestures and backup/restore are ported from it.
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2, MIT; origin and license text are in `overlay/upbox/third_party/pixelarticons/README.md`.
- **Fontsource:** [fontsource.org](https://fontsource.org); downloaded fonts remain under their respective upstream licenses, mostly SIL OFL 1.1.
- **Repository license:** the overlay and patches are provided under the same terms as Lawnchair unless a file says otherwise; see the upstream `LICENSE.txt` in the Lawnchair checkout in `work/`.

Wobblechair is an independent community fork and is not affiliated with or endorsed by the Lawnchair or Android projects.
