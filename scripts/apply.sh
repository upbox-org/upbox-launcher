#!/usr/bin/env bash
# Check out the pinned upstream commit in work/, add overlay/ and apply the patch stack.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

usage() {
    cat <<'EOF'
Usage: scripts/apply.sh [--upto NNNN]

Checks out upstream.lock in work/, copies overlay/ and applies patches/ in name
order. Each patch becomes one local commit "upbox-patch: <file>" in work/.
--upto stops after the patch with the given four-digit number.
EOF
}

upto=
while (( $# > 0 )); do
    case $1 in
        --upto)
            (( $# >= 2 )) || fail "--upto needs a four-digit patch number"
            upto=$2
            shift 2
            ;;
        -h | --help)
            usage
            exit 0
            ;;
        *)
            fail "unknown argument: $1"
            ;;
    esac
done

sha=${UPBOX_UPSTREAM_SHA:-$(read_lock)}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || fail "invalid upstream SHA: $sha"

say "==> upstream ${sha:0:7}"
ensure_work_tree "$sha"
copy_overlay
link_local_files

if apply_patches "$upto" "$sha"; then
    say "==> apply complete"
else
    say "==> apply failed; work/ is kept for inspection"
    say "==> failing patch is recorded in work/.upbox-state"
    exit 1
fi
