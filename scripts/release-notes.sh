#!/usr/bin/env bash
# Generate release notes from commits since the previous release tag.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

export LC_ALL=C

SEMVER_RE='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-((0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)(\.(0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*))*))?(\+([0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*))?$'

usage() {
    cat <<'EOF'
Usage: scripts/release-notes.sh TAG

Prints Markdown release notes for TAG: commits since the previous reachable
v* tag, grouped into Features (feat), Fixes (fix), Documentation (docs) and
Other, plus the pinned Lawnchair and Fugueti commits.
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
    fail "usage: scripts/release-notes.sh TAG"
}

tag=$1
[[ $tag == v* ]] || fail "release tag must start with 'v': $tag"
[[ ${tag#v} =~ $SEMVER_RE ]] || fail "tag is not strict SemVer 2.0.0: $tag"

if git -C "$ROOT_DIR" rev-parse -q --verify "refs/tags/$tag" >/dev/null 2>&1; then
    end=$(git -C "$ROOT_DIR" rev-parse "${tag}^{commit}")
    previous=$(git -C "$ROOT_DIR" describe --tags --abbrev=0 --match 'v*' "${end}^" 2>/dev/null || true)
else
    end=$(git -C "$ROOT_DIR" rev-parse HEAD)
    previous=$(git -C "$ROOT_DIR" describe --tags --abbrev=0 --match 'v*' "$end" 2>/dev/null || true)
    if [[ $previous == "$tag" ]]; then
        previous=$(git -C "$ROOT_DIR" describe --tags --abbrev=0 --match 'v*' "${end}^" 2>/dev/null || true)
    fi
fi

if [[ -n $previous ]]; then
    range="$previous..$end"
else
    range=$end
fi

feat=()
fix=()
docs=()
other=()
while IFS=$'\t' read -r sha subject; do
    [[ -n $sha ]] || continue
    entry="- $sha $subject"
    if [[ $subject =~ ^feat(\([^\)]*\))?!?: ]]; then
        feat+=("$entry")
    elif [[ $subject =~ ^fix(\([^\)]*\))?!?: ]]; then
        fix+=("$entry")
    elif [[ $subject =~ ^docs(\([^\)]*\))?!?: ]]; then
        docs+=("$entry")
    else
        other+=("$entry")
    fi
done < <(git -C "$ROOT_DIR" log --no-merges --format='%h%x09%s' "$range")

emit_section() {
    local title=$1
    shift
    local entries=("$@")
    say "### $title"
    say
    if (( ${#entries[@]} == 0 )); then
        say "- None."
    else
        local entry
        for entry in "${entries[@]}"; do
            say "$entry"
        done
    fi
    say
}

lawnchair_sha=$(tr -d '[:space:]' < "$ROOT_DIR/upstream.lock")
fugueti_sha=$(tr -d '[:space:]' < "$ROOT_DIR/upstream-fugueti.lock")
[[ $lawnchair_sha =~ ^[0-9a-f]{40}$ ]] || fail "upstream.lock is invalid"
[[ $fugueti_sha =~ ^[0-9a-f]{40}$ ]] || fail "upstream-fugueti.lock is invalid"

say "## Changes"
say
emit_section "Features" "${feat[@]}"
emit_section "Fixes" "${fix[@]}"
emit_section "Documentation" "${docs[@]}"
emit_section "Other" "${other[@]}"

say "## Upstream"
say
say "- Lawnchair: [\`${lawnchair_sha:0:7}\`](https://github.com/LawnchairLauncher/lawnchair/commit/${lawnchair_sha}) (\`upstream.lock\`)"
say "- Fugueti reference: [\`${fugueti_sha:0:7}\`](https://github.com/fugueti/launcher/commit/${fugueti_sha}) (gestures and backup/restore, GPL-3.0-or-later; \`upstream-fugueti.lock\`)"
