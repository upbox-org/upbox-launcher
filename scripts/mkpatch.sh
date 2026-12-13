#!/usr/bin/env bash
# Write one patch from the edited work/ checkout and commit it there.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

usage() {
    cat <<'EOF'
Usage: scripts/mkpatch.sh NNNN-topic

New patch: commits the current work/ changes on top of the applied stack.
Existing patch: must be the top commit; regenerates it from the commit below
and amends that work/ commit. Use scripts/apply.sh --upto NNNN first.
Every added line needs "upbox:" or must lie inside an "upbox: begin"/"upbox: end"
block.
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
esac
(( $# == 1 )) || {
    usage >&2
    fail "usage: scripts/mkpatch.sh NNNN-topic"
}

name=${1%.patch}
if [[ $name =~ ^[0-9]{4}$ ]]; then
    shopt -s nullglob
    matches=("$PATCH_DIR/$name"-*.patch)
    shopt -u nullglob
    (( ${#matches[@]} == 1 )) ||
        fail "patch number $name matches ${#matches[@]} patches; pass the full NNNN-topic name"
    name=$(basename -- "${matches[0]}" .patch)
fi
validate_patch_name "$name"
patch_file="$PATCH_DIR/$name.patch"

[[ -d $WORK_DIR/.git ]] || fail "work/ is missing; run scripts/apply.sh first"
[[ ! -f $STATE_FILE ]] || fail "work/ has an unresolved patch conflict; finish it with scripts/update.sh --continue"

locked=$(read_lock)
git -C "$WORK_DIR" cat-file -e "$locked^{commit}" 2>/dev/null || fail "work/ does not know upstream.lock"
git -C "$WORK_DIR" merge-base --is-ancestor "$locked" HEAD ||
    fail "work/ is not based on upstream.lock; run scripts/apply.sh first"

top_subject=$(git -C "$WORK_DIR" log -1 --format=%s)
top_patch=
if [[ $top_subject == "$PATCH_COMMIT_PREFIX"* ]]; then
    top_patch=${top_subject#"$PATCH_COMMIT_PREFIX"}
fi

module=
mode=
base=
diff_file=
super_diff=
if [[ -f $patch_file ]]; then
    number=${name%%-*}
    [[ $top_patch == "$name.patch" ]] ||
        fail "$name.patch is not the top patch in work/; run scripts/apply.sh --upto $number first"
    module=$(patch_submodule "$patch_file")
    if [[ -n $module ]]; then
        sub_top=$(git -C "$WORK_DIR/$module" log -1 --format=%s)
        [[ $sub_top == "${PATCH_COMMIT_PREFIX}${name}.patch" ]] ||
            fail "$name.patch is not the top submodule commit in $module; run scripts/apply.sh --upto $number first"
    fi
    base=HEAD~1
    mode=amend
else
    number=${name%%-*}
    shopt -s nullglob
    existing=("$PATCH_DIR/$number"-*.patch)
    shopt -u nullglob
    if (( ${#existing[@]} > 0 )); then
        fail "patch number $number is already used by $(basename -- "${existing[0]}")"
    fi
    if [[ -n $top_patch && $name.patch < $top_patch ]]; then
        fail "$name.patch would sort before the applied top patch $top_patch; use scripts/apply.sh --upto <NNNN> first"
    fi

    mapfile -t dirty < <(dirty_submodules)
    super_diff=$(mktemp)
    trap 'rm -f "${super_diff:-}" "${diff_file:-}"' EXIT
    diff_superproject HEAD >"$super_diff"
    if [[ -s $super_diff && ${#dirty[@]} -gt 0 ]]; then
        fail "work/ has both superproject changes and uncommitted submodule changes; patch one of them first"
    fi
    if [[ -s $super_diff ]]; then
        module=
    elif (( ${#dirty[@]} == 1 )); then
        module=${dirty[0]}
    elif (( ${#dirty[@]} == 0 )); then
        fail "diff is empty; edit files in work/ first"
    else
        fail "uncommitted changes in several submodules (${dirty[*]}); patch one at a time"
    fi
    base=HEAD
    mode=new
fi

diff_file=$(mktemp)
trap 'rm -f "${super_diff:-}" "${diff_file:-}"' EXIT
if [[ -n $module ]]; then
    diff_submodule "$module" "$base" >"$diff_file"
else
    diff_superproject "$base" >"$diff_file"
fi
[[ -s $diff_file ]] || fail "diff is empty; edit files in work/ first"
check_patch_markers "$diff_file"

if [[ -n $module ]]; then
    if [[ $mode == amend ]]; then
        git -C "$WORK_DIR/$module" add -u
        git -C "$WORK_DIR/$module" -c user.name="$PATCH_AUTHOR_NAME" \
            -c user.email="$PATCH_AUTHOR_EMAIL" -c commit.gpgsign=false \
            commit --quiet --amend -m "${PATCH_COMMIT_PREFIX}${name}.patch"
        git -C "$WORK_DIR" reset -q
        git -C "$WORK_DIR" -c user.name="$PATCH_AUTHOR_NAME" \
            -c user.email="$PATCH_AUTHOR_EMAIL" -c commit.gpgsign=false \
            commit --quiet --allow-empty --amend -m "${PATCH_COMMIT_PREFIX}${name}.patch"
    else
        commit_submodule_patch "${name}.patch" "$module"
    fi
else
    stage_tracked_changes
    if [[ $mode == amend ]]; then
        git -C "$WORK_DIR" -c user.name="$PATCH_AUTHOR_NAME" \
            -c user.email="$PATCH_AUTHOR_EMAIL" -c commit.gpgsign=false \
            commit --quiet --amend -m "${PATCH_COMMIT_PREFIX}${name}.patch"
    else
        if git -C "$WORK_DIR" diff --cached --quiet; then
            fail "no tracked changes to commit"
        fi
        git -C "$WORK_DIR" -c user.name="$PATCH_AUTHOR_NAME" \
            -c user.email="$PATCH_AUTHOR_EMAIL" -c commit.gpgsign=false \
            commit --quiet -m "${PATCH_COMMIT_PREFIX}${name}.patch"
    fi
fi

mkdir -p "$PATCH_DIR"
cp -- "$diff_file" "$patch_file"

say "PASS: wrote patches/$name.patch"
if [[ -n $module ]]; then
    git -C "$WORK_DIR/$module" diff --numstat HEAD~1 HEAD
else
    git -C "$WORK_DIR" diff --numstat HEAD~1 HEAD
fi |
    awk '{ printf "      %s: %s changed lines (+%s/-%s)\n", $3, $1 + $2, $1, $2 }'
