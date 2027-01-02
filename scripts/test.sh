#!/usr/bin/env bash
# Run the upbox JVM tests against the applied work/ overlay.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

usage() {
    cat <<'EOF'
Usage: scripts/test.sh [gradle arguments]

Runs the release-version, module-update and launcher-crash script tests and then the
plain-JVM tests in work/upbox/tests. They cover the badge preference
defaults, the SharedPreferences-key round trip, reset and the image downscale
sizing, plus all 13 gesture recognizer states ported from Fugueti Launcher.
Run scripts/apply.sh first so work/ contains the current overlay.
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
esac

python3 "$ROOT_DIR/scripts/check-docs.py"
python3 "$ROOT_DIR/scripts/check-strings.py"

"$ROOT_DIR/scripts/patch-stats.sh"
"$ROOT_DIR/scripts/test-release-version.sh"
"$ROOT_DIR/scripts/test-module-update.sh"
python3 "$ROOT_DIR/scripts/test-launcher-crashes.py"

[[ -d $WORK_DIR/upbox/tests ]] ||
    fail "work/upbox/tests is missing; run scripts/apply.sh first"

(
    cd "$WORK_DIR"
    ./gradlew -p upbox/tests --console=plain test "$@"
)
"$ROOT_DIR/scripts/screenshots.sh" verify "$@"
say "PASS: upbox JVM tests"
