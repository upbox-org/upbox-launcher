#!/usr/bin/env bash
# Regenerate patches/0001-upbox-hooks.patch from the edited work/ checkout.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

sha=$(read_lock)
[[ -d $WORK_DIR/.git ]] || fail "work/ is missing; run scripts/apply.sh first"

head=$(git -C "$WORK_DIR" rev-parse HEAD)
if [[ $head != "$sha" ]]; then
    fail "work/ HEAD ${head:0:7} is not the locked upstream ${sha:0:7}; run scripts/apply.sh first"
fi

# git apply --3way stages its result, so compare against HEAD, not the index.
mapfile -t changed < <(git -C "$WORK_DIR" diff HEAD --name-only)
if (( ${#changed[@]} == 0 )); then
    fail "work/ has no changes to upstream files"
fi
for file in "${changed[@]}"; do
    if [[ $file != "build.gradle" ]]; then
        fail "only build.gradle may be patched; unexpected change: $file"
    fi
done

diff_file=$(mktemp)
trap 'rm -f "$diff_file"' EXIT
git -C "$WORK_DIR" diff HEAD --no-color -- build.gradle >"$diff_file"

# Every added line must carry the upbox marker so hooks stay obvious on updates.
if awk '/^\+/ && !/^\+\+\+/ && !/upbox:/ { found = 1 } END { exit(found ? 0 : 1) }' "$diff_file"; then
    fail "every added line in build.gradle needs an 'upbox:' comment"
fi

mkdir -p "$PATCH_DIR"
cp -- "$diff_file" "$PATCH_DIR/0001-upbox-hooks.patch"

say "PASS: wrote patches/0001-upbox-hooks.patch"
git -C "$WORK_DIR" diff HEAD --numstat -- build.gradle |
    awk '{ printf "      %s: %s changed lines (+%s/-%s)\n", $3, $1 + $2, $1, $2 }'
