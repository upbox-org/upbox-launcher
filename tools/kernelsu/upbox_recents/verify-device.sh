#!/usr/bin/env bash
# Verify the installed upbox_recents KernelSU-Next module on a connected device.
# Every device command runs through a single-line `su -c` invocation compatible
# with KernelSU-Next.
set -uo pipefail

PACKAGE=app.lawnchair.upbox
MODULE_LOG=/data/adb/modules/upbox_recents/upbox-recents.log
KILL_SWITCH=/data/local/tmp/upbox-recents-off
STATIC_OVERLAY=xyz.paphonb.quickswitch.overlay
LEGACY_OVERLAY=app.lawnchair.upbox:UpboxRecents
SYSTEM_APK=/system_ext/priv-app/Wobblechair/Wobblechair.apk

usage() {
    cat <<'EOF'
Usage: verify-device.sh [local-wobblechair.apk]

Verifies the installed upbox_recents module on one authorized adb device:
  (a) upbox-recents.log has "PASS: overlay mounted" and no kill switch is present
  (b) MANAGE_ACTIVITY_TASKS is granted=true
  (c) xyz.paphonb.quickswitch.overlay is active and legacy
      app.lawnchair.upbox:UpboxRecents is disabled
  (d) codePath is /system_ext/priv-app/Wobblechair with no /data/app/
      UPDATED_SYSTEM_APP shadow
  (e) optional local APK SHA-256 matches the installed module APK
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

if (( failures > 0 )); then
    printf 'FAIL: %d check(s) failed\n' "$failures" >&2
    exit 1
fi
printf 'PASS: all upbox_recents device checks passed\n'
