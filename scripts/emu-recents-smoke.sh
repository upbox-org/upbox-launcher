#!/usr/bin/env bash
# Gesture-navigation smoke test for the Wobblechair Recents provider on the
# dedicated upbox-recents AVD. Screenshots are written to out/emu-recents/.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)

AVD_NAME=upbox-recents
AVD_PORT=${UPBOX_RECENTS_PORT:-5558}
SERIAL="emulator-$AVD_PORT"
ADB_TIMEOUT=${UPBOX_ADB_TIMEOUT:-60}
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
SHOT_DIR="$OUT_DIR/emu-recents"

PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="$PACKAGE/com.android.quickstep.RecentsActivity"
LAUNCHER_COMPONENT="$PACKAGE/app.lawnchair.LawnchairLauncher"

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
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
    fail "Android SDK not found (set ANDROID_SDK_ROOT)"
}

setup_tools() {
    SDK_DIR=$(sdk_root)
    ADB="$SDK_DIR/platform-tools/adb"
    [[ -x $ADB ]] || fail "adb missing: $ADB"
    export ANDROID_SDK_ROOT=$SDK_DIR
    export ANDROID_HOME=$SDK_DIR
}

adb_cmd() { "$ADB" -s "$SERIAL" "$@"; }

adb_timeout() {
    local seconds=$1
    shift
    timeout "$seconds" "$ADB" -s "$SERIAL" "$@"
}

is_booted() {
    local booted
    booted=$(adb_timeout 10 shell getprop sys.boot_completed 2>/dev/null |
        tr -d '\r' || true)
    [[ $booted == 1 ]]
}

outline_component() {
    local line
    line=$(adb_timeout 20 shell dumpsys activity activities 2>/dev/null |
        tr -d '\r' | sed -n '/topResumedActivity=/p' | head -n1 || true)
    if [[ -n $line ]]; then
        sed -n 's/.*topResumedActivity=ActivityRecord{[^ ]* [^ ]* \([^} ]*\).*/\1/p' <<<"$line"
    fi
}

top_component() {
    outline_component
}

wait_for_exact() {
    local want=$1 timeout_s=$2 comp
    local deadline=$((SECONDS + timeout_s))
    while ((SECONDS < deadline)); do
        comp=$(top_component || true)
        if [[ $comp == "$want" ]]; then
            return 0
        fi
        sleep 1
    done
    return 1
}

wait_for_prefix() {
    local prefix=$1 timeout_s=$2 comp
    local deadline=$((SECONDS + timeout_s))
    while ((SECONDS < deadline)); do
        comp=$(top_component || true)
        if [[ $comp == "$prefix"* ]]; then
            return 0
        fi
        sleep 1
    done
    return 1
}

screen_size() {
    local size width height
    size=$(adb_timeout 20 shell wm size 2>/dev/null | tr -d '\r' |
        sed -n 's/^Physical size: \([0-9]\+\)x\([0-9]\+\).*/\1 \2/p' |
        tail -n1 || true)
    read -r width height <<<"${size:-1080 2400}"
    printf '%s %s\n' "${width:-1080}" "${height:-2400}"
}

screencap() {
    local path=$1
    adb_timeout 60 exec-out screencap -p >"$path" ||
        fail "screencap failed: $path"
    [[ -s $path ]] || fail "screenshot is empty: $path"
    [[ $(od -An -tx1 -N4 "$path" | tr -d ' \n') == 89504e47 ]] ||
        fail "screenshot is not a PNG: $path"
}

launch_settings() {
    if ! adb_timeout 30 shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1; then
        fail "could not open Android Settings"
    fi
    if ! wait_for_prefix com.android.settings/ 30; then
        fail "Settings did not reach the foreground (top activity: $(top_component || true))"
    fi
}

check_launcher_alive() {
    local pid crash
    pid=$(adb_timeout 10 shell pidof "$PACKAGE" 2>/dev/null | tr -d '\r' || true)
    if [[ -z $pid ]]; then
        fail "launcher process $PACKAGE is not running"
    fi
    crash=$(adb_timeout 20 logcat -b crash -d 2>/dev/null | tr -d '\r' |
        sed '/^--------- beginning of/d' | sed '/^[[:space:]]*$/d' || true)
    if [[ $crash == *"$PACKAGE"* || $crash == *"Lawnchair"* || $crash == *"quickstep"* ]]; then
        printf 'FAIL: launcher crashed:\n%s\n' "$crash" >&2
        exit 1
    fi
}

analyze_card() {
    # Classify the running-app card interior (middle 50% x 27..68% height) as
    # "flat <hex>" when every pixel is one colour, otherwise "varied <hex>".
    local image=$1 result
    result=$(python3 - "$image" <<'PY'
import struct
import sys
import zlib

path = sys.argv[1]
data = open(path, "rb").read()
if data[:8] != b"\x89PNG\r\n\x1a\n":
    sys.exit("not a PNG file")
pos = 8
width = height = bit_depth = color_type = None
idat = []
while pos + 8 <= len(data):
    length = struct.unpack(">I", data[pos:pos + 4])[0]
    kind = data[pos + 4:pos + 8]
    chunk = data[pos + 8:pos + 8 + length]
    pos += 12 + length
    if kind == b"IHDR":
        width, height, bit_depth, color_type, _, _, interlace = struct.unpack(
            ">IIBBBBB", chunk)
        if interlace or bit_depth != 8 or color_type not in (2, 6):
            sys.exit("unsupported PNG format")
    elif kind == b"IDAT":
        idat.append(chunk)
    elif kind == b"IEND":
        break
if width is None or height is None:
    sys.exit("PNG header missing")
bpp = 3 if color_type == 2 else 4
stride = width * bpp
raw = zlib.decompress(b"".join(idat))
x0 = int(width * 25 / 100)
x1 = int(width * 75 / 100)
y0 = int(height * 27 / 100)
y1 = int(height * 68 / 100)
prev = bytearray(stride)
offset = 0
first = None
for y in range(y1):
    filter_type = raw[offset]
    offset += 1
    row = bytearray(raw[offset:offset + stride])
    offset += stride
    if filter_type == 0:
        pass
    elif filter_type == 1:
        for i in range(bpp, stride):
            row[i] = (row[i] + row[i - bpp]) & 255
    elif filter_type == 2:
        for i in range(stride):
            row[i] = (row[i] + prev[i]) & 255
    elif filter_type == 3:
        for i in range(stride):
            left = row[i - bpp] if i >= bpp else 0
            row[i] = (row[i] + ((left + prev[i]) >> 1)) & 255
    elif filter_type == 4:
        for i in range(stride):
            left = row[i - bpp] if i >= bpp else 0
            up = prev[i]
            up_left = prev[i - bpp] if i >= bpp else 0
            p = left + up - up_left
            pa = abs(p - left)
            pb = abs(p - up)
            pc = abs(p - up_left)
            pred = left if (pa <= pb and pa <= pc) else (up if pb <= pc else up_left)
            row[i] = (row[i] + pred) & 255
    else:
        sys.exit("bad PNG filter")
    if y >= y0:
        for x in range(x0, x1):
            off = x * bpp
            pixel = (row[off], row[off + 1], row[off + 2])
            if first is None:
                first = pixel
            elif pixel != first:
                print("varied %02x%02x%02x" % first)
                sys.exit(0)
    prev = row
if first is None:
    sys.exit("empty card region")
print("flat %02x%02x%02x" % first)
PY
    ) || fail "could not analyze PNG $image"
    printf '%s\n' "$result"
}

verify_card_not_flat() {
    local image=$1 result state color
    result=$(analyze_card "$image")
    state=${result%% *}
    color=${result#* }
    if [[ $state == flat ]]; then
        fail "empty live tile: running-app card area in $(basename "$image") is a flat single colour (#$color)"
    fi
    say "    card area in $(basename "$image") is not flat"
}

verify_running_task_page() {
    local image=$1 label=$2 recents
    recents=$(adb_timeout 20 shell dumpsys activity recents 2>/dev/null |
        tr -d '\r' || true)
    if [[ $recents != *"com.android.settings"* ]]; then
        fail "$label: Overview does not list the running Settings task"
    fi
    verify_card_not_flat "$image"
    pass "$label: Overview reopened on the running-task page with a non-flat card ($image)"
}

report_overview_failure() {
    local label=$1 comp note
    comp=$(top_component || true)
    note=$(adb_timeout 10 logcat -d 2>/dev/null | tr -d '\r' |
        grep -F 'Recents animation start has been pending' | tail -n1 || true)
    if [[ -n $note ]]; then
        warn "logcat: $note"
    fi
    fail "$label: swipe up did not open Overview (top activity: ${comp:-unknown})"
}

cmd_smoke() {
    setup_tools
    if [[ ! -d ${SDK_DIR}/platform-tools ]]; then
        fail "platform-tools missing"
    fi
    if ! adb_timeout 10 shell getprop sys.boot_completed >/dev/null 2>&1 ||
        ! is_booted; then
        fail "emulator $AVD_NAME is not running and booted (run scripts/emu-recents.sh setup)"
    fi

    local mode overlay recents pkg_dump
    mode=$(adb_timeout 20 shell settings get secure navigation_mode 2>/dev/null |
        tr -d '\r' || true)
    overlay=$(adb_timeout 20 shell cmd overlay list 2>/dev/null | tr -d '\r' || true)
    if [[ $mode != 2 ]] ||
        ! grep -Fq '[x] com.android.internal.systemui.navbar.gestural' <<<"$overlay"; then
        fail "gesture navigation is not active on $AVD_NAME (run scripts/emu-recents.sh setup)"
    fi
    recents=$(adb_timeout 20 shell cmd overlay lookup android \
        android:string/config_recentsComponentName 2>/dev/null | tr -d '\r' | head -n1 || true)
    if [[ $recents != "$RECENTS_COMPONENT" ]]; then
        fail "Recents provider not active (config_recentsComponentName=${recents:-<empty>}; run scripts/emu-recents.sh setup)"
    fi
    pkg_dump=$(adb_timeout "$ADB_TIMEOUT" shell dumpsys package "$PACKAGE" 2>/dev/null |
        tr -d '\r' || true)
    grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=true' <<<"$pkg_dump" ||
        fail "MANAGE_ACTIVITY_TASKS: granted=true missing (run scripts/emu-recents.sh setup)"

    mkdir -p "$SHOT_DIR"
    adb_timeout 20 logcat -b crash -c >/dev/null 2>&1 || true
    adb_timeout 20 shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    adb_timeout 20 shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb_timeout 20 shell svc power stayon true >/dev/null 2>&1 || true

    local width height x start_y overview_end_y home_end_y i tag image
    read -r width height <<<"$(screen_size)"
    x=$((width / 2))
    start_y=$((height - 20))
    overview_end_y=$((height * 80 / 100))
    home_end_y=$((height / 4))

    say "==> smoke test: 10 Overview swipes, then 5 Home/Overview cycles"
    for i in $(seq 1 10); do
        tag=$(printf '%02d' "$i")
        launch_settings
        check_launcher_alive
        adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$overview_end_y" 8000 \
            >/dev/null || fail "input swipe to Overview failed ($i/10)"
        if ! wait_for_exact "$RECENTS_COMPONENT" 15; then
            image="$SHOT_DIR/overview-$tag.png"
            screencap "$image" || true
            check_launcher_alive || true
            report_overview_failure "Overview swipe $i/10"
        fi
        image="$SHOT_DIR/overview-$tag.png"
        screencap "$image"
        check_launcher_alive
        verify_card_not_flat "$image"
        pass "Overview $i/10 opened with running-app card ($image)"
    done

    for i in $(seq 1 5); do
        tag=$(printf '%02d' "$i")
        adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$home_end_y" 150 \
            >/dev/null || fail "input swipe to Home failed ($i/5)"
        if ! wait_for_exact "$LAUNCHER_COMPONENT" 15; then
            fail "Home swipe $i/5 did not reach Home (top activity: $(top_component || true))"
        fi
        image="$SHOT_DIR/home-$tag.png"
        screencap "$image"
        check_launcher_alive

        launch_settings
        adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$overview_end_y" 8000 \
            >/dev/null || fail "input swipe to reopened Overview failed ($i/5)"
        if ! wait_for_exact "$RECENTS_COMPONENT" 15; then
            image="$SHOT_DIR/reopen-$tag.png"
            screencap "$image" || true
            check_launcher_alive || true
            report_overview_failure "Reopen $i/5"
        fi
        image="$SHOT_DIR/reopen-$tag.png"
        screencap "$image"
        check_launcher_alive
        verify_running_task_page "$image" "Home cycle $i/5"
    done

    pass "smoke test passed: 10/10 Overview openings and 5/5 Home/Overview cycles"
}

case "${1:-}" in
smoke | "") cmd_smoke ;;
help | -h | --help)
    cat <<'EOF'
usage: scripts/emu-recents-smoke.sh

Runs the gesture-navigation smoke test on the running upbox-recents AVD
after scripts/emu-recents.sh setup. It opens Settings, swipes up to
Overview ten times and checks the running-app card for flat single-colour
tiles and launcher crashes, then swipes to Home five times and asserts
Overview reopens on the running-task page. Screenshots go to
out/emu-recents/.
EOF
    ;;
*)
    fail "unknown argument: $1"
    ;;
esac
