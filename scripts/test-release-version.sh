#!/usr/bin/env bash
# Shell tests for scripts/release-version.sh and the Wobblechair versionCode scheme.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
SCRIPT="$ROOT_DIR/scripts/release-version.sh"
tmpdir=$(mktemp -d)
trap 'rm -rf -- "$tmpdir"' EXIT

checks=0
checks_file="$tmpdir/VERSION"

die() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

run_version() {
    local version=$1 tag=${2:-}
    printf '%s\n' "$version" >"$checks_file"
    if [[ -n $tag ]]; then
        "$SCRIPT" --version-file "$checks_file" "$tag"
    else
        "$SCRIPT" --version-file "$checks_file"
    fi
}

check_valid() {
    local version=$1 expected_code=$2 expected_prerelease=$3 tag=${4:-}
    local output version_code version_name prerelease expected_name
    output=$(run_version "$version" "$tag") ||
        die "expected valid version '$version'${tag:+ (tag $tag)}"
    version_code=$(sed -n 's/^version_code=//p' <<<"$output")
    version_name=$(sed -n 's/^version_name=//p' <<<"$output")
    prerelease=$(sed -n 's/^prerelease=//p' <<<"$output")
    if [[ -n $tag ]]; then
        expected_name=${tag#v}
    else
        expected_name=$version
    fi
    [[ $version_name == "$expected_name" ]] ||
        die "$version: version_name=$version_name, expected $expected_name"
    [[ $version_code == "$expected_code" ]] ||
        die "$version: version_code=$version_code, expected $expected_code"
    [[ $prerelease == "$expected_prerelease" ]] ||
        die "$version: prerelease=$prerelease, expected $expected_prerelease"
    (( version_code >= 1700000000 && version_code < 2100000000 )) ||
        die "$version: version_code $version_code is outside 1700000000-2099999999"
    checks=$((checks + 1))
}

check_invalid() {
    local version=$1 tag=${2:-} output status=0
    if [[ -n $tag ]]; then
        output=$(run_version "$version" "$tag" 2>&1) || status=$?
    else
        output=$(run_version "$version" 2>&1) || status=$?
    fi
    (( status != 0 )) || die "expected invalid version '$version'${tag:+ (tag $tag)}: $output"
    checks=$((checks + 1))
}

code_of() {
    local version=$1 output
    output=$(run_version "$version")
    sed -n 's/^version_code=//p' <<<"$output"
}

# Formula table.
check_valid 0.1.0-dev 1700100100 true
check_valid 0.1.0-alpha.0 1700100200 true
check_valid 0.1.0-beta.1 1700100401 true
check_valid 0.1.0-rc.1 1700100601 true
check_valid 0.1.0 1700100999 false
check_valid 0.2.0-dev 1700200100 true
check_valid 39.99.99 2099999999 false

# Boundaries and channel maxima.
check_valid 0.0.0-dev 1700000100 true
check_valid 0.1.0-alpha.198 1700100398 true
check_valid 0.1.0-beta.198 1700100598 true
check_valid 0.1.0-rc.198 1700100798 true
check_valid 39.99.99-rc.198 2099999798 true
check_valid 39.99.99 2099999999 false

# Tag builds and the local dev suffix.
check_valid 0.1.0-beta.1 1700100401 true v0.1.0-beta.1
check_valid 0.1.0 1700100999 false v0.1.0

# Invalid ranges.
check_invalid 40.0.0
check_invalid 0.100.0
check_invalid 0.1.100
check_invalid 39.100.0

# Invalid or unsupported pre-release labels.
check_invalid 0.1.0-alpha
check_invalid 0.1.0-beta
check_invalid 0.1.0-rc
check_invalid 0.1.0-alpha.199
check_invalid 0.1.0-beta.199
check_invalid 0.1.0-rc.199
check_invalid 0.1.0-foo
check_invalid 0.1.0-1
check_invalid 0.1.0-dev.1
check_invalid 0.1.0-beta.2-dev
check_invalid 0.1.0-beta.01
check_invalid v0.1.0
check_invalid 0.1

# Tag validation.
check_invalid 0.1.0-beta.1 v0.1.0-beta.2
check_invalid 0.1.0-beta.1 0.1.0-beta.1
check_invalid 0.1.0-dev v0.1.0-dev
check_invalid 0.2.0-dev v0.2.0-dev

# Strictly increasing versionCode order.
previous=-1
for version in \
    0.1.0-dev \
    0.1.0-alpha.0 \
    0.1.0-alpha.1 \
    0.1.0-alpha.10 \
    0.1.0-alpha.198 \
    0.1.0-beta.0 \
    0.1.0-beta.1 \
    0.1.0-rc.1 \
    0.1.0-rc.198 \
    0.1.0 \
    0.1.1-dev \
    0.1.1 \
    0.1.99 \
    0.2.0-dev \
    0.2.0 \
    0.99.99 \
    1.0.0-dev \
    1.0.0 \
    39.99.99-rc.198 \
    39.99.99; do
    code=$(code_of "$version")
    (( code > previous )) ||
        die "ordering: $version has versionCode $code, previous was $previous"
    previous=$code
    checks=$((checks + 1))
done
(( previous == 2099999999 )) || die "ordering ended at $previous, expected 2099999999"

printf 'PASS: release-version tests (%d checks)\n' "$checks"
