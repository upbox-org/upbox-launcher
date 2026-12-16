#!/usr/bin/env bash
# Regenerate the Wobblechair adaptive-icon resources in overlay/upbox/res from art/icon/foreground.png.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.." && pwd)
PYTHON=${UPBOX_PYTHON:-python3}
ART="$ROOT_DIR/art/icon/foreground.png"
OUT="$ROOT_DIR/overlay/upbox/res"
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT

[[ -f $ART ]] || {
    printf 'FAIL: missing %s\n' "$ART" >&2
    exit 1
}

log="$TMP/png2vd.log"
if ! "$PYTHON" "$ROOT_DIR/scripts/icon/png2vd.py" "$ART" \
    --mono "$ART" --bg "#1E1B2E" --out "$TMP/res" --name upbox_ic_launcher >"$log" 2>&1; then
    cat "$log" >&2
    exit 1
fi
cat "$log"

if grep -Eq '^WARN:.*(semi-transparent|outside the 66 dp safe circle)' "$log"; then
    printf 'FAIL: png2vd reported semi-transparency or safe-zone warnings; overlay resources not updated\n' >&2
    exit 1
fi

for rel in \
    drawable/upbox_ic_launcher_foreground.xml \
    drawable/upbox_ic_launcher_monochrome.xml \
    values/upbox_ic_launcher_background.xml \
    mipmap-anydpi-v26/upbox_ic_launcher.xml \
    mipmap-anydpi-v26/upbox_ic_launcher_round.xml; do
    mkdir -p "$OUT/$(dirname -- "$rel")"
    cp -f -- "$TMP/res/$rel" "$OUT/$rel"
done

printf 'PASS: regenerated overlay/upbox/res/upbox_ic_launcher resources\n'
