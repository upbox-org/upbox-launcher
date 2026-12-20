#!/usr/bin/env bash
# Guided Wobblechair KernelSU-Next module install/upgrade with backup and rollback.
# Respects ANDROID_SERIAL. Never uses a physical device automatically.
set -euo pipefail

SCRIPT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
ROOT_DIR=$(cd -- "$SCRIPT_DIR/.." && pwd -P)
PACKAGE=app.lawnchair.upbox
KILL_SWITCH=/data/local/tmp/upbox-recents-off
REMOTE_ZIP=/data/local/tmp/upbox-recents-install.zip
REMOTE_RESTORE=/data/local/tmp/upbox-recents-restore.tar
DATA_DIR="/data/data/$PACKAGE"
PROFILE_MENU="Superuser > Wobblechair > Custom > Umount modules"
MONKEY_CMD="adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1"
BOOT_TIMEOUT=${UPBOX_BOOT_TIMEOUT:-420}

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
Usage: scripts/device-install.sh <module.zip> [--rollback <old.zip>]

Guided KernelSU-Next module install or upgrade for Wobblechair:
  1. Shows the plan and asks for y/N confirmation.
  2. Backs up /data/data/app.lawnchair.upbox (databases, shared_prefs,
     files) with root tar to ~/wobblechair-backups/<date>/ on the host.
  3. Removes a stale /data/local/tmp/upbox-recents-off kill switch.
  4. Detects a /data/app update shadow, asks, then runs
     pm uninstall-system-updates when confirmed.
  5. Installs the module zip with ksud module install and reboots.
  6. Waits for sys.boot_completed, prints the KernelSU-Next profile reset
     reminder with the monkey command, and runs scripts/device-check.sh.

With --rollback <old.zip>, <old.zip> is installed instead of <module.zip>,
the same steps run, and the app data backup is restored only after a separate
explicit y/N confirmation. The backup is never stored inside the repository.

Set UPBOX_BOOT_TIMEOUT to change the 420 second boot wait.
EOF
}

confirm() {
    local prompt=$1 answer=
    printf '%s [y/N] ' "$prompt"
    if IFS= read -r answer; then
        if [[ ! -t 0 ]]; then
            printf '\n'
        fi
    else
        answer=
        printf '\n'
    fi
    [[ $answer =~ ^([yY]|[yY][eE][sS])$ ]]
}

read_zip_value() {
    local zip=$1 key=$2
    unzip -p "$zip" module.prop |
        awk -v key="$key" 'index($0, key"=") == 1 { value = substr($0, length(key) + 2) } END { print value }'
}

validate_module_zip() {
    local zip=$1 label=$2 prop entries entry
    [[ -f $zip ]] || fail "$label not found: $zip"
    unzip -tq "$zip" >/dev/null 2>&1 ||
        fail "$label is not a valid zip archive: $zip"
    prop=$(unzip -p "$zip" module.prop 2>/dev/null || true)
    grep -Eq '^id=upbox_recents$' <<<"$prop" ||
        fail "$label is not an upbox_recents module zip: $zip"
    entries=$(unzip -Z1 "$zip")
    for entry in module.prop customize.sh post-fs-data.sh service.sh; do
        grep -Fxq "$entry" <<<"$entries" ||
            fail "$label is missing $entry: $zip"
    done
}

adb_cmd() {
    if [[ -n ${ANDROID_SERIAL:-} ]]; then
        adb -s "$ANDROID_SERIAL" "$@" </dev/null
    else
        adb "$@" </dev/null
    fi
}

adb_timeout() {
    local seconds=$1
    shift
    if [[ -n ${ANDROID_SERIAL:-} ]]; then
        timeout "$seconds" adb -s "$ANDROID_SERIAL" "$@" </dev/null
    else
        timeout "$seconds" adb "$@" </dev/null
    fi
}

# Parse arguments.
module_zip=
rollback_zip=
while (( $# > 0 )); do
    case $1 in
        --rollback)
            (( $# >= 2 )) || fail "--rollback needs <old.zip>"
            [[ -z $rollback_zip ]] || fail "--rollback was given more than once"
            rollback_zip=$2
            shift 2
            ;;
        -h | --help)
            usage
            exit 0
            ;;
        -*)
            usage >&2
            fail "unknown option: $1"
            ;;
        *)
            [[ -z $module_zip ]] || {
                usage >&2
                fail "unexpected argument: $1"
            }
            module_zip=$1
            shift
            ;;
    esac
done
if [[ -z $module_zip ]]; then
    usage >&2
    fail "missing <module.zip> argument"
fi

# Local tool and archive validation before touching the device.
for tool in adb unzip tar sha256sum timeout; do
    command -v "$tool" >/dev/null 2>&1 || fail "$tool was not found on PATH"
done
validate_module_zip "$module_zip" "module zip"
if [[ -n $rollback_zip ]]; then
    validate_module_zip "$rollback_zip" "rollback zip"
fi

if [[ -n $rollback_zip ]]; then
    mode=rollback
    install_zip=$rollback_zip
else
    mode=install
    install_zip=$module_zip
fi

install_sha=$(sha256sum "$install_zip" | awk '{print $1}')
zip_version=$(read_zip_value "$install_zip" version)
zip_version_code=$(read_zip_value "$install_zip" versionCode)
[[ -n $zip_version && -n $zip_version_code ]] ||
    fail "could not read version and versionCode from $install_zip module.prop"

# Device and root preflight.
device_state=$(adb_cmd get-state 2>/dev/null | tr -d '\r' | head -n1 || true)
[[ $device_state == device ]] ||
    fail "no authorized adb device is reachable${ANDROID_SERIAL:+ (ANDROID_SERIAL=$ANDROID_SERIAL)}"
serial=$(adb_cmd get-serialno 2>/dev/null | tr -d '\r' | head -n1 || true)
if [[ -n $serial && -n ${ANDROID_SERIAL:-} && $serial != "$ANDROID_SERIAL" ]]; then
    fail "adb selected $serial instead of ANDROID_SERIAL=$ANDROID_SERIAL"
fi
if [[ -n ${ANDROID_SERIAL:-} ]]; then
    device_serial=$ANDROID_SERIAL
elif [[ -n $serial ]]; then
    device_serial=$serial
    export ANDROID_SERIAL=$serial
else
    device_serial=unknown
fi

emulator_qemu=$(adb_cmd shell getprop ro.kernel.qemu 2>/dev/null | tr -d '\r' | head -n1 || true)
is_emulator=0
if [[ $emulator_qemu == 1 ]]; then
    is_emulator=1
fi

root_adbd=0
detect_root_adbd() {
    local id_output
    id_output=$(adb_cmd shell id 2>/dev/null | tr -d '\r' || true)
    if [[ $id_output == *'uid=0(root)'* ]]; then
        root_adbd=1
    else
        root_adbd=0
    fi
}

ensure_emulator_root() {
    detect_root_adbd
    if ((root_adbd == 1 || is_emulator == 0)); then
        return 0
    fi
    adb_cmd root >/dev/null 2>&1 || true
    local attempt id_output
    for ((attempt = 1; attempt <= 15; attempt++)); do
        id_output=$(adb_timeout 10 shell id 2>/dev/null | tr -d '\r' || true)
        if [[ $id_output == *'uid=0(root)'* ]]; then
            root_adbd=1
            return 0
        fi
        sleep 1
    done
    return 0
}

detect_root_adbd
ensure_emulator_root

root_run() {
    local command=$1
    if ((root_adbd == 1)); then
        adb_cmd shell "$command"
    else
        adb_cmd shell "su -c '$command'"
    fi
}

root_read() {
    root_run "$1" 2>/dev/null | tr -d '\r'
}

root_exec_out() {
    local command=$1
    if ((root_adbd == 1)); then
        adb_cmd exec-out "$command"
    else
        adb_cmd exec-out "su -c '$command'"
    fi
}

ksud_path=$(root_read "command -v ksud" || true)
ksud_path=${ksud_path%%$'\n'*}
if [[ -z $ksud_path ]]; then
    ksud_path=$(root_read "test -x /data/adb/ksu/bin/ksud && echo /data/adb/ksu/bin/ksud" || true)
fi
ksud_skip=0
if [[ -n $ksud_path ]]; then
    pass "ksud present: $ksud_path"
elif ((is_emulator == 1)); then
    ksud_skip=1
    warn "ksud is not present on this emulator; ksud module install will be skipped"
else
    fail "ksud is not present or not reachable through root; refusing to install a KernelSU-Next module"
fi

# Detect a /data/app update shadow before plan and after confirmation.
shadow_present=0
detect_shadow() {
    local pm_paths dump
    pm_paths=$(adb_cmd shell pm path "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
    dump=$(adb_cmd shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
    if [[ $pm_paths == *"/data/app/"* || $dump == *"UPDATED_SYSTEM_APP"* ]]; then
        shadow_present=1
    else
        shadow_present=0
    fi
}
detect_shadow

# Backup path on the host, always outside the repository.
[[ -n ${HOME:-} ]] || fail "HOME is not set"
home_real=$(cd -- "$HOME" && pwd -P)
backup_root="$home_real/wobblechair-backups"
case "$backup_root/" in
    "$ROOT_DIR"/*)
        fail "refusing backup path inside repository: $backup_root"
        ;;
esac
stamp=$(date +%Y-%m-%d_%H%M%S)
backup_dir="$backup_root/$stamp"
suffix=1
while [[ -e $backup_dir ]]; do
    suffix=$((suffix + 1))
    backup_dir="$backup_root/${stamp}-$suffix"
done
case "$backup_dir/" in
    "$ROOT_DIR"/*)
        fail "refusing backup path inside repository: $backup_dir"
        ;;
esac

say "Wobblechair module install plan"
if [[ $mode == rollback ]]; then
    say "  mode: rollback"
    say "  rollback zip: $install_zip ($zip_version, versionCode $zip_version_code)"
    say "  current/reference zip: $module_zip (not installed in this mode)"
else
    say "  mode: install/upgrade"
    say "  module zip: $install_zip ($zip_version, versionCode $zip_version_code)"
fi
say "  zip SHA-256: $install_sha"
device_note=
if ((is_emulator == 1)); then
    device_note=" (emulator)"
fi
say "  device: $device_serial$device_note"
say "  steps:"
plan_step=0
plan_step() {
    plan_step=$((plan_step + 1))
    say "    $plan_step. $*"
}
plan_step "Back up $DATA_DIR (databases, shared_prefs, files) with root tar to $backup_dir/"
plan_step "Remove stale kill switch $KILL_SWITCH if present"
if ((shadow_present == 1)); then
    plan_step "/data/app shadow detected; will ask before pm uninstall-system-updates $PACKAGE"
else
    plan_step "No /data/app update shadow detected"
fi
if ((ksud_skip == 1)); then
    plan_step "SKIP ksud module install (emulator without KernelSU-Next)"
else
    plan_step "Push $install_zip to $REMOTE_ZIP and run ksud module install"
fi
plan_step "Reboot and wait for sys.boot_completed=1"
if [[ $mode == rollback ]]; then
    plan_step "Ask explicitly, then restore the host backup if confirmed"
fi
plan_step "Print the KernelSU-Next app profile reset reminder (monkey command)"
plan_step "Run scripts/device-check.sh"

if ! confirm "Proceed with this plan?"; then
    say "Aborted; nothing was changed."
    exit 0
fi

mkdir -p "$backup_dir"
backup_dir_real=$(cd -- "$backup_dir" && pwd -P)
case "$backup_dir_real/" in
    "$ROOT_DIR"/*)
        fail "refusing backup path inside repository: $backup_dir_real"
        ;;
esac
backup_dir=$backup_dir_real

backup_has_data=0
create_backup() {
    local data_present=0 dir
    local dirs=()
    local dirs_csv=none
    say "==> backing up $DATA_DIR to $backup_dir/"
    if [[ $(root_read "test -d $DATA_DIR && echo yes" || true) == yes ]]; then
        data_present=1
        for dir in databases shared_prefs files; do
            if [[ $(root_read "test -e $DATA_DIR/$dir && echo yes" || true) == yes ]]; then
                dirs+=("$dir")
            fi
        done
    fi
    if ((${#dirs[@]} > 0)); then
        dirs_csv=${dirs[*]}
        if ! root_exec_out "tar -cf - -C $DATA_DIR $dirs_csv" >"$backup_dir/app-data.tar"; then
            fail "failed to back up $DATA_DIR ($dirs_csv) to $backup_dir/app-data.tar"
        fi
        if ! tar -tf "$backup_dir/app-data.tar" >/dev/null 2>&1; then
            fail "backup archive is not a valid tar: $backup_dir/app-data.tar"
        fi
        backup_has_data=1
    else
        tar -cf "$backup_dir/app-data.tar" -T /dev/null ||
            fail "could not create empty backup archive: $backup_dir/app-data.tar"
        warn "no databases, shared_prefs or files directory found under $DATA_DIR"
    fi
    {
        printf 'created=%s\n' "$(date -Is)"
        printf 'package=%s\n' "$PACKAGE"
        printf 'mode=%s\n' "$mode"
        printf 'install_zip=%s\n' "$install_zip"
        printf 'install_zip_sha256=%s\n' "$install_sha"
        printf 'module_version=%s\n' "$zip_version"
        printf 'module_version_code=%s\n' "$zip_version_code"
        printf 'app_data_present=%s\n' "$data_present"
        printf 'data_paths=%s\n' "$dirs_csv"
    } >"$backup_dir/manifest.txt"
    sha256sum "$backup_dir/app-data.tar" >"$backup_dir/app-data.tar.sha256"
    pass "app data backed up to $backup_dir/"
}

create_backup

# Remove a stale kill switch before installing.
if [[ $(root_read "if [ -e $KILL_SWITCH ] || [ -L $KILL_SWITCH ]; then echo present; else echo absent; fi" || true) == present ]]; then
    say "==> removing stale kill switch $KILL_SWITCH"
    root_run "rm -f $KILL_SWITCH" >/dev/null ||
        fail "could not remove stale kill switch $KILL_SWITCH"
else
    say "==> no stale kill switch present"
fi

# Ask separately before removing an update shadow.
if ((shadow_present == 1)); then
    if confirm "Remove the /data/app update shadow with pm uninstall-system-updates $PACKAGE? (backup exists at $backup_dir/)"; then
        say "==> removing /data/app update shadow for $PACKAGE"
        shadow_output=$(root_run "pm uninstall-system-updates $PACKAGE" 2>&1 || true)
        if [[ -n $shadow_output ]]; then
            printf '%s\n' "$shadow_output" | sed 's/^/  /'
        fi
        detect_shadow
        if ((shadow_present == 1)); then
            fail "pm uninstall-system-updates $PACKAGE did not remove the /data/app shadow"
        fi
        pass "update shadow removed"
    else
        warn "Skipping update shadow removal; the /data/app shadow will remain"
    fi
fi

# Install the module zip via ksud.
if ((ksud_skip == 1)); then
    say "SKIP: ksud module install (emulator without KernelSU-Next)"
else
    say "==> pushing module zip to $REMOTE_ZIP"
    adb_cmd push "$install_zip" "$REMOTE_ZIP" >/dev/null ||
        fail "could not push $install_zip to $REMOTE_ZIP"
    say "==> installing module with ksud"
    if ! install_output=$(root_run "ksud module install $REMOTE_ZIP" 2>&1); then
        fail "ksud module install failed: ${install_output:-no output}"
    fi
    if [[ -n $install_output ]]; then
        printf '%s\n' "$install_output" | sed 's/^/  /'
    fi
    pass "module installed: $install_zip"
    root_run "rm -f $REMOTE_ZIP" >/dev/null 2>&1 || true
fi

say "==> rebooting device"
adb_cmd reboot >/dev/null ||
    fail "adb reboot failed"
say "==> waiting for sys.boot_completed=1 (timeout ${BOOT_TIMEOUT}s)"
sleep 5
deadline=$((SECONDS + BOOT_TIMEOUT))
booted=0
while ((SECONDS < deadline)); do
    state=$(adb_timeout 5 get-state 2>/dev/null || true)
    if [[ $state == device ]]; then
        boot_completed=$(adb_timeout 10 shell getprop sys.boot_completed 2>/dev/null |
            tr -d '\r' | head -n1 || true)
        if [[ $boot_completed == 1 ]]; then
            booted=1
            break
        fi
    fi
    sleep 2
done
((booted == 1)) ||
    fail "device did not finish booting within ${BOOT_TIMEOUT}s"
pass "device booted (sys.boot_completed=1)"

# Rollback restores the backup only after a separate explicit confirmation.
if [[ $mode == rollback ]]; then
    if ((backup_has_data == 1)); then
        if confirm "Restore the Wobblechair app data backup from $backup_dir/app-data.tar to the device?"; then
            ensure_emulator_root
            say "==> stopping $PACKAGE before restore"
            root_run "am force-stop $PACKAGE" >/dev/null 2>&1 || true
            root_run "mkdir -p $DATA_DIR" >/dev/null ||
                fail "could not create $DATA_DIR on device"
            owner=$(root_read "stat -c %u:%g $DATA_DIR" || true)
            say "==> pushing backup archive to $REMOTE_RESTORE"
            adb_cmd push "$backup_dir/app-data.tar" "$REMOTE_RESTORE" >/dev/null ||
                fail "could not push backup archive to $REMOTE_RESTORE"
            if ! root_run "tar -xf $REMOTE_RESTORE -C $DATA_DIR"; then
                root_run "rm -f $REMOTE_RESTORE" >/dev/null 2>&1 || true
                fail "failed to restore backup into $DATA_DIR"
            fi
            root_run "rm -f $REMOTE_RESTORE" >/dev/null 2>&1 || true
            if [[ $owner =~ ^[0-9]+:[0-9]+$ ]]; then
                root_run "chown -R $owner $DATA_DIR" >/dev/null ||
                    warn "could not restore ownership $owner on $DATA_DIR"
            fi
            root_run "am force-stop $PACKAGE" >/dev/null 2>&1 || true
            pass "app data restored from $backup_dir/"
        else
            say "Skipping app data restore; backup remains at $backup_dir/"
        fi
    else
        say "No app data backup to restore (only an empty archive exists at $backup_dir/)"
    fi
fi

# Always remind about the KernelSU-Next profile reset after install/downgrade.
say "==> KernelSU-Next profile reminder"
say "After a module reinstall, downgrade, pm uninstall or pm uninstall-system-updates, KernelSU-Next resets the app profile for $PACKAGE and turns Umount modules back ON."
say "If Wobblechair crash-loops or reports inactive:"
say "  $MONKEY_CMD"
say "Then set $PROFILE_MENU to OFF and run:"
say "  adb shell am force-stop $PACKAGE"

say "==> running scripts/device-check.sh"
if "$SCRIPT_DIR/device-check.sh"; then
    check_status=0
else
    check_status=$?
fi
exit "$check_status"
