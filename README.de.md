# Wobblechair

Ein größtenteils vibe-codeter Lawnchair-Fork. Er funktioniert, meistens.

Ein Großteil des Codes ist KI-generiert; Änderungen werden vor einem Release auf einem echten Gerät geprüft.

Englische Hauptfassung: [README.md](README.md)

## Warum Wobblechair?

Wobblechair ist mein persönlicher, von Google befreiter Lawnchair-16-dev-Overlay- und Patch-Stack für den täglichen Einsatz auf Android 16 (getestet auf iodeOS mit microG). Upstream Lawnchair bleibt unangetastet, damit sich neue Upstream-Commits weiter leicht pinnen und testen lassen; der Launcher funktioniert ohne proprietäre Google-Dienste und ergänzt die folgenden Funktionen.

**Zusätzlich zu Lawnchair 16-dev**

- **Arbeitsprofil-Badge:** konfigurierbarer Stil mit 1.000+ Pixelarticons, eigenen Bildern, Einfärbung und Farben.
- **Gesten und Aktionen:** 13 Startbildschirm-Gesten sowie App-Verknüpfungen, Activities, Intents und Webhooks, inklusive Wisch-nach-oben-Aktionen pro Symbol.
- **App-Drawer:** optionale untere Suchleiste mit fixierten Tabs, App-Tags, eigenen Tabs und gemischter Privat-/Arbeitsliste.
- **Ordner- und Badge-Stil:** Nova-ähnliche Ordnerformen, Farben, Rahmen und Vorschauen sowie konfigurierbarer Inhalt und Formen für Benachrichtigungs-Badges.
- **Suche:** optionale Nextcloud-Dateisuche, Offline-Einheitenumrechnung, EZB-Währungsumrechnung und Kalenderergebnisse neben App-Tags.
- **Fallback-Symbole und Schriften:** optional generierte Fallback-Symbole für Apps ohne Icon-Pack-Eintrag und Google-freie Schrift-Downloads über Fontsource.
- **Datenschutz und Daten:** Sichtschutz für versteckte Apps, automatische Sicherungen bei Änderungen, JSON-Export und -Import der Einstellungen sowie optionale bitweather-Smartspace-Ansicht.
- **Releases:** signierte APK-Releases mit deterministischen versionCodes, kompatibel mit Obtainium-Updates.

**Bewusst entfernt oder deaktiviert**

- Der Font-Provider der Google Play-Dienste ist durch Fontsource ersetzt, damit Schrift-Downloads nicht von GMS abhängen.
- Google-Suchstandardwerte sind durch Brave Search ersetzt; der Feed-/Minus-One-Platz bleibt für externe Feed-Brücken offen, statt auf Google zu setzen.
- Kaputte reine Google-At-a-Glance-Modi werden ausgeblendet, wenn die Google-App fehlt; es bleiben keine toten Einträge.
- Fest verdrahtete Play-Store-Weblinks sind durch `market://`-Intents ersetzt, die jeder installierte Store verarbeitet (zum Beispiel Aurora Store oder F-Droid).

Das Ziel ist einfach: ein Launcher, der nicht auf proprietäre Google-Dienste angewiesen ist, auf von Google befreiten Geräten gleich funktioniert und die Patch-Fläche klein genug für regelmäßige Upstream-Updates hält. Die verbleibende Google-Feed-/Minus-One-Integration (G1) ist im [Google-Abhängigkeits-Audit](docs/google-dependency-audit.md) dokumentiert.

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

Obtainium folgt den veröffentlichten Release-Tags `vX.Y.Z`. Prüfbefehle, Release-Notes und die vollständigen Versionsregeln stehen in [docs/development.md](docs/development.md#releases-obtainium-and-versioning).

## Lokaler Build

Voraussetzungen (JDK 21, Android SDK 37.2, Signing-Keystore), Keystore-Backup-Warnung, Emulator, Tests und CI stehen in [docs/development.md](docs/development.md).

```bash
./scripts/apply.sh
./scripts/test.sh
./scripts/build.sh
adb install -r out/upbox-<shortsha>.apk
UPBOX_RELEASE_TAG=v0.2.0-beta.1 ./scripts/build.sh
```

`apply.sh` wendet Overlay und Patch-Stack auf `work/` an; `test.sh` führt die Versions- und JVM-Tests aus; `build.sh` schreibt eine signierte APK nach `out/`.

## Dokumentation

| Dokument | Inhalt |
| --- | --- |
| [docs/features.md](docs/features.md) | Ausführliche Funktionshandbücher: Gesten, Wischaktionen, App-Drawer, Suche, Badges, Ordner, Backups, Datenschutz, Schriften und bitweather (englisch). |
| [docs/development.md](docs/development.md) | Overlay- und Patch-Stack, Voraussetzungen, lokaler Ablauf, Releases, Upstream-Hooks, Emulator, CI, Secrets und App-Icon (englisch). |
| [docs/upbox/SMARTSPACE.md](docs/upbox/SMARTSPACE.md) | Upstream-Untersuchung und Integration der bitweather-Smartspace-Ansicht (englisch). |
| [docs/google-dependency-audit.md](docs/google-dependency-audit.md) | Audit der Google-Abhängigkeiten und De-Googling-Status (deutsch). |
| [docs/quickswitch.md](docs/quickswitch.md) | QuickSwitch-Recherche und Rückbau als Hintergrund für das kombinierte [upbox_recents-Modul](tools/kernelsu/upbox_recents/README.md) auf Android 16 (englisch). |
| [docs/direct-boot.md](docs/direct-boot.md) | Direct-Boot-Fix gegen den Crashloop des Recents-Anbieters vor dem ersten Entsperren, inklusive Gerätetest (englisch). |
| [art/icon/README.md](art/icon/README.md) | App-Icon-Pixelvorlage, Raster und Regenerierung (englisch). |

## Recents-Anbieter

Wobblechair als Recents-Anbieter auf Android 16 nutzt das einzelne eigenständige KernelSU-Next-Modul
[`tools/kernelsu/upbox_recents`](tools/kernelsu/upbox_recents/README.md), das QuickSwitch und den
früheren `upbox_recents_overlay`-Workaround ersetzt. Die Modul-README beschreibt den reproduzierbaren
Build, die Migration von QuickSwitch plus `upbox_recents_overlay`, das KernelSU-Next-App-Profil
(„Umount modules“ für `app.lawnchair.upbox` aus), Verifikation, Updates und Rettungswege. Hintergrund
zu Direct Boot und der Test auf dem Gerät stehen in [docs/direct-boot.md](docs/direct-boot.md);
QuickSwitch-Recherche und Rückbau stehen in [docs/quickswitch.md](docs/quickswitch.md).

## Danksagung und Lizenz

- **Lawnchair 16-dev:** [LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair), GPL-3.0, aufbauend auf Android Launcher3. Die `LICENSE.txt` im gepinnten Upstream-Checkout enthält die Apache License 2.0 für die Lawnchair-/Launcher3-Basis.
- **Fugueti Launcher:** [fugueti/launcher](https://github.com/fugueti/launcher), GPL-3.0-or-later; Startbildschirm-Gesten und Backup/Wiederherstellung sind daraus portiert.
- **Pixelarticons:** [halfmage/pixelarticons](https://github.com/halfmage/pixelarticons) 2.4.2, MIT; Herkunft und Lizenztext stehen in `overlay/upbox/third_party/pixelarticons/README.md`.
- **Fontsource:** [fontsource.org](https://fontsource.org); heruntergeladene Schriften bleiben unter ihren jeweiligen Upstream-Lizenzen, meist SIL OFL 1.1.
- **Repository-Lizenz:** Overlay und Patches stehen unter denselben Bedingungen wie Lawnchair, sofern eine Datei nichts anderes sagt; siehe `LICENSE.txt` im Lawnchair-Checkout in `work/`.

Wobblechair ist ein unabhängiger Community-Fork und steht in keiner Verbindung zu den Projekten Lawnchair oder Android und wird von ihnen nicht unterstützt.
