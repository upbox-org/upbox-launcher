#!/usr/bin/env bash
# Apply the overlay and build the signed GitHub release APK into out/.
set -euo pipefail

# shellcheck disable=SC1091
source "$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)/common.sh"

OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
release_tag=${UPBOX_RELEASE_TAG:-}

version_args=()
if [[ -n $release_tag ]]; then
    version_args+=("$release_tag")
fi
version_info=$("$ROOT_DIR/scripts/release-version.sh" "${version_args[@]}")
version_name=
version_code=
while IFS='=' read -r key value; do
    case $key in
        version_name) version_name=$value ;;
        version_code) version_code=$value ;;
    esac
done <<<"$version_info"
[[ -n $version_name && $version_code =~ ^[0-9]+$ ]] ||
    fail "release-version.sh returned incomplete version metadata"
export UPBOX_VERSION_NAME=$version_name
export UPBOX_VERSION_CODE=$version_code
say "==> version $version_name (versionCode $version_code)"

"$ROOT_DIR/scripts/apply.sh"
sha=$(read_lock)
short_sha=${sha:0:7}

if [[ ! -f $WORK_DIR/keystore.properties ]]; then
    fail "no keystore.properties in work/; a release build must be signed (see README)"
fi

sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [[ -z $sdk && -f $WORK_DIR/local.properties ]]; then
    sdk=$(sed -n 's/^sdk\.dir=//p' "$WORK_DIR/local.properties" | head -n1)
fi
[[ -n $sdk && -d $sdk ]] || fail "Android SDK not found; set ANDROID_HOME or ANDROID_SDK_ROOT"
export ANDROID_HOME=$sdk
export ANDROID_SDK_ROOT=$sdk

task=${UPBOX_BUILD_TASK:-assembleLawnWithQuickstepGithubRelease}
mkdir -p "$OUT_DIR"

say "==> building $task (upstream ${short_sha}, max 2 workers)"
(
    cd "$WORK_DIR"
    ./gradlew --max-workers=2 --console=plain "$task"
)

apk_dir="$WORK_DIR/build/outputs/apk/lawnWithQuickstepGithub/release"
apk=$(find "$apk_dir" -maxdepth 1 -type f -name '*.apk' 2>/dev/null | head -n1)
[[ -n $apk ]] || fail "release APK not found in $apk_dir"
python3 "$ROOT_DIR/scripts/check-r8-names.py" "$apk" ||
    fail "R8 renamed classes that arrive by name; see overlay/upbox/proguard-upbox.pro"

if [[ -n $release_tag ]]; then
    dest="$OUT_DIR/wobblechair-${release_tag}.apk"
else
    dest="$OUT_DIR/upbox-${short_sha}.apk"
fi
cp -- "$apk" "$dest"

apksigner=$(find "$sdk/build-tools" -maxdepth 2 -type f -name apksigner 2>/dev/null |
    sort -V | tail -n1)
[[ -n $apksigner ]] || fail "apksigner not found in $sdk/build-tools"

cert_sha256=$("$apksigner" verify --print-certs "$dest" 2>/dev/null |
    sed -n 's/.*certificate SHA-256 digest: \([0-9a-fA-F]\{64\}\)$/\1/p' | head -n1)
[[ -n $cert_sha256 ]] || fail "APK signature could not be verified"

if [[ -n $release_tag ]]; then
    (
        cd -- "$OUT_DIR"
        sha256sum -- "$(basename -- "$dest")" >"$(basename -- "$dest").sha256"
    )
    say "PASS: checksum written to ${dest}.sha256"
fi

say "PASS: APK written to $dest"
say "==> signer certificate SHA-256: $cert_sha256"
