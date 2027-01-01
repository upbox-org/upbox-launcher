#!/usr/bin/env bash
# Gesture-navigation smoke test for the Wobblechair Recents provider on the
# dedicated upbox-recents AVD. Screenshots are written to out/emu-recents/.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)

AVD_NAME=${UPBOX_RECENTS_AVD:-upbox-recents}
AVD_PORT=${UPBOX_RECENTS_PORT:-5558}
SERIAL="emulator-$AVD_PORT"
ADB_TIMEOUT=${UPBOX_ADB_TIMEOUT:-60}
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
SHOT_DIR="$OUT_DIR/emu-recents"

PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="$PACKAGE/com.android.quickstep.RecentsActivity"
LAUNCHER_COMPONENT="$PACKAGE/app.lawnchair.LawnchairLauncher"
PREFS_DEVICE="/data/data/$PACKAGE/shared_prefs/com.android.launcher3.prefs.xml"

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

ui_xml() {
    if adb_timeout 20 shell uiautomator dump /sdcard/upbox-recents-ui.xml \
        >/dev/null 2>&1; then
        adb_timeout 20 shell cat /sdcard/upbox-recents-ui.xml 2>/dev/null || true
    fi
}

ui_is_overview() {
    # The panel and the cards are there during the swipe already. The action buttons
    # only show once Overview is at rest, so a swipe that got stuck does not count.
    [[ $(ui_xml) == *':id/action_screenshot"'* ]]
}

ui_is_home() {
    local xml
    xml=$(ui_xml)
    [[ $xml == *':id/workspace"'* && $xml != *':id/overview_panel"'* ]]
}

wait_for_overview() {
    local timeout_s=$1 comp
    local deadline=$((SECONDS + timeout_s))
    while ((SECONDS < deadline)); do
        comp=$(top_component || true)
        if [[ $comp == "$RECENTS_COMPONENT" || $comp == "$LAUNCHER_COMPONENT" ]] &&
            ui_is_overview; then
            sleep 1
            return 0
        fi
        sleep 1
    done
    return 1
}

wait_for_home() {
    local timeout_s=$1 comp
    local deadline=$((SECONDS + timeout_s))
    while ((SECONDS < deadline)); do
        comp=$(top_component || true)
        if [[ $comp == "$LAUNCHER_COMPONENT" ]] && ui_is_home; then
            sleep 1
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

wait_for_touch_service() {
    # After the launcher was stopped, SystemUI announces a retry after 1, 2, 4 or more seconds
    # and runs it even when it is connected by then. That replaces the touch service, and a
    # swipe that is under way stays unfinished. So wait for the connection after the retry.
    local deadline=$((SECONDS + 45))
    while ((SECONDS < deadline)); do
        if adb_timeout 20 logcat -d -v epoch -s LauncherProxyService 2>/dev/null | tr -d '\r' |
            awk '/will try again in/ {due = $1 + substr($0, match($0, /in [0-9]+ms/) + 3) / 1000}
                /connected, initializing/ {connected = $1}
                END {exit !(connected >= due)}'; then
            return 0
        fi
        sleep 1
    done
    warn "SystemUI is still connecting to the launcher"
}

configure_launcher() {
    # Optional: RECENTS_IMAGE=true, RECENTS_SORT=<default order>, RECENTS_LOCK=true
    # for the App locking button, RECENTS_CLEAR=true for the Clear all button.
    local mode=$1 style=$2 search=$3 strip=$4
    local prefs_file="$SHOT_DIR/prefs/com.android.launcher3.prefs.xml"
    local owner mode_bits
    mkdir -p "$SHOT_DIR/prefs"
    adb_timeout 20 shell "am force-stop $PACKAGE" >/dev/null 2>&1 || true
    owner=$(adb_timeout 20 shell "stat -c '%u:%g' '$PREFS_DEVICE'" 2>/dev/null |
        tr -d '\r' || true)
    mode_bits=$(adb_timeout 20 shell "stat -c '%a' '$PREFS_DEVICE'" 2>/dev/null |
        tr -d '\r' || true)
    [[ -n $owner ]] || owner=10151:10151
    [[ -n $mode_bits ]] || mode_bits=660
    if adb_timeout 20 shell "test -f '$PREFS_DEVICE'" >/dev/null 2>&1; then
        adb_timeout 30 pull "$PREFS_DEVICE" "$prefs_file" >/dev/null ||
            fail "could not pull $PREFS_DEVICE"
    else
        printf "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n</map>\n" \
            >"$prefs_file"
    fi
    python3 - "$prefs_file" "$mode" "$style" "$search" "$strip" "${RECENTS_IMAGE:-false}" \
        "${RECENTS_SORT:-}" "${RECENTS_LOCK:-false}" "${RECENTS_CLEAR:-false}" <<'PY'
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

path = Path(sys.argv[1])
mode, style, search, strip, image, sort, lock, clear = sys.argv[2:10]
tree = ET.parse(path)
root = tree.getroot()
keys = {
    "upbox_recents_show_info_bar",
    "upbox_recents_info_bar_style",
    "upbox_recents_show_cpu_load",
    "upbox_recents_show_gpu_load",
    "upbox_recents_show_icon_strip",
    "upbox_recents_view_mode",
    "upbox_recents_show_search_and_sort",
    "upbox_recents_default_sort_order",
    "upbox_recents_mini_grid_columns",
    "upbox_recents_mini_grid_rows",
    "upbox_recents_mini_grid_card_scale_pct",
    "upbox_recents_one_handed_mode",
    "upbox_recents_swipe_down_action",
    "upbox_recents_custom_image_enabled",
    "upbox_recents_bg_filename",
    "upbox_recents_bg_version",
    "upbox_recents_custom_blur_enabled",
    "upbox_recents_blur_strength",
    "pref_recentsTranslucentBackground",
    "pref_recentTranslucentBackgroundAlpha",
    "pref_lockedAsAction",
    "pref_clearAllAsAction",
}
for element in list(root):
    if element.get("name") in keys:
        root.remove(element)

def add_bool(name, value):
    element = ET.SubElement(root, "boolean")
    element.set("name", name)
    element.set("value", "true" if value == "true" else "false")

def add_string(name, value):
    element = ET.SubElement(root, "string")
    element.set("name", name)
    element.text = value

add_bool("upbox_recents_show_info_bar", "true" if style != "-" else "false")
if style != "-":
    add_string("upbox_recents_info_bar_style", style)
add_bool("upbox_recents_show_cpu_load", "false")
add_bool("upbox_recents_show_gpu_load", "false")
add_bool("upbox_recents_show_icon_strip", strip)
add_bool("upbox_recents_show_search_and_sort", search)
add_string("upbox_recents_view_mode", mode)
if sort:
    add_string("upbox_recents_default_sort_order", sort)
add_bool("pref_lockedAsAction", lock)
add_bool("pref_clearAllAsAction", clear)
if image == "true":
    # Custom image without scrim and blur, so its exact colour is visible.
    add_bool("upbox_recents_custom_image_enabled", "true")
    add_string("upbox_recents_bg_filename", "solid.png")
    add_bool("upbox_recents_custom_blur_enabled", "true")
    add_bool("pref_recentsTranslucentBackground", "true")
    for kind, name, value in (
        ("long", "upbox_recents_bg_version", "1"),
        ("int", "upbox_recents_blur_strength", "0"),
        ("float", "pref_recentTranslucentBackgroundAlpha", "0.0"),
    ):
        ET.SubElement(root, kind, {"name": name, "value": value})
tree.write(path, encoding="utf-8", xml_declaration=True)
PY
    adb_timeout 30 push "$prefs_file" "$PREFS_DEVICE" >/dev/null ||
        fail "could not push $PREFS_DEVICE"
    adb_timeout 20 shell "chown $owner '$PREFS_DEVICE'; chmod $mode_bits '$PREFS_DEVICE'; restorecon '$PREFS_DEVICE'" \
        >/dev/null 2>&1 || true
    # Home may have been restarted by the first force-stop before the prefs
    # push landed; stop it once more so HOME loads the written values.
    adb_timeout 20 shell "am force-stop $PACKAGE" >/dev/null 2>&1 || true
    adb_timeout 20 shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    adb_timeout 20 shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    if ! wait_for_home 25; then
        fail "launcher did not return to Home (mode=$mode info=$style search=$search strip=$strip)"
    fi
    wait_for_touch_service
    sleep 3
}

launch_settings() {
    if ! adb_timeout 30 shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1; then
        fail "could not open Android Settings"
    fi
    if ! wait_for_prefix com.android.settings/ 30; then
        fail "Settings did not reach the foreground (top activity: $(top_component || true))"
    fi
    sleep 1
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

check_alignment() {
    # Compare the running app's live tile with the visible neighbour task card.
    # Dummy apps have dark action bars so both top edges are detectable; PASS is
    # a top edge and height difference of at most 2 px (width is compared when
    # the neighbour card is fully visible on screen).
    local image=$1 label=$2 output
    if output=$(python3 - "$image" <<'PY'
import struct
import sys
import zlib


def decode(path):
    data = open(path, "rb").read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise ValueError("not a PNG file")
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
                raise ValueError("unsupported PNG format")
        elif kind == b"IDAT":
            idat.append(chunk)
        elif kind == b"IEND":
            break
    if width is None or height is None:
        raise ValueError("PNG header missing")
    bpp = 3 if color_type == 2 else 4
    stride = width * bpp
    raw = zlib.decompress(b"".join(idat))
    rows = []
    prev = bytearray(stride)
    offset = 0
    for _ in range(height):
        filter_type = raw[offset]
        offset += 1
        row = bytearray(raw[offset:offset + stride])
        offset += stride
        if filter_type == 1:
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
        elif filter_type != 0:
            raise ValueError("bad PNG filter")
        rows.append(row)
        prev = row
    return width, height, bpp, rows


W, H, bpp, rows = decode(sys.argv[1])


def rgb(x, y):
    off = x * bpp
    row = rows[y]
    return row[off], row[off + 1], row[off + 2]


def is_bar(x, y):
    r, g, b = rgb(x, y)
    return r <= 45 and g <= 45 and b <= 45


def runs_on_row(y, x0, x1, min_len):
    runs = []
    start = None
    for x in range(x0, x1):
        if is_bar(x, y):
            if start is None:
                start = x
        elif start is not None:
            if x - start >= min_len:
                runs.append((start, x - 1))
            start = None
    if start is not None and x1 - start >= min_len:
        runs.append((start, x1 - 1))
    return runs


def bands_in(x0, x1, row_min, min_height):
    selected = []
    for y in range(int(H * 0.04), int(H * 0.80)):
        runs = runs_on_row(y, x0, x1, max(8, int(W * 0.05)))
        if sum(r - l + 1 for l, r in runs) >= row_min:
            selected.append(y)
    bands = []
    if selected:
        start = prev = selected[0]
        for y in selected[1:]:
            if y == prev + 1:
                prev = y
            else:
                bands.append((start, prev))
                start = prev = y
        bands.append((start, prev))
    return [b for b in bands if b[1] - b[0] + 1 >= min_height]


def close(c1, c2, tol=60):
    return sum(abs(c1[i] - c2[i]) for i in range(3)) <= tol


x_mid0, x_mid1 = int(W * 0.25), int(W * 0.75)
bands = bands_in(x_mid0, x_mid1, int(W * 0.12), max(12, int(H * 0.01)))
if not bands:
    raise SystemExit("no dark app bar found in the running task card")
live_top, bar_bottom = max(bands, key=lambda b: b[1] - b[0])

runtime_l, runtime_r = None, None
for y in range(max(live_top, bar_bottom - max(20, int(H * 0.02))), bar_bottom + 1):
    for l, r in runs_on_row(y, 0, W, max(20, int(W * 0.10))):
        if r < x_mid0 or l > x_mid1:
            continue
        if runtime_l is None or (r - l) > (runtime_r - runtime_l):
            runtime_l, runtime_r = l, r
if runtime_l is None:
    raise SystemExit("could not determine running app width")
live_left, live_right = runtime_l, runtime_r

side = None
neighbor = None
for name, x0, x1 in (("left", 0, int(W * 0.15)), ("right", int(W * 0.85), W)):
    sbands = bands_in(x0, x1, int(W * 0.04), max(12, int(H * 0.01)))
    for top, bottom in sorted(sbands, key=lambda b: b[1] - b[0], reverse=True):
        if abs(top - live_top) > H * 0.25:
            continue
        sx = max(5, int(W * 0.05)) if name == "left" else min(W - 6, W - 1 - int(W * 0.05))
        bgx = W - 6 if name == "left" else 5
        bot = top
        gap = 0
        for y in range(bottom + 1, int(H * 0.94)):
            if not close(rgb(sx, y), rgb(bgx, y)):
                bot = y
                gap = 0
            else:
                gap += 1
                if gap >= 4:
                    break
        nl, nr = None, None
        for y in range(top, bottom + 1):
            for l, r in runs_on_row(y, x0, x1, max(8, int(W * 0.03))):
                if nl is None:
                    nl, nr = l, r
                else:
                    nl = min(nl, l)
                    nr = max(nr, r)
        width = None if nl is None or nl <= 0 or nr >= W - 1 else nr - nl + 1
        neighbor = (top, bot, width)
        side = name
        break
    if side is not None:
        break

if side is None:
    raise SystemExit("no neighbour task card found at the screen edge")

bgx = W - 6 if side == "left" else 5
live_width = live_right - live_left + 1
cx = (live_left + live_right) // 2
sample_xs = (live_left + live_width // 5, cx, live_right - live_width // 5)
live_bottom = bar_bottom
gap = 0
for y in range(bar_bottom + 1, int(H * 0.94)):
    bg = rgb(bgx, y)
    background_cols = sum(1 for sx in sample_xs if close(rgb(sx, y), bg))
    if background_cols < 2:
        live_bottom = y
        gap = 0
    else:
        gap += 1
        if gap >= 4:
            break

live_height = live_bottom - live_top + 1
neighbor_top, neighbor_bottom, neighbor_width = neighbor
neighbor_height = neighbor_bottom - neighbor_top + 1
top_diff = live_top - neighbor_top
height_diff = live_height - neighbor_height
width_diff = None if neighbor_width is None else live_width - neighbor_width
max_diff = 2
ok = (
    abs(top_diff) <= max_diff
    and abs(height_diff) <= max_diff
    and (width_diff is None or abs(width_diff) <= max_diff)
)
print(
    "live=top:%d bottom:%d width:%d height:%d neighbor=%s:top:%d bottom:%d height:%d "
    "neighbor_width=%s top_diff=%d height_diff=%d width_diff=%s %s"
    % (
        live_top,
        live_bottom,
        live_width,
        live_height,
        side,
        neighbor_top,
        neighbor_bottom,
        neighbor_height,
        "clipped" if neighbor_width is None else str(neighbor_width),
        top_diff,
        height_diff,
        "n/a" if width_diff is None else str(width_diff),
        "PASS" if ok else "FAIL",
    )
)
sys.exit(0 if ok else 1)
PY
    ); then
        pass "$label: live tile aligns with the neighbour card ($output)"
    else
        printf 'FAIL: %s: live tile does not align with the neighbour card (%s)\n' \
            "$label" "$output" >&2
        ALIGNMENT_FAILURES=$((ALIGNMENT_FAILURES + 1))
        return 1
    fi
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

swipe_to_overview() {
    local x=$1 start_y=$2 end_y=$3 label=$4 comp
    adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$end_y" 8000 \
        >/dev/null || fail "$label: input swipe to Overview failed"
    if wait_for_overview 15; then
        return 0
    fi
    comp=$(top_component || true)
    if [[ $comp == com.android.settings/* ]]; then
        # The gesture sometimes gets dropped right after a launcher restart.
        warn "$label: Overview swipe ignored, retrying once from Settings"
        sleep 2
        adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$end_y" 8000 \
            >/dev/null || fail "$label: input swipe retry to Overview failed"
        if wait_for_overview 15; then
            return 0
        fi
    fi
    return 1
}

launch_dummy_pair() {
    local package component
    for package in org.upbox.dummy.p001 org.upbox.dummy.p002; do
        if ! adb_timeout 20 shell pm path "$package" >/dev/null 2>&1; then
            fail "dummy app $package is not installed on $AVD_NAME"
        fi
        component="$package/org.upbox.dummy.DummyActivity"
        if ! adb_timeout 30 shell am start -W -n "$component" >/dev/null 2>&1; then
            fail "could not launch dummy app $package"
        fi
        if ! wait_for_prefix "$package/" 20; then
            fail "dummy app $package did not reach the foreground (top: $(top_component || true))"
        fi
        sleep 1
    done
}

run_alignment_scenario() {
    local name=$1 label=$2 x=$3 start_y=$4 overview_end_y=$5 home_end_y=$6
    local image="$SHOT_DIR/alignment-$name.png"
    launch_dummy_pair
    check_launcher_alive
    if ! swipe_to_overview "$x" "$start_y" "$overview_end_y" "$label"; then
        screencap "$image" || true
        check_launcher_alive || true
        report_overview_failure "$label"
    fi
    # Wait for the Overview transition and live tile placement to settle.
    sleep 3
    screencap "$image"
    check_launcher_alive
    if check_alignment "$image" "$label"; then
        pass "$label: alignment cycle verified ($image)"
    fi
    adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$home_end_y" 150 \
        >/dev/null || fail "$label: input swipe to Home failed"
    if ! wait_for_home 15; then
        fail "$label: Home swipe did not reach Home (top activity: $(top_component || true))"
    fi
}

run_scenario() {
    local name=$1 label=$2 x=$3 start_y=$4 overview_end_y=$5 home_end_y=$6
    local image
    launch_settings
    check_launcher_alive
    if ! swipe_to_overview "$x" "$start_y" "$overview_end_y" "$label"; then
        image="$SHOT_DIR/scenario-$name.png"
        screencap "$image" || true
        check_launcher_alive || true
        report_overview_failure "$label"
    fi
    image="$SHOT_DIR/scenario-$name.png"
    screencap "$image"
    check_launcher_alive
    verify_card_not_flat "$image"
    pass "$label: Overview opened on the running-task page ($image)"

    adb_timeout 30 shell input swipe "$x" "$start_y" "$x" "$home_end_y" 150 \
        >/dev/null || fail "$label: input swipe to Home failed"
    if ! wait_for_home 15; then
        fail "$label: Home swipe did not reach Home (top activity: $(top_component || true))"
    fi
    image="$SHOT_DIR/scenario-$name-home.png"
    screencap "$image"
    check_launcher_alive
    pass "$label: Home cycle verified ($image)"
}

run_alignment_matrix() {
    local x=$1 start_y=$2 overview_end_y=$3 home_end_y=$4
    ALIGNMENT_FAILURES=0
    say "==> alignment matrix: live tile versus neighbour task card"
    configure_launcher standard - false false
    run_alignment_scenario no-extras "Alignment no extras" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard minimal false false
    run_alignment_scenario info-minimal "Alignment info bar minimal" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard icons_pill false false
    run_alignment_scenario info-icons "Alignment info bar icons pill" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard bar_meter false false
    run_alignment_scenario info-bar "Alignment info bar meter" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard dashboard_mini false false
    run_alignment_scenario info-dashboard "Alignment info bar mini dashboard" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard - true false
    run_alignment_scenario search "Alignment search and sort bar" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard - false true
    run_alignment_scenario strip "Alignment icon strip" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard dashboard_mini true true
    run_alignment_scenario all-chrome "Alignment all chrome combined" \
        "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard - false false
    if (( ALIGNMENT_FAILURES > 0 )); then
        fail "alignment matrix failed: $ALIGNMENT_FAILURES scenario(s) misaligned"
    fi
    pass "alignment matrix passed: no extras, every info bar style, search, strip and all chrome"
}

# Solid colours for the full-screen checks: home wallpaper and Recents image.
WALLPAPER_COLOR=FF00FF
IMAGE_COLOR=00C800
# Body colours of the dummy cards p001 to p003, their action bar and dark text.
CARD_COLORS=(71bfef ba8eee 3b5ded 336699 1f1b1c)
IMAGE_DEVICE="/data/data/$PACKAGE/files/upbox_recents_bg.webp"
CHROME_CHECK="$ROOT_DIR/scripts/recents_chrome_check.py"

chrome_check() {
    # chrome_check <label> <command> <args...>: counts a failure, never exits.
    local label=$1 output
    shift
    if output=$(PYTHONDONTWRITEBYTECODE=1 python3 "$CHROME_CHECK" "$@"); then
        pass "$label ($output)"
    else
        printf 'FAIL: %s (%s)\n' "$label" "$output" >&2
        CHECK_FAILURES=$((CHECK_FAILURES + 1))
    fi
}

set_rotation() {
    # The lock only survives the next app start when an app is in front.
    adb_timeout 20 shell "cmd window user-rotation lock $1" >/dev/null 2>&1 ||
        fail "could not lock the display rotation to $1"
    sleep 2
}

display_size() {
    adb_timeout 20 shell dumpsys window displays 2>/dev/null | tr -d '\r' |
        sed -n 's/.* cur=\([0-9]*\)x\([0-9]*\).*/\1 \2/p' | head -n1
}

clear_app_tasks() {
    local id
    for id in $(adb_timeout 20 shell dumpsys activity recents 2>/dev/null | tr -d '\r' |
        grep 'Recent #' | grep -v type=home |
        sed -n 's/.*Task{[^ ]* #\([0-9]*\) .*/\1/p'); do
        adb_timeout 20 shell am stack remove "$id" >/dev/null 2>&1 || true
    done
}

start_dummy() {
    local package="org.upbox.dummy.$1"
    adb_timeout 30 shell am start -W -n "$package/org.upbox.dummy.DummyActivity" \
        >/dev/null 2>&1 || fail "could not launch dummy app $package"
    wait_for_prefix "$package/" 20 || fail "dummy app $package did not reach the foreground"
    sleep 1
}

prepare_solid_colors() {
    # Magenta home wallpaper, green Recents image, no scrim and no blur. The
    # image is square, so CENTER_CROP cannot hide a view that is too short.
    local apk image="$SHOT_DIR/solid.png" owner
    apk=$(bash "$ROOT_DIR/scripts/build-wallpaper-dummy.sh" 2>/dev/null | tail -n1) ||
        fail "could not build the wallpaper dummy app"
    adb_timeout 120 install -r "$apk" >/dev/null || fail "could not install $apk"
    adb_timeout 30 shell "am start -W -n org.upbox.dummy.wallpaper/.ColorActivity \
        --es color '#$WALLPAPER_COLOR'" >/dev/null || fail "could not set the wallpaper"
    sleep 3
    python3 "$CHROME_CHECK" solid "$image" "$IMAGE_COLOR" 1200x1200 >/dev/null
    owner=$(adb_timeout 20 shell "stat -c '%u:%g' '$PREFS_DEVICE'" | tr -d '\r')
    adb_timeout 30 push "$image" "$IMAGE_DEVICE" >/dev/null || fail "could not push the image"
    adb_timeout 20 shell "chown $owner '$IMAGE_DEVICE'; chmod 600 '$IMAGE_DEVICE'
        restorecon '$IMAGE_DEVICE'" >/dev/null 2>&1 || true
}

restore_wallpaper() {
    # Later screenshot comparisons expect the default wallpaper and its colours.
    adb_timeout 30 shell am start -W -n org.upbox.dummy.wallpaper/.ColorActivity \
        --es color default >/dev/null 2>&1 || warn "could not restore the default wallpaper"
    sleep 3
    adb_timeout 20 shell "rm -f '$IMAGE_DEVICE'" >/dev/null 2>&1 || true
    adb_timeout 60 uninstall org.upbox.dummy.wallpaper >/dev/null 2>&1 || true
}

open_overview_now() {
    # Swipe up in the current display orientation, with two retries.
    local app=$1 label=$2 width height attempt
    for attempt in 1 2 3; do
        read -r width height <<<"$(display_size)"
        adb_timeout 30 shell input swipe $((width / 2)) $((height - 20)) \
            $((width / 2)) $((height * 80 / 100)) 8000 >/dev/null ||
            fail "$label: input swipe failed"
        sleep 3
        if [[ $(ui_xml) == *':id/task_view_single"'* ]]; then
            return 0
        fi
        warn "$label: swipe $attempt did not open Overview"
        start_dummy "$app"
    done
    report_overview_failure "$label"
}

capture_state() {
    # Screenshot, UI hierarchy and window list of one state. A card that still fades in has
    # other colours, so wait until two screenshots in a row are the same.
    local try
    screencap "$1.png"
    for try in 1 2 3 4 5 6 7 8; do
        sleep 1
        mv "$1.png" "$1-before.png"
        screencap "$1.png"
        ! cmp -s "$1-before.png" "$1.png" || break
    done
    ((try == 1)) || say "$(basename "$1"): still after $try more screenshots"
    rm -f "$1-before.png"
    ui_xml >"$1.xml"
    adb_timeout 30 shell dumpsys window windows >"$1.win" 2>/dev/null || true
}

run_fullscreen_checks() {
    local rotation base extras info strip search bars count label
    CHECK_FAILURES=0
    say "==> full-screen background and bar placement in portrait and landscape"
    trap restore_wallpaper EXIT
    prepare_solid_colors

    RECENTS_IMAGE=true configure_launcher standard - false false
    for rotation in 0 1 3; do
        clear_app_tasks
        start_dummy p001
        set_rotation "$rotation"
        open_overview_now p001 "Background rotation $rotation"
        base="$SHOT_DIR/background-r$rotation"
        capture_state "$base"
        chrome_check "Background rotation $rotation: image reaches every screen edge" \
            edges "$base.png" "$IMAGE_COLOR"
        chrome_check "Background rotation $rotation: no home wallpaper in Recents" \
            absent "$base.png" "$WALLPAPER_COLOR"
        check_launcher_alive
        adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
        wait_for_home 15 || fail "Background rotation $rotation: Home did not open"
        screencap "$base-home.png"
        chrome_check "Background rotation $rotation: no image on Home" \
            absent "$base-home.png" "$IMAGE_COLOR"
    done

    for extras in none strip all; do
        info=- strip=false search=false bars=none count=0
        [[ $extras == strip ]] && strip=true bars=strip count=1
        [[ $extras == all ]] &&
            info=dashboard_mini strip=true search=true bars=search,info,strip count=2
        RECENTS_IMAGE=true configure_launcher standard "$info" "$search" "$strip"
        # Landscape first: the first Recents after a launcher start is rotated, and
        # nothing of it may remain in the portrait layout.
        for rotation in 1 3 0; do
            label="Bars $extras rotation $rotation"
            start_dummy p002
            set_rotation "$rotation"
            start_dummy p003
            start_dummy p001
            open_overview_now p001 "$label"
            base="$SHOT_DIR/bars-$extras-r$rotation"
            capture_state "$base"
            if [[ $rotation == 0 ]]; then
                chrome_check "$label: bars are clear of the cards" \
                    overlap "$base.xml" "$base.win" "$bars"
            else
                chrome_check "$label: bars are clear of the cards, search hidden" \
                    blobs "$base.png" "$base.win" "$IMAGE_COLOR" "$count" "${CARD_COLORS[@]}"
            fi
            chrome_check "$label: no home wallpaper in Recents" \
                absent "$base.png" "$WALLPAPER_COLOR"
            check_launcher_alive
        done
    done
    start_dummy p001
    set_rotation 0
    configure_launcher standard - false false
    restore_wallpaper
    trap - EXIT
    if ((CHECK_FAILURES > 0)); then
        fail "full-screen checks failed: $CHECK_FAILURES check(s)"
    fi
    pass "full-screen checks passed: background edges and bars in portrait, landscape and seascape"
}

# Sort checks: the open dummy apps from the latest to the oldest and the locked one.
SORT_RECENT=()
SORT_LOCKED=006

sort_forget() {
    local app rest=()
    for app in "${SORT_RECENT[@]}"; do
        [[ $app == "$1" ]] || rest+=("$app")
    done
    SORT_RECENT=("${rest[@]}")
}

sort_used() {
    sort_forget "$1"
    SORT_RECENT=("$1" "${SORT_RECENT[@]}")
}

sort_start() {
    start_dummy "p$1"
    sort_used "$1"
}

sort_apps() {
    # The open apps in the order named in the sort menu.
    case $1 in
    "Newest first") printf '%s\n' "${SORT_RECENT[@]}" ;;
    "Oldest first") printf '%s\n' "${SORT_RECENT[@]}" | tac ;;
    "A to Z") printf '%s\n' "${SORT_RECENT[@]}" | sort ;;
    "Z to A") printf '%s\n' "${SORT_RECENT[@]}" | sort -r ;;
    "Locked first")
        printf '%s\n' "${SORT_RECENT[@]}" | grep -x "$SORT_LOCKED" || true
        printf '%s\n' "${SORT_RECENT[@]}" | grep -vx "$SORT_LOCKED" || true
        ;;
    "Locked last")
        printf '%s\n' "${SORT_RECENT[@]}" | grep -vx "$SORT_LOCKED" || true
        printf '%s\n' "${SORT_RECENT[@]}" | grep -x "$SORT_LOCKED" || true
        ;;
    *) fail "unknown sort order: $1" ;;
    esac
}

sort_other_way() {
    # The same row of the sort menu in its other direction.
    case $1 in
    "Newest first") echo "Oldest first" ;;
    "Oldest first") echo "Newest first" ;;
    "A to Z") echo "Z to A" ;;
    "Z to A") echo "A to Z" ;;
    "Locked first") echo "Locked last" ;;
    "Locked last") echo "Locked first" ;;
    *) fail "unknown sort order: $1" ;;
    esac
}

dump_windows() {
    adb_timeout 40 shell "uiautomator dump --windows /sdcard/upbox-recents-ui.xml >/dev/null
        cat /sdcard/upbox-recents-ui.xml" >"$1" 2>/dev/null || true
}

find_node() {
    # find_node <find or find-last> <attribute> <regex>: middle of the match in any window.
    local point
    dump_windows "$SHOT_DIR/sort-find.xml"
    point=$(PYTHONDONTWRITEBYTECODE=1 python3 "$CHROME_CHECK" "$1" \
        "$SHOT_DIR/sort-find.xml" "$2" "$3") || fail "$point"
    printf '%s\n' "$point"
}

tap_node() {
    local point
    point=$(find_node "$@")
    # shellcheck disable=SC2086
    adb_timeout 20 shell input tap $point >/dev/null
}

sort_open() {
    # sort_open <label> [rest]: swipe up from the latest app until the sort chip is there,
    # slowly, or the way people do it, with a finger that rests before it lifts
    local width height attempt
    read -r width height <<<"$(display_size)"
    for attempt in 1 2 3; do
        if [[ ${2:-} == rest ]]; then
            sort_drag $((width / 2)) $((height - 20)) $((width / 2)) $((height * 70 / 100))
        else
            adb_timeout 30 shell input swipe $((width / 2)) $((height - 20)) \
                $((width / 2)) $((height * 80 / 100)) 8000 >/dev/null ||
                fail "$1: input swipe failed"
        fi
        # On the first visit after a restart of the launcher the bars take longer to appear.
        for _ in 1 2; do
            sleep 2
            dump_windows "$SHOT_DIR/sort-open.xml"
            if grep -q 'Change sort order' "$SHOT_DIR/sort-open.xml"; then
                return 0
            fi
        done
        warn "$1: swipe $attempt did not open Recents"
        start_dummy "p${SORT_RECENT[0]}"
    done
    report_overview_failure "$1"
}

sort_open_menu() {
    tap_node find content-desc 'Change sort order.*'
    sleep 1
    dump_windows "$SHOT_DIR/sort-menu.xml"
}

sort_current_row() {
    # The marked row of the open sort menu in the last dump, empty while it is closed.
    grep -oE 'text="(Newest first|Oldest first|A to Z|Z to A|Locked first|Locked last)"[^>]* selected="true"' \
        "$SHOT_DIR/sort-menu.xml" | sed 's/^text="\([^"]*\)".*/\1/' || true
}

sort_choose() {
    # sort_choose <order>: pick another row, which closes the menu, and reverse the current one
    # in the open menu, which has to stay open until Back.
    local order=$1 other current
    other=$(sort_other_way "$order")
    sort_open_menu
    current=$(sort_current_row)
    [[ -n $current ]] || fail "sort menu: no marked row"
    if [[ $current != "$order" && $current != "$other" ]]; then
        # Another row always starts in its first direction.
        if grep -q "text=\"$order\"" "$SHOT_DIR/sort-menu.xml"; then
            tap_node find text "$order"
        else
            tap_node find text "$other"
        fi
        sleep 2
        dump_windows "$SHOT_DIR/sort-menu.xml"
        [[ -z $(sort_current_row) ]] || fail "sort menu: still open after picking another row"
        grep -q "Current order: $order\"" "$SHOT_DIR/sort-menu.xml" && return 0
        sort_open_menu
        current=$(sort_current_row)
    fi
    if [[ $current == "$other" ]]; then
        tap_node find text "$other"
        sleep 2
        dump_windows "$SHOT_DIR/sort-menu.xml"
        sort_check_equal "sort menu stays open, marked row" "$(sort_current_row)" "$order"
    fi
    adb_timeout 20 shell input keyevent KEYCODE_BACK >/dev/null
    sleep 1
}

sort_check() {
    # sort_check <label> <view> <order> <app in the middle, - or covered> [search text]
    # The screenshot is SORT_SHOT afterwards.
    local label=$1 view=$2 order=$3 centre=$4 base apps
    base="$SHOT_DIR/sort-$(tr -cs 'a-zA-Z0-9\n' '-' <<<"$label")"
    mapfile -t apps < <(sort_apps "$order" | sed 's/^/Upbox Dummy /')
    [[ $centre == - || $centre == covered ]] || centre="Upbox Dummy $centre"
    SORT_SHOT="$base.png"
    screencap "$SORT_SHOT"
    dump_windows "$base.xml"
    chrome_check "$label" order "$base.xml" "$view" "$order" "$centre" "${5:--}" "${apps[@]}"
}

sort_check_equal() {
    # sort_check_equal <label> <found> <expected>
    if [[ $2 == "$3" ]]; then
        pass "$1: $2"
    else
        printf 'FAIL: %s: %s, expected %s\n' "$1" "$2" "$3" >&2
        CHECK_FAILURES=$((CHECK_FAILURES + 1))
    fi
}

sort_view() {
    # sort_view <layout>: how it draws its apps, for the order check
    case $1 in
    vertical_stack) echo stack ;;
    mini_grid) echo grid ;;
    *) echo cards ;;
    esac
}

sort_check_live() {
    # sort_check_live <label> <layout> <dump>: only the Standard row shows the running app
    # live, the other layouts work with still images. In the last screenshot of the stack
    # and the grid its window must not stick out beside the cards.
    local want=0
    [[ $2 == standard ]] && want=1
    sort_check_equal "$1, live cards" "$(grep -c task_thumbnail_live_tile "$3" || true)" "$want"
    [[ $(sort_view "$2") == cards ]] ||
        chrome_check "$1, beside the cards" same "$SORT_SHOT" 100,1700 190,1700
}

sort_boxes() {
    # sort_boxes <dump>: every app on screen with its place
    grep -o 'content-desc="Upbox Dummy[^"]*"[^>]*bounds="[^"]*"' "$1" |
        sed 's/content-desc="\([^"]*\)".*bounds="\([^"]*\)"/\1 \2/' | xargs
}

sort_toggle_grid() {
    tap_node find content-desc '(Miniature grid on|Switch to miniature grid).*'
    sleep 3
}

sort_turn() {
    # sort_turn <upright, left or right>: hold the phone that way for its acceleration sensor
    local gravity=0:9.81:0
    [[ $1 == left ]] && gravity=9.81:0:0
    [[ $1 == right ]] && gravity=-9.81:0:0
    timeout 20 "$ADB" -s "$SERIAL" emu sensor set acceleration "$gravity" >/dev/null ||
        fail "could not turn the emulator"
    sleep 5
}

sort_check_tasks() {
    # The system has exactly the expected apps left, latest first.
    local tasks
    tasks=$(adb_timeout 20 shell dumpsys activity recents 2>/dev/null | tr -d '\r' |
        sed -n 's/^ *\* Recent #.*:org\.upbox\.dummy\.p\([0-9]*\)}.*/\1/p' | xargs || true)
    sort_check_equal "$1, open apps" "$tasks" "${SORT_RECENT[*]}"
}

sort_scroll() {
    # One card further, slow enough for the emulator.
    adb_timeout 20 shell input swipe 300 1200 900 1200 600 >/dev/null
    sleep 2
}

sort_drag() {
    # sort_drag <x> <y> <to x> <to y>: rest before lifting the finger. A busy emulator
    # drops the end of an "input swipe", and the card springs back.
    local step events="input motionevent DOWN $1 $2"
    for step in 1 2 3 4 5 6 7 8; do
        events+="; input motionevent MOVE $(($1 + ($3 - $1) * step / 8)) $(($2 + ($4 - $2) * step / 8))"
    done
    adb_timeout 40 shell "$events; sleep 0.5; input motionevent UP $3 $4" >/dev/null
}

sort_swipe_aside() {
    # To the side with more room, clearly more than half of the list width.
    if (($1 > 500)); then
        sort_drag $(($1 + 100)) "$2" 10 "$2"
    else
        sort_drag "$1" "$2" 1070 "$2"
    fi
}

sort_swipe_away() {
    # sort_swipe_away <view> <app>: up in the row, to the side in the stack and the grid
    local point
    if [[ $1 == cards ]]; then
        sort_drag 540 1500 540 200
    else
        point=$(find_node find content-desc "Upbox Dummy $2.*")
        sort_swipe_aside "${point% *}" "${point#* }"
    fi
    sleep 3
}

sort_drag_list() {
    # sort_drag_list <order> <on or back>: the stack and the grid away from their start or back
    # to it. Oldest first starts at the end of the list, where the newest app is.
    local on=up
    [[ $1 == "Oldest first" ]] && on=down
    if [[ $2 == on && $on == up || $2 == back && $on == down ]]; then
        sort_drag 540 1700 540 400
    else
        sort_drag 540 500 540 1800
    fi
}

sort_reveal() {
    # The stack shows three cards at a time and does not follow the icon strip.
    local attempt
    for attempt in 1 2 3 4; do
        dump_windows "$SHOT_DIR/sort-find.xml"
        if (($(grep -o "content-desc=\"Upbox Dummy $PICKED" "$SHOT_DIR/sort-find.xml" |
            wc -l) > 1)); then
            return 0
        fi
        if [[ $2 == "Oldest first" ]]; then
            sort_drag 540 700 540 1400
        else
            sort_drag 540 1700 540 1000
        fi
        sleep 2
    done
    fail "$1: no card of $PICKED"
}

sort_pick() {
    # The second app of the order <name> that is neither running nor locked. The
    # cards scroll to it through its icon.
    PICKED=$(sort_apps "$2" | grep -vx -e "$SORT_LOCKED" -e "${SORT_RECENT[0]}" | sed -n 2p)
    if [[ $3 != cards ]]; then
        sort_reveal "$1" "$2"
        return 0
    fi
    tap_node find-last content-desc "Upbox Dummy $PICKED"
    sleep 2
    sort_check "$1, scrolled to $PICKED" "$3" "$2" "$PICKED"
}

sort_prepare() {
    # Six open apps in layout $1, one of them locked.
    forget_locks
    local app
    RECENTS_LOCK=true configure_launcher "$1" - true true
    clear_app_tasks
    SORT_RECENT=()
    sort_start "$SORT_LOCKED"
    sort_open "$1"
    if ! grep -q "Dummy $SORT_LOCKED, locked" "$SHOT_DIR/sort-open.xml"; then
        tap_node find text Lock
    fi
    for app in 004 002 001 005 003; do
        sort_start "$app"
    done
}

sort_tap() {
    # sort_tap <label> <order> <view>: open an app through its card
    sort_pick "$1, tap" "$2" "$3"
    tap_node find content-desc "Upbox Dummy $PICKED"
    wait_for_prefix "org.upbox.dummy.p$PICKED/" 15 || true
    sort_check_equal "$1, tap on $PICKED opens" "$(top_component || true)" \
        "org.upbox.dummy.p$PICKED/org.upbox.dummy.DummyActivity"
    sort_used "$PICKED"
    sleep 1
    sort_check_tasks "$1, after the tap"
}

sort_check_left() {
    # sort_check_left <label>: Recents is closed and its bar is gone
    sleep 2
    dump_windows "$SHOT_DIR/sort-left.xml"
    sort_check_equal "$1 left, sort chips" \
        "$(grep -c 'Change sort order' "$SHOT_DIR/sort-left.xml" || true)" 0
}

run_sort_search() {
    # run_sort_search <layout> <view>: the horizontal layouts show results as the grid
    local label="$1, search" view=$2 results=$2
    [[ $view == cards ]] && results=grid
    sort_open "$label"
    sort_choose "A to Z"
    tap_node find class android.widget.EditText
    sleep 2
    adb_timeout 20 shell input text 00 >/dev/null
    sleep 2
    sort_check "$label, all found" "$results" "A to Z" covered 00
    sort_drag 540 1400 540 200
    sleep 2
    sort_check_tasks "$label, results dragged up"
    adb_timeout 20 shell input text 3 >/dev/null
    sleep 2
    sort_check "$label, one found" "$results" "A to Z" covered 003
    adb_timeout 20 shell input keyevent KEYCODE_DEL KEYCODE_DEL KEYCODE_DEL >/dev/null
    sleep 2
    sort_check "$label, cleared" "$view" "A to Z" covered
    # The first Back closes the keyboard, the second one Recents.
    adb_timeout 20 shell input keyevent KEYCODE_BACK >/dev/null
    sleep 2
    sort_check "$label, keyboard closed" "$view" "A to Z" "${SORT_RECENT[0]}"
    dump_windows "$SHOT_DIR/sort-find.xml"
    sort_check_live "$label, keyboard closed" "$1" "$SHOT_DIR/sort-find.xml"
    adb_timeout 20 shell input keyevent KEYCODE_BACK >/dev/null
    sort_check_left "$label"
}

run_sort_return() {
    # run_sort_return <layout> <view>: the Grid chip used twice and the phone turned to both
    # sides and back leave every card in its order, place and size
    local label way boxes mode=$1 view=$2
    adb_timeout 20 shell "settings put system accelerometer_rotation 1
        cmd window user-rotation free" >/dev/null
    trap 'sort_turn upright; set_rotation 0' EXIT
    sort_turn upright
    sort_open "$mode, Grid chip"
    sort_choose "A to Z"
    dump_windows "$SHOT_DIR/sort-find.xml"
    boxes=$(sort_boxes "$SHOT_DIR/sort-find.xml")
    for way in chip left right; do
        label="$mode, turned $way and back"
        if [[ $way == chip ]]; then
            label="$mode, Grid chip used twice"
            sort_toggle_grid
            screencap "$SHOT_DIR/sort-$mode-chip.png"
            sort_toggle_grid
        else
            sort_turn "$way"
            screencap "$SHOT_DIR/sort-$mode-turned-$way.png"
            sort_turn upright
        fi
        sort_check "$label" "$view" "A to Z" "${SORT_RECENT[0]}"
        dump_windows "$SHOT_DIR/sort-find.xml"
        sort_check_equal "$label, cards" "$(sort_boxes "$SHOT_DIR/sort-find.xml")" "$boxes"
        # Turning the phone stops the running app, so only the Grid chip returns to a live card.
        [[ $way != chip ]] || sort_check_live "$label" "$mode" "$SHOT_DIR/sort-find.xml"
    done
    trap - EXIT
    set_rotation 0
    adb_timeout 20 shell input keyevent KEYCODE_BACK >/dev/null
    sort_check_left "$mode, turned"
}

run_sort_layout() {
    # Every order of one layout: what is shown, which app opens and which one closes.
    local mode=$1 view order label point
    view=$(sort_view "$mode")
    sort_prepare "$mode"
    for order in "Newest first" "A to Z" "Locked first"; do
        label="$mode, $order"
        sort_open "$label"
        sort_check "$label, just opened" "$view" "Newest first" "${SORT_RECENT[0]}"
        if [[ $order == "Newest first" && $view != cards ]]; then
            # The stock cards hidden below the list must not take these drags.
            sort_drag 540 1700 540 400
            sleep 2
            sort_check_tasks "$label, list dragged up"
            sort_drag 540 500 540 1800
            sleep 2
            sort_check "$label, list dragged down" "$view" "$order" "${SORT_RECENT[0]}"
        fi
        sort_choose "$order"
        sort_check "$label, chosen" "$view" "$order" "${SORT_RECENT[0]}"
        sort_tap "$label" "$order" "$view"

        sort_open "$label"
        # A touched card must not keep the cards from being sorted.
        [[ $order == "Newest first" ]] && sort_choose "A to Z"
        [[ $view == cards ]] && sort_scroll
        sort_choose "$order"
        sort_check "$label, chosen after scrolling" "$view" "$order" "${SORT_RECENT[0]}"
        if [[ $order == "Locked first" ]]; then
            # The locked app stays open and keeps its card.
            if [[ $view == cards ]]; then
                tap_node find-last content-desc "Upbox Dummy $SORT_LOCKED.*"
                sleep 2
            fi
            sort_swipe_away "$view" "$SORT_LOCKED"
            sort_check_tasks "$label, locked $SORT_LOCKED swiped"
            sort_check "$label, locked $SORT_LOCKED still there" "$view" "$order" -
        fi
        sort_pick "$label, swipe" "$order" "$view"
        sort_swipe_away "$view" "$PICKED"
        # Back to the first card, which the next check expects at the top.
        [[ $view == cards ]] || sort_drag 540 500 540 1800
        sleep 1
        sort_forget "$PICKED"
        sort_check_tasks "$label, $PICKED swiped away"
        sort_check "$label, without $PICKED" "$view" "$order" -
        sort_start "$PICKED"
    done
    for order in "Oldest first" "Z to A" "Locked last"; do
        label="$mode, $order"
        sort_open "$label"
        sort_choose "$order"
        sort_check "$label, chosen" "$view" "$order" "${SORT_RECENT[0]}"
        if [[ $view != cards ]]; then
            sort_drag_list "$order" on
            sleep 2
            sort_drag_list "$order" back
            sleep 2
            sort_check "$label, scrolled there and back" "$view" "$order" "${SORT_RECENT[0]}"
        fi
        # Both directions in one visit, the second time from a menu that shows this one.
        sort_choose "$(sort_other_way "$order")"
        sort_check "$label, reversed" "$view" "$(sort_other_way "$order")" "${SORT_RECENT[0]}"
        sort_choose "$order"
        sort_check "$label, reversed again" "$view" "$order" "${SORT_RECENT[0]}"
        sort_tap "$label" "$order" "$view"
    done
    run_sort_search "$mode" "$view"
    run_sort_return "$mode" "$view"

    # The default order is there as soon as Recents opens, also for a card that was tapped.
    label="$mode, A to Z by default"
    RECENTS_SORT=alpha_asc configure_launcher "$mode" - true true
    sort_start "${SORT_RECENT[2]}"
    sort_open "$label"
    sort_check "$label" "$view" "A to Z" "${SORT_RECENT[0]}"
    sort_tap "$label" "A to Z" "$view"
    sort_open "$label" rest
    sort_check "$label, next visit" "$view" "A to Z" "${SORT_RECENT[0]}"

    # The Recents key has no finger that could still move the row, which has a new card.
    label="$mode, Recents key"
    sort_pick "$label" "A to Z" "$view"
    sort_swipe_away "$view" "$PICKED"
    sort_forget "$PICKED"
    sort_start "$PICKED"
    adb_timeout 20 shell input keyevent KEYCODE_APP_SWITCH >/dev/null
    sleep 4
    sort_check "$label after a new app" "$view" "A to Z" "$PICKED"
    check_launcher_alive

    # Oldest first opens at the newest app, from an app and from Home.
    label="$mode, Oldest first by default"
    RECENTS_SORT=oldest_first configure_launcher "$mode" - true true
    sort_start "${SORT_RECENT[2]}"
    sort_open "$label"
    sort_check "$label" "$view" "Oldest first" "${SORT_RECENT[0]}"
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    sort_check_left "$label"
    adb_timeout 20 shell input keyevent KEYCODE_APP_SWITCH >/dev/null
    sleep 4
    sort_check "$label, from Home" "$view" "Oldest first" "${SORT_RECENT[0]}"
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    sort_check_left "$label, from Home"
    check_launcher_alive
}

run_sort_visits() {
    # run_sort_visits <layout>: ten visits in a row, each one starts with the default order.
    # The finger rests in every second swipe.
    local mode=$1 view visit order label
    local orders=("Z to A" "Locked last" "Oldest first") swipes=(slow rest)
    view=$(sort_view "$mode")
    sort_prepare "$mode"
    for visit in $(seq 1 10); do
        label="$mode, visit $visit"
        sort_start "${SORT_RECENT[2]}"
        sort_open "$label" "${swipes[visit % 2]}"
        sort_check "$label opened" "$view" "Newest first" "${SORT_RECENT[0]}"
        sort_check_live "$label" "$mode" "$SHOT_DIR/sort-open.xml"
        order=${orders[visit % 3]}
        sort_choose "$order"
        sort_check "$label $order" "$view" "$order" "${SORT_RECENT[0]}"
        # Home, Back and the running app follow each of the orders once.
        case $(((visit + visit / 3) % 3)) in
        0) adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null ;;
        1) adb_timeout 20 shell input keyevent KEYCODE_BACK >/dev/null ;;
        2) tap_node find content-desc "Upbox Dummy ${SORT_RECENT[0]}" ;;
        esac
        sort_check_left "$label"
        check_launcher_alive
    done
}

run_sort_checks() {
    local mode layouts
    layouts=${SORT_LAYOUTS:-standard carousel card_fan compact_stack vertical_stack mini_grid}
    say "==> sort order: the layout stays, the right app opens and closes"
    CHECK_FAILURES=0
    for mode in $layouts; do
        run_sort_layout "$mode"
        run_sort_visits "$mode"
    done
    configure_launcher standard - false false
    if ((CHECK_FAILURES > 0)); then
        fail "sort checks failed: $CHECK_FAILURES check(s)"
    fi
    pass "sort checks passed: 6 orders, 2 default orders and 10 visits each in $layouts"
}

LOCKS_DEVICE="/data/data/$PACKAGE/shared_prefs/tasklockstate.xml"

forget_locks() {
    # Locks outlive a restart, so every check starts without those of the one before.
    adb_timeout 20 shell "am force-stop $PACKAGE; rm -f '$LOCKS_DEVICE' '$LOCKS_DEVICE.bak'" \
        >/dev/null 2>&1 || true
}

restart_launcher() {
    adb_timeout 20 shell "am force-stop $PACKAGE" >/dev/null 2>&1 || true
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    wait_for_home 25 || fail "$1: Home did not open"
    wait_for_touch_service
    sleep 3
}

reboot_device() {
    # Reboot, then wait until Home is there and the shell has root again.
    local deadline=$((SECONDS + 420)) before now=
    before=$(adb_timeout 20 shell cat /proc/sys/kernel/random/boot_id | tr -d '\r')
    adb_timeout 30 reboot >/dev/null 2>&1 || fail "$1: could not reboot"
    while ((SECONDS < deadline)); do
        sleep 3
        now=$(adb_timeout 10 shell cat /proc/sys/kernel/random/boot_id 2>/dev/null | tr -d '\r' || true)
        [[ -n $now && $now != "$before" ]] && is_booted && break
    done
    is_booted || fail "$1: the emulator did not boot again"
    adb_timeout 20 root >/dev/null 2>&1 || true
    adb_timeout 60 wait-for-device
    sleep 60
    adb_timeout 20 shell "input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard; input keyevent KEYCODE_HOME" \
        >/dev/null 2>&1 || true
    wait_for_home 90 || fail "$1: Home did not open after the reboot"
    sleep 3
}

split_visible() {
    # The dummy apps that are on the screen right now.
    adb_timeout 20 shell dumpsys activity activities 2>/dev/null | tr -d '\r' |
        sed -n 's/.*Task{.*:org\.upbox\.dummy\.p\([0-9]*\) .*visible=true.*/\1/p' | sort -u | xargs
}

run_split_checks() {
    # Two apps in split screen. SystemUI sends their places as a SplitBounds by name.
    local width height visit label
    CHECK_FAILURES=0
    say "==> split screen: five swipes up from a pair"
    configure_launcher standard - false false
    clear_app_tasks
    start_dummy p003
    start_dummy p002
    start_dummy p001
    open_overview_now p001 "Split screen"
    tap_node find-last resource-id '.*:id/icon'
    sleep 2
    tap_node find text 'Split.*'
    sleep 3
    read -r width height <<<"$(display_size)"
    screencap "$SHOT_DIR/split-select.png"
    adb_timeout 20 shell input tap $((width / 2)) $((height / 2)) >/dev/null
    sleep 5
    screencap "$SHOT_DIR/split-pair.png"
    sort_check_equal "Split screen, apps on screen" "$(split_visible)" "001 002"
    for visit in 1 2 3 4 5; do
        label="Split screen, visit $visit"
        adb_timeout 30 shell input swipe $((width / 2)) $((height - 20)) \
            $((width / 2)) $((height * 80 / 100)) 8000 >/dev/null || fail "$label: input swipe failed"
        sleep 4
        screencap "$SHOT_DIR/split-visit-$visit.png"
        check_launcher_alive
        dump_windows "$SHOT_DIR/split-visit-$visit.xml"
        sort_check_equal "$label, pairs in Recents" \
            "$(grep -o 'id/task_view_grouped"' "$SHOT_DIR/split-visit-$visit.xml" | wc -l)" 1
        adb_timeout 20 shell input tap $((width / 2)) $((height / 3)) >/dev/null
        sleep 4
        check_launcher_alive
        sort_check_equal "$label, tap opens" "$(split_visible)" "001 002"
    done
    screencap "$SHOT_DIR/split-reopened.png"
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    clear_app_tasks
    ((CHECK_FAILURES == 0)) || fail "split screen checks failed: $CHECK_FAILURES check(s)"
    pass "split screen checks passed: five swipes up, one card, opens as a pair"
}

lock_check() {
    # lock_check <label> <locked or unlocked>: what Recents says about SORT_LOCKED
    local state=unlocked
    sort_start 003
    sort_open "$1"
    # After a boot the bar is there long before the cards.
    for _ in 1 2 3 4 5 6 7 8; do
        ! grep -q "Dummy $SORT_LOCKED" "$SHOT_DIR/sort-open.xml" || break
        sleep 2
        dump_windows "$SHOT_DIR/sort-open.xml"
    done
    grep -q "Dummy $SORT_LOCKED" "$SHOT_DIR/sort-open.xml" || fail "$1: no card of $SORT_LOCKED"
    screencap "$SHOT_DIR/lock-$(tr -cs 'a-zA-Z0-9\n' '-' <<<"$1").png"
    ! grep -q "Dummy $SORT_LOCKED, locked" "$SHOT_DIR/sort-open.xml" || state=locked
    sort_check_equal "$1" "$state" "$2"
}

lock_tap() {
    # lock_tap <Lock or Unlock>: the button acts on the card of SORT_LOCKED
    sort_start "$SORT_LOCKED"
    sort_open "$1"
    tap_node find text "$1"
    sleep 2
}

run_lock_checks() {
    # A lock and its removal outlive the end of the launcher and a reboot.
    CHECK_FAILURES=0
    say "==> app locks: kept after a restart of the launcher and of the phone"
    forget_locks
    RECENTS_LOCK=true configure_launcher standard - true true
    clear_app_tasks
    SORT_RECENT=()
    lock_tap Lock
    lock_check "Lock before the restart" locked
    restart_launcher "Lock"
    lock_check "Lock after a restart of the launcher" locked
    reboot_device "Lock"
    sort_start "$SORT_LOCKED"
    lock_check "Lock after a reboot" locked
    if ((CHECK_FAILURES == 0)); then
        lock_tap Unlock
        lock_check "Unlock before the restart" unlocked
        restart_launcher "Unlock"
        lock_check "Unlock after a restart of the launcher" unlocked
        reboot_device "Unlock"
        sort_start "$SORT_LOCKED"
        lock_check "Unlock after a reboot" unlocked
    fi
    check_launcher_alive
    forget_locks
    configure_launcher standard - false false
    clear_app_tasks
    ((CHECK_FAILURES == 0)) || fail "lock checks failed: $CHECK_FAILURES check(s)"
    pass "lock checks passed: lock and unlock outlive a restart and a reboot"
}

others_close() {
    # others_close <label> <kept app>: long press on Clear all
    local point app rest=()
    point=$(find_node find resource-id '.*:id/action_clear_all')
    screencap "$SHOT_DIR/others-$1-before.png"
    # shellcheck disable=SC2086
    adb_timeout 20 shell input swipe $point $point 1200 >/dev/null
    sleep 1
    screencap "$SHOT_DIR/others-$1-toast.png"
    sleep 3
    screencap "$SHOT_DIR/others-$1-after.png"
    for app in "${SORT_RECENT[@]}"; do
        [[ $app != "$2" && $app != "$SORT_LOCKED" ]] || rest+=("$app")
    done
    SORT_RECENT=("${rest[@]}")
    sort_check_tasks "Close others, $1, keeps $2"
}

run_others_checks() {
    # A long press on Clear all keeps the card of the buttons and the locked app.
    local mode view app keep
    CHECK_FAILURES=0
    say "==> close others: the right app stays in every layout"
    for mode in ${SORT_LAYOUTS:-standard carousel card_fan compact_stack vertical_stack mini_grid}; do
        view=$(sort_view "$mode")
        forget_locks
        RECENTS_LOCK=true RECENTS_CLEAR=true configure_launcher "$mode" - true true
        clear_app_tasks
        SORT_RECENT=()
        lock_tap Lock
        for app in 004 002 001 005 003; do
            sort_start "$app"
        done
        sort_open "$mode"
        others_close "$mode-opened" 003
        for app in 004 002 001 005; do
            sort_start "$app"
        done
        sort_open "$mode"
        keep=${SORT_RECENT[0]}
        if [[ $view == cards ]]; then
            sort_scroll
            sort_choose "A to Z"
            sort_pick "$mode, close others" "A to Z" "$view"
            keep=$PICKED
        else
            # The list scrolls on its own, the buttons stay with the running app.
            sort_choose "A to Z"
            sort_drag 540 1700 540 1000
            sleep 2
        fi
        others_close "$mode-scrolled" "$keep"
        check_launcher_alive
    done
    forget_locks
    configure_launcher standard - false false
    clear_app_tasks
    ((CHECK_FAILURES == 0)) || fail "close others checks failed: $CHECK_FAILURES check(s)"
    pass "close others checks passed: opened and scrolled in ${SORT_LAYOUTS:-all six layouts}"
}

reset_display_size() {
    adb_timeout 20 shell "wm size reset; wm density reset" >/dev/null 2>&1 ||
        warn "could not reset the display size"
    sleep 8
}

run_tablet_checks() {
    # The display changes to tablet size and back while the launcher runs.
    say "==> tablet size: change at runtime, Home, an app and Recents"
    configure_launcher standard - false false
    start_dummy p001
    trap reset_display_size EXIT
    adb_timeout 20 shell "wm size 1600x2560; wm density 240" >/dev/null
    sleep 12
    check_launcher_alive
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    sleep 5
    screencap "$SHOT_DIR/tablet-home.png"
    check_launcher_alive
    start_dummy p002
    adb_timeout 20 shell input keyevent KEYCODE_APP_SWITCH >/dev/null
    sleep 5
    screencap "$SHOT_DIR/tablet-recents.png"
    check_launcher_alive
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    trap - EXIT
    reset_display_size
    adb_timeout 20 shell input keyevent KEYCODE_HOME >/dev/null
    wait_for_home 25 || fail "Tablet size: Home did not open after the reset"
    screencap "$SHOT_DIR/tablet-phone-again.png"
    check_launcher_alive
    clear_app_tasks
    pass "tablet size checks passed: no crash on the way there and back"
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
    adb_timeout 20 shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    adb_timeout 20 shell wm dismiss-keyguard >/dev/null 2>&1 || true
    adb_timeout 20 shell svc power stayon true >/dev/null 2>&1 || true
    configure_launcher standard - false false
    adb_timeout 20 logcat -b crash -c >/dev/null 2>&1 || true

    local width height x start_y overview_end_y home_end_y i tag image
    read -r width height <<<"$(screen_size)"
    x=$((width / 2))
    start_y=$((height - 20))
    overview_end_y=$((height * 80 / 100))
    home_end_y=$((height / 4))
    if [[ ${1:-} == alignment ]]; then
        run_alignment_matrix "$x" "$start_y" "$overview_end_y" "$home_end_y"
        return 0
    fi
    if [[ ${1:-} == fullscreen ]]; then
        run_fullscreen_checks
        return 0
    fi
    case ${1:-} in
    sort | split | tablet) "run_$1_checks" ;;
    locks) run_lock_checks ;;
    others) run_others_checks ;;
    esac
    [[ -z ${1:-} || $1 == matrix ]] || return 0

    # `matrix` runs the parts below up to the configuration matrix.
    say "==> smoke test: 10 Overview swipes, then 5 Home/Overview cycles"
    for i in $(seq 1 10); do
        tag=$(printf '%02d' "$i")
        launch_settings
        check_launcher_alive
        if ! swipe_to_overview "$x" "$start_y" "$overview_end_y" "Overview swipe $i/10"; then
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
        if ! wait_for_home 15; then
            fail "Home swipe $i/5 did not reach Home (top activity: $(top_component || true))"
        fi
        image="$SHOT_DIR/home-$tag.png"
        screencap "$image"
        check_launcher_alive

        launch_settings
        if ! swipe_to_overview "$x" "$start_y" "$overview_end_y" "Reopen $i/5"; then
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

    say "==> configuration matrix: info bar styles, search, icon strip and layout styles"
    configure_launcher standard minimal false false
    run_scenario info-minimal "Info bar minimal" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard icons_pill false false
    run_scenario info-icons "Info bar icons pill" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard bar_meter false false
    run_scenario info-bar "Info bar meter" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard dashboard_mini false false
    run_scenario info-dashboard "Info bar mini dashboard" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard - true false
    run_scenario search "Search and sort bar" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard - false true
    run_scenario strip "Icon strip" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    configure_launcher standard dashboard_mini true true
    run_scenario all-chrome "All chrome combined" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    for layout in carousel card_fan compact_stack vertical_stack mini_grid; do
        configure_launcher "$layout" dashboard_mini true true
        run_scenario "layout-$layout" "Layout $layout with all chrome" \
            "$x" "$start_y" "$overview_end_y" "$home_end_y"
    done
    configure_launcher standard - false false
    run_scenario back-to-standard "Back to Standard layout" "$x" "$start_y" "$overview_end_y" "$home_end_y"
    pass "configuration matrix passed: info styles, search, strip, all layout styles and Standard reset"
    [[ -z ${1:-} ]] || return 0
    run_alignment_matrix "$x" "$start_y" "$overview_end_y" "$home_end_y"
    run_fullscreen_checks
    run_split_checks
    run_others_checks
    run_tablet_checks
    run_lock_checks
}

case "${1:-}" in
smoke | "") cmd_smoke ;;
alignment) cmd_smoke alignment ;;
fullscreen) cmd_smoke fullscreen ;;
matrix | sort | split | locks | others | tablet) cmd_smoke "$1" ;;
help | -h | --help)
    cat <<'EOF'
usage: scripts/emu-recents-smoke.sh [matrix|alignment|fullscreen|split|others|tablet|locks|sort]

Runs the gesture-navigation smoke test on the running upbox-recents AVD
after scripts/emu-recents.sh setup. It opens Settings, swipes up to
Overview ten times and checks the running-app card for flat single-colour
tiles and launcher crashes, then swipes to Home five times and asserts
Overview reopens on the running-task page. It then repeats a real swipe
cycle for each info bar style, the search bar, the icon strip, every
layout style with all chrome enabled, and returns to Standard. Pass `matrix`
to run only these parts.
The alignment matrix launches two dummy apps, swipes to Overview and
compares the running app's live tile with the visible neighbour task card
for no extras, every info bar style, search, strip and all chrome combined
(top edge, height and, when visible, width within 2 px). Pass `alignment`
to run only that matrix.
The full-screen checks set a solid magenta home wallpaper and a solid green
Recents image. In portrait, landscape and seascape the first and last five
pixel rows and columns must show the image and Home must not show it. With no
extras, the icon strip and all extras the bars must stay on screen and clear
of the cards, and the search bar must be hidden while the content is rotated.
Pass `fullscreen` to run only these checks. They reset the home wallpaper of
the AVD to the default at the end. Screenshots go to out/emu-recents/.
The dummy apps org.upbox.dummy.p001, p002 and p003 must be installed.
Four more checks belong to the full run and can be run alone: `split` puts two
apps in split screen, swipes up from them five times and expects one card that
opens both again. `others` presses Clear all for long in every layout, freshly
opened and after scrolling and sorting: only the app of the action buttons and
the locked one may stay. `tablet` changes the display to tablet size and back.
`locks` locks and unlocks an app and expects the same state after a restart of
the launcher and after a reboot of the emulator.
Pass `sort` to run only the sort order checks, which are not part of the full
run because they take up to two hours. With six open apps, one of them locked,
every layout is opened in every order of the sort menu: the layout stays, cards
and icon strip follow the order, a tap opens and a swipe closes the right app,
and the locked app stays. Using the Grid chip twice and turning the phone to both
sides must leave the cards as they were. Ten more visits in a row must start with
the default order, half of them after a swipe that rests before the finger lifts.
In Standard the running app must be live, also after a cleared search. In the
stack and the grid nothing of its window may be left beside the cards.
SORT_LAYOUTS="standard carousel" limits the layouts, also for `others`. The dummy apps p001 to p006
must be installed.
EOF
    ;;
*)
    fail "unknown argument: $1"
    ;;
esac
