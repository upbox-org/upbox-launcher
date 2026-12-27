#!/usr/bin/env bash
# Shell tests with stubs for the module update path: the per-install stamps in
# post-fs-data.sh and service.sh, the device-check.sh hints, and the backup
# choice and restore in device-install.sh. Needs no device and no root.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
MODULE_SRC="$ROOT_DIR/tools/kernelsu/upbox_recents"
PACKAGE=app.lawnchair.upbox
tmpdir=$(mktemp -d)
trap 'rm -rf -- "$tmpdir"' EXIT

checks=0
die() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}
ok() { checks=$((checks + 1)); }
has() { grep -Fq -- "$2" <<<"$1" || die "$3: '$2' missing in:"$'\n'"$1"; ok; }
has_not() { ! grep -Fq -- "$2" <<<"$1" || die "$3: unexpected '$2' in:"$'\n'"$1"; ok; }
exists() { [[ -e $1 ]] || die "$2: $1 is missing"; ok; }
absent() { [[ ! -e $1 ]] || die "$2: $1 still exists"; ok; }

stub() {
    local file=$1
    mkdir -p "$(dirname -- "$file")"
    cat >"$file"
    chmod 0755 "$file"
}

# --- Module stamps -----------------------------------------------------------

module="$tmpdir/module"
cache="$tmpdir/package_cache"
kill_switch="$tmpdir/kill-switch"
module_bin="$tmpdir/module-bin"
compile_log="$tmpdir/compile.log"

# A module install replaces the whole directory; only absolute paths differ here.
install_module() {
    rm -rf "$module"
    mkdir -p "$module"
    cp "$MODULE_SRC"/{post-fs-data.sh,service.sh,status.sh,module.prop} "$module/"
    sed -i "s|^UPBOX_PACKAGE_CACHE=.*|UPBOX_PACKAGE_CACHE=$cache|
        s|^UPBOX_KILL_SWITCH=.*|UPBOX_KILL_SWITCH=$kill_switch|" "$module/status.sh"
}
fill_cache() {
    mkdir -p "$cache/0a1b"
    touch "$cache/0a1b/Wobblechair-16-1" "$cache/0a1b/QuickSwitchOverlay-16--2" \
        "$cache/0a1b/Launcher3QuickStep-16-3"
}
post_fs_data() {
    PATH="$module_bin:$PATH" sh "$module/post-fs-data.sh" ||
        die "post-fs-data.sh must never fail the boot"
    cat "$module/upbox-recents.log"
}

# post-fs-data.sh stops before any mount: APK missing, or kill switch present.
install_module
fill_cache
log=$(post_fs_data)
has "$log" "PASS: package cache refreshed, 2 entries deleted" "first boot"
absent "$cache/0a1b/Wobblechair-16-1" "first boot"
absent "$cache/0a1b/QuickSwitchOverlay-16--2" "first boot"
exists "$cache/0a1b/Launcher3QuickStep-16-3" "first boot keeps other packages"
exists "$module/.package-cache-refreshed" "first boot"

fill_cache
log=$(post_fs_data)
has "$log" "INFO: package cache already refreshed" "second boot"
exists "$cache/0a1b/Wobblechair-16-1" "second boot does not wipe"

install_module
touch "$kill_switch"
log=$(post_fs_data)
has "$log" "PASS: package cache refreshed, 2 entries deleted" "reinstall with kill switch"
has "$log" "SKIP: kill switch" "reinstall with kill switch"
rm -f "$kill_switch"

install_module
rm -rf "$cache"
log=$(post_fs_data)
has "$log" "PASS: package cache refreshed, 0 entries deleted" "no cache directory"

install_module
fill_cache
stub "$module_bin/rm" <<'STUB'
#!/bin/sh
exit 1
STUB
log=$(post_fs_data)
has "$log" "FAIL: could not delete 2 package cache entries" "failed wipe"
absent "$module/.package-cache-refreshed" "failed wipe is retried"
rm -f "$module_bin/rm"
log=$(post_fs_data)
has "$log" "PASS: package cache refreshed, 2 entries deleted" "retry after failed wipe"

stub "$module_bin/getprop" <<'STUB'
#!/bin/sh
echo 1
STUB
stub "$module_bin/sleep" <<'STUB'
#!/bin/sh
exit 0
STUB
stub "$module_bin/cmd" <<'STUB'
#!/bin/sh
exit 0
STUB
stub "$module_bin/dumpsys" <<'STUB'
#!/bin/sh
[ "$*" = "package dexopt" ] || exit 0
cat <<'DUMP'
  [app.lawnchair.other]
    path: /system/app/Other/Other.apk
      arm64: [status=verify] [reason=prebuilt] [primary-abi]
  [app.lawnchair.upbox]
    path: /system_ext/priv-app/Wobblechair/Wobblechair.apk
      arm64: [status=speed] [reason=cmdline] [primary-abi]
DUMP
STUB
stub "$module_bin/pm" <<'STUB'
#!/bin/sh
case $1 in
    path) echo "package:${STUB_PM_PATH:-/system_ext/priv-app/Wobblechair/Wobblechair.apk}" ;;
    compile)
        echo "$*" >>"$STUB_COMPILE_LOG"
        echo "${STUB_COMPILE_RESULT:-Success}"
        ;;
esac
STUB
service_boot() {
    : >"$module/upbox-recents.log"
    STUB_COMPILE_LOG="$compile_log" PATH="$module_bin:$PATH" sh "$module/service.sh"
    # The compile runs in the background; wait for its log line.
    local _
    for _ in {1..50}; do
        grep -Eq 'compiled|compile attempt' "$module/upbox-recents.log" && break
        sleep 0.1
    done
    cat "$module/upbox-recents.log"
}
compiles() { if [[ -f $compile_log ]]; then grep -c . "$compile_log"; else echo 0; fi; }
expect_compiles() { [[ $(compiles) == "$1" ]] || die "$2: $(compiles) compile runs, expected $1"; ok; }

install_module
log=$(service_boot)
has "$log" "PASS: compiled $PACKAGE, dexopt status=speed" "first service run"
has "$(cat "$compile_log")" "compile -m speed -f $PACKAGE" "compile command"
exists "$module/.compiled" "first service run"
log=$(service_boot)
has "$log" "INFO: already compiled" "second service run"
expect_compiles 1 "second service run"

# "pm compile" can report Failure with exit code 0. Three attempts per install.
install_module
rm -f "$compile_log"
for attempt in 1 2 3; do
    log=$(STUB_COMPILE_RESULT=Failure service_boot)
    has "$log" "FAIL: compile attempt $attempt of 3 (exit 0): Failure" "failing compile"
    absent "$module/.compiled" "failing compile"
done
log=$(STUB_COMPILE_RESULT=Failure service_boot)
has "$log" "WARN: not compiled, gave up after 3 attempts" "failing compile"
expect_compiles 3 "failing compile"

install_module
rm -f "$compile_log"
log=$(STUB_PM_PATH=/data/app/x/base.apk service_boot)
has "$log" "WARN: not compiled, $PACKAGE does not run from" "update shadow"
expect_compiles 0 "update shadow"
log=$(service_boot)
has "$log" "PASS: compiled" "after removing the update shadow"

# --- Host scripts ------------------------------------------------------------

# Fake device: adb shell runs the command on this computer with /data moved
# below $FAKE. Signals, ownership and labels are only recorded.
export FAKE="$tmpdir/device"
export STUB_LOG="$tmpdir/adb.log"
host_bin="$tmpdir/host-bin"
device_bin="$tmpdir/device-bin"
device_data="$FAKE/data/data/$PACKAGE"
export DEVICE_BIN="$device_bin"

stub "$host_bin/adb" <<'STUB'
#!/usr/bin/env bash
[[ $1 == -s ]] && shift 2
case $1 in
    get-state) echo device ;;
    get-serialno) echo "${STUB_SERIAL:-SERIAL1}" ;;
    push) cp "$2" "$FAKE$3" ;;
    logcat | root | reboot) echo "$1" >>"$STUB_LOG" ;;
    shell | exec-out)
        # Hide the prefix again, but never touch binary exec-out data.
        if [[ $1 == shell ]]; then filter=(sed "s|$FAKE||g"); else filter=(cat); fi
        shift
        printf '%s\n' "$*" >>"$STUB_LOG"
        command=${*//\/data\//$FAKE/data/}
        PATH="$DEVICE_BIN:$PATH" sh -c "$command" | "${filter[@]}"
        exit "${PIPESTATUS[0]}"
        ;;
esac
STUB
stub "$host_bin/sleep" <<'STUB'
#!/bin/sh
exit 0
STUB
for name in pkill chown restorecon; do
    stub "$device_bin/$name" <<'STUB'
#!/bin/sh
exit 0
STUB
done
stub "$device_bin/id" <<'STUB'
#!/bin/sh
echo "${STUB_ID:-uid=0(root) gid=0(root)}"
STUB
stub "$device_bin/su" <<'STUB'
#!/bin/sh
[ "$1" = -c ] && [ $# -eq 2 ] || exit 1
exec sh -c "$2"
STUB
# A uid that does not exist here, in case a signal ever escaped the stubs.
stub "$device_bin/stat" <<'STUB'
#!/bin/sh
echo 1010123:1010123
STUB
stub "$device_bin/ls" <<'STUB'
#!/bin/sh
echo "u:object_r:privapp_data_file:s0:c1,c2 file"
STUB
stub "$device_bin/getprop" <<'STUB'
#!/bin/sh
[ "$1" = sys.boot_completed ] && echo 1
exit 0
STUB
stub "$device_bin/am" <<'STUB'
#!/bin/sh
[ "$1" = get-started-user-state ] && echo "${STUB_USER_STATE:-RUNNING_UNLOCKED}"
exit 0
STUB
stub "$device_bin/cmd" <<'STUB'
#!/bin/sh
echo app.lawnchair.upbox/com.android.quickstep.RecentsActivity
STUB
stub "$device_bin/pm" <<'STUB'
#!/bin/sh
[ "$1" = compile ] && echo Success
exit 0
STUB
stub "$device_bin/dumpsys" <<'STUB'
#!/bin/sh
if [ "$*" = "package dexopt" ]; then
    echo "  [app.lawnchair.upbox]"
    echo "      arm64: [status=${STUB_DEXOPT:-speed}] [reason=cmdline] [primary-abi]"
    exit 0
fi
cat <<DUMP
    codePath=${STUB_CODE_PATH:-/system_ext/priv-app/Wobblechair}
    versionCode=${STUB_PM_CODE:-300} minSdk=26 targetSdk=37
    versionName=${STUB_PM_NAME:-0.3.0}
      android.permission.MANAGE_ACTIVITY_TASKS: granted=true
      android.permission.INTERNAL_SYSTEM_WINDOW: granted=true
      android.permission.SYSTEM_APPLICATION_OVERLAY: granted=true
DUMP
STUB
stub "$FAKE/data/adb/ksu/bin/ksud" <<'STUB'
#!/bin/sh
case "$1 $2" in
    "module install") echo installed ;;
    "profile get") echo '{"umount_modules": false}' ;;
esac
STUB
mkdir -p "$FAKE/data/local/tmp" "$FAKE/data/adb/modules/upbox_recents"
printf 'version=v0.3.0\nversionCode=300\n' >"$FAKE/data/adb/modules/upbox_recents/module.prop"
echo "PASS: overlay mounted" >"$FAKE/data/adb/modules/upbox_recents/upbox-recents.log"

device_check() {
    PATH="$host_bin:$PATH" ANDROID_SERIAL=SERIAL1 "$ROOT_DIR/scripts/device-check.sh" 2>&1
}
status=0
out=$(device_check) || status=$?
((status == 0)) || die "device-check with matching versions exits $status:"$'\n'"$out"
has "$out" "matches installed versionName=0.3.0" "device-check match"
has "$out" "PASS: dexopt status is speed" "device-check compiled"
has_not "$out" "Likely cause" "device-check match"

status=0
out=$(STUB_DEXOPT=run-from-apk-fallback device_check) || status=$?
((status == 0)) || die "a missing compile must be WARN, not FAIL"
has "$out" "WARN: dexopt status is run-from-apk-fallback" "device-check not compiled"

status=0
out=$(STUB_PM_CODE=200 STUB_PM_NAME=0.2.0 device_check) || status=$?
((status == 1)) || die "a version mismatch must fail device-check"
has "$out" "Likely cause: PackageManager reused a stale entry" "device-check mismatch"
has "$out" "adb -s SERIAL1 shell \"su -c 'rm -f /data/system/package_cache/*/Wobblechair-* /data/system/package_cache/*/QuickSwitchOverlay-*'\"" \
    "device-check wipe command"
status=0
out=$(STUB_PM_CODE=200 STUB_CODE_PATH=/data/app/x device_check) || status=$?
has "$out" "Likely cause: Android runs /data/app/x" "device-check shadow mismatch"
has_not "$out" "rm -f" "device-check shadow mismatch"

# Module zips with only the parts device-install.sh reads.
make_zip() {
    local version=$1 code=$2 dir="$tmpdir/zip-$2"
    mkdir -p "$dir"
    printf 'id=upbox_recents\nversion=v%s\nversionCode=%s\n' "$version" "$code" >"$dir/module.prop"
    touch "$dir/customize.sh" "$dir/post-fs-data.sh" "$dir/service.sh"
    (cd "$dir" && zip -q "$tmpdir/$version.zip" ./*)
}
make_zip 0.1.0 100
make_zip 0.2.0 200
make_zip 0.3.0 300

export HOME="$tmpdir/home"
mkdir -p "$HOME"
backups="$HOME/wobblechair-backups"
# backup <name> <mode> <module code> <data code or -> [serial]
backup() {
    local dir="$backups/$1" name=$1 mode=$2 code=$3 data=$4 serial=${5:-}
    mkdir -p "$dir" "$tmpdir/content/databases" "$tmpdir/content/shared_prefs"
    echo "$name" >"$tmpdir/content/databases/launcher.db"
    echo "$name" >"$tmpdir/content/shared_prefs/prefs.xml"
    tar -cf "$dir/app-data.tar" -C "$tmpdir/content" databases shared_prefs
    sha256sum "$dir/app-data.tar" >"$dir/app-data.tar.sha256"
    {
        printf 'created=%sT12:00:00+01:00\n' "$name"
        printf 'package=%s\nmode=%s\n' "$PACKAGE" "$mode"
        printf 'module_version=v%s\nmodule_version_code=%s\n' "$code" "$code"
        if [[ $data != - ]]; then
            printf 'previous_version=v%s\nprevious_version_code=%s\n' "$data" "$data"
        fi
        [[ -z $serial ]] || printf 'device_serial=%s\n' "$serial"
        printf 'app_data_present=1\n'
    } >"$dir/manifest.txt"
}
fresh_device_data() {
    rm -rf "$device_data"
    mkdir -p "$device_data"/{databases,shared_prefs,files,cache}
    echo new >"$device_data/databases/launcher.db"
    echo new >"$device_data/databases/only-new.db"
    echo new >"$device_data/shared_prefs/prefs.xml"
    echo new >"$device_data/files/only-new.txt"
    echo keep >"$device_data/cache/keep"
}
# device_install <answers> <arguments...>
device_install() {
    local answers=$1
    shift
    : >"$STUB_LOG"
    printf '%b' "$answers" | PATH="$host_bin:$PATH" ANDROID_SERIAL=SERIAL1 \
        "$ROOT_DIR/scripts/device-install.sh" "$tmpdir/0.3.0.zip" "$@" 2>&1
}
# Answering "n" shows the plan and changes nothing.
expect_choice() {
    local version=$1 expected=$2 label=$3
    out=$(device_install 'n\n' --rollback "$tmpdir/$version.zip") || die "$label: $out"
    if [[ $expected == none ]]; then
        has "$out" "Keep the app data: no backup made before an upgrade" "$label"
    else
        has "$out" "replace the app data with $backups/$expected/app-data.tar" "$label"
    fi
}
fresh_device_data

expect_choice 0.2.0 none "no backups"

# Upgrades 0.1 to 0.2 to 0.3, a 0.3 reinstall, then a backup made by a rollback.
backup 2026-01-01 install 200 100
backup 2026-02-01 install 300 200
backup 2026-03-01 install 300 300
backup 2026-04-01 rollback 200 300
expect_choice 0.2.0 2026-02-01 "newest backup before the last upgrade"
expect_choice 0.1.0 2026-01-01 "data must not be newer than the rollback version"
expect_choice 0.3.0 2026-03-01 "rollback to another build of the same version"

# Backups of another device never count, damaged ones are skipped.
backup 2026-05-01 install 300 200 OTHER
expect_choice 0.2.0 2026-02-01 "other device"
backup 2026-05-02 install 300 200 SERIAL1
expect_choice 0.2.0 2026-05-02 "same device"
echo damaged >>"$backups/2026-05-02/app-data.tar"
expect_choice 0.2.0 2026-02-01 "damaged backup"
has "$out" "WARN: ignoring damaged backup $backups/2026-05-02/" "damaged backup"

# Manifests written before previous_version_code existed.
rm -rf "$backups"
backup 2026-01-01 install 200 -
backup 2026-02-01 install 300 -
backup 2026-03-01 install 300 -
backup 2026-04-01 rollback 200 -
expect_choice 0.2.0 2026-02-01 "old manifests"
has "$out" "data of versionCode 200, inferred" "old manifests"
rm -rf "$backups"/2026-0[134]-01
expect_choice 0.2.0 2026-02-01 "single old manifest"
has "$out" "data version unknown" "single old manifest"

# Restore replaces the three directories completely and keeps the fresh backup.
rm -rf "$backups"
backup 2026-02-01 install 300 200
out=$(device_install 'y\ny\n' --rollback "$tmpdir/0.2.0.zip") || die "rollback: $out"
has "$out" "PASS: app data replaced with $backups/2026-02-01/app-data.tar" "restore"
has "$out" "PASS: $PACKAGE compiled" "old module without its own compile step"
[[ $(cat "$device_data/databases/launcher.db") == 2026-02-01 ]] || die "database not restored"
[[ $(cat "$device_data/shared_prefs/prefs.xml") == 2026-02-01 ]] || die "prefs not restored"
absent "$device_data/databases/only-new.db" "restore"
absent "$device_data/files" "restore removes a directory the backup does not have"
exists "$device_data/cache/keep" "restore keeps the cache"
absent "$device_data/.upbox-restore" "restore"
log=$(cat "$STUB_LOG")
has "$log" "am force-stop $PACKAGE; pkill -STOP -u 1010123;" "restore stops the app"
has "$log" "chown -R 1010123:1010123" "restore fixes the owner"
has "$log" "restorecon -RDF" "restore fixes the labels"
fresh=$(find "$backups" -mindepth 1 -maxdepth 1 ! -name 2026-02-01)
exists "$fresh/app-data.tar" "fresh backup"
[[ $(tar -xOf "$fresh/app-data.tar" files/only-new.txt) == new ]] || die "fresh backup lacks the newer data"
has "$(cat "$fresh/manifest.txt")" "previous_version_code=300" "fresh manifest"
has "$(cat "$fresh/manifest.txt")" "device_serial=SERIAL1" "fresh manifest"

# The same through "su -c", as on a phone where adbd itself is not root.
rm -rf "${fresh:?}"
fresh_device_data
out=$(STUB_ID='uid=2000(shell)' device_install 'y\ny\n' --rollback "$tmpdir/0.2.0.zip") ||
    die "rollback with su: $out"
has "$(cat "$STUB_LOG")" "su -c 'am force-stop $PACKAGE; pkill -STOP" "rollback with su"
[[ $(cat "$device_data/databases/launcher.db") == 2026-02-01 ]] || die "database not restored with su"
absent "$device_data/files" "rollback with su"

# Without the second confirmation the data stays.
fresh_device_data
out=$(device_install 'y\nn\n' --rollback "$tmpdir/0.2.0.zip") || die "declined restore: $out"
has "$out" "Skipping app data restore" "declined restore"
exists "$device_data/files/only-new.txt" "declined restore"

# --data overrides the choice and is validated before the device is touched.
backup 2025-01-01 install 200 100
out=$(device_install 'y\ny\n' --rollback "$tmpdir/0.2.0.zip" --data "$backups/2025-01-01/app-data.tar") ||
    die "--data: $out"
[[ $(cat "$device_data/databases/launcher.db") == 2025-01-01 ]] || die "--data not restored"
ok
if out=$(device_install 'y\n' --data "$backups/2025-01-01/app-data.tar"); then
    die "--data without --rollback must fail"
fi
has "$out" "--data only works together with --rollback" "--data without --rollback"
tar -cf "$tmpdir/foreign.tar" -C "$tmpdir" home/wobblechair-backups/2025-01-01/manifest.txt
if out=$(device_install 'y\n' --rollback "$tmpdir/0.2.0.zip" --data "$tmpdir/foreign.tar"); then
    die "a foreign archive must be refused"
fi
has "$out" "--data is not a backup archive" "foreign archive"

# App data is encrypted before the first unlock: never write an empty backup.
rm -rf "$backups"
if out=$(STUB_USER_STATE=RUNNING_LOCKED device_install 'y\n'); then
    die "a locked phone must be refused"
fi
has "$out" "was not unlocked since the last boot" "locked phone"
absent "$backups" "locked phone"

printf 'PASS: module update tests (%d checks)\n' "$checks"
