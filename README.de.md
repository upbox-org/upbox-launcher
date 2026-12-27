# Wobblechair

Ein unabhängiger, entgoogelter Fork und Overlay-Stack auf Basis von [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev für Android. Nicht mit den Projekten Lawnchair oder Android verbunden oder von ihnen unterstützt.

Ein Großteil des Codes ist KI-generiert; Änderungen werden vor einem Release geprüft und auf einem echten Gerät (Android 16, iodeOS mit microG) getestet.

English version: [README.md](README.md)

## Inhalt

- [Überblick](#überblick)
- [Funktionen](#funktionen)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Recents-Anbieter (Root erforderlich)](#recents-anbieter-root-erforderlich)
- [Geräteprüfung und Upgrade](#geräteprüfung-und-upgrade)
- [Lokal bauen](#lokal-bauen)
- [Dokumentation](#dokumentation)
- [Credits & Lizenz](#credits--lizenz)

## Überblick

Wobblechair erweitert Lawnchair, ohne den Upstream-Quellbaum direkt umzuschreiben: `upstream.lock` pinnt den Basis-Commit, neue Funktionen liegen in `overlay/` und `patches/` enthält nur kleine, markierte `upbox:`-Hooks, damit Upstream-Updates überschaubar bleiben.

Der Launcher ist darauf ausgelegt, ohne Google Play Services auszukommen und sich auf entgoogelten ROMs und microG-Setups identisch zu verhalten.

## Funktionen

- **Recents-Anpassung (Root erforderlich):** Live-Statuskarte und Diagnose in den Einstellungen, konfigurierbare Schnellaktionen (Screenshot, Teilen, App-Sperre, Alle schließen), Live-Eckenradius für Karten (`0` bis `150` px), Hintergrund-Deckkraft, Hintergrund-Unschärfe (`0 %` bis `100 %` nur in Recents) sowie optional ein eigenes Hintergrundbild.
- **Ordner- und Badge-Stil:** Unabhängige Formen, Farben, Rahmen und Vorschauen für geschlossene und geöffnete Ordner (Quadrat, Abgerundetes Quadrat, Oval, Kreis) mit automatischem Kontrast oder manueller Textfarbe, Überschreibungen pro Ordner für Beschriftung und Vorschau, ausblendbare Dock-Beschriftungen sowie anpassbare Benachrichtigungs-Badges (Punkt oder Zahl).
- **Gesten und Aktionen:** 13 Startbildschirm-Gesten aus Fugueti Launcher, Wisch-nach-oben-Aktionen pro Symbol, Ordner-Cover-Modus, Aktionsvorlagen, Pausieren/Fortsetzen des Arbeitsprofils sowie App-Verknüpfungen, Activities, Intents oder HTTP-Webhooks als Ziele.
- **App-Drawer:** Optionale untere Suchleiste mit fixierten Privat-/Arbeit-Tabs, gemischter Privat-/Arbeitsliste, App-Tags, eigenen Tabs und einer Reihe zuletzt genutzter Apps über dem Raster.
- **Erweiterte Suche (Opt-in):** App-Tags, Nextcloud-Dateisuche, Offline-Einheitenumrechnung, EZB-Währungsumrechnung und Kalenderergebnisse (standardmäßig alle deaktiviert).
- **Fallback-Symbole und Schriftarten:** Generierte Ersatzsymbole (Eingefärbt, Eingefärbt + gepixelt, Monogramm) für Apps ohne Eintrag im aktiven Icon-Pack sowie Google-freie Schriftarten-Downloads über Fontsource mit lokalem Cache.
- **Privatsphäre und Backups:** Geschützter Bereich für ausgeblendete Apps (Aufruf per Schlüsselwort oder Geste + Geräteauthentifizierung), automatische Backups bei Änderungen mit Aufbewahrungsregel sowie JSON-Export/-Import mit Diff-Vorschau und Filterung sensibler Daten.

### Entgoogelt / Ersetzt

- **Schriftarten:** Google-Play-Services-Font-Provider durch Fontsource ersetzt.
- **Suche und Feed:** Standardsuche auf Brave Search umgestellt; der Minus-One-Feed-Slot bleibt für externe Feed-Bridges offen.
- **At a Glance und Store-Links:** Reine Google-Modi in „Auf einen Blick“ werden ausgeblendet, wenn die zugehörige App fehlt; fest verdrahtete Play-Store-Weblinks wurden durch `market://`-Intents ersetzt (funktioniert mit Aurora Store, F-Droid usw.).

Die bestehende Minus-One-Feed-Anbindung (`G1`) bleibt bewusst erhalten, damit Drittanbieter-Feed-Apps funktionieren; der vollständige Stand steht in [docs/google-dependency-audit.md](docs/google-dependency-audit.md).

## Screenshots

| Startbildschirm (dunkel) | App-Drawer (dunkel) | Ordnerstil (hell) | Badge-Stil (hell) |
| :---: | :---: | :---: | :---: |
| ![Wobblechair Startbildschirm im dunklen Design](docs/screenshots/home-dark.png) | ![Wobblechair App-Drawer im dunklen Design](docs/screenshots/drawer-dark.png) | ![Wobblechair Ordnerstil-Einstellungen im hellen Design](docs/screenshots/folder-style-light.png) | ![Wobblechair Arbeitsprofil-Badge-Einstellungen im hellen Design](docs/screenshots/badge-style-light.png) |

## Installation

Releases (einschließlich `-alpha`-, `-beta`- und `-rc`-Vorabversionen) erscheinen unter [GitHub Releases](https://github.com/upbox-org/upbox-launcher/releases). Erfordert **Android 8.0+** (`minSdk 26`); entwickelt und getestet auf Android 16.

Wähle je nach gewünschter Nutzung genau einen der beiden Installationswege:

- **Standard-Installation (ohne Root, nur Launcher):** `wobblechair-vX.Y.Z.apk` direkt installieren oder Updates über Obtainium beziehen.
- **Root-Installation (als Recents-Anbieter):** Wobblechair ausschließlich über das unten beschriebene KernelSU-Next-/Magisk-Modul-ZIP installieren und aktualisieren. **Keine** reguläre APK und keine automatischen Obtainium-Updates über das Modul installieren, da Android sonst einen `/data/app/`-Update-Schatten anlegt und die systemlose `priv-app`-Kopie überlagert.

### Obtainium (nur für Standard-Installation ohne Root)

Dieses Repository in Obtainium als GitHub-Quelle hinzufügen:

- **URL:** `https://github.com/upbox-org/upbox-launcher`
- **APK-Filter-Regex:** `^wobblechair-v.*\.apk$`
- **Vorabversionen einschließen** aktivieren, falls auch `-alpha`-, `-beta`- oder `-rc`-Builds gewünscht sind.

### Download prüfen

Jede Release-APK ist mit `CN=upbox-org` signiert und wird von einer `.sha256`-Datei begleitet:

- **Zertifikat-SHA-256:** `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- Signatur prüfen: `apksigner verify --print-certs wobblechair-vX.Y.Z.apk`
- Prüfsumme prüfen: `sha256sum -c wobblechair-vX.Y.Z.apk.sha256`

Details zu Signierung, Releases und Versionierung stehen in [docs/development.md](docs/development.md#releases-obtainium-and-versioning).

## Recents-Anbieter (Root erforderlich)

> **Root-Rechte sind zwingend erforderlich. Es gibt unter Android keinen Weg ohne Root, um Wobblechair als Recents-Anbieter einzurichten.**
>
> Android beschränkt `android.permission.MANAGE_ACTIVITY_TASKS` auf `signature|recents` und erteilt die Berechtigung beim Systemstart nur dem Paket aus `config_recentsComponentName`. Reguläre Apps und ADB können diese Berechtigung nicht vergeben. Erforderlich ist ein Root-Modul, das beim Booten ein statisches Overlay einbindet und Wobblechair als `system_ext/priv-app` bereitstellt.

Wobblechair bringt unter [`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md) ein eigenständiges KernelSU-Next-/Magisk-kompatibles Modul mit (getestet auf Android 16 mit KernelSU-Next und Magic Mount-rs). Es ersetzt QuickSwitch und bündelt die signierte APK, `privapp-permissions`, Hidden-API-Whitelist und das statische Overlay in einem einzigen ZIP.

### Einrichtung

1. **Sichern und vorbereiten:** Bei einem Upgrade zuerst ein Wobblechair-Einstellungsbackup anlegen und den Stock-Launcher als Rückfallebene aktiviert lassen. Entweder das passende Modul-ZIP aus dem Release herunterladen oder lokal aus einer signierten Wobblechair-APK bauen:

   ```bash
   ./tools/kernelsu/upbox_recents/build-module.sh pfad/zu/wobblechair.apk
   ```

2. **Installieren und neu starten:** Ein eventuell altes `quickswitch`-Modul entfernen, das Modul-ZIP im KernelSU-Next-Manager (oder per `ksud module install`) installieren und neu starten.
3. **Modul-Aushängen deaktivieren:** Im KernelSU-Next-Manager das benutzerdefinierte App-Profil für `app.lawnchair.upbox` öffnen, **Module aushängen (Umount modules)** deaktivieren und bei Bedarf noch einmal neu starten, falls Wobblechair noch nicht als aktiv gemeldet wird.
4. **`/data/app/`-Update-Schatten entfernen (beim Wechsel von einer normalen APK-Installation):** `adb shell pm path app.lawnchair.upbox` prüfen. Die Ausgabe muss auf `/system_ext/priv-app/Wobblechair/Wobblechair.apk` zeigen. Zeigt sie auf `/data/app/...`, zuerst ein Backup anlegen, `adb shell "su -c 'pm uninstall-system-updates app.lawnchair.upbox'"` ausführen und neu starten.
5. **Prüfen:**
   - **KernelSU-Next:** Die Modulbeschreibung zeigt `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`; über **Action** lässt sich der Live-Status abrufen.
   - **Wobblechair:** Unter **Einstellungen > Zuletzt verwendet** meldet die Statuskarte **Aktiv** und schaltet alle Recents-Optionen frei.
   - **Host (ADB):** `./tools/kernelsu/upbox_recents/verify-device.sh [pfad/zu/wobblechair.apk]` ausführen.

Fehlerbehebung, Update-Ablauf und Rettungswege (Kill-Switch, KernelSU Safe Mode) sind in [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) beschrieben.

> **Warnung: KernelSU-Next setzt das App-Profil zurück.** Nach `pm uninstall`, `pm uninstall-system-updates`, einem Downgrade oder einer Neuinstallation setzt KernelSU-Next das App-Profil von `app.lawnchair.upbox` zurück und schaltet **Module aushängen (Umount modules)** wieder ein.
>
> - **Symptom:** Endlosschleife beim Start mit `NullPointerException ... Resources.getConfiguration()` in `ConfigurationController.updateLocaleListFromAppContext`, weil `/system_ext/priv-app/Wobblechair` für den Prozess nicht eingebunden ist.
> - **Wiederherstellung:** `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1` ausführen (öffnet KernelSU-Next, wenn der Startbildschirm defekt ist), **Superuser > Wobblechair > Custom > Module aushängen (Umount modules)** auf OFF stellen und danach `adb shell am force-stop app.lawnchair.upbox` ausführen.
> - Keine reguläre `/data/app`-APK über die Modul-Kopie installieren (erzeugt einen Updated-System-App-Schatten); mit `adb shell pm uninstall-system-updates app.lawnchair.upbox` entfernen und das Profil danach erneut prüfen.

## Geräteprüfung und Upgrade

Für den Root-Ablauf auf dem Fairphone 6 gibt es zwei Host-Skripte. Beide beachten `ANDROID_SERIAL` und arbeiten nur mit dem ausgewählten Gerät.

```bash
# Schreibgeschützte Zustandsprüfung (PASS/FAIL/SKIP/MANUAL, Exit 0 nur ohne FAIL)
./scripts/device-check.sh

# Geführte Modul-Installation oder Aktualisierung mit Host-Backup und optionalem Rollback
./scripts/device-install.sh out/upbox-recents-ksu-module.zip
./scripts/device-install.sh out/upbox-recents-ksu-module.zip --rollback out/upbox-recents-old.zip
```

`device-check.sh` prüft Erreichbarkeit, `ksud`, das Modulverzeichnis `upbox_recents`, das Fehlen von Disable-Datei und Kill-Switch, die Übereinstimmung von `module.prop`-Version und `versionCode` mit dem installierten Paket (bei einer Abweichung mit der wahrscheinlichen Ursache und dem genauen Befehl zum Löschen der veralteten Paket-Cache-Einträge), den Dexopt-Status (`WARN`, wenn Wobblechair nicht kompiliert ist), den `/system_ext`-`codePath` ohne `UPDATED_SYSTEM_APP`, den Recents-Overlay-Lookup, `MANAGE_ACTIVITY_TASKS: granted=true`, ein `PASS: overlay mounted` im Modul-Log, einen Crash-Puffer ohne Eintrag für `app.lawnchair.upbox` seit dem Boot sowie den KernelSU-Next-Status von `Umount modules` über den dokumentierten Befehl `ksud profile get app.lawnchair.upbox` (ohne diesen Befehl `MANUAL` mit dem Menüpfad `Superuser > Wobblechair > Custom > Umount modules`). Prüfungen, die `ksud` benötigen, geben im Emulator `SKIP` aus.

`device-install.sh` zeigt den Ablauf und fragt nach `y/N`, sichert `/data/data/app.lawnchair.upbox` (`databases`, `shared_prefs`, `files`) per Root-tar nach `~/wobblechair-backups/<date>/` auf dem Host (nie im Repository), entfernt einen alten Kill-Switch, fragt vor dem Entfernen eines `/data/app`-Update-Schatten mit `pm uninstall-system-updates`, installiert das ZIP mit `ksud module install`, löscht die veralteten Paket-Cache-Einträge, startet neu, wartet auf `sys.boot_completed=1`, erinnert mit `adb shell monkey -p com.rifsxd.ksunext -c android.intent.category.LAUNCHER 1` an das Zurücksetzen des KernelSU-Next-App-Profils und startet `device-check.sh`. Mit `--rollback <old.zip>` wird stattdessen das ältere ZIP installiert. Nach einer separaten ausdrücklichen `y/N`-Bestätigung werden die App-Daten dann durch das neueste Backup ersetzt, das vor einem Upgrade entstand und dessen Daten nicht neuer als das ältere ZIP sind; `--data <app-data.tar>` wählt ein anderes Backup. Das im selben Lauf erstellte Backup der neueren Daten bleibt immer erhalten.

Details und der Emulator-Testweg stehen in [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md).

## Lokal bauen

Erfordert JDK 21, Android SDK 37.2 und einen Signatur-Keystore. Einrichtung, Patch-Budgets, Emulator-Workflow und Keystore-Backup stehen in [docs/development.md](docs/development.md).

```bash
./scripts/apply.sh
./scripts/test.sh
./scripts/build.sh
# Nur für Standard-Installation ohne Root (bei Root-Recents stattdessen das Modul-ZIP bauen und installieren):
adb install -r out/upbox-<shortsha>.apk
```

| Befehl | Zweck |
| --- | --- |
| `./scripts/apply.sh` | Checkt den gepinnten Upstream-Commit in `work/` aus, kopiert `overlay/` und wendet `patches/` an. |
| `./scripts/test.sh` | Führt Dokumentations- und Textprüfungen, Release-Versionsprüfungen und JVM-Unit-Tests aus. |
| `./scripts/build.sh` | Baut und signiert die Release-APK in `out/` (unterstützt `UPBOX_RELEASE_TAG=vX.Y.Z`). |
| `./scripts/update.sh` | Testet einen neueren Upstream-Lawnchair-Commit vor dem Aktualisieren von `upstream.lock`. |
| `./scripts/mkpatch.sh` | Exportiert markierte Änderungen aus `work/` in eine Patch-Datei. |
| `./scripts/patch-stats.sh` | Prüft Patch-Bereiche und Zeilen-Budgets in `patches/BUDGETS`. |
| `./scripts/emu.sh` | Steuert den Headless-Emulator (Android 16) für Screenshots und Geräteprüfungen. |
| `./scripts/device-check.sh` | Schreibgeschützte Host-Zustandsprüfung für das gerootete Wobblechair-Modul und den Gerätezustand. |
| `./scripts/device-install.sh <module.zip> [--rollback <old.zip> [--data <app-data.tar>]]` | Geführte Modul-Installation oder Aktualisierung mit Host-Backup, Neustart-Warten, Profil-Erinnerung und Rollback auf die App-Daten von vor dem Upgrade. |
| `./tools/kernelsu/upbox_recents/build-module.sh <apk>` | Baut `out/upbox-recents-ksu-module.zip` mit Versionsdaten direkt aus der APK. |

## Dokumentation

| Dokument | Inhalt |
| --- | --- |
| [docs/features.md](docs/features.md) | Vollständiges Funktionshandbuch (Recents, Gesten, App-Drawer, Suche, Design, Backups, Privatsphäre, Schriftarten). |
| [docs/development.md](docs/development.md) | Architektur, lokales Setup, Patch-Stack, Release-Prozess, Emulator und CI. |
| [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) | Eigenständiges Root-Modul für Recents auf Android 16: Bau, Installation, Live-Status, Prüfung und Rettung. |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct-Boot-Fix für Recents vor dem ersten Entsperren. |
| [docs/quickswitch.md](docs/quickswitch.md) | Android-16-QuickSwitch-Analyse und Rollback-Hintergrund. |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Audit der Google-Abhängigkeiten und Entgoogeln-Status. |
| [docs/upstream-drift.md](docs/upstream-drift.md) | Upstream-16-dev-Drift-Bericht: gepinnter vs. neuester Commit, Patch-Kompatibilität und Rebase-Aufwand. |
| [art/icon/README.md](art/icon/README.md) | Pixel-Art-App-Icon-Quelle und Neugenerierung. |

## Credits & Lizenz

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair) (GPL-3.0; die `LICENSE.txt` des gepinnten Upstream-Checkouts enthält Apache-2.0 für die Lawnchair-/Launcher3-Basis).
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher) (GPL-3.0-or-later; Quelle für Startbildschirm-Gesten und Backup/Restore).
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2 (MIT; siehe `overlay/upbox/third_party/pixelarticons/README.md`).
- **Fontsource:** [fontsource.org](https://fontsource.org) (heruntergeladene Schriftarten behalten ihre jeweiligen Upstream-Lizenzen, meist SIL OFL 1.1).
- **Repository-Lizenz:** Overlay und Patches unterliegen den Lizenzbedingungen von Lawnchair, sofern eine Datei nichts anderes angibt.
