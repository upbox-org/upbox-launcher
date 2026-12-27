# Wobblechair as system Recents provider via QuickSwitch (Android 16)

> **Historical research and current status (2026-12-19):** QuickSwitch and the earlier `upbox_recents_overlay` workaround are superseded by the standalone [`upbox_recents`](../tools/kernelsu/upbox_recents/README.md) module. Making Wobblechair the Recents provider on Android strictly requires root access (KernelSU-Next with a working Magic Mount-rs metamodule, or a Magisk-compatible root module setup); there is no non-root way, because Android restricts `MANAGE_ACTIVITY_TASKS` to `signature|recents` and grants it at boot only through a static overlay plus a priv-app mount. The sections below remain as background research and rollback history; follow the module README for installation, live status, verification and rescue.

Date: 2026-12-16. Read-only research; no code or patch changes, nothing installed or flashed.

Scope: repo `/srv/projects/upbox-launcher` on `dev`; research base commit (before this documentation
commit) `HEAD == origin/dev == 78f68475a472871907da25abb78309509e252c2a`; clean tree before documentation;
git identity `upbox-org`; `./scripts/apply.sh` all PASS; fresh signed release APK built with
`./scripts/build.sh` (not installed on a device):

```text
$ ./scripts/build.sh
BUILD SUCCESSFUL in 9m 3s
PASS: APK written to /srv/projects/upbox-launcher/out/upbox-0437e04.apk
==> signer certificate SHA-256: 1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc
APK SHA-256: 4dd770e16ddb9031bc0cfd8acb869f8f042b6183b9f661c61b9e537e0be91ba8
```

Evidence labels used below:

- **verified (file:line)**: source line in the applied `work/` tree (upstream
  `0437e045599be0bccf5f5d79b06b4c80a1c71619` + overlay + patch stack after `./scripts/apply.sh`).
- **verified (APK)**: `aapt2`/`apkanalyzer`/`apksigner`/`unzip` output from the fresh
  `out/upbox-0437e04.apk` above.
- **public (URL)**: public QuickSwitch, Lawnchair, KernelSU/KernelSU-Next or Android documentation/source.
- **unknown**: not established by the available sources or by any test on Dennis's phone.

## Verdict at a glance

| # | Question | Verdict | Short reason |
| --- | --- | --- | --- |
| 1 | Build flavor includes Quickstep | **supported** | `build.sh` builds `assembleLawnWithQuickstepGithubRelease`; `withQuickstep` includes the Quickstep source sets and all `compatLib` modules; APK contains 941 defined `com.android.quickstep.*` classes. |
| 2 | Built APK manifest contract | **supported** | Package is `app.lawnchair.upbox`; `TouchInteractionService` has the Quickstep action and `STATUS_BAR_SERVICE`; `com.android.quickstep.RecentsActivity` and the `HOME` activity are present; QuickSwitch metadata says SDK 35–37 (includes Android 16 = API 36). |
| 3 | Package-name / hardcoded-value audit | **likely** | No hardcoded `app.lawnchair` self-check blocks `app.lawnchair.upbox`; two pre-existing risks found (`launcher_component` resolves to `null/...`; FeedBridge is disabled by `FLAG_SYSTEM` when systemized). |
| 4 | System-app detection | **supported** | `LawnchairApp` checks framework `config_recentsComponentName` == current `packageName` + `com.android.quickstep.RecentsActivity`, plus SDK 35..37. QuickSwitch's overlay+systemized priv-app copy supplies exactly that. Normal user app stays disabled. |
| 5 | QuickSwitch module facts | **likely** | `--ch` accepts an arbitrary installed package and hardcodes `/com.android.quickstep.RecentsActivity`, matching Wobblechair; public docs say adjust package name. Android 16 runtime and update behavior are **unknown** and need device tests. |
| 6 | Overview customization map | **supported** | Entry points located below. |

Overall: **likely supported**, not yet device-verified. Static contract, package handling and QuickSwitch
script behavior match; the remaining uncertainty is QuickSwitch itself on Android 16/iodeOS with
KernelSU-Next (including the KernelSU-Next metamodule requirement) and how updates to the systemized copy
behave.

## 1. Build flavor: `build.sh` and `build.yml`

- `scripts/build.sh:46` sets `task=${UPBOX_BUILD_TASK:-assembleLawnWithQuickstepGithubRelease}` and
  `scripts/build.sh:52` runs `./gradlew --max-workers=2 --console=plain "$task"`; the APK directory is
  `.../lawnWithQuickstepGithub/release` (`scripts/build.sh:55`). **[verified: scripts/build.sh:46,52,55]**
- `.github/workflows/build.yml:82` calls `./scripts/build.sh` with no flavor override, so CI uses the same
  `lawnWithQuickstepGithub` release variant (tag or manual dispatch). **[verified: .github/workflows/build.yml:79-82]**
- Flavor dimensions are `["app", "recents", "channel"]` **[verified: work/build.gradle:258]**. Product
  flavors: `lawn` (app), `withQuickstep` (recents), `github` (`applicationId 'app.lawnchair'`) **[verified:
  work/build.gradle:260-273]**. `defaultConfig` adds `applicationIdSuffix ".upbox"` **[verified:
  work/build.gradle:159]**, producing `app.lawnchair.upbox` in the built APK **[verified (APK):
  `aapt2 dump badging` → `package: name='app.lawnchair.upbox'`]**.
- `withQuickstep` is the real Quickstep build, not a stub: its source set adds
  `quickstep/res`, `quickstep/recents_ui_overrides/res`, `quickstep/src`, `quickstep/dagger`,
  `quickstep/recents_ui_overrides/src`, `quickstep/src_protolog`, and `quickstep/AndroidManifest.xml`
  **[verified: work/build.gradle:352-356]**. Dependencies include `compatLib` and every Android-version
  compat module up to `compatLibVBaklava` **[verified: work/build.gradle:414-422]**.
- The built APK contains 941 defined `com.android.quickstep.*` classes, including `RecentsActivity`,
  `TouchInteractionService`, `RecentsView`, `TaskView`, `ClearAllButton`, `LauncherRecentsView`,
  `FallbackRecentsView`, `TaskThumbnailView`, and Lawnchair's
  `app.lawnchair.overview.LawnchairOverviewActionsView` / `TaskOverlayFactoryImpl` **[verified (APK):
  `apkanalyzer dex packages --defined-only out/upbox-0437e04.apk`; `aapt2 dump xmltree`]**.
  `compatLib/README.md:1-24` explicitly says the compat layer is for replacing the Recents provider with
  QuickSwitch/Lawnstep and lists `compatLibVBaklava` for Android 16 **[verified: work/compatLib/README.md:1-24]**.
- Quickstep compatibility window for release builds is `35..37` (`quickstepMinSdk`/`quickstepMaxSdk`)
  **[verified: work/build.gradle:147-148,165-168]**; debug builds override it to `0..100000` **[verified:
  work/build.gradle:233-236]**. Android 16 is API level 36, inside the release range **[public:
  https://developer.android.com/about/versions/16; verified: APK metadata below]**.
- The APK is declared `minSdkVersion 26`, `targetSdkVersion 37`, `compileSdkVersion 37`, version
  `0.2.0-dev` / `1700200100` **[verified (APK): `aapt2 dump badging` / `aapt2 dump xmltree`]**.

## 2. Built APK manifest findings

Source manifests merged into the release APK: `quickstep/AndroidManifest-launcher.xml`,
`quickstep/AndroidManifest.xml`, `lawnchair/AndroidManifest.xml`, `AndroidManifest-common.xml`,
`github/AndroidManifest.xml`, `wmshell/AndroidManifest.xml`, plus library manifests.

### Package and SDK

```text
package="app.lawnchair.upbox"
versionCode=1700200100 versionName="0.2.0-dev"
minSdkVersion=26 targetSdkVersion=37
```

**[verified (APK): `aapt2 dump xmltree out/upbox-0437e04.apk --file AndroidManifest.xml`]**

### `TouchInteractionService` and Quickstep action

Compiled APK excerpt:

```xml
<service
    android:name="com.android.quickstep.TouchInteractionService"
    android:permission="android.permission.STATUS_BAR_SERVICE"
    android:directBootAware="true"
    android:exported="true">
    <intent-filter>
        <action android:name="android.intent.action.QUICKSTEP_SERVICE"/>
    </intent-filter>
</service>
```

**[verified (APK): `aapt2 dump xmltree`; source: work/quickstep/AndroidManifest.xml:73-80]**

### `RecentsActivity` (the only Recents activity)

Compiled APK excerpt (attributes shortened to the identifying ones):

```xml
<activity
    android:name="com.android.quickstep.RecentsActivity"
    android:excludeFromRecents="true"
    android:launchMode="singleTask"
    android:clearTaskOnLaunch="true"
    android:stateNotNeeded="true"
    android:theme="@style/LauncherTheme"
    android:screenOrientation="behind"
    android:taskAffinity=""/>
```

**[verified (APK): `aapt2 dump xmltree`; source: work/quickstep/AndroidManifest.xml:82-93]**

- There is no separate `app.lawnchair.RecentsActivity`; the only recents activity in the APK is
  `com.android.quickstep.RecentsActivity` **[verified (APK): activity list from `aapt2 dump xmltree`]**.
  In-home Overview is a view (`LauncherRecentsView`), not a second activity (section 6).
- The activity has no `android:exported` attribute and no `<intent-filter>`; the system starts it via the
  framework's `config_recentsComponentName` class name, not via an implicit intent **[verified (APK):
  manifest excerpt above]**.
- No permission is declared on this activity; `TouchInteractionService` carries
  `STATUS_BAR_SERVICE`. **[verified (APK): manifest excerpt above]**

### HOME activity

Compiled APK excerpt:

```xml
<activity
    android:name="app.lawnchair.LawnchairLauncher"
    android:exported="true"
    ...>
    <intent-filter>
        <action android:name="android.intent.action.MAIN"/>
        <action android:name="android.intent.action.SHOW_WORK_APPS"/>
        <action android:name="android.intent.action.ALL_APPS"/>
        <category android:name="android.intent.category.HOME"/>
        <category android:name="android.intent.category.DEFAULT"/>
        <category android:name="android.intent.category.MONKEY"/>
        <category android:name="android.intent.category.LAUNCHER_APP"/>
        <category android:name="android.intent.category.LAUNCHER"/>
    </intent-filter>
</activity>
```

**[verified (APK): `aapt2 dump xmltree`; source: work/quickstep/AndroidManifest-launcher.xml:53-75]**

QuickSwitch app-detection metadata in the compiled manifest:

```text
xyz.paphonb.quickstepswitcher.minSdk = 35
xyz.paphonb.quickstepswitcher.maxSdk = 37
```

**[verified (APK): `aapt2 dump xmltree`; source: work/lawnchair/AndroidManifest.xml:239-245 and
work/build.gradle:147-148,165-166]**

### Requested protected/signature/privileged-class permissions

The APK requests 65 `uses-permission` entries **[verified (APK): full output of
`aapt2 dump permissions out/upbox-0437e04.apk`]**. The entries relevant to Recents/Quickstep and other
protected/signature/privileged permissions are declared in these source blocks:

- Quickstep manifest **[verified: work/quickstep/AndroidManifest.xml:24-53]**:
  `BROADCAST_CLOSE_SYSTEM_DIALOGS`, `CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS`, `VIBRATE`,
  `QUERY_ALL_PACKAGES`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`, `WRITE_SECURE_SETTINGS`,
  `MANAGE_ACTIVITY_TASKS`, `INTERNAL_SYSTEM_WINDOW`, `STATUS_BAR`, `STATUS_BAR_SERVICE`,
  `STOP_APP_SWITCHES`, `SET_ORIENTATION`, `READ_FRAME_BUFFER`, `MANAGE_ACCESSIBILITY`, `MONITOR_INPUT`,
  `ALLOW_SLIPPERY_TOUCHES`, `ACCESS_SHORTCUTS`, `SYSTEM_APPLICATION_OVERLAY`,
  `ACCESS_HIDDEN_PROFILES_FULL`, `ACCESS_HIDDEN_PROFILES`, `MANAGE_KEY_GESTURES`.
  The manifest also declares the app's own `signature|privileged` permission
  `app.lawnchair.upbox.permission.START_WIDGET_PICKER_ACTIVITY` **[verified: work/quickstep/AndroidManifest.xml:55-57;
  compiled level `0x12` = signature|privileged in APK]**.
- Launcher manifest, explicitly marked `ProtectedPermissions` where applicable **[verified:
  work/lawnchair/AndroidManifest.xml:23,55-60,67-68]**: `PACKAGE_USAGE_STATS`,
  `INTERACT_ACROSS_USERS`, `INTERACT_ACROSS_USERS_FULL`, `MANAGE_USERS`, `FORCE_STOP_PACKAGES`,
  `STATUS_BAR_SERVICE`, `SUSPEND_APPS`, `ACCESS_CONTEXTUAL_SEARCH`.
- Common manifest and merged library manifests **[verified: work/AndroidManifest-common.xml:35-51,
  work/wmshell/AndroidManifest.xml:21-25, work/github/AndroidManifest.xml:6]**: `BIND_APPWIDGET`,
  `READ_DEVICE_CONFIG`, `ACCESS_RESTRICTED_SETTINGS`, `ROTATE_SURFACE_FLINGER`,
  `WAKEUP_SURFACE_FLINGER`, `CAPTURE_BLACKOUT_CONTENT`, and (github flavor only)
  `MANAGE_EXTERNAL_STORAGE`.
- Also present from the build/AndroidX library manifests: `android.permission.CAPTURE_BLACKOUT_CONTENT`,
  `app.lawnchair.upbox.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, and the app's own
  `READ_SETTINGS` / `WRITE_SETTINGS` (`signatureOrSystem`) and `GRID_CONTROL`
  (`signature|knownSigner`) **[verified (APK): `aapt2 dump xmltree`; source declarations:
  work/AndroidManifest-common.xml:58-75]**.

Note: exact `protectionLevel` values are platform properties, not stored in the APK; the APK only shows
the declared `protectionLevel` for permissions the app defines (`0x12` signature|privileged for
`START_WIDGET_PICKER_ACTIVITY`, `0x08000002` signature|knownSigner for `GRID_CONTROL`,
`0x02` signature for `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`). QuickSwitch's script runs
`aapt2 d permissions $APKPATH` and writes **every** declared `uses-permission` into
`system/etc/permissions/privapp-permissions-$pkg.xml` **[public:
https://github.com/4osme/QuickSwitch/blob/7f08bdbca7075c5ae29848c885808c5f82db402f/module/quickswitch#L276-L286
and original https://github.com/skittles9823/QuickSwitch/blob/82bebd879630bd044673e9c068a26b1fd42c9ed9/quickswitch#L275-L285]**.
Whether Android 16/iodeOS grants every requested signature/privileged permission from that generated
allowlist is **[unknown]** until tested on the phone (only grantable by the priv-app allowlist and only for
permissions whose protection level permits privileged grant). The module also writes a hidden-API
whitelist entry for the selected package **[public: fork script lines 288-291]**.

## 3. Package-name, component-name and signature-check audit

Search scope: `work/lawnchair/src`, `work/quickstep/src`, `work/src`, `work/upbox/src`,
`work/systemUI/shared/src`, `work/compatLib` sources, plus `overlay/` and `patches/`. Package declarations
and imports such as `package app.lawnchair...` are Java/Kotlin namespaces, not the Android
`applicationId`; they are unaffected by the `.upbox` suffix **[verified: built APK classes and manifest
use `app.lawnchair.*` classes while package is `app.lawnchair.upbox`]**.

| Location | Finding | Risk with `app.lawnchair.upbox` / systemized priv-app | Evidence |
| --- | --- | --- | --- |
| `work/build.gradle:159,270-273` | `applicationIdSuffix ".upbox"` + flavor `github` `applicationId 'app.lawnchair'` → `app.lawnchair.upbox`. | Intended; differs from upstream Lawnchair and from QuickSwitch docs' examples. QuickSwitch `--ch` accepts arbitrary installed package (section 5). | **verified (file:line)** and **verified (APK)** package name. |
| `work/build.gradle:286-288` + `work/lawnchair/res/values/config.xml:51-60` + `work/src/com/android/launcher3/AppFilter.java:28-36` | `resValue("string", "launcher_component", "${applicationId}/app.lawnchair.LawnchairLauncher")` is evaluated in `configureEach`; the built APK resource is **`null/app.lawnchair.LawnchairLauncher`** (verified with `aapt2 dump resources`). `filtered_components` contains `@string/launcher_component`, and `AppFilter` parses it with `ComponentName.unflattenFromString` and filters matching components from app lists/widgets/predictions. | **Medium/low, pre-existing**: the parsed component has package `null`, so it never matches `app.lawnchair.upbox/app.lawnchair.LawnchairLauncher`. Wobblechair's own launcher entry is not filtered from app-list/widget/prediction paths as intended (likely visible as its own entry). Does not break QuickSwitch/Recents. | **verified (file:line)** + **verified (APK): `aapt2 dump resources out/upbox-0437e04.apk` → `resource 0x7f1202d2 string/launcher_component () "null/app.lawnchair.LawnchairLauncher"`**. |
| `work/lawnchair/src/app/lawnchair/LawnchairApp.kt:253-275` | Recents detection reads framework `config_recentsComponentName` and compares `recentsComponent.packageName == packageName` and class name `RecentsActivity`. | **Good**: dynamic `packageName`, so with `--ch=app.lawnchair.upbox` it matches exactly. A wrong `--ch` package fails safely (recents disabled). | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/LawnchairApp.kt:64-67,79` | `compatible = SDK_INT in QUICKSTEP_MIN_SDK..QUICKSTEP_MAX_SDK`; `recentsEnabled = compatible && isRecentsComponent`; `QuickStepContract.sRecentsDisabled = !recentsEnabled`. Release range is 35..37 (includes API 36 / Android 16). | **Good** on Android 16 release builds; if a future Android raises SDK above 37, `showQuickstepWarningIfNecessary()` (`LawnchairApp.kt:306-319`) opens the "Incompatible system integration" sheet. Debug builds use 0..100000. | **verified (file:line)**; metadata verified in APK. |
| `work/lawnchair/src/app/lawnchair/FeedBridge.kt:39` | `shouldUseFeed = flags and (FLAG_DEBUGGABLE or FLAG_SYSTEM) == 0`. | **Medium/low when systemized**: QuickSwitch copies the APK into `/system/priv-app/...`; the systemized copy has `FLAG_SYSTEM`, so automatic feed/minus-one bridge discovery is disabled unless a custom provider/`feedProvider` preference is set (`FeedBridge.kt:49-55`). Release `BuildConfig.DEBUG` is false. Not a Recents blocker; could affect minus-one/feed after QuickSwitch. | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/FeedBridge.kt:41-45,108-142` + `work/lawnchair/res/values/bridge.xml:19-21` | Hardcoded bridge packages `com.google.android.apps.nexuslauncher` and `app.lawnchair.lawnfeed` with signature-hash checks (`getSignatureHash` in `LawnchairUtils.kt:467-484`; whitelist initializer `FeedBridge.kt:161-165`). | **Low**: these are *external feed providers*, not a check of Wobblechair's own package/signature. Wobblechair's `app.lawnchair.upbox` signer is not compared against these hashes. With `FLAG_SYSTEM` the path is not auto-selected. Debug builds bypass signature checks (`FeedBridge.kt:110`). | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/nexuslauncher/OverlayCallbackImpl.kt:149-153` | `minusOneAvailable()` returns true for `FLAG_DEBUGGABLE or FLAG_SYSTEM != 0`, while `FeedBridge.useBridge()` returns false for systemized (`shouldUseFeed` false) unless custom bridge. | **Low/medium**: on the systemized priv-app copy minus-one availability can be true while the built-in feed bridge is off unless configured; test after QuickSwitch. | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/util/Constants.kt:4` | `LAWNICONS_PACKAGE_NAME = "app.lawnchair.lawnicons"`. | **Low**: intentionally points to the separate Lawnicons app; does not assume Wobblechair's own package. | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/gestures/ui/LawnchairShortcutActivity.kt:121-124` + `work/lawnchair/AndroidManifest.xml:128-136,143-151` | Internal action/extra strings `app.lawnchair.START_ACTION`, `app.lawnchair.EXTRA_*`, and manifest actions `app.lawnchair.START_ACTION` / `app.lawnchair.APPLY_ICONS`; shortcut badge check uses `context.packageName` (line 128). | **Low**: action names are arbitrary strings, and manifest/constant are consistent; class names `app.lawnchair.*` remain correct despite applicationId suffix. No self-package comparison against literal `app.lawnchair`. | **verified (file:line)**. |
| `work/lawnchair/src/app/lawnchair/ui/preferences/PreferenceActivity.kt:69-79` | Internal extra key `app.lawnchair.ui.preferences.DESTINATION_ROUTE`. | **Low**: same APK creates and reads the intent; unaffected by applicationId. | **verified (file:line)**. |
| `work/lawnchair/res/xml/smartspace_appwidget_info.xml:9` and `work/lawnchair/res/values/config.xml:19,39,41-47` (plus layout class names) | Hardcoded class names `app.lawnchair.*` for widget configure/activities/factories. | **Low**: these are Java class names in the APK, not package ids; class resolution works with `app.lawnchair.upbox`. | **verified (file:line)**; APK manifest shows class names under package `app.lawnchair.upbox`. |
| `work/lawnchair/src/app/lawnchair/ui/preferences/about/AboutViewModel.kt:65`, `NightlyBuildsRepository.kt:43,136-145,158`, `PreferencesDashboard.kt:122`, `GeneralPreferences.kt:97`, `PreferenceManager2.kt:935-942` | Upstream auto-updater/check and nightly warning are gated by `BuildConfig.APPLICATION_ID.contains("nightly")`; repo endpoints are `LawnchairLauncher/lawnchair`. FileProvider authority uses `${BuildConfig.APPLICATION_ID}.fileprovider` (`NightlyBuildsRepository.kt:138`). | **Low**: `app.lawnchair.upbox` does not contain `nightly`, so the upstream nightly updater is hidden/disabled and cannot try to update Wobblechair with Lawnchair nightly APKs. Wobblechair updates use its own release/Obtainium path. No signature check in this updater. | **verified (file:line)**. |
| `work/src/com/android/launcher3/graphics/LauncherCustomizationProvider.kt:38-56` + `work/res/values/config.xml:215` | Fallback caller check compares SHA-256 of caller signatures against `grid_control_known_signers` (empty array in this tree); primary checks are `BIND_WALLPAPER` or `${APPLICATION_ID}.permission.GRID_CONTROL`. | **Low**: no own-package signature assumption; callers normally use the app-id-scoped permission, which is `app.lawnchair.upbox.permission.GRID_CONTROL` in the built manifest. Legacy signature-only callers fail with SecurityException because the known-signers list is empty (upstream behavior). | **verified (file:line)**; compiled manifest permission names verified. |
| `work/lawnchair/src/com/android/launcher3/BuildConfigs.java:19-20` | Hardcoded constant `APPLICATION_ID = "com.android.launcher3"`. | **None found**: grep of `BuildConfigs.APPLICATION_ID` has no call sites; dead constant. | **verified (file:line)** + grep. |
| `work/systemUI/shared/src/app/lawnchair/compat/LawnchairQuickstepCompat.kt:52-62` + `work/compatLib/src/main/java/app/lawnchair/compatlib/` and version modules | Compat layer selects `QuickstepCompatFactoryVBaklava` for `SDK_INT >= 36` and `compatLibVBaklava` extends the Android 15 factory; no package-name or system-app checks. | **Good**: no package-specific assumption; class namespace `app.lawnchair.compatlib.*` is independent of applicationId. Calls hidden APIs; priv-app permissions/hidden-API whitelist are what QuickSwitch supplies. | **verified (file:line)**. |
| `overlay/` and `patches/` | Only `patches/0650-wobblechair-name.patch` and `patches/1400-branding.patch` touch branding/manifest attributes; no added hardcoded applicationId or signature check; overlay code refers to `app.lawnchair.*` classes only (imports/type casts). | **Low**: no hidden blocker. Note `build.gradle` `applicationIdSuffix` is in `patches/0001-upbox-hooks.patch` / `0002` ancestry, not in overlay. | **verified: grep of `overlay/ patches/`** (`app.lawnchair` hits are package/import/class references and manifest component classes). |

Conclusion for point 3: **likely supported**; no package-name or signature-check blocker was found for
`app.lawnchair.upbox`. Pre-existing behavior worth knowing: the `launcher_component` resource resolves to
`null/app.lawnchair.LawnchairLauncher` (self-filter ineffective), and systemizing makes `FeedBridge`
disable automatic feed provider discovery while `minusOneAvailable()` still treats `FLAG_SYSTEM` as
available.

## 4. System-app detection and normal user app vs systemized priv-app

Detection is not `isSystemApp` or a signature check. `LawnchairApp.checkRecentsComponent()` reads the
framework string `android:config_recentsComponentName` through `resources.getIdentifier(..., "string",
"android")`, parses it as a `ComponentName`, and requires both:

1. `recentsComponent.packageName == packageName` (the runtime package, `app.lawnchair.upbox`), and
2. `recentsComponent.className == com.android.quickstep.RecentsActivity`.

`recentsEnabled = compatible && isRecentsComponent`, where `compatible` is SDK 35..37 for release builds
**[verified: work/lawnchair/src/app/lawnchair/LawnchairApp.kt:64-67,253-275; work/build.gradle:147-148]**.
On startup, `QuickStepContract.sRecentsDisabled = !recentsEnabled` **[verified:
work/lawnchair/src/app/lawnchair/LawnchairApp.kt:79]**.

- **Normal user app (installed via `adb install`/Obtainium, not systemized):** on an unmodified ROM the
  framework's `config_recentsComponentName` points to the stock Recents provider, so
  `isRecentsComponent` is false and `recentsEnabled` is false. The Quickstep settings page shows
  "These settings will be ignored because Lawnchair isn't set as the Recents screen provider"
  (`QuickstepPreferences.kt:77,133-148`; string `values/strings.xml:945`), and the Quickstep settings
  category is hidden unless `isRecentsEnabled || BuildConfig.DEBUG`
  (`PreferencesDashboard.kt:203-213`). Its `TouchInteractionService` is declared but the system does not
  use this package as the configured recents component; its signature/privileged permissions are not
  granted to a plain user app. **[verified: file:lines above]**
- **With QuickSwitch:** the module creates a static overlay on `android` that sets
  `config_recentsComponentName` to `$package/com.android.quickstep.RecentsActivity` **[public:
  https://github.com/4osme/QuickSwitch/blob/7f08bdbca7075c5ae29848c885808c5f82db402f/module/quickswitch#L302-L305
  and overlays/AndroidManifest.xml#L2-L4]**, copies the selected APK into the module's
  `system/priv-app/QuickSwitch-$package-$RAND/` **[public: fork script lines 261-274]**, and writes
  `privapp-permissions-$package.xml` plus the hidden-API whitelist **[public: fork script lines 276-291]**.
  After reboot the overlay supplies the framework string, the package is in `priv-app`, and
  `checkRecentsComponent()` returns true for SDK 36 (inside 35..37), provided the module's `system/` and
  `product/` trees are actually mounted (see KernelSU-Next note below). The original data app is not
  uninstalled by the script (the `DATAAPKPATH` block is unused); the stock launcher is also untouched by
  the script **[verified: public source lines 264-267 are conditional on an unset variable; reset_provider
  removes only module dirs/cache lines 218-232]**.
- **KernelSU-Next mounting caveat:** current KernelSU-Next documents a metamodule architecture; module
  `system/` directories are only mounted when a metamodule providing mounting (for example
  `meta-overlayfs`) is installed **[public: https://kernelsu.org/guide/metamodule.html and
  https://github.com/KernelSU-Next/KernelSU-Next README feature list]**. On builds/custom setups that
  still use KernelSU's old built-in mount, module file layout may differ; check which KernelSU-Next
  version and metamodule Dennis has before relying on quick-switch mounting. **[unknown for Dennis's exact
  build until checked on device]**

QuickSwitch's cleanup (`reset_provider`) removes `$MODDIR/system`, module `product`/`vendor` dirs and
resource-cache overlay entries **[verified: public fork script lines 218-232]**; with the module disabled
or `--reset`, the framework overlay disappears and the stock provider is used again.

## 5. QuickSwitch module facts (public sources)

Sources read (cloned at these commits on 2026-12-16):

- Original: `skittles9823/QuickSwitch` `master` = `82bebd879630bd044673e9c068a26b1fd42c9ed9` (v4.0.3).
- Fork named in Lawnchair docs: `j7b3y/QuickSwitch` resolves on GitHub to `4osme/QuickSwitch`, default branch
  `anyfix/master` = `7f08bdbca7075c5ae29848c885808c5f82db402f` (module.prop v4.0.4f / v4.0.4f-webui).
- Docs: <https://docs.lawnchair.app/integrations/quickswitch> and
  <https://github.com/skittles9823/QuickSwitch>.

### Capable-launcher detection

- QuickSwitch README says QuickSwitch does not add launcher support itself; launchers must support
  QuickSwitch, and "the app autodetects which launchers are compatible" **[public:
  https://github.com/skittles9823/QuickSwitch/blob/82bebd879630bd044673e9c068a26b1fd42c9ed9/README.md#L14]**.
- Wobblechair exposes the metadata keys the QuickSwitch app looks for
  (`xyz.paphonb.quickstepswitcher.minSdk=35`, `...maxSdk=37`) **[verified (APK) and
  work/lawnchair/AndroidManifest.xml:239-245]**. The QuickSwitch APK ships those key strings and
  `getInstalledPackages` in its dex (`QuickSwitch.apk` v3.3.1, package `xyz.paphonb.quickstepswitcher`,
  targetSdk 28, strings verified with `unzip`/Python + `aapt2 dump badging`) **[verified: public release
  artifact in repo]**; its exact Java matching logic is inside the prebuilt APK, not source, so the
  matching rule beyond README's statement is **[unknown]**.
- The QuickSwitch app is documented not to support Android 14+; on Android 16 the terminal method is
  required **[public: docs.lawnchair.app/integrations/quickswitch, "QuickSwitch app not working on Android
  14 or newer"]**.

### Does `--ch` accept an arbitrary package name?

**Yes.** Both scripts parse `--ch=$package` generically and do not check against a launcher allowlist:

- Original script: `--ch` calls `switch_providers "$opt2"` with no package validation **[public:
  https://github.com/skittles9823/QuickSwitch/blob/82bebd879630bd044673e9c068a26b1fd42c9ed9/quickswitch#L377-L401]**;
  it uses `pm path $1` **[public: original script lines 250-252]** and writes
  `config_recentsComponentName` as `$1/com.android.quickstep.RecentsActivity` **[public: original lines
  301-304]**.
- Fork v4.0.4 adds `check_package "$opt2"`, which only fails if `pm path $1` is empty, and accepts
  `-ch`/`--ch` **[public:
  https://github.com/4osme/QuickSwitch/blob/7f08bdbca7075c5ae29848c885808c5f82db402f/module/quickswitch#L242-L253,L398-L401]**.
- It is not a launcher-ID check: the script copies the APK from `pm path` and generates the overlay,
  privapp-permissions XML, hidden-API whitelist and systemized priv-app copy for whatever package name is
  passed **[public: fork script lines 253-291; original lines 250-290]**. The hardcoded class name is
  `com.android.quickstep.RecentsActivity` **[public: fork lines 302-305]**, which exists in Wobblechair's
  built manifest **[verified (APK) manifest]**.
- Lawnchair docs explicitly say for different package names adjust `app.lawnchair` to the respective
  package name and give `app.lawnchair.nightly` / `app.lawnchair.play` as examples **[public:
  docs.lawnchair.app/integrations/quickswitch, Method B step 3]**. For Wobblechair the value is
  `app.lawnchair.upbox` **[verified (APK) package name]**.
- KernelSU/APatch docs recommend the `j7b3y/QuickSwitch` fork rather than the original **[public:
  docs.lawnchair.app/integrations/quickswitch prerequisites]**. On KernelSU/APatch the fork's
  `customize.sh` sets `NOAPK=true` (does not install the QuickSwitch app) and symlinks busybox; it keeps
  or removes `MAGIC_MOUNT` based on `/data/adb/ksu/modules.img` presence **[public: fork customize.sh
  lines 47-64]**.

### What happens when the launcher is updated (`adb install -r` / Obtainium)?

What is verified from the script:

- `--ch` copies the APK **once** into the module priv-app directory at invocation time (`cp -rf $APKPATH
  ...QuickSwitch-$package-$RAND.apk`) **[public: fork script lines 261-274; original lines 261-273]**.
- The module has no boot script/daemon that re-copies a newer launcher APK into the module priv-app
  directory; its `service.sh` only resets a property after boot **[public: original/fork `service.sh`]**.
- Module updates preserve the previous provider directory in `customize.sh` when `MODVER >= 3300` **[public:
  fork customize.sh lines 76-82]**.

What is **unknown** (public sources do not state it, and no device test was run):

- Whether an update installed with `adb install -r` or Obtainium (higher `versionCode`, same signature)
  replaces/updates the systemized copy in practice, or whether Android/iodeOS keeps the old
  module-copy version active until `--ch` is rerun and the device reboots. **[unknown]**
- Whether the updated data-app copy retains the privapp/allowlist privileges granted to the systemized
  copy, or whether duplicate system/data copies cause boot/package-manager issues on Android 16. **[unknown]**
- The public README changelog mentions historical update-related fixes (warning when systemizing a
  launcher, "fix QuickSwitch creating multiple launcher dirs when ever the launcher gets an update",
  OnePlus duplicate-launcher-after-update fix) but does not document the Android 16 behavior **[public:
  QuickSwitch README changelog v1.0.9, v2.0.0, v3.1.6-4]**.

## 6. Overview customization map (for the later goal; no changes made here)

Important flag state for this build: generated defaults in `FeatureFlagsImpl.java` are
`enableRefactorTaskThumbnail = true` (lines 351-353), `enableOverviewIconMenu = true` (274-276),
`enableGridOnlyOverview = true` (176-178), `enableExpressiveDismissTaskMotion = true` (120-122), while
`enableRefactorTaskContentView = false` (344-346). `OverviewReleaseFlags.enableOverviewNewLayout()` is
the AND of thumbnail + icon menu + grid-only flags (`work/src/com/android/launcher3/util/OverviewReleaseFlags.kt:21-29`),
so on default settings the new thumbnail/icon-menu/grid overview path is active, with
`TaskThumbnailView` directly wrapping the thumbnail content (`TaskContainer.kt:64-77`, `TaskView.kt:805-817`)
**[verified: file:lines]**. These are defaults; feature flags can be overridden through the upstream flag
mechanism.

### Activity / layout entry points

| Area | Entry point | Notes |
| --- | --- | --- |
| Fallback Recents activity | `work/quickstep/src/com/android/quickstep/RecentsActivity.java:106` (class), `138-169` (`setupViews`: inflates `R.layout.fallback_recents_activity`, finds `overview_panel`, `overview_actions_view`, calls `mFallbackRecentsView.init(...)`), `390-407` (`onCreate`), `472-483` (`onDestroy`) | Used when Recents is a separate activity / fallback path. **[verified: file:lines]** |
| Fallback layout | `work/quickstep/res/layout/fallback_recents_activity.xml:16-55` | Root `LauncherRootView` → `RecentsDragLayer` (`drag_layer`) with `LawnchairScrimView` (`scrim_view`), `FallbackRecentsView` (`overview_panel`, lines 43-49), included `overview_actions_container` (`overview_actions_view`, lines 51-53). **[verified: file:lines]** |
| In-launcher Overview | `work/res/layout/launcher.xml:72-74` and `work/lawnchair/res/layout/launcher.xml:83-85` include `@layout/overview_panel`; `work/quickstep/res/layout/overview_panel.xml:19-30` (and `layout-v28/overview_panel.xml:19-30`) declare `LauncherRecentsView` (`overview_panel`) + `overview_actions_container` | The same Recents UI is used inside the home activity for gesture navigation/Quickstep. **[verified: file:lines]** |
| Launcher recents view | `work/quickstep/src/com/android/quickstep/views/LauncherRecentsView.java:63,74-85` (`init` calls `super.init` then `setContentAlpha(0)`); `work/quickstep/src/com/android/quickstep/fallback/FallbackRecentsView.java:62,75-90` (`init` enables overview/overlay) | Subclasses of `RecentsView`; good places for launcher-specific hooks. **[verified: file:lines]** |
| Actions container | `work/lawnchair/res/layout/overview_actions_container.xml:19-140`; `work/lawnchair/src/app/lawnchair/overview/LawnchairOverviewActionsView.kt:16-52` (views/prefs binding), `54-83` (order/visibility), `96-104` (lock label/click); `work/quickstep/src/com/android/quickstep/views/OverviewActionsView.java:57` (base class), `187-243` (`onFinishInflate`/buttons/click), `452-454` (`setClearAllClickListener` no-op base) | Best minimal-patch surface for adding/reordering Overview action buttons; Wobblechair already overrides the layout with `LawnchairOverviewActionsView`. **[verified: file:lines]** |
| Task overlay callbacks | `work/lawnchair/src/app/lawnchair/overview/TaskOverlayFactoryImpl.kt:13-34,36-77`; `work/quickstep/src/com/android/quickstep/TaskOverlayFactory.java:63,87-89,131-218`; `work/lawnchair/res/values/config.xml:43` (`task_overlay_factory_class` override) | Share/Lens/Lock callbacks and overlay init; factory is selected by resource string in `RecentsView.java:1010-1013`. **[verified: file:lines]** |

### Recents view / task card / thumbnail hooks

| Area | File:line | Content / hook use |
| --- | --- | --- |
| `RecentsView` construction & pools | `work/quickstep/src/com/android/quickstep/views/RecentsView.java:895-1048` | Constructor: `mContainer`, orientation state, dependencies, inflates `ClearAllButton` (`945-947`), creates task/grouped/desktop `ViewPool`s (`974-981`), loads `TaskOverlayFactory` (`1010-1013`). Good for global view setup. **[verified: file:lines]** |
| `RecentsView` initialization | `RecentsView.java:1247-1257` | `init(OverviewActionsView, SplitSelectStateController, ...)`: saves actions view, updates 3p flags, sets clear-all click listener. **[verified: file:lines]** |
| Recents drawing / layout | `RecentsView.java:1109-1135` (`dispatchDraw`), `1396-1400` (`draw` empty message), `4832-...` (`onLayout`) | Global background/scrim/overscroll and empty state hooks. **[verified: file:lines]** |
| Task list construction | `RecentsView.java:2040-2111` (`applyLoadPlan` loop creates/binds `TaskView`s, `addView(taskView)`, `addView(mClearAllButton)`), `1374-1394` (`onViewAdded` content alpha/layout direction/empty message) | Hooks for per-task view creation, bind, insertion and clear-all placement. **[verified: file:lines]** |
| Clear all behavior | `RecentsView.java:1070-1080` (`updateClearAllFunction`, changes button text/listener when filtered), `4557-4564` (`dismissAllTasks`, calls `mDismissUtils.dismissAllTasks()` when expressive motion flag on, else `createAllTasksDismissAnimation`), `4649-4677` (`setContentAlpha` propagates alpha to tasks/clear-all/actions) | Clear-all customization: button click/label/animation. **[verified: file:lines]** |
| Clear-all button | `work/quickstep/src/com/android/quickstep/views/ClearAllButton.kt:34-53` (alpha properties), `155-172` (draw/onLayout/scroll), `work/quickstep/res/layout/overview_clear_all_button.xml:17-27` | Styling/geometry and scroll integration. **[verified: file:lines]** |
| Task card view | `work/quickstep/src/com/android/quickstep/views/TaskView.kt:121-132` (class), `650-677` (`draw` borders, `onLayout` pivots/gesture exclusion/thumbnail bounds), `800-832` (`onFinishInflate`/view stubs for content/icon/DWB), `847-945` (`updateTaskViewState`, thumbnail validity/matrix), `989-1011` (`bind`), `1057-1093` (`createTaskContainer`), `1825-1845` (`setThumbnailVisibility`, `setOverlayEnabled`, splash refresh) | Core card layout, borders, binding, thumbnail visibility/transform; minimal hook surfaces for card styling/overlay. **[verified: file:lines]** |
| Task layouts | `work/quickstep/res/layout/task.xml:18-59` (`TaskView` + `ViewStub` `task_content_view`, `show_windows`, `icon`, `digital_wellbeing_toast`); `task_grouped.xml:23-93`; `task_desktop.xml:17-44` | XML structure for single/grouped/desktop cards. **[verified: file:lines]** |
| Task container/state | `work/quickstep/src/com/android/quickstep/views/TaskContainer.kt:40-60` (fields incl. `overlay`, `taskContentView`, `snapshotView`), `64-77` (flag-dependent types), `90-100` (`thumbnailView`/deprecated getters), `145-167` (`setOverlayEnabled`/`refreshOverlay`), `180-201` (`setState` pushes thumbnail UI state to `TaskThumbnailView`), `199-200` (thumbnail data + overlay state) | Central data binding between task list, thumbnail and overlay; hook for thumbnail/overlay customization. **[verified: file:lines]** |
| New thumbnail view | `work/quickstep/src/com/android/quickstep/task/thumbnail/TaskThumbnailView.kt:45-84` (class, scrim/live tile/thumbnail/splash views, corner radius/outline), `122-133` (`setState`), `161-169` (`onSizeChanged`), `199-240` (`resetViews`, background/live/snapshot drawing, image matrix); `work/quickstep/res/layout/task_thumbnail.xml:16-59` | Active path for default flags. Good surface for rounded corners/background/border/splash changes. **[verified: file:lines]** |
| Deprecated thumbnail view | `work/quickstep/src/com/android/quickstep/views/TaskThumbnailViewDeprecated.java:67` (class), `175-194` (`setThumbnail`), `206-228` (`refresh`/shader/matrix), `273-310` (`onDraw`/`drawOnCanvas`); `work/quickstep/res/layout/task_thumbnail_deprecated.xml:16-20` | Inactive by default (`enableRefactorTaskThumbnail=true`) but present; patch only if supporting flag-off builds. **[verified: file:lines]** |
| Thumbnail state/view model | `work/quickstep/src/com/android/quickstep/recents/ui/viewmodel/TaskViewModel.kt:50-58,146-179`; `work/quickstep/src/com/android/quickstep/task/thumbnail/TaskThumbnailUiState.kt:24-38`; `work/quickstep/src/com/android/quickstep/task/thumbnail/TaskContentView.kt:65-66` | Async thumbnail/task state (`TaskTileUiState`, `TaskThumbnailUiState`: `LiveTile`, `Snapshot`, `SnapshotSplash`, `BackgroundOnly`). Useful if custom data is needed beyond drawing hooks. **[verified: file:lines]** |
| Task icon | `work/quickstep/src/com/android/quickstep/views/TaskView.kt:819-825` (inflates `icon_app_chip_view` or `icon_view` via `enableOverviewIconMenu`), `1267-1294` (icon state/load) | Icon badge/menu customization surface. **[verified: file:lines]** |

Minimal-patch recommendation for the later Recents customization goal (not implemented here): start with
`LawnchairOverviewActionsView.kt` + `overview_actions_container.xml` for actions/clear-all, `TaskView.kt`
+ `task.xml` for card borders/layout, and `TaskThumbnailView.kt` + `task_thumbnail.xml` for thumbnail
appearance; `LawnchairApp.kt`/`Preview` etc. are not needed for Overview. **[derived from the verified entry
points above]**

## 7. KernelSU-Next setup and rollback (for Dennis to run; not run by this task)

### Safety first (required before touching the device)

1. **Back up first**: create a Wobblechair backup (Settings > Backup and restore) and/or a full device
   backup; also have the stock launcher confirmed installed/enabled (Settings > Apps > Default apps >
   Home app shows the stock launcher; do not uninstall/freeze it). **[operational safety step; stock
   launcher is not removed by QuickSwitch: public script lines cited above]**
2. Confirm current recents/root state before changing anything:
   - `su -c 'ksud module list'`: list KernelSU-Next modules; check for an active metamodule if your
     KernelSU-Next build uses the metamodule architecture (current docs require one for module `system/`
     mounting) **[public: kernelsu.org/guide/metamodule.html; github.com/KernelSU-Next/KernelSU-Next
     README]**. If no metamodule is installed, install the appropriate one (for example `meta-overlayfs`)
     before testing QuickSwitch, or confirm your KernelSU-Next build mounts modules itself. **[unknown:
     which KernelSU-Next version/mount mode Dennis has]**
   - `su -c 'getprop ro.build.version.sdk'`: expected `36` on Android 16 **[public: Android API level
     fact; check actual output on device]**.
3. Install the Wobblechair release APK (or update via Obtainium) and install the QuickSwitch module ZIP
   (docs recommend the `j7b3y`/`4osme` fork for KernelSU/APatch) via KernelSU-Next Manager, then reboot
   once if the module requires it **[public: docs.lawnchair.app/integrations/quickswitch; QuickSwitch
   README KSU/APatch steps]**. Do not change the stock launcher installation.

### Setup commands (root terminal / adb shell with `su`)

```bash
# 1. Full Android package name is app.lawnchair.upbox (verify on device first)
adb shell pm path app.lawnchair.upbox
# expected: package:/data/app/.../...base.apk

# 2. On the phone in a root shell (e.g. Termux: su):
/data/adb/modules/quickswitch/quickswitch --ch=app.lawnchair.upbox

# 3. Reboot
reboot
```

Equivalent one-liners via adb:

```bash
adb shell "su -c '/data/adb/modules/quickswitch/quickswitch --ch=app.lawnchair.upbox'"
adb shell su -c reboot
```

These follow the public QuickSwitch/KSU instructions (`--ch=<package>`) and Lawnchair docs' instruction to
adjust the package name **[public: QuickSwitch README KSU/APatch lines 34-40; docs.lawnchair.app
Method B]**. QuickSwitch README step 6 also says to set the new recents provider as the default launcher
(optional for Recents, and it does not uninstall the stock launcher; the stock launcher remains installed
and can be selected again in Settings > Default apps > Home app) **[public: QuickSwitch README lines 39-41;
script leaves other launchers untouched]**. After reboot, verify overlay/state (optional checks; results
are **unknown until tested**):

```bash
adb shell "su -c 'cmd overlay list'" | grep -i QuickSwitch   # expect QuickSwitchOverlay listed/enabled
adb logcat -d | grep -E 'LawnchairApp|QuickSwitch'        # check for "disabling recents" logs
```

Wobblechair's log message is `config_recentsComponentName (...) is not Lawnchair, disabling recents`
when detection fails **[verified: work/lawnchair/src/app/lawnchair/LawnchairApp.kt:256-271]**. Also check
that the Wobblechair Quickstep settings category is visible without the "not set as Recents provider"
warning **[verified: QuickstepPreferences.kt:77, PreferencesDashboard.kt:203-213]**; that is the
observable sign `isRecentsEnabled` is true.

If the QuickSwitch app itself crashes/doesn't work on Android 16: that is documented for Android 14+; use
the terminal command above instead **[public: docs.lawnchair.app/integrations/quickswitch troubleshooting]**.
If "Incompatible system integration" appears, the `compatible` SDK range check failed (release range is
35..37; Android 16 is 36) or the framework string does not match exactly **[verified: LawnchairApp.kt:306-319;
build.gradle:147-148]**.

### Rollback / disable commands

QuickSwitch checks for a `disable` file in the module directory; KernelSU-Next `ksud module disable` creates
that file **[public: KernelSU-Next userspace/ksud/src/module.rs `disable_module` / `enable_module` at
https://github.com/KernelSU-Next/KernelSU-Next/blob/dev/userspace/ksud/src/module.rs; kernelsu.org module
guide lists `disable`/`remove` flags]**. The QuickSwitch script itself deletes `disable` at the end of every
invocation **[verified: public fork script lines 406-408; original lines 403-405]**, so do not run the
QuickSwitch script after disabling if you want it to stay disabled.

```bash
# Reset provider (removes overlay, privapp copy, hidden-api/permission XML, overlay cache)
adb shell "su -c '/data/adb/modules/quickswitch/quickswitch --reset'"
adb shell su -c reboot

# Disable module via ksud (creates /data/adb/modules/quickswitch/disable)
adb shell "su -c 'ksud module disable quickswitch'"
adb shell su -c reboot

# Alternative without ksud: create the disable file directly, then reboot
adb shell "su -c 'touch /data/adb/modules/quickswitch/disable'"
adb shell su -c reboot

# Re-enable later (or: su -c 'rm /data/adb/modules/quickswitch/disable')
adb shell "su -c 'ksud module enable quickswitch'"
adb shell su -c reboot

# Uninstall module (marks removal; uninstall.sh resets provider on removal)
adb shell "su -c 'ksud module uninstall quickswitch'"
adb shell su -c reboot
```

Order note: `--reset` itself contains `rm -rf $MODDIR/disable` at the end of the script, so if doing a
full rollback, reset the provider first, then disable/uninstall and reboot **[verified: public script lines
382-408]**. If the device bootloops, use KernelSU's safe mode (press volume-down three times during first
boot) or recovery: mount data and run `/data/adb/ksud module disable quickswitch` / uninstall, then reboot
**[public: https://kernelsu.org/guide/rescue-from-bootloop.html]**.

## 8. Risks and device test checklist for Dennis

Known/static risks:

- **Systemized update lifecycle [unknown]**: higher-versionCode update via `adb install -r`/Obtainium may
  not update the QuickSwitch priv-app copy; may need `--ch=app.lawnchair.upbox` + reboot after each
  Wobblechair update. The systemized/data duplicate behavior on Android 16 is not documented.
- **KernelSU-Next mount requirement [public/unknown]**: current KernelSU-Next needs a metamodule for
  `system/` mounting; QuickSwitch expects its module `system/priv-app`, `system/product/overlay`, and
  permission XMLs to be mounted. Without that, the overlay/systemized copy won't exist.
- **Protected permission grants [unknown]**: manifest requests signature/privileged permissions
  (section 2); QuickSwitch writes a privapp-permissions allowlist from the APK's declared permissions; the
  exact effective grant set on Android 16/iodeOS and whether the engine needs a permission not granted is
  untested.
- **QuickSwitch on Android 16 [unknown]**: original v4.0.3 / fork v4.0.4 script/docs do not claim tested
  Android 16 compatibility; static overlay + framework resource overriding could behave differently on
  iodeOS/Android 16. Keep safe mode/rollback ready.
- **Feed/minus-one behavior change when systemized [verified code]**: `FLAG_SYSTEM` disables automatic
  FeedBridge (`FeedBridge.kt:39,49-55`) while `minusOneAvailable()` treats `FLAG_SYSTEM` as available
  (`OverlayCallbackImpl.kt:149-153`); test feed/minus-one after switching.
- **Pre-existing `launcher_component` resource `null/...` [verified APK]**: self-filter in `AppFilter` is
  ineffective; does not block QuickSwitch but may show Wobblechair in its own app/widget/prediction
  lists.

Device test checklist (maximum 6 points):

1. **Backup + stock launcher safety:** create a Wobblechair backup and verify the stock launcher is
   installed, enabled and can still be chosen as Home app. Do not uninstall/freeze the stock launcher.
   Confirm KernelSU-Next module list/metamodule state (`ksud module list`) and Android API level
   (`getprop ro.build.version.sdk` → 36) before proceeding.
2. **Install/update path test:** install the fresh `out/upbox-0437e04.apk` (or Obtainium release) as the
   normal user app, run
   `su -c '/data/adb/modules/quickswitch/quickswitch --ch=app.lawnchair.upbox'`, reboot, and confirm
   Wobblechair becomes Recents (gesture/Recents button) and Quickstep settings are visible without the
   "not set as Recents provider" warning.
3. **Permissions/systemization check:** verify `cmd overlay list` shows QuickSwitchOverlay,
   `privapp-permissions-app.lawnchair.upbox.xml` and the hidden-API whitelist are present under the
   mounted module tree, and check logcat for `LawnchairApp` "disabling recents" or permission errors.
   Confirm `STATUS_BAR_SERVICE`/`STOP_APP_SWITCHES`/`MONITOR_INPUT` etc. do not cause boot/permission
   failures (keep rollback commands handy).
4. **Update behavior test:** update Wobblechair with `adb install -r` or Obtainium (higher versionCode,
   same signature); reboot and check whether Recents still uses the new Wobblechair or needs
   `--ch=app.lawnchair.upbox` + reboot. Record whether the systemized copy/privileges survive the update.
5. **Stock launcher and rollback test:** keep stock launcher installed; switch Home back and forth if
   needed; run `su -c '/data/adb/modules/quickswitch/quickswitch --reset'`, reboot and confirm stock
   Recents returns; then test `ksud module disable quickswitch` (or `touch
   /data/adb/modules/quickswitch/disable`) and reboot; re-enable/uninstall as needed.
6. **Wobblechair behavior on systemized copy:** check Overview/Recents gestures, clear-all, task
   thumbnails, app drawer/widget/prediction self-entry (known `launcher_component=null/...` issue), and
   Feed/minus-one behavior (`FLAG_SYSTEM` FeedBridge change); confirm no "Incompatible system integration"
   warning and that no stock launcher data/shortcuts were removed.

## 9. Verification commands used

```text
./scripts/apply.sh                                  # all patches PASS
./scripts/build.sh                                  # BUILD SUCCESSFUL, signed release APK
aapt2 dump badging out/upbox-0437e04.apk
aapt2 dump permissions out/upbox-0437e04.apk
aapt2 dump xmltree out/upbox-0437e04.apk --file AndroidManifest.xml
aapt2 dump resources out/upbox-0437e04.apk          # found launcher_component = null/app.lawnchair.LawnchairLauncher
apkanalyzer dex packages --defined-only out/upbox-0437e04.apk
apksigner verify --print-certs out/upbox-0437e04.apk
git -C work log -1                                  # 6b5300f upbox-patch: 1400-branding.patch over 0437e04
```

Public sources accessed 2026-12-16:

- <https://github.com/skittles9823/QuickSwitch> (README and `quickswitch` script at `82bebd879630bd044673e9c068a26b1fd42c9ed9`)
- <https://github.com/4osme/QuickSwitch> (the repo `j7b3y/QuickSwitch` resolves to; `module/quickswitch`, `module/customize.sh` at `7f08bdbca7075c5ae29848c885808c5f82db402f`)
- <https://docs.lawnchair.app/integrations/quickswitch>
- <https://kernelsu.org/guide/module.html> and <https://kernelsu.org/guide/metamodule.html> and <https://kernelsu.org/guide/rescue-from-bootloop.html>
- <https://github.com/KernelSU-Next/KernelSU-Next> (README, `userspace/ksud/src/module.rs`, `userspace/ksud/src/cli.rs` at dev `27f6c02a92446178d48e685abb76899e4be0562d`, and docs `website/docs/guide/metamodule.md`)

## 10. Crash analysis

**Incident (2026-12-16, no logs captured).** Dennis set `app.lawnchair.upbox` as Recents provider with
the QuickSwitch fork (`4osme/j7b3y`, v4.0.4f), rebooted, and the system booted. A loop of crash
dialogs from several different processes then made the phone unusable until
`/data/adb/modules/quickswitch/disable` was created via adb and the phone rebooted; afterwards
everything was normal. The crash-dialog process names/texts, the installed Wobblechair build, and
all logcat/kernel logs are **unknown**. The ranking below is a hypothesis ranking from static
evidence and public reports, not a confirmed diagnosis. Confidence means confidence that the entry
is relevant to this incident (high/medium/low).

### Evidence added beyond sections 1–7

1. **Android 16 transition AIDL is selected by Pixel build fingerprint.**
   `work/lawnchair/src/app/lawnchair/util/Compatibility.kt:47,121-124` defines
   `isAndroidBaklavaInitial` only when `Build.FINGERPRINT` contains `BP2A.` or `BD1A.`. That flag
   gates `usesAOSPBaklavaInitialRecentsTransitionAidl()` in
   `work/quickstep/src/com/android/quickstep/SystemUiProxy.kt:1385-1410,1590-1600,1619-1626`: on
   Android 16.0 it chooses between a manual 5-argument `IRecentTasks.startRecentsTransition` parcel
   and the newer 6-argument layout with `WindowContainerTransaction`
   (`work/wmshell/src/com/android/wm/shell/recents/IRecentTasks.aidl:58-60`). Non-Pixel Android 16.0
   builds (Sony, LineageOS/iodeOS, ...) are misdetected by construction. Public issue
   [#7532](https://github.com/LawnchairLauncher/lawnchair/issues/7532) (Sony Xperia Android 16.0)
   shows the consequence with the same code: SystemUI logs
   `BadParcelableException: Parcel data not fully consumed, unread size: 12` in
   `RecentTasksController$IRecentTasksImpl.onTransact`, the recents transition never starts and
   times out after 5000 ms. That report describes broken gestures/timeouts, **not** a boot crash
   loop; whether the same mismatch can crash SystemUI/`system_server` during boot on iodeOS is
   unknown. **[verified file:line + public URL; causal link to this incident unknown]**

2. **Compile-time framework/SystemUI/WM Shell stubs are AOSP `android-16.0.0_r3`.**
   `work/prebuilts/libs/README.md:12-15` lists `framework-16.jar`, `SystemUI-statsd-16.jar`,
   `WindowManager-Shell-16.jar` and `SystemUI-core-16.jar` built from AOSP tag
   `android-16.0.0_r3`. `work/compatLib/compatLibVBaklava` only subclasses Android 15 compat
   (`QuickstepCompatFactoryVBaklava.java`, `ActivityOptionsCompatVBaklava.java`,
   `ActivityManagerCompatVBaklava.java`) and has no iodeOS/LineageOS branch; the compat layer
   selects it only by `SDK_INT >= 36`
   (`work/systemUI/shared/src/app/lawnchair/compat/LawnchairQuickstepCompat.kt:52-62`, already in
   section 3). Public iodeOS device table lists Fairphone 6 on iodéOS 7 (LineageOS 23, Android 16):
   <https://iode.tech/iodeos-official-supported-devices/>. The exact iodeOS build fingerprint, QPR
   level and SystemUI/WM Shell AIDL on Dennis's phone are **unknown**. **[verified file:line +
   public URL; device values unknown]**

3. **Public QuickSwitch reports on LineageOS 23.2 / Android 16.**
   Lawnchair's open tracking issue
   [#6646](https://github.com/LawnchairLauncher/lawnchair/issues/6646) lists open QuickSwitch issues
   for Android 16. A 2026-11-10 comment there reports that on LineageOS 23.2 (Android 16) after
   `quickswitch --ch=app.lawnchair.nightly` and reboot, Lawnchair crashed continuously
   ("black screen, ANR, homescreen showing for a second, repeat"), the navigation bar disappeared
   and performance collapsed until the user switched back. Issue
   [#6071](https://github.com/LawnchairLauncher/lawnchair/issues/6071) also has a 2026-07-03
   LineageOS 23.2 report of Lawnchair crashing when gestures are used with QuickSwitch. Neither
   report contains a logcat/root cause, so this is symptom-level similarity only.
   **[public URL; not proof for Dennis's phone]**

4. **Known startup crash fixed before the pinned tree, plus the path that can still crash at boot.**
   Issue [#7508](https://github.com/LawnchairLauncher/lawnchair/issues/7508) showed
   `TouchInteractionService` crash-looping on startup with `Resources$NotFoundException` in
   `TaskbarStashController`; PR
   [#7634](https://github.com/LawnchairLauncher/lawnchair/pull/7634) fixed it by setting
   `taskbar_phone_size` to 48dp in the app package. The pinned tree already contains that fix
   (`work/lawnchair/res/values/dimens.xml:133`, read at
   `work/quickstep/src/com/android/launcher3/taskbar/TaskbarStashController.java:321-322`), so a
   fresh `out/upbox-0437e04.apk` should not have that exact defect; an older installed APK would be
   a separate unknown. The boot-time path still starts at SystemUI binding
   `TouchInteractionService`: `TISBinder.onInitialize`
   (`work/quickstep/src/com/android/quickstep/TouchInteractionService.java:189-220`) calls
   `initInputMonitor` (`:831-845`), which constructs `InputMonitorCompat`
   (`work/systemUI/shared/src/com/android/systemui/shared/system/InputMonitorCompat.java:42-46`)
   calling hidden `android.hardware.input.InputManagerGlobal.monitorGestureInput` and requiring
   `android.permission.MONITOR_INPUT` (`work/quickstep/AndroidManifest.xml:39`); `onUserUnlocked`
   (`TouchInteractionService.java:863-895`) runs `TaskbarManager.onUserUnlocked()` and other
   Quickstep startup work. Exceptions on these paths are not caught by the service and kill the
   launcher process. QuickSwitch writes the privapp allowlist and hidden-API whitelist
   (`4osme/QuickSwitch` `module/quickswitch:276-291`), but whether those files were present, parsed
   and effective on Dennis's iodeOS boot is **unknown**. **[verified file:line + public URLs]**

5. **Other candidate causes are statically weak or ruled out.** The compat layer has no
   package-name or signature check against `app.lawnchair.upbox` (section 3). The built APK has the
   full Quickstep sources (section 1). QuickSwitch copies the APK to
   `/system/priv-app/QuickSwitch-<pkg>-<rand>/...` while leaving the `/data/app` copy in place
   (`module/quickswitch:253,261-274`; the `DATAAPKPATH` removal block is conditioned on an unset
   variable, section 4); Android 16 behavior for that duplicate is **unknown**. **[verified
   file:lines; duplicate-package behavior unknown]**

### Ranked causes

| Rank | Likely cause | Evidence | Log line(s) that would confirm it | Confidence |
| --- | --- | --- | --- | --- |
| 1 | Quickstep (`TouchInteractionService`, `RecentsActivity`) vs iodeOS Android 16 framework mismatch | AOSP `android-16.0.0_r3` prebuilts (`work/prebuilts/libs/README.md:12-15`); fingerprint-only Android 16.0 AIDL switch (`Compatibility.kt:47,121-124`; `SystemUiProxy.kt:1385-1410,1619-1626`; `IRecentTasks.aidl:58-60`); known `BadParcelableException` on non-Pixel Android 16 in [#7532](https://github.com/LawnchairLauncher/lawnchair/issues/7532); LineageOS 23.2 crash-loop report in [#6646](https://github.com/LawnchairLauncher/lawnchair/issues/6646); iodeOS 7 = LOS 23 Android 16 ([iode table](https://iode.tech/iodeos-official-supported-devices/)). Exact boot crash frame on iodeOS is **unknown**. | `FATAL EXCEPTION` in `app.lawnchair.upbox` (`TouchInteractionService`/`RecentsActivity`) or `com.android.systemui` with `NoSuchMethodError`/`NoSuchFieldError`/`Resources$NotFoundException`/`BadParcelableException`; `E/Binder (systemui): ... BadParcelableException: Parcel data not fully consumed` at `RecentTasksController$IRecentTasksImpl.onTransact`; `TaskAnimationManager: Recents animation start has been pending for over 5000ms`; `SystemUiProxy`/`LauncherProxyService` binder errors. | medium |
| 2 | SystemUI or launcher process crash loop taking others with it (cascade mechanism; root trigger unknown) | Multi-process crash dialogs fit persistent SystemUI/launcher restarting; SystemUI binds `TouchInteractionService` at boot (`TouchInteractionService.java:189-220,740-895`; manifest `work/quickstep/AndroidManifest.xml:73-80`); public [#7508](https://github.com/LawnchairLauncher/lawnchair/issues/7508) shows `LauncherProxyService: Binding died of 'ComponentInfo{.../com.android.quickstep.TouchInteractionService}', try reconnecting`; [#6646](https://github.com/LawnchairLauncher/lawnchair/issues/6646) reports ANR/navbar loss/crash loop on LOS 23.2. Whether other processes crashed independently or were dragged down is **unknown**. | Repeating `FATAL EXCEPTION` blocks for `app.lawnchair.upbox` and/or `com.android.systemui` (or other processes), `LauncherProxyService: Binding died of ...`, `ActivityManager: Process ... has died`, `ANR in ...`; the first fatal stack identifies the trigger. | high |
| 3 | Missing privapp-permissions or hidden-API allowlist entry for `app.lawnchair.upbox` | Boot path needs hidden `InputManagerGlobal.monitorGestureInput` (`InputMonitorCompat.java:42-46`) and `MONITOR_INPUT` (`quickstep/AndroidManifest.xml:39`); QuickSwitch writes `privapp-permissions-app.lawnchair.upbox.xml` and `<pkg>-hiddenapi-package-whitelist.xml` (`module/quickswitch:276-291`), but presence/effectiveness on iodeOS and KernelSU-Next mount state are **unknown**; section 2 lists other privileged permissions. | `FATAL EXCEPTION` in `TouchInteractionService` at `initInputMonitor`/`InputMonitorCompat.<init>` with `SecurityException: Permission Denial: ... requires android.permission.MONITOR_INPUT` or `NoSuchMethodError`/`NoSuchFieldError` for `InputManagerGlobal.monitorGestureInput`; `PackageManager: Privileged permission ... for package app.lawnchair.upbox ... not in privapp-permissions allowlist` / `PermissionManagerService` privapp violation; `Accessing hidden ...` warnings. | medium |
| 4 | Systemized copy vs user copy conflict (two APKs, same package) | QuickSwitch systemizes one copy into `/system/priv-app/QuickSwitch-...apk` and leaves the `/data/app` copy (`module/quickswitch:253,261-274`); Android 16 duplicate/systemized update behavior is **unknown** (section 5). No evidence in this incident that both copies conflicted; could also demote the active copy out of priv-app and cause row 3. | `PackageManager` scan/duplicate/signature lines naming `app.lawnchair.upbox` or `QuickSwitch-app.lawnchair.upbox-*`/`DuplicatePackage`; `dumpsys package app.lawnchair.upbox` showing a `/data/app/...` `codePath` without privileged flags while `/system/priv-app/...` copy exists (exact PM log wording on Android 16 **unknown**). | low |
| 5 | Package or signature checks in the compat layer | Section 3 verified no self-package/signature check in `compatLib`/`LawnchairQuickstepCompat.kt:52-62`; `LawnchairApp.checkRecentsComponent()` uses runtime `packageName` (`LawnchairApp.kt:253-275`); QuickSwitch `--ch` accepts arbitrary package and hardcodes `com.android.quickstep.RecentsActivity` (`module/quickswitch:242-253,302-305`). Only platform signature/overlay trust and signature-only permission grants remain possible, not compat-layer code. | Absence of a compat-layer signature exception; if present: `FATAL EXCEPTION` with `SecurityException`/`signature` or `PackageManager: ... signatures do not match`; `config_recentsComponentName (...) is not Lawnchair, disabling recents` (`LawnchairApp.kt:270`) would mean detection/package mismatch (not crash). | low |
| 6 | A build without Quickstep sources (ruled out for the documented build) | Section 1 verified `assembleLawnWithQuickstepGithubRelease`, `withQuickstep` source sets, and the built APK contains 941 `com.android.quickstep.*` classes including `TouchInteractionService`/`RecentsActivity`; `out/upbox-0437e04.apk` manifest has both components. Only installing a different/wrong APK could invalidate this (**unknown** which APK was installed). | `ClassNotFoundException: com.android.quickstep.TouchInteractionService` / `RecentsActivity`, `Unable to instantiate service com.android.quickstep.TouchInteractionService`, `ActivityNotFoundException`, or missing component in `dumpsys package`. | low |

### Still unknown

- Which process produced the first fatal exception, which other processes showed dialogs, and the
  exact dialog texts; no logcat, pstore/console-ramoops or tombstone was captured.
- Which Wobblechair APK/versionCode was installed and whether it was the fresh
  `out/upbox-0437e04.apk`; whether Wobblechair was also the default Home app; gesture vs 3-button
  navigation mode; whether taskbar was enabled.
- iodeOS build fingerprint, `SDK_INT`/`SDK_INT_FULL` and whether its SystemUI/WM Shell uses the
  Android 16.0-initial or newer AIDL; whether iodeOS modified any hidden API/SystemUI resource
  used by Quickstep.
- Whether QuickSwitch `--ch` succeeded cleanly, what `module/quickswitch` logs/`/sdcard/Documents/quickswitch/`
  contain, whether the overlay/priv-app copy/allowlist XMLs were actually mounted and parsed, and
  which APK copy (`/data/app` vs `/system/priv-app`) PackageManager selected.
- KernelSU-Next version/metamodule state and whether SELinux denied any access to the module files.

## 11. Attempt checklist

Work through in order; stop and roll back at the first sign of a crash-dialog loop. Logs may
contain personal data: the capture helper writes only to `~/qs-logs` (never inside this repo), and
logs must never be committed or shared unreviewed.

1. **Wobblechair backup first.** Create a current Wobblechair backup (Settings > Backup and
   restore) and verify the backup file exists; also keep a full device backup if available. Record
   the installed APK path/versionCode (`adb shell dumpsys package app.lawnchair.upbox | grep -E
   'versionCode|versionName|codePath'`) and keep the APK file used for the test.
2. **Keep the stock launcher.** Confirm the stock launcher is installed and enabled (Settings >
   Apps > Default apps > Home app shows it) and do not uninstall or freeze it. Note how to switch
   the Home app back.
3. **Start capture before activation.** On Dennis's computer, from this repo:
   ```bash
   ./scripts/quickswitch-capture.sh
   ```
   The script checks that `adb` exists and that exactly one authorized device is listed, then runs
   `adb logcat -b all -v threadtime` into `~/qs-logs/<timestamp>.log`; Ctrl-C stops it and prints
   `PASS` or `FAIL` with the log path. Because `adb logcat` ends when USB drops during reboot, start
   the script again as soon as adb sees the phone after reboot and keep it running through
   unlock/any crash loop.
4. **Record state and old QuickSwitch logs before changing anything** (second terminal):
   ```bash
   adb shell pm path app.lawnchair.upbox
   adb shell getprop ro.build.version.sdk
   adb shell getprop ro.build.fingerprint
   adb shell "su -c 'ksud module list'"
   adb shell "su -c 'cmd overlay list | grep -i QuickSwitch'"
   adb shell ls -la /sdcard/Documents/quickswitch/ 2>/dev/null
   ```
   If `/sdcard/Documents/quickswitch/` still holds logs from the failed 2026-12-16 attempt, copy
   them off and inspect them (QuickSwitch copies module logs there on invocation).
5. **Activate:**
   ```bash
   adb shell "su -c '/data/adb/modules/quickswitch/quickswitch --ch=app.lawnchair.upbox'"
   adb shell su -c reboot
   ```
   Keep capture running/restart it when adb reconnects; let the system boot and watch the log for
   the first fatal exception. If the phone becomes unusable, stop and roll back immediately:
   ```bash
   # Rollback option A: disable the module via ksud
   adb shell "su -c 'ksud module disable quickswitch'"
   adb shell su -c reboot

   # Rollback option B: create the disable file directly
   adb shell "su -c 'touch /data/adb/modules/quickswitch/disable'"
   adb shell su -c reboot
   ```
   (`/data/adb/modules/quickswitch/quickswitch --reset` also removes overlay/privapp copy/allowlists;
   existing section 7 notes `--reset` deletes `disable`, so reset first and then disable if a full
   rollback is wanted. If adb is unavailable, use KernelSU-Next safe mode/recovery as in section 7.)
6. **Stop capture with Ctrl-C** and note the printed `PASS: log saved to ...` path. Keep the log
   outside git; never commit or share it unreviewed.
7. **Find the first fatal exception** (replace `$LOG` with the printed path):
   ```bash
   LOG=~/qs-logs/<timestamp>.log
   grep -nE 'FATAL EXCEPTION|AndroidRuntime|avc: denied|PackageManager|privapp-permissions|Privileged permission' "$LOG" | head -100
   grep -nE 'app\.lawnchair\.upbox|com\.android\.systemui|TouchInteractionService|RecentsActivity|LauncherProxyService|BadParcelableException|NoSuchMethodError|NoSuchFieldError|SecurityException|Resources\$NotFoundException|ANR in' "$LOG" | head -100
   ```
   Open the log around the earliest `FATAL EXCEPTION` / `AndroidRuntime` line and record the process
   name, exception, stack frames, any `PackageManager`/privapp-permission line and any
   `avc: denied` line. Also record whether the first crash is in `app.lawnchair.upbox`,
   `com.android.systemui` or another process, and whether `cmd overlay list` showed the QuickSwitch
   overlay enabled after reboot.

## 12. On-device findings and hardened module tooling (2026-12-18)

Dennis's Fairphone 6 (Android 16 / iodeOS) confirmed the following failure modes. The standalone
module in [tools/kernelsu/upbox_recents](../tools/kernelsu/upbox_recents/README.md) now guards them:

- `android.permission.MANAGE_ACTIVITY_TASKS` has protection level `signature|recents`
  (`prot=signature|recents`) on Android 16. It is granted at boot only to the package configured by
  the static overlay. Without
  `/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk` mounted at boot, only
  `com.android.launcher3` receives the grant and Wobblechair crashes in `TouchInteractionService`
  with `SecurityException: getRootTaskInfo() requires MANAGE_ACTIVITY_TASKS`.
- A leftover legacy fabricated overlay `app.lawnchair.upbox:UpboxRecents` (`.frro`) could make
  `cmd overlay lookup` appear correct after boot without satisfying the boot-time
  `signature|recents` grant. The module's `service.sh` waits for `sys.boot_completed=1`, disables the
  legacy overlay with `cmd overlay disable app.lawnchair.upbox:UpboxRecents` when the static overlay
  is mounted, and logs the result to `upbox-recents.log`.
- A stale `/data/local/tmp/upbox-recents-off` kill switch caused `post-fs-data.sh` to skip mounting
  the overlay even after an explicit module reinstall. `customize.sh` clears that stale file during
  installation and prints a `ui_print` notice; creating the kill switch after installation still
  works for rescue.
- A previous `/data/app/` user install with the same `versionCode` and `UPDATED_SYSTEM_APP` flag
  shadowed `/system_ext/priv-app/Wobblechair/Wobblechair.apk` until
  `pm uninstall-system-updates app.lawnchair.upbox` was run. `customize.sh` detects `/data/app/` in
  `pm path app.lawnchair.upbox` and prints a warning without auto-uninstalling updates (data-loss
  risk). Back up Wobblechair first, then remove the update shadow manually.
- After an update from 0.2.0-dev to 0.3.0-dev (2026-12-27) `dumpsys package` still reported 0.2.0-dev,
  although the new APK was mounted. PackageManager reuses `/data/system/package_cache/*/Wobblechair-*`
  while the package directory is older than the cache file, and the module carries fixed 1980 mtimes.
  `post-fs-data.sh` now deletes the entries of Wobblechair and `QuickSwitchOverlay` on the first boot
  after a module install, and `service.sh` compiles Wobblechair once per install, because Android does
  not compile a replaced system app at boot (status `run-from-apk-fallback`).
- `[x] xyz.paphonb.quickswitch.overlay` in `cmd overlay list android` is this module's own static
  overlay compiled from `overlay-src/AndroidManifest.xml`; it is not the removed QuickSwitch module.
- KernelSU Next reads `description=` from `/data/adb/modules/upbox_recents/module.prop` dynamically
  and runs `action.sh` when the module's Action button is tapped. The shared `status.sh` helper
  atomically replaces only `description=` through a temporary file and rename while preserving all
  other keys. `post-fs-data.sh` writes the kill-switch `[SKIP]` or mount-failure `[ERR]` status;
  `service.sh` probes overlay mount, `MANAGE_ACTIVITY_TASKS: granted=true`, `pm path`,
  `TouchInteractionService` (`isDefaultHome` and `homeAndOverviewSame`), and legacy overlay state
  after boot, logs results to `upbox-recents.log`, and updates `module.prop` `description=` to
  `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`,
  `[WARN] Active, shadowed by /data/app update (backup + pm uninstall-system-updates)`,
  `[SKIP] Kill switch /data/local/tmp/upbox-recents-off present`,
  `[ERR] Overlay mount failed`, or `[ERR] MANAGE_ACTIVITY_TASKS not granted`.
- `action.sh` provides the non-destructive on-demand status report for the KernelSU Next Action
  button and refreshes the same `module.prop` `description=`.
- `tools/kernelsu/upbox_recents/verify-device.sh [local-wobblechair.apk]` verifies the module log,
  mounted overlay APK, kill switch absence, `MANAGE_ACTIVITY_TASKS: granted=true`, active static and
  inactive legacy overlays, `codePath=/system_ext/priv-app/Wobblechair`, absence of a `/data/app/`
  `UPDATED_SYSTEM_APP` shadow, `TouchInteractionService` `isDefaultHome`/`homeAndOverviewSame`,
  `action.sh`/`status.sh` installation, the dynamic `module.prop` status, and optionally the APK
  SHA-256.

The earlier QuickSwitch sections above remain as background research and rollback history.
