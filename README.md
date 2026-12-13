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
| `scripts/` | `apply.sh`, `update.sh`, `mkpatch.sh`, `build.sh` und gemeinsame Helfer. |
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
