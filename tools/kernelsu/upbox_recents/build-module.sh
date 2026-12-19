#!/usr/bin/env bash
# Build the standalone KernelSU-Next upbox_recents module zip.
set -euo pipefail

SCRIPT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
ROOT_DIR=$(cd -- "$SCRIPT_DIR/../../.." && pwd)
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
MODULE_ZIP=${UPBOX_MODULE_ZIP:-"$OUT_DIR/upbox-recents-ksu-module.zip"}
EXPECTED_PACKAGE=app.lawnchair.upbox
RECENTS_COMPONENT="app.lawnchair.upbox/com.android.quickstep.RecentsActivity"

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
Usage: build-module.sh <wobblechair.apk>

Builds the reproducible standalone KernelSU-Next Recents module zip:
  out/upbox-recents-ksu-module.zip

The builder compiles and signs QuickSwitchOverlay.apk from overlay-src/,
derives module.prop version=v<versionName> and versionCode=<versionCode>
from the bundled Wobblechair APK without modifying the tracked module.prop,
generates the privapp permissions and hidden-API whitelist XMLs from the
requested permissions in <wobblechair.apk>, and bundles the APK as a
systemless priv-app. It uses only open-source Android SDK tools (aapt2,
apksigner), zip and unzip. No binaries are written into the source tree.

Environment overrides:
  ANDROID_SDK_ROOT, ANDROID_HOME  Android SDK path
  AAPT2, APKSIGNER, ANDROID_JAR  Explicit tool or platform android.jar paths
  UPBOX_KEYSTORE_PROPERTIES       Signing properties file
  UPBOX_OUT_DIR                   Output directory (default: <repo>/out)
  UPBOX_MODULE_ZIP                Module zip path (default: <out>/upbox-recents-ksu-module.zip)
EOF
}

case ${1:-} in
    -h | --help)
        usage
        exit 0
        ;;
    '')
        usage >&2
        fail "missing <wobblechair.apk> argument"
        ;;
esac
if [[ $# -ne 1 ]]; then
    usage >&2
    fail "expected exactly one argument: <wobblechair.apk>"
fi

apk_input=$1
[[ -f $apk_input ]] || fail "APK not found: $apk_input"
apk_input="$(cd -- "$(dirname -- "$apk_input")" && pwd)/$(basename -- "$apk_input")"

sdk=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
if [[ -z $sdk && -f $ROOT_DIR/work/local.properties ]]; then
    sdk=$(sed -n 's/^sdk\.dir=//p' "$ROOT_DIR/work/local.properties" | head -n 1)
fi

find_build_tool() {
    local name=$1
    local override=${2:-}
    if [[ -n $override && -x $override ]]; then
        printf '%s\n' "$override"
        return 0
    fi
    if command -v "$name" >/dev/null 2>&1; then
        command -v "$name"
        return 0
    fi
    if [[ -n $sdk && -d $sdk/build-tools ]]; then
        local found
        found=$(find "$sdk/build-tools" -maxdepth 2 -type f -name "$name" 2>/dev/null |
            sort -V | tail -n 1)
        if [[ -n $found && -x $found ]]; then
            printf '%s\n' "$found"
            return 0
        fi
    fi
    return 1
}

AAPT2=$(find_build_tool aapt2 "${AAPT2:-}") ||
    fail "aapt2 not found; set AAPT2 or ANDROID_SDK_ROOT"
APKSIGNER=$(find_build_tool apksigner "${APKSIGNER:-}") ||
    fail "apksigner not found; set APKSIGNER or ANDROID_SDK_ROOT"

if [[ -n ${ANDROID_JAR:-} && -f $ANDROID_JAR ]]; then
    android_jar=$ANDROID_JAR
elif [[ -n $sdk && -f $sdk/platforms/android-36/android.jar ]]; then
    android_jar=$sdk/platforms/android-36/android.jar
elif [[ -n $sdk && -d $sdk/platforms ]]; then
    android_jar=$(find "$sdk/platforms" -maxdepth 2 -type f -name android.jar \
        2>/dev/null | sort -V | tail -n 1)
    [[ -n $android_jar ]] ||
        fail "android.jar not found under $sdk/platforms; install an Android platform or set ANDROID_JAR"
else
    fail "Android SDK not found; set ANDROID_SDK_ROOT, ANDROID_HOME or ANDROID_JAR"
fi

command -v zip >/dev/null 2>&1 || fail "zip not found"
command -v unzip >/dev/null 2>&1 || fail "unzip not found"
command -v sha256sum >/dev/null 2>&1 || fail "sha256sum not found"

say "==> using aapt2: $AAPT2"
say "==> using apksigner: $APKSIGNER"
say "==> using android.jar: $android_jar"

mkdir -p -- "$OUT_DIR" "$(dirname -- "$MODULE_ZIP")"
build_dir=$(mktemp -d "${TMPDIR:-/tmp}/upbox-recents-build.XXXXXX")
cleanup() { rm -rf -- "$build_dir"; }
trap cleanup EXIT

# 1. Compile, link and sign the static RRO overlay.
overlay_src="$SCRIPT_DIR/overlay-src"
[[ -f $overlay_src/AndroidManifest.xml ]] ||
    fail "overlay manifest missing: $overlay_src/AndroidManifest.xml"
[[ -f $overlay_src/res/values/config.xml ]] ||
    fail "overlay config missing: $overlay_src/res/values/config.xml"
for module_script in customize.sh service.sh post-fs-data.sh action.sh status.sh; do
    [[ -f $SCRIPT_DIR/$module_script ]] ||
        fail "module script missing: $SCRIPT_DIR/$module_script"
done

"$AAPT2" compile --dir "$overlay_src/res" -o "$build_dir/overlay-res.zip" ||
    fail "aapt2 compile failed for overlay-src/res"
pass "overlay resources compiled"

"$AAPT2" link -o "$build_dir/QuickSwitchOverlay.unsigned.apk" \
    -I "$android_jar" --manifest "$overlay_src/AndroidManifest.xml" \
    "$build_dir/overlay-res.zip" ||
    fail "aapt2 link failed for QuickSwitchOverlay.apk"
pass "QuickSwitchOverlay.apk linked"

read_property() {
    local key=$1 file=$2 key_value value
    while IFS='=' read -r key_value value; do
        [[ $key_value == "$key" ]] || continue
        value=${value%$'\r'}
        printf '%s\n' "$value"
        return 0
    done <"$file"
    return 1
}

ks_props=${UPBOX_KEYSTORE_PROPERTIES:-"$HOME/.config/upbox-launcher/keystore.properties"}
if [[ ! -f $ks_props && -f $ROOT_DIR/work/keystore.properties ]]; then
    ks_props="$ROOT_DIR/work/keystore.properties"
fi

ks_file=
ks_pass=
key_alias=
key_pass=
if [[ -f $ks_props ]]; then
    ks_file=$(read_property storeFile "$ks_props") ||
        fail "storeFile missing in $ks_props"
    ks_pass=$(read_property storePassword "$ks_props") ||
        fail "storePassword missing in $ks_props"
    key_alias=$(read_property keyAlias "$ks_props") ||
        fail "keyAlias missing in $ks_props"
    key_pass=$(read_property keyPassword "$ks_props") ||
        fail "keyPassword missing in $ks_props"
    if [[ $ks_file != /* ]]; then
        ks_file="$(cd -- "$(dirname -- "$ks_props")" && pwd)/$ks_file"
    fi
    [[ -f $ks_file ]] || fail "keystore file not found: $ks_file"
    say "==> signing overlay with keystore from $ks_props"
elif [[ -f $HOME/.android/debug.keystore ]]; then
    ks_file="$HOME/.android/debug.keystore"
    ks_pass=android
    key_alias=androiddebugkey
    key_pass=android
    say "==> signing overlay with Android debug keystore"
else
    keytool=$(command -v keytool || true)
    [[ -n $keytool ]] ||
        fail "no signing keystore and keytool not found; set UPBOX_KEYSTORE_PROPERTIES"
    ks_file="$OUT_DIR/upbox-recents-overlay.keystore"
    if [[ ! -f $ks_file ]]; then
        "$keytool" -genkeypair -keystore "$ks_file" -storetype PKCS12 \
            -storepass android -keypass android -alias upbox-overlay \
            -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=upbox-org" \
            >/dev/null 2>&1 ||
            fail "failed to create local signing keystore $ks_file"
    fi
    ks_pass=android
    key_alias=upbox-overlay
    key_pass=android
    say "==> signing overlay with local keystore $ks_file"
fi

KS_PASS=$ks_pass KEY_PASS=$key_pass "$APKSIGNER" sign \
    --ks "$ks_file" \
    --ks-key-alias "$key_alias" \
    --ks-pass env:KS_PASS \
    --key-pass env:KEY_PASS \
    --min-sdk-version 26 \
    --v1-signing-enabled true \
    --v2-signing-enabled true \
    --v3-signing-enabled true \
    --v4-signing-enabled false \
    --out "$build_dir/QuickSwitchOverlay.apk" \
    "$build_dir/QuickSwitchOverlay.unsigned.apk" ||
    fail "apksigner sign failed"
"$APKSIGNER" verify --min-sdk-version 26 "$build_dir/QuickSwitchOverlay.apk" >/dev/null ||
    fail "apksigner verify failed for QuickSwitchOverlay.apk"
pass "QuickSwitchOverlay.apk signed and signature verified"

resources_dump=$("$AAPT2" dump resources "$build_dir/QuickSwitchOverlay.apk") ||
    fail "aapt2 dump resources failed for QuickSwitchOverlay.apk"
grep -Fq 'string/config_recentsComponentName' <<<"$resources_dump" ||
    fail "config_recentsComponentName missing from overlay resources"
grep -Fq "$RECENTS_COMPONENT" <<<"$resources_dump" ||
    fail "config_recentsComponentName does not match $RECENTS_COMPONENT"
pass "config_recentsComponentName verified: $RECENTS_COMPONENT"

manifest_dump=$("$AAPT2" dump xmltree "$build_dir/QuickSwitchOverlay.apk" \
    --file AndroidManifest.xml) ||
    fail "aapt2 dump xmltree failed for QuickSwitchOverlay.apk"
grep -Eq 'android:targetPackage[^=]*="android"' <<<"$manifest_dump" ||
    fail "overlay manifest targetPackage is not android"
grep -Eq 'android:isStatic[^=]*=true' <<<"$manifest_dump" ||
    fail "overlay manifest isStatic is not true"
grep -Eq 'android:priority[^=]*=9999' <<<"$manifest_dump" ||
    fail "overlay manifest priority is not 9999"
pass "overlay manifest verified: targetPackage=android, isStatic=true, priority=9999"

# 2. Extract permissions and generate partition XMLs for the system_ext layout.
perms_dump=$("$AAPT2" dump permissions "$apk_input") ||
    fail "aapt2 dump permissions failed for $apk_input"
package_name=$(sed -n 's/^package: //p' <<<"$perms_dump" | head -n 1)
[[ $package_name == "$EXPECTED_PACKAGE" ]] ||
    fail "APK package is '$package_name', expected '$EXPECTED_PACKAGE'"
pass "APK package verified: $package_name"

# 2b. Derive module.prop versionName and versionCode from the bundled APK.
badging_dump=$("$AAPT2" dump badging "$apk_input") ||
    fail "aapt2 dump badging failed for $apk_input"
package_badging=$(grep -m1 '^package: ' <<<"$badging_dump" || true)
[[ -n $package_badging ]] ||
    fail "aapt2 dump badging found no package line in $apk_input"
apk_version_code=$(sed -n "s/.* versionCode='\([^']*\)'.*/\1/p" \
    <<<"$package_badging" | head -n 1)
apk_version_name=$(sed -n "s/.* versionName='\([^']*\)'.*/\1/p" \
    <<<"$package_badging" | head -n 1)
[[ -n $apk_version_name ]] ||
    fail "APK versionName is missing or empty in $apk_input"
[[ $apk_version_name =~ ^[^[:space:]]+$ ]] ||
    fail "APK versionName contains whitespace or newlines: '$apk_version_name'"
[[ -n $apk_version_code ]] ||
    fail "APK versionCode is missing or empty in $apk_input"
[[ $apk_version_code =~ ^[0-9]+$ ]] ||
    fail "APK versionCode is not an integer: '$apk_version_code'"
[[ $apk_version_code =~ ^0*[1-9][0-9]*$ ]] ||
    fail "APK versionCode must be a positive integer: '$apk_version_code'"
[[ ${#apk_version_code} -le 10 ]] ||
    fail "APK versionCode exceeds the 32-bit range: '$apk_version_code'"
apk_version_code=$((10#$apk_version_code))
(( apk_version_code <= 2147483647 )) ||
    fail "APK versionCode exceeds the signed 32-bit maximum: $apk_version_code"
pass "APK version derived: versionName=$apk_version_name versionCode=$apk_version_code"

perm_lines=$(awk -F"'" '/^uses-permission: name=/{print $2}' <<<"$perms_dump" |
    LC_ALL=C sort -u)
perm_count=$(grep -c . <<<"$perm_lines" || true)
[[ $perm_count -gt 0 ]] || fail "no uses-permission entries found in $apk_input"
if grep -Evq '^[A-Za-z0-9_.]+$' <<<"$perm_lines"; then
    fail "unexpected permission name in aapt2 output"
fi
grep -Fxq 'android.permission.MANAGE_ACTIVITY_TASKS' <<<"$perm_lines" ||
    fail "APK does not request android.permission.MANAGE_ACTIVITY_TASKS"
pass "extracted $perm_count requested permissions (includes MANAGE_ACTIVITY_TASKS)"

stage="$build_dir/module"
mkdir -p "$stage/META-INF/com/google/android" \
    "$stage/system/system_ext/priv-app/Wobblechair" \
    "$stage/system/system_ext/etc/permissions" \
    "$stage/system/system_ext/etc/sysconfig"

{
    while IFS= read -r module_prop_line || [[ -n $module_prop_line ]]; do
        case "$module_prop_line" in
            version=*)
                printf 'version=v%s\n' "$apk_version_name"
                ;;
            versionCode=*)
                printf 'versionCode=%s\n' "$apk_version_code"
                ;;
            *)
                printf '%s\n' "$module_prop_line"
                ;;
        esac
    done <"$SCRIPT_DIR/module.prop"
} >"$stage/module.prop"
[[ $(grep -c '^version=' "$stage/module.prop" || true) -eq 1 ]] ||
    fail "staged module.prop must contain exactly one version= line"
[[ $(grep -c '^versionCode=' "$stage/module.prop" || true) -eq 1 ]] ||
    fail "staged module.prop must contain exactly one versionCode= line"
grep -Fxq "version=v$apk_version_name" "$stage/module.prop" ||
    fail "staged module.prop missing APK-derived version=v$apk_version_name"
grep -Fxq "versionCode=$apk_version_code" "$stage/module.prop" ||
    fail "staged module.prop missing APK-derived versionCode=$apk_version_code"
pass "staged module.prop generated with APK version: version=v$apk_version_name versionCode=$apk_version_code"
cp -- "$SCRIPT_DIR/post-fs-data.sh" "$stage/post-fs-data.sh"
cp -- "$SCRIPT_DIR/customize.sh" "$stage/customize.sh"
cp -- "$SCRIPT_DIR/service.sh" "$stage/service.sh"
cp -- "$SCRIPT_DIR/action.sh" "$stage/action.sh"
cp -- "$SCRIPT_DIR/status.sh" "$stage/status.sh"
cp -- "$build_dir/QuickSwitchOverlay.apk" "$stage/QuickSwitchOverlay.apk"
cp -- "$apk_input" "$stage/system/system_ext/priv-app/Wobblechair/Wobblechair.apk"

priv_xml="$stage/system/system_ext/etc/permissions/privapp-permissions-$EXPECTED_PACKAGE.xml"
{
    printf '%s\n' '<?xml version="1.0" encoding="utf-8"?>'
    printf '%s\n' '<permissions>'
    printf '    <privapp-permissions package="%s">\n' "$EXPECTED_PACKAGE"
    while IFS= read -r perm; do
        [[ -n $perm ]] || continue
        printf '        <permission name="%s"/>\n' "$perm"
    done <<<"$perm_lines"
    printf '%s\n' '    </privapp-permissions>'
    printf '%s\n' '</permissions>'
} >"$priv_xml"

hidden_xml="$stage/system/system_ext/etc/sysconfig/hiddenapi-package-whitelist-$EXPECTED_PACKAGE.xml"
cat >"$hidden_xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<config>
    <hidden-api-whitelisted-app package="$EXPECTED_PACKAGE"/>
</config>
EOF

grep -Fq "<privapp-permissions package=\"$EXPECTED_PACKAGE\">" "$priv_xml" ||
    fail "privapp permissions XML package mismatch"
xml_perm_count=$(grep -c '<permission name=' "$priv_xml" || true)
[[ $xml_perm_count -eq $perm_count ]] ||
    fail "privapp permissions XML has $xml_perm_count entries, expected $perm_count"
grep -Fq '<permission name="android.permission.MANAGE_ACTIVITY_TASKS"/>' "$priv_xml" ||
    fail "privapp permissions XML is missing MANAGE_ACTIVITY_TASKS"
pass "privapp permissions XML generated: $perm_count permissions"
grep -Fq "<hidden-api-whitelisted-app package=\"$EXPECTED_PACKAGE\"/>" "$hidden_xml" ||
    fail "hidden API whitelist XML package mismatch"
pass "hidden API whitelist XML generated for $EXPECTED_PACKAGE"

cat >"$stage/META-INF/com/google/android/update-binary" <<'EOF'
#!/sbin/sh
# Magisk / KernelSU-Next compatible module installer wrapper.
umask 022
OUTFD=${2:-1}
ZIPFILE=${3:-}
ui_print() { echo "$1"; }

if [ -f /data/adb/magisk/util_functions.sh ]; then
    . /data/adb/magisk/util_functions.sh
    install_module
    exit 0
fi

# KernelSU-Next extracts the module archive itself; handle MODPATH only if
# this script is invoked directly with an extraction directory.
if [ -n "${MODPATH:-}" ] && [ -n "$ZIPFILE" ]; then
    unzip -o "$ZIPFILE" -d "$MODPATH" >/dev/null 2>&1 || true
    chmod 0755 "$MODPATH/post-fs-data.sh" "$MODPATH/service.sh" \
        "$MODPATH/customize.sh" "$MODPATH/action.sh" \
        "$MODPATH/META-INF/com/google/android/update-binary" 2>/dev/null || true
fi
ui_print "- upbox_recents installed"
exit 0
EOF
chmod 0755 "$stage/META-INF/com/google/android/update-binary"
cat >"$stage/META-INF/com/google/android/updater-script" <<'EOF'
#MAGISK
EOF

# 3. Package deterministically and verify the archive.
find "$stage" -type d -exec chmod 0755 {} +
find "$stage" -type f -exec chmod 0644 {} +
chmod 0755 "$stage/post-fs-data.sh" "$stage/service.sh" "$stage/customize.sh" \
    "$stage/action.sh" "$stage/META-INF/com/google/android/update-binary"
TZ=UTC find "$stage" -exec touch -t 198001010000.00 {} +

tmp_zip="$build_dir/upbox-recents-ksu-module.zip"
(
    cd "$stage"
    find . -type f | sed 's|^\./||' | LC_ALL=C sort |
        TZ=UTC zip -X -9 -q "$tmp_zip" -@
)

unzip -tq "$tmp_zip" >/dev/null || fail "zip integrity check failed"
pass "module zip integrity verified"
mv -f -- "$tmp_zip" "$MODULE_ZIP"

zip_listing=$(unzip -Z1 "$MODULE_ZIP") || fail "unzip -Z1 failed"
if grep -Eq '(^|/)product/overlay' <<<"$zip_listing"; then
    fail "forbidden product/overlay entry found inside literal zip paths"
fi
pass "no system/product/overlay entry in module zip"

required_entries=(
    module.prop
    post-fs-data.sh
    customize.sh
    service.sh
    action.sh
    status.sh
    QuickSwitchOverlay.apk
    system/system_ext/priv-app/Wobblechair/Wobblechair.apk
    "system/system_ext/etc/permissions/privapp-permissions-$EXPECTED_PACKAGE.xml"
    "system/system_ext/etc/sysconfig/hiddenapi-package-whitelist-$EXPECTED_PACKAGE.xml"
    META-INF/com/google/android/update-binary
    META-INF/com/google/android/updater-script
)
missing=0
for entry in "${required_entries[@]}"; do
    if ! grep -Fxq "$entry" <<<"$zip_listing"; then
        printf 'FAIL: missing zip entry: %s\n' "$entry" >&2
        missing=1
    fi
done
[[ $missing -eq 0 ]] || fail "module zip is missing required entries"
pass "all required module entries present"

zip_module_prop=$(unzip -p "$MODULE_ZIP" module.prop) ||
    fail "unzip failed to read module.prop from $MODULE_ZIP"
grep -Fxq "version=v$apk_version_name" <<<"$zip_module_prop" ||
    fail "module.prop inside zip lacks version=v$apk_version_name"
grep -Fxq "versionCode=$apk_version_code" <<<"$zip_module_prop" ||
    fail "module.prop inside zip lacks versionCode=$apk_version_code"
zip_prop_sha=$(unzip -p "$MODULE_ZIP" module.prop | sha256sum |
    awk '{print $1}')
stage_prop_sha=$(sha256sum "$stage/module.prop" | awk '{print $1}')
[[ $zip_prop_sha == "$stage_prop_sha" ]] ||
    fail "module.prop inside zip differs from staged APK-derived module.prop"
pass "module.prop inside zip verified: version=v$apk_version_name versionCode=$apk_version_code"

zip_overlay_sha=$(unzip -p "$MODULE_ZIP" QuickSwitchOverlay.apk | sha256sum |
    awk '{print $1}')
signed_overlay_sha=$(sha256sum "$build_dir/QuickSwitchOverlay.apk" |
    awk '{print $1}')
[[ $zip_overlay_sha == "$signed_overlay_sha" ]] ||
    fail "QuickSwitchOverlay.apk inside zip differs from verified signed overlay"
unzip -p "$MODULE_ZIP" QuickSwitchOverlay.apk >"$build_dir/zip-overlay.apk"
zip_resources=$("$AAPT2" dump resources "$build_dir/zip-overlay.apk") ||
    fail "aapt2 dump resources failed for overlay inside zip"
grep -Fq "$RECENTS_COMPONENT" <<<"$zip_resources" ||
    fail "config_recentsComponentName verification failed inside zip"
pass "QuickSwitchOverlay.apk verified from module zip"

for script_entry in customize.sh service.sh post-fs-data.sh action.sh status.sh; do
    zip_script_sha=$(unzip -p "$MODULE_ZIP" "$script_entry" | sha256sum |
        awk '{print $1}')
    src_script_sha=$(sha256sum "$SCRIPT_DIR/$script_entry" | awk '{print $1}')
    [[ $zip_script_sha == "$src_script_sha" ]] ||
        fail "$script_entry inside zip differs from verified source"
done
pass "customize.sh, service.sh, post-fs-data.sh, action.sh and status.sh verified from module zip"

say "==> module contents:"
unzip -l "$MODULE_ZIP"
say "==> module SHA-256: $(sha256sum "$MODULE_ZIP" | awk '{print $1}')"
pass "module written to $MODULE_ZIP"
