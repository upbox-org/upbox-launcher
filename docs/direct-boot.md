# Direct Boot: crash loop as Recents provider before first unlock

**Root-only prerequisite:** there is no non-root way to make Wobblechair the Recents provider on
Android. This behavior applies to the root-installed standalone
[`upbox_recents`](../tools/kernelsu/upbox_recents/README.md) module (KernelSU-Next or a
Magisk-compatible root module setup, with a working Magic Mount-rs metamodule on KernelSU-Next)
and the signed Wobblechair APK it mounts.

## Cause

When Wobblechair is the system Recents provider (installed as a systemless priv-app by the root-only `upbox_recents` module), the framework binds `com.android.quickstep.TouchInteractionService` after every boot while the user is still locked. The service is `directBootAware`, so the system starts the launcher process and `app.lawnchair.LawnchairApp.onCreate` before the first unlock.

Upstream Launcher3/Lawnchair already handles this: `MainProcessInitializer`
defers `PreferenceManager` creation with `LockedUserState.runOnUserUnlocked`, and
`TouchInteractionService` keeps CE-dependent work in `onUserUnlocked()`.
Lawnchair also keeps the foldable display-state cache in device-protected
storage and guards `getWindowCornerRadius` with `getPrefsIfUnlocked`.

Wobblechair's `upbox` hooks bypassed those guards in `LawnchairApp.onCreate`:

- `StyleHooks.install` / `StyleRepository.install` registered a preference
  listener on `LauncherFiles.SHARED_PREFERENCES_KEY` (credential encrypted
  SharedPreferences).
- `UpboxDrawerOrgHooks.install` registered another listener on the same
  credential-encrypted SharedPreferences.
- `UpboxDataHooks.install` / `AutoBackupManager.install` read credential-
  encrypted SharedPreferences, opened Lawnchair's `PreferenceManager2` DataStore,
  watched the database and files directories, and read the backup status file.

The first access throws
`IllegalStateException: SharedPreferences in credential encrypted storage are
not available until after user (id 0) is unlocked`, so the application process
dies and the system binds the Recents service again until unlock.

Three additional startup paths also touched credential-encrypted files before
unlock. They did not throw the SharedPreferences exception, but are deferred for
the same reason:

- `LawnchairApp.scheduleBaselineProfileInstall` runs `ProfileInstaller`, which
  reads and writes files in `Context.filesDir`.
- `LawnchairBugReporter.INSTANCE.get` creates and prunes logs in `cacheDir`.
- `MainProcessInitializer.init` points `FileLog` at `filesDir`, so log writes
  from locked startup target CE storage.

## Fix

The fix reuses Launcher3's existing `LockedUserState.runOnUserUnlocked`: while
locked it registers for `ACTION_USER_UNLOCKED` (already handled by Launcher3's
`SimpleBroadcastReceiver`) and runs the deferred init on the main thread once
the user unlocks; if the user is already unlocked, it runs immediately. No
preference data was moved or migrated to device-protected storage.

### Changed files

| File | Change |
| --- | --- |
| `overlay/upbox/src/app/upbox/style/StyleRepository.kt` | Defers the CE SharedPreferences change listener in `install()` until unlock. |
| `overlay/upbox/src/app/upbox/data/AutoBackupManager.kt` | Defers the complete `install()` (prefs listener, DataStore observer, file watchers and pending status recovery) until unlock. |
| `overlay/upbox/src/com/android/launcher3/allapps/UpboxDrawerOrgHooks.java` | Defers the CE SharedPreferences change listener in `install()` until unlock. |
| `patches/1500-direct-boot.patch` | Defers `scheduleBaselineProfileInstall()` in `LawnchairApp.kt`, `LawnchairBugReporter` in `LawnchairProcessInitializer.kt`, and `FileLog.setDir()` in `MainProcessInitializer.java` until unlock (marked `upbox:`). |
| `patches/BUDGETS` | Adds the `1500`–`1599` `directboot` patch range. |
| `docs/development.md`, `README.md` | Record the new patch range, hooks and document link. |

### Manifest check

In the Quickstep manifest,
`quickstep/AndroidManifest.xml` declares
`android:directBootAware="true"` on `com.android.quickstep.TouchInteractionService`
only, exactly as upstream Quickstep (the merged manifest also carries the
untouched AndroidX Room `MultiInstanceInvalidationService` from its library).
No `directBootAware` flag was added or changed; the launcher application and
activities stay non-direct-boot-aware.

### TouchInteractionService audit

`TouchInteractionService.onCreate` was checked against upstream Launcher3
handling: its CE-dependent initialization is already queued through
`LockedUserState.runOnUserUnlocked(mUserUnlockedRunnable)` and runs in
`onUserUnlocked()`. The constructors reachable from `onCreate` only use system
services/settings or device-protected storage (`DisplayController` reads the
device-protected `TASKBAR_PINNING` item, `LawnchairWindowManagerProxy` uses
device-protected `lc_display_states`). Binder callbacks and input handling that
need CE state are guarded by `LockedUserState.isUserUnlocked` (for example
`ActivityPreloadUtil.preloadOverviewForTIS`, `onInputEvent`,
`onConfigurationChanged`, `resetHomeBounceSeenOnQuickstepEnabledFirstTime`). No
change to upstream Quickstep files was needed.

## Emulator test

On the `upbox-recents` AVD with the `/system_ext` system copy, run:

```bash
scripts/emu-directboot.sh
```

The script sets a PIN, reboots without unlocking, requires user 0 to be `RUNNING_LOCKED` with a live
`app.lawnchair.upbox` process and no `app.lawnchair.upbox` entry in `logcat -b crash`, then unlocks
with the PIN, checks the launcher and Overview, and clears the PIN. It prints PASS/FAIL lines and
exits nonzero when the proof is void.

## Manual on-device test (only Dennis can verify)

Direct Boot cannot be proven by a green build or by tests on an unlocked
device. Install or update the signed Wobblechair APK through the root-only
[`upbox_recents`](../tools/kernelsu/upbox_recents/README.md) module, confirm it
is the active Recents provider on the device (root access is mandatory; there
is no non-root method), then:

```bash
adb reboot
# do NOT unlock the phone; wait 60 s
adb shell "dumpsys dropbox" | grep "$(date +%Y-%m-%d) " | tail -10
```

PASS:

- After the last `SYSTEM_BOOT` entry there is no new `system_app_crash` entry
  naming `app.lawnchair.upbox` / `LawnchairApp` (the 60 s wait covers the
  interval in which TouchInteractionService used to crash-loop).
- After unlocking, the Recents gesture works and Recents starts promptly.

If a crash appears, capture the stack trace from the dropbox entry and logcat
filtered for `LawnchairApp` / `TouchInteractionService` before retrying.
