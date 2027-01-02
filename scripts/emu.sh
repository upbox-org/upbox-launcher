#!/usr/bin/env bash
# Headless-Android-Emulator für visuelle UI-Prüfungen (README, Abschnitt "Emulator").
# Nur Benutzerinstallation: SDK und AVD liegen unter $HOME, es wird kein sudo benötigt.
set -euo pipefail

ROOT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)

AVD_NAME=${UPBOX_AVD:-upbox-test}
AVD_PORT=${UPBOX_AVD_PORT:-5554}
SERIAL="emulator-$AVD_PORT"
BOOT_TIMEOUT=${UPBOX_BOOT_TIMEOUT:-300}

OUT_DIR="$ROOT_DIR/out"
SCREEN_DIR="$OUT_DIR/screens"
EMU_LOG="$OUT_DIR/emulator.log"
BOOT_LOG="$OUT_DIR/emulator-boot.log"
PID_FILE="$OUT_DIR/emulator.pid"

say() { printf '%s\n' "$*"; }
pass() { printf 'PASS: %s\n' "$*"; }
warn() { printf 'WARN: %s\n' "$*" >&2; }
fail() {
    printf 'FAIL: %s\n' "$*" >&2
    exit 1
}

usage() {
    cat <<'EOF'
usage: scripts/emu.sh <command>

  create-avd [name] [image]
                  Neues AVD anlegen (Standard: UPBOX_AVD, Pixel-7-Profil,
                  google_apis-Image) und die Test-Einstellungen schreiben.
  start           Emulator headless starten und auf sys.boot_completed warten
  stop            Emulator sauber beenden, Reste dieses AVD aufräumen
  install <apk>   APK installieren, als Standard-Home setzen, HOME drücken
  workprofile     Verwaltetes Arbeitsprofil anlegen (falls nötig), Test-APK installieren
                  (optional: scripts/emu.sh workprofile <apk>) und Tabs prüfen
  dummyapps <n> [--work <m>]
                  n minimale Test-APKs in user 0 und m in das Arbeitsprofil
                  installieren (eigene Namen/Farben, lokal mit den Build-Tools
                  gebaut, kein Netzwerk)
  shot <name>     Screenshot nach out/screens/<name>.png
  drawer          App-Drawer öffnen (Wischgeste)
  home            HOME drücken
  settings        Launcher-Einstellungen öffnen
  status          Zustand, Launcher-Paket und -Version ausgeben
EOF
}

sdk_root() {
    local candidate
    for candidate in "${ANDROID_SDK_ROOT:-}" "${ANDROID_HOME:-}"; do
        if [[ -n $candidate && -d $candidate ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    for candidate in \
        "$ROOT_DIR/work/local.properties" \
        "$ROOT_DIR/local.properties"; do
        if [[ -f $candidate ]]; then
            candidate=$(sed -n 's/^sdk\.dir=//p' "$candidate" | head -n1)
            if [[ -n $candidate && -d $candidate ]]; then
                printf '%s\n' "$candidate"
                return 0
            fi
        fi
    done
    for candidate in "$HOME/Android/Sdk" "$HOME/opt/android-sdk"; do
        if [[ -d $candidate ]]; then
            printf '%s\n' "$candidate"
            return 0
        fi
    done
    fail "Android SDK nicht gefunden (ANDROID_SDK_ROOT setzen)"
}

setup_tools() {
    SDK_DIR=$(sdk_root)
    ADB="$SDK_DIR/platform-tools/adb"
    EMU="$SDK_DIR/emulator/emulator"
    AAPT2=$(find "$SDK_DIR/build-tools" -maxdepth 2 -name aapt2 -type f 2>/dev/null | sort -V | tail -n1)
    [[ -x $ADB ]] || fail "adb fehlt: $ADB"
    [[ -x $EMU ]] || fail "emulator fehlt: $EMU (sdkmanager --install emulator)"
    [[ -n $AAPT2 ]] || fail "aapt2 fehlt in $SDK_DIR/build-tools"
    export ANDROID_SDK_ROOT=$SDK_DIR
    export ANDROID_HOME=$SDK_DIR
}

adb() { "$ADB" -s "$SERIAL" "$@"; }

ui_dump() {
    adb shell uiautomator dump /sdcard/upbox-ui.xml >/dev/null 2>&1 &&
        adb shell cat /sdcard/upbox-ui.xml 2>/dev/null
}

ui_has() {
    local xml
    xml=$(ui_dump) || return 1
    [[ $xml == *"$1"* ]]
}

ui_has_drawer_open() {
    # Locale-independent: the All Apps container/list and tab pager have
    # stable resource ids regardless of the emulator language.
    local xml
    xml=$(ui_dump) || return 1
    [[ $xml == *':id/apps_list_view"'* ||
        $xml == *':id/all_apps_tabs_view_pager"'* ||
        $xml == *':id/tab_personal"'* ]]
}

screen_size() {
    adb shell wm size 2>/dev/null | sed -n 's/^Physical size: \([0-9]\+\)x\([0-9]\+\).*/\1 \2/p' | tail -n1
}

emu_pids() {
    # Nur Prozesse dieses AVD (qemu trägt den AVD-Namen in der Kommandozeile).
    # Die Kommandozeile muss mit dem Programm beginnen: Eine Shell, die diesen Text nur
    # enthält, ist kein Emulator und darf nicht beendet werden.
    pgrep -f -- "^([^ ]*/)?qemu-system[^ ]* (.* )?-avd ${AVD_NAME}( |\$)" 2>/dev/null || true
}

is_running() {
    [[ -n $(emu_pids) ]]
}

is_booted() {
    [[ $(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r') == 1 ]]
}

require_running() {
    is_running || fail "Emulator $AVD_NAME läuft nicht (scripts/emu.sh start)"
    if ! is_booted; then
        fail "Emulator läuft, ist aber nicht vollständig gebootet"
    fi
}

wait_boot() {
    local deadline=$((SECONDS + BOOT_TIMEOUT))
    local state
    while ((SECONDS < deadline)); do
        state=$(adb get-state 2>/dev/null || true)
        if [[ $state == device ]] && is_booted; then
            return 0
        fi
        sleep 2
    done
    return 1
}

set_avd_config() {
    local file=$1 key=$2 value=$3
    if grep -q "^${key}=" "$file"; then
        sed -i "s|^${key}=.*|${key}=${value}|" "$file"
    else
        printf '%s=%s\n' "$key" "$value" >>"$file"
    fi
}

cmd_create_avd() {
    setup_tools
    local name=${1:-$AVD_NAME}
    local image=${2:-${UPBOX_SYSTEM_IMAGE:-system-images;android-36;google_apis;x86_64}}
    local avdmanager="$SDK_DIR/cmdline-tools/latest/bin/avdmanager"
    [[ -x $avdmanager ]] || fail "avdmanager fehlt: $avdmanager"
    [[ -d "$SDK_DIR/${image//;//}" ]] ||
        fail "System-Image $image ist nicht installiert (sdkmanager --install '$image')"
    [[ ! -e "$HOME/.android/avd/$name.ini" && ! -d "$HOME/.android/avd/$name.avd" ]] ||
        fail "AVD $name existiert bereits"

    say "==> lege AVD $name aus $image an"
    "$avdmanager" create avd -n "$name" -k "$image" -d pixel_7 </dev/null >/dev/null ||
        fail "avdmanager create avd fehlgeschlagen"

    local config="$HOME/.android/avd/$name.avd/config.ini"
    [[ -f $config ]] || fail "config.ini fehlt: $config"
    while IFS='=' read -r key value; do
        [[ -z ${key:-} || $key == \#* ]] && continue
        set_avd_config "$config" "$key" "$value"
    done <<'EOF'
hw.ramSize=4096M
hw.cpu.ncore=2
hw.gpu.enabled=yes
hw.gpu.mode=swiftshader_indirect
hw.keyboard=yes
disk.dataPartition.size=6G
fastboot.forceColdBoot=yes
fastboot.forceFastBoot=no
showDeviceFrame=no
hw.camera.back=none
EOF
    pass "AVD $name angelegt ($image)"
    say "==> Start: UPBOX_AVD=$name UPBOX_AVD_PORT=<port> scripts/emu.sh start"
}

cmd_start() {
    setup_tools
    mkdir -p "$OUT_DIR"
    if is_running; then
        if is_booted; then
            pass "Emulator $AVD_NAME läuft bereits und ist gebootet"
            return 0
        fi
        say "==> Emulator läuft bereits, warte auf Boot"
    else
        if [[ $(adb get-state 2>/dev/null || true) == device ]]; then
            fail "$SERIAL ist belegt, obwohl kein $AVD_NAME-Prozess läuft; anderen Port wählen (UPBOX_AVD_PORT)"
        fi
        say "==> starte $AVD_NAME (Port $AVD_PORT, headless)"
        : >"$BOOT_LOG"
        setsid nohup "$EMU" \
            -avd "$AVD_NAME" \
            -port "$AVD_PORT" \
            -no-window -no-audio -no-boot-anim \
            -no-snapshot-save -no-metrics \
            -gpu swiftshader_indirect \
            >>"$EMU_LOG" 2>&1 &
        printf '%s\n' "$!" >"$PID_FILE"
    fi

    local started=$SECONDS
    if ! wait_boot; then
        say "==> letzte Emulator-Ausgabe:"
        tail -n 40 "$EMU_LOG" >&2 || true
        fail "Boot nicht innerhalb von ${BOOT_TIMEOUT}s abgeschlossen"
    fi
    local boot_seconds=$((SECONDS - started))
    printf 'AVD=%s boot_seconds=%s date=%s\n' "$AVD_NAME" "$boot_seconds" "$(date -Is)" >>"$BOOT_LOG"
    # Direkt nach dem Boot kann noch FallbackHome bzw. ein System-Dialog vorne
    # liegen; erst wenn der Launcher den Fokus hat, sind Screenshots sinnvoll.
    local home_start=$SECONDS
    if wait_launcher_focus; then
        say "==> Startbildschirm bereit nach $((SECONDS - home_start))s"
    else
        warn "Startbildschirm nicht im Fokus"
    fi
    pass "$AVD_NAME gebootet in ${boot_seconds}s ($(adb shell getprop ro.build.version.release | tr -d '\r'), SDK $(adb shell getprop ro.build.version.sdk | tr -d '\r'))"
}

cmd_stop() {
    setup_tools
    local pids
    pids=$(emu_pids)
    if [[ -z $pids ]]; then
        if "$ADB" devices | grep -q "^${SERIAL}[[:space:]]"; then
            "$ADB" -s "$SERIAL" emu kill >/dev/null 2>&1 || true
        fi
        pass "kein laufender Emulator für $AVD_NAME"
        return 0
    fi
    if adb get-state >/dev/null 2>&1; then
        say "==> sauberes Herunterfahren über adb emu kill"
        adb emu kill >/dev/null 2>&1 || warn "adb emu kill ohne Antwort"
    fi
    local deadline=$((SECONDS + 60))
    while ((SECONDS < deadline)) && is_running; do
        sleep 1
    done
    pids=$(emu_pids)
    if [[ -n $pids ]]; then
        warn "Prozesse reagieren nicht, sende TERM: $pids"
        # shellcheck disable=SC2086
        kill -TERM $pids 2>/dev/null || true
        sleep 5
        pids=$(emu_pids)
        if [[ -n $pids ]]; then
            warn "sende KILL: $pids"
            # shellcheck disable=SC2086
            kill -KILL $pids 2>/dev/null || true
            sleep 2
        fi
    fi
    rm -f "$PID_FILE"
    is_running && fail "Emulator-Prozesse für $AVD_NAME laufen weiterhin"
    # AVD-Locks eines abgestürzten Laufs entfernen.
    find "$HOME/.android/avd/$AVD_NAME.avd" -maxdepth 1 -name '*.lock' -type d -exec rm -rf {} + 2>/dev/null || true
    pass "Emulator $AVD_NAME beendet"
}

apk_value() {
    local apk=$1 key=$2 value
    value=$("$AAPT2" dump badging "$apk" 2>/dev/null | sed -n "s/^${key}: name='\\([^']*\\)'.*/\\1/p" | head -n1)
    printf '%s\n' "$value"
}

cmd_install() {
    setup_tools
    require_running
    local apk=${1:-}
    [[ -n $apk ]] || fail "usage: scripts/emu.sh install <apk>"
    [[ -f $apk ]] || apk="$ROOT_DIR/$apk"
    [[ -f $apk ]] || fail "APK nicht gefunden: ${1:-}"

    local pkg activity home_activity resolve_pkg role_pkg
    pkg=$(apk_value "$apk" package)
    activity=$(apk_value "$apk" launchable-activity)
    [[ -n $pkg && -n $activity ]] || fail "Paket/Launcher-Activity nicht lesbar: $apk"

    say "==> installiere $(basename "$apk") ($pkg)"
    local out
    if ! out=$(adb install -r "$apk" 2>&1); then
        printf '%s\n' "$out" >&2
        fail "adb install fehlgeschlagen"
    fi

    say "==> setze Standard-Home"
    # Der Pixel Launcher des google_apis-Images beansprucht die HOME-Rolle nach
    # einem Kaltstart neu. Im Test-AVD wird er deaktiviert, damit die Rolle
    # dauerhaft beim installierten Launcher bleibt.
    local rival=com.google.android.apps.nexuslauncher
    if adb shell pm list packages -d 2>/dev/null | grep -qx "package:$rival"; then
        : # bereits deaktiviert
    elif adb shell pm list packages "$rival" 2>/dev/null | grep -qx "package:$rival"; then
        if adb shell pm disable-user --user 0 "$rival" >/dev/null 2>&1; then
            say "==> $rival deaktiviert"
        else
            warn "konnte $rival nicht deaktivieren"
        fi
    fi
    adb shell cmd package set-home-activity "$pkg/$activity" >/dev/null ||
        fail "set-home-activity fehlgeschlagen"
    adb shell input keyevent KEYCODE_HOME >/dev/null || true
    sleep 2

    home_activity=$(home_component)
    resolve_pkg=${home_activity%%/*}
    role_pkg=$(adb shell cmd role get-role-holders android.app.role.HOME 2>/dev/null |
        tr -d '\r' | head -n1)
    if [[ -n $role_pkg ]]; then
        [[ $role_pkg == "$pkg" ]] || fail "HOME-Rolle gehört $role_pkg, erwartet $pkg"
        pass "$pkg installiert, HOME-Rolle und Standard-Home ($activity)"
    else
        [[ $resolve_pkg == "$pkg" ]] ||
            fail "Standard-Home ist $home_activity, erwartet $pkg/…"
        pass "$pkg installiert und Standard-Home ($activity)"
    fi
}

current_launcher_pkg() {
    # Rolleninhaber ist die verlässliche Quelle (überlebt Reboots), ersatzweise
    # die Auflösung des HOME-Intents.
    local pkg
    pkg=$(adb shell cmd shortcut get-default-launcher 2>/dev/null | tr -d '\r' |
        sed -n 's/.*ComponentInfo{\([^/]*\)\/.*/\1/p' | head -n1)
    if [[ -n $pkg ]]; then
        printf '%s\n' "$pkg"
        return 0
    fi
    adb shell cmd package resolve-activity --brief \
        -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null |
        tr -d '\r' | tail -n1 | cut -d/ -f1
}

home_component() {
    adb shell cmd package resolve-activity --brief \
        -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null |
        tr -d '\r' | tail -n1
}

work_profile_id() {
    # Verwaltetes Profil = Nutzer-ID ungleich 0, dessen Typ ein managed profile ist.
    local id
    for id in $(adb shell pm list users 2>/dev/null | sed -n 's/.*UserInfo{\([0-9]\+\):.*/\1/p'); do
        [[ $id == 0 ]] && continue
        if adb shell dumpsys user 2>/dev/null | grep -A3 "UserInfo{$id:" |
            grep -q "usertype.profile.MANAGED"; then
            printf '%s\n' "$id"
            return 0
        fi
    done
    return 1
}

restart_launcher() {
    local pkg=$1
    adb shell am force-stop "$pkg" >/dev/null 2>&1 || true
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
    wait_launcher_focus || true
}

wait_launcher_focus() {
    local pkg i
    pkg=$(current_launcher_pkg)
    [[ -n $pkg ]] || return 1
    for ((i = 0; i < 60; i++)); do
        if adb shell dumpsys window 2>/dev/null | grep -q "mCurrentFocus=.*$pkg"; then
            return 0
        fi
        # FallbackHome bleibt bis zum Unlock vorne; HOME beschleunigt den Start.
        if ((i % 5 == 0)); then
            adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
        fi
        sleep 1
    done
    return 1
}

cmd_workprofile() {
    setup_tools
    require_running
    local pkg id create_out test_apk test_pkg
    pkg=$(current_launcher_pkg)
    [[ -n $pkg ]] || fail "kein Standard-Home installiert (scripts/emu.sh install <apk>)"

    if id=$(work_profile_id); then
        pass "Arbeitsprofil existiert bereits (user $id)"
    else
        say "==> lege verwaltetes Profil an (pm create-user --managed)"
        if ! create_out=$(adb shell pm create-user --profileOf 0 --managed work 2>&1); then
            printf '%s\n' "$create_out" >&2
            fail "pm create-user --managed fehlgeschlagen (Fallback: Shelter als Profile-Owner)"
        fi
        printf '%s\n' "$create_out"
        id=$(printf '%s\n' "$create_out" | sed -n 's/.*user id \([0-9]\+\).*/\1/p' | head -n1)
        [[ -n $id ]] || fail "Nutzer-ID des neuen Profils nicht erkannt: $create_out"
        say "==> Arbeitsprofil ist user $id"
    fi

    adb shell am start-user -w "$id" >/dev/null 2>&1 || warn "am start-user $id ohne Antwort"

    # Test-App im Arbeitsprofil: ein echtes APK per "adb install --user" installieren.
    # Ohne APK-Argument das neueste Build aus out/, sonst die Systemeinstellungen freischalten.
    test_apk=${1:-}
    if [[ -z $test_apk ]]; then
        test_apk=$(find "$OUT_DIR" -maxdepth 1 -name '*.apk' -type f -printf '%T@ %p\n' 2>/dev/null |
            sort -rn | head -n1 | cut -d' ' -f2- || true)
    fi
    if [[ -n $test_apk && -f $test_apk ]]; then
        test_pkg=$(apk_value "$test_apk" package)
        say "==> installiere $(basename "$test_apk") in user $id"
        if ! adb install --user "$id" -r "$test_apk" 2>&1 | grep -qi "Success"; then
            fail "adb install --user $id fehlgeschlagen"
        fi
    else
        test_pkg=com.android.settings
        say "==> kein APK gefunden, aktiviere $test_pkg in user $id"
        adb shell pm install-existing --user "$id" "$test_pkg" >/dev/null 2>&1 || true
    fi
    adb shell pm list packages --user "$id" 2>/dev/null | grep -qx "package:$test_pkg" ||
        fail "Test-App $test_pkg ist im Arbeitsprofil nicht sichtbar"

    restart_launcher "$pkg"

    local tabs=no
    if open_drawer_verified; then tabs=yes; fi
    adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true

    local users
    users=$(adb shell pm list users 2>/dev/null | tr -d '\r' | sed -n 's/.*UserInfo{\([^}]*\)}.*/  user \1/p')
    [[ $tabs == yes ]] || fail "Personal/Work-Tabs im Drawer nicht sichtbar"
    pass "Arbeitsprofil user $id aktiv, Test-App $test_pkg installiert, Personal/Work-Tabs sichtbar; Nutzer:"
    printf '%s\n' "$users"
}

DUMMY_DIR="$OUT_DIR/dummyapps"
DUMMY_BUILD="$DUMMY_DIR/.build"

dummy_tool() {
    local tool=$1
    find "$SDK_DIR/build-tools" -maxdepth 2 -name "$tool" -type f 2>/dev/null |
        sort -V | tail -n1
}

dummy_android_jar() {
    find "$SDK_DIR/platforms" -maxdepth 2 -name android.jar -type f 2>/dev/null |
        sort -V | tail -n1
}

dummy_ensure_keystore() {
    local keystore=$HOME/.android/debug.keystore
    if [[ ! -f $keystore ]]; then
        local keytool=${KEYTOOL:-$(command -v keytool || true)}
        [[ -n $keytool ]] || fail "keytool fehlt zum Erzeugen des Debug-Keystores"
        "$keytool" -genkeypair -keystore "$keystore" -storepass android \
            -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 \
            -validity 10000 -dname "CN=Android Debug,O=Android,C=US" -noprompt \
            >/dev/null 2>&1 || fail "Debug-Keystore konnte nicht erzeugt werden"
    fi
    printf '%s\n' "$keystore"
}

dummy_build_dex() {
    local android_jar=$1 d8 javac
    d8=$(dummy_tool d8)
    javac=${JAVAC:-$(command -v javac || true)}
    [[ -n $d8 ]] || fail "d8 fehlt in den Build-Tools"
    [[ -n $javac ]] || fail "javac fehlt (JDK 21 erwartet)"

    if [[ -f $DUMMY_BUILD/classes.dex ]]; then
        return 0
    fi
    rm -rf "$DUMMY_BUILD"
    mkdir -p "$DUMMY_BUILD/src/org/upbox/dummy" "$DUMMY_BUILD/classes"
    cat >"$DUMMY_BUILD/src/org/upbox/dummy/DummyActivity.java" <<'EOF'
package org.upbox.dummy;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.TextView;

public class DummyActivity extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        TextView text = new TextView(this);
        text.setText(getApplicationInfo().loadLabel(getPackageManager()));
        text.setTextSize(24);
        text.setGravity(Gravity.CENTER);
        int color = getResources().getIdentifier(
                "upbox_dummy_bg", "color", getPackageName());
        if (color != 0) {
            text.setBackgroundColor(getColor(color));
        }
        setContentView(text);
    }
}
EOF
    "$javac" -source 8 -target 8 -Xlint:-options -classpath "$android_jar" \
        -d "$DUMMY_BUILD/classes" \
        "$DUMMY_BUILD/src/org/upbox/dummy/DummyActivity.java" >/dev/null ||
        fail "DummyActivity kompiliert nicht"
    "$d8" --lib "$android_jar" --min-api 26 --output "$DUMMY_BUILD" \
        "$DUMMY_BUILD/classes/org/upbox/dummy/DummyActivity.class" >/dev/null ||
        fail "d8 erzeugt keine classes.dex"
    [[ -f $DUMMY_BUILD/classes.dex ]] || fail "classes.dex fehlt"
}

dummy_build_apk() {
    local index=$1 android_jar=$2 keystore=$3
    local apk dir pkg label color r g b aapt2 zipalign apksigner
    apk=$(printf '%s/upbox-dummy-%03d.apk' "$DUMMY_DIR" "$index")
    if [[ -f $apk ]]; then
        return 0
    fi
    aapt2=$(dummy_tool aapt2)
    zipalign=$(dummy_tool zipalign)
    apksigner=$(dummy_tool apksigner)
    [[ -n $aapt2 && -n $zipalign && -n $apksigner ]] ||
        fail "aapt2, zipalign oder apksigner fehlt in den Build-Tools"

    pkg=$(printf 'org.upbox.dummy.p%03d' "$index")
    label=$(printf 'Upbox Dummy %03d' "$index")
    # Eindeutige, kräftige Farbe je App (Periode 160 für jeden Kanal).
    r=$((40 + (index * 73) % 200))
    g=$((40 + (index * 151) % 200))
    b=$((40 + (index * 199) % 200))
    color=$(printf '#%02x%02x%02x' "$r" "$g" "$b")

    dir="$DUMMY_BUILD/apk-$index"
    rm -rf "$dir"
    mkdir -p "$dir/res/values" "$dir/res/drawable"
    cat >"$dir/res/values/strings.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <string name="app_name">$label</string>
</resources>
EOF
    cat >"$dir/res/values/colors.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="upbox_dummy_bg">$color</color>
</resources>
EOF
    cat >"$dir/res/drawable/icon.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="48dp"
    android:height="48dp"
    android:viewportWidth="48"
    android:viewportHeight="48">
    <path
        android:fillColor="$color"
        android:pathData="M24,4A20,20 0,1 0,24 44A20,20 0,1 0,24 4Z" />
</vector>
EOF
    cat >"$dir/AndroidManifest.xml" <<EOF
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="$pkg">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="36" />
    <application
        android:allowBackup="false"
        android:icon="@drawable/icon"
        android:label="@string/app_name">
        <activity
            android:name="org.upbox.dummy.DummyActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
EOF
    "$aapt2" compile --dir "$dir/res" -o "$dir/res.zip" >/dev/null ||
        fail "aapt2 compile fehlgeschlagen für $pkg"
    "$aapt2" link -o "$dir/unsigned.apk" -I "$android_jar" \
        --manifest "$dir/AndroidManifest.xml" \
        --min-sdk-version 26 --target-sdk-version 36 \
        "$dir/res.zip" >/dev/null || fail "aapt2 link fehlgeschlagen für $pkg"
    cp "$DUMMY_BUILD/classes.dex" "$dir/classes.dex"
    (cd "$dir" && zip -q unsigned.apk classes.dex) ||
        fail "classes.dex konnte nicht eingebettet werden"
    "$zipalign" -f 4 "$dir/unsigned.apk" "$dir/aligned.apk" >/dev/null ||
        fail "zipalign fehlgeschlagen für $pkg"
    "$apksigner" sign --ks "$keystore" --ks-pass pass:android \
        --key-pass pass:android --out "$apk" "$dir/aligned.apk" >/dev/null ||
        fail "apksigner fehlgeschlagen für $pkg"
    rm -rf "$dir"
}

cmd_dummyapps() {
    local n=${1:-} work=0 android_jar keystore i id tmp user
    if [[ -n $n ]]; then shift; fi
    while (($#)); do
        case $1 in
        --work)
            work=${2:-}
            [[ -n $work ]] || fail "--work braucht eine Anzahl"
            shift 2
            ;;
        *)
            fail "unbekannte Option: $1"
            ;;
        esac
    done
    if [[ ! $n =~ ^[0-9]+$ ]] || ((n <= 0)); then
        fail "usage: scripts/emu.sh dummyapps <n> [--work <m>]"
    fi
    [[ $work =~ ^[0-9]+$ ]] || fail "--work braucht eine Anzahl"

    setup_tools
    require_running
    android_jar=$(dummy_android_jar)
    [[ -n $android_jar ]] || fail "android.jar fehlt in \$ANDROID_SDK_ROOT/platforms"
    keystore=$(dummy_ensure_keystore)

    if ((work > 0)); then
        id=$(work_profile_id) ||
            fail "kein Arbeitsprofil; zuerst scripts/emu.sh workprofile ausführen"
        adb shell am start-user -w "$id" >/dev/null 2>&1 ||
            warn "am start-user $id ohne Antwort"
    fi

    local total=$((n + work))
    say "==> baue/prüfe $total Dummy-APKs in $DUMMY_DIR"
    mkdir -p "$DUMMY_DIR"
    dummy_build_dex "$android_jar"
    for i in $(seq 1 "$total"); do
        dummy_build_apk "$i" "$android_jar" "$keystore"
    done

    tmp=/data/local/tmp/upbox-dummy
    adb shell rm -rf "$tmp" >/dev/null 2>&1 || true
    adb shell mkdir -p "$tmp" >/dev/null || fail "kann $tmp nicht anlegen"
    # shellcheck disable=SC2086
    adb push "$DUMMY_DIR"/upbox-dummy-*.apk "$tmp/" >/dev/null ||
        fail "Dummy-APKs konnten nicht auf das Gerät kopiert werden"

    user=0
    say "==> installiere $n Dummy-APKs in user $user"
    for i in $(seq 1 "$n"); do
        local apk
        apk=$(printf '%s/upbox-dummy-%03d.apk' "$tmp" "$i")
        adb shell pm install -r --user "$user" "$apk" 2>&1 |
            grep -qi "success" ||
            fail "Installation von $apk in user $user fehlgeschlagen"
    done

    if ((work > 0)); then
        say "==> installiere $work Dummy-APKs in user $id (Arbeitsprofil)"
        for i in $(seq $((n + 1)) $((n + work))); do
            local apk
            apk=$(printf '%s/upbox-dummy-%03d.apk' "$tmp" "$i")
            adb shell pm install -r --user "$id" "$apk" 2>&1 |
                grep -qi "success" ||
                fail "Installation von $apk in user $id fehlgeschlagen"
        done
    fi

    adb shell rm -rf "$tmp" >/dev/null 2>&1 || true
    local pkg
    pkg=$(current_launcher_pkg)
    if [[ -n $pkg ]]; then
        restart_launcher "$pkg"
    fi
    pass "$n Dummy-APKs in user 0, $work im Arbeitsprofil${id:+ (user $id)}"
}

cmd_shot() {
    setup_tools
    require_running
    local name=${1:-}
    [[ -n $name ]] || fail "usage: scripts/emu.sh shot <name>"
    [[ $name =~ ^[A-Za-z0-9._-]+$ ]] || fail "Screenshot-Name nur aus [A-Za-z0-9._-] erlaubt"
    mkdir -p "$SCREEN_DIR"
    local path="$SCREEN_DIR/$name.png"
    adb exec-out screencap -p >"$path" || fail "screencap fehlgeschlagen"
    [[ -s $path ]] || fail "Screenshot ist leer: $path"
    [[ $(od -An -tx1 -N4 "$path" | tr -d ' \n') == 89504e47 ]] || fail "kein PNG: $path"
    pass "Screenshot $path ($(file -b "$path" | sed 's/^PNG image data, //; s/,.*//'))"
}

drawer_swipe() {
    # Geste in mehreren Schritten mit Haltephase vor dem Loslassen. Ein einzelner
    # "input swipe" endet mit hoher Geschwindigkeit; Launcher3 wertet das als
    # Fling und fällt gelegentlich in den Normal-Zustand zurück.
    local width=$1 height=$2 x
    local -a ys
    x=$((width / 2))
    ys=($((height * 92 / 100)) $((height * 75 / 100)) $((height * 55 / 100)) \
        $((height * 30 / 100)) $((height * 12 / 100)))
    adb shell input motionevent DOWN "$x" "${ys[0]}" >/dev/null || return 1
    local y
    for y in "${ys[@]:1}"; do
        sleep 0.2
        adb shell input motionevent MOVE "$x" "$y" >/dev/null || return 1
    done
    sleep 0.6
    adb shell input motionevent UP "$x" "${ys[-1]}" >/dev/null || return 1
}

open_drawer_verified() {
    local attempt width height
    read -r width height <<<"$(screen_size)"
    [[ -n ${width:-} && -n ${height:-} ]] || return 1
    for attempt in 1 2 3 4 5; do
        adb shell input keyevent KEYCODE_HOME >/dev/null 2>&1 || true
        sleep 2
        wait_launcher_focus || warn "Launcher-Fenster nicht im Fokus"
        sleep 1
        drawer_swipe "$width" "$height" || warn "motionevent nicht verfügbar"
        sleep 2
        if ui_has_drawer_open; then
            return 0
        fi
        say "==> Drawer-Geste ohne Ergebnis (Versuch $attempt)"
    done
    return 1
}

cmd_drawer() {
    setup_tools
    require_running
    open_drawer_verified || fail "App-Drawer ließ sich nicht öffnen"
    pass "Drawer geöffnet, Personal/Work-Tabs sichtbar"
}

cmd_home() {
    setup_tools
    require_running
    adb shell input keyevent KEYCODE_HOME >/dev/null
    sleep 1
    pass "HOME gedrückt"
}

cmd_settings() {
    setup_tools
    require_running
    local pkg
    pkg=$(current_launcher_pkg)
    [[ -n $pkg ]] || fail "kein Standard-Home installiert"
    if adb shell am start -n "$pkg/app.lawnchair.ui.preferences.PreferenceActivity" >/dev/null 2>&1; then
        sleep 2
        pass "Launcher-Einstellungen geöffnet ($pkg)"
    else
        fail "Launcher-Einstellungen konnten nicht geöffnet werden"
    fi
}

cmd_status() {
    setup_tools
    local running=no booted=no pkg version home users
    is_running && running=yes
    if [[ $running == yes ]] && is_booted; then
        booted=yes
    fi
    if [[ $booted == yes ]]; then
        home=$(home_component)
        pkg=$(current_launcher_pkg)
        if [[ -n $pkg ]]; then
            version=$(adb shell dumpsys package "$pkg" 2>/dev/null |
                sed -n 's/.*versionName=\([^ ]*\).*/\1/p' | head -n1)
        fi
        users=$(adb shell pm list users 2>/dev/null | tr -d '\r' |
            sed -n 's/.*UserInfo{\([^}]*\)}.*/  user \1/p')
    fi
    printf 'emulator running: %s\n' "$running"
    printf 'booted: %s\n' "$booted"
    printf 'avd: %s (port %s)\n' "$AVD_NAME" "$AVD_PORT"
    printf 'launcher: %s %s\n' "${pkg:-unknown}" "${version:-unknown}"
    printf 'home: %s\n' "${home:-unknown}"
    if [[ -n ${users:-} ]]; then
        printf 'users:\n%s\n' "$users"
    fi
    pass "Status für $AVD_NAME gelesen"
}

case "${1:-}" in
create-avd) shift; cmd_create_avd "$@" ;;
start) shift; cmd_start "$@" ;;
stop) shift; cmd_stop "$@" ;;
install) shift; cmd_install "$@" ;;
workprofile) shift; cmd_workprofile "$@" ;;
dummyapps) shift; cmd_dummyapps "$@" ;;
shot) shift; cmd_shot "$@" ;;
drawer) shift; cmd_drawer "$@" ;;
home) shift; cmd_home "$@" ;;
settings) shift; cmd_settings "$@" ;;
status) shift; cmd_status "$@" ;;
help | -h | --help | "") usage ;;
*) usage; fail "unbekannter Befehl: $1" ;;
esac
