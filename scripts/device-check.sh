#!/usr/bin/env bash
# Read-only health check for Wobblechair on a connected device.
# Respects ANDROID_SERIAL. Never modifies device state.
set -uo pipefail

PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="$PACKAGE/com.android.quickstep.RecentsActivity"
MODULE_ID=upbox_recents
MODULE_DIR="/data/adb/modules/$MODULE_ID"
MODULE_PROP="$MODULE_DIR/module.prop"
MODULE_LOG="$MODULE_DIR/upbox-recents.log"
KILL_SWITCH=/data/local/tmp/upbox-recents-off
PACKAGE_CACHE=/data/system/package_cache
PROFILE_MENU="KernelSU-Next Manager: Superuser > Wobblechair > Custom > Umount modules (OFF)"

failures=0

usage() {
    cat <<'EOF'
Usage: scripts/device-check.sh

Read-only Wobblechair health check for one authorized adb device.
Set ANDROID_SERIAL to select a device when more than one is connected.

Prints PASS, FAIL, WARN, SKIP or MANUAL lines and exits 0 only when no check
reported FAIL. WARN marks a state that works but should be looked at.
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
    '')
        ;;
    *)
        usage >&2
        printf 'FAIL: unexpected argument: %s\n' "$1" >&2
        exit 2
        ;;
esac

say() { printf '%s\n' "$*"; }
pass() { say "PASS: $*"; }
fail_check() {
    say "FAIL: $*"
    failures=$((failures + 1))
}
warn_check() { say "WARN: $*"; }
skip_check() { say "SKIP: $*"; }
manual_check() { say "MANUAL: $*"; }

if ! command -v adb >/dev/null 2>&1; then
    fail_check "adb was not found on PATH"
    exit 1
fi

adb_cmd() {
    if [[ -n ${ANDROID_SERIAL:-} ]]; then
        adb -s "$ANDROID_SERIAL" "$@" </dev/null
    else
        adb "$@" </dev/null
    fi
}

device_state=$(adb_cmd get-state 2>/dev/null | tr -d '\r' | head -n1 || true)
if [[ $device_state != device ]]; then
    fail_check "no authorized adb device is reachable${device_state:+ (state: $device_state)}"
    exit 1
fi
pass "device reachable${ANDROID_SERIAL:+ (serial $ANDROID_SERIAL)}"

emulator_qemu=$(adb_cmd shell getprop ro.kernel.qemu 2>/dev/null | tr -d '\r' | head -n1 || true)
is_emulator=0
if [[ $emulator_qemu == 1 ]]; then
    is_emulator=1
fi

root_adbd=0
id_output=$(adb_cmd shell id 2>/dev/null | tr -d '\r' || true)
if [[ $id_output == *'uid=0(root)'* ]]; then
    root_adbd=1
fi

root_shell() {
    local command=$1
    if ((root_adbd == 1)); then
        adb_cmd shell "$command" 2>/dev/null | tr -d '\r'
    else
        adb_cmd shell "su -c '$command'" 2>/dev/null | tr -d '\r'
    fi
}

# KernelSU-Next provides `ksud profile get <package>` (Profile::Get in
# userspace/ksud/src/cli.rs), which prints the app profile as JSON including
# non_root.umount_modules. Use it when available; otherwise report MANUAL.
ksud_path=$(root_shell "command -v ksud" || true)
ksud_path=${ksud_path%%$'\n'*}
if [[ -z $ksud_path ]]; then
    ksud_path=$(root_shell "test -x /data/adb/ksu/bin/ksud && echo /data/adb/ksu/bin/ksud" || true)
fi
ksud_available=0
if [[ -n $ksud_path ]]; then
    ksud_available=1
    pass "ksud present ($ksud_path)"
elif ((is_emulator == 1)); then
    skip_check "ksud not present (emulator without KernelSU-Next)"
else
    fail_check "ksud is not present or not reachable through root"
fi

# Module directory, its disable file and the stale kill switch.
module_dir_exists=0
if [[ $(root_shell "test -d $MODULE_DIR && echo present" || true) == present ]]; then
    module_dir_exists=1
fi
module_checks_skipped=0
if ((module_dir_exists == 0 && is_emulator == 1 && ksud_available == 0)); then
    module_checks_skipped=1
    skip_check "module directory $MODULE_DIR is not present (needs KernelSU-Next ksud; emulator)"
    skip_check "module disable file check skipped (needs KernelSU-Next module; emulator)"
    skip_check "stale kill switch check skipped (needs KernelSU-Next module; emulator)"
fi

if ((module_checks_skipped == 0)); then
    if ((module_dir_exists == 1)); then
        pass "module directory exists: $MODULE_DIR"
    else
        fail_check "module directory missing: $MODULE_DIR"
    fi

    disable_state=$(root_shell "if [ -e $MODULE_DIR/disable ] || [ -L $MODULE_DIR/disable ]; then echo present; else echo absent; fi" || true)
    if [[ $disable_state == absent ]]; then
        pass "no module disable file: $MODULE_DIR/disable"
    else
        fail_check "module disable file is present: $MODULE_DIR/disable"
    fi

    kill_switch_state=$(root_shell "if [ -e $KILL_SWITCH ] || [ -L $KILL_SWITCH ]; then echo present; else echo absent; fi" || true)
    if [[ $kill_switch_state == absent ]]; then
        pass "no stale kill switch: $KILL_SWITCH"
    else
        fail_check "stale kill switch is present: $KILL_SWITCH"
    fi
fi

# Installed package state, shared by version, codePath, flag and permission checks.
pkg_dump=$(adb_cmd shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
pkg_version_name=$(printf '%s\n' "$pkg_dump" |
    sed -n 's/.*versionName=\([^[:space:]]*\).*/\1/p' | head -n1)
pkg_version_code=$(printf '%s\n' "$pkg_dump" |
    sed -n 's/.*versionCode=\([0-9][0-9]*\).*/\1/p' | head -n1)
code_path=$(printf '%s\n' "$pkg_dump" |
    sed -n 's/.*codePath=\([^[:space:]]*\).*/\1/p' | head -n1)

print_version_mismatch_help() {
    local adb_hint="adb${ANDROID_SERIAL:+ -s $ANDROID_SERIAL}"
    if [[ $code_path != /system_ext/* ]]; then
        say "  Likely cause: Android runs ${code_path:-no installed copy} instead of the module copy, see the codePath check below."
        return
    fi
    say "  Likely cause: PackageManager reused a stale entry in $PACKAGE_CACHE, or the phone was not rebooted since the module install."
    say "  Delete only the Wobblechair and QuickSwitchOverlay entries, then reboot:"
    say "    $adb_hint shell \"su -c 'rm -f $PACKAGE_CACHE/*/Wobblechair-* $PACKAGE_CACHE/*/QuickSwitchOverlay-*'\""
    say "    $adb_hint reboot"
}

if ((module_checks_skipped == 1)); then
    skip_check "module.prop version match with installed $PACKAGE skipped (needs KernelSU-Next module; emulator)"
else
    module_prop=$(root_shell "cat $MODULE_PROP" || true)
    module_version=$(printf '%s\n' "$module_prop" |
        sed -n 's/^version=//p' | head -n1)
    module_version_code=$(printf '%s\n' "$module_prop" |
        sed -n 's/^versionCode=//p' | head -n1)
    if [[ -z $module_version || -z $module_version_code ]]; then
        fail_check "could not read version and versionCode from $MODULE_PROP"
    elif [[ -z $pkg_version_name || -z $pkg_version_code ]]; then
        fail_check "could not read installed versionName and versionCode for $PACKAGE"
    elif [[ $module_version == "v$pkg_version_name" &&
        $module_version_code == "$pkg_version_code" ]]; then
        pass "module.prop version=$module_version versionCode=$module_version_code matches installed versionName=$pkg_version_name versionCode=$pkg_version_code"
    else
        fail_check "module.prop version=${module_version:-missing} versionCode=${module_version_code:-missing} does not match installed versionName=${pkg_version_name:-missing} versionCode=${pkg_version_code:-missing}"
        print_version_mismatch_help
    fi
fi

# Active codePath under /system_ext and no UPDATED_SYSTEM_APP shadow flag.
if [[ $code_path == /system_ext/* ]]; then
    pass "codePath is under /system_ext: $code_path"
else
    fail_check "codePath is '${code_path:-missing}', expected a path under /system_ext"
fi

if grep -Fq 'UPDATED_SYSTEM_APP' <<<"$pkg_dump"; then
    fail_check "dumpsys package reports UPDATED_SYSTEM_APP (remove the /data/app shadow with pm uninstall-system-updates)"
else
    pass "dumpsys package has no UPDATED_SYSTEM_APP flag"
fi

# Dexopt status: the module compiles once in the background after an install.
dexopt_status=$(adb_cmd shell dumpsys package dexopt 2>/dev/null | tr -d '\r' |
    sed -n "/^ *\\[$PACKAGE\\]\$/,/status=/s/.*\\[status=\\([^]]*\\)\\].*/\\1/p" | head -n1 || true)
case $dexopt_status in
    speed | speed-profile | everything | everything-profile)
        pass "dexopt status is $dexopt_status (compiled)"
        ;;
    *)
        warn_check "dexopt status is ${dexopt_status:-unknown} (not compiled); right after a module install wait a few minutes, otherwise run: adb${ANDROID_SERIAL:+ -s $ANDROID_SERIAL} shell pm compile -m speed -f $PACKAGE"
        ;;
esac

# Boot-time static overlay supplies config_recentsComponentName.
recents_component=$(adb_cmd shell cmd overlay lookup android \
    android:string/config_recentsComponentName 2>/dev/null | tr -d '\r' | head -n1 || true)
if [[ $recents_component == "$RECENTS_COMPONENT" ]]; then
    pass "config_recentsComponentName = $recents_component"
else
    fail_check "config_recentsComponentName = '${recents_component:-missing}', expected $RECENTS_COMPONENT"
fi

# Privileged task permission is granted.
if grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=true' <<<"$pkg_dump" &&
    ! grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=false' <<<"$pkg_dump"; then
    pass "MANAGE_ACTIVITY_TASKS: granted=true"
else
    fail_check "MANAGE_ACTIVITY_TASKS: granted=true missing for $PACKAGE"
fi

# Overlay window permissions for the Recents search window are install-granted.
if grep -Fq 'android.permission.INTERNAL_SYSTEM_WINDOW: granted=true' <<<"$pkg_dump"; then
    pass "android.permission.INTERNAL_SYSTEM_WINDOW: granted=true"
else
    fail_check "android.permission.INTERNAL_SYSTEM_WINDOW: granted=true missing for $PACKAGE"
fi
if grep -Fq 'android.permission.SYSTEM_APPLICATION_OVERLAY: granted=true' <<<"$pkg_dump"; then
    pass "android.permission.SYSTEM_APPLICATION_OVERLAY: granted=true"
else
    fail_check "android.permission.SYSTEM_APPLICATION_OVERLAY: granted=true missing for $PACKAGE"
fi

# Module boot log recorded the overlay mount.
if ((module_checks_skipped == 1)); then
    skip_check "module log PASS check skipped (needs KernelSU-Next module; emulator)"
else
    module_log=$(root_shell "cat $MODULE_LOG" || true)
    if grep -Fq 'PASS: overlay mounted' <<<"$module_log"; then
        pass "module log contains 'PASS: overlay mounted': $MODULE_LOG"
    else
        fail_check "module log does not contain 'PASS: overlay mounted': $MODULE_LOG"
    fi
fi

# Crash buffer since boot has no entry naming the Wobblechair package.
if crash_raw=$(adb_cmd logcat -b crash -d 2>/dev/null); then
    crash_log=$(printf '%s\n' "$crash_raw" | tr -d '\r')
    if grep -Fq "$PACKAGE" <<<"$crash_log"; then
        fail_check "logcat -b crash contains an entry for $PACKAGE since boot"
    else
        pass "logcat -b crash has no $PACKAGE entry since boot"
    fi
else
    fail_check "could not read logcat -b crash"
fi

# KernelSU-Next app profile: non_root.umount_modules must be false.
if ((ksud_available == 0)); then
    if ((is_emulator == 1)); then
        skip_check "KernelSU-Next Umount modules state skipped (needs ksud; emulator)"
    else
        manual_check "KernelSU-Next Umount modules state unavailable without ksud; set $PROFILE_MENU"
    fi
else
    profile_json=$(root_shell "$ksud_path profile get $PACKAGE" || true)
    umount_modules=$(printf '%s\n' "$profile_json" |
        sed -n 's/.*"umount_modules"[[:space:]]*:[[:space:]]*\(true\|false\).*/\1/p' |
        head -n1)
    if [[ $umount_modules == false ]]; then
        pass "KernelSU-Next Umount modules is OFF for $PACKAGE (ksud profile get)"
    elif [[ $umount_modules == true ]]; then
        fail_check "KernelSU-Next Umount modules is ON for $PACKAGE; set $PROFILE_MENU"
    else
        manual_check "could not read non_root.umount_modules with ksud profile get; set $PROFILE_MENU"
    fi
fi

if ((failures > 0)); then
    exit 1
fi
exit 0
