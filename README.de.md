# Wobblechair

Ein unabhängiger, entgoogelter Fork von [Lawnchair](https://github.com/LawnchairLauncher/lawnchair) 16-dev für Android.

Nicht mit den Projekten Lawnchair oder Android verbunden oder von ihnen unterstützt. Ein Großteil des Codes ist KI-generiert; Änderungen werden vor einem Release geprüft und auf einem echten Gerät (Android 16, iodeOS mit microG) getestet.

English version: [README.md](README.md)

| Startbildschirm | Ordner | Zuletzt verwendet | App-Übersicht |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/de/home-dark.webp" alt="Wobblechair Startbildschirm im dunklen Design mit drei Ordnern, vier Apps und einem Dock mit vier Symbolen auf einer Pixel-Art-Nachtstraße" width="220"> | <img src="docs/screenshots/de/folder-open-dark.webp" alt="Geöffneter Ordner im dunklen Design mit neun Apps in einem abgerundeten Rechteck mit dünnem cyanfarbenem Rand über dem Hintergrundbild" width="220"> | <img src="docs/screenshots/de/recents-standard-dark.webp" alt="Zuletzt verwendet im Standardlayout mit fokussierter F-Droid-Karte in der Mitte, Info-Pille, vier Schnellaktionen und Schnellleiste mit Zahlen-Badges und Schloss" width="220"> | <img src="docs/screenshots/de/drawer-dark.webp" alt="App-Übersicht im dunklen Design mit Suchleiste unten, Tabs Alle, Privat, Geschäftlich und Medien sowie einem Raster mit vier Spalten" width="220"> |

## Inhalt

- [Was Wobblechair zu Lawnchair hinzufügt](#was-wobblechair-zu-lawnchair-hinzufügt)
  - [Zuletzt verwendet](#zuletzt-verwendet)
  - [Ordner und Badges](#ordner-und-badges)
  - [App-Übersicht und Suche](#app-übersicht-und-suche)
  - [Gesten und Wisch-Aktionen](#gesten-und-wisch-aktionen)
  - [Symbole und Schriftarten](#symbole-und-schriftarten)
  - [Backups und Privatsphäre](#backups-und-privatsphäre)
  - [Kein Google als Standard](#kein-google-als-standard)
- [Im Vergleich zu Lawnchair](#im-vergleich-zu-lawnchair)
- [Installation](#installation)
- [Recents-Anbieter (Root erforderlich)](#recents-anbieter-root-erforderlich)
- [Geräteprüfung und Upgrade](#geräteprüfung-und-upgrade)
- [Lokal bauen](#lokal-bauen)
- [Dokumentation](#dokumentation)
- [Credits & Lizenz](#credits--lizenz)

## Was Wobblechair zu Lawnchair hinzufügt

**Stand der Veröffentlichung:** [v0.2.0](https://github.com/upbox-org/upbox-launcher/releases/tag/v0.2.0) ist die letzte veröffentlichte Version. Mit **(0.3.0)** markierte Funktionen gibt es nur in der aktuellen Entwicklungsversion `0.3.0-dev`. Ein Veröffentlichungsdatum steht nicht fest.

### Zuletzt verwendet

Mit Root-Rechten ersetzt Wobblechair den Android-Bildschirm „Zuletzt verwendet“.

| Eigenes Hintergrundbild | Miniaturraster | Suche | Sortierung |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/de/recents-background-dark.webp" alt="Zuletzt verwendet mit weichgezeichnetem rosa Tal-Hintergrundbild und sechs geladenen App-Karten" width="220"> | <img src="docs/screenshots/de/recents-grid-dark.webp" alt="Bildschirmfüllendes Miniaturraster mit acht geladenen App-Karten und lesbaren Namen" width="220"> | <img src="docs/screenshots/de/recents-search-dark.webp" alt="Suche nach er in Zuletzt verwendet mit den vier passenden Karten Rechner, Dateimanager, Kalender und Galerie" width="220"> | <img src="docs/screenshots/de/recents-sort-dark.webp" alt="Geöffnetes Sortiermenü mit Neueste zuerst und blauem Pfeil, A bis Z und Gesperrte zuerst über dem Miniaturraster" width="220"> |

- **Layouts (0.3.0):** Standard plus mehrere experimentelle Ansichten, zum Beispiel das Miniaturraster.
- **Eigenes Hintergrundbild:** eigenes Bild mit optionaler Unschärfe. **Infoleiste (0.3.0):** freier Speicher und offene Apps im Blick.
- **App-Symbol-Schnellleiste:** standardmäßig aus; Punkte oder Zahlen für Benachrichtigungen optional in drei Größen; Schloss bei gesperrten Apps. **(0.3.0)**
- **Suche und Sortierung (0.3.0):** offene Apps über einen Teil ihres Namens finden und die Karten nach Nutzung, Name oder Sperre sortieren, jeweils in beide Richtungen. Standardmäßig aus; einschalten unter **Einstellungen > Zuletzt verwendet > Layout & Ansichten > Such- und Sortierleiste anzeigen**.
- **Einhandbedienung (0.3.0):** Karten in Reichweite holen oder für Aktionen nach unten wischen.

Mehr: [Zuletzt verwendet](docs/features.md#recents-screen-and-provider-status)

### Ordner und Badges

Ordner, Badges und Beschriftungen lassen sich frei gestalten.

| Ordnerstil (hell) | Benachrichtigungs-Badges (hell) |
| :---: | :---: |
| <img src="docs/screenshots/de/folder-style-light.webp" alt="Ordnerstil-Einstellungen im hellen Design mit Live-Vorschau eines geschlossenen Squircle-Ordners und eines geöffneten abgerundeten Ordners" width="300"> | <img src="docs/screenshots/de/badges-light.webp" alt="Benachrichtigungs-Badges im hellen Design mit Live-Vorschau von Pillen-Badges mit 12 auf hellem und dunklem Hintergrund" width="300"> |

- **Ordnerstil:** Geschlossene und geöffnete Ordner erhalten eigene Form, Farbe, Rand und Vorschau.
- **Vorschau und Beschriftungen:** Raster, Stapel oder nur die erste App; Beschriftungen von Ordnern und Dock lassen sich ausblenden.
- **Benachrichtigungs-Badges:** Punkt oder Zahl in verschiedenen Formen und Farben.
- **Arbeitsprofil-Badge:** Standard, Symbol, Punkt, Ring oder eigenes eingefärbtes Bild.

Mehr: [Ordner und Badges](docs/features.md#folder-and-notification-badge-styling)

### App-Übersicht und Suche

Finde Apps auf deine Art: Suchleiste unten, eigene Tabs und zusätzliche Suchtreffer; die Schaltfläche zum Pausieren von Arbeits-Apps ist optional und standardmäßig aus **(0.3.0)**.

| Einheitenumrechnung | Nextcloud-Dateien |
| :---: | :---: |
| <img src="docs/screenshots/de/search-conversion-dark.webp" alt="Suche in der App-Übersicht nach 5 mi in km mit dem Ergebnis 8.04672 km und Brave-Webvorschlägen" width="220"> | <img src="docs/screenshots/de/search-nextcloud-dark.webp" alt="Suche in der App-Übersicht nach reise mit drei eigenen Dateien aus Nextcloud: Reiseplan 2027.ods, Packliste Reise.md und Reisekosten.pdf" width="220"> |

- **Suchleiste unten:** Pille oder transparent (0.3.0); die Tabs Privat und Geschäftlich bleiben beim Scrollen oben.
- **Tags und Tabs:** Apps mit Tags gruppieren, eigene Tabs anlegen und Privat und Geschäftlich gemischt anzeigen.
- **Mehr Suchergebnisse (standardmäßig aus):** App-Tags, Einheiten- und Währungsumrechnung, Kalendertermine und eigene Nextcloud-Dateien.
- **Menüs und Tastatur:** Menüs bleiben auf dem Bildschirm, Dialoge über der Tastatur.

Mehr: [App-Übersicht und Suche](docs/features.md#app-drawer-search-bar)

### Gesten und Wisch-Aktionen

Lege fest, was Startbildschirm und Symbole auf Wischen, Tippen, Zusammenziehen oder Drehen tun.

| Gesten | Webhook-Editor |
| :---: | :---: |
| <img src="docs/screenshots/de/gestures-dark.webp" alt="Gesten-Einstellungen mit Aktionen für Wischen nach oben, unten, links, rechts und Doppeltippen" width="220"> | <img src="docs/screenshots/de/swipe-webhook-dark.webp" alt="Webhook-Editor für eine Wisch-nach-oben-Aktion mit Name Gute Nacht, example.org-URL, POST-Methode und Zeitlimit" width="220"> |

- **13 Gesten:** fünf aus Lawnchair plus acht neue Wisch-, Doppeltipp-Wisch-, Zoom- und Drehgesten.
- **Jede Aktion:** App, Verknüpfung oder Webanfrage öffnen, Vorlage nutzen oder Arbeitsprofil umschalten.
- **Wischen pro Symbol:** Jedes Startbildschirm- oder Dock-Symbol bekommt eine eigene Wisch-nach-oben-Aktion und einen Pfeil-Hinweis.
- **Anpassen:** Vibration, Empfindlichkeit, Pfeil-Hinweis und ein Testbereich für Gesten.

Mehr: [Gesten](docs/features.md#gestures)

### Symbole und Schriftarten

Ergänze dein Icon-Pack und wähle Schriftarten ohne Google-Dienste.

| Fallback-Symbole |
| :---: |
| <img src="docs/screenshots/de/fallback-icons-dark.webp" alt="Vorschau nicht abgedeckter Apps mit ursprünglichen und erzeugten gepixelten Symbolen nebeneinander" width="300"> |

- **Fallback-Symbole:** standardmäßig aus; Eingefärbt, Eingefärbt + verpixelt oder Monogramm füllen Lücken im Icon-Pack.
- **Eigenes Symbol gewinnt:** Ein selbst gewähltes Symbol für eine App hat weiterhin Vorrang.
- **Pixelarticons:** 1.036 freie Symbole für Badges, Fallback-Symbole und die Symbolauswahl enthalten.
- **Schriftarten:** Die experimentelle Schriftauswahl lädt Schriften von Fontsource ohne Google-Dienste.

Mehr: [Fallback-Symbole](docs/features.md#fallback-icons)

### Backups und Privatsphäre

Sichere dein Setup und halte ausgewählte Apps aus dem Blick.

| Einstellungen für den Sichtschutz |
| :---: |
| <img src="docs/screenshots/de/privacy-dark.webp" alt="Sichtschutz für versteckte Apps mit aktiviertem Schalter, Suchbegriff-Feld und Gestenauswahl" width="300"> |

- **Manuelle Backups:** Schriften, Hintergründe und eigene Symbole sichern; ältere Lawnchair-Backups lassen sich weiterhin importieren.
- **Automatische Backups:** standardmäßig aus; Ordner, Zeitabstand und Anzahl der Backups wählen.
- **Einstellungsdatei:** Einstellungen exportieren und importieren, mit Vorschau vor jeder Übernahme.
- **Sichtschutz:** Apps hinter einem Schlüsselwort oder einer Geste und deiner Bildschirmsperre verbergen.

Mehr: [Backups und Privatsphäre](docs/features.md#automatic-backups-settings-file-and-privacy-screen)

### Kein Google als Standard

Wobblechair funktioniert ohne Google-Apps und -Dienste.

- **Suche:** Brave Search ist Standard für Suchleiste und Webvorschläge in der App-Übersicht; Google bleibt wählbar.
- **Jeder App-Store:** Store-Links öffnen deinen installierten Store; Download-Schaltflächen verschwinden ohne Store.
- **Versteckte Google-Modi:** Google-Modi in „Auf einen Blick“, Google-Suchleiste und Lens verschwinden ohne Google-Apps.
- **Frischer Start:** Neue Installationen haben keinen Google-Ordner und keine Play-Store-Verknüpfungen.

Mehr: [Kein Google als Standard](docs/features.md#no-google-by-default)

## Im Vergleich zu Lawnchair

| Bereich | Lawnchair | Wobblechair |
| --- | --- | --- |
| Zuletzt verwendet | Standardkarten, Hintergrunddeckkraft, Schnellaktionen, Eckenradius | Eigene Layouts, Infoleiste, Schnellleiste und Suche (0.3.0); Hintergrund (mit Root) |
| Gesten und Wisch-Aktionen | Fünf Startseiten-Gesten, eingebaute Aktionen, Arbeitsprofil-Schaltfläche | Acht weitere Gesten, Webhooks, Vorlagen, Wisch-Aktion pro Symbol |
| App-Übersicht und Suche | Tabs Privat/Geschäftlich, versteckte Apps, Ordner, lokale Suche | Suchleiste unten, eigene Tabs und Tags, zusätzliche Suchtreffer |
| Ordner und Badges | Ordnerform, Farbe und Deckkraft, Benachrichtigungspunkte | Ränder, Vorschau-Stile, eigene Badge-Stile |
| Symbole und Schriften | Icon-Packs, Themed Icons, Google-Schriftanbieter | Fallback-Symbole, 1.036 mitgelieferte Symbole, Fontsource ohne Google |
| Backups | Manuelles Backup, Nova-Import | Neues Backup-Format, automatische Backups, JSON-Export und -Import |
| Privatsphäre | Liste versteckter Apps, versteckte Apps in der Suche | Sichtschutz mit Schlüsselwort oder Geste und Gerätesperre |
| Google als Standard | Google-Suche, Play-Store-Links, reine Google-Modi | Brave als Standard, jeder App-Store, Google-Modi ausgeblendet |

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

Die Skripte für Geräteprüfung und Upgrade erscheinen mit 0.3.0 (derzeit `0.3.0-dev`); in v0.2.0 sind sie nicht enthalten.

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

Wobblechair erweitert Lawnchair, ohne das Upstream-Repository zu ändern: `upstream.lock` pinnt den Basis-Commit, neuer Code liegt in `overlay/` und `patches/` enthält kleine `upbox:`-Hooks.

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
- **Screenshots:** Symbole und Hintergrundbild in den Screenshots: Retro Mode - Icon Pack (Neon) von Moertel Pixel Art (Stefanie Grunwald), eine kostenpflichtige App aus [Google Play](https://play.google.com/store/apps/details?id=app.moertel.retro.iconpack.neon). Sie ist nicht Teil von Wobblechair.
- **Repository-Lizenz:** Overlay und Patches unterliegen den Lizenzbedingungen von Lawnchair, sofern eine Datei nichts anderes angibt.
