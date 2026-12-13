# upbox-launcher

Persönlicher Lawnchair-Build als Overlay – ohne Fork der Lawnchair-Historie.
Upstream bleibt unangetastet; eigene Änderungen liegen als neue Dateien und als
minimale, markierte Hooks auf einem gepinnten Commit.

## Konzept

Dieses Repo enthält keinen Launcher-Code. `upstream.lock` pinnt einen Commit aus
[LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(Branch `16-dev`). Darüber liegen:

| Pfad | Inhalt |
| --- | --- |
| `overlay/` | Ausschließlich neue Dateien. Aktuell der leere Marker `upbox/src/app/upbox/UpboxInfo.kt` und eine Marker-Ressource. |
| `patches/` | Minimale Hunks an `build.gradle`: Overlay-Source-Set, `applicationIdSuffix ".upbox"`, App-Name „Lawnchair upbox“. Jede geänderte Zeile trägt `upbox:`. |
| `scripts/` | `apply.sh`, `update.sh`, `mkpatch.sh`, `build.sh`, `emu.sh` und gemeinsame Helfer. |
| `.github/workflows/` | Seltener Release-Build und wöchentlicher Upstream-Check. |
| `work/` | Wegwerf-Checkout des Lock-Commits (gitignored). Wird nie committet. |

Neue Upstream-Commits werden per `update.sh` getestet und erst nach vollem PASS
gepinnt. Es gibt noch keine eigenen Launcher-Features.

## Voraussetzungen

- JDK 21 (von Lawnchair 16-dev erwartet)
- Android SDK mit Platform 37.2 und Build-Tools 37.0.0,
  erreichbar über `ANDROID_HOME` oder `ANDROID_SDK_ROOT`
- Signing-Datei `~/.config/upbox-launcher/keystore.properties` mit den Keys
  `storeFile`, `storePassword`, `keyAlias`, `keyPassword`; `storeFile` darf
  absolut sein. Standardpfad, überschreibbar mit `UPBOX_KEYSTORE_PROPERTIES`.
- Erreichbares `github.com/LawnchairLauncher/lawnchair` (HTTPS oder
  `UPSTREAM_URL`); Submodule werden automatisch initialisiert.

## Lokaler Ablauf

```bash
# optional: neuen Upstream-Stand testen und pinnen
./scripts/update.sh                 # default: 16-dev HEAD
./scripts/update.sh <sha|branch|tag>

./scripts/apply.sh                  # work/ frisch aus upstream.lock + overlay + patches
./scripts/build.sh                  # signierte Release-APK -> out/upbox-<shortsha>.apk
adb install -r out/upbox-<shortsha>.apk
```

`apply.sh` setzt `work/` hart auf den Lock-Commit zurück, initialisiert die
Upstream-Submodule, kopiert `overlay/` (verweigert das Überschreiben von
Upstream-Dateien), verlinkt `keystore.properties` und wendet jedes Patch mit
`git apply --3way` an. Ausgabe ist `PASS`/`FAIL` pro Patch; bei einem Fehler
bleibt `work/` zur Analyse liegen und das Skript endet mit Exit 1. Ignorierte
Build-Caches in `work/` bleiben erhalten.

`build.sh` baut `assembleLawnWithQuickstepGithubRelease` (der offizielle
GitHub-Release-Task, ermittelt über `./gradlew tasks --all`) mit
`--max-workers=2`, kopiert das APK nach `out/upbox-<shortsha>.apk` und prüft die
Signatur mit `apksigner`. Ausgegeben wird nur der Zertifikat-SHA-256.

## Emulator

Headless-Emulator (Android 16, API 36) für visuelle Prüfungen: Screenshots vom
Startbildschirm, vom App-Drawer mit Personal/Work-Tabs und von den
Launcher-Einstellungen. Alles läuft im Benutzerkontext (`~/.android`,
`~/.android/avd`, SDK unter `$ANDROID_SDK_ROOT`); kein `sudo`, keine
systemweiten Installationen.

### Voraussetzungen

- `/dev/kvm` muss für den Benutzer les- und schreibbar sein (Gruppe `kvm`).
  Einmalig durch den Eigentümer der VM: `sudo usermod -aG kvm "$USER"`, danach
  neu anmelden. Prüfen:
  `test -r /dev/kvm && test -w /dev/kvm && echo ok` sowie
  `emulator -accel-check` („KVM … is installed and usable“). Ohne KVM startet
  das x86_64-Image nicht.
- Mindestens 6 GB verfügbares RAM (`MemAvailable` in `/proc/meminfo`, nicht die
  `free`-Spalte) und 15 GB freier Plattenplatz.
- JDK 21 und Android SDK wie unter „Voraussetzungen“ beschrieben, zusätzlich:

  ```bash
  export ANDROID_SDK_ROOT=${ANDROID_SDK_ROOT:-$HOME/opt/android-sdk}
  "$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --install \
      emulator platform-tools "system-images;android-36;google_apis;x86_64"
  ```

### Image und AVD

Verwendet wird `system-images;android-36;google_apis;x86_64` (Android 16,
x86_64, ohne Google Play). Play-Images sind gesperrt (kein `adb root`, keine
freie Profilverwaltung) und brauchen mehr Ressourcen; das AOSP-`default`-Image
würde genügen, das `google_apis`-Image kommt dem echten Gerät näher (GMS,
Kamera, Kalender) und erlaubt verwaltete Profile über `pm`.

AVD `upbox-test`, angelehnt an das Pixel-7-Profil:

| Eigenschaft | Wert |
| --- | --- |
| Auflösung / Dichte | 1080 × 2400, 420 dpi |
| RAM | 4 GB (`hw.ramSize=4096M`) |
| Kerne | 2 (`hw.cpu.ncore=2`) |
| GPU | `swiftshader_indirect` (Software-Rendering, headless) |
| Userdata | 6 GB (`disk.dataPartition.size=6G`) |
| Start | Kaltstart, keine Snapshots |

```bash
"$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/avdmanager" create avd -n upbox-test \
    -k "system-images;android-36;google_apis;x86_64" -d pixel_7
```

Danach in `~/.android/avd/upbox-test.avd/config.ini` setzen:
`hw.ramSize=4096M`, `hw.cpu.ncore=2`, `hw.gpu.enabled=yes`,
`hw.gpu.mode=swiftshader_indirect`, `hw.keyboard=yes`,
`disk.dataPartition.size=6G`, `fastboot.forceColdBoot=yes`,
`fastboot.forceFastBoot=no`, `showDeviceFrame=no`, `hw.camera.back=none`.

Die drei-Tasten-Navigation ist bewusst eingestellt (`settings put secure
navigation_mode 0` bzw. `cmd overlay enable-exclusive --category
com.android.internal.systemui.navbar.threebutton`): Bei Gestennavigation
übernimmt SystemUI den Wisch von der Unterkante und leitet ihn als
Home-Geste um; per `adb input` ist der Drawer dann nicht reproduzierbar zu
öffnen.

### Befehle

`scripts/emu.sh` gibt für jeden Unterbefehl `PASS` oder `FAIL` aus.

| Befehl | Wirkung |
| --- | --- |
| `start` | Startet `-no-window -no-audio -no-boot-anim -no-snapshot-save -no-metrics`, wartet auf `sys.boot_completed` (Timeout 300 s, `UPBOX_BOOT_TIMEOUT`), meldet Bootzeit und wartet, bis der Startbildschirm den Fokus hat. |
| `stop` | `adb emu kill`, wartet auf das Prozessende, beendet Reste dieses AVD per TERM/KILL und entfernt AVD-Locks. |
| `install <apk>` | `adb install -r`, deaktiviert den Pixel Launcher des Images, setzt `cmd package set-home-activity` und prüft die HOME-Rolle, drückt HOME. |
| `workprofile [apk]` | Legt bei Bedarf ein verwaltetes Profil an (`pm create-user --profileOf 0 --managed work`), startet es, installiert ein Test-APK (`adb install --user <id>`, Standard: neuestes `out/*.apk`) und prüft die Tabs im Drawer. |
| `shot <name>` | `adb exec-out screencap -p` nach `out/screens/<name>.png`, prüft PNG-Signatur. |
| `drawer` | Öffnet den App-Drawer (mehrstufige Geste, siehe Grenzen) und prüft die Tabs per `uiautomator`. |
| `home` | Drückt HOME. |
| `settings` | Öffnet `app.lawnchair.ui.preferences.PreferenceActivity`. |
| `status` | Emulator läuft ja/nein, gebootet ja/nein, Launcher-Paket und -Version, HOME-Komponente, Nutzerprofile. |

Variablen: `UPBOX_AVD` (Default `upbox-test`), `UPBOX_AVD_PORT` (Default
`5554`), `UPBOX_BOOT_TIMEOUT` (Default `300`).

Typischer Ablauf:

```bash
./scripts/emu.sh start
./scripts/build.sh
./scripts/emu.sh install out/upbox-<shortsha>.apk
./scripts/emu.sh workprofile
./scripts/emu.sh drawer && ./scripts/emu.sh shot setup-drawer-tabs
./scripts/emu.sh home && ./scripts/emu.sh shot setup-home
./scripts/emu.sh settings && ./scripts/emu.sh shot setup-settings
./scripts/emu.sh stop
```

Zustand (installierte APK, Arbeitsprofil, HOME-Rolle) bleibt in der Userdata
über `stop`/`start` erhalten. `out/` ist gitignored; Screenshots werden nicht
committet.

### RAM- und Plattenverbrauch

- Gast: 4 GB (AVD-Einstellung).
- Host: rund 5,3 GB RSS für `qemu-system-x86_64-headless`, gemessen mit
  `ps -o rss= -p $(pgrep -f 'qemu-system.*upbox-test')`. `MemAvailable` fiel
  mit laufendem Emulator von 35,8 GB auf 28,8 GB.
- Platte: System-Image 4,3 GB, Emulator 0,9 GB, Userdata des AVD rund 2 GB.
- Gemessene Bootzeiten (Kaltstart, KVM): erster Start 74 s, weitere Starts
  43–50 s; das Erscheinen des Startbildschirms nach `boot_completed` dauerte
  zwischen 0 und rund 20 s.

### Bekannte Grenzen

- Keine echten Gerätesensoren: Beschleunigung, Gyroskop, Licht und GPS werden
  emuliert bzw. liefern feste Werte; die Kamera ist deaktiviert. Sensor- und
  Kamera-UI lässt sich damit nur eingeschränkt prüfen.
- Gesten per `adb shell input` sind keine echten Multi-Touch-Ereignisse:
  Geschwindigkeit, Dauer und Anzahl der Move-Events weichen ab, Flings
  entscheidet der Launcher anders als bei einem echten Finger. `drawer`
  zieht deshalb in mehreren Schritten (`input motionevent`) mit kurzer
  Haltephase und prüft das Ergebnis per `uiautomator`, statt blind zu warten.
- Pinch, Zwei-Finger-Gesten und Drag mit mehreren Zeigern sind über `adb`
  nicht zuverlässig nachbildbar; solche Gesten am Ende manuell prüfen.
- Kein Audio, kein Fenster, kein Snapshot: jeder `start` ist ein Kaltstart.
  Über dem Tab-Balken zeigt der Drawer eine Zeile zuletzt verwendeter Apps,
  deren Inhalt je nach Nutzung wechselt.
- In `google_apis`-Images beansprucht der Pixel Launcher die HOME-Rolle nach
  einem Kaltstart neu; `install` deaktiviert ihn deshalb im Test-AVD.

## Patch-Konflikt lösen

Wenn `update.sh` mit `FAIL` endet:

1. `upstream.lock` bleibt unverändert; `work/` bleibt auf dem neuen Commit
   liegen und enthält ggf. Konfliktmarker.
2. Konflikt in `work/build.gradle` beheben. Andere Upstream-Dateien sind als
   Hook nicht erlaubt.
3. Jede neue bzw. geänderte Zeile mit `// upbox: ...` kommentieren.
4. `./scripts/mkpatch.sh` erzeugt `patches/0001-upbox-hooks.patch` neu. Das
   Skript verweigert Änderungen an anderen Upstream-Dateien und fehlende
   `upbox:`-Marker.
5. `./scripts/apply.sh` erneut prüfen, Ergebnis committen.

`mkpatch.sh` verwendet den vollständigen Diff gegen `HEAD`, damit auch die von
`git apply --3way` gestagten Änderungen enthalten sind.

## CI

Beide Workflows laufen auf `ubuntu-latest`. Das Repo ist öffentlich, daher
kostenlos; die Zeiten sind Wandzeit pro Lauf.

### `build.yml`

- Trigger: **nur** `workflow_dispatch` und Tags `v*.*.*` – kein Build pro Push.
- JDK 21, Gradle-Cache, Android SDK 37.2, Timeout 60 Minuten, Concurrency mit
  `cancel-in-progress`.
- Signiert mit den Repo-Secrets. Ein manueller Lauf lädt die APK 7 Tage als
  Artifact hoch. Ein Tag-Lauf erstellt einen **Draft**-Release; veröffentlicht
  wird ausschließlich manuell.
- Laufzeit: ca. 15–25 Minuten voll, mit warmem Cache deutlich kürzer.

### `upstream-sync.yml`

- Trigger: wöchentlich (Montag 03:17 UTC) plus `workflow_dispatch`; führt nur
  `scripts/update.sh` aus, keinen Gradle-Build.
- PASS und neuer SHA: Branch `upstream/<shortsha>` mit Lock-Bump, Commit als
  `upbox-org`, Pull Request gegen `dev`.
- FAIL: öffnet oder aktualisiert ein offenes Issue „Upstream patch conflict“
  mit den fehlgeschlagenen Patches; der Lauf wird rot.
- Laufzeit: ca. 1–3 Minuten, also rund 4–12 Minuten pro Monat.
- Minimale Rechte: `contents`, `pull-requests` und `issues` jeweils `write`.

Der Default-Branch ist `dev`, weil GitHub `schedule` und den ersten
`workflow_dispatch` nur für Workflows auf dem Default-Branch ausführt. `main`
bleibt unberührt.

## Secrets

| Secret | Inhalt |
| --- | --- |
| `UPBOX_KEYSTORE_B64` | Base64 des Release-JKS, z. B. `base64 -w0 ~/.config/upbox-launcher/upbox-release.jks` |
| `UPBOX_KEYSTORE_PASSWORD` | Passwort des Keystores |
| `UPBOX_KEY_ALIAS` | Key-Alias |
| `UPBOX_KEY_PASSWORD` | Passwort des Keys |

Die Werte niemals ausgeben, in Dateien im Repo schreiben oder committen. Der
Workflow legt sie nur temporär unter `$RUNNER_TEMP` ab.

## Keystore-Backup

**Wichtig:** Das JKS und die Passwörter getrennt und sicher aufbewahren (z. B.
Passwortmanager plus Offline-Backup). Android akzeptiert Updates nur mit
demselben Signaturschlüssel. Ohne Backup ist nach einem Verlust des Keystores
kein Update der installierten App mehr möglich – nur Deinstallation und
Neuinstallation, mit Datenverlust. Keystore-Dateien und Passwörter gehören
niemals ins Repository oder in ein CI-Artefakt.
