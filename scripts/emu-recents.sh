#!/usr/bin/env bash
# Test the Wobblechair Recents provider on the dedicated upbox-recents AVD.
# The AVD uses the AOSP android-36 default x86_64 image because it allows
# adb root and a writable system partition, unlike the Google Play images.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)

AVD_NAME=${UPBOX_RECENTS_AVD:-upbox-recents}
AVD_PORT=${UPBOX_RECENTS_PORT:-5558}
SERIAL="emulator-$AVD_PORT"
BOOT_TIMEOUT=${UPBOX_BOOT_TIMEOUT:-420}
ADB_TIMEOUT=${UPBOX_ADB_TIMEOUT:-60}
SYSTEM_IMAGE=${UPBOX_RECENTS_IMAGE:-"system-images;android-36;default;x86_64"}

OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
STAGE_DIR="$OUT_DIR/emu-recents"
MODULE_ZIP="$OUT_DIR/upbox-recents-ksu-module.zip"
EMU_LOG="$OUT_DIR/emu-recents-emulator.log"
PID_FILE="$OUT_DIR/emu-recents-emulator.pid"

PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="$PACKAGE/com.android.quickstep.RecentsActivity"
LAUNCHER_COMPONENT="$PACKAGE/app.lawnchair.LawnchairLauncher"
PRIV_XML_NAME="privapp-permissions-$PACKAGE.xml"
HIDDEN_XML_NAME="hiddenapi-package-whitelist-$PACKAGE.xml"

DEVICE_PRIV_DIR=/system_ext/priv-app/Wobblechair
DEVICE_PRIV_APK="$DEVICE_PRIV_DIR/Wobblechair.apk"
DEVICE_PRIV_XML="/system_ext/etc/permissions/$PRIV_XML_NAME"
DEVICE_HIDDEN_XML="/system_ext/etc/sysconfig/$HIDDEN_XML_NAME"
DEVICE_OVERLAY_DIR=/product/overlay/QuickSwitchOverlay
DEVICE_OVERLAY_APK="$DEVICE_OVERLAY_DIR/QuickSwitchOverlay.apk"
DEVICE_MARKS=/data/local/tmp/upbox-recents-setup

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
usage: scripts/emu-recents.sh <command>

  setup   Build or reuse out/upbox-recents-ksu-module.zip, start the
          upbox-recents AVD with -writable-system, push the Wobblechair
          priv-app, XML allowlists and QuickSwitchOverlay to the writable
          system partitions, enable gesture navigation, reboot and compile
          the launcher like the module does on the phone.
  verify  Print PASS/FAIL lines for the Recents provider overlay, the
          MANAGE_ACTIVITY_TASKS grant, the /system_ext codePath, the HOME
          launcher, an empty logcat crash buffer since boot and the launcher
          crashes of every boot since the last setup began. Crashes that setup
          itself is known to cause are a WARN.
  reset   Remove the pushed files from upbox-recents and reboot it to a
          clean state without the Wobblechair Recents provider.

  UPBOX_RECENTS_AVD    another AVD instead of upbox-recents, for example
                       upbox-qpr2 with Android 16 QPR2.
  UPBOX_RECENTS_IMAGE  its system image, used only to create it.
EOF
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
    fail "Android SDK not found (set ANDROID_SDK_ROOT)"
}

setup_tools() {
    SDK_DIR=$(sdk_root)
    ADB="$SDK_DIR/platform-tools/adb"
    EMU="$SDK_DIR/emulator/emulator"
    AVDMANAGER="$SDK_DIR/cmdline-tools/latest/bin/avdmanager"
    [[ -x $ADB ]] || fail "adb missing: $ADB"
    [[ -x $EMU ]] || fail "emulator missing: $EMU"
    export ANDROID_SDK_ROOT=$SDK_DIR
    export ANDROID_HOME=$SDK_DIR
}

adb_cmd() { "$ADB" -s "$SERIAL" "$@"; }

adb_timeout() {
    local seconds=$1
    shift
    timeout "$seconds" "$ADB" -s "$SERIAL" "$@"
}

emu_pids() {
    # Only processes of this dedicated AVD; qemu carries the AVD name.
    # The command line has to start with the program: a shell that only mentions
    # this text is not an emulator.
    pgrep -f -- "^([^ ]*/)?qemu-system[^ ]* (.* )?-avd ${AVD_NAME}( |\$)" 2>/dev/null || true
}

is_running() {
    [[ -n $(emu_pids) ]]
}

is_booted() {
    local booted
    booted=$(adb_timeout 10 shell getprop sys.boot_completed 2>/dev/null |
        tr -d '\r' || true)
    [[ $booted == 1 ]]
}

wait_boot() {
    local deadline=$((SECONDS + BOOT_TIMEOUT))
    local state booted
    while ((SECONDS < deadline)); do
        state=$(timeout 5 "$ADB" -s "$SERIAL" get-state 2>/dev/null || true)
        if [[ $state == device ]]; then
            booted=$(adb_timeout 10 shell getprop sys.boot_completed 2>/dev/null |
                tr -d '\r' || true)
            if [[ $booted == 1 ]]; then
                return 0
            fi
        fi
        sleep 2
    done
    return 1
}

set_avd_config() {
    local file=$1 key=$2 value=$3
    if grep -qE "^${key}[[:space:]]*=" "$file"; then
        sed -i -E "s|^${key}[[:space:]]*=.*|${key}=${value}|" "$file"
    else
        printf '%s=%s\n' "$key" "$value" >>"$file"
    fi
}

ensure_avd() {
    if [[ ! -e "$HOME/.android/avd/$AVD_NAME.ini" ||
        ! -d "$HOME/.android/avd/$AVD_NAME.avd" ]]; then
        [[ -x $AVDMANAGER ]] || fail "avdmanager missing: $AVDMANAGER"
        local image_dir=${SYSTEM_IMAGE//;/\/}
        [[ -d "$SDK_DIR/$image_dir" ]] ||
            fail "system image $SYSTEM_IMAGE is not installed"
        say "==> creating AVD $AVD_NAME from $SYSTEM_IMAGE"
        echo no | "$AVDMANAGER" create avd -n "$AVD_NAME" -k "$SYSTEM_IMAGE" \
            -d pixel_7 >/dev/null ||
            fail "avdmanager create avd failed"
    fi

    local config="$HOME/.android/avd/$AVD_NAME.avd/config.ini"
    [[ -f $config ]] || fail "AVD config missing: $config"
    while IFS='=' read -r key value; do
        [[ -z ${key:-} || $key == \#* ]] && continue
        set_avd_config "$config" "$key" "$value"
    done <<'EOF'
hw.ramSize=4096M
hw.cpu.ncore=2
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
hw.keyboard=yes
disk.dataPartition.size=6G
fastboot.forceColdBoot=yes
fastboot.forceFastBoot=no
showDeviceFrame=no
hw.camera.back=none
EOF
}

start_emulator() {
    setup_tools
    ensure_avd
    mkdir -p "$OUT_DIR"

    if is_running; then
        if is_booted; then
            pass "Emulator $AVD_NAME is already running and booted"
            return 0
        fi
        say "==> emulator already running, waiting for boot"
    else
        if [[ $(timeout 5 "$ADB" -s "$SERIAL" get-state 2>/dev/null || true) == device ]]; then
            fail "$SERIAL is in use although no $AVD_NAME process is running"
        fi
        say "==> starting $AVD_NAME (port $AVD_PORT, headless, -writable-system)"
        : >"$EMU_LOG"
        setsid nohup "$EMU" \
            -avd "$AVD_NAME" \
            -port "$AVD_PORT" \
            -no-window -no-audio -no-boot-anim \
            -no-snapshot -no-snapshot-save -no-metrics \
            -writable-system \
            -gpu swiftshader_indirect \
            >>"$EMU_LOG" 2>&1 &
        printf '%s\n' "$!" >"$PID_FILE"
    fi

    local started=$SECONDS
    if ! wait_boot; then
        say "==> last emulator output:"
        tail -n 40 "$EMU_LOG" >&2 || true
        fail "boot did not complete within ${BOOT_TIMEOUT}s"
    fi
    pass "$AVD_NAME booted in $((SECONDS - started))s"
}

root_adb() {
    local root_out attempt i
    for ((attempt = 1; attempt <= 3; attempt++)); do
        if ! root_out=$(adb_timeout 30 root 2>&1); then
            printf '%s\n' "$root_out" >&2
        fi
        # adbd restarts while switching to root and may close the connection;
        # check the resulting uid before retrying a bounded number of times.
        for ((i = 0; i < 15; i++)); do
            if adb_timeout 10 shell id 2>/dev/null | grep -q 'uid=0(root)'; then
                pass "adb root active as uid 0"
                return 0
            fi
            sleep 1
        done
    done
    fail "adb root failed on $AVD_NAME after 3 attempts"
}

# Commands here run after adb root, so adbd itself is uid 0. AOSP's su does
# not accept the -c form used on physical devices with Magisk/KernelSU.
root_cmd() {
    adb_timeout "$ADB_TIMEOUT" shell "$1"
}

ensure_writable_system() {
    local remount_out
    # The first remount of a new google_apis image fails until the reboot below.
    if ! remount_out=$(adb_timeout "$ADB_TIMEOUT" remount 2>&1); then
        warn "adb remount failed on $AVD_NAME"
    fi
    printf '%s\n' "$remount_out"

    if root_cmd "touch /system_ext/.upbox-recents-write-test && rm -f /system_ext/.upbox-recents-write-test" \
        >/dev/null 2>&1; then
        pass "writable system partitions active"
        return 0
    fi

    say "==> disabling verity and rebooting once for writable system partitions"
    if ! adb_timeout 60 disable-verity >/dev/null; then
        fail "adb disable-verity failed on $AVD_NAME"
    fi
    adb_timeout 30 reboot || fail "reboot after disable-verity failed"
    sleep 5
    if ! wait_boot; then
        fail "$AVD_NAME did not finish rebooting after disable-verity"
    fi
    root_adb
    if ! remount_out=$(adb_timeout "$ADB_TIMEOUT" remount 2>&1); then
        printf '%s\n' "$remount_out" >&2
        fail "adb remount failed on $AVD_NAME after disable-verity"
    fi
    printf '%s\n' "$remount_out"
    if ! root_cmd "touch /system_ext/.upbox-recents-write-test && rm -f /system_ext/.upbox-recents-write-test" \
        >/dev/null 2>&1; then
        fail "adb remount succeeded but /system_ext is not writable"
    fi
    pass "writable system partitions active"
}

enable_gesture_nav() {
    adb_timeout "$ADB_TIMEOUT" shell cmd overlay enable-exclusive --category \
        com.android.internal.systemui.navbar.gestural >/dev/null ||
        fail "could not enable the gestural navigation overlay"
    adb_timeout "$ADB_TIMEOUT" shell settings put secure navigation_mode 2 >/dev/null ||
        fail "could not set navigation_mode=2"
    local mode overlay
    mode=$(adb_timeout "$ADB_TIMEOUT" shell settings get secure navigation_mode 2>/dev/null |
        tr -d '\r' || true)
    [[ $mode == 2 ]] ||
        fail "gesture navigation is not active (navigation_mode=$mode)"
    overlay=$(adb_timeout "$ADB_TIMEOUT" shell cmd overlay list 2>/dev/null |
        tr -d '\r' | grep -Fc '[x] com.android.internal.systemui.navbar.gestural' || true)
    [[ ${overlay:-0} -ge 1 ]] ||
        fail "gestural navigation overlay is not enabled"
    pass "gesture navigation active"
}

prepare_module() {
    if [[ ! -s $MODULE_ZIP ]] || ! unzip -tq "$MODULE_ZIP" >/dev/null 2>&1; then
        local lock_sha preferred apk
        lock_sha=$(tr -d '[:space:]' <"$ROOT_DIR/upstream.lock" 2>/dev/null || true)
        preferred="$OUT_DIR/upbox-${lock_sha:0:7}.apk"
        if [[ -n $lock_sha && -f $preferred ]]; then
            apk=$preferred
        else
            apk=$(find "$OUT_DIR" -maxdepth 1 -type f -name 'upbox-*.apk' \
                -printf '%T@ %p\n' 2>/dev/null | sort -rn | head -n1 |
                cut -d' ' -f2- || true)
        fi
        [[ -n $apk && -f $apk ]] ||
            fail "no Wobblechair APK in out/; run scripts/build.sh first"
        say "==> building module zip from $apk"
        "$ROOT_DIR/tools/kernelsu/upbox_recents/build-module.sh" "$apk" ||
            fail "build-module.sh failed"
    else
        pass "reusing module zip $MODULE_ZIP"
    fi

    rm -rf "$STAGE_DIR"
    mkdir -p "$STAGE_DIR"
    unzip -q "$MODULE_ZIP" -d "$STAGE_DIR" ||
        fail "could not unzip $MODULE_ZIP into $STAGE_DIR"
    local required=(
        "$STAGE_DIR/system/system_ext/priv-app/Wobblechair/Wobblechair.apk"
        "$STAGE_DIR/system/system_ext/etc/permissions/$PRIV_XML_NAME"
        "$STAGE_DIR/system/system_ext/etc/sysconfig/$HIDDEN_XML_NAME"
        "$STAGE_DIR/QuickSwitchOverlay.apk"
    )
    local file
    for file in "${required[@]}"; do
        [[ -f $file ]] || fail "module zip is missing $file"
    done
    pass "module extracted to $STAGE_DIR"
}

remove_update_shadow() {
    local pm_paths pkg_dump
    pm_paths=$(adb_timeout "$ADB_TIMEOUT" shell pm path "$PACKAGE" 2>/dev/null |
        tr -d '\r' || true)
    pkg_dump=$(adb_timeout "$ADB_TIMEOUT" shell dumpsys package "$PACKAGE" 2>/dev/null |
        tr -d '\r' || true)
    if [[ $pm_paths == *"/data/app/"* || $pkg_dump == *"UPDATED_SYSTEM_APP"* ]]; then
        say "==> removing /data/app update shadow for $PACKAGE"
        adb_timeout "$ADB_TIMEOUT" shell pm uninstall-system-updates "$PACKAGE" \
            >/dev/null 2>&1 ||
            fail "pm uninstall-system-updates $PACKAGE failed"
        return 0
    fi
    return 1
}

# verify needs to know when setup began and when the APK was missing. The AVD keeps
# these times, so they always belong to its own DropBox.
mark_setup() {
    local name=$1 seconds_ago=${2:-0}
    adb_timeout 20 shell "echo $name \$((\$(date +%s) - $seconds_ago)) >>$DEVICE_MARKS && sync" ||
        fail "could not write $DEVICE_MARKS on $AVD_NAME"
}

push_module_files() {
    local apk="$STAGE_DIR/system/system_ext/priv-app/Wobblechair/Wobblechair.apk"
    local priv_xml="$STAGE_DIR/system/system_ext/etc/permissions/$PRIV_XML_NAME"
    local hidden_xml="$STAGE_DIR/system/system_ext/etc/sysconfig/$HIDDEN_XML_NAME"
    local overlay="$STAGE_DIR/QuickSwitchOverlay.apk"

    mark_setup push_started
    root_cmd "rm -rf $DEVICE_PRIV_DIR $DEVICE_PRIV_XML $DEVICE_HIDDEN_XML $DEVICE_OVERLAY_DIR" ||
        fail "could not clean previous pushed files"
    root_cmd "mkdir -p $DEVICE_PRIV_DIR /system_ext/etc/permissions /system_ext/etc/sysconfig $DEVICE_OVERLAY_DIR" ||
        fail "could not create destination directories"

    adb_timeout 180 push "$apk" "$DEVICE_PRIV_APK" >/dev/null ||
        fail "could not push Wobblechair.apk"
    adb_timeout "$ADB_TIMEOUT" push "$priv_xml" "$DEVICE_PRIV_XML" >/dev/null ||
        fail "could not push $PRIV_XML_NAME"
    adb_timeout "$ADB_TIMEOUT" push "$hidden_xml" "$DEVICE_HIDDEN_XML" >/dev/null ||
        fail "could not push $HIDDEN_XML_NAME"
    adb_timeout "$ADB_TIMEOUT" push "$overlay" "$DEVICE_OVERLAY_APK" >/dev/null ||
        fail "could not push QuickSwitchOverlay.apk"

    root_cmd "chown -R 0:0 $DEVICE_PRIV_DIR $DEVICE_PRIV_XML $DEVICE_HIDDEN_XML $DEVICE_OVERLAY_DIR &&
        chmod 0755 $DEVICE_PRIV_DIR $DEVICE_OVERLAY_DIR &&
        chmod 0644 $DEVICE_PRIV_APK $DEVICE_PRIV_XML $DEVICE_HIDDEN_XML $DEVICE_OVERLAY_APK &&
        restorecon -R $DEVICE_PRIV_DIR $DEVICE_PRIV_XML $DEVICE_HIDDEN_XML $DEVICE_OVERLAY_DIR" ||
        fail "could not fix ownership, modes and SELinux contexts"
    mark_setup push_ended
    pass "pushed Wobblechair, XML allowlists and QuickSwitchOverlay with 0:0 modes and contexts"
}

# The dexopt status of Wobblechair, for example "speed" or "run-from-apk".
dexopt_status() {
    adb_timeout "$ADB_TIMEOUT" shell dumpsys package dexopt 2>/dev/null | tr -d '\r' |
        sed -n "/^ *\\[$PACKAGE\\]\$/,/status=/s/.*\\[status=\\([^]]*\\)\\].*/\\1/p" | sed -n 1p
}

compile_launcher() {
    # Android does not compile a replaced system app. The module does it on the phone,
    # and uncompiled the launcher is slow enough here to miss swipes or be stopped.
    local status output
    status=$(dexopt_status || true)
    if [[ $status != speed ]]; then
        say "==> compiling $PACKAGE (dexopt status: ${status:-unknown})"
        output=$(adb_timeout 600 shell pm compile -m speed -f "$PACKAGE" 2>&1 | tr -d '\r') ||
            fail "pm compile failed: $output"
        status=$(dexopt_status || true)
    fi
    [[ $status == speed ]] || fail "$PACKAGE is not compiled (dexopt status: ${status:-unknown})"
    pass "Wobblechair is compiled (dexopt status: $status)"
}

reboot_and_wait() {
    adb_timeout 30 reboot || fail "reboot failed on $AVD_NAME"
    sleep 5
    if ! wait_boot; then
        fail "$AVD_NAME did not finish rebooting"
    fi
}

cmd_setup() {
    local began=$SECONDS
    setup_tools
    start_emulator
    adb_timeout 20 shell rm -f "$DEVICE_MARKS" || fail "could not remove $DEVICE_MARKS"
    mark_setup started "$((SECONDS - began))"
    root_adb
    ensure_writable_system
    prepare_module
    if remove_update_shadow; then
        pass "removed /data/app update shadow before install"
    fi
    push_module_files

    # The AOSP android-36 emulator image crashes its Bluetooth stack during boot
    # when Bluetooth is persisted on; keep the test AVD quiet so the crash buffer
    # check in verify reflects the launcher instead of the image.
    adb_timeout "$ADB_TIMEOUT" shell settings put global bluetooth_on 0 >/dev/null 2>&1 || true
    adb_timeout "$ADB_TIMEOUT" shell svc bluetooth disable >/dev/null 2>&1 || true

    enable_gesture_nav
    say "==> rebooting $AVD_NAME"
    reboot_and_wait

    enable_gesture_nav
    root_adb
    if remove_update_shadow; then
        say "==> rebooting again after removing the update shadow"
        reboot_and_wait
    fi

    local deadline=$((SECONDS + 120)) paths
    paths=
    while ((SECONDS < deadline)); do
        paths=$(adb_timeout 20 shell pm path "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
        if [[ $paths == *"/system_ext/priv-app/Wobblechair/"* ]]; then
            break
        fi
        sleep 2
    done
    [[ $paths == *"/system_ext/priv-app/Wobblechair/"* ]] ||
        fail "$PACKAGE is not installed from /system_ext/priv-app/Wobblechair (pm path: ${paths:-empty})"
    compile_launcher

    adb_timeout "$ADB_TIMEOUT" shell cmd package set-home-activity "$LAUNCHER_COMPONENT" \
        >/dev/null ||
        fail "could not set Wobblechair as HOME"
    adb_timeout "$ADB_TIMEOUT" shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    pass "setup complete; run scripts/emu-recents.sh verify"
}

# logcat -b crash only knows the current boot, the DropBox also keeps older ones.
check_launcher_crashes() {
    local tag dump="$OUT_DIR/emu-recents-dropbox.txt" marks="$OUT_DIR/emu-recents-setup.txt"
    local boot_start utc_offset
    : >"$dump"
    for tag in system_app_crash data_app_crash system_app_native_crash \
        data_app_native_crash SYSTEM_LAST_KMSG; do
        if ! adb_timeout "$ADB_TIMEOUT" shell dumpsys dropbox --print "$tag" 2>/dev/null |
            tr -d '\r' >"$dump.part" || ! grep -q '^Drop box contents:' "$dump.part"; then
            rm -f "$dump.part"
            printf 'FAIL: could not read %s from the DropBox\n' "$tag" >&2
            return 1
        fi
        cat "$dump.part" >>"$dump"
    done
    rm -f "$dump.part"
    adb_timeout 20 shell "cat $DEVICE_MARKS 2>/dev/null" | tr -d '\r' >"$marks" || true
    # shellcheck disable=SC2016
    boot_start=$(adb_timeout 20 shell 'echo $(($(date +%s) - $(cut -d. -f1 /proc/uptime)))' |
        tr -d '\r' || true)
    utc_offset=$(adb_timeout 20 shell date +%z | tr -d '\r' || true)
    python3 "$ROOT_DIR/scripts/launcher_crashes.py" "$dump" --marks "$marks" \
        --boot-start "$boot_start" --utc-offset="$utc_offset"
}

cmd_verify() {
    setup_tools
    if ! is_running || ! is_booted; then
        printf 'FAIL: emulator %s is not running and booted\n' "$AVD_NAME" >&2
        exit 1
    fi

    local failures=0 recents pkg_dump code_path home_component home_role crash
    recents=$(adb_timeout "$ADB_TIMEOUT" shell cmd overlay lookup android \
        android:string/config_recentsComponentName 2>/dev/null | tr -d '\r' | head -n1 || true)
    if [[ $recents == "$RECENTS_COMPONENT" ]]; then
        pass "config_recentsComponentName = $recents"
    else
        printf 'FAIL: config_recentsComponentName = %s (expected %s)\n' \
            "${recents:-<empty>}" "$RECENTS_COMPONENT" >&2
        failures=$((failures + 1))
    fi

    pkg_dump=$(adb_timeout "$ADB_TIMEOUT" shell dumpsys package "$PACKAGE" 2>/dev/null |
        tr -d '\r' || true)
    if grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=true' <<<"$pkg_dump"; then
        pass 'MANAGE_ACTIVITY_TASKS: granted=true'
    else
        printf 'FAIL: MANAGE_ACTIVITY_TASKS: granted=true missing for %s\n' "$PACKAGE" >&2
        failures=$((failures + 1))
    fi

    code_path=$(sed -n 's/.*codePath=\([^[:space:]]*\).*/\1/p' <<<"$pkg_dump" | head -n1)
    if [[ $code_path == /system_ext/* ]]; then
        pass "codePath=$code_path"
    else
        printf 'FAIL: codePath=%s (expected under /system_ext)\n' \
            "${code_path:-<empty>}" >&2
        failures=$((failures + 1))
    fi

    home_component=$(adb_timeout "$ADB_TIMEOUT" shell cmd package resolve-activity --brief \
        -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null |
        tr -d '\r' | tail -n1 || true)
    home_role=$(adb_timeout "$ADB_TIMEOUT" shell cmd role get-role-holders \
        android.app.role.HOME 2>/dev/null | tr -d '\r' | tr '\n' ' ' || true)
    if [[ $home_component == "$PACKAGE/"* && $home_role == *"$PACKAGE"* ]]; then
        pass "launcher is HOME: $home_component (role holder: ${home_role% })"
    else
        printf 'FAIL: HOME is %s, role holder %s (expected %s)\n' \
            "${home_component:-<empty>}" "${home_role:-<empty>}" "$PACKAGE" >&2
        failures=$((failures + 1))
    fi

    crash=$(adb_timeout "$ADB_TIMEOUT" logcat -b crash -d 2>/dev/null | tr -d '\r' |
        sed '/^--------- beginning of/d' | sed '/^[[:space:]]*$/d' || true)
    if [[ -z $crash ]]; then
        pass 'logcat -b crash empty since boot'
    else
        printf 'FAIL: logcat -b crash not empty since boot:\n' >&2
        printf '%s\n' "$crash" | head -n 10 >&2
        failures=$((failures + 1))
    fi
    check_launcher_crashes || failures=$((failures + 1))

    if ((failures > 0)); then
        fail "Recents provider verification failed ($failures check(s))"
    fi
    pass "Recents provider verified on $AVD_NAME"
}

cmd_reset() {
    setup_tools
    start_emulator
    root_adb
    ensure_writable_system

    root_cmd "rm -rf $DEVICE_PRIV_DIR $DEVICE_PRIV_XML $DEVICE_HIDDEN_XML $DEVICE_OVERLAY_DIR" ||
        fail "could not remove pushed files"
    root_cmd "sync" || true
    pass "removed Wobblechair files and QuickSwitchOverlay from system partitions"

    say "==> rebooting $AVD_NAME to clean state"
    reboot_and_wait

    local path leftover=0
    for path in "$DEVICE_PRIV_APK" "$DEVICE_PRIV_XML" "$DEVICE_HIDDEN_XML" "$DEVICE_OVERLAY_APK"; do
        if adb_timeout "$ADB_TIMEOUT" shell "test -e $path" >/dev/null 2>&1; then
            printf 'FAIL: %s still exists after reboot\n' "$path" >&2
            leftover=1
        fi
    done
    [[ $leftover -eq 0 ]] || fail "pushed files survived reset"

    local recents
    recents=$(adb_timeout "$ADB_TIMEOUT" shell cmd overlay lookup android \
        android:string/config_recentsComponentName 2>/dev/null | tr -d '\r' | head -n1 || true)
    if [[ $recents == "$RECENTS_COMPONENT" ]]; then
        fail "reset left Wobblechair as the configured Recents provider"
    fi
    pass "reset complete; Recents component is now ${recents:-<empty>}"
}

case "${1:-}" in
setup) shift; cmd_setup "$@" ;;
verify) shift; cmd_verify "$@" ;;
reset) shift; cmd_reset "$@" ;;
help | -h | --help | "") usage ;;
*) usage; fail "unknown command: $1" ;;
esac
