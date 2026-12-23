#!/usr/bin/env bash
# Direct Boot proof on the upbox-recents AVD with the /system_ext copy.
# Sets a PIN, reboots, verifies the Launcher process starts while user 0 is
# RUNNING_LOCKED with no crash entry, then unlocks and checks Launcher/Overview.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)

AVD_PORT=${UPBOX_RECENTS_PORT:-5558}
SERIAL="emulator-$AVD_PORT"
BOOT_TIMEOUT=${UPBOX_BOOT_TIMEOUT:-420}
PIN=1234

PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="$PACKAGE/com.android.quickstep.RecentsActivity"

PIN_SET=0

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
fail_check() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

sdk_root() {
    local candidate
    for candidate in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}"; do
        if [[ -n $candidate && -d $candidate ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    for candidate in \
        "$ROOT_DIR/work/local.properties" \
        "$ROOT_DIR/local.properties"; do
        if [[ -f $candidate ]]; then
            candidate=$(sed -n 's/^sdk\.dir=//p' "$candidate" | head -n1)
            if [[ -n $candidate && -d $candidate ]]; then
                printf '%s\n' "$candidate"
                return 0
            fi
        fi
    done
    for candidate in "$HOME/Android/Sdk" "$HOME/opt/android-sdk"; do
        if [[ -d $candidate ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    fail_check "Android SDK not found (set ANDROID_SDK_ROOT)"
}

setup_tools() {
    SDK_DIR=$(sdk_root)
    ADB="$SDK_DIR/platform-tools/adb"
    [[ -x $ADB ]] || fail_check "adb missing: $ADB"
    export ANDROID_SDK_ROOT=$SDK_DIR
    export ANDROID_HOME=$SDK_DIR
}

adb_cmd() { timeout 30 "$ADB" -s "$SERIAL" "$@"; }
adb_shell() { adb_cmd shell "$@"; }

cleanup() {
    local rc=$?
    trap - EXIT
    if ((PIN_SET == 1)); then
        timeout 20 "$ADB" -s "$SERIAL" shell locksettings clear --old "$PIN" \
            >/dev/null 2>&1 || true
    fi
    exit "$rc"
}

setup_tools
trap cleanup EXIT

state=$(adb_cmd get-state 2>/dev/null | tr -d '\r' || true)
[[ $state == device ]] || fail_check "emulator $SERIAL is not reachable (state: ${state:-none})"
booted=$(adb_shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
[[ $booted == 1 ]] || fail_check "emulator $SERIAL is not booted; run scripts/emu-recents.sh setup"

id_out=$(adb_shell id 2>/dev/null | tr -d '\r' || true)
if [[ $id_out != *'uid=0(root)'* ]]; then
    adb_cmd root >/dev/null 2>&1 || true
    for _ in $(seq 1 15); do
        id_out=$(adb_shell id 2>/dev/null | tr -d '\r' || true)
        [[ $id_out == *'uid=0(root)'* ]] && break
        sleep 1
    done
fi
[[ $id_out == *'uid=0(root)'* ]] ||
    fail_check "adb root is required for an empty crash buffer and locksettings"

paths=$(adb_shell pm path "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
if [[ $paths == *"/system_ext/priv-app/Wobblechair/"* && $paths != *"/data/app/"* ]]; then
    pass "Wobblechair is the /system_ext priv-app copy"
else
    fail_check "Wobblechair is not the /system_ext copy (pm path: ${paths:-empty}); run scripts/emu-recents.sh setup"
fi
recents=$(adb_shell cmd overlay lookup android \
    android:string/config_recentsComponentName 2>/dev/null | tr -d '\r' | head -n1 || true)
[[ $recents == "$RECENTS_COMPONENT" ]] ||
    fail_check "Wobblechair is not the active Recents provider (${recents:-empty})"

# Start from a known PIN state and an empty crash buffer.
adb_shell locksettings clear --old "$PIN" >/dev/null 2>&1 || true
if adb_shell locksettings set-pin "$PIN" >/dev/null 2>&1; then
    PIN_SET=1
    pass "locksettings set PIN"
else
    fail_check "locksettings set-pin $PIN failed"
fi
if adb_shell logcat -b crash -c >/dev/null 2>&1; then
    pass "crash log cleared before reboot"
else
    fail_check "could not clear logcat -b crash before reboot"
fi

old_boot_id=$(adb_shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
adb_cmd reboot >/dev/null 2>&1 || fail_check "adb reboot failed"
say "==> waiting for reboot with PIN locked"
saw_offline=0
deadline=$((SECONDS + BOOT_TIMEOUT))
reconnected=0
while ((SECONDS < deadline)); do
    st=$(timeout 5 "$ADB" -s "$SERIAL" get-state 2>/dev/null | tr -d '\r' || true)
    if [[ $st != device ]]; then
        saw_offline=1
    elif ((saw_offline == 1)); then
        new_boot_id=$(timeout 10 "$ADB" -s "$SERIAL" shell \
            cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
        complete=$(timeout 10 "$ADB" -s "$SERIAL" shell \
            getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
        if [[ -n $new_boot_id && $new_boot_id != "$old_boot_id" && $complete == 1 ]]; then
            reconnected=1
            break
        fi
    fi
    sleep 2
done
((reconnected == 1)) || fail_check "device did not finish rebooting within ${BOOT_TIMEOUT}s"
# adbd may not be root after the reboot; root does not unlock the user.
id_out=$(adb_shell id 2>/dev/null | tr -d '\r' || true)
if [[ $id_out != *'uid=0(root)'* ]]; then
    adb_cmd root >/dev/null 2>&1 || true
    for _ in $(seq 1 15); do
        id_out=$(adb_shell id 2>/dev/null | tr -d '\r' || true)
        [[ $id_out == *'uid=0(root)'* ]] && break
        sleep 1
    done
fi
pass "rebooted with PIN set"

# Prove user 0 is locked and do not unlock until the proof is complete.
locked=0
for _ in $(seq 1 30); do
    user_dump=$(adb_shell dumpsys user 2>/dev/null | tr -d '\r' || true)
    if grep -Eq 'State: RUNNING_LOCKED' <<<"$user_dump"; then
        locked=1
        break
    fi
    if grep -Eq 'State: RUNNING_UNLOCKED' <<<"$user_dump"; then
        fail_check "user 0 is RUNNING_UNLOCKED before the proof; proof void"
    fi
    sleep 1
done
((locked == 1)) || fail_check "user 0 is not RUNNING_LOCKED before unlock; proof void"
pass "user 0 state is RUNNING_LOCKED before unlock"

# Wait for the direct-boot-aware Recents service to start the launcher process.
pid=
for _ in $(seq 1 60); do
    pid=$(adb_shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
    [[ -n $pid ]] && break
    sleep 1
done
[[ -n $pid ]] || fail_check "pidof $PACKAGE is empty before unlock; proof void"
for _ in $(seq 1 10); do
    sleep 1
    now_pid=$(adb_shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
    now_dump=$(adb_shell dumpsys user 2>/dev/null | tr -d '\r' || true)
    if [[ -z $now_pid ]]; then
        fail_check "launcher process died before unlock; proof void"
    fi
    if ! grep -Eq 'State: RUNNING_LOCKED' <<<"$now_dump"; then
        fail_check "user 0 left RUNNING_LOCKED before unlock; proof void"
    fi
done
pass "pidof $PACKAGE returns process $pid alive while user 0 is RUNNING_LOCKED"

crash=$(adb_shell logcat -b crash -d 2>/dev/null | tr -d '\r' || true)
if grep -Fq "$PACKAGE" <<<"$crash"; then
    printf 'FAIL: logcat -b crash contains %s before unlock; proof void:\n' "$PACKAGE" >&2
    printf '%s\n' "$crash" | head -n 20 >&2
    exit 1
fi
pass "logcat -b crash has no $PACKAGE entry before unlock"

# Unlock with the PIN and wait for user 0 to leave RUNNING_LOCKED.
size=$(adb_shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/^Physical size: \([0-9]\+\)x\([0-9]\+\)/\1 \2/p' | tail -n1)
read -r width height <<<"${size:-1080 2400}"
width=${width:-1080}
height=${height:-2400}
unlocked=0
for _ in $(seq 1 3); do
    adb_shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    sleep 1
    adb_shell input swipe "$((width / 2))" "$((height * 85 / 100))" \
        "$((width / 2))" "$((height * 25 / 100))" 300 >/dev/null 2>&1 || true
    sleep 1
    adb_shell input text "$PIN" >/dev/null 2>&1 || true
    sleep 1
    adb_shell input keyevent KEYCODE_ENTER >/dev/null 2>&1 || true
    for _ in $(seq 1 10); do
        sleep 1
        user_dump=$(adb_shell dumpsys user 2>/dev/null | tr -d '\r' || true)
        if grep -Eq 'State: RUNNING_UNLOCKED' <<<"$user_dump"; then
            unlocked=1
            break
        fi
    done
    ((unlocked == 1)) && break
done
((unlocked == 1)) || fail_check "device did not unlock with PIN $PIN"
pass "user 0 state is RUNNING_UNLOCKED after PIN unlock"

# Launcher check after unlock.
adb_shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
focused=0
for _ in $(seq 1 30); do
    focus=$(adb_shell dumpsys window 2>/dev/null | tr -d '\r' | grep 'mCurrentFocus=' || true)
    if [[ $focus == *"$PACKAGE/"* ]]; then
        focused=1
        break
    fi
    sleep 1
done
launcher_pid=$(adb_shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' | awk '{print $1}' || true)
if ((focused == 1)) && [[ -n $launcher_pid ]]; then
    pass "launcher $PACKAGE is running (pid $launcher_pid) and focused after unlock"
else
    fail_check "launcher not focused after unlock (focus: ${focus:-unknown})"
fi

# Overview check after unlock: open Settings, swipe up, look for Overview.
adb_shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb_shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1 || true
sleep 3
x=$((width / 2))
start_y=$((height - 20))
end_y=$((height * 80 / 100))
overview=0
for _ in 1 2; do
    adb_shell input swipe "$x" "$start_y" "$x" "$end_y" 8000 >/dev/null 2>&1 || true
    for _ in $(seq 1 15); do
        top=$(adb_shell dumpsys activity activities 2>/dev/null | tr -d '\r' |
            sed -n '/topResumedActivity=/p' | head -n1 || true)
        if [[ $top == *"$PACKAGE/com.android.quickstep.RecentsActivity"* ]]; then
            overview=1
            break
        fi
        if adb_shell uiautomator dump /sdcard/upbox-directboot-ui.xml >/dev/null 2>&1; then
            ui=$(adb_shell cat /sdcard/upbox-directboot-ui.xml 2>/dev/null | tr -d '\r' || true)
            if [[ $ui == *':id/overview_panel"'* ||
                $ui == *':id/task_view_single"'* ||
                $ui == *':id/action_screenshot"'* ]]; then
                overview=1
                break
            fi
        fi
        sleep 1
    done
    ((overview == 1)) && break
    sleep 1
done
((overview == 1)) || fail_check "Overview did not open after unlock (top: ${top:-unknown})"
pass "Overview opens after unlock"
adb_shell rm -f /sdcard/upbox-directboot-ui.xml >/dev/null 2>&1 || true

if adb_shell locksettings clear --old "$PIN" >/dev/null 2>&1; then
    PIN_SET=0
    pass "PIN cleared with locksettings clear --old $PIN"
else
    fail_check "locksettings clear --old $PIN failed"
fi
pass "direct boot proof complete"
