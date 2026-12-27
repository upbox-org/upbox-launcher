#!/usr/bin/env bash
# Build out/dummyapps/upbox-dummy-wallpaper.apk, a test app for emulators that
# sets the home wallpaper to one solid colour, or back to the system default:
#   am start -W -n org.upbox.dummy.wallpaper/.ColorActivity --es color '#FF00FF'
#   am start -W -n org.upbox.dummy.wallpaper/.ColorActivity --es color default
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
APK="$OUT_DIR/dummyapps/upbox-dummy-wallpaper.apk"

fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

[[ ! -s $APK ]] || { printf '%s\n' "$APK"; exit 0; }

SDK_DIR=${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}
if [[ -z $SDK_DIR ]]; then
    SDK_DIR=$(sed -n 's/^sdk\.dir=//p' "$ROOT_DIR/work/local.properties" 2>/dev/null | head -n1)
fi
[[ -d $SDK_DIR ]] || fail "Android SDK not found (set ANDROID_SDK_ROOT)"
KEYSTORE=$HOME/.android/debug.keystore
[[ -f $KEYSTORE ]] || fail "debug keystore missing; run scripts/emu.sh dummyapps once"

tool() {
    find "$SDK_DIR/build-tools" -maxdepth 2 -name "$1" -type f | sort -V | tail -n1
}
android_jar=$(find "$SDK_DIR/platforms" -maxdepth 2 -name android.jar | sort -V | tail -n1)

mkdir -p "$OUT_DIR/dummyapps"
build=$(mktemp -d)
trap 'rm -rf -- "$build"' EXIT

cat >"$build/ColorActivity.java" <<'EOF'
package org.upbox.dummy.wallpaper;

import android.app.Activity;
import android.app.WallpaperManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;

public class ColorActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        String color = getIntent().getStringExtra("color");
        WallpaperManager manager = WallpaperManager.getInstance(this);
        try {
            if ("default".equals(color)) {
                manager.clear();
            } else {
                Bitmap bitmap = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.parseColor(color));
                manager.setBitmap(bitmap, null, false, WallpaperManager.FLAG_SYSTEM);
            }
        } catch (java.io.IOException e) {
            throw new RuntimeException(e);
        }
        finishAndRemoveTask();
    }
}
EOF
cat >"$build/AndroidManifest.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.upbox.dummy.wallpaper">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />
    <uses-permission android:name="android.permission.SET_WALLPAPER" />
    <application android:allowBackup="false" android:label="Upbox Dummy Wallpaper">
        <activity
            android:name=".ColorActivity"
            android:excludeFromRecents="true"
            android:exported="true" />
    </application>
</manifest>
EOF

javac -source 8 -target 8 -Xlint:-options -classpath "$android_jar" -d "$build/classes" \
    "$build/ColorActivity.java" || fail "ColorActivity does not compile"
"$(tool d8)" --lib "$android_jar" --min-api 26 --output "$build" \
    "$build/classes/org/upbox/dummy/wallpaper/ColorActivity.class" || fail "d8 failed"
"$(tool aapt2)" link -o "$build/unsigned.apk" -I "$android_jar" \
    --manifest "$build/AndroidManifest.xml" || fail "aapt2 link failed"
(cd "$build" && zip -q unsigned.apk classes.dex) || fail "could not add classes.dex"
"$(tool zipalign)" -f 4 "$build/unsigned.apk" "$build/aligned.apk" || fail "zipalign failed"
"$(tool apksigner)" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
    --v4-signing-enabled false --out "$APK" "$build/aligned.apk" || fail "apksigner failed"
printf '%s\n' "$APK"
