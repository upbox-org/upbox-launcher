#!/usr/bin/env bash
# Capture a full Android logcat on Dennis's computer (adb on the host) for the
# next Wobblechair/QuickSwitch attempt.
#
# Steps and commands:
#   1. `command -v adb` checks that the Android platform-tools `adb` is on PATH.
#   2. `adb devices` lists attached devices. Exactly one device must be listed
#      and it must be in state `device` (authorized and online); otherwise the
#      script stops with FAIL before touching the log directory.
#   3. `mkdir -p "$HOME/qs-logs"` creates the log directory outside the
#      repository. The script resolves its own repository root and refuses to
#      write anywhere inside it. `umask 077` creates the directory/file private.
#   4. `adb logcat -b all -v threadtime > "$log_file"` records all log buffers
#      (main, system, crash, events, ...) with threadtime timestamps into
#      ~/qs-logs/<timestamp>.log.
#   5. A trap handles Ctrl-C (SIGINT) and SIGTERM: it stops `adb logcat`, keeps
#      the partial log, prints `PASS: ...` with the log path and exits 0. A
#      logcat failure prints `FAIL: ...` with the log path and exits 1.
#
# Logs can contain personal data (notifications, app names, account hints,
# location data, ...). They stay outside the repo; never commit or share them
# unreviewed. This script writes only inside ~/qs-logs.
set -uo pipefail

umask 077

fail() {
    printf 'FAIL: %s (log path: %s)\n' "$1" "${log_file:-~/qs-logs/<timestamp>.log}"
    exit 1
}

if ! command -v adb >/dev/null 2>&1; then
    fail "adb was not found on PATH"
fi

if [[ -z ${HOME:-} ]]; then
    fail "HOME is not set"
fi

script_dir=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd) ||
    fail "cannot resolve script directory"
repo_dir=$(cd -- "$script_dir/.." && pwd) ||
    fail "cannot resolve repository directory"
log_dir="$HOME/qs-logs"
case "$log_dir/" in
    "$repo_dir"/*)
        fail "refusing to write inside the repository: $log_dir"
        ;;
esac
log_file="$log_dir/$(date +%Y%m%d-%H%M%S).log"

# Adb output starts with "List of devices attached"; parse the remaining lines.
devices_output=$(adb devices 2>/dev/null) ||
    fail "adb devices failed (is the adb server running?)"
device_lines=$(printf '%s\n' "$devices_output" |
    awk 'NR > 1 && NF >= 2 { print $1 " " $2 }')
device_count=$(printf '%s\n' "$device_lines" |
    awk 'NF { count++ } END { print count + 0 }')

if [[ $device_count -eq 0 ]]; then
    fail "expected exactly one adb device, found none"
elif [[ $device_count -ne 1 ]]; then
    fail "expected exactly one adb device, found $device_count"
fi

read -r device_serial device_state <<<"$device_lines"
if [[ $device_state != "device" ]]; then
    fail "adb device $device_serial is in state '$device_state' (expected 'device'; authorize USB debugging and unlock the phone)"
fi

mkdir -p "$log_dir" || fail "cannot create log directory $log_dir"
chmod 700 "$log_dir" 2>/dev/null || true

printf 'Capturing adb logcat to %s (press Ctrl-C to stop)\n' "$log_file"

logcat_pid=
interrupted=0
# shellcheck disable=SC2317 # invoked indirectly through trap
on_signal() {
    interrupted=1
    if [[ -n $logcat_pid ]]; then
        # Background jobs ignore SIGINT in a non-interactive shell; use SIGTERM.
        kill -TERM "$logcat_pid" 2>/dev/null || true
    fi
}
trap on_signal INT TERM

adb logcat -b all -v threadtime >"$log_file" &
logcat_pid=$!

logcat_status=0
while true; do
    if wait "$logcat_pid"; then
        logcat_status=0
        break
    else
        logcat_status=$?
    fi

    if ((interrupted)); then
        for _ in {1..20}; do
            kill -0 "$logcat_pid" 2>/dev/null || break
            sleep 0.1
        done
        if kill -0 "$logcat_pid" 2>/dev/null; then
            kill -KILL "$logcat_pid" 2>/dev/null || true
        fi
        wait "$logcat_pid" 2>/dev/null || true
        break
    fi

    if ! kill -0 "$logcat_pid" 2>/dev/null; then
        break
    fi
done
logcat_pid=
trap - INT TERM

if ((interrupted)); then
    printf '\nPASS: log saved to %s\n' "$log_file"
    exit 0
fi
if ((logcat_status == 0)); then
    printf 'PASS: log saved to %s\n' "$log_file"
    exit 0
fi

fail "adb logcat exited with status $logcat_status"
