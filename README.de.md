# Wobblechair

Unabhängiger, von Google befreiter Fork und Overlay von Lawnchair 16-dev für Android 16. Steht in keiner Verbindung zum Lawnchair- oder Android-Projekt und wird von ihnen nicht unterstützt.

Ein Großteil des Codes ist KI-generiert; Änderungen werden vor einem Release auf einem echten Gerät geprüft.

Englische Hauptfassung: [README.md](README.md)

## Überblick

Wobblechair ist ein unabhängiger Community-Fork und Overlay von [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev (Basis: Androids Launcher3). Dieses Repository lässt Upstream-Lawnchair unangetastet: `upstream.lock` pinnt einen Commit, `overlay/` ergänzt neue Dateien und `patches/` enthält kleine, markierte `upbox:`-Hooks. Der Launcher funktioniert ohne proprietäre Google-Dienste und wird auf Android 16 (iodeOS mit microG) entwickelt und getestet.

Ziel ist ein Launcher, der nicht auf proprietäre Google-Dienste angewiesen ist, auf von Google befreiten Geräten gleich funktioniert und die Patch-Fläche klein genug für regelmäßige Upstream-Updates hält.

Wobblechair enthält kein Wetter-Widget. Die eigenständige `bitweather`-App ist optional als separate Begleit-App nutzbar; sie wird nicht vorausgesetzt und ist nicht in diesem Repository enthalten.

**Designziele**

- Nicht auf proprietäre Google-Dienste angewiesen sein und mit oder ohne GMS gleich funktionieren.
- Den Upstream-Lawnchair-Baum unangetastet lassen und Änderungen in `overlay/` sowie kleinen markierten Hooks in `patches/` ergänzen.
- Die Patch-Fläche klein genug für regelmäßige Upstream-Updates halten.
- Auf von Google befreiten ROMs und microG-Setups funktionieren (Projektregel: Jedes Feature funktioniert ohne Google-Dienste).

## Highlights

- **Vollständiges Wobblechair-Branding:** sichtbare Texte, Benachrichtigungen, Berechtigungshinweise, Onboarding, Beschriftungen, QuickSwitch-Warnungen und das App-Symbol weisen den Launcher als Wobblechair aus. **Einstellungen > Über** ist ein eigenständiger Wobblechair-Bildschirm mit Fork-Herkunft und nur Links zu Repository/Issues, Upstream-Lawnchair-Mitwirkenden unter einer Upstream-Überschrift sowie kurzen Credits für Fugueti Launcher, Pixelarticons und Fontsource; die Open-Source-Lizenzübersicht (Acknowledgements) bleibt unverändert.
- **Recents-Anbieterstatus und Anpassung (nur mit Root):** Live-Statuskarte und Diagnose in den Einstellungen mit Aktiv/Nicht aktiv und Aktualisieren, immer sichtbare Recents-Einstellungsseite, zuverlässige Aktionen pro Schaltfläche (Screenshot, Teilen, Lens nur wenn installiert, App-Sperre, Alle löschen), kompaktes Schaltflächenlayout auf Smartphones, dezentes Bereitschafts-Feedback, wenn Vorschau, Screenshot-Dienst oder Teilen noch nicht bereit sind, Live-Eckenradius für Recents-Karten von 0 bis 150 px (0 ergibt scharfe Ecken), eigene Hintergrunddeckkraft, eigene Hintergrundunschärfe (0% bis 100% Stärke nur in der Übersicht), eigenes Hintergrundbild (WebP, EXIF-Drehung angewendet, höchstens 2400 px, lokaler Speicher), experimenteller Abstand oberhalb der Taskleiste auf Smartphones und Direct-Boot-Stabilität vor dem ersten Entsperren.
- **Ordner- und Benachrichtigungs-Badge-Stil:** Formen, Farben, Rahmen und Vorschauen geschlossener Ordner; unabhängige Formen geöffneter Ordner (Quadrat mit scharfen Ecken, Abgerundetes Quadrat, Oval, Kreis) mit animiertem Reveal-Clip, formgerechtem Innenabstand und automatischem Kontrasttext oder manueller Textfarbe; Überschreibungen für Ordnerbeschriftung und Vorschau pro Ordner; ausgeblendete Dock-Beschriftungen; einheitlicher Badge-Inhalt (Nur Punkt oder Zahl); Badge-Formen, Farben, Rahmen und Zahlenfarbe.
- **Gesten und Aktionen:** 13 Startbildschirm-Gesten aus Fugueti Launcher, App-Verknüpfungen, Activities, Intents und HTTP-Webhooks als Aktionsziele, Wisch-nach-oben-Aktionen pro Symbol, Ordner-Cover-Modus, Aktionsvorlagen sowie Pausieren/Fortsetzen des Arbeitsprofils.
- **App-Drawer:** optionale untere Suchleiste mit fixierten Privat-/Arbeit-Tabs, App-Tags, eigenen Tabs, gemischter Privat-/Arbeitsliste, korrektem Ausblenden einzelner Tabs, sauberer Kopfzeilenausrichtung und Recents-Zeile über dem Raster.
- **Erweiterte Suche:** App-Tags, optionale Nextcloud-Dateisuche, Offline-Einheitenumrechnung, EZB-Währungsumrechnung und Kalenderergebnisse. Alle erweiterten Ergebnistypen sind standardmäßig aus.
- **Fallback-Symbole und Schriften:** optional generierte Fallback-Symbole (Eingefärbt, Eingefärbt + verpixelt, Monogramm) für Apps, die im aktiven Icon-Pack fehlen, sowie Google-freie Fontsource-Schrift-Downloads mit lokalem Cache.
- **Datenschutz und Daten:** Sichtschutz für versteckte Apps mit Stichwort- oder Gesteneingabe und Geräteauthentifizierung, automatische Sicherungen bei Änderungen mit Aufbewahrung und Entprellung, JSON-Export und -Import der Einstellungen mit Diff-Vorschau und Filterung von Zugangsdaten.
- **Releases:** signierte APK-Releases mit deterministischen versionCodes, kompatibel mit Obtainium-Updates sowie Alpha-, Beta- und RC-Vorabversionen.

**Bewusst entfernt oder deaktiviert**

- Der Font-Provider der Google Play-Dienste ist durch Fontsource ersetzt, damit Schrift-Downloads nicht von GMS abhängen.
- Google-Suchstandardwerte sind durch Brave Search ersetzt; der Feed-/Minus-One-Platz bleibt für externe Feed-Brücken offen, statt auf Google zu setzen.
- Kaputte reine Google-At-a-Glance-Modi werden ausgeblendet, wenn die Google-App fehlt; es bleiben keine toten Einträge.
- Fest verdrahtete Play-Store-Weblinks sind durch `market://`-Intents ersetzt, die jeder installierte Store verarbeitet (zum Beispiel Aurora Store oder F-Droid).

Die verbleibende Google-Feed-/Minus-One-Integration (G1) bleibt bewusst unverändert und ist im [Google-Abhängigkeits-Audit](docs/google-dependency-audit.md) dokumentiert.

## Screenshots

| Startbildschirm (dunkel) | App-Drawer (dunkel) | Ordnerstil (hell) | Badge-Stil (hell) |
| :---: | :---: | :---: | :---: |
| ![Wobblechair-Startbildschirm im dunklen Design](docs/screenshots/home-dark.png) | ![Wobblechair-App-Drawer im dunklen Design](docs/screenshots/drawer-dark.png) | ![Wobblechair-Ordnerstil-Einstellungen im hellen Design](docs/screenshots/folder-style-light.png) | ![Wobblechair-Badge-Stil-Einstellungen im hellen Design](docs/screenshots/badge-style-light.png) |
| Dunkles Design: Startbildschirm | Dunkles Design: App-Drawer | Helles Design: Ordnerstil | Helles Design: Badge-Stil |

## Installation

Releases erscheinen auf [GitHub Releases](https://github.com/upbox-org/upbox-launcher/releases), auch `-alpha`-, `-beta`- und `-rc`-Vorabversionen aus unveränderlichen Tags `vX.Y.Z`. Jedes Release enthält `wobblechair-vX.Y.Z.apk` und `wobblechair-vX.Y.Z.apk.sha256`, signiert mit dem Projektzertifikat (`CN=upbox-org`, SHA-256 `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`).

### Obtainium

Das Repository in Obtainium als GitHub-Quelle hinzufügen:

- Repository-URL: `https://github.com/upbox-org/upbox-launcher`
- APK-Filter-Regex: `^wobblechair-v.*\.apk$` (schließt die `.apk.sha256`-Datei aus)
- „Include prereleases“ aktivieren, um auch `-alpha`-, `-beta`- und `-rc`-Builds zu erhalten.

Obtainium folgt den veröffentlichten Release-Tags `vX.Y.Z`.

### Download prüfen

- Zertifikat-SHA-256: `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- `apksigner verify --print-certs wobblechair-vX.Y.Z.apk` (`certificate SHA-256 digest` vergleichen)
- `sha256sum -c wobblechair-vX.Y.Z.apk.sha256` (im Verzeichnis der APK ausführen)

Android installiert Updates nur mit demselben Schlüssel; eine abweichende Signatur bedeutet, dass die Datei nicht aus diesem Projekt stammt. Signierung, Prüfbefehle, Release-Notes und die vollständigen Versionsregeln stehen in [docs/development.md](docs/development.md#releases-obtainium-and-versioning).

### Kompatibilität

Wobblechair wird auf Android 16 (iodeOS mit microG) entwickelt und getestet und setzt Android 8.0 oder neuer voraus (`minSdk` 26). Die Einrichtung als Android-Recents-Anbieter ist ein eigener, nur mit Root möglicher Schritt für Android 16 und wird unten beschrieben. Das Repository enthält außerdem einen Headless-Emulator-Ablauf für API 36 für visuelle Prüfungen; siehe [docs/development.md](docs/development.md#emulator).

## Recents-Anbieter

> **Root-Rechte über ein KernelSU-Next- oder Magisk-kompatibles Root-Modul sind zwingend erforderlich. Es gibt keinen Weg ohne Root, um Wobblechair zum Recents-Anbieter auf Android zu machen.** Android beschränkt `android.permission.MANAGE_ACTIVITY_TASKS` auf die Schutzstufe `signature|recents` und erteilt die Berechtigung beim Start nur dem in `config_recentsComponentName` genannten Paket. Eine normale App, ADB oder ein Nicht-Root-Werkzeug kann diese Erteilung nicht dauerhaft herstellen: Wobblechair braucht ein Root-Modul, das das statische Ressourcen-Overlay zur Bootzeit einbindet und die `system_ext/priv-app`-Kopie von Wobblechair bereitstellt.

Auf Android 16 nutzt Wobblechair das eigenständige KernelSU-Next-Modul [`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md). Es verpackt die signierte Wobblechair-APK als systemlose privilegierte App, erzeugt die XML-Dateien für Privapp-Berechtigungen und die Hidden-API-Whitelist, bindet das statische `QuickSwitchOverlay` beim Start ein und ersetzt sowohl QuickSwitch als auch den früheren `upbox_recents_overlay`-Workaround. Die Modulskripte folgen dem KernelSU-Next- und Magisk-kompatiblen Modulaufbau; getestet ist KernelSU-Next mit einem funktionierenden Magic-Mount-rs-Metamodul. Vollständige Fehlerbilder, Update-Ablauf, Details zum Live-Status und Rettungswege (Deaktivieren, Kill-Switch, KernelSU-Safe-Mode) stehen in der [Modul-README](tools/kernelsu/upbox_recents/README.md).

### Einrichtung mit `upbox-recents-ksu-module.zip`

1. **Sichern und vorbereiten.** Aktuelle Wobblechair-Einstellungen sichern, den Stock-Launcher installiert und aktiviert als Rückfalllösung behalten und Root vorbereiten (KernelSU-Next mit funktionierendem Magic-Mount-rs-Metamodul oder ein kompatibles Root-Modul-Setup). Die Modul-ZIP aus der aktuellen signierten APK bauen:

   ```bash
   ./scripts/apply.sh
   ./scripts/build.sh
   ./tools/kernelsu/upbox_recents/build-module.sh out/upbox-<shortsha>.apk
   ```

   Der Builder prüft Overlay, APK-Paket und -Berechtigungen sowie die ZIP-Integrität und schreibt `out/upbox-recents-ksu-module.zip` (per Git ignoriert).

2. **Modul-Aushängen (Umount modules) für Wobblechair deaktivieren.** In KernelSU-Next Manager das App-Profil für `app.lawnchair.upbox` öffnen und **Umount modules** ausschalten. Das Profil vor dem nächsten Launcher-Start oder Neustart anwenden; sonst sieht der Launcher-Prozess möglicherweise die `system_ext`-Priv-App-Kopie, die Berechtigungs-XMLs oder den Overlay-Mount nicht. Andere Apps behalten ihr Standardprofil.

3. **Modul installieren.** Alte Module `quickswitch` und `upbox_recents_overlay` entfernen (in KernelSU-Next Manager oder mit `ksud module uninstall`), dann `out/upbox-recents-ksu-module.zip` installieren und neu starten. Mit `ksud`:

   ```bash
   adb push out/upbox-recents-ksu-module.zip /data/local/tmp/upbox-recents-ksu-module.zip
   adb shell su -c 'ksud module install /data/local/tmp/upbox-recents-ksu-module.zip'
   adb shell su -c reboot
   ```

   KernelSU-Next Manager kann dieselbe ZIP direkt installieren. Das QuickSwitch-Skript nicht erneut ausführen. Bei der Installation löscht `customize.sh` einen veralteten Kill-Switch, setzt Ausführungsrechte auf `action.sh`, `post-fs-data.sh` und `service.sh` (und Leserechte auf `status.sh`) und warnt vor einem übrig gebliebenen QuickSwitch-Modul oder einer Update-Überlagerung.

4. **`/data/app/`-Update-Überlagerung vermeiden.** `adb shell pm path app.lawnchair.upbox` prüfen; bei aktivem Modul sollte `package:/system_ext/priv-app/Wobblechair/Wobblechair.apk` erscheinen. Zeigt der Befehl `/data/app/...`, überlagert eine Benutzerinstallation die System-App als `UPDATED_SYSTEM_APP`: zuerst Wobblechair sichern, dann `adb shell su -c 'pm uninstall-system-updates app.lawnchair.upbox'` ausführen und neu starten. Bei Änderungen an Wobblechair das Modul neu bauen und installieren; keine normale Benutzer-APK über die Modul-Kopie installieren.

5. **Prüfen.** Die KernelSU-Next-Modulkarte liest den Live-Status aus `module.prop` (erwartet: `[OK] Active: overlay mounted, MANAGE_ACTIVITY_TASKS granted`); auf **Action** tippen, um `action.sh` auszuführen und den Bericht zu aktualisieren. Vom Host aus ausführen:

   ```bash
   ./tools/kernelsu/upbox_recents/verify-device.sh
   ./tools/kernelsu/upbox_recents/verify-device.sh out/upbox-<shortsha>.apk
   ```

   Das Host-Skript prüft Overlay-Mount und Log, Kill-Switch, `MANAGE_ACTIVITY_TASKS`, das alte Overlay, `codePath`, Update-Überlagerung, `TouchInteractionService`, Skriptrechte, dynamischen Status und (mit APK-Argument) die SHA-256 der installierten APK. In Wobblechair ist **Einstellungen > Recents screen** (deutsch **Zuletzt verwendet**) immer sichtbar und zeigt eine Live-Statuskarte **Status des Anbieters für „Zuletzt verwendet“** mit Aktiv/Nicht aktiv, Diagnose des Inaktiv-Grunds, Komponenten-/Berechtigungs-/Quickstep-Status und Aktualisieren; die Anpassungsoptionen werden freigeschaltet, sobald der Status Aktiv ist. Statuswerte `[WARN]`, `[SKIP]` oder `[ERR]` und Rettungswege stehen in der Modul-README. Hintergrund zu Direct Boot und der Gerätetest stehen in [docs/direct-boot.md](docs/direct-boot.md); QuickSwitch-Recherche und Rückbau stehen in [docs/quickswitch.md](docs/quickswitch.md).

## Lokaler Build

Voraussetzungen (JDK 21, Android SDK 37.2, Signing-Keystore), Keystore-Backup-Warnung, Emulator, Tests und CI stehen in [docs/development.md](docs/development.md).

```bash
./scripts/apply.sh
./scripts/test.sh
./scripts/build.sh
adb install -r out/upbox-<shortsha>.apk
UPBOX_RELEASE_TAG=v0.2.0-beta.1 ./scripts/build.sh
```

| Befehl | Zweck |
| --- | --- |
| `./scripts/apply.sh` | Setzt `work/` auf den gepinnten Upstream-Commit zurück, kopiert `overlay/` und wendet `patches/` an. |
| `./scripts/test.sh` | Führt Versions- und JVM-Tests aus. |
| `./scripts/build.sh` | Baut und signiert die Release-APK nach `out/`. |
| `./scripts/update.sh` | Testet einen neuen Upstream-Commit oder Branch, bevor er in `upstream.lock` gepinnt wird. |
| `./scripts/mkpatch.sh` | Schreibt eine markierte Overlay-Änderung in `work/` als neue Patch-Datei. |
| `./scripts/patch-stats.sh` | Prüft Patch-Bereiche und Changed-Line-Budgets in `patches/BUDGETS`. |
| `./scripts/emu.sh` | Verwaltet den Headless-Android-16-Emulator für Screenshots und Geräteprüfungen. |
| `./tools/kernelsu/upbox_recents/build-module.sh <apk>` | Baut `out/upbox-recents-ksu-module.zip` für den Root-Recents-Anbieter. |

## Dokumentation

| Dokument | Inhalt |
| --- | --- |
| [docs/features.md](docs/features.md) | Ausführliche Funktionshandbücher: Branding, Recents-Anbieterstatus und Anpassung, Gesten, Wischaktionen, App-Drawer, Suche, Badges, Ordner, Backups, Datenschutz und Schriften (englisch). |
| [docs/development.md](docs/development.md) | Overlay- und Patch-Stack, Voraussetzungen, lokaler Ablauf, Recents-Anbieter-Modul, Releases, Upstream-Hooks, Emulator, CI, Secrets und App-Icon (englisch). |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Audit der Google-Abhängigkeiten und De-Googling-Status (deutsch). |
| [docs/quickswitch.md](docs/quickswitch.md) | QuickSwitch-Recherche, Rückbau und Overview-Karte auf Android 16 als Hintergrund für das eigenständige [upbox_recents-Modul](tools/kernelsu/upbox_recents/README.md) (englisch). |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct-Boot-Fix gegen den Crashloop des Recents-Anbieters vor dem ersten Entsperren, inklusive Gerätetest (englisch). |
| [tools/kernelsu/upbox_recents/README.md](tools/kernelsu/upbox_recents/README.md) | Eigenständiges Recents-Anbieter-Modul für Android 16 (nur mit Root): Build, Installation, Live-Status, Verifikation, Updates und Rettungswege (englisch). |
| [art/icon/README.md](art/icon/README.md) | App-Icon-Pixelvorlage, Raster und Regenerierung (englisch). |

## Danksagung und Lizenz

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair), GPL-3.0, aufbauend auf Android Launcher3. Die `LICENSE.txt` im gepinnten Upstream-Checkout enthält die Apache License 2.0 für die Lawnchair-/Launcher3-Basis.
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher), GPL-3.0-or-later; Startbildschirm-Gesten und Backup/Wiederherstellung sind daraus portiert.
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2, MIT; Herkunft und Lizenztext stehen in `overlay/upbox/third_party/pixelarticons/README.md`.
- **Fontsource:** [fontsource.org](https://fontsource.org); heruntergeladene Schriften bleiben unter ihren jeweiligen Upstream-Lizenzen, meist SIL OFL 1.1.
- **Repository-Lizenz:** Overlay und Patches stehen unter denselben Bedingungen wie Lawnchair, sofern eine Datei nichts anderes sagt; siehe `LICENSE.txt` im Lawnchair-Checkout in `work/`.

Wobblechair ist ein unabhängiger Community-Fork und steht in keiner Verbindung zu den Projekten Lawnchair oder Android und wird von ihnen nicht unterstützt.
