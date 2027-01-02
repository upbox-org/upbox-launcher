#!/usr/bin/env bash
# Build out/dummyapps/upbox-dummy-widget.apk, a test app for emulators with one
# resizable widget that shows its id, its size options and how often it was tapped.
# Its activity asks the launcher to pin the widget (requestPinAppWidget):
#   am start -W -n org.upbox.dummy.widget/.PinActivity --ez pin true
# scripts/pin_widget_check.py drives it.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
OUT_DIR=${UPBOX_OUT_DIR:-"$ROOT_DIR/out"}
APK="$OUT_DIR/dummyapps/upbox-dummy-widget.apk"

fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

if [[ -s $APK && $APK -nt ${BASH_SOURCE[0]} ]]; then
    printf '%s\n' "$APK"
    exit 0
fi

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
mkdir -p "$build/src" "$build/classes" "$build/res/xml" "$build/res/layout" "$build/res/drawable"

cat >"$build/src/PinActivity.java" <<'EOF'
package org.upbox.dummy.widget;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class PinActivity extends Activity {
    private boolean mPin;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText("Tap to pin the widget");
        text.setTextSize(24);
        text.setGravity(Gravity.CENTER);
        text.setOnClickListener(v -> pin());
        setContentView(text);
        mPin = state == null && getIntent().getBooleanExtra("pin", false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mPin) {
            mPin = false;
            pin();
        }
    }

    private void pin() {
        AppWidgetManager.getInstance(this).requestPinAppWidget(
                new ComponentName(this, SizeWidget.class), null, null);
    }
}
EOF
cat >"$build/src/SizeWidget.java" <<'EOF'
package org.upbox.dummy.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.RemoteViews;

public class SizeWidget extends AppWidgetProvider {
    private static final String ACTION_TAP = "org.upbox.dummy.widget.TAP";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (ACTION_TAP.equals(intent.getAction())) {
            int id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0);
            SharedPreferences taps = context.getSharedPreferences("taps", 0);
            taps.edit().putInt("" + id, taps.getInt("" + id, 0) + 1).commit();
            show(context, AppWidgetManager.getInstance(context), id, "tap");
            return;
        }
        super.onReceive(context, intent);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        for (int id : ids) {
            show(context, manager, id, "update");
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(
            Context context, AppWidgetManager manager, int id, Bundle options) {
        show(context, manager, id, "options");
    }

    private static void show(Context context, AppWidgetManager manager, int id, String reason) {
        Bundle options = manager.getAppWidgetOptions(id);
        String size = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) + "x"
                + options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT);
        int taps = context.getSharedPreferences("taps", 0).getInt("" + id, 0);
        Log.i("UpboxDummyWidget", reason + " id=" + id + " size=" + size + " taps=" + taps);
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget);
        views.setTextViewText(R.id.text, "Widget " + id + " size " + size + " taps " + taps);
        Intent tap = new Intent(context, SizeWidget.class).setAction(ACTION_TAP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        views.setOnClickPendingIntent(R.id.text, PendingIntent.getBroadcast(context, id, tap,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        manager.updateAppWidget(id, views);
    }
}
EOF
cat >"$build/res/xml/size_widget.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<appwidget-provider xmlns:android="http://schemas.android.com/apk/res/android"
    android:initialLayout="@layout/widget"
    android:minWidth="230dp"
    android:minHeight="110dp"
    android:minResizeWidth="60dp"
    android:minResizeHeight="60dp"
    android:resizeMode="horizontal|vertical"
    android:widgetCategory="home_screen" />
EOF
cat >"$build/res/layout/widget.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<TextView xmlns:android="http://schemas.android.com/apk/res/android"
    android:id="@+id/text"
    android:layout_width="match_parent"
    android:layout_height="match_parent"
    android:background="#FF00695C"
    android:gravity="center"
    android:text="Widget without an update"
    android:textColor="#FFFFFFFF"
    android:textSize="18sp" />
EOF
cat >"$build/res/drawable/icon.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="48dp"
    android:height="48dp"
    android:viewportWidth="48"
    android:viewportHeight="48">
    <path
        android:fillColor="#FF00695C"
        android:pathData="M6,14H42V34H6Z" />
</vector>
EOF
cat >"$build/AndroidManifest.xml" <<'EOF'
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="org.upbox.dummy.widget">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />
    <application
        android:allowBackup="false"
        android:icon="@drawable/icon"
        android:label="Upbox Dummy Widget">
        <activity
            android:name=".PinActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <receiver
            android:name=".SizeWidget"
            android:exported="true">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/size_widget" />
        </receiver>
    </application>
</manifest>
EOF

"$(tool aapt2)" compile --dir "$build/res" -o "$build/res.zip" || fail "aapt2 compile failed"
"$(tool aapt2)" link -o "$build/unsigned.apk" -I "$android_jar" --java "$build/src" \
    --manifest "$build/AndroidManifest.xml" "$build/res.zip" || fail "aapt2 link failed"
find "$build/src" -name '*.java' -print0 | xargs -0 javac -source 8 -target 8 -Xlint:-options \
    -classpath "$android_jar" -d "$build/classes" || fail "the widget app does not compile"
find "$build/classes" -name '*.class' -print0 | xargs -0 "$(tool d8)" --lib "$android_jar" \
    --min-api 26 --output "$build" || fail "d8 failed"
(cd "$build" && zip -q unsigned.apk classes.dex) || fail "could not add classes.dex"
"$(tool zipalign)" -f 4 "$build/unsigned.apk" "$build/aligned.apk" || fail "zipalign failed"
"$(tool apksigner)" sign --ks "$KEYSTORE" --ks-pass pass:android --key-pass pass:android \
    --v4-signing-enabled false --out "$APK" "$build/aligned.apk" || fail "apksigner failed"
printf '%s\n' "$APK"
