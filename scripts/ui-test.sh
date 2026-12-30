#!/usr/bin/env bash
# Run Maestro UI flows on the upbox-test or upbox-recents emulator.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
MAESTRO_OUT="$OUT_DIR/maestro"
MAESTRO_BIN=${MAESTRO_BIN:-"$HOME/.maestro/bin/maestro"}
PACKAGE=app.lawnchair.upbox
MODULE_ZIP="$OUT_DIR/upbox-recents-ksu-module.zip"

STOCK_FLOWS=(
    home_scroll
    drawer_open_scroll_search
    folder_open_close
    settings_en_de
    badge_settings
    drawer_tabs
)
RECENTS_FLOWS=(
    recents_swipe_up
    recents_home_return
    recents_layouts
    recents_icon_strip
    recents_search_ime
    recents_sort_menu
)

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
usage: scripts/ui-test.sh [--recents] [flow]

Runs the Maestro UI flows in maestro/ against an emulator.
  (no options)   boot upbox-test, install the newest matching out/upbox-*.apk,
                 and run the stock flows: home_scroll, drawer_open_scroll_search,
                 folder_open_close, settings_en_de, badge_settings, drawer_tabs
  --recents      boot upbox-recents through scripts/emu-recents.sh (system
                 priv-app copy, never /data/app) and run the Recents flows:
                 recents_swipe_up, recents_home_return, recents_layouts,
                 recents_icon_strip, recents_search_ime, recents_sort_menu
  flow           run only that flow (without .yaml); Recents flows require
                 --recents and stock flows are only run without --recents

Screenshots and JUnit XML are written to out/maestro/. The emulator is stopped
at the end, also when a flow fails. The script is intentionally not part of
scripts/test.sh because it takes several minutes.

Environment:
  UPBOX_OUT_DIR        output directory (default: <repo>/out)
  UPBOX_AVD_PORT       stock emulator port (default: 5554)
  UPBOX_RECENTS_PORT   Recents emulator port (default: 5558)
  UPBOX_RECENTS_AVD    Recents emulator (default: upbox-recents)
  MAESTRO_BIN          Maestro CLI binary (default: ~/.maestro/bin/maestro)
  UPBOX_UI_SETTLE_SECONDS  wait after launcher focus before flows (default: 15)

Maestro analytics is disabled with MAESTRO_CLI_NO_ANALYTICS=1.
EOF
}

recents=0
flow_arg=
while (( $# > 0 )); do
    case $1 in
        --recents)
            recents=1
            shift
            ;;
        -h | --help)
            usage
            exit 0
            ;;
        -*)
            fail "unknown option: $1"
            ;;
        *)
            [[ -z $flow_arg ]] || fail "only one flow can be selected"
            flow_arg=${1%.yaml}
            flow_arg=${flow_arg##*/}
            shift
            ;;
    esac
done

[[ -x $MAESTRO_BIN ]] || fail "Maestro CLI not found at $MAESTRO_BIN (install it into ~/.maestro)"
[[ -f $ROOT_DIR/upstream.lock ]] || fail "missing upstream.lock"

export PATH="$HOME/.maestro/bin:$PATH"
export MAESTRO_CLI_NO_ANALYTICS=1
export MAESTRO_CLI_ANALYSIS_NOTIFICATION_DISABLED=true
MAESTRO_VERSION=$("$MAESTRO_BIN" --version 2>/dev/null | tail -n1 | tr -d '\r') || true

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

SDK_DIR=$(sdk_root)
ADB="$SDK_DIR/platform-tools/adb"
[[ -x $ADB ]] || fail "adb missing: $ADB"
export ANDROID_SDK_ROOT=$SDK_DIR
export ANDROID_HOME=$SDK_DIR

if (( recents )); then
    AVD_NAME=${UPBOX_RECENTS_AVD:-upbox-recents}
    AVD_PORT=${UPBOX_RECENTS_PORT:-5558}
    ALL_FLOWS=("${RECENTS_FLOWS[@]}")
else
    AVD_NAME=upbox-test
    AVD_PORT=${UPBOX_AVD_PORT:-5554}
    ALL_FLOWS=("${STOCK_FLOWS[@]}")
fi
SERIAL="emulator-$AVD_PORT"

if [[ -n $flow_arg ]]; then
    if (( recents )); then
        [[ $flow_arg == recents_* ]] || fail "flow '$flow_arg' is not a Recents flow"
    else
        [[ $flow_arg != recents_* ]] || fail "flow '$flow_arg' requires --recents"
    fi
    found=0
    for candidate in "${ALL_FLOWS[@]}"; do
        if [[ $candidate == "$flow_arg" ]]; then
            found=1
        fi
    done
    (( found )) || fail "unknown flow '$flow_arg' (available: ${ALL_FLOWS[*]})"
    FLOWS=("$flow_arg")
else
    FLOWS=("${ALL_FLOWS[@]}")
fi
for flow in "${FLOWS[@]}"; do
    [[ -f "$ROOT_DIR/maestro/$flow.yaml" ]] || fail "missing flow file: maestro/$flow.yaml"
done

DEVICE_PREPARED=0
cleanup() {
    local rc=$?
    trap - EXIT
    if (( DEVICE_PREPARED )); then
        UPBOX_AVD=$AVD_NAME UPBOX_AVD_PORT=$AVD_PORT \
            bash "$ROOT_DIR/scripts/emu.sh" stop >/dev/null 2>&1 ||
            warn "could not stop $AVD_NAME"
    fi
    exit "$rc"
}
trap cleanup EXIT

select_apk() {
    local lock_short preferred newest
    lock_short=$(tr -d '[:space:]' < "$ROOT_DIR/upstream.lock" | cut -c1-7)
    preferred="$OUT_DIR/upbox-$lock_short.apk"
    if [[ -f $preferred ]]; then
        printf '%s\n' "$preferred"
        return 0
    fi
    newest=$(find "$OUT_DIR" -maxdepth 1 -type f -name 'upbox-*.apk' \
        -printf '%T@ %p\n' 2>/dev/null | sort -rn | head -n1 | cut -d' ' -f2- || true)
    [[ -n $newest && -f $newest ]] ||
        fail "no Wobblechair APK in $OUT_DIR; run scripts/build.sh first"
    printf '%s\n' "$newest"
}

ensure_recents_module() {
    local apk=$1 apk_sha embedded_sha
    apk_sha=$(sha256sum "$apk" | cut -d' ' -f1)
    embedded_sha=
    if [[ -f $MODULE_ZIP ]]; then
        embedded_sha=$(unzip -p "$MODULE_ZIP" \
            system/system_ext/priv-app/Wobblechair/Wobblechair.apk \
            2>/dev/null | sha256sum | cut -d' ' -f1 || true)
    fi
    if [[ $embedded_sha != "$apk_sha" ]]; then
        say "==> building Recents module zip from $(basename "$apk")"
        bash "$ROOT_DIR/tools/kernelsu/upbox_recents/build-module.sh" "$apk" ||
            fail "building the Recents module zip failed"
    fi
}

prepare_device() {
    local apk paths
    apk=$(select_apk)
    say "==> APK: $apk"
    if (( recents )); then
        ensure_recents_module "$apk"
        say "==> preparing $AVD_NAME (system copy via scripts/emu-recents.sh)"
        bash "$ROOT_DIR/scripts/emu-recents.sh" setup ||
            fail "scripts/emu-recents.sh setup failed"
        paths=$("$ADB" -s "$SERIAL" shell pm path "$PACKAGE" 2>/dev/null |
            tr -d '\r' || true)
        if [[ $paths != *"/system_ext/priv-app/Wobblechair/"* ||
            $paths == *"/data/app/"* ]]; then
            fail "$PACKAGE is not the system copy (pm path: ${paths:-empty})"
        fi
        local recents_component pkg_dump code_path
        recents_component=$("$ADB" -s "$SERIAL" shell cmd overlay lookup android \
            android:string/config_recentsComponentName 2>/dev/null |
            tr -d '\r' | head -n1 || true)
        [[ $recents_component == "$PACKAGE/com.android.quickstep.RecentsActivity" ]] ||
            fail "Recents component is not active: ${recents_component:-empty}"
        pkg_dump=$("$ADB" -s "$SERIAL" shell dumpsys package "$PACKAGE" \
            2>/dev/null | tr -d '\r' || true)
        grep -Fq 'MANAGE_ACTIVITY_TASKS: granted=true' <<<"$pkg_dump" ||
            fail "MANAGE_ACTIVITY_TASKS is not granted"
        code_path=$(sed -n 's/.*codePath=\([^[:space:]]*\).*/\1/p' <<<"$pkg_dump" |
            head -n1)
        [[ $code_path == /system_ext/* ]] ||
            fail "unexpected codePath: ${code_path:-empty}"
        pass "using system copy ($paths, codePath $code_path)"
    else
        UPBOX_AVD=$AVD_NAME UPBOX_AVD_PORT=$AVD_PORT \
            bash "$ROOT_DIR/scripts/emu.sh" start || fail "$AVD_NAME did not start"
        UPBOX_AVD=$AVD_NAME UPBOX_AVD_PORT=$AVD_PORT \
            bash "$ROOT_DIR/scripts/emu.sh" install "$apk" ||
            fail "installing $apk on $AVD_NAME failed"
    fi
    "$ADB" -s "$SERIAL" shell settings put secure show_ime_with_hard_keyboard 1 \
        >/dev/null 2>&1 || true
}

# PNG helper: bright pill stats for the drawer search bar, or card content check.
png_check() {
    python3 - "$@" <<'PY'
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
                pred = left if pa <= pb and pa <= pc else (up if pb <= pc else up_left)
                row[i] = (row[i] + pred) & 255
        elif filter_type != 0:
            raise ValueError("bad PNG filter")
        rows.append(row)
        prev = row
    return width, height, bpp, rows


def pill_fraction(path, box):
    width, height, bpp, rows = decode(path)
    x0, x1, y0, y1 = box
    xs = range(int(width * x0), int(width * x1))
    ys = range(int(height * y0), int(height * y1))
    total = 0
    bright = 0
    for y in ys:
        row = rows[y]
        for x in xs:
            off = x * bpp
            r, g, b = row[off], row[off + 1], row[off + 2]
            total += 1
            if r > 215 and g > 215 and b > 215:
                bright += 1
    return bright / total if total else 0.0


def card_state(path):
    width, height, bpp, rows = decode(path)
    x0, x1 = int(width * 25 / 100), int(width * 75 / 100)
    y0, y1 = int(height * 27 / 100), int(height * 68 / 100)
    first = None
    for y in range(y0, y1):
        row = rows[y]
        for x in range(x0, x1):
            off = x * bpp
            pixel = (row[off], row[off + 1], row[off + 2])
            if first is None:
                first = pixel
            elif pixel != first:
                return "varied"
    return "flat #%02x%02x%02x" % first if first is not None else "empty"


mode = sys.argv[1]
boxes = {
    "pill-top": (0.12, 0.88, 0.115, 0.145),
    "pill-bottom": (0.12, 0.88, 0.89, 0.925),
    "no-pill-bottom": (0.12, 0.88, 0.89, 0.925),
    "pill-bottom-ime": (0.15, 0.85, 0.655, 0.685),
    "no-pill-ime": (0.15, 0.85, 0.655, 0.685),
}
if mode in boxes:
    path = sys.argv[2]
    try:
        fraction = pill_fraction(path, boxes[mode])
    except Exception as exc:
        print("error %s" % exc)
        sys.exit(1)
    if mode.startswith("no-pill"):
        ok = fraction < (0.35 if mode == "no-pill-bottom" else 0.25)
    else:
        ok = fraction >= (0.45 if mode.endswith("-ime") else 0.6)
    print("bright fraction %.2f" % fraction)
    if not ok:
        sys.exit(1)
elif mode == "card-many":
    failures = []
    for path in sys.argv[2:]:
        try:
            state = card_state(path)
        except Exception as exc:
            failures.append("%s: error %s" % (path, exc))
            continue
        if state.startswith("flat") or state == "empty":
            failures.append("%s: %s" % (path, state))
    if failures:
        print("; ".join(failures))
        sys.exit(1)
else:
    raise SystemExit("unknown mode: %s" % mode)
PY
}

POST_DETAIL=
post_check() {
    local flow=$1
    POST_DETAIL=
    local screen_dir="$MAESTRO_OUT/screens/$flow"
    local output=
    case $flow in
        drawer_open_scroll_search)
            local top="$screen_dir/drawer_open_scroll_search_top_drawer.png"
            local trans_drawer="$screen_dir/drawer_open_scroll_search_bottom_transparent_drawer.png"
            local trans_results="$screen_dir/drawer_open_scroll_search_bottom_transparent_results.png"
            local pill_drawer="$screen_dir/drawer_open_scroll_search_bottom_pill_drawer.png"
            local pill_results="$screen_dir/drawer_open_scroll_search_bottom_pill_results.png"
            local shot
            for shot in "$top" "$trans_drawer" "$trans_results" "$pill_drawer" "$pill_results"; do
                if [[ ! -f $shot ]]; then
                    POST_DETAIL="missing drawer screenshot ${shot#"$ROOT_DIR"/}"
                    return 1
                fi
            done
            if ! output=$(png_check pill-top "$top"); then
                POST_DETAIL="top search bar pill not visible ($output), screenshot ${top#"$ROOT_DIR"/}"
                return 1
            fi
            if ! output=$(png_check no-pill-bottom "$trans_drawer"); then
                POST_DETAIL="transparent bottom search bar still draws a pill ($output), screenshot ${trans_drawer#"$ROOT_DIR"/}"
                return 1
            fi
            if ! output=$(png_check no-pill-ime "$trans_results"); then
                POST_DETAIL="transparent bottom search bar draws a pill above the keyboard ($output), screenshot ${trans_results#"$ROOT_DIR"/}"
                return 1
            fi
            if ! output=$(png_check pill-bottom "$pill_drawer"); then
                POST_DETAIL="bottom pill not visible above the gesture bar ($output), screenshot ${pill_drawer#"$ROOT_DIR"/}"
                return 1
            fi
            if ! output=$(png_check pill-bottom-ime "$pill_results"); then
                POST_DETAIL="bottom pill not visible above the keyboard ($output), screenshot ${pill_results#"$ROOT_DIR"/}"
                return 1
            fi
            ;;
        recents_swipe_up)
            local shots=()
            local i shot
            for i in $(seq -w 1 10); do
                shot="$screen_dir/recents_swipe_up_$i.png"
                if [[ ! -f $shot ]]; then
                    POST_DETAIL="missing screenshot ${shot#"$ROOT_DIR"/}"
                    return 1
                fi
                shots+=("$shot")
            done
            if ! output=$(png_check card-many "${shots[@]}"); then
                POST_DETAIL="blank running card ($output); screenshots ${screen_dir#"$ROOT_DIR"/}"
                return 1
            fi
            ;;
        recents_home_return)
            local overview="$screen_dir/recents_home_return_overview.png"
            local reopened="$screen_dir/recents_home_return_reopened.png"
            if [[ ! -f $overview || ! -f $reopened ]]; then
                POST_DETAIL="missing Recents home return screenshots in ${screen_dir#"$ROOT_DIR"/}"
                return 1
            fi
            if ! output=$(png_check card-many "$overview" "$reopened"); then
                POST_DETAIL="blank running card ($output); screenshots ${screen_dir#"$ROOT_DIR"/}"
                return 1
            fi
            ;;
        recents_icon_strip)
            timeout 30 "$ADB" -s "$SERIAL" shell uiautomator dump /sdcard/upbox-maestro.xml \
                >/dev/null 2>&1 || true
            timeout 30 "$ADB" -s "$SERIAL" shell cat /sdcard/upbox-maestro.xml \
                >"$MAESTRO_OUT/logs/${flow}_ui.xml" 2>/dev/null || true
            if ! output=$(python3 - "$MAESTRO_OUT/logs/${flow}_ui.xml" <<'PY'
import re
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    print("UI hierarchy unavailable")
    sys.exit(1)

def bounds(node):
    values = [int(v) for v in re.findall(r"\d+", node.get("bounds") or "")]
    if len(values) != 4:
        return None
    return values

nodes = list(root.iter("node"))
height = 2400
if nodes:
    root_bounds = bounds(nodes[0])
    if root_bounds:
        height = root_bounds[3]
nav_top = None
for node in nodes:
    if (node.get("content-desc") or "").strip() == "Home":
        b = bounds(node)
        if b:
            nav_top = b[3] if nav_top is None else min(nav_top, b[3])
if nav_top is None:
    nav_top = height - 100
strips = []
for node in nodes:
    if node.get("class") == "androidx.recyclerview.widget.RecyclerView":
        b = bounds(node)
        if b:
            strips.append(b)
if not strips:
    print("icon strip RecyclerView not found")
    sys.exit(1)
ok = False
shown = []
for left, top, right, bottom in strips:
    shown.append("[%d,%d][%d,%d]" % (left, top, right, bottom))
    if top > 0 and top > height // 2 and bottom <= nav_top and bottom <= height:
        ok = True
if not ok:
    print("strip bounds %s not above nav bar (nav bar top %d, height %d)" %
          (" ".join(shown), nav_top, height))
    sys.exit(1)
PY
); then
                POST_DETAIL="$output, screenshot ${screen_dir#"$ROOT_DIR"/}/recents_icon_strip_overview.png"
                return 1
            fi
            ;;
        recents_search_ime)
            local ime=
            ime=$(timeout 20 "$ADB" -s "$SERIAL" shell dumpsys input_method \
                2>/dev/null | tr -d '\r' || true)
            if ! grep -q 'mInputShown=true' <<<"$ime" ||
                ! grep -q 'mIsInputViewShown=true' <<<"$ime"; then
                POST_DETAIL="keyboard not visible after tapping search field, screenshot ${screen_dir#"$ROOT_DIR"/}/recents_search_ime.png"
                return 1
            fi
            ;;
    esac
    return 0
}

FAILURES=()
run_flow() {
    local flow=$1
    local flow_file="$ROOT_DIR/maestro/$flow.yaml"
    local flow_art="$MAESTRO_OUT/artifacts/$flow"
    local junit="$MAESTRO_OUT/junit-$flow.xml"
    local log="$MAESTRO_OUT/logs/$flow.log"
    local screen_dir="$MAESTRO_OUT/screens/$flow"
    rm -rf -- "$flow_art" "$screen_dir" "$junit" "$log" "$MAESTRO_OUT/logs/${flow}_ui.xml"
    mkdir -p "$flow_art" "$screen_dir"
    local rc=0
    say "==> running $flow"
    "$MAESTRO_BIN" test --udid "$SERIAL" --format junit --output "$junit" \
        --test-output-dir "$flow_art" "$flow_file" >"$log" 2>&1 || rc=$?
    find "$flow_art" -type f -name '*.png' -print0 2>/dev/null |
        while IFS= read -r -d '' shot; do
            cp -f "$shot" "$screen_dir/"
        done
    local detail=
    if (( rc != 0 )); then
        detail=$(python3 - "$junit" <<'PY'
import sys
import xml.etree.ElementTree as ET

try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter("failure"):
    text = (node.text or "").strip()
    if text:
        print(text.splitlines()[0])
        sys.exit(0)
PY
)
        [[ -n $detail ]] || detail="Maestro exited with status $rc"
    else
        if ! post_check "$flow"; then
            rc=1
            detail=$POST_DETAIL
        fi
    fi
    if (( rc == 0 )); then
        pass "$flow"
    else
        printf 'FAIL: %s (%s)\n' "$flow" "$detail"
        FAILURES+=("$flow: $detail")
    fi
}

wait_for_launcher() {
    local i focus
    "$ADB" -s "$SERIAL" shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
    "$ADB" -s "$SERIAL" shell wm dismiss-keyguard >/dev/null 2>&1 || true
    "$ADB" -s "$SERIAL" shell svc power stayon true >/dev/null 2>&1 || true
    for ((i = 0; i < 30; i++)); do
        focus=$("$ADB" -s "$SERIAL" shell dumpsys window 2>/dev/null |
            tr -d '\r' | grep 'mCurrentFocus=' || true)
        if [[ $focus == *"$PACKAGE/"* ]]; then
            sleep "${UPBOX_UI_SETTLE_SECONDS:-15}"
            return 0
        fi
        sleep 2
    done
    "$ADB" -s "$SERIAL" shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    sleep 3
    for ((i = 0; i < 15; i++)); do
        focus=$("$ADB" -s "$SERIAL" shell dumpsys window 2>/dev/null |
            tr -d '\r' | grep 'mCurrentFocus=' || true)
        if [[ $focus == *"$PACKAGE/"* ]]; then
            sleep "${UPBOX_UI_SETTLE_SECONDS:-15}"
            return 0
        fi
        sleep 2
    done
    sleep "${UPBOX_UI_SETTLE_SECONDS:-15}"
    return 1
}

DEVICE_PREPARED=1
prepare_device
wait_for_launcher || warn "launcher did not take focus on $AVD_NAME before flows"

mkdir -p "$MAESTRO_OUT/logs" "$MAESTRO_OUT/screens" "$MAESTRO_OUT/artifacts"
say "==> Maestro: ${MAESTRO_VERSION:-unknown}"
say "==> device: $AVD_NAME ($SERIAL)"
say "==> output: $MAESTRO_OUT"

for flow in "${FLOWS[@]}"; do
    run_flow "$flow"
done

say ""
if (( ${#FAILURES[@]} == 0 )); then
    pass "all ${#FLOWS[@]} flow(s) passed"
else
    printf 'FAIL: %d of %d flow(s) failed\n' "${#FAILURES[@]}" "${#FLOWS[@]}"
    for item in "${FAILURES[@]}"; do
        printf '  - %s\n' "$item"
    done
fi
(( ${#FAILURES[@]} == 0 ))
