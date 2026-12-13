#!/usr/bin/env bash
# Try a new upstream ref. Only a full PASS updates upstream.lock.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

usage() {
    cat <<'EOF'
Usage: scripts/update.sh [ref]
       scripts/update.sh --continue

Tests upstream ref (default: 16-dev) by applying the whole patch stack into
work/. A full PASS updates upstream.lock. On a conflict, resolve the files in
work/ and run scripts/update.sh --continue; that regenerates the failing patch,
re-applies the stack and writes upstream.lock only on a full PASS.
EOF
}

run_apply() {
    local target=$1 log=$2 status
    set +e
    UPBOX_UPSTREAM_SHA="$target" "$ROOT_DIR/scripts/apply.sh" >"$log" 2>&1
    status=$?
    set -e
    cat "$log"
    return "$status"
}

report_failure() {
    local log=$1 target=$2 old=$3
    say "==> update rejected; upstream.lock stays at ${old:0:7}"
    say "==> failing items:"
    grep -E '^(FAIL|WARN):' "$log" || say "    (see output above)"
    if [[ -f $STATE_FILE ]]; then
        say "==> work/ kept at ${target:0:7}; resolve the conflict and run scripts/update.sh --continue"
    else
        say "==> work/ kept at ${target:0:7} for inspection"
    fi
}

mode=update
ref=
case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
    --continue)
        mode="continue"
        ;;
    -*)
        fail "unknown option: $1"
        ;;
    "")
        ;;
    *)
        ref=$1
        ;;
esac
(( $# <= 1 )) || fail "usage: scripts/update.sh [ref] | scripts/update.sh --continue"

old_sha=$(read_lock)

if [[ $mode == continue ]]; then
    [[ -f $STATE_FILE ]] || fail "no pending patch conflict; run scripts/update.sh [ref] first"
    patch_name=$(sed -n 's/^patch=//p' "$STATE_FILE" | head -n1)
    target_sha=$(sed -n 's/^upstream=//p' "$STATE_FILE" | head -n1)
    [[ $patch_name =~ ^[0-9]{4}-[a-z0-9]+(-[a-z0-9]+)*\.patch$ ]] ||
        fail "invalid patch name in $STATE_FILE: $patch_name"
    [[ -f $PATCH_DIR/$patch_name ]] || fail "failing patch $patch_name no longer exists"
    [[ $target_sha =~ ^[0-9a-f]{40}$ ]] || fail "invalid upstream SHA in $STATE_FILE: $target_sha"
    [[ -d $WORK_DIR/.git ]] || fail "work/ is missing; cannot continue"

    say "==> continuing update to ${target_sha:0:7} (locked: ${old_sha:0:7}, failing patch: $patch_name)"
    git -C "$WORK_DIR" cat-file -e "$target_sha^{commit}" 2>/dev/null ||
        fail "work/ does not contain upstream $target_sha"
    git -C "$WORK_DIR" merge-base --is-ancestor "$target_sha" HEAD ||
        fail "work/ is not based on $target_sha; run scripts/update.sh with the ref again"

    check_conflict_markers
    module=$(patch_submodule "$PATCH_DIR/$patch_name")
    if [[ -z $module ]]; then
        stage_tracked_changes
    fi

    diff_file=$(mktemp)
    log_file=$(mktemp)
    trap 'rm -f "$diff_file" "$log_file"' EXIT
    if [[ -n $module ]]; then
        diff_submodule "$module" HEAD >"$diff_file"
    else
        diff_superproject HEAD >"$diff_file"
    fi
    [[ -s $diff_file ]] || fail "resolved patch is empty; delete or restore $patch_name instead"
    check_patch_markers "$diff_file"
    cp -- "$diff_file" "$PATCH_DIR/$patch_name"
    say "PASS: regenerated patches/$patch_name"

    if ! run_apply "$target_sha" "$log_file"; then
        report_failure "$log_file" "$target_sha" "$old_sha"
        exit 1
    fi

    printf '%s\n' "$target_sha" >"$LOCK_FILE"
    say "==> upstream.lock updated: ${old_sha:0:7} -> ${target_sha:0:7}"
    exit 0
fi

if [[ -f $STATE_FILE ]]; then
    fail "unresolved patch conflict in work/; resolve it and run scripts/update.sh --continue"
fi

ref=${ref:-$UPSTREAM_BRANCH}
if ! target_sha=$(resolve_upstream_ref "$ref"); then
    fail "could not resolve upstream ref '$ref'"
fi
[[ $target_sha =~ ^[0-9a-f]{40}$ ]] || fail "resolved ref is not a full SHA: $target_sha"

say "==> checking upstream '$ref' at $target_sha (locked: $old_sha)"

log_file=$(mktemp)
trap 'rm -f "$log_file"' EXIT

if ! run_apply "$target_sha" "$log_file"; then
    report_failure "$log_file" "$target_sha" "$old_sha"
    exit 1
fi

printf '%s\n' "$target_sha" >"$LOCK_FILE"
say "==> upstream.lock updated: ${old_sha:0:7} -> ${target_sha:0:7}"
