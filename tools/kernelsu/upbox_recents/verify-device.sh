#!/usr/bin/env bash
# Verify the installed upbox_recents KernelSU-Next module on a connected device.
# Every device command runs through a single-line `su -c` invocation compatible
# with KernelSU-Next.
set -uo pipefail

PACKAGE=app.lawnchair.upbox
MODULE_DIR=/data/adb/modules/upbox_recents
MODULE_LOG=$MODULE_DIR/upbox-recents.log
MODULE_PROP=$MODULE_DIR/module.prop
KILL_SWITCH=/data/local/tmp/upbox-recents-off
OVERLAY_APK=/product/overlay/QuickSwitchOverlay/QuickSwitchOverlay.apk
STATIC_OVERLAY=xyz.paphonb.quickswitch.overlay
LEGACY_OVERLAY=app.lawnchair.upbox:UpboxRecents
SYSTEM_APK=/system_ext/priv-app/Wobblechair/Wobblechair.apk
TIS_COMPONENT=$PACKAGE/com.android.quickstep.TouchInteractionService
EXPECTED_DESCRIPTION='[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted'

usage() {
    cat <<'EOF'
Usage: verify-device.sh [local-wobblechair.apk]

Verifies the installed upbox_recents module on one authorized adb device:
  (a) overlay APK is mounted, upbox-recents.log has "PASS: overlay mounted"
      and no kill switch is present
  (b) MANAGE_ACTIVITY_TASKS is granted=true
  (c) xyz.paphonb.quickswitch.overlay is active and legacy
      app.lawnchair.upbox:UpboxRecents is disabled
  (d) codePath is /system_ext/priv-app/Wobblechair with no /data/app/
      UPDATED_SYSTEM_APP shadow
  (e) optional local APK SHA-256 matches the installed module APK
  (f) TouchInteractionService reports isDefaultHome and homeAndOverviewSame
  (g) action.sh and status.sh are installed and module.prop description shows
      the active status
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
esac
if (( $# > 1 )); then
    usage >&2
    printf 'FAIL: expected at most one argument\n' >&2
    exit 2
fi

if ! command -v adb >/dev/null 2>&1; then
    printf 'FAIL: adb was not found on PATH\n' >&2
    exit 1
fi

apk_path=
if [[ -n ${1:-} ]]; then
    apk_path=$1
    if [[ ! -f $apk_path ]]; then
        printf 'FAIL: local APK not found: %s\n' "$apk_path" >&2
        exit 1
    fi
fi

failures=0
pass() { printf 'PASS: %s\n' "$*"; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    failures=$((failures + 1))
}

# Keep remote commands on one line so KernelSU-Next su -c receives one argument.
device_su() {
    local command=$1
    adb shell "su -c '$command'" 2>/dev/null | tr -d '\r'
}

if ! adb get-state >/dev/null 2>&1; then
    printf 'FAIL: no authorized adb device\n' >&2
    exit 1
fi

# (a) Module log shows a successful overlay mount and no kill switch is present.
log_output=$(device_su "cat $MODULE_LOG")
if grep -Fq 'PASS: overlay mounted' <<<"$log_output" &&
    ! grep -Fq 'SKIP: kill switch' <<<"$log_output"; then
    pass "(a) module log contains PASS: overlay mounted without kill-switch SKIP"
else
    fail "(a) module log missing PASS: overlay mounted or contains a kill-switch SKIP"
fi

overlay_apk_state=$(device_su "if [ -f $OVERLAY_APK ]; then echo present; else echo missing; fi")
if [[ $overlay_apk_state == present ]]; then
    pass "(a) overlay APK mounted at $OVERLAY_APK"
else
    fail "(a) overlay APK missing at $OVERLAY_APK"
fi

kill_switch_state=$(device_su "if [ -e $KILL_SWITCH ] || [ -L $KILL_SWITCH ]; then echo present; else echo absent; fi")
if [[ $kill_switch_state == absent ]]; then
    pass "(a) no kill switch at $KILL_SWITCH"
else
    fail "(a) kill switch exists at $KILL_SWITCH (remove it and reboot)"
fi

# (b) Privileged task permission is granted, and (d) package paths are checked below.
package_dump=$(device_su "dumpsys package $PACKAGE")
if grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=true' <<<"$package_dump" &&
    ! grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=false' <<<"$package_dump"; then
    pass "(b) MANAGE_ACTIVITY_TASKS: granted=true"
else
    fail "(b) MANAGE_ACTIVITY_TASKS is not granted=true"
fi

# (c) Our static overlay is active and the legacy fabricated overlay is not enabled.
overlay_list=$(device_su "cmd overlay list android")
if grep -Fq "[x] $STATIC_OVERLAY" <<<"$overlay_list"; then
    pass "(c) static overlay $STATIC_OVERLAY is active ([x])"
else
    fail "(c) static overlay $STATIC_OVERLAY is not active ([x])"
fi

if grep -Fq "[x] $LEGACY_OVERLAY" <<<"$overlay_list"; then
    fail "(c) legacy overlay $LEGACY_OVERLAY is still enabled ([x])"
elif grep -Fq "[ ] $LEGACY_OVERLAY" <<<"$overlay_list"; then
    pass "(c) legacy overlay $LEGACY_OVERLAY is disabled ([ ])"
else
    pass "(c) legacy overlay $LEGACY_OVERLAY is not active (absent or disabled)"
fi

# (d) Active codePath is the system_ext priv-app copy without an UPDATED_SYSTEM_APP shadow.
code_path=$(printf '%s\n' "$package_dump" |
    awk -F= '/^[[:space:]]*codePath=/{print $2; exit}')
if [[ $code_path == /system_ext/priv-app/Wobblechair ||
    $code_path == /system_ext/priv-app/Wobblechair/* ]]; then
    pass "(d) codePath=$code_path"
else
    fail "(d) codePath is '${code_path:-missing}', expected /system_ext/priv-app/Wobblechair"
fi

pm_path=$(device_su "pm path $PACKAGE")
if grep -Fq '/data/app/' <<<"$pm_path"; then
    fail "(d) pm path contains /data/app/ (UPDATED_SYSTEM_APP shadow)"
elif grep -Fq "$SYSTEM_APK" <<<"$pm_path"; then
    pass "(d) pm path points to $SYSTEM_APK"
else
    fail "(d) pm path does not point to $SYSTEM_APK: ${pm_path:-missing}"
fi

if grep -Fq 'UPDATED_SYSTEM_APP' <<<"$package_dump"; then
    fail "(d) dumpsys package still reports UPDATED_SYSTEM_APP"
else
    pass "(d) no UPDATED_SYSTEM_APP flag in package dump"
fi

# (e) Optional local APK SHA-256 comparison against the installed module copy.
if [[ -n $apk_path ]]; then
    local_sha=$(sha256sum -- "$apk_path" | awk '{print $1}')
    remote_sha=$(device_su "sha256sum $SYSTEM_APK" | awk '{print $1}')
    remote_sha=${remote_sha,,}
    if [[ $remote_sha =~ ^[0-9a-f]{64}$ && $local_sha == "$remote_sha" ]]; then
        pass "(e) SHA-256 matches installed $SYSTEM_APK: $local_sha"
    else
        fail "(e) SHA-256 mismatch: local=${local_sha:-missing} device=${remote_sha:-missing}"
    fi
fi

# (f) TouchInteractionService is dumpable and reports its overview/home state.
tis_dump=$(device_su "dumpsys activity service $TIS_COMPONENT")
tis_default=$(printf '%s\n' "$tis_dump" |
    sed -n 's/^[[:space:]]*isDefaultHome=//p' | head -n 1)
tis_same=$(printf '%s\n' "$tis_dump" |
    sed -n 's/^[[:space:]]*homeAndOverviewSame=//p' | head -n 1)
if [[ -n $tis_default && -n $tis_same ]]; then
    pass "(f) TouchInteractionService isDefaultHome=$tis_default homeAndOverviewSame=$tis_same"
else
    fail "(f) TouchInteractionService dump missing isDefaultHome/homeAndOverviewSame"
fi

# (g) Action button scripts are installed with expected modes and module.prop description is current.
action_mode=$(device_su "stat -c %a $MODULE_DIR/action.sh 2>/dev/null || echo missing")
status_mode=$(device_su "stat -c %a $MODULE_DIR/status.sh 2>/dev/null || echo missing")
action_exec=$(device_su "test -x $MODULE_DIR/action.sh && echo yes || echo no")
status_read=$(device_su "test -r $MODULE_DIR/status.sh && echo yes || echo no")
if [[ $action_exec == yes && $status_read == yes ]]; then
    pass "(g) action.sh is executable (mode $action_mode) and status.sh is readable (mode $status_mode)"
else
    fail "(g) action.sh executable=$action_exec mode=${action_mode:-missing}; status.sh readable=$status_read mode=${status_mode:-missing}; expected action.sh 0755 and status.sh 0644 in $MODULE_DIR"
fi

module_prop=$(device_su "cat $MODULE_PROP")
description=$(printf '%s\n' "$module_prop" |
    sed -n 's/^description=//p' | head -n 1)
if [[ $description == "$EXPECTED_DESCRIPTION" ]]; then
    pass "(g) module.prop description reports active status"
else
    fail "(g) module.prop description is '${description:-missing}', expected '$EXPECTED_DESCRIPTION'"
fi

if (( failures > 0 )); then
    printf 'FAIL: %d check(s) failed\n' "$failures" >&2
    exit 1
fi
printf 'PASS: all upbox_recents device checks passed\n'
