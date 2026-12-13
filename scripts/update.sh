#!/usr/bin/env bash
# Try a new upstream ref. Only a full PASS updates upstream.lock.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

ref=${1:-$UPSTREAM_BRANCH}
old_sha=$(read_lock)

if ! target_sha=$(resolve_upstream_ref "$ref"); then
    fail "could not resolve upstream ref '$ref'"
fi
[[ $target_sha =~ ^[0-9a-f]{40}$ ]] || fail "resolved ref is not a full SHA: $target_sha"

say "==> checking upstream '$ref' at $target_sha (locked: $old_sha)"

log_file=$(mktemp)
trap 'rm -f "$log_file"' EXIT

set +e
UPBOX_UPSTREAM_SHA="$target_sha" "$ROOT_DIR/scripts/apply.sh" >"$log_file" 2>&1
status=$?
set -e
cat "$log_file"

if (( status != 0 )); then
    say "==> update rejected; upstream.lock stays at ${old_sha:0:7}"
    say "==> failing items:"
    grep -E '^(FAIL|WARN):' "$log_file" || say "    (see output above)"
    say "==> work/ kept at ${target_sha:0:7} for fixing"
    exit 1
fi

printf '%s\n' "$target_sha" >"$LOCK_FILE"
say "==> upstream.lock updated: ${old_sha:0:7} -> ${target_sha:0:7}"
