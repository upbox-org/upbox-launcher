#!/usr/bin/env bash
# Check out the pinned upstream commit in work/, add overlay/ and apply patches/.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

sha=${UPBOX_UPSTREAM_SHA:-$(read_lock)}
[[ $sha =~ ^[0-9a-f]{40}$ ]] || fail "invalid upstream SHA: $sha"

say "==> upstream ${sha:0:7}"
ensure_work_tree "$sha"
copy_overlay
link_local_files

if apply_patches; then
    say "==> apply complete"
else
    say "==> apply failed; work/ is kept for inspection"
    exit 1
fi
