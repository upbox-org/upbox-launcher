#!/usr/bin/env bash
# Validate a Wobblechair version/tag and derive Android version metadata.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

export LC_ALL=C

# Strict SemVer 2.0.0 (https://semver.org/#is-there-a-suggested-regular-expression-regex-to-check-a-semver-string).
SEMVER_RE='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-((0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)(\.(0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*))*))?(\+([0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*))?$'

usage() {
    cat <<'EOF'
Usage: scripts/release-version.sh [--version-file FILE] [TAG]

Validates VERSION (or --version-file) as strict SemVer 2.0.0. Without TAG
(local/dev build), VERSION may carry the pre-release suffix "-dev" (for
example 0.2.0-dev). Tag builds require TAG v<VERSION> and a VERSION without
"-dev". Prints key=value lines: tag, version_name, version_code and
prerelease.

versionCode = 1_700_000_000 + MAJOR * 10_000_000 + MINOR * 100_000
            + PATCH * 1_000 + RANK
  MAJOR 0-39, MINOR 0-99, PATCH 0-99
  RANK: dev = 100
        alpha.N = 200 + N
        beta.N  = 400 + N
        rc.N    = 600 + N
        stable  = 999
  N is 0-198. Any other pre-release label fails the build.
  Build metadata after "+" stays in versionName but does not affect
  versionCode. The maximum valid versionCode is 2,099,999,999.
EOF
}

check_range() {
    local name=$1 value=$2 max=$3
    if (( ${#value} > ${#max} )) ||
        { (( ${#value} == ${#max} )) && [[ $value > $max ]]; }; then
        fail "$name $value is out of range for versionCode (maximum $max)"
    fi
}

pre_rank() {
    local pre=$1 stage num base
    if [[ $pre == dev ]]; then
        printf '100\n'
        return 0
    fi
    if [[ $pre =~ ^(alpha|beta|rc)\.(0|[1-9][0-9]*)$ ]]; then
        stage=${BASH_REMATCH[1]}
        num=${BASH_REMATCH[2]}
        case $stage in
            alpha) base=200 ;;
            beta) base=400 ;;
            rc) base=600 ;;
        esac
        check_range "$stage pre-release number" "$num" 198
        printf '%d\n' $(( base + 10#$num ))
        return 0
    fi
    fail "unsupported pre-release label '$pre' (allowed: dev, alpha.N, beta.N, rc.N with N 0-198)"
}

version_file="$ROOT_DIR/VERSION"
tag=
tag_given=false
while (( $# > 0 )); do
    case $1 in
        --version-file)
            (( $# >= 2 )) || fail "--version-file needs a path"
            version_file=$2
            shift 2
            ;;
        -h | --help)
            usage
            exit 0
            ;;
        -*)
            fail "unknown option: $1"
            ;;
        *)
            [[ -z $tag ]] || fail "expected only one tag argument"
            tag=$1
            tag_given=true
            shift
            ;;
    esac
done

[[ -f $version_file ]] || fail "VERSION file not found: $version_file"
file_version=$(cat -- "$version_file")
if [[ $file_version == *$'\n'* || $file_version =~ [[:space:]] ]]; then
    fail "VERSION must contain a single SemVer version without whitespace: $version_file"
fi
[[ $file_version =~ $SEMVER_RE ]] || fail "VERSION is not strict SemVer: $file_version"

if [[ -z $tag ]]; then
    tag="v$file_version"
else
    [[ $tag == v* ]] || fail "release tag must start with 'v': $tag"
    tag_version=${tag#v}
    [[ $tag_version =~ $SEMVER_RE ]] || fail "tag is not strict SemVer 2.0.0: $tag"
    [[ $tag_version == "$file_version" ]] ||
        fail "tag $tag does not match VERSION ($file_version); expected v$file_version"
fi

version=${tag#v}
version_no_build=${version%%+*}
if [[ $version_no_build == *-* ]]; then
    core=${version_no_build%%-*}
    prerelease_text=${version_no_build#*-}
    prerelease=true
else
    core=$version_no_build
    prerelease_text=
    prerelease=false
fi
IFS=. read -r major minor patch <<<"$core"

if [[ $tag_given == true && $prerelease_text == dev ]]; then
    fail "tag builds require a VERSION without the -dev suffix: $tag"
fi

check_range "major version" "$major" 39
check_range "minor version" "$minor" 99
check_range "patch version" "$patch" 99

if [[ $prerelease == true ]]; then
    rank=$(pre_rank "$prerelease_text")
else
    rank=999
fi

version_code=$(( 1700000000 + 10#$major * 10000000 + 10#$minor * 100000 + 10#$patch * 1000 + rank ))
(( version_code >= 1700000000 && version_code < 2100000000 )) ||
    fail "derived versionCode $version_code is outside the valid range (1700000000-2099999999)"

say "tag=$tag"
say "version_name=$version"
say "version_code=$version_code"
say "prerelease=$prerelease"
