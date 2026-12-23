#!/usr/bin/env bash
# Record or verify Wobblechair's Roborazzi settings screenshots and the
# Maestro fallback goldens for launcher views Robolectric cannot host.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

# Launcher views that cannot be hosted reliably under Robolectric (real
# FolderIcon previews on the workspace). Compared against goldens recorded from
# out/maestro/screens when those Maestro screenshots are present.
FALLBACK_MAESTRO=(
    folder_open_close/folder_open_close_grid_closed.png
    folder_open_close/folder_open_close_stack_closed.png
    folder_open_close/folder_open_close_first_app_closed.png
    folder_open_close/folder_open_close_grid_open.png
    folder_open_close/folder_open_close_stack_open.png
    folder_open_close/folder_open_close_first_app_open.png
    recents_icon_strip/recents_icon_strip_overview.png
)

usage() {
    cat <<'EOF'
Usage: scripts/screenshots.sh record|verify [gradle arguments]

record  Render the Roborazzi screenshot tests into screenshots/roborazzi and
        refresh the small Maestro fallback goldens from out/maestro/screens.
verify  Render and compare all Roborazzi screenshots against the committed
        goldens; diffs are written to out/screenshots. When out/maestro/screens
        has Maestro screenshots, compare the fallback views with the perceptual
        diff helper as well. Run scripts/apply.sh first.
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
esac

mode=${1:-}
[[ -n $mode ]] || {
    usage >&2
    exit 1
}
shift
case $mode in
    record | verify) ;;
    *)
        usage >&2
        fail "expected record or verify, got: $mode"
        ;;
esac

[[ -f $WORK_DIR/upbox/screenshot-tests.gradle ]] ||
    fail "work/upbox/screenshot-tests.gradle is missing; run scripts/apply.sh first"

version_info=$("$ROOT_DIR/scripts/release-version.sh")
version_name=
version_code=
while IFS='=' read -r key value; do
    case $key in
        version_name) version_name=$value ;;
        version_code) version_code=$value ;;
    esac
done <<<"$version_info"
[[ -n $version_name && $version_code =~ ^[0-9]+$ ]] ||
    fail "release-version.sh returned incomplete version metadata"
export UPBOX_VERSION_NAME=$version_name
export UPBOX_VERSION_CODE=$version_code

goldens="$ROOT_DIR/screenshots/roborazzi"
maestro_goldens="$ROOT_DIR/screenshots/maestro"
maestro_source="$ROOT_DIR/out/maestro/screens"
out_dir="$ROOT_DIR/out/screenshots"

rm -rf -- "$out_dir"
mkdir -p "$out_dir"
if [[ $mode == record ]]; then
    mkdir -p "$goldens" "$maestro_goldens"
fi

props=(
    "-PupboxScreenshotMode=$mode"
    "-PupboxScreenshotGoldens=$goldens"
    "-PupboxScreenshotOut=$out_dir"
    "-Proborazzi.compare.output.dir=$out_dir"
)

say "==> Roborazzi screenshots ($mode)"
(
    cd "$WORK_DIR"
    ./gradlew --max-workers=2 --console=plain \
        :testLawnWithQuickstepGithubDebugUnitTest \
        --tests 'app.upbox.screenshot.*' \
        "${props[@]}" "$@"
)

if [[ $mode == record ]]; then
    say "==> Maestro fallback goldens"
    python3 "$ROOT_DIR/scripts/screenshots_diff.py" record \
        --goldens "$maestro_goldens" \
        --source "$maestro_source" \
        "${FALLBACK_MAESTRO[@]}"
    say "PASS: recorded Roborazzi and Maestro fallback screenshots"
else
    if [[ -d $maestro_source ]]; then
        say "==> Maestro fallback comparison"
        python3 "$ROOT_DIR/scripts/screenshots_diff.py" verify \
            --goldens "$maestro_goldens" \
            --source "$maestro_source" \
            --out "$out_dir" \
            "${FALLBACK_MAESTRO[@]}"
    else
        warn "Maestro fallback images missing: skipped ${#FALLBACK_MAESTRO[@]} of ${#FALLBACK_MAESTRO[@]} (out/maestro/screens is absent)"
    fi
    say "PASS: screenshot verification"
fi
