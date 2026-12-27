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
UNLOCK_TIMEOUT=${UPBOX_UNLOCK_TIMEOUT:-300}
PACKAGE_CACHE=/data/system/package_cache

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
Usage: scripts/device-install.sh <module.zip> [--rollback <old.zip> [--data <app-data.tar>]]

Guided KernelSU-Next module install or upgrade for Wobblechair:
  1. Shows the plan and asks for y/N confirmation.
  2. Backs up /data/data/app.lawnchair.upbox (databases, shared_prefs,
     files) with root tar to ~/wobblechair-backups/<date>/ on the host.
  3. Removes a stale /data/local/tmp/upbox-recents-off kill switch.
  4. Detects a /data/app update shadow, asks, then runs
     pm uninstall-system-updates when confirmed.
  5. Installs the module zip with ksud module install, deletes the stale
     PackageManager cache entries of Wobblechair and reboots.
  6. Waits for sys.boot_completed, prints the KernelSU-Next profile reset
     reminder with the monkey command, and runs scripts/device-check.sh.

With --rollback <old.zip>, <old.zip> is installed instead of <module.zip> and
the same steps run. After the reboot the script offers to replace the app data
with the newest backup that was made before an upgrade and whose data is not
newer than <old.zip>. Pass --data <app-data.tar> to choose a backup yourself.
The restore needs a separate explicit y/N confirmation and an unlocked phone.
The backup of the newer data made in step 2 is always kept. Backups are never
stored inside the repository.

Set UPBOX_BOOT_TIMEOUT to change the 420 second boot wait and
UPBOX_UNLOCK_TIMEOUT to change the 300 second wait for the first unlock.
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

manifest_value() {
    sed -n "s/^$2=//p" "$1" | head -n1
}

# A restorable archive holds only databases/, shared_prefs/ and files/.
validate_data_tar() {
    local names
    names=$(tar -tf "$1" 2>/dev/null) || return 1
    [[ -n $names ]] || return 1
    ! grep -Evq '^(\./)?(databases|shared_prefs|files)(/|$)' <<<"$names" &&
        ! grep -Eq '(^|/)\.\.(/|$)' <<<"$names"
}

# Choose the newest backup made before an upgrade whose data is not newer than
# the rollback target. A backup records the version of its data as
# previous_version_code; older manifests lack it, so it is inferred from the
# version installed by the backup before it. Sets restore_tar and restore_note.
restore_tar=
restore_note=
choose_backup() {
    local target=$1 serial=$2
    local manifest dir device created epoch code data_code data_note expected actual
    local last_code='' rows='' candidates=()
    for manifest in "$backup_root"/*/manifest.txt; do
        [[ -f $manifest ]] || continue
        [[ $(manifest_value "$manifest" package) == "$PACKAGE" ]] || continue
        device=$(manifest_value "$manifest" device_serial)
        [[ -z $device || $device == "$serial" ]] || continue
        created=$(manifest_value "$manifest" created)
        [[ -n $created ]] || continue
        epoch=$(date -d "$created" +%s 2>/dev/null) || continue
        rows+="$epoch"$'\t'"${manifest%/manifest.txt}"$'\n'
    done
    while IFS=$'\t' read -r epoch dir; do
        [[ -n $dir ]] || continue
        manifest="$dir/manifest.txt"
        code=$(manifest_value "$manifest" module_version_code)
        data_code=$(manifest_value "$manifest" previous_version_code)
        data_note="data of $(manifest_value "$manifest" previous_version), versionCode $data_code"
        if [[ ! $data_code =~ ^[0-9]+$ ]]; then
            data_code=$last_code
            data_note="data of versionCode $data_code, inferred from the backup before it"
        fi
        if [[ ! $data_code =~ ^[0-9]+$ ]]; then
            data_note="data version unknown"
        fi
        last_code=$code
        [[ $(manifest_value "$manifest" mode) == install ]] || continue
        [[ $(manifest_value "$manifest" app_data_present) == 1 ]] || continue
        if [[ $data_code =~ ^[0-9]+$ ]] && ((data_code > target)); then
            continue
        fi
        candidates=("$dir"$'\t'"$(manifest_value "$manifest" created), $data_note" "${candidates[@]}")
    done < <(printf '%s' "$rows" | sort -t $'\t' -k1,1n -k2,2V)

    local candidate
    for candidate in "${candidates[@]}"; do
        dir=${candidate%%$'\t'*}
        expected=$(awk 'NR == 1 { print $1 }' "$dir/app-data.tar.sha256" 2>/dev/null || true)
        actual=$(sha256sum "$dir/app-data.tar" 2>/dev/null | awk '{ print $1 }' || true)
        if [[ -z $actual || $actual != "$expected" ]] || ! validate_data_tar "$dir/app-data.tar"; then
            warn "ignoring damaged backup $dir/"
            continue
        fi
        restore_tar="$dir/app-data.tar"
        restore_note=${candidate#*$'\t'}
        return 0
    done
    return 1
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
data_tar=
while (( $# > 0 )); do
    case $1 in
        --rollback)
            (( $# >= 2 )) || fail "--rollback needs <old.zip>"
            [[ -z $rollback_zip ]] || fail "--rollback was given more than once"
            rollback_zip=$2
            shift 2
            ;;
        --data)
            (( $# >= 2 )) || fail "--data needs <app-data.tar>"
            [[ -z $data_tar ]] || fail "--data was given more than once"
            data_tar=$2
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
if [[ -n $data_tar && -z $rollback_zip ]]; then
    fail "--data only works together with --rollback <old.zip>"
fi

# Local tool and archive validation before touching the device.
for tool in adb unzip tar sha256sum timeout; do
    command -v "$tool" >/dev/null 2>&1 || fail "$tool was not found on PATH"
done
validate_module_zip "$module_zip" "module zip"
if [[ -n $rollback_zip ]]; then
    validate_module_zip "$rollback_zip" "rollback zip"
fi
if [[ -n $data_tar ]] && ! validate_data_tar "$data_tar"; then
    fail "--data is not a backup archive with databases, shared_prefs or files: $data_tar"
fi

if [[ -n $rollback_zip ]]; then
    mode=rollback
    install_zip=$rollback_zip
else
    mode=install
    install_zip=$module_zip
fi

# Current modules compile Wobblechair in service.sh; older rollback zips do not.
compile_here=1
if [[ $(unzip -p "$install_zip" status.sh 2>/dev/null || true) == *upbox_compile_once* ]]; then
    compile_here=0
fi

install_sha=$(sha256sum "$install_zip" | awk '{print $1}')
zip_version=$(read_zip_value "$install_zip" version)
zip_version_code=$(read_zip_value "$install_zip" versionCode)
[[ -n $zip_version && -n $zip_version_code ]] ||
    fail "could not read version and versionCode from $install_zip module.prop"
[[ $zip_version_code =~ ^[0-9]+$ ]] ||
    fail "versionCode in $install_zip module.prop is not a number: $zip_version_code"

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

# App data is readable only after the first unlock since boot.
user_unlocked() {
    [[ $(adb_timeout 10 shell am get-started-user-state 0 2>/dev/null | tr -d '\r') == RUNNING_UNLOCKED ]]
}
user_unlocked ||
    fail "the phone was not unlocked since the last boot, so $DATA_DIR cannot be backed up; unlock it and run this script again"

# Version whose app data is on the device. Prefer the installed module, because
# PackageManager can still report the version before it (stale package cache).
installed_prop=$(root_read "cat /data/adb/modules/upbox_recents/module.prop" || true)
installed_version=$(sed -n 's/^version=//p' <<<"$installed_prop" | head -n1)
installed_version_code=$(sed -n 's/^versionCode=//p' <<<"$installed_prop" | head -n1)
if [[ -z $installed_version_code ]]; then
    installed_dump=$(adb_cmd shell dumpsys package "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
    installed_version=$(sed -n 's/.*versionName=\([^[:space:]]*\).*/v\1/p' <<<"$installed_dump" | head -n1)
    installed_version_code=$(sed -n 's/.*versionCode=\([0-9][0-9]*\).*/\1/p' <<<"$installed_dump" | head -n1)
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

if [[ -n $data_tar ]]; then
    restore_tar=$data_tar
    restore_note="chosen with --data"
elif [[ $mode == rollback ]]; then
    choose_backup "$zip_version_code" "$device_serial" || true
fi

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
say "  installed now: ${installed_version:-unknown} (versionCode ${installed_version_code:-unknown})"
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
    compile_here=0
    plan_step "SKIP ksud module install (emulator without KernelSU-Next)"
else
    plan_step "Push $install_zip to $REMOTE_ZIP and run ksud module install"
    plan_step "Delete the Wobblechair and QuickSwitchOverlay entries in $PACKAGE_CACHE"
fi
plan_step "Reboot and wait for sys.boot_completed=1"
if [[ $mode == rollback ]]; then
    if [[ -n $restore_tar ]]; then
        plan_step "Ask explicitly, then replace the app data with $restore_tar ($restore_note)"
    else
        plan_step "Keep the app data: no backup made before an upgrade from $zip_version or older was found (choose one with --data)"
    fi
fi
if ((compile_here == 1)); then
    plan_step "Compile $PACKAGE, because this module version does not do it itself"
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
        printf 'previous_version=%s\n' "$installed_version"
        printf 'previous_version_code=%s\n' "$installed_version_code"
        printf 'device_serial=%s\n' "$device_serial"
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
    if ! install_output=$(root_run "$ksud_path module install $REMOTE_ZIP" 2>&1); then
        fail "ksud module install failed: ${install_output:-no output}"
    fi
    if [[ -n $install_output ]]; then
        printf '%s\n' "$install_output" | sed 's/^/  /'
    fi
    pass "module installed: $install_zip"
    root_run "rm -f $REMOTE_ZIP" >/dev/null 2>&1 || true
    # Current modules do this on their first boot; older rollback zips do not.
    if root_run "rm -f $PACKAGE_CACHE/*/Wobblechair-* $PACKAGE_CACHE/*/QuickSwitchOverlay-*" >/dev/null; then
        pass "package cache entries deleted"
    else
        warn "could not delete the package cache entries; Android may keep reporting the old version"
    fi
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

wait_unlocked() {
    user_unlocked && return 0
    say "==> unlock the phone now; app data is encrypted until then (timeout ${UNLOCK_TIMEOUT}s)"
    local unlock_deadline=$((SECONDS + UNLOCK_TIMEOUT))
    while ((SECONDS < unlock_deadline)); do
        sleep 2
        user_unlocked && return 0
    done
    return 1
}

# Replace databases, shared_prefs and files completely with the archive.
# Wobblechair is the Home app, so Android restarts it right after a force-stop.
# The new data is therefore unpacked next to the old data first, and the swap
# runs while all processes of the app are frozen. SIGKILL then ends them before
# they can write their old state back.
restore_app_data() {
    local tar=$1 stage="$DATA_DIR/.upbox-restore" owner uid context
    local data_dirs="databases shared_prefs files"
    local hint="the app data was not changed; the newer data is also kept in $backup_dir/"
    ensure_emulator_root
    wait_unlocked ||
        fail "the phone was not unlocked within ${UNLOCK_TIMEOUT}s; $hint"
    owner=$(root_read "stat -c %u:%g $DATA_DIR" || true)
    uid=${owner%%:*}
    # At least five digits: only app user ids, never root or a system uid.
    [[ $owner =~ ^[1-9][0-9]{4,}:[0-9]+$ ]] ||
        fail "could not read the app owner of $DATA_DIR (got '${owner:-nothing}'); $hint"
    context=$(root_read "ls -Zd $DATA_DIR" | awk '{ print $1 }' || true)
    [[ $context == *:*:*:* ]] ||
        fail "could not read the SELinux context of $DATA_DIR; $hint"

    say "==> pushing backup archive to $REMOTE_RESTORE"
    adb_cmd push "$tar" "$REMOTE_RESTORE" >/dev/null ||
        fail "could not push $tar to $REMOTE_RESTORE; $hint"
    if ! root_run "rm -rf $stage && mkdir -p $stage/new $stage/old && tar -xf $REMOTE_RESTORE -C $stage/new && chown -R $owner $stage"; then
        root_run "rm -rf $stage $REMOTE_RESTORE" >/dev/null 2>&1 || true
        fail "could not unpack the backup on the device; $hint"
    fi
    root_run "rm -f $REMOTE_RESTORE" >/dev/null 2>&1 || true
    # -D is required below /data/data. Fall back to the label of the app
    # directory when restorecon does not know the package.
    if ! root_run "restorecon -RDF $stage && ! ls -RZ $stage/new | grep u:object_r: | grep -vF $context" >/dev/null 2>&1; then
        warn "restorecon did not produce $context; setting it with chcon"
        if ! root_run "chcon -R $context $stage"; then
            root_run "rm -rf $stage" >/dev/null 2>&1 || true
            fail "could not label the unpacked backup; $hint"
        fi
    fi

    say "==> stopping $PACKAGE and replacing $data_dirs"
    if ! root_run "am force-stop $PACKAGE; pkill -STOP -u $uid; rc=0; for d in $data_dirs; do if [ -e $DATA_DIR/\$d ]; then mv $DATA_DIR/\$d $stage/old/\$d || { rc=1; continue; }; fi; if [ -e $stage/new/\$d ]; then mv $stage/new/\$d $DATA_DIR/\$d || rc=1; fi; done; pkill -KILL -u $uid; exit \$rc"; then
        fail "the restore stopped halfway; the replaced data is in $stage/old on the device and in $backup_dir/ on this computer"
    fi
    root_run "rm -rf $stage" >/dev/null || warn "could not remove $stage"
    pass "app data replaced with $tar"
    say "The backup of the newer data stays in $backup_dir/"
}

if [[ $mode == rollback ]]; then
    if [[ -z $restore_tar ]]; then
        warn "no backup made before an upgrade from $zip_version or older was found; the app data was kept"
        say "To restore a backup, run the rollback again with --data <app-data.tar>"
    elif confirm "Replace the Wobblechair app data on the device with $restore_tar ($restore_note)?"; then
        restore_app_data "$restore_tar"
    else
        say "Skipping app data restore; the backup of the current data is in $backup_dir/"
    fi
fi

if ((compile_here == 1)); then
    ensure_emulator_root
    say "==> compiling $PACKAGE (this module version does not do it itself)"
    compile_output=$(root_read "pm compile -m speed -f $PACKAGE" || true)
    if [[ $compile_output == Success* ]]; then
        pass "$PACKAGE compiled"
    else
        warn "could not compile $PACKAGE: ${compile_output:-no output}"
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
# adb root does not survive the reboot; without it the emulator skips module checks.
ensure_emulator_root
if "$SCRIPT_DIR/device-check.sh"; then
    check_status=0
else
    check_status=$?
fi
exit "$check_status"
