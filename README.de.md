# Wobblechair

Ein größtenteils vibe-codeter Lawnchair-Fork. Er funktioniert, meistens.

Ein Großteil des Codes ist KI-generiert; Änderungen werden vor einem Release auf einem echten Gerät geprüft.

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

Das Ziel ist einfach: ein Launcher, der nicht auf proprietäre Google-Dienste angewiesen ist, auf von Google befreiten Geräten gleich funktioniert und die Patch-Fläche klein genug für regelmäßige Upstream-Updates hält.

## Visuelle Übersicht

_Für Screenshots und kurze animierte Vorschauen reserviert. Ersetze einen Platz bei Bedarf durch ein Markdown-Bild oder GIF mit kurzer Bildunterschrift._

| Startbildschirm | App-Drawer | Ordner und Badges |
| :---: | :---: | :---: |
| Screenshot / Vorschauplatz | Screenshot / Vorschauplatz | Screenshot / Vorschauplatz |

| Gesten und Suche | Datenschutz und Sicherungen | Einstellungen |
| :---: | :---: | :---: |
| Screenshot / Vorschauplatz | Screenshot / Vorschauplatz | Screenshot / Vorschauplatz |

> Deutsche Fassung (ergänzend). Die primäre, aktuelle Dokumentation ist [README.md](README.md).

Recents-Anbieter über QuickSwitch auf Android 16 (Untersuchung, Einrichtung, Rückbau und Overview-Karte, englisch): [docs/quickswitch.md](docs/quickswitch.md).

Kurzfassung Crashanalyse (16.12.2026, keine Logs): Wahrscheinlichste Auslöser sind ein Quickstep-/Android-16-Framework-Mismatch auf iodéOS (u. a. fingerprint-abhängige Recents-AIDL und bekannte Lawnchair-16-QuickSwitch-Crashmeldungen auf LineageOS 23.2) sowie eine davon ausgelöste SystemUI-/Launcher-Crash-Schleife. Fehlende Privapp-/Hidden-API-Allowlist-Einträge sind mittel wahrscheinlich; Konflikt zwischen systemisierter und Daten-App-Kopie sowie Paket-/Signaturprüfungen sind schwach belegt, ein Build ohne Quickstep ist ausgeschlossen. Vor dem nächsten Versuch Backup anlegen, Stock-Launcher behalten, `scripts/quickswitch-capture.sh` starten (schreibt nur nach `~/qs-logs`, nie ins Repo) und Logs nie ungeprüft teilen oder committen; Ablauf, Rollback und Suchmuster stehen in [docs/quickswitch.md](docs/quickswitch.md).

Persönlicher Lawnchair-Build als Overlay – ohne Fork der Lawnchair-Historie.
Upstream bleibt unangetastet; eigene Änderungen liegen als neue Dateien und als
minimale, markierte Hooks auf einem gepinnten Commit.

## Konzept

Dieses Repo enthält keinen Launcher-Code. `upstream.lock` pinnt einen Commit aus
[LawnchairLauncher/lawnchair](https://github.com/LawnchairLauncher/lawnchair)
(Branch `16-dev`). Darüber liegen:

| Pfad | Inhalt |
| --- | --- |
| `overlay/` | Ausschließlich neue Dateien: `upbox/src` (Launcher-Code), `upbox/res` (Ressourcen), `upbox/tests` (JVM-Tests), `upbox/third_party` (Herkunft und Lizenz der Pixelarticons) und die Brücke `platform_frameworks_libs_systemui/iconloaderlib/src/com/android/launcher3/icons/UpboxBadgeOverride.java` im iconloaderlib-Submodul. |
| `patches/` | Geordneter Patch-Stack `NNNN-thema.patch`, angewendet in Namensreihenfolge. Jede geänderte Zeile trägt `upbox:` oder liegt in einem markierten Block. `patches/BUDGETS` begrenzt Nummernkreise und Zeilenbudgets. Ein Patch darf Dateien im Submodul `platform_frameworks_libs_systemui` ändern; er wird dort mit `git apply -pN --3way` angewendet und als eigener Commit abgelegt. |
| `scripts/` | `apply.sh`, `update.sh`, `mkpatch.sh`, `patch-stats.sh`, `build.sh`, `test.sh`, `test-release-version.sh`, `emu.sh` und gemeinsame Helfer. |
| `.github/workflows/` | Release-Build und wöchentlicher Upstream-Check. |
| `VERSION` | Nächste Version ohne führendes `v` (strenges SemVer); auf `dev` mit Suffix `-dev` erlaubt; der Release-Tag `v<VERSION>` verlangt eine Version ohne `-dev`. |
| `work/` | Wegwerf-Checkout des Lock-Commits (gitignored). Wird nie committet. |

Neue Upstream-Commits werden per `update.sh` getestet und erst nach vollem PASS
gepinnt. Das erste eigene Feature ist das konfigurierbare Arbeitsprofil-Badge.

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

./scripts/apply.sh                  # work/ frisch aus upstream.lock + overlay + Patch-Stack
./scripts/apply.sh --upto 0001      # nur bis einschließlich Patch 0001
./scripts/build.sh                  # signierte APK aus VERSION -> out/upbox-<shortsha>.apk
UPBOX_RELEASE_TAG=v0.1.0-beta.1 ./scripts/build.sh  # Release-Namen; Tag muss zu VERSION passen
adb install -r out/upbox-<shortsha>.apk
```

`apply.sh` setzt `work/` hart auf den Lock-Commit zurück, initialisiert die
Upstream-Submodule, kopiert `overlay/` (verweigert das Überschreiben von
Upstream-Dateien), verlinkt `keystore.properties` und wendet die Patches in
Namensreihenfolge mit `git apply --3way` an. Nach jedem Patch entsteht in
`work/` ein lokaler Commit `upbox-patch: <datei>`; Overlay-Dateien bleiben
unversioniert. Ausgabe ist `PASS`/`FAIL` pro Patch. Bei einem Fehler stoppt der
Lauf, `work/` bleibt mit Konfliktmarkern liegen, `work/.upbox-state` nennt den
fehlgeschlagenen Patch, und das Skript endet mit Exit 1. Ignorierte Build-Caches
in `work/` bleiben erhalten.

`build.sh` baut `assembleLawnWithQuickstepGithubRelease` (der offizielle
GitHub-Release-Task, ermittelt über `./gradlew tasks --all`) mit
`--max-workers=2` und prüft die Signatur mit `apksigner`. Jeder Build liest
`VERSION` (oder prüft `UPBOX_RELEASE_TAG` dagegen) und übergibt `versionName`
und `versionCode` über den `upbox:`-Hook in `patches/0002-upbox-version.patch`
an Gradle; ohne diese Werte bricht Gradle ab, ein Upstream-Fallback für den
`versionCode` gibt es nicht mehr. Das gilt für lokale Builds,
`workflow_dispatch`-Läufe und Tag-Builds gleichermaßen. Ohne Release-Tag
landet die APK unter `out/upbox-<shortsha>.apk`, mit
`UPBOX_RELEASE_TAG=vX.Y.Z` unter `out/wobblechair-vX.Y.Z.apk` plus
`out/wobblechair-vX.Y.Z.apk.sha256`. Ausgegeben wird nur der
Zertifikat-SHA-256.

`test.sh` führt zuerst `scripts/test-release-version.sh` aus (Tabelle der
versionCode-Formel, Grenzen, Reihenfolge, ungültige Pre-Release-Labels,
Tag-Abgleich und `-dev`-Regel) und danach die JVM-Tests in `work/upbox/tests`
aus (Badge: Standardwerte
bei leeren Preferences, Roundtrip, Reset, Migration der alten Stile,
Unbekannt-Fallback, Symbolsuche, zuletzt verwendete Symbole,
Bild-Verkleinerung, ARGB-Parsing;
Gesten: 35 Zustands- und Erkennungstests für alle 13 Gesten plus drei
Gruppen- und Sprachtest; Aktionen: sieben Webhook-Validierungstests, vier
Vorlagen-Auflösungstests und sechs Tests zur Unterscheidung von Wischen, Tippen
und Ziehen; Drawer: fünfzehn Layout-/Tab-/Settled-Row-Tests, elf Tests für die
Sheet-IME/Scroll- und monotone Übergangsgeometrie, sieben Tests für die
Präferenz-Migration und ein Port-Wächter; Suche: Tag-Treffer,
Einheiten-Parser und Umrechnungen aller Dimensionen, EZB-XML-Parsing,
Tages-Cache und Offline-Fallback, Nextcloud-Login-Flow-v2- und
OCS-Antwort-Parsing aus einer Fixture sowie Standardwerte der Schalter;
Schriften: ID-Abbildung,
URL-Auswahl aus einer Fontsource-API-Antwort, Cache-Treffer/-Fehltreffer und
Ablehnung kaputter TTF-Dateien; Popup: elf Platzierungs- und
Scroll-Entscheidungstests für Bildschirmhöhen, Insets und Eintragszahlen;
Fallback-Symbole: Aus-Standard, Einstellungs-Roundtrip, Palette- und
Formerkennung des Icon-Packs, 24×24-Pixelierung mit Nearest Neighbour,
Monogramm-Initialen samt Pixelfont und Cache-Schlüssel; Daten: Entprellung automatischer Sicherungen, Inhalts-Hash, Benennung und Aufbewahrung ohne Löschen manueller Sicherungen, stabiler JSON-Export, Roundtrip, Diff, Warnung bei unbekannten Schlüsseln, Validierungsfehler sowie Regeln für versteckte Apps und den geheimen Zugang). Der
Test-Build kompiliert nur die Android-freien Dateien aus
`upbox/src/app/upbox/badge/model`, `upbox/src/app/upbox/gestures/engine`,
`upbox/src/app/upbox/actions/model`, `upbox/src/app/upbox/drawer/model`,
`upbox/src/app/upbox/search/model`, `upbox/src/app/upbox/fonts/model`,
`upbox/src/app/upbox/fallback/model`, `upbox/src/app/upbox/popup/model`,
`upbox/src/app/upbox/data/model`, `upbox/src/app/upbox/privacy/model` und
`upbox/src/app/upbox/drawer/DrawerGeometry.java`; ein vorheriger `apply.sh`
ist nötig.

Der Robolectric-Test des `MotionEventAdapter` (vier Tests mit echten
`MotionEvent`-Objekten) läuft im App-Modul, weil er Android-Klassen braucht:

```bash
cd work && ./gradlew testLawnWithQuickstepGithubDebugUnitTest --tests 'app.upbox.gestures.*'
```

## Releases und Obtainium

Releases sind öffentliche GitHub-Releases auf `upbox-org/upbox-launcher`, gebaut
aus unveränderlichen Tags `vX.Y.Z`. Die ausführliche Fassung steht in
[README.md](README.md).

- Obtainium: Repository-URL `https://github.com/upbox-org/upbox-launcher`,
  APK-Filter-Regex `^wobblechair-v.*\.apk$`; „Include prereleases“ nur für
  `-alpha`/`-beta`/`-rc` aktivieren.
- Signaturzertifikat (`CN=upbox-org`) SHA-256:
  `1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`
- Version: `VERSION` enthält die Version ohne `v` (strenges SemVer 2.0.0);
  auf `dev` ist das genaue Pre-Release-Label `dev` erlaubt (z. B. `0.2.0-dev`).
  Der Tag ist `v` + `VERSION` und muss ohne `-dev` sein. `versionName` ist der
  Tag ohne `v`; jeder Build leitet `versionName` und `versionCode` aus `VERSION`
  ab (auch lokale Builds und `workflow_dispatch`). `versionCode =
  1_700_000_000 + MAJOR * 10_000_000 + MINOR * 100_000 + PATCH * 1_000 + RANK`
  mit `MAJOR` 0–39, `MINOR`/`PATCH` 0–99; `RANK`: `dev` = 100,
  `alpha.N` = 200+N, `beta.N` = 400+N, `rc.N` = 600+N (N 0–198), stabil = 999;
  jedes andere Pre-Release-Label schlägt fehl. Der Basisfaktor liegt über dem
  alten Upstream-`versionCode` `1_600_020_100`, sodass Releases als Update
  installierbar sind; das Maximum ist `2_099_999_999` (< `2_100_000_000`).
  Details und Beispiele stehen in [README.md](README.md).
- Release-Ablauf: `VERSION` auf die Release-Version ohne `-dev` setzen,
  committen und pushen, testen, Tag setzen
  (`git tag -a v0.2.0-beta.1 -m "Wobblechair v0.2.0-beta.1"`), nur den Tag
  pushen (`git push origin v0.2.0-beta.1`). Der Workflow veröffentlicht dann
  **Wobblechair v0.2.0-beta.1** mit `wobblechair-v0.2.0-beta.1.apk`,
  `wobblechair-v0.2.0-beta.1.apk.sha256` und generierten Release-Notes; bei
  Pre-Release-Suffix als Prerelease. Nach erfolgreichem Release `VERSION` auf
  `dev` auf die nächste Minor-/Patch-Version mit `-dev` erhöhen (nach
  `v0.1.0-beta.1` also `0.2.0-dev`; `0.1.0-beta.2-dev` ist ungültig), damit
  Dev-Builds über dem letzten Release bleiben. Vorhandene Releases/Assets
  werden nie überschrieben, sondern der Lauf schlägt fehl; bei einem Fehler
  bleiben Tag und Teil-Release unangetastet und es braucht eine neue Version
  (z. B. `v0.1.0-beta.2`). Manuelle `workflow_dispatch`-Läufe bauen aus
  `VERSION` und erzeugen nur Artefakte.

## Gesten

Alle Home-Screen-Gesten wurden aus [Fugueti
Launcher](https://github.com/fugueti/launcher) portiert (`upstream-fugueti.lock`
pinnt `c08f34d` „Fugueti 16.0.8“, GPL-3.0-or-later). Der Code liegt als Overlay
unter `upbox/src/app/upbox/gestures`; nur die unvermeidbaren Aufrufstellen sind
Patches. Die Gesten selbst enthalten keine Drawer-/Suchanordnung, kein
Pull-to-Search, keine Feed-Brücke, kein Nova-Import und keine
Backup-Änderungen. Die optionale Suchleisten-Position ist ein eigenes Thema,
siehe [App-Drawer-Suchleiste](#app-drawer-suchleiste).

**13 Gesten:** Wischen nach oben/unten/links/rechts, Doppeltipp, Doppeltipp +
Wischen nach oben/unten, Zwei-Finger-Wischen nach oben/unten, Zusammenziehen,
Auseinanderziehen, Drehen im und gegen den Uhrzeigersinn.

Jede Geste kann: nichts tun, App-Drawer, App-Suche, Suche, Assistant,
Benachrichtigungen, Quick Settings, Bildschirm sperren, Recents, eine App,
eine **App-Verknüpfung**, eine **Activity** oder einen **Intent** (URI, z. B.
`https://example.com` oder `intent:#Intent;action=android.settings.WIFI_SETTINGS;end`)
öffnen. Die drei letzten Aktionen sind neu; Lawnchair ließ das Shortcut-Ziel
bisher leer.

**Einstellungen:** Startseite lange drücken > Startseiten-Einstellungen >
Gesten. Die Seite ist nach Ein-Finger-, Doppeltipp-, Zwei-Finger- und
Tasten-Gesten gruppiert. Unter **Optionen** liegen Vibration bei Geste,
Gestenempfindlichkeit (niedrig/mittel/hoch) und **Gesten testen**, eine
Testfläche, die die Bewegung nur erkennt und mit Aktion anzeigt.

**Schlüssel:** Die acht neuen Gesten nutzen Fuguetis Schlüssel
`fg_swipe_left`, `fg_swipe_right`, `fg_double_tap_swipe_up`,
`fg_double_tap_swipe_down`, `fg_pinch_in`, `fg_pinch_out`, `fg_rotate_cw`,
`fg_rotate_ccw`; dazu `fg_gesture_haptics` und `fg_gesture_sensitivity`.
Wischen oben/unten, Doppeltipp und Zwei-Finger-Wischen oben/unten behalten
Lawnchairs bestehende Schlüssel. Alle Werte liegen im DataStore von
`PreferenceManager2` und sind damit im Lawnchair-Backup enthalten.

### Upstream-Hooks

| Datei | Zeilen | Inhalt |
| --- | --- | --- |
| `LawnchairLauncher.kt` | 311–314 | Gesten-Controller ersetzt `VerticalSwipeTouchController` an erster Stelle |
| `WorkspaceTouchListener.java` | 103–105 | merkt sich ACTION_DOWNs auf leerer Fläche |
| `WorkspaceTouchListener.java` | 264–266 | Doppeltipp-Aktion kommt aus dem Gesten-Controller |
| `PreferenceManager2.kt` | 890–936 | acht `fg_*`-Einstellungen, Vibration, Empfindlichkeit |
| `OpenAppGestureHandler.kt` | 33–46 | App-Verknüpfungen starten (`LauncherApps.startShortcut`) |
| `GesturePreferences.kt` | 5–13 | Einstellungsseite ruft das Overlay auf |
| `PreferenceRoutes.kt` | 90–96 | Route für die Testfläche |
| `PreferenceNavigation.kt` | 42, 208–212 | Testfläche im Navigationsgraphen |
| `build.gradle` | 291–295, 310–316, 492–497, 522–525 | Robolectric-Testquellen und -Abhängigkeiten, `upbox/unit-tests.gradle` |

Zusammen 169 geänderte Zeilen (Budget 450). Die Gesten-Unit-Tests laufen mit
`./scripts/test.sh` (Engine) und dem Gradle-Befehl oben (MotionEvent-Adapter).
Was nur ein Gerät prüfen kann, steht im Abschnitt [Emulator](#emulator).

## Wischaktionen, Webhooks und Vorlagen

**Aktion pro Symbol nach oben wischen:** Symbol auf Startseite oder Dock lange
drücken > **Anpassen** > **Gesten** > **Nach oben wischen**. Es öffnet sich der
gemeinsame Aktions-Picker der Home-Screen-Gesten (App, Verknüpfung, Activity,
Intent, Webhook, Vorlagen, Arbeitsprofil-Umschalter). Gespeichert wird die
Aktion in den gesicherten Launcher-Preferences unter
`upbox_item_swipe_up_<componentKey>`; fehlt der Schlüssel, gilt Lawnchairs
bisherige App-Wischpräferenz, und „Nichts tun“ überschreibt sie ausdrücklich.
Der optionale kleine Pfeil ist standardmäßig aus (**Gesten > Optionen >
Wisch-Indikator anzeigen**, Schlüssel `upbox_swipe_hint_enabled`).

**Schwellenwerte:** Eine Wischgeste löst erst ab **100 px Verschiebung und
100 px/s Fling-Geschwindigkeit** aus (`ItemSwipeDisambiguation`, gemeinsam mit
`DirectionalGestureListener` genutzt). Tippen bleibt darunter und öffnet die
App normal. Langes Drücken erreicht das Long-Press-Timeout (500 ms) und startet
Drag & Drop; der GestureDetector unterdrückt dann den Fling, Sortieren und
Ablegen funktionieren weiter. Die Home-Screen-Geste zum Hochwischen bleibt
unverändert: `UpboxGestureTouchController` hält sich nur von Symbolen/Ordnern
mit eigener vertikaler Wischaktion fern.

**Ordner:** **Ordner anpassen** hat den Schalter **Tippen öffnet erste App,
Wischen nach oben öffnet Ordner** (bestehendes Cover-Mode-Flag
`FolderInfo.FLAG_COVER_MODE`, Standard aus): Tippen startet die erste App,
Hochwischen öffnet den Ordner, langes Drücken/Ziehen bleibt möglich.

**HTTP-Anfrage (Webhook):** URL, Methode GET/POST, optionaler Body (bei POST),
Zeitlimit 1–60 s (Standard 10 s) und **Testen**. HTTPS ist für öffentliche
Adressen Pflicht; HTTP nur für private Netzwerkadressen (Loopback, RFC1918,
Link-Local, CGNAT, IPv6 ULA/Link-Local, `localhost`, `*.local`, `*.home.arpa`)
nach ausdrücklicher Bestätigung. Der Aufruf läuft per `HttpURLConnection` auf
`Dispatchers.IO`; ein Toast zeigt HTTP-Status bei Erfolg oder den Fehlergrund.
Die Manifest-Freigabe für Klartext ist nur wegen der Validierung nötig
(`0801-webhook-cleartext`).

**Vorlagen:** **WLAN-Panel** (`android.settings.panel.action.WIFI`),
**Bluetooth-Einstellungen**, **Internet-Panel**
(`android.settings.panel.action.INTERNET_CONNECTIVITY`), **URL öffnen**,
**Nummer wählen**, **Text teilen** und **Home-Assistant-Webhook**
(`POST https://homeassistant.local:8123/api/webhook/your-webhook-id`). Intent-
Vorlagen füllen den Intent-Editor vor, die Home-Assistant-Vorlage den
Webhook-Editor. App-spezifische Intents (u. a. **WG Tunnel**) wurden
**ausgelassen**, weil keine verifizierten öffentlichen Docs oder
Manifest-Verträge vorlagen.

**Arbeitsprofil:** **Arbeitsprofil pausieren/fortsetzen** nutzt
`UserManager.requestQuietModeEnabled` und zeigt einen Toast. Die Option
erscheint nur im Picker, wenn ein Arbeitsprofil existiert; standardmäßig nutzt
sie keine Geste und kein Symbol.

Budget 120 geänderte Zeilen für `0800`–`0899` (`actions`), insgesamt 35
Umsetzungszeilen; die genauen Hook-Zeilen stehen in der englischen README.

## App-Drawer-Suchleiste

Die Suchleiste des App-Drawers lässt sich wie bei Fugueti unten anzeigen:
**App-Drawer-Einstellungen > Suchleiste**. Der Schalter liegt neben
„Suchleiste anzeigen“. Gespeichert wird er **nicht** in `PreferenceManager2`,
sondern in den normalen Launcher-Preferences
(`com.android.launcher3.prefs`, Schlüssel `upbox_drawer_search_bar_at_bottom`,
Standard `false`) und ist damit im Lawnchair-Backup enthalten. Jede Änderung
startet den Launcher neu. Ein vorhandener Wert aus der früheren Datei
`upbox_drawer.xml` (`search_bar_at_bottom`) wird beim ersten Zugriff einmal
übernommen; danach wird die alte Datei gelöscht.

Bei „Suchleiste unten“ sitzt die Leiste über der Navigationsleiste und weicht
der Tastatur aus; auch mit offener Tastatur behält sie ihre Pillenfläche. Bei
„Suchleiste oben“ sitzt sie oben unter dem Statusleisten-Inset. In beiden
Fällen bleiben die Personal/Work-Tabs direkt unter der Suchleiste an einer
festen Position, unabhängig vom Scrollen, und die Vorschlagszeile klappt
darunter wie im Original nach oben weg, ohne eine App-Reihe zu überdecken;
bei der Suchleiste oben rastet die erste sichtbare App-Reihe beim Ausrollen
bündig unter den Tabs ein. Der Kopfzeilen-Zustand wird bei jedem Scroll-Callback,
beim Ruhezustand und bei Listenposition 0 aus dem Listen-Offset neu berechnet,
damit die Vorschlagszeile auch mit „Scrollposition merken“ oben wieder
vollständig und ungeclippt erscheint; die fixierten Tabs bewegen sich nicht.
Beim Wechsel von der Suche zwischen
Personal und Work nutzt das Kopfzeilen-Reset ebenfalls den gemerkten
Listen-Offset, und der Header-Aufbau setzt die Liste auf Position 0 zurück,
statt einen Pixel-Offset als Adapter-Position an `scrollToPosition` zu geben;
dadurch bleibt die Vorschlagszeile in jedem Frame oberhalb der ersten
App-Reihe, in beiden Positionen der Suchleiste.
Der Fast-Scroller endet oberhalb der unteren
Suchleiste. Der „Pause work apps“-Knopf behält seinen normalen Abstand über
der unteren Leiste, auch bei offener Tastatur.

Die IME-Insets werden unverändert an Geschwister-Views weitergereicht;
Compose-Bottom-Sheets werden zwischen Statusleisten-Inset und IME-Oberkante
begrenzt und ihr Inhalt scrollt (Patch `0401-sheet-keyboard.patch`, 43
geänderte Zeilen; Popup-Budget zusammen mit `0400`: 49/60). Das
App-Anpassen-Sheet (Label- und neues Tag-Feld), der Ordner-Umbenennen-Sheet
und andere Sheets mit Textfeldern scrollen das fokussierte Feld vollständig
über die Tastatur und bleiben auf 1080×2400- und 1080×1920-Displays im Bild.
Sein Inhalts-Padding nutzt die stabilen Navigationsleisten-/Cutout-Seiten statt
des animierten unteren Navigationsleisten-Insets, das Compose während
IME-Animationen auf 0 setzt und am Ende wiederherstellt; kurze Sheets behalten
dadurch eine konstante Höhe, und Ober- sowie Unterkante bewegen sich beim
Öffnen und Schließen der Tastatur monoton ohne Überschwingen – aus dem
App-Drawer in beiden Suchleisten-Positionen und vom Startbildschirm.
Debug-Builds loggen die Feldgrenzen gegen die IME-Oberkante (`UpboxSheet`),
die Sheet-/IME-Geometrie pro Frame (`UpboxSheetTrace`) sowie Kopfzeilen-,
Vorschlags- und Rastergrenzen (`UpboxDrawer`).

Die Rechenlogik für Kopfzeile, Tab-Transformation, gerasteten Zeilenzustand,
Listen-Padding, Knopfabstand und Sheet-IME/Scroll-Insets liegt in
`upbox/src/app/upbox/drawer/DrawerGeometry.java` und
`upbox/src/app/upbox/drawer/model/SheetImeGeometry.kt` (reines JVM, fünfzehn +
elf Tests); die Android-Anbindung in `DrawerLayoutHooks.java`,
`SheetImeUi.kt`, `SheetImeProbe.kt` und `DrawerSearchBarPreferences.kt`. Die Präferenz-Migration testet
`DrawerSearchBarStoreTest` (sieben JVM-Tests). Pull-to-Search, das Entfernen
des Drag-Handles, Scrim-Deckkraft, Statusleiste und Listen-Top-Gap wurden
**nicht** portiert. Der Test `DrawerPortGuardTest` (Teil von
`./scripts/test.sh`) lässt nur `isSearchBarAtBottom` und
`drawerSearchBarAtBottom` aus Fuguetis Drawer zu und schlägt bei
`PullToSearch` oder `NovaSettingsImporter` fehl. Manuell:

```bash
! grep -RInE 'PullToSearch|NovaSettingsImporter' \
    work/upbox/src work/lawnchair/src/app/lawnchair/allapps \
    work/src/com/android/launcher3/allapps
```

### Upstream-Hooks

| Datei | Zeilen | Inhalt |
| --- | --- | --- |
| `AppDrawerPreferences.kt` | 55, 93 | Schalter ruft das Overlay auf |
| `ActivityAllAppsContainerView.java` | 833–834, 855–857, 878–885, 915, 1081–1099, 1415, 1459–1462, 1500–1512 | Position, Kopfzeile oben, Tabs fixiert, Listen-Reset, Padding, Sichtbarkeit, Insets an Geschwister, Such-Debug-Trace |
| `AllAppsSearchInput.kt` | 18, 34–35, 130–133, 202–205, 443, 543–614 | unterer Rand, Tastatur-Offset, Pillenfläche, Insets weitergereicht |
| `AllAppsRecyclerView.java` | 176 | oberste App-Reihe beim Ausrollen bündig rasten |
| `FloatingHeaderView.java` | 64–110, 139–144, 165–170, 293–330, 393–456, 477–502 | Kopfzeilen-Refresh bei Scroll/Idle, Seiten-/Reset-Trace, Tab-Transformation, Vorschlagszeile und gemerkter Offset |
| `WorkUtilityView.java` | 193–198 | Knopfabstand über der unteren Leiste |

Zusammen 248 geänderte Zeilen (Budget 250); der Sheet-Patch
`0401-sheet-keyboard.patch` ergänzt `ComposeBottomSheet.kt` 27,
`CustomizeDialog.kt` 10 und `AppDrawerFoldersPreference.kt` 6 geänderte Zeilen
im Popup-Bereich (49/60 mit `0400`). Screenshots vom Emulator mit
Arbeitsprofil: `out/screens/drawer-top-{personal,work}-{mid-scroll,end}.png`
und `out/screens/sheet-rename-{top,bottom}-keyboard.png` (nicht committed).

## App-Drawer-Organisation

**Vorhandene Lawnchair-Funktionen werden wiederverwendet:** Lawnchair hat
bereits Drawer-Ordner (in der Room-Datenbank), ausgeblendete Apps, die
Personal/Work-Tabs und das Arbeitsprofil-Badge. Tags und Tabs sind unabhängig
von Ordnern und ersetzen weder Ordner noch ausgeblendete Apps; Tabs nutzen die
vorhandene Tab-Leiste, `AllAppsPagedView`, den Profilfilter, das Arbeits-Badge
und `WorkUtilityView`. Ohne eigene Tabs und ohne gemischte Liste bleiben die
normalen Personal/Work-Tabs unverändert.

- **Tags:** Langer Druck auf eine App > **Anpassen** zeigt den Bereich **Tags**
  mit allen vorhandenen Tags zum Umschalten und einem Feld für neue Tags.
  Jede App kann beliebig viele Tags haben. Die Schlüssel sind vollständige
  `ComponentKey`-Strings (`component#userSerial`), sodass Arbeitsprofil-Apps
  getrennte Tags von privaten Apps haben. Tags funktionieren für beide Profile.
- **Tag-Verwaltung:** **App-Drawer-Einstellungen > Drawer-Organisation** listet
  Tags mit App-Anzahl. Ein Tipp erlaubt **Umbenennen**, **In anderen Tag
  zusammenführen** und **Löschen**; Änderungen aktualisieren auch die Tags in
  eigenen Tabs.
- **Eigene Tabs:** Dieselbe Seite listet eigene Tabs mit Sichtbarkeitsschalter.
  Ein Tipp bearbeitet Namen, Filtermodus (**mindestens ein ausgewählter Tag**,
  **alle ausgewählten Tags** oder **manuelle App-Liste**) sowie Tags oder Apps
  (die App-Auswahl zeigt private und Arbeits-Apps, Arbeits-Apps mit
  **(Arbeit)**). Tabs lassen sich mit **Nach oben/Nach unten** sortieren und
  löschen. Der Tab **Alle** ist bei aktiven eigenen/gemischten Tabs immer da.
- **Zusammen mit Privat/Arbeit:** Ohne Arbeitsprofil erscheinen **Alle** und die
  aktiven eigenen Tabs. Mit Arbeitsprofil und ausgeschalteter gemischter Liste
  lauten die Tabs **Alle / Privat / Arbeit / eigene Tabs**; eigene Tabs zeigen
  Apps beider Profile und für Arbeits-Apps das Arbeits-Badge. Der Tab **Arbeit**
  behält das bisherige Verhalten ohne Profil-Badge.
- **Gemischte Liste:** **Gemischte Privat- und Arbeitsliste** (Standard aus)
  ersetzt Privat/Arbeit durch eine gemischte **Alle**-Liste (plus eigene Tabs,
  falls konfiguriert). Arbeits-Apps behalten ihr Badge; **Arbeits-Apps pausieren**
  erscheint auch in gemischten/eigenen Listen. Beim Pausieren verschwinden die
  Arbeits-Apps und der Button wird zu **Fortsetzen**, bleibt also ohne eigenen
  Arbeits-Tab erreichbar.
- **Fixierte Tabs:** Eigene und gemischte Tabs nutzen dieselbe
  `PersonalWorkSlidingTabStrip` in `FloatingHeaderView` und die vorhandene
  Fixier-Geometrie. Beide Positionen der Suchleiste, die Vorschlagszeile und der
  Abstand des Pause-Buttons über der unteren Suchleiste bleiben erhalten.
- **Backup:** Alle Einstellungen liegen in den gesicherten Launcher-Preferences
  (`com.android.launcher3.prefs`) unter `upbox_drawer_tags` (Tag-Katalog und
  Zuordnungen als JSON), `upbox_drawer_tabs` (Tab-Definitionen als JSON) und
  `upbox_drawer_mixed_list` (Boolean). Arbeitsprofil-Schlüssel in Tags und
  manuellen App-Listen werden beim Restore wie `IconOverride` und
  `pref_appNameMap` umgestellt; `PreferenceManager2.kt` bleibt unberührt.
  Fehlende Schlüssel bedeuten Originalverhalten.

Die Upstream-Hook-Zeilen und Testdetails stehen in der englischen README
(`Upstream hooks`); die JVM-Tests umfassen Tag-Modell, Tab-Filterung (Tags
beliebig/alle, manuelle Listen, Profile, Arbeits-Badge), gemischte Liste und
Backup-Roundtrip der Tags. Budget für `0900`–`0999` (`drawerorg`): 200
geänderte Zeilen, davon 71 genutzt.

## Erweiterte Suche

Zusätzliche Ergebnistypen ergänzen die lokale globale Suche von Lawnchair
(`Suchalgorithmus > Globale Suche (auf dem Gerät)`, Standard). Jeder Typ hat
einen eigenen Schalter unter **App-Drawer-Einstellungen > Suchleiste >
Suchergebnistypen anzeigen**. Einstellungen liegen in den gesicherten
Haupt-Preferences (`com.android.launcher3.prefs`) unter `upbox_search_*`;
`PreferenceManager2.kt` bleibt unberührt. Alle vier Schalter
(`upbox_search_app_tags`, `upbox_search_nextcloud`,
`upbox_search_conversions`, `upbox_search_calendar`) sind standardmäßig aus,
damit eine Neuinstallation das normale Suchverhalten behält.

- **App-Tags:** Suchbegriffe treffen auch die in der Drawer-Organisation
  vergebenen Tags, inklusive Arbeitsprofil-Schlüsseln. Bis zu fünf zusätzliche
  Tag-Treffer werden an die App-Treffer angehängt (`upbox_search_app_tags`).
- **Nextcloud-Dateien:** Server-URL eingeben und **Mit Nextcloud
  verbinden** wählen. Die Anmeldung nutzt Login Flow v2 und speichert nur das
  vom Server gelieferte App-Passwort, nie das Benutzerpasswort. Die Daten liegen
  mit Android-Keystore-AES-256-GCM verschlüsselt in der getrennten privaten
  Preferences-Datei `upbox_search_nextcloud_credentials`, die weder im
  Launcher-Backup noch in `backupscheme.xml` oder JSON-Exporten enthalten ist.
  Gesucht wird über die OCS-Unified-Search-Datei-Route des eigenen Servers,
  mit 350 ms Debounce und Zeitlimits (5/8/10 s); bei ausgeschaltetem Schalter
  oder ohne Konto wird keine Anfrage gesendet. bis zu fünf Treffer; Öffnen über
  die Nextcloud-App, falls installiert, sonst im Browser
  (`upbox_search_nextcloud`).
- **Einheiten und Währung:** Offline-Umrechnung für Länge, Masse, Volumen,
  Temperatur, Geschwindigkeit, Fläche und Datengröße; Währung über die
  EZB-Euro-Referenzkurse, höchstens einmal pro UTC-Tag abgerufen und in
  `filesDir/upbox_search/ecb_rates.json` gespeichert. Das Ergebnis zeigt das
  Kursdatum; offline werden die zuletzt gespeicherten Kurse verwendet
  (`upbox_search_conversions`).
- **Kalendertermine:** Beim Aktivieren wird `READ_CALENDAR`
  angefragt. Gesucht wird in Titel, Beschreibung und Ort über
  `CalendarContract.Events`; bis zu fünf Termine werden mit Datum/Uhrzeit
  angezeigt (`upbox_search_calendar`).

**Kontaktierte Hosts:** der vom Nutzer eingetragene Nextcloud-Server (nur bei
aktiviertem Nextcloud-Schalter, verbundenem Konto und laufender Suche) sowie
`www.ecb.europa.eu` (nur bei Währungsabfrage mit aktivierter Umrechnung,
höchstens einmal pro UTC-Tag). Keine Google-Dienste. Upstream-Hooks und
Testdetails stehen in der englischen README; Budget für `1000`–`1099`
(`search`): 150 geänderte Zeilen, davon 8 genutzt.

## Popup-Menüs

Die Longpress-Menüs auf leerer Startseite und an App-Symbolen bleiben immer
vollständig nutzbar. Die Platzierung hält den Popup innerhalb des Drag Layers
abzüglich Status- und Navigationsleisten-Insets: bevorzugt oberhalb, sonst
unterhalb des Ziels, sonst zentriert im nutzbaren Bereich (ohne Pfeil). Ist das
Menü trotzdem höher als die verfügbare Höhe, kommen die Einträge in einen
Scrollbereich mit dauerhaft sichtbarem Scrollbar, Fade-Kanten an den
abgeschnittenen Seiten und einem nur teilweise sichtbaren letzten Eintrag.
Menüs, die hineinpassen, bleiben unverändert und scrollen nicht. Die
Stock-Öffnungs-/Schließanimationen bleiben erhalten, die
Barrierefreiheits-Reihenfolge beginnt beim ersten Eintrag und TalkBack erhält
die Scroll-Aktionen des Scrollbereichs.

Die Entscheidungslogik liegt in `upbox/src/app/upbox/popup/model/PopupFit.java`
(elf JVM-Tests), der Scrollbereich in `PopupScrollView.java` und die
Android-Anbindung in `UpboxPopupHooks.java`. Upstream-Änderungen sind nur die
Aufruf-Hooks in `ArrowPopup.java` und `PopupContainerWithArrow.java`.

### Upstream-Hooks

| Datei | Zeilen | Inhalt |
| --- | --- | --- |
| `ArrowPopup.java` | 330, 559 | Einpassen/Scrollen vor dem Pfeil, erster TalkBack-Fokus |
| `PopupContainerWithArrow.java` | 144 | Scrollgeste an den Scrollbereich durchlassen |

Zusammen 6 geänderte Zeilen (Budget 60).

## Arbeitsprofil-Badge

Der Work-Badge ist konfigurierbar unter **Einstellungen > Allgemein > Symbole >
Erweiterte Icon-Einstellungen > Arbeitsprofil-Badge**. Die Oberfläche zeigt
eine Live-Vorschau auf hellem und dunklem Hintergrund und bietet:

- **Stil:** Original, Symbol (Pixelarticons), Punkt, Ring oder eigenes Bild.
- **Symbol:** Durchsuchbares Raster mit allen 1036 freien Pixelarticons;
  zuletzt verwendete Symbole stehen oben. Der Name wird in
  `upbox_badge_icon` gespeichert; verschwindet ein Symbol in einer neueren
  Fassung, fällt das Badge auf das Original zurück. Vorschlag ist die
  Pixelarticons-Aktentasche (`briefcase`).
- **Eigenes Bild:** Auswahl per Storage Access Framework (PNG/WebP). Das Bild
  wird in `filesDir/upbox_badge_custom.png` kopiert und auf maximal 128 px auf
  der längeren Seite verkleinert; das Seitenverhältnis bleibt erhalten.
  Unlesbare Dateien erzeugen eine Fehlermeldung statt eines kaputten Badges.
- **Einfärben:** Das eigene Bild kann mit der Vordergrundfarbe eingefärbt
  werden; ohne Tint bleiben die Originalfarben erhalten.
- **Farben:** Vordergrund und Hintergrund mit Alpha (Hex-Feld, Deckkraft-
  Regler und Vorlagen inklusive Transparent) gelten für jeden Stil, auch für
  Original. Dessen Vorgabefarben ergeben exakt das Original-Badge; das
  Original-Symbol wird dabei aus derselben Vorlage neu eingefärbt.
- **Hintergrundkreis:** Ein- und ausschaltbar.
- **Auf Original zurücksetzen:** Stellt alle Felder zurück (inklusive Symbol
  und Verlaufsliste) und löscht das eigene Bild.

Die Einstellungen liegen in den normalen Launcher-SharedPreferences
(`com.android.launcher3.prefs`) unter den Schlüsseln `upbox_badge_style`,
`upbox_badge_fg_color`, `upbox_badge_bg_color`, `upbox_badge_bg_enabled`,
`upbox_badge_tint_custom`, `upbox_badge_custom_path`, `upbox_badge_icon` und
`upbox_badge_icon_recent`. Damit sind sie in Lawnchairs App-Backup enthalten.
Die Bilddatei in `filesDir` ist **nicht** Teil des Backups; nach einer
Wiederherstellung muss sie neu ausgewählt werden.

Alte Werte werden beim Lesen einmalig migriert und zurückgeschrieben:
`case_pixel` wird zu Stil Symbol mit `briefcase`, `letter_w` zu Stil Symbol mit
`letter-w` (dem nächstliegenden Pixelarticons-Buchstaben; fehlt er, bleibt
Original).

### Pixelarticons

Die Symbole stammen aus dem kostenlosen Satz von
[Pixelarticons](https://github.com/halfmage/pixelarticons) (npm-Paket
`pixelarticons`, Version **2.4.2**, MIT). Die Pro-Symbole sind nicht enthalten.
Herkunft, Prüfsumme und vollständiger Lizenztext stehen in
`upbox/third_party/pixelarticons/README.md`. `scripts/import-pixelarticons.sh`
lädt die gepinnte Fassung, prüft SHA-256, MIT-Lizenz und die Anzahl von 1036
freien Symbolen und erzeugt daraus die committed VectorDrawables
`upbox/res/drawable/pixelart_*.xml` (24×24-Viewport, keine Glättung) sowie die
Kataloge `PixelArtIconNames.kt` und `PixelArtResources.kt`. Normale Builds
brauchen kein Netzwerk; `--check` prüft, ob die committed Dateien zur gepinnten
Fassung passen.

Jede Änderung leert den Icon-Speichercache und lädt das aktive Modell neu
(gleicher Pfad wie `ReloadHelper.reloadIcons()`), ein Neustart ist nicht nötig.
Das Override gilt nur für das Arbeitsprofil. Klon- und Private-Space-Badges
behalten ihr Original-Symbol. Der Work-Tab des App-Drawers blendet
Profil-Badges bewusst aus (upstream `BaseAllAppsAdapter`); sichtbar sind sie auf
dem Home-Bildschirm, in der Zeile zuletzt verwendeter Apps und in
Suchergebnissen.

## Fallback-Symbole

Generierte Fallback-Symbole ersetzen Apps, die das **aktive Icon-Pack** nicht
abdeckt, damit ein Pack seinen Stil nicht an fehlenden Apps bricht. Die Funktion
ist standardmäßig **aus** (`upbox_fallback_mode = off`), für die Bewertung
gedacht und wirkt nur bei gewähltem Icon-Pack (`pref_iconPackPackage` nicht
leer). Ohne Pack, mit Aus oder bei einem App-Override bleibt der Originalpfad
unverändert.

**Erkennung:** Der Hook in `LawnchairIconProvider.getIcon` löst Komponente und
Nutzer aus `appInfo.uid` auf (Arbeitsprofil-Apps bleiben getrennt) und prüft
zuerst die bestehende `IconOverride`-Datenbank. Erst wenn weder Override noch
das aktive Icon-Pack (`getCalendar`/`getIcon`) einen Eintrag liefert, ruft das
Overlay `UpboxFallbackIcons.getIcon`; abgedeckte Apps, Overrides und das
Originalverhalten bleiben unberührt.

**Einstellungen (Allgemein > Symbole > Erweiterte Symboleinstellungen >
Fallback-Symbole):**

- **Aus** — Originalsymbole, Standard.
- **Getönt** — die Monochrome-Ebene der App (`AdaptiveIconDrawable.getMonochrome()`,
  Android 13+) wird getönt auf einem zum Pack passenden Hintergrund gezeichnet.
  Fehlt die Monochrome-Ebene, wird ein Monogramm der ersten Buchstaben verwendet.
- **Getönt + verpixelt** — dasselbe Bild auf ein 24×24-Raster mit Nearest
  Neighbour verkleinert; Monogramme nutzen die gebündelten Pixelarticons-Buchstaben
  als Pixelfont-Variante.
- **Monogramm** — erste(r) Buchstabe(n) des App-Namens in denselben Farben,
  immer als normales Sans-Serif-Monogramm.

Die Pack-Analyse sampelt bis zu 16 Pack-Symbole, extrahiert die dominanten
Palettefarben (Häufigkeits-Buckets, Zusammenführen ähnlicher Farben) und erkennt
den typischen Hintergrund (transparente Glyphen oder Kreis/abgerundetes
Quadrat/Quadrat mit typischer Hintergrundfarbe). Standard ist die erste
Palettefarbe; der Farbdialog bietet die extrahierten Palettenfarben und ein
eigenes ARGB-Hexfeld. Die Einstellungen liegen in den gesicherten
Launcher-Preferences unter `upbox_fallback_mode` und `upbox_fallback_color`;
`PreferenceManager2.kt` bleibt unberührt. Änderungen leeren den Icon-Cache und
laden das aktive Modell neu.

**Vorschau:** **Nicht abgedeckte Apps prüfen** listet alle Apps aus Privat- und
Arbeitsprofil ohne Override und ohne Pack-Eintrag mit Original- und generiertem
Symbol nebeneinander (Schachbrett hinter transparenten Symbolen).

**Cache:** generierte PNGs liegen unter
`cacheDir/upbox_fallback_icons/<Einstellungs-Hash>/<App-Hash>.png`; der Schlüssel
enthält Pack-Paket, Pack-Version/Änderungszeit, Modus, Farbe, erkannten Stil,
Komponente/Nutzer, Label und App-Version. Alte Einstellungsverzeichnisse werden
entfernt; der Fingerabdruck steht zusätzlich in `getStateForApp`, damit der
persistente Icon-Cache bei Pack- oder Einstellungswechsel aktualisiert wird.

**App-Override:** Der bestehende Icon-Picker (App lange drücken > Anpassen >
Symbol) speichert weiterhin einen normalen `IconOverride`, der Vorrang vor
generierten Fallback-Symbolen hat. Er bietet jetzt zusätzlich **Pixelarticons**
(`app.upbox.pixelarticons`) aus den gebündelten 1036 Vektoren an.

Das Android-freie Modell liegt in `upbox/src/app/upbox/fallback/model/`, die
Android-Anbindung, der Renderer, Cache und die Einstellungs-/Vorschau-UI in
`upbox/src/app/upbox/fallback/` sowie `UpboxPixelArtIconPack.kt` im
Icon-Picker-Paket. `FallbackModelTest` deckt Palette-Extraktion,
Formerkennung, 24×24-Pixelierung, Monogramm-Fallback, Aus == Original und
Cache-Schlüssel ab. Die Upstream-Hooks (39 geänderte Zeilen, Budget 80) stehen
in der englischen README.

## Ordner- und Benachrichtigungs-Badge-Stil

Nova-ähnlicher Stil für Ordner und Benachrichtigungs-Badges liegt unter
`upbox/src/app/upbox/style/`. Beide Einstellungsseiten zeigen eine Live-Vorschau
und wenden Änderungen sofort ohne Launcher-Neustart an:

- **Ordnerstil** (**Ordner** oder **Dock** > Ordnerstil): die einzige Stelle für
  die visuelle Ordnergestaltung. Für das Ordnersymbol gibt es die Form (vollständige
  App-Symbol-Formliste wie **Allgemein > Symbolform** plus **Form des App-Symbols
  folgen**: System, Kreis, scharfkantiges Quadrat, Squircle, Teardrop, eigene
  Formen und die übrigen Lawnchair-Vorlagen), Hintergrundfarbe mit Alpha inklusive
  Transparent, Rahmen ein/aus mit Farbe und Breite sowie die Vorschau des
  Ordnersymbols (Raster, Stapel, nur erste App). Der geöffnete Ordner hat eine
  eigene, unabhängige Form (**Quadrat (scharfe Ecken)**, **Abgerundetes Quadrat**,
  **Oval** oder **Kreis**), eigenen Hintergrund mit Alpha und eigenen Rahmen; die
  Form wird als Hintergrund, Clip-Pfad und Rahmen echter geöffneter Ordner auf dem
  Startbildschirm, im Dock und im App-Drawer sowie in der Live-Vorschau gezeichnet.
  Änderungen ordnen alle Ordnersymbole und geöffneten Ordner sofort neu an. Der
  Stapel zeigt größere, diagonal versetzte Symbole mit einem dezenten runden
  Hintergrund pro Symbol, damit auch transparente Icon-Packs erkennbar bleiben.
  Beschriftungen nennen das Ziel (Startbildschirm, Dock, App-Drawer, Ordnersymbol,
  geöffneter Ordner), und Schalter zeigen ihren aktuellen Ein/Aus-Zustand als
  Zusammenfassung. Die Seite „Ordner“ dupliziert **Ordnerform** und
  **Symbol-Hintergrundfarbe** nicht mehr, sondern verlinkt auf **Ordnerstil**;
  **Allgemein > Symbolform** zeigt nur noch die App-Symbolform. Die bestehenden
  Deckkraft-Regler von Lawnchair bleiben auf der Seite „Ordner“. Emulator-Screenshots
  liegen unter `docs/upbox/screenshots/folder-style/` (Ordner und Ordnerstil auf
  Englisch und Deutsch sowie echte geöffnete Ordner auf dem Startbildschirm in allen
  vier Formen mit sichtbarem Rahmen).
- **Beschriftungen und Ordner individuell anpassen:** Ein langer Druck auf einen
  Ordner (Startbildschirm, Dock oder App-Drawer) > **Ordner anpassen** bietet
  **Ordnerbeschriftung ausblenden** (Startbildschirm, Dock und App-Drawer),
  Cover-Modus mit Ein/Aus-Zusammenfassung, eine Vorschau des Ordnersymbols pro
  Ordner (Globale Vorschau verwenden, Raster, Stapel, Nur erste App) und einen
  Link **Alle Ordnereinstellungen** zum Ordnerstil. Bei App-Symbolen enthält das
  Anpassen-Menü einen Link **Symbol-Einstellungen** zu einer Übersicht mit
  Symbolpaket, thematischen Symbolen, Symbolform und erweiterten
  Symbol-Einstellungen. Der Ordnerstil hat außerdem **Alle
  Dock-Beschriftungen ausblenden**, was alle Dock-Beschriftungen auch bei
  aktiviertem Dock > Beschriftungen anzeigen ausblendet. Die bestehenden
  globalen Optionen bleiben unverändert.
- **Benachrichtigungs-Badges** (**Allgemein** > Benachrichtigungspunkte >
  Benachrichtigungs-Badges): eine gemeinsame Einstellung **Badge-Inhalt**
  (**Nur Punkt** = Standard wie bei Lawnchair, oder **Zahl**); **Badge-Form**
  **Kreis (Original)**, **Pille** (breiter ab zwei Zeichen/Ziffern),
  **Abgerundetes Quadrat** oder **Quadrat**, gilt für Hintergrund und Rahmen
  und funktioniert mit Zahl und Punkt; Hintergrund in der bestehenden
  Launcher-Farbe, einer eigenen Farbe oder der Farbe des App-Symbols;
  Badge-Rahmen ein/aus mit Farbe und Breite in der gewählten Form;
  Badge-Zahlenfarbe. Zahlen über 99 werden als `99+` angezeigt; Kreis,
  abgerundetes Quadrat und Quadrat verkleinern die Beschriftung bei Bedarf. Die
  bestehenden Lawnchair-Farben für Punkt und Text bleiben Rückfall, wenn keine
  neue Überschreibung gesetzt ist.

**Eine gemeinsame Badge-Inhalt-Einstellung:** Lawnchairs alter Schalter
**Benachrichtigungszähler anzeigen** ist in der Oberfläche ausgeblendet, sein
DataStore-Schlüssel `show_notification_count` bleibt aber unverändert gespeichert
(damit Upstream-Updates weiter funktionieren). Beim ersten Lesen der Stilwerte
wird der neue Schlüssel `upbox_badge_content` einmalig aus beiden alten
Präferenzen migriert, ohne die bisherige Anzeige zu ändern: ein gültiger alter
Wobblechair-Wert `upbox_badge_mode` (`number`/`dot`) gewinnt, weil das Overlay
ihn tatsächlich gezeichnet hat; sonst gilt Lawnchairs `show_notification_count`
(`true` → Zahl, `false` → Nur Punkt); ohne beide Werte gilt der
Lawnchair-Standard **Nur Punkt**. Auch `upbox_badge_mode` bleibt gespeichert.
Der Marker `upbox_badge_content_migrated` verhindert, dass ein Zurücksetzen auf
den Originalwert alte Werte erneut migriert. Die neue Einstellung steuert
außerdem Lawnchairs `DeviceProfile`-`DotRenderer`-Zählmodus über
`StyleHooks.showNotificationCount`, sodass beide Codepfade übereinstimmen.

**Ordnerstil-Einstellungen und Migration:** Alle neuen Einstellungen liegen in
den normalen, gesicherten Launcher-SharedPreferences (`com.android.launcher3.prefs`)
unter `upbox_`-Schlüsseln: `upbox_folder_icon_bg_color`,
`upbox_folder_icon_border_enabled`, `upbox_folder_icon_border_color`,
`upbox_folder_icon_border_width`, `upbox_folder_icon_shape` (geschlossenes
Ordnersymbol: `follow_icon`, ein IconShape-Schlüssel wie `system`, `sharpSquare`,
`squircle`, `teardrop` oder eine eigene `v1|...`-Form),
`upbox_folder_open_shape` (`square`, `rounded_square`, `oval`, `circle`),
`upbox_folder_preview_style`, `upbox_folder_preview_style_overrides`,
`upbox_folder_open_bg_color`, `upbox_folder_open_border_enabled`,
`upbox_folder_open_border_color`, `upbox_folder_open_border_width`,
`upbox_hide_dock_labels`, `upbox_hidden_folder_labels`, das alte
`upbox_folder_shape` (einmalig gelesen, nicht mehr geschrieben),
`upbox_badge_content` (altes `upbox_badge_mode` einmalig gelesen),
`upbox_badge_shape`, `upbox_badge_bg_source`, `upbox_badge_bg_color`,
`upbox_badge_border_enabled`, `upbox_badge_border_color`,
`upbox_badge_border_width`, `upbox_badge_number_color` sowie die internen Marker
`upbox_folder_style_migrated` und `upbox_badge_content_migrated`. Fehlende
Schlüssel bedeuten Originalverhalten (Nur Punkt, Kreis, geschlossene Form
„System“, geöffneter Ordner „Abgerundetes Quadrat“); `PreferenceManager2.kt`
bleibt unberührt. Der Schlüssel `upbox_folder_preview_style_overrides` speichert
die Vorschau-Stile pro Ordner.

Die einmalige Ordner-Migration liest den alten Wobblechair-Wert
`upbox_folder_shape` sowie Lawnchairs DataStore-Werte `folder_shape`/`folder_color`,
ohne die Upstream-Schlüssel zu löschen oder zu verändern. Eine ausdrückliche alte
Wobblechair-Form gewinnt gegen Lawnchairs Ordnerform: `circle` → Kreis,
`rounded_square` → Abgerundetes Quadrat, `square` → Scharfkantiges Quadrat,
`follow_icon` → Form des App-Symbols, `stock` → Lawnchairs Ordnerform (Standard
System). Die geöffnete Form wird getrennt aus den alten Werten migriert: altes
`square`/`circle`/`rounded_square` wird zur entsprechenden geöffneten Form, während
`stock`/`follow_icon`/fehlend beim Original „Abgerundetes Quadrat“ bleiben. Ist
Lawnchairs `folder_color` nicht Standard, wird die aufgelöste Farbe in den
fehlenden Ordnersymbol-Hintergrund (mit Vorschau-Deckkraft) und den fehlenden
Hintergrund des geöffneten Ordners (mit Ordner-Deckkraft) übernommen; vorhandene
Wobblechair-Farben gewinnen immer. Der Marker verhindert, dass ein Zurücksetzen
alte Werte erneut migriert. Das reine Kotlin-Modell, die Migration, die Auflösung
von geschlossener und geöffneter Form, die Vorschau-Geometrie und die
Badge-Form-Mathematik testen `StyleStoreTest` (26 JVM-Tests) und
`BadgeGeometryTest` (6 JVM-Tests). Die Upstream-Hooks (262 geänderte Zeilen,
Budget 310; erhöht von 120 über 200 und 260 auf 310 für Vorschau-Stile pro Ordner,
sofortiges Neuanordnen, animierte Ordnerrahmen/-formen, ausgeblendete
Stack/First-App-Vorschauelemente, mittig verankerte Animationen pro Element und den
konsolidierten Ordnerstil mit ausgeblendeten doppelten Zeilen auf „Ordner“,
App-Symbol-only-Symbolformseite sowie Hooks für Hintergrund, Clip-Pfad und Rahmen
geöffneter Ordner) stehen in der englischen README.

## Backup und Wiederherstellung

Die Backup- und Restore-Logik ist aus [Fugueti
Launcher](https://github.com/fugueti/launcher) (`upstream-fugueti.lock`, GPL-3.0-or-later)
übernommen und liegt als Overlay unter `upbox/src/app/upbox/backup/`. Gelesen werden
Lawnchair-Backups im Format 1 und Fugueti-Backups im Format 2 (`files/` mit eigenen
Schriften, gespeicherten Hintergrundbildern und eigenen App-Symbolen). Neue Backups
werden als Format 2 geschrieben.

Die Robustheit kommt aus drei Teilen:

- **Sichern:** Vor dem Kopieren werden die Preferences per `commit()` geschrieben und
  die `-wal`-Dateien von Launcher- und Room-Datenbank per `PRAGMA wal_checkpoint(FULL)`
  in die Hauptdatei gefaltet; danach werden die Datenbankdateien kopiert.
- **Wiederherstellen:** Die ZIP-Einträge werden zuerst in einen Cache-Staging-Ordner
  entpackt. Preferences, DataStore und die Room-Datenbank werden über die laufenden
  APIs der App ersetzt/importiert, `launcher.db` wird als `restored.db` mit
  Besitzer-PID abgelegt. Der nächste Prozess (`LawnchairApp`/`ModelDbController`)
  übernimmt `restored.db` vor dem Laden des Modells, löscht Journal-/WAL-Reste der
  alten Datei und führt `RestoreDbTask` aus. Ein Fehler räumt `restored.db*` wieder auf.
- **Profile:** Bei manuellen Restores ordnet `RestoreDbTask` jeden Work-Profil-Eintrag
  einem vorhandenen Profil zu: gleiche Serial, sonst das einzige verwaltete Profil,
  sonst löschen mit Logeintrag. Dieselbe Zuordnung wird auf Symbol-Overrides
  (`IconOverride.target` mit `#serial`) und die Schlüssel von `pref_appNameMap`
  angewendet; nicht zuordenbare Einträge werden entfernt und gezählt.

Die JVM-Tests unter `upbox/tests` prüfen mit synthetischen Fixtures die Profilzuordnung
(gleiche Serial, einziges verwaltetes Profil, keins), das Umschreiben von
IconOverride-/appNameMap-Schlüsseln, `-wal`-Falten sowie das Parsen von Format 1 und 2.

## Automatische Sicherungen, Einstellungsdatei und Sichtschutz

Diese Datenfunktionen liegen im Overlay unter `upbox/src/app/upbox/data/` und
`upbox/src/app/upbox/privacy/`. Ihre Einstellungen nutzen die gesicherten
Haupt-Preferences des Launchers (`com.android.launcher3.prefs`) mit
`upbox_`-Schlüsseln; `PreferenceManager2.kt` bleibt unberührt. Alle Optionen
starten mit Stock-Verhalten (automatische Sicherungen und Sichtschutz sind
standardmäßig aus).

### Automatische Sicherungen

- **Standardmäßig aus, SAF-Ordner.** **Einstellungen > Backup und
  Wiederherstellung > Automatische Sicherungen und Einstellungsdatei** schaltet
  automatische Sicherungen ein, wählt einen Ordner über das Storage Access
  Framework (`ACTION_OPEN_DOCUMENT_TREE`, dauerhafte Lese-/Schreibberechtigung)
  und stellt Aufbewahrung (Standard 10; 3, 5, 10, 20 oder 50) sowie Wartezeit
  (Standard 10 Minuten; 1, 5, 10, 30 oder 60) ein. Schlüssel:
  `upbox_auto_backup_enabled` (Standard `false`), `upbox_auto_backup_folder`,
  `upbox_auto_backup_keep` (Standard 10), `upbox_auto_backup_delay_minutes`
  (Standard 10).
- **Änderungserkennung und Entprellung.** Änderungen an Haupt-Preferences,
  PreferenceManager2-DataStore, Launcher-Datenbank (`launcher*.db`,
  `launcher*.db-wal`), Room-Datenbank (`preferences`, `preferences-wal`) und
  Anpassungsdateien (`customFonts/`, `wallpapers/`, `customIcons/`,
  `upbox_badge_custom.png`) markieren eine Änderung. Jede Änderung verschiebt
  die Frist auf die konfigurierte Wartezeit nach der letzten Änderung; die
  ausstehende Frist überlebt einen Prozess-Neustart. Startrauschen des Launchers
  wird bei bereits aktivierten Sicherungen 10 Sekunden ignoriert, Ereignisse der
  Sicherung selbst werden unterdrückt.
- **Inhalts-Hash.** Vor dem Schreiben werden Preferences per `commit()`
  gesichert und `-wal`-Dateien wie bei manuellen Sicherungen gefaltet. Ein
  SHA-256 über die Sicherungsdateien (Launcher-DB, Preferences-XML, Room-DB,
  DataStore-Datei, Zusatzdateien) wird mit der letzten automatischen Sicherung
  verglichen; gleicher Inhalt schreibt keine Datei.
- **Namen und Aufbewahrung.** Automatische Dateien heißen
  `Wobblechair_Auto_Backup_<yyyy-MM-dd_HH-mm-ss>.lawnchairbackup` (der
  SAF-Provider hängt `.zip` an). Die Aufbewahrung löscht nur ältere Dateien mit
  diesem Auto-Präfix; manuelle `Lawnchair_Backup …`-Dateien werden nie gelöscht.
- **Statuszeile.** Die Einstellungen zeigen letzte Sicherungszeit, ausstehenden
  Zustand, fehlenden Ordner und Fehler. Status, letzter Hash und ausstehende
  Frist liegen in den privaten Preferences `upbox_auto_backup_state`, nicht in
  den gesicherten Haupt-Preferences, damit Status-Schreibvorgänge keine weitere
  Sicherung auslösen.

### Einstellungsdatei (JSON)

**Einstellungen exportieren** schreibt lesbares, stabil sortiertes JSON mit zwei
Abschnitten: `preferences` (alle Werte der gesicherten
Launcher-SharedPreferences, inklusive Tags/Tabs, Badge-, Drawer-, Styling-,
Such-, Fallback-, Gesten- und Aktions-Einstellungen) und `datastore` (alle
PreferenceManager2-DataStore-Werte, inklusive `hidden_apps`). Jeder Eintrag hat
Typ (`string`, `boolean`, `int`, `long`, `float`, `double`, `string_set`) und
Wert; Schlüssel, String-Set-Werte und obere Felder sind sortiert, damit gleiche
Einstellungen byte-identisch exportiert werden. Zugangsdaten-artige Schlüssel
(Passwort/Token/Credential/Secret/API-Key/Cookie/OAuth/Bearer/Private Key)
werden gefiltert, die Nextcloud-Zugangsdatei nie gelesen und die
Layout-Datenbank nicht aufgenommen.

**Einstellungen importieren** öffnet eine JSON-Datei über das Storage Access
Framework, prüft Format/Version, jeden Schlüssel und jeden Wert gegen den
angegebenen Typ und lehnt fehlerhafte Dateien ohne Änderungen ab. Bekannte
Schlüssel stammen aus dem aktuellen Stand plus dem Katalog in `SettingsJson.kt`;
unbekannte Schlüssel (inklusive Zugangsdaten-artiger Schlüssel und unbekannter
oberer Felder) werden mit Warnung ignoriert. Vor dem Übernehmen zeigt ein
Dialog Zähler und eine Zusammenfassung hinzugefügter, geänderter und entfernter
Schlüssel sowie der ignorierten unbekannten Schlüssel. Das Übernehmen ersetzt
Haupt-Preferences und DataStore-Werte durch den importierten Stand und startet
den Launcher neu; die Layout-Datenbank bleibt unberührt.

### Sichtschutz für versteckte Apps

**Einstellungen > App-Drawer > Sichtschutz für versteckte Apps** ist
standardmäßig aus. Beim Einschalten muss diese Warnung bestätigt werden:
*„Dies ist ein Sichtschutz, keine Sicherheit: Apps bleiben in den
Systemeinstellungen, über adb und in anderen Apps sichtbar; App-Daten sind
nicht geschützt.“* (Englisch: *"This is a privacy screen, not security: apps
stay visible in system settings, via adb and other apps; app data is not
protected."*) Ausschalten erfordert eine Geräteauthentifizierung.

Solange der Sichtschutz aktiv ist, sind versteckte Apps (Lawnchairs bestehende
`hidden_apps`-Liste) aus dem Drawer (inklusive Drawer-Ordnern), aus der
App-Suche unabhängig von Lawnchairs Option „Versteckte Apps in der Suche“, aus
der Zuletzt-verwendet-/Vorschlagszeile und Tag-Suchergebnissen ausgeschlossen;
der Einstellungsbildschirm für versteckte Apps ist gesperrt. Auf Startbildschirm
und im Drawer gibt es kein Symbol, Label und keinen Hinweis. Der geheime Zugang
ist konfigurierbar: ein Suchbegriff (Schlüssel `upbox_privacy_keyword`, Standard
`vault`; in der Drawer-Suche eingeben) und/oder eine Startseitengeste (Schlüssel
`upbox_privacy_gesture`, Standard keine; eine der 13 Gestenarten, mit Vorrang
vor der normalen Aktion dieser Geste). Beide öffnen die nicht exportierte
`UpboxPrivacyVaultActivity`, die per `BiometricPrompt` (API 30+,
`BIOMETRIC_STRONG or DEVICE_CREDENTIAL` als Fallback) oder
`KeyguardManager`-Gerätebestätigung (API 26–29) authentifiziert, danach die
versteckten Apps listet und die gewählte startet. Ohne eingerichtete
Bildschirmsperre wird der Zugang verweigert. Schlüssel:
`upbox_privacy_enabled`, `upbox_privacy_keyword`, `upbox_privacy_gesture`.

Die Upstream-Hooks (39 geänderte Zeilen, Budget 150) und Testdetails stehen in
der englischen README.

## Schriften

Google-Schriften werden nicht über den Font-Provider der Google Play-Dienste
geladen, sondern von [Fontsource](https://fontsource.org). Das gilt auch auf
Geräten mit GMS, damit sich der Launcher überall gleich verhält. Der
Schrift-Picker bleibt experimentell (**Einstellungen > Allgemein > Schriften**,
vorher unter **Experimentelle Funktionen** einschalten).

Ablauf:

1. Der Familienname aus `assets/google_fonts.json` wird auf die Fontsource-ID
   abgebildet (Kleinschreibung, Leerzeichen zu Bindestrichen, zum Beispiel
   `JetBrains Mono` → `jetbrains-mono`).
2. `GET https://api.fontsource.org/v1/fonts/<id>` prüft die Familie und liefert
   die TTF-URLs der benötigten Gewichte und Schnitte. Fehlt die Familie
   (HTTP 404), bleibt sie im Picker sichtbar und wird mit „nicht auf
   Fontsource“ markiert.
3. Geladen werden nur TrueType-Dateien (kein WOFF/WOFF2, das kann Android
   nicht über `Typeface` lesen), für `latin` und `latin-ext`. Die URL enthält
   die von der API gemeldete Paketversion (`@5.3.2`); ein Fontsource-Update
   wirkt damit als Cache-Miss.
4. Jede Datei wird als `.part` geschrieben, strukturell geprüft, mit
   `Typeface.createFromFile` geladen und erst dann atomar umbenannt. Kaputte
   oder abgeschnittene Dateien werden verworfen und neu geladen.

**Hosts:** `api.fontsource.org` (Metadaten) und `cdn.jsdelivr.net`
(TTF-Dateien). Nur HTTPS, Timeouts 10 s/20 s, keine Telemetrie und keine neuen
Bibliotheken (vorhandener HTTP-Stack: `HttpURLConnection`).

**Cache:** `filesDir/upbox_fonts/` (nicht `cacheDir`), damit die Schriften
einen Neustart und den Offline-Betrieb überstehen. `meta/` enthält die
API-Antworten (30 Tage frisch, danach wird im Hintergrund erneuert; offline
wird die alte Antwort weiterverwendet). Dateinamen lauten
`<id>-<gewicht>-<stil>-<subset>@<version>.ttf`. Die Gesamtgröße ist auf 32 MiB
begrenzt; die ältesten nicht zuletzt verwendeten Dateien werden gelöscht, die
24 neuesten bleiben. Vorschauen im Picker und in den Allgemein-Einstellungen
nutzen denselben Downloader, starten erst beim Sichtbarwerden und zeigen
Lade- und Fehlerzustand.

Die Logik liegt unter `upbox/src/app/upbox/fonts/`; Upstream-Änderungen sind
nur die Hooks in `FontCache.kt`, `FontSelectionPreference.kt` und
`FontPreference.kt`. Zusammen 89 geänderte Zeilen (Budget 120). Für Inter,
Lora und JetBrains Mono (regular, `latin` + `latin-ext`) belegen die sechs
TTF-Dateien zusammen 311.564 Bytes (rund 304 KiB).

### Upstream-Hooks

| Datei | Zeilen | Inhalt |
| --- | --- | --- |
| `FontCache.kt` | 33–35, 500–508, 520–524 | `GoogleFont.load` lädt über Fontsource; Vorschau-Family ohne GMS-Provider |
| `FontPreference.kt` | 29–36 | Beschreibung der gewählten Schrift nutzt die Fontsource-Vorschau |
| `FontSelectionPreference.kt` | 224–230, 326–332 | Picker-Vorschau mit Lade-, Fehler- und Fehlt-Zustand |

## App-Icon

Das Launcher-Icon ist Dennis' 54×54-Pixel-Art-W (`art/icon/foreground.png`, Palette `art/icon/wobblechair.gpl`, Zeichenhilfe `art/icon/guide-54.png`), umgewandelt in pixelscharfe Android-VectorDrawables (1 px = 2 dp auf der 108-dp-Leinwand des adaptiven Icons) unter `overlay/upbox/res`: `upbox_ic_launcher_foreground`, `upbox_ic_launcher_monochrome`, Farbe `upbox_ic_launcher_background` sowie die adaptiven Icons `upbox_ic_launcher` / `upbox_ic_launcher_round` mit Hintergrund-, Vordergrund- und Monochrome-Ebene. `scripts/icon/regenerate.sh` erzeugt diese Ressourcen aus `art/icon/foreground.png` neu und bricht bei Warnungen zu Halbtransparenz oder Sicherheitszone ab; die Generator-Skripte (`png2vd.py`, `preview.py`, `make_guide.py`) liegen in `scripts/icon/`, Zeichenhilfe und englische Anleitung in `art/icon/README.md` (deutsches Original: `art/icon/README.de.md`).

Das Manifest verweist bei `android:icon` auf `@mipmap/upbox_ic_launcher` und bei `android:roundIcon` auf `@mipmap/upbox_ic_launcher_round`. `minSdk` ist 26, daher brauchen adaptive Icons keinen alten PNG-Fallback; Debug-Builds nutzen dasselbe Manifest und dieselben Ressourcen und unterscheiden sich nur durch das Paket-Suffix `.debug`. Die Icon-Dateien von Lawnchair bleiben unangetastet. Patch `1400-branding` ersetzt außerdem das Lawnchair-Logo als App-Identität auf dem Über-Bildschirm, bei Einstellungen-/Kurzbefehl-Aktivitäten, im Platzhalter für das System-Icon-Pack, im Markt-Suchergebnis und bei Gestenaktions-Symbolen; Lawnchair-Attributionstexte und Lizenzhinweise bleiben unverändert. Die nicht gebauten `nightly`/`go`-Source-Sets und das alte Root-`AndroidManifest.xml` behalten ihre Upstream-Icon-Verweise.

Die 33 geänderten Upstream-Zeilen (Budget 40) stehen in der englischen README.

## Patch-Stack

Die Patches bilden einen geordneten Stapel. Maßgeblich ist der Dateiname
`patches/NNNN-thema.patch`; angewendet wird lexikografisch. Ein Thema darf
mehrere Patches haben (`0010-badge-drawable`, `0011-badge-...`). Jeder Patch
darf jede Upstream-Datei ändern, auch wenn andere Patches dieselbe Datei
bereits angefasst haben.

| Nummern | Thema | Budget (geänderte Zeilen) |
| --- | --- | --- |
| `0001`–`0009` | build | 15 |
| `0010`–`0099` | badge | 100 |
| `0100`–`0199` | gestures | 450 |
| `0200`–`0299` | drawer | 250 |
| `0300`–`0399` | fonts | 120 |
| `0400`–`0499` | popup | 60 |
| `0500`–`0599` | backup | 200 |
| `0600`–`0699` | nogoogle | 150 |
| `0700`–`0799` | styling | 310 |
| `0800`–`0899` | actions | 120 |
| `0900`–`0999` | drawerorg | 200 |
| `1000`–`1099` | search | 150 |
| `1100`–`1199` | fallbackicons | 80 |
| `1200`–`1299` | data | 150 |
| `1300`–`1399` | smartspace | 150 |
| `1400`–`1499` | branding | 40 |

`patches/BUDGETS` enthält diese Bereiche. `mkpatch.sh` verweigert Namen außerhalb
der Bereiche und leere Diffs; `patch-stats.sh` prüft die Budgets.

**Markerregel:** Jede hinzugefügte Zeile enthält `upbox:`. Zusammenhängende
Blöcke dürfen stattdessen zwischen Blockmarkern stehen:

```java
// upbox: begin
... beliebiger Code ohne Einzelmarker ...
// upbox: end
```

In XML entsprechend `<!-- upbox: begin -->` und `<!-- upbox: end -->`. Entfernte
Zeilen brauchen keinen Marker. `mkpatch.sh` prüft jeden erzeugten Patch und
bricht bei einer unmarkierten Zeile ab.

Patches im Submodul `platform_frameworks_libs_systemui` tragen im Diff die
vollständigen Pfade (zum Beispiel
`platform_frameworks_libs_systemui/iconloaderlib/src/...`). `apply.sh` erkennt
das Submodul, wendet den Patch dort mit `-pN --3way` an und legt im Submodul
einen Commit `upbox-patch: <datei>` ab; im Superprojekt entsteht zusätzlich ein
leerer Marker-Commit, damit die Patch-Reihenfolge in `work/` sichtbar bleibt.
Der Gitlink im Superprojekt wird dabei nicht verändert. Neue Dateien im
Submodul liegen unter dem gespiegelten `overlay/`-Pfad und bleiben wie alle
Overlay-Dateien unversioniert.

### Neues Thema anlegen

```bash
./scripts/apply.sh
# Dateien in work/ bearbeiten, Marker setzen
./scripts/mkpatch.sh 0010-badge-drawable
./scripts/apply.sh                  # kompletten Stack erneut prüfen
```

Soll ein Patch zwischen vorhandene Patches einsortiert werden, vorher nur bis
zum Vorgänger anwenden, zum Beispiel `./scripts/apply.sh --upto 0009`, dann
`mkpatch.sh 0010-...`, danach wieder der vollständige `apply.sh`.

### Älteren Patch ändern

```bash
./scripts/apply.sh --upto 0001
# work/ bearbeiten
./scripts/mkpatch.sh 0001           # oder eindeutig: mkpatch.sh 0001-...
./scripts/apply.sh                  # alle späteren Patches erneut prüfen
```

`mkpatch.sh` verlangt, dass der Patch der oberste Commit in `work/` ist, und
schreibt ihn als Diff gegen den Commit darunter neu; den `work/`-Commit amendet
es. Ändert sich dadurch Kontext eines späteren Patches, muss dieser wie oben
neu erzeugt werden.

### Budgets prüfen

```bash
./scripts/patch-stats.sh
```

Das Skript nennt geänderte Zeilen pro Patch und Datei, summiert pro
`BUDGETS`-Bereich und gibt `PASS`/`FAIL` aus. Der Exit-Code ist 1, sobald ein
Patch oder eine Summe das Budget überschreitet.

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

Standardmäßig wird `system-images;android-36;google_apis;x86_64` (Android 16,
x86_64, ohne Google Play) verwendet. Play-Images sind gesperrt (kein `adb root`,
keine freie Profilverwaltung) und brauchen mehr Ressourcen. Für Prüfungen ohne
Google-Dienste – etwa das Verhalten auf einem de-Googled Gerät mit microG –
gibt es zusätzlich das AOSP-`default`-Image ohne GMS:

```bash
"$ANDROID_SDK_ROOT/cmdline-tools/latest/bin/sdkmanager" --install \
    "system-images;android-36;default;x86_64"
```

AVD `upbox-test` (Pixel-7-Profil) und `upbox-nogms` (AOSP, gleiches Profil)
legt `emu.sh create-avd` an; das Skript schreibt auch die Test-Einstellungen:

```bash
./scripts/emu.sh create-avd upbox-test \
    "system-images;android-36;google_apis;x86_64"
UPBOX_AVD=upbox-nogms ./scripts/emu.sh create-avd upbox-nogms \
    "system-images;android-36;default;x86_64"
```

Ohne Argumente nimmt `create-avd` `UPBOX_AVD` (Default `upbox-test`) und
`UPBOX_SYSTEM_IMAGE` (Default `system-images;android-36;google_apis;x86_64`).
Ein vorhandenes AVD wird nicht überschrieben.

| Eigenschaft | Wert |
| --- | --- |
| Auflösung / Dichte | 1080 × 2400, 420 dpi |
| RAM | 4 GB (`hw.ramSize=4096M`) |
| Kerne | 2 (`hw.cpu.ncore=2`) |
| GPU | `swiftshader_indirect` (Software-Rendering, headless) |
| Userdata | 6 GB (`disk.dataPartition.size=6G`) |
| Start | Kaltstart, keine Snapshots |

Beide AVDs können parallel laufen, wenn sie verschiedene Ports nutzen:

```bash
UPBOX_AVD=upbox-nogms UPBOX_AVD_PORT=5556 ./scripts/emu.sh start
```

Die drei-Tasten-Navigation ist bewusst eingestellt (`settings put secure
navigation_mode 0` bzw. `cmd overlay enable-exclusive --category
com.android.internal.systemui.navbar.threebutton`): Bei Gestennavigation
übernimmt SystemUI den Wisch von der Unterkante und leitet ihn als
Home-Geste um; per `adb input` ist der Drawer dann nicht reproduzierbar zu
öffnen.

Für die Drawer-Prüfung mit Gestennavigation (insbesondere der unteren
Suchleiste) lässt sich das AVD umstellen:

```bash
adb shell cmd overlay enable-exclusive --category \
    com.android.internal.systemui.navbar.gestural
adb shell settings put secure navigation_mode 2
adb shell am start -a android.intent.action.ALL_APPS \
    -n app.lawnchair.upbox.debug/app.lawnchair.LawnchairLauncher
```

`dummyapps` erzeugt die dafür nötigen vielen Einträge:
`./scripts/emu.sh dummyapps 100 --work 20`.

### Befehle

`scripts/emu.sh` gibt für jeden Unterbefehl `PASS` oder `FAIL` aus.

| Befehl | Wirkung |
| --- | --- |
| `create-avd [name] [image]` | Legt ein AVD mit Pixel-7-Profil an und schreibt die Test-Einstellungen (`hw.ramSize`, GPU, Kaltstart, Datenpartition). Vorhandene AVDs werden nicht überschrieben. |
| `start` | Startet `-no-window -no-audio -no-boot-anim -no-snapshot-save -no-metrics`, wartet auf `sys.boot_completed` (Timeout 300 s, `UPBOX_BOOT_TIMEOUT`), meldet Bootzeit und wartet, bis der Startbildschirm den Fokus hat. |
| `stop` | `adb emu kill`, wartet auf das Prozessende, beendet Reste dieses AVD per TERM/KILL und entfernt AVD-Locks. |
| `install <apk>` | `adb install -r`, deaktiviert den Pixel Launcher des Images, setzt `cmd package set-home-activity` und prüft die HOME-Rolle, drückt HOME. |
| `workprofile [apk]` | Legt bei Bedarf ein verwaltetes Profil an (`pm create-user --profileOf 0 --managed work`), startet es, installiert ein Test-APK (`adb install --user <id>`, Standard: neuestes `out/*.apk`) und prüft die Tabs im Drawer. |
| `dummyapps <n> [--work <m>]` | Baut `n` minimale Launcher-APKs mit eigenen Namen/Farben lokal mit `aapt2`/`d8`/`apksigner` (kein Netzwerk) nach `out/dummyapps/` und installiert sie in user 0; mit `--work <m>` zusätzlich `m` weitere ins Arbeitsprofil. |
| `shot <name>` | `adb exec-out screencap -p` nach `out/screens/<name>.png`, prüft PNG-Signatur. |
| `drawer` | Öffnet den App-Drawer (mehrstufige Geste, siehe Grenzen) und prüft die Tabs per `uiautomator`. |
| `home` | Drückt HOME. |
| `settings` | Öffnet `app.lawnchair.ui.preferences.PreferenceActivity`. |
| `status` | Emulator läuft ja/nein, gebootet ja/nein, Launcher-Paket und -Version, HOME-Komponente, Nutzerprofile. |

Variablen: `UPBOX_AVD` (Default `upbox-test`), `UPBOX_AVD_PORT` (Default
`5554`), `UPBOX_BOOT_TIMEOUT` (Default `300`), `UPBOX_SYSTEM_IMAGE` (Default
`system-images;android-36;google_apis;x86_64`).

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
   liegen. `work/.upbox-state` nennt den fehlgeschlagenen Patch, zum Beispiel
   `0099-selftest.patch`.
2. Konfliktmarker in den betroffenen Dateien in `work/` beheben. Die
   Markerregel gilt auch für die Auflösung: neue Zeilen brauchen `upbox:` oder
   müssen zwischen `upbox: begin`/`upbox: end` liegen.
3. `./scripts/update.sh --continue` prüft, dass keine Konfliktmarker mehr
   vorhanden sind, erzeugt den fehlgeschlagenen Patch neu (gleiche
   Markerprüfung wie `mkpatch.sh`), wendet den kompletten Stack erneut an und
   schreibt `upstream.lock` nur bei vollständigem PASS.
4. Bricht der erneute Lauf wieder ab, bleibt der neue Stand in `work/` und
   `--continue` kann erneut ausgeführt werden.
5. Zum Verwerfen genügt `./scripts/apply.sh`: Es setzt `work/` auf den alten
   Lock-Commit zurück; die Patchdateien bleiben unverändert.

`mkpatch.sh` erzeugt den Patch als Diff vom Commit unter dem Zielpatch auf den
Arbeitsbaum, damit auch von `git apply --3way` gestagte Änderungen enthalten
sind.

## CI

Beide Workflows laufen auf `ubuntu-latest`. Das Repo ist öffentlich, daher
kostenlos; die Zeiten sind Wandzeit pro Lauf.

### `build.yml`

- Trigger: **nur** `workflow_dispatch` und Tags `v*.*.*` – kein Build pro Push.
- JDK 21, Gradle-Cache, Android SDK 37.2, Timeout 60 Minuten, Concurrency mit
  `cancel-in-progress`; volle Historie und Tags werden für die Release-Notes
  geladen.
- Signiert mit den Repo-Secrets. Ein manueller Lauf baut aus `VERSION`
  (inklusive `-dev`-Suffix), lädt die APK 7 Tage als Artifact hoch und erstellt
  nie ein Release. Ein Tag-Lauf prüft strenges SemVer und den `VERSION`-Abgleich
  (ohne `-dev`) und erstellt dann ein veröffentlichtes
  (Nicht-Draft-)Release **Wobblechair vX.Y.Z** (bei Pre-Release-Tags mit
  `--prerelease`) mit `wobblechair-vX.Y.Z.apk`,
  `wobblechair-vX.Y.Z.apk.sha256` und gruppierten Release-Notes inklusive der
  gepinnten Lawnchair- und Fugueti-Commits. Vorhandene Releases/Assets werden
  nicht überschrieben; der Lauf schlägt fehl.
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
