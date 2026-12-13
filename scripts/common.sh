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
LOCK_FILE="$ROOT_DIR/upstream.lock"
KEYSTORE_PROPERTIES=${UPBOX_KEYSTORE_PROPERTIES:-"$HOME/.config/upbox-launcher/keystore.properties"}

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

# Apply every patch in lexical order, reporting PASS/FAIL per patch.
apply_patches() {
    local failed=0 patch name
    shopt -s nullglob
    local patches=("$PATCH_DIR"/*.patch)
    shopt -u nullglob

    if (( ${#patches[@]} == 0 )); then
        fail "no patches found in $PATCH_DIR"
    fi

    for patch in "${patches[@]}"; do
        name=$(basename -- "$patch")
        if git -C "$WORK_DIR" apply --3way --whitespace=nowarn "$patch"; then
            say "PASS: $name"
        else
            say "FAIL: $name"
            failed=1
        fi
    done
    return "$failed"
}
