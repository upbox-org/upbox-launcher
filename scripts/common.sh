#!/usr/bin/env bash
# Shared helpers for the upbox-launcher overlay scripts.
# shellcheck shell=bash

set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
UPSTREAM_URL=${UPSTREAM_URL:-https://github.com/LawnchairLauncher/lawnchair.git}
UPSTREAM_BRANCH=${UPSTREAM_BRANCH:-16-dev}
WORK_DIR=${UPBOX_WORK_DIR:-"$ROOT_DIR/work"}
OVERLAY_DIR="$ROOT_DIR/overlay"
PATCH_DIR="$ROOT_DIR/patches"
BUDGETS_FILE="$PATCH_DIR/BUDGETS"
LOCK_FILE="$ROOT_DIR/upstream.lock"
STATE_FILE="$WORK_DIR/.upbox-state"
KEYSTORE_PROPERTIES=${UPBOX_KEYSTORE_PROPERTIES:-"$HOME/.config/upbox-launcher/keystore.properties"}

PATCH_AUTHOR_NAME=upbox-org
PATCH_AUTHOR_EMAIL=32235655+upbox-org@users.noreply.github.com
PATCH_COMMIT_PREFIX="upbox-patch: "

say() { printf '%s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

read_lock() {
    local sha
    sha=$(tr -d '[:space:]' <"$LOCK_FILE" 2>/dev/null || true)
    if [[ ! $sha =~ ^[0-9a-f]{40}$ ]]; then
        fail "upstream.lock must contain one full 40-character commit SHA"
    fi
    printf '%s\n' "$sha"
}

# Resolve a branch, tag or full SHA to a commit SHA using the upstream remote.
resolve_upstream_ref() {
    local ref=$1 pattern sha
    if [[ $ref =~ ^[0-9a-f]{40}$ ]]; then
        printf '%s\n' "$ref"
        return 0
    fi
    for pattern in "refs/heads/$ref" "refs/tags/$ref^{}" "refs/tags/$ref" "$ref"; do
        sha=$(git ls-remote "$UPSTREAM_URL" "$pattern" 2>/dev/null | awk 'NR == 1 { print $1 }')
        if [[ -n ${sha:-} ]]; then
            printf '%s\n' "$sha"
            return 0
        fi
    done
    return 1
}

# Put work/ into a clean checkout of exactly $1, keeping ignored build caches.
ensure_work_tree() {
    local sha=$1
    if [[ ! -e $WORK_DIR ]]; then
        say "==> cloning upstream (blobless, $UPSTREAM_BRANCH)"
        git clone --quiet --depth=1 --filter=blob:none --no-checkout \
            --branch "$UPSTREAM_BRANCH" "$UPSTREAM_URL" "$WORK_DIR" ||
            fail "could not clone $UPSTREAM_URL"
    elif [[ ! -d $WORK_DIR/.git ]]; then
        fail "$WORK_DIR exists but is not a git checkout; remove it and retry"
    fi

    if ! git -C "$WORK_DIR" cat-file -e "$sha^{commit}" 2>/dev/null; then
        say "==> fetching upstream commit ${sha:0:7}"
        git -C "$WORK_DIR" fetch --quiet --depth=1 origin "$sha" 2>/dev/null ||
            git -C "$WORK_DIR" fetch --quiet --depth=1 origin "$UPSTREAM_BRANCH" 2>/dev/null ||
            fail "could not fetch upstream commit $sha"
    fi
    git -C "$WORK_DIR" cat-file -e "$sha^{commit}" 2>/dev/null ||
        fail "upstream commit $sha is not available"

    git -C "$WORK_DIR" checkout --quiet --force --detach "$sha"
    git -C "$WORK_DIR" reset --quiet --hard "$sha"
    git -C "$WORK_DIR" clean -fdq
    if [[ -f $WORK_DIR/.gitmodules ]]; then
        git -C "$WORK_DIR" submodule update --init --recursive --depth=1 --quiet ||
            fail "could not check out upstream submodules"
        say "PASS: submodules checked out"
    fi
    say "PASS: work/ checked out at ${sha:0:7}"
}

# Copy overlay/ on top of work/. Never allow an overlay path to shadow upstream.
copy_overlay() {
    [[ -d $OVERLAY_DIR ]] || fail "overlay/ is missing"
    local src rel
    while IFS= read -r -d '' src; do
        rel=${src#"$OVERLAY_DIR"/}
        if git -C "$WORK_DIR" cat-file -e "HEAD:$rel" 2>/dev/null; then
            fail "overlay would overwrite upstream file: $rel"
        fi
        mkdir -p "$WORK_DIR/$(dirname -- "$rel")"
        cp -p -- "$src" "$WORK_DIR/$rel"
    done < <(find "$OVERLAY_DIR" -type f -print0 | sort -z)
    say "PASS: overlay copied"
}

link_local_files() {
    if [[ -f $KEYSTORE_PROPERTIES ]]; then
        ln -sfn -- "$KEYSTORE_PROPERTIES" "$WORK_DIR/keystore.properties"
        say "PASS: keystore.properties linked"
    else
        warn "keystore.properties not found at $KEYSTORE_PROPERTIES; release will not be signed"
    fi

    local sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
    if [[ -n $sdk && -d $sdk ]]; then
        printf 'sdk.dir=%s\n' "$sdk" >"$WORK_DIR/local.properties"
    fi
}

# Print "<topic> <budget>" for a four-digit patch number, or fail.
budget_for_number() {
    local number=$1 first last topic budget
    [[ -f $BUDGETS_FILE ]] || fail "missing $BUDGETS_FILE"
    while read -r first last topic budget _; do
        [[ -z ${first:-} || $first == \#* ]] && continue
        if ((10#$number >= 10#$first && 10#$number <= 10#$last)); then
            printf '%s %s\n' "$topic" "$budget"
            return 0
        fi
    done <"$BUDGETS_FILE"
    return 1
}

# Validate the NNNN-topic form and require a number range from patches/BUDGETS.
validate_patch_name() {
    local name=$1 number
    [[ $name =~ ^[0-9]{4}-[a-z0-9]+(-[a-z0-9]+)*$ ]] ||
        fail "patch name must look like NNNN-topic (lowercase): $name"
    number=${name%%-*}
    budget_for_number "$number" >/dev/null ||
        fail "patch number $number is outside the ranges in patches/BUDGETS"
}

# True when $2 of $1 sits after an 'upbox: begin' marker and before its end.
line_in_upbox_block() {
    local file=$1 line=$2
    [[ -f $file ]] || return 1
    awk -v stop="$line" '
        NR >= stop { exit }
        /upbox:[[:space:]]*begin/ { in_block = 1; next }
        /upbox:[[:space:]]*end/ { in_block = 0; next }
        END { exit(in_block ? 0 : 1) }
    ' "$file"
}

# Every added line needs an "upbox:" marker or must sit inside a marked block.
check_patch_markers() {
    local diff_file=$1 file line text bad=0
    while IFS=$'\t' read -r file line text; do
        [[ -n $file ]] || continue
        line_in_upbox_block "$WORK_DIR/$file" "$line" && continue
        printf '      unmarked added line: %s:%s: %s\n' "$file" "$line" "$text" >&2
        bad=1
    done < <(awk '
        /^\+\+\+ / {
            file = substr($0, 7)
            sub(/\t.*/, "", file)
            if (file == "/dev/null") file = ""
            next
        }
        /^@@ / {
            split($3, plus, ",")
            newline = substr(plus[1], 2) + 0
            next
        }
        /^\+/ {
            if (file != "" && substr($0, 2) !~ /upbox:/) {
                print file "\t" newline "\t" substr($0, 2)
            }
            newline++
            next
        }
        /^ / { newline++ }
    ' "$diff_file")
    ((bad == 0)) || fail "added lines need 'upbox:' or must lie between 'upbox: begin' and 'upbox: end'"
}

# Commit the currently staged patch changes in work/ as upbox-org.
commit_work_patch() {
    local name=$1
    git -C "$WORK_DIR" add -u
    if git -C "$WORK_DIR" diff --cached --quiet; then
        fail "patch $name produced no tracked changes"
    fi
    git -C "$WORK_DIR" -c user.name="$PATCH_AUTHOR_NAME" \
        -c user.email="$PATCH_AUTHOR_EMAIL" -c commit.gpgsign=false \
        commit --quiet -m "${PATCH_COMMIT_PREFIX}${name}"
}

# Apply the stack in lexical order, committing each patch in work/.
# $1: optional four-digit limit (stop after that patch)
# $2: upstream SHA recorded in work/.upbox-state on failure
apply_patches() {
    local upto=${1:-} sha=${2:-} patch name
    shopt -s nullglob
    local patches=("$PATCH_DIR"/*.patch)
    shopt -u nullglob

    (( ${#patches[@]} > 0 )) || fail "no patches found in $PATCH_DIR"
    if [[ -n $upto ]]; then
        [[ $upto =~ ^[0-9]{4}$ ]] || fail "--upto wants a four-digit patch number: $upto"
        local match=0 candidate
        for candidate in "${patches[@]}"; do
            [[ $(basename -- "$candidate") == "$upto"-*.patch ]] && match=1
        done
        (( match == 1 )) || fail "no patch with number $upto"
    fi

    for patch in "${patches[@]}"; do
        name=$(basename -- "$patch")
        if ! git -C "$WORK_DIR" apply --3way --whitespace=nowarn "$patch"; then
            printf 'patch=%s\nupstream=%s\n' "$name" "$sha" >"$STATE_FILE"
            say "FAIL: $name"
            return 1
        fi
        commit_work_patch "$name"
        say "PASS: $name"
        if [[ -n $upto && ${name%%-*} == "$upto" ]]; then
            break
        fi
    done

    return 0
}

# Refuse to treat unresolved conflict markers as a patch.
check_conflict_markers() {
    local path markers
    while IFS= read -r path; do
        [[ -n $path && -f $WORK_DIR/$path ]] || continue
        if markers=$(grep -nE '^(<<<<<<< |>>>>>>> )' "$WORK_DIR/$path"); then
            printf '%s\n' "$markers" >&2
            fail "conflict markers remain in $path"
        fi
    done < <(git -C "$WORK_DIR" diff --name-only HEAD --)
}
