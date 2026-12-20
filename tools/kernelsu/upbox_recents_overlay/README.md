# Wobblechair Recents Overlay KernelSU module

Combined successor: [upbox_recents](../upbox_recents/README.md) replaces QuickSwitch plus this module with one standalone module.

KernelSU-Next module `upbox_recents_overlay` (version v0.1, versionCode 1, see `module.prop`) that
provides the QuickSwitch static RRO on `/product/overlay` without Magic Mount.

## Purpose and root cause

Wobblechair (`app.lawnchair.upbox`) is the Recents provider on Dennis' Fairphone 6 (iodeOS, Android
16, KernelSU-Next LKM, Magic Mount-rs metamodule, NeoZygisk). QuickSwitch supplies a static RRO
(`QuickSwitchOverlay.apk`) with `config_recentsComponentName` set to
`app.lawnchair.upbox/com.android.quickstep.RecentsActivity`.

The failure chain:

1. QuickSwitch placed `QuickSwitchOverlay.apk` under `/product/overlay` through Magic Mount.
2. KernelSU unmounts module mounts for non-root apps by default ("Umount modules").
3. When Zygote forked app processes, opening `/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk`
   failed with `No such file or directory`, ending in
   `JNI FatalError called: (zygote) Failed open(...)` and a native crash wave across all apps.

Fabricated overlays are not a workaround:

- `cmd overlay fabricate` always registers the overlay as `com.android.shell`, and OverlayManagerService
  deletes shell-owned fabricated overlays at boot.
- A root-registered fabricated overlay owned by `app.lawnchair.upbox` survives reboots, but
  `MANAGE_ACTIVITY_TASKS` has protection level `signature|recents`. It is granted only to the package
  known as the Recents provider when permissions are computed at boot, which happens before the
  fabricated overlay applies. `TouchInteractionService` then crashes with `SecurityException`
  (`getRootTaskInfo`).

Solution: `post-fs-data.sh` copies `/product/overlay` into a tmpfs, adds
`QuickSwitchOverlay/QuickSwitchOverlay.apk` with SELinux context `u:object_r:system_file:s0`, and bind
mounts the tmpfs over `/product/overlay`. The bind mount is not on Magic Mount's `try_umount` list, so
the path remains visible in every app process even with "Umount modules" enabled. Verified on device:
overlay mounted, overlay lookup shows Wobblechair, `MANAGE_ACTIVITY_TASKS` granted, no native crash
wave, recents work.

`QuickSwitchOverlay.apk` is intentionally not tracked in this repository.

## Requirements

- KernelSU-Next with a custom app profile for `app.lawnchair.upbox` with "Umount modules" turned off.
- Magic Mount-rs metamodule (Magic Mount).
- QuickSwitch installed for its priv-app copy and privapp permissions only. Its own overlay directory
  must be removed from the QuickSwitch module so QuickSwitch does not mount `/product/overlay`.
- Nothing else may mount `/product/overlay`. In particular, do not leave another module or script that
  supplies `/product/overlay` through Magic Mount.
- A `QuickSwitchOverlay.apk` built for `app.lawnchair.upbox/com.android.quickstep.RecentsActivity`,
  copied into the module directory on the device.

## Install via adb

Keep a local copy of `QuickSwitchOverlay.apk` and run from the repository root. Run the commands in
order.

```bash
# 1. Reset and create a staging directory writable by the adb shell user.
adb shell 'rm -rf /data/local/tmp/upbox_recents_overlay && mkdir -p /data/local/tmp/upbox_recents_overlay'

# 2. Stage module.prop and post-fs-data.sh from the repository.
adb push tools/kernelsu/upbox_recents_overlay/module.prop /data/local/tmp/upbox_recents_overlay/module.prop
adb push tools/kernelsu/upbox_recents_overlay/post-fs-data.sh /data/local/tmp/upbox_recents_overlay/post-fs-data.sh

# 3. Stage the overlay APK from your local copy.
adb push QuickSwitchOverlay.apk /data/local/tmp/upbox_recents_overlay/QuickSwitchOverlay.apk

# 4. Install the module directory as root with correct ownership and permissions.
adb shell 'su -c "mkdir -p /data/adb/modules/upbox_recents_overlay && cp /data/local/tmp/upbox_recents_overlay/module.prop /data/local/tmp/upbox_recents_overlay/post-fs-data.sh /data/local/tmp/upbox_recents_overlay/QuickSwitchOverlay.apk /data/adb/modules/upbox_recents_overlay/ && chown -R 0:0 /data/adb/modules/upbox_recents_overlay && chmod 0644 /data/adb/modules/upbox_recents_overlay/module.prop /data/adb/modules/upbox_recents_overlay/QuickSwitchOverlay.apk && chmod 0755 /data/adb/modules/upbox_recents_overlay/post-fs-data.sh"'

# 5. Remove the staging files.
adb shell 'rm -rf /data/local/tmp/upbox_recents_overlay'

# 6. Reboot so post-fs-data.sh runs during boot.
adb shell 'su -c reboot'
```

Command explanations:

1. `/data/local/tmp` is writable by the shell user, while `/data/adb/modules` is root-only. Clearing
   the staging directory avoids stale files from an earlier install.
2. `module.prop` identifies the module and version to KernelSU-Next. `post-fs-data.sh` is the boot
   script that creates and bind mounts the overlay path.
3. The APK is not in this repository and must be supplied from the device's copy of the QuickSwitch
   overlay.
4. KernelSU-Next loads modules from `/data/adb/modules/<id>`. The directory and files must be owned by
   root, `post-fs-data.sh` must be executable, and the APK and metadata are readable by root.
5. The staged copies are no longer needed after installation.
6. `post-fs-data.sh` runs in the post-fs-data boot stage, so the bind mount only appears after a reboot.

Before rebooting, open KernelSU-Next Manager, open the custom app profile for `app.lawnchair.upbox`,
and turn "Umount modules" off. KernelSU applies the profile on the next start of the app; without it
Wobblechair may not see the module mount.

Also confirm QuickSwitch is installed without its own overlay directory and that no other module
provides `/product/overlay`. QuickSwitch must stay installed for its priv-app copy and privapp
permissions, but its overlay directory (the one containing `QuickSwitchOverlay.apk`) must be moved out
of the QuickSwitch module directory.

## Verification

Run these checks after the reboot. Each check has a PASS and FAIL marker.

```bash
# 1. Module log: shows the mount result and the bind-mounted APK.
adb shell 'su -c "cat /data/adb/modules/upbox_recents_overlay/upbox-recents.log"'
# PASS: "PASS: overlay eingebunden" and a "QuickSwitchOverlay.apk" line from ls -lZ.
# FAIL: log missing, or a "FAIL: ..." or "SKIP: ..." line.

# 2. Overlay lookup: reads the framework string through the active overlay.
adb shell cmd overlay lookup android android:string/config_recentsComponentName
# PASS: app.lawnchair.upbox/com.android.quickstep.RecentsActivity
# FAIL: any other component or an error.

# 3. Permission check: MANAGE_ACTIVITY_TASKS must be granted to Wobblechair.
adb shell dumpsys package app.lawnchair.upbox | grep 'MANAGE_ACTIVITY_TASKS: granted'
# PASS: the line contains granted=true.
# FAIL: granted=false or no line.

# 4. Native crash check: look for the old Zygote fatal open error.
adb shell 'su -c "dumpsys dropbox --print native_crash"' | grep -c 'Failed open(/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk)' || true
# PASS: 0, and no fresh zygote native_crash entries after this boot.
# FAIL: 1 or more, or fresh native_crash entries for zygote after this boot.
```

## Rescue

All rescue paths take effect at boot time or require a reboot unless noted.

Disable the module with the KernelSU disable file:

```bash
adb shell 'su -c "touch /data/adb/modules/upbox_recents_overlay/disable"'
adb shell 'su -c reboot'
# Re-enable later:
adb shell 'su -c "rm /data/adb/modules/upbox_recents_overlay/disable"'
adb shell 'su -c reboot'
```

A `disable` file in the module directory makes KernelSU-Next skip the module at boot. This leaves
`/product/overlay` untouched by this module.

Kill switch (script exits before creating or mounting anything):

```bash
adb shell 'su -c "touch /data/local/tmp/upbox-recents-off"'
adb shell 'su -c reboot'
# Re-enable later:
adb shell 'su -c "rm /data/local/tmp/upbox-recents-off"'
adb shell 'su -c reboot'
```

If `/data/local/tmp/upbox-recents-off` exists, `post-fs-data.sh` logs `SKIP: kill switch` and exits 0
before any tmpfs or bind mount. The kill switch is checked at boot, so a reboot is required.

KernelSU safe mode:

- Hold or press volume down during boot to enter KernelSU safe mode, which boots without modules.
- Then create `/data/adb/modules/upbox_recents_overlay/disable` or
  `/data/local/tmp/upbox-recents-off` (or remove the module directory), and reboot normally.

## Warnings

- Do not let QuickSwitch regenerate its overlay. Do not rerun the QuickSwitch switch script (or reset)
  on this device while using this module. QuickSwitch would recreate its own overlay under
  `/product/overlay` through Magic Mount, conflicting with this bind mount and reintroducing the
  crash chain. QuickSwitch stays installed only for priv-app and privapp permissions.
- `QuickSwitchOverlay.apk` hardcodes the package and activity
  (`app.lawnchair.upbox/com.android.quickstep.RecentsActivity`). A rename of the package name or of
  `RecentsActivity` requires a new overlay APK; the existing APK will point at the wrong component.
- Keep a copy of `QuickSwitchOverlay.apk` outside the repository. It is intentionally not committed.

## Shellcheck

`sh -n tools/kernelsu/upbox_recents_overlay/post-fs-data.sh` passes.

`shellcheck` reports only SC2046 at lines 22 and 36 (`set -- $(ls -Zd ...)`) for unquoted
command substitution. The word splitting is intentional: the script uses the first word of `ls -Zd`
output as the SELinux context. The script was left unchanged because there is no runtime bug.
