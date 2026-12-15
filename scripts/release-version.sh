#!/usr/bin/env bash
# Validate a Wobblechair release tag against VERSION and derive Android version metadata.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

export LC_ALL=C

# Strict SemVer 2.0.0 (https://semver.org/#is-there-a-suggested-regular-expression-regex-to-check-a-semver-string).
SEMVER_RE='^(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(-((0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*)(\.(0|[1-9][0-9]*|[0-9]*[A-Za-z-][0-9A-Za-z-]*))*))?(\+([0-9A-Za-z-]+(\.[0-9A-Za-z-]+)*))?$'

usage() {
    cat <<'EOF'
Usage: scripts/release-version.sh [--version-file FILE] [TAG]

Validates TAG (default: v + the current VERSION file) as strict SemVer 2.0.0
and checks that TAG without its leading "v" matches VERSION. Prints key=value
lines: tag, version_name, version_code and prerelease.

versionCode = MAJOR * 100000000 + MINOR * 1000000 + PATCH * 10000 + PRE_RANK
  MAJOR 0-20, MINOR 0-99, PATCH 0-99
  stable PRE_RANK = 9999
  numeric N (0-998) = N + 1
  alpha / alpha.N = 1000 + N + 1 (alpha alone = 1000), N <= 998
  beta / beta.N = 2000 + N + 1 (beta alone = 2000), N <= 998
  rc / rc.N = 3000 + N + 1 (rc alone = 3000), N <= 998
  other prerelease = 4000 + FNV-1a-32(prerelease) mod 4999
Build metadata is kept in versionName but ignored by versionCode.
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
    if [[ $pre =~ ^(alpha|beta|rc)(\.(0|[1-9][0-9]*))?$ ]]; then
        stage=${BASH_REMATCH[1]}
        num=${BASH_REMATCH[3]:-}
        case $stage in
            alpha) base=1000 ;;
            beta) base=2000 ;;
            rc) base=3000 ;;
        esac
        if [[ -z $num ]]; then
            printf '%d\n' "$base"
        else
            check_range "$stage pre-release number" "$num" 998
            printf '%d\n' $(( base + 1 + 10#$num ))
        fi
        return 0
    fi
    if [[ $pre =~ ^(0|[1-9][0-9]*)$ ]]; then
        check_range "numeric pre-release identifier" "$pre" 998
        printf '%d\n' $(( 10#$pre + 1 ))
        return 0
    fi

    # Deterministic fallback for other valid SemVer pre-release strings.
    local h=2166136261 i char_code
    for (( i = 0; i < ${#pre}; i++ )); do
        printf -v char_code '%d' "'${pre:i:1}"
        h=$(( ((h ^ char_code) * 16777619) & 0xffffffff ))
    done
    printf '%d\n' $(( 4000 + (h % 4999) ))
}

version_file="$ROOT_DIR/VERSION"
tag=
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

check_range "major version" "$major" 20
check_range "minor version" "$minor" 99
check_range "patch version" "$patch" 99

if [[ $prerelease == true ]]; then
    rank=$(pre_rank "$prerelease_text")
else
    rank=9999
fi

version_code=$(( 10#$major * 100000000 + 10#$minor * 1000000 + 10#$patch * 10000 + rank ))
(( version_code > 0 && version_code <= 2100000000 )) ||
    fail "derived versionCode $version_code is outside the valid range"

say "tag=$tag"
say "version_name=$version"
say "version_code=$version_code"
say "prerelease=$prerelease"
