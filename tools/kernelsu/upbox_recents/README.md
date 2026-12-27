# upbox_recents KernelSU-Next module

> **Root access via a KernelSU-Next or Magisk-compatible root module is strictly required, and there is no non-root way to make Wobblechair the Recents provider on Android.** Android protects `android.permission.MANAGE_ACTIVITY_TASKS` with the `signature|recents` protection level and grants it only at boot to the package named by `config_recentsComponentName`. A root module must supply the boot-time static resource overlay and the `system_ext/priv-app` Wobblechair copy; installing the APK alone, ADB commands or any non-root workaround cannot grant this. This standalone module does both under KernelSU-Next (tested with a working Magic Mount-rs metamodule; its scripts follow the standard KernelSU-Next and Magisk-compatible module layout).

Single standalone KernelSU-Next module for Wobblechair (`app.lawnchair.upbox`) as the Android 16
Recents provider. It replaces the QuickSwitch module plus the separate
`upbox_recents_overlay` workaround with one reproducible module zip.

## Device failure modes guarded by the module

These failure modes were observed on Dennis's Fairphone 6 (Android 16 / iodeOS):

- **`prot=signature|recents` requires the static overlay at boot.** On Android 16,
  `android.permission.MANAGE_ACTIVITY_TASKS` has protection level `signature|recents`
  (`prot=signature|recents`). The framework grants it at boot only to the package named by
  `config_recentsComponentName`. Without the static `QuickSwitchOverlay.apk` mounted at boot, only
  `com.android.launcher3` holds the grant and Wobblechair's `TouchInteractionService` crashes with
  `SecurityException: getRootTaskInfo() requires MANAGE_ACTIVITY_TASKS`. A fabricated overlay created
  after boot cannot supply the boot-time grant.
- **Stale kill switch cleared on explicit reinstall.** A leftover
  `/data/local/tmp/upbox-recents-off` made `post-fs-data.sh` log `SKIP` and skip mounting the overlay
  even after reinstalling the module. `customize.sh` deletes that file during module installation and
  prints a `ui_print` notice. Creating the kill switch again after installation still works for
  rescue and disables the overlay on the next boot.
- **Legacy fabricated overlay cleanup.** A leftover legacy fabricated overlay
  `app.lawnchair.upbox:UpboxRecents` (a `.frro` overlay) made `cmd overlay lookup` appear correct
  after boot without satisfying the boot-time `signature|recents` grant. `service.sh` waits for
  `sys.boot_completed=1`; when the static overlay APK is mounted and the legacy overlay is enabled,
  it runs `cmd overlay disable app.lawnchair.upbox:UpboxRecents` and appends a result line to
  `upbox-recents.log`.
- **`UPDATED_SYSTEM_APP` shadow warning.** A previous `/data/app/` user install with the same
  `versionCode` can shadow `/system_ext/priv-app/Wobblechair/Wobblechair.apk` as an
  `UPDATED_SYSTEM_APP`. `customize.sh` checks `pm path app.lawnchair.upbox` for `/data/app/` and
  prints a warning. It deliberately does not run `pm uninstall-system-updates` automatically because
  that can lose Wobblechair data. Back up Wobblechair first, then run
  `su -c 'pm uninstall-system-updates app.lawnchair.upbox'` and reboot. `verify-device.sh` checks
  `codePath` and the package paths.
- **Old version after a module update.** PackageManager keeps parsed manifests in
  `/data/system/package_cache/*/Wobblechair-*` and reuses an entry while the package directory is
  older than the cache file. The module carries fixed 1980 mtimes, so after an update Android kept
  reporting the old version and ignored new manifest entries. On the first boot after a module
  install `post-fs-data.sh` deletes only the entries of `Wobblechair` and `QuickSwitchOverlay`.
- **Update not compiled.** Android does not compile a replaced system app at boot, so Wobblechair ran
  with the status `run-from-apk-fallback`. `service.sh` compiles it once per module install.
- **`[x] xyz.paphonb.quickswitch.overlay` is our static overlay.**
  `overlay-src/AndroidManifest.xml` keeps the historical package name
  `xyz.paphonb.quickswitch.overlay` for the RRO compiled into this module. When
  `cmd overlay list android` shows `[x] xyz.paphonb.quickswitch.overlay`, that is this module's
  static overlay, not the removed QuickSwitch module. Do not disable or remove it.
- **Live status in `module.prop` and KernelSU Next Action button.** KernelSU Next reads
  `description=` from `/data/adb/modules/upbox_recents/module.prop` dynamically and runs
  `action.sh` when the module's Action button is tapped. `status.sh` atomically updates
  `description=` through a temporary file and preserves all other keys. `post-fs-data.sh` writes
  the kill-switch `[SKIP]` or overlay-mount `[ERR]` status, `service.sh` refreshes the complete
  probe result after boot, and `action.sh` reports the same state on demand without changing
  package, permission or overlay state.

## What the module does

- Compiles and signs `QuickSwitchOverlay.apk` from `overlay-src/`. The static RRO targets `android`
  and sets `config_recentsComponentName` to
  `app.lawnchair.upbox/com.android.quickstep.RecentsActivity` with priority `9999`.
- Bundles the signed Wobblechair APK as a systemless privileged app at
  `system/system_ext/priv-app/Wobblechair/Wobblechair.apk`.
- Derives the packaged `module.prop` `version=v<versionName>` and `versionCode=<versionCode>`
  from the bundled Wobblechair APK during the build, leaving the tracked `module.prop` untouched
  and preserving its `id`, `name`, `author` and `description`.
- Generates `system/system_ext/etc/permissions/privapp-permissions-app.lawnchair.upbox.xml` from the
  requested permissions in the supplied Wobblechair APK, and generates
  `system/system_ext/etc/sysconfig/hiddenapi-package-whitelist-app.lawnchair.upbox.xml`.
- Places `QuickSwitchOverlay.apk` in the module root, never under `system/product/overlay`.
  `post-fs-data.sh` copies `/product/overlay` into a tmpfs, adds
  `QuickSwitchOverlay/QuickSwitchOverlay.apk` with the copied SELinux context
  (`u:object_r:system_file:s0`), and bind mounts the tmpfs over `/product/overlay`. Magic Mount-rs
  does not put that bind mount on its umount list, so the overlay stays visible in every app process.
- Runs `customize.sh` during explicit module installation to clear a stale kill switch and warn
  about a leftover `quickswitch` module or a `/data/app/` `UPDATED_SYSTEM_APP` shadow. It never
  uninstalls system updates automatically.
- Runs `service.sh` after `sys.boot_completed=1` to disable a leftover legacy fabricated overlay
  `app.lawnchair.upbox:UpboxRecents` when the static overlay is mounted, probe the overlay mount,
  `MANAGE_ACTIVITY_TASKS: granted=true`, `pm path`, `codePath`, `UPDATED_SYSTEM_APP`, the static
  and legacy overlay states, and `TouchInteractionService` (`isDefaultHome` and
  `homeAndOverviewSame`), log the results to `upbox-recents.log`, and refresh `module.prop`
  `description=`.
- Refreshes the package cache and compiles Wobblechair once per module install, see
  [First boot after an install](#first-boot-after-an-install).
- Ships `status.sh`, a shared POSIX sh helper that safely replaces `description=` in
  `$MODDIR/module.prop` using a temporary file and atomic rename while preserving every other key,
  probes the live device state, and formats the status lines.
- Ships executable `action.sh` for KernelSU Next's module Action button. It is non-destructive,
  prints the exact overlay, permission, `pm path`, `codePath`, `UPDATED_SYSTEM_APP`,
  `TouchInteractionService` and legacy overlay state, and refreshes `module.prop` `description=`.

### First boot after an install

A module install replaces the whole module directory. Two stamp files in
`/data/adb/modules/upbox_recents` therefore mark work that is needed only once per install. Every step
writes one line to `upbox-recents.log`, and none of them can stop the boot.

| Step | Script | Stamp | Log line |
| --- | --- | --- | --- |
| Delete `Wobblechair-*` and `QuickSwitchOverlay-*` in `/data/system/package_cache/*/`, before Android starts and also with the kill switch present | `post-fs-data.sh` | `.package-cache-refreshed` | `PASS: package cache refreshed, 2 entries deleted` |
| `pm compile -m speed -f app.lawnchair.upbox` in the background after `sys.boot_completed=1` | `service.sh` | `.compiled` | `PASS: compiled app.lawnchair.upbox, dexopt status=speed` |

Later boots log `INFO: package cache already refreshed for this module install` and
`INFO: already compiled for this module install`. A failed step logs `FAIL`, writes no stamp and runs
again on the next boot; the compile stops after three attempts per install
(`.compile-attempts`). While a `/data/app` update shadow is active the compile is skipped with `WARN`.
To repeat a step, delete its stamp and reboot.

### Live status and Action button

KernelSU Next reads the module description from `module.prop` dynamically and invokes `action.sh`
when the module card's Action button is tapped. `post-fs-data.sh` writes early failure states,
`service.sh` writes the complete post-boot state, and `action.sh` refreshes the same state on
demand. The concise `description=` values are:

- `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`
- `[WARN] Active, shadowed by /data/app update (backup + pm uninstall-system-updates)`
- `[SKIP] Kill switch /data/local/tmp/upbox-recents-off present`
- `[ERR] Overlay mount failed`
- `[ERR] MANAGE_ACTIVITY_TASKS not granted`

`post-fs-data.sh`, `service.sh` and `action.sh` all source `status.sh`, which replaces only the
`description=` line through `$MODDIR/module.prop.tmp.$$` followed by `mv -f`, so other keys such as
`id`, `name`, `version`, `versionCode` and `author` stay unchanged. Status precedence is: kill
switch, overlay mount, `MANAGE_ACTIVITY_TASKS` grant, `/data/app` shadow, then active OK.

### Partition paths on Android 16 and iodeOS

The QuickSwitch script documented in [docs/quickswitch.md](../../../docs/quickswitch.md) writes
`system/priv-app`, `system/etc/permissions` and `system/etc/sysconfig`. On the standard Android 16 and
iodeOS partition layout these files belong on the `system_ext` partition, which KernelSU-Next modules
expose through `system/system_ext/...` and Magic Mount-rs maps to `/system_ext/...`. PackageManager
scans `/system_ext/etc/permissions` and SystemConfig scans `/system_ext/etc/sysconfig` alongside the
`/system` paths. The module therefore uses:

- `system/system_ext/priv-app/Wobblechair/Wobblechair.apk`
- `system/system_ext/etc/permissions/privapp-permissions-app.lawnchair.upbox.xml`
- `system/system_ext/etc/sysconfig/hiddenapi-package-whitelist-app.lawnchair.upbox.xml`

## Requirements

- Root access via KernelSU-Next with a working Magic Mount-rs metamodule (the current and tested
  device setup) or a Magisk-compatible root module installation. There is no non-root alternative.
- A custom KernelSU-Next app profile for `app.lawnchair.upbox` with `Umount modules` turned off.
  Without that profile the systemless priv-app, permissions XMLs and overlay path may be hidden from
  the launcher process.
- A signed Wobblechair APK from this repository, for example `out/upbox-0437e04.apk` built with
  `./scripts/apply.sh` and `./scripts/build.sh`.
- Host build tools: Android SDK `aapt2` and `apksigner`, an Android platform `android.jar`, `bash`,
  `zip`, `unzip` and a JDK for `apksigner`. No binaries or keystores are committed to Git.
- Stock launcher installed and enabled as a fallback, and a current Wobblechair settings backup.

## Build the module zip

Run from the repository root:

```bash
./scripts/apply.sh
./scripts/build.sh
./tools/kernelsu/upbox_recents/build-module.sh out/upbox-0437e04.apk
```

The builder writes `out/upbox-recents-ksu-module.zip` by default (gitignored under `out/`; set
`UPBOX_MODULE_ZIP` to override the path for versioned output filenames) and prints PASS/FAIL
checks. It performs these steps:

1. Compiles `overlay-src/` with `aapt2`, links against the platform `android.jar`, signs it with
   `apksigner`, and verifies the signature, `config_recentsComponentName`, `targetPackage=android`,
   `isStatic=true` and `priority=9999`.
2. Reads `aapt2 dump permissions` from the supplied APK, verifies package `app.lawnchair.upbox` and
   `MANAGE_ACTIVITY_TASKS`, and writes the privapp allowlist and hidden-API whitelist XMLs.
3. Reads `aapt2 dump badging` from the supplied APK, validates a non-empty `versionName` without
   whitespace and a positive 32-bit integer `versionCode`, and generates the staged `module.prop`
   with `version=v<versionName>` and `versionCode=<versionCode>` (for example `version=v0.2.0-dev`
   and `versionCode=1700200100`). The tracked `module.prop` is never modified, and its `id`, `name`,
   `author` and `description` values are preserved.
4. Packages the staged module files with fixed timestamps and sorted entries, then checks zip
   integrity, required entries including `customize.sh`, `service.sh`, `action.sh` and `status.sh`,
   the verified overlay and script contents inside the zip, the exact APK-derived `version=` and
   `versionCode=` lines inside the packaged `module.prop`, and the absence of any
   `system/product/overlay` entry.

The overlay signing key is resolved in this order:

- `UPBOX_KEYSTORE_PROPERTIES`, or `~/.config/upbox-launcher/keystore.properties`, or
  `work/keystore.properties` (the repository release keystore).
- `~/.android/debug.keystore` with the standard Android debug alias.
- A local generated keystore at `out/upbox-recents-overlay.keystore` (gitignored).

Set `ANDROID_SDK_ROOT`, `ANDROID_HOME`, `AAPT2`, `APKSIGNER` or `ANDROID_JAR` if the SDK is installed
in a non-default location.

## Migration from QuickSwitch plus upbox_recents_overlay

Follow these steps on the host and device in order.

1. Back up Wobblechair settings and confirm the stock launcher is installed and can still be selected
   as the Home app. Keep the Wobblechair APK used for this migration.
2. Build the combined module from the current signed APK and inspect the zip listing:

   ```bash
   ./tools/kernelsu/upbox_recents/build-module.sh out/upbox-0437e04.apk
   unzip -l out/upbox-recents-ksu-module.zip
   ```

   The listing must contain `module.prop`, `post-fs-data.sh`, `customize.sh`, `service.sh`,
   `action.sh`, `status.sh`, `QuickSwitchOverlay.apk`, the
   `system/system_ext/priv-app/Wobblechair/Wobblechair.apk`, both XML files and both `META-INF`
   files. It must contain no `system/product/overlay` entry.

3. In KernelSU-Next Manager, open the custom app profile for `app.lawnchair.upbox` and turn
   `Umount modules` off. Apply the profile before the next launcher start or reboot.

4. Push the zip and replace the old two-module stack. The `ksud` commands mark the old modules for
   removal and install the new module for the next boot:

   ```bash
   adb push out/upbox-recents-ksu-module.zip /data/local/tmp/upbox-recents-ksu-module.zip

   adb shell "su -c 'ksud module list'"
   adb shell "su -c 'ksud module uninstall quickswitch'"
   adb shell "su -c 'ksud module uninstall upbox_recents_overlay'"
   adb shell "su -c 'rm -f /data/resource-cache/overlays.list'"
   adb shell su <<'EOF'
   find /data/resource-cache -name "*QuickSwitchOverlay*" -exec rm -rf {} +
   EOF
   adb shell "su -c 'ksud module install /data/local/tmp/upbox-recents-ksu-module.zip'"
   adb shell su -c reboot
   ```

   Skip the `ksud module uninstall` line for a module that is already absent. As an alternative use
   KernelSU-Next Manager: uninstall `quickswitch` and `upbox_recents_overlay`, install
   `out/upbox-recents-ksu-module.zip`, then reboot. Do not run the QuickSwitch script again. Keep both
   old modules removed so nothing else mounts `/product/overlay` or provides a second Wobblechair
   priv-app copy.

   During module installation `customize.sh` explicitly sets `0755` on `action.sh`,
   `post-fs-data.sh` and `service.sh` and `0644` on `status.sh`, so KernelSU-Next's extraction
   permissions cannot leave the Action button script non-executable. It also clears a stale
   `/data/local/tmp/upbox-recents-off` kill switch and prints a `ui_print` notice. It prints a
   warning if `/data/adb/modules/quickswitch` still exists (enabled or disabled), and a warning with
   the safe removal command if `pm path app.lawnchair.upbox` contains `/data/app/`.

5. After the reboot, run the verification block below. Then remove the staging file:

   ```bash
   adb shell rm -f /data/local/tmp/upbox-recents-ksu-module.zip
   ```

> **Warning: KernelSU-Next resets the app profile.** After `pm uninstall`, `pm uninstall-system-updates`, a downgrade or a reinstall, KernelSU-Next resets the `app.lawnchair.upbox` app profile and turns **Umount modules** back on.
>
> - **Symptom:** startup crash loop with `NullPointerException ... Resources.getConfiguration()` in `ConfigurationController.updateLocaleListFromAppContext`, because `/system_ext/priv-app/Wobblechair` is unmounted for the process.
> - **Recovery:** run `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1` (opens KernelSU-Next when Home is broken), set **Superuser > Wobblechair > Custom > Umount modules** to OFF, then run `adb shell am force-stop app.lawnchair.upbox`.
> - Do not install a regular `/data/app` APK over the module copy (creates an updated-system-app shadow); remove it with `adb shell pm uninstall-system-updates app.lawnchair.upbox`, then re-check the profile.

## KernelSU-Next custom profile

In KernelSU-Next Manager open the app profile for `app.lawnchair.upbox` and set `Umount modules` to
off. The launcher process must keep module mounts visible so it sees the system_ext priv-app copy,
the permission XMLs and the bind-mounted overlay path. The profile is applied when the app process
starts; reboot after changing it. Other apps can keep the default profile.

## Fix an `UPDATED_SYSTEM_APP` shadow

If `adb shell pm path app.lawnchair.upbox` prints `package:/data/app/...`, a user install with the
same `versionCode` shadows `/system_ext/priv-app/Wobblechair/Wobblechair.apk` as an
`UPDATED_SYSTEM_APP`. `customize.sh` warns during installation but does not run
`pm uninstall-system-updates` automatically because that can lose app data.

1. Back up Wobblechair (Settings > Backup and restore) and confirm the backup file exists.
2. Remove the update shadow manually and reboot:

   ```bash
   adb shell "su -c 'pm uninstall-system-updates app.lawnchair.upbox'"
   adb shell su -c reboot
   ```

3. Verify that `codePath=/system_ext/priv-app/Wobblechair`, that
   `pm path app.lawnchair.upbox` prints
   `package:/system_ext/priv-app/Wobblechair/Wobblechair.apk`, and that no `UPDATED_SYSTEM_APP`
   flag remains.

## Verification

On the host with one authorized adb device, run:

```bash
./tools/kernelsu/upbox_recents/verify-device.sh
./tools/kernelsu/upbox_recents/verify-device.sh out/upbox-0437e04.apk
```

`verify-device.sh` uses single-line `su -c` commands compatible with KernelSU-Next and exits 0 only
when all checks pass. Passing the optional local APK path enables the SHA-256 comparison and the
installed `module.prop` version/versionCode match check.

- (a) `/data/adb/modules/upbox_recents/upbox-recents.log` contains `PASS: overlay mounted`, has no
  kill-switch `SKIP` line,
  `/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk` is mounted, and
  `/data/local/tmp/upbox-recents-off` is absent.
- (b) `dumpsys package app.lawnchair.upbox` shows `MANAGE_ACTIVITY_TASKS: granted=true`.
- (c) `cmd overlay list android` shows `[x] xyz.paphonb.quickswitch.overlay` active and legacy
  `app.lawnchair.upbox:UpboxRecents` disabled or absent.
- (d) `codePath` is `/system_ext/priv-app/Wobblechair`, `pm path` has no `/data/app/` entry, and
  `dumpsys package` has no `UPDATED_SYSTEM_APP` flag.
- (e) Optional: the local APK passed as `$1` has the same SHA-256 as
  `/system_ext/priv-app/Wobblechair/Wobblechair.apk`, and its `versionName` and `versionCode` match
  the installed `module.prop` `version=v<versionName>` and `versionCode=<versionCode>`. Without an
  APK argument, the installed `module.prop` version values are reported without an APK comparison.
- (f) `dumpsys activity service app.lawnchair.upbox/com.android.quickstep.TouchInteractionService`
  reports both `isDefaultHome` and `homeAndOverviewSame`.
- (g) `action.sh` is executable (mode `0755`), `status.sh` is readable (mode `0644`), and
  `module.prop` `description=` reports
  `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`. A failing check prints both the
  test result and the installed mode for each script.

Manual checks after the migration reboot. Each check has a PASS and FAIL marker.

```bash
# 1. Overlay bind mount and visibility: module log, mounted path and SELinux context.
adb shell 'su -c "cat /data/adb/modules/upbox_recents/upbox-recents.log"'
adb shell 'su -c "ls -lZ /product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk"'
# PASS: log contains "PASS: overlay mounted"; ls shows QuickSwitchOverlay.apk with
#       u:object_r:system_file:s0.
# FAIL: log missing, contains "FAIL:", or contains "SKIP:".

# 2. Overlay visibility and active Recents component resource.
adb shell 'su -c "cmd overlay list android"' | grep -E 'quickswitch\.overlay|UpboxRecents'
adb shell cmd overlay lookup android android:string/config_recentsComponentName
# PASS: [x] xyz.paphonb.quickswitch.overlay is active, legacy
#       app.lawnchair.upbox:UpboxRecents is [ ] or absent, and lookup prints
#       app.lawnchair.upbox/com.android.quickstep.RecentsActivity.
# FAIL: static overlay missing or disabled, legacy overlay [x], or lookup prints another
#       component or an error.

# 3. Privileged task permission.
adb shell dumpsys package app.lawnchair.upbox | grep 'MANAGE_ACTIVITY_TASKS: granted'
# PASS: the output line contains granted=true.
# FAIL: granted=false or no line.

# 4. Active APK codePath and no UPDATED_SYSTEM_APP shadow.
adb shell dumpsys package app.lawnchair.upbox | grep -E 'codePath=|UPDATED_SYSTEM_APP'
adb shell pm path app.lawnchair.upbox
# PASS: codePath=/system_ext/priv-app/Wobblechair, no UPDATED_SYSTEM_APP flag, and pm path
#       prints package:/system_ext/priv-app/Wobblechair/Wobblechair.apk.
# FAIL: /data/app/ path or UPDATED_SYSTEM_APP flag.

# 5. No startup or Direct Boot crash for Wobblechair.
adb shell 'su -c "dumpsys dropbox --print system_app_crash"' | grep -nE 'app\.lawnchair\.upbox|LawnchairApp' || true
# PASS: no system_app_crash entry naming app.lawnchair.upbox or LawnchairApp after the
#       latest SYSTEM_BOOT (0 matches on a clean boot; older historical entries may exist).
# FAIL: a new system_app_crash entry after boot, or a crash before the first unlock.

# 6. TouchInteractionService state, dynamic module.prop status and Action button.
adb shell 'su -c "dumpsys activity service app.lawnchair.upbox/com.android.quickstep.TouchInteractionService"' | grep -E 'isDefaultHome|homeAndOverviewSame'
adb shell 'su -c "cat /data/adb/modules/upbox_recents/module.prop"' | grep '^description='
adb shell 'su -c "/data/adb/modules/upbox_recents/action.sh"'
# PASS: isDefaultHome and homeAndOverviewSame are present, module.prop description starts with
#       [OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted, and action.sh prints the
#       matching overlay, permission, pm path, TouchInteractionService and legacy overlay state.
# FAIL: TouchInteractionService dump has no values, description is stale or an error status,
#       or action.sh is not executable.
```

For the Direct Boot check from [docs/direct-boot.md](../../../docs/direct-boot.md), reboot and leave
the phone locked for 60 seconds, then confirm there is no new `system_app_crash` entry naming
`app.lawnchair.upbox` or `LawnchairApp` after the last `SYSTEM_BOOT` in `dumpsys dropbox`.

## Device health check and guided install

Two host scripts in [`scripts/`](../../../scripts) wrap the rooted device workflow and both respect
`ANDROID_SERIAL`.

### Read-only health check

Run [`scripts/device-check.sh`](../../../scripts/device-check.sh) to inspect one authorized device
without changing it:

```bash
ANDROID_SERIAL=<serial> ./scripts/device-check.sh
```

It prints `PASS`, `FAIL`, `WARN`, `SKIP` or `MANUAL` lines and exits 0 only when no check reports `FAIL`:

- device reachable through adb;
- `ksud` present and reachable through root (on the AOSP emulator without KernelSU-Next this is
  `SKIP`);
- `/data/adb/modules/upbox_recents` exists with no `disable` file and no
  `/data/local/tmp/upbox-recents-off` kill switch;
- `module.prop` `version=v<versionName>` and `versionCode=<versionCode>` match the installed
  `app.lawnchair.upbox` package; on a mismatch the check prints the likely cause and the command that
  deletes the stale package cache entries:
  `adb shell "su -c 'rm -f /data/system/package_cache/*/Wobblechair-* /data/system/package_cache/*/QuickSwitchOverlay-*'"`,
  followed by a reboot;
- the dexopt status is compiled (`speed` or `speed-profile`), otherwise `WARN`; right after a module
  install the compile can still be running;
- `dumpsys package app.lawnchair.upbox` reports a `codePath` under `/system_ext` and no
  `UPDATED_SYSTEM_APP` flag;
- `cmd overlay lookup android android:string/config_recentsComponentName` returns
  `app.lawnchair.upbox/com.android.quickstep.RecentsActivity`;
- `dumpsys package app.lawnchair.upbox` contains `MANAGE_ACTIVITY_TASKS: granted=true`;
- `/data/adb/modules/upbox_recents/upbox-recents.log` contains `PASS: overlay mounted`;
- `logcat -b crash -d` has no `app.lawnchair.upbox` entry since boot;
- KernelSU-Next `Umount modules` is OFF for `app.lawnchair.upbox`, read with the documented
  `ksud profile get app.lawnchair.upbox` command (prints JSON with `non_root.umount_modules`). If
  that command is unavailable or cannot be parsed, the check prints `MANUAL` with the exact menu
  path `KernelSU-Next Manager: Superuser > Wobblechair > Custom > Umount modules (OFF)`.

Checks that require `ksud` (module directory, version match, module log and `Umount modules`) print
`SKIP` on the emulator, where KernelSU-Next is not installed.

### Guided module install, upgrade and rollback

Run [`scripts/device-install.sh`](../../../scripts/device-install.sh) with a module zip:

```bash
./scripts/device-install.sh out/upbox-recents-ksu-module.zip
./scripts/device-install.sh out/upbox-recents-ksu-module.zip --rollback out/upbox-recents-old.zip
./scripts/device-install.sh out/upbox-recents-ksu-module.zip --rollback out/upbox-recents-old.zip \
    --data ~/wobblechair-backups/<date>/app-data.tar
```

The script shows its plan and asks `y/N` before changing anything:

1. Backs up `/data/data/app.lawnchair.upbox` (`databases`, `shared_prefs`, `files`) with root tar
   to `~/wobblechair-backups/<date>/` on the host. The directory also gets `manifest.txt`,
   `app-data.tar` and `app-data.tar.sha256`. `manifest.txt` records the mode, the installed zip, the
   version the data belongs to (`previous_version`, `previous_version_code`) and the device serial.
   The script refuses any backup path inside the repository, and it stops when the phone was not
   unlocked since the last boot, because the app data is still encrypted then.
2. Removes a stale `/data/local/tmp/upbox-recents-off` kill switch.
3. If a `/data/app` update shadow is detected (`pm path` under `/data/app/` or
   `UPDATED_SYSTEM_APP`), asks separately before running
   `pm uninstall-system-updates app.lawnchair.upbox`.
4. Pushes the zip to `/data/local/tmp/upbox-recents-install.zip` and runs
   `ksud module install /data/local/tmp/upbox-recents-install.zip`. On the emulator without
   KernelSU-Next this step prints `SKIP`.
5. Deletes the package cache entries of Wobblechair and `QuickSwitchOverlay`. Current modules do this
   themselves on the next boot, older rollback zips do not.
6. Reboots and waits for `sys.boot_completed=1`.
7. Prints the KernelSU-Next profile reset reminder with
   `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1` and the
   `Superuser > Wobblechair > Custom > Umount modules` fix path.
8. Runs `scripts/device-check.sh` and returns its exit status.

With `--rollback <old.zip>`, `<old.zip>` is installed instead of the positional `<module.zip>`
through the same steps, and compiled by the script if that module version does not do it itself.
The plan names the backup that will be offered for the app data:

- It is the newest backup that was made before an install or upgrade (`mode=install`) and whose data
  is not newer than `<old.zip>`. Backups of other devices, backups made by a rollback and damaged
  archives are ignored. Manifests written before `previous_version_code` existed are judged by the
  version of the backup before them; the plan then shows `inferred` or `data version unknown`.
- `--data <app-data.tar>` selects a backup yourself.
- Without a matching backup the app data stays as it is.

After the reboot the script asks separately `y/N`, waits for the first unlock and replaces
`databases`, `shared_prefs` and `files` completely, so nothing written by the newer version is left
over. Wobblechair is stopped during the swap, and owner and SELinux labels are fixed. The backup of
the newer data made in step 1 always stays on the host.

### Emulator test path

The scripts can be exercised on the dedicated `upbox-recents` AVD:

```bash
./scripts/emu-recents.sh setup
ANDROID_SERIAL=emulator-5558 ./scripts/device-check.sh
printf 'y\n' | ANDROID_SERIAL=emulator-5558 ./scripts/device-install.sh out/upbox-recents-ksu-module.zip
ANDROID_SERIAL=emulator-5558 ./scripts/device-install.sh out/upbox-recents-ksu-module.zip --rollback out/upbox-recents-ksu-module.zip
UPBOX_AVD=upbox-recents UPBOX_AVD_PORT=5558 ./scripts/emu.sh stop
```

On the emulator the backup, kill-switch removal, reboot wait, profile reminder, device check and
rollback restore confirmation run for real, while ksud-only checks and `ksud module install` print
`SKIP`. Shadow removal and the physical KernelSU-Next module/profile checks require the Fairphone 6.

## Update workflow

After building or receiving a new signed Wobblechair APK, rebuild the module from that exact APK and
reinstall it:

```bash
./scripts/apply.sh
./scripts/build.sh
./tools/kernelsu/upbox_recents/build-module.sh out/upbox-<shortsha>.apk

adb push out/upbox-recents-ksu-module.zip /data/local/tmp/upbox-recents-ksu-module.zip
adb shell "su -c 'ksud module install /data/local/tmp/upbox-recents-ksu-module.zip'"
adb shell su -c reboot
```

Alternatively use KernelSU-Next Manager to install `out/upbox-recents-ksu-module.zip` as an update.
On the first boot the module makes Android read the new version and compiles it in the background, see
[First boot after an install](#first-boot-after-an-install).
The builder refreshes the overlay, priv-app APK, permissions XML, hidden-API whitelist and
APK-derived `module.prop` `version`/`versionCode` from the new APK, so QuickSwitch does not need to
be reinstalled or rerun. Reinstalling the module also runs
`customize.sh`, which clears a stale kill switch and warns about a leftover `quickswitch` module or a
`/data/app/` `UPDATED_SYSTEM_APP` shadow. If an update changes the package name or the Recents
activity name, update `overlay-src/res/values/config.xml` and the expected package and component
values in `build-module.sh` before rebuilding. On the device, KernelSU Next shows the refreshed
`module.prop` description after boot; tapping the module's Action button runs `action.sh` to print
the current detail report and refresh `description=`. Run `verify-device.sh` after each update.

## Rescue paths

All rescue paths take effect at boot and need a reboot unless noted.

### 1. Disable the module

This disables the whole module, including the system_ext priv-app copy, XMLs and post-fs-data script:

```bash
adb shell "su -c 'ksud module disable upbox_recents'"
# Equivalent without ksud:
adb shell "su -c 'touch /data/adb/modules/upbox_recents/disable'"
adb shell su -c reboot
```

Re-enable later:

```bash
adb shell "su -c 'ksud module enable upbox_recents'"
# Or: adb shell "su -c 'rm /data/adb/modules/upbox_recents/disable'"
adb shell su -c reboot
```

### 2. Kill switch

The kill switch `/data/local/tmp/upbox-recents-off` only skips the overlay bind mount in
`post-fs-data.sh`: the systemless priv-app copy and permission XMLs stay mounted, and the framework
uses the stock Recents component. The disable file `/data/adb/modules/upbox_recents/disable`
disables the whole module. Delete any leftover kill switch before installing or re-enabling the
module; otherwise the log only shows `SKIP` (`customize.sh` clears it during an explicit reinstall).

```bash
adb shell "su -c 'touch /data/local/tmp/upbox-recents-off'"
adb shell su -c reboot
```

With the file present, the log shows `SKIP: kill switch /data/local/tmp/upbox-recents-off present`,
`module.prop` `description=` becomes
`[SKIP] Kill switch /data/local/tmp/upbox-recents-off present`, and the script exits 0 before
creating the tmpfs or bind mount. Creating the file after installation still works for rescue;
create it again after a reinstall (before the reboot) or disable the module if the overlay should
stay off. Re-enable later:

```bash
adb shell "su -c 'rm /data/local/tmp/upbox-recents-off'"
adb shell su -c reboot
```

### 3. KernelSU Safe Mode

If the phone does not boot normally, enter KernelSU-Next Safe Mode (hold or press volume down during
boot as prompted, typically three volume down presses) so modules are not loaded, then create the
disable file or remove the module. Reboot normally afterwards:

```bash
adb shell "su -c 'touch /data/adb/modules/upbox_recents/disable'"
# Or use the kill switch:
adb shell "su -c 'touch /data/local/tmp/upbox-recents-off'"
adb shell su -c reboot
```

In recovery you can also remove `/data/adb/modules/upbox_recents` directly. See the KernelSU rescue
guide at <https://kernelsu.org/guide/rescue-from-bootloop.html> for the underlying method.

## Files

| Path | Purpose |
| --- | --- |
| [module.prop](module.prop) | Module id `upbox_recents`, name, author and description; `build-module.sh` derives the packaged `version=v<versionName>` and `versionCode=<versionCode>` from the bundled Wobblechair APK without modifying this tracked file, and `description=` is refreshed at runtime with the live status. |
| [post-fs-data.sh](post-fs-data.sh) | Package cache refresh once per install, tmpfs bind mount for `/product/overlay`, SELinux context copy, kill switch, logging and early `[SKIP]`/`[ERR]` status update. |
| [customize.sh](customize.sh) | Install-time checks: sets script modes (`0755` action/post-fs-data/service, `0644` status), clears stale kill switch, warns about `quickswitch` and `/data/app/` `UPDATED_SYSTEM_APP` shadow. |
| [service.sh](service.sh) | Late-start script that disables the legacy fabricated overlay after boot, probes live state, logs results, refreshes `module.prop` `description=` and compiles Wobblechair once per install. |
| [action.sh](action.sh) | Executable KernelSU Next Action button handler: non-destructive status report for overlay, permission, `pm path`, `TouchInteractionService` and legacy overlay, plus `module.prop` refresh. |
| [status.sh](status.sh) | Shared POSIX sh helper for atomic `module.prop` `description=` updates, live probes, status formatting and the once-per-install package cache and compile steps. |
| [verify-device.sh](verify-device.sh) | Host adb verification script for log, kill switch, mount, permission, overlays, `codePath`, `TouchInteractionService`, Action button files, dynamic `module.prop` status and optional APK SHA-256 plus `module.prop` version/versionCode match. |
| [overlay-src/AndroidManifest.xml](overlay-src/AndroidManifest.xml) | Static RRO manifest targeting `android` with priority `9999` and package `xyz.paphonb.quickswitch.overlay`. |
| [overlay-src/res/values/config.xml](overlay-src/res/values/config.xml) | `config_recentsComponentName` resource value. |
| [build-module.sh](build-module.sh) | Reproducible module builder, APK `versionName`/`versionCode` derivation into `module.prop` and PASS/FAIL checks. |
| [scripts/device-check.sh](../../../scripts/device-check.sh) | Read-only host health check with PASS/FAIL/WARN/SKIP/MANUAL lines, ksud-only SKIP on the emulator and exit 0 only without FAIL. |
| [scripts/device-install.sh](../../../scripts/device-install.sh) | Guided host install, upgrade and rollback with host backup, shadow prompt, ksud install, reboot wait, profile reminder and explicit restore of the app data from before the upgrade. |
| [scripts/test-module-update.sh](../../../scripts/test-module-update.sh) | Stub tests for the per-install stamps, the health check hints, the backup choice and the restore; part of `scripts/test.sh`. |
| [README.md](README.md) | This document. |

The generated `out/upbox-recents-ksu-module.zip` and `out/upbox-recents-overlay.keystore` are
gitignored and must not be committed. The predecessor module is kept for reference at
[upbox_recents_overlay](../upbox_recents_overlay/README.md); it is superseded by this combined module.
