# Google-Abhängigkeiten in Wobblechair (upbox-launcher)

> **Hinweis zum Stand (2026-12-19):** Dieses Audit ist eine datierte Bestandsaufnahme vom 14./15. Dezember 2026. Seitdem kamen die vollständige Wobblechair-Branding-Überarbeitung, die eigenständige `upbox_recents`-Modullösung für den Recents-Anbieter (Root zwingend erforderlich, kein Weg ohne Root) und weitere Funktionen hinzu; den aktuellen Funktionsumfang und die Recents-Anbieter-Einrichtung beschreiben [README.md](../README.md), [features.md](features.md) und [tools/kernelsu/upbox_recents/README.md](../tools/kernelsu/upbox_recents/README.md). Der Google-Feed (G1) bleibt bewusst offen; die übrigen unten geführten Google-Abhängigkeiten sind wie dort dokumentiert behandelt.

Stand: 2026-12-14, Branch `dev`, Commit `1766cb491a8aded6a417b61690d72b1c0929d000`
(„fonts: load Google fonts from Fontsource“), Upstream-Pin `0437e04`.
Statusstand: 2026-12-15 (Spalte `Status`: `fixed` / `open`).

Ziel dieses Audits ist eine Bestandsaufnahme, keine Änderung am Launcher. Es
beantwortet für jede gefundene Google-Abhängigkeit:

1. Welches sichtbare Feature hängt daran?
2. Was passiert auf einem Gerät ohne Google-Dienste?
3. Behalten, ersetzen, verstecken oder entfernen – mit Aufwand und
   geschätzten Upstream-Patchzeilen?

Die Projektregel lautet: Jedes Feature muss auf Geräten ohne Google-Dienste
funktionieren (Dennis nutzt iodéOS + microG).

## Vorbedingungen

| Prüfung | Ergebnis |
| --- | --- |
| Fonts-Task auf `dev` | `1766cb4` vorhanden |
| `HEAD == origin/dev` | ja, beide `1766cb491a8aded6a417b61690d72b1c0929d000` |
| Arbeitsbaum sauber | ja |
| `scripts/apply.sh` | alle Patches `PASS`, Exit 0 |
| Git-Identität | `upbox-org <32235655+upbox-org@users.noreply.github.com>` |
| AVD `upbox-nogms` | vorhanden, bootet (Android 16, SDK 36, AOSP-`default`-Image) |

Während des Audits wurde `scripts/build.sh` erneut ausgeführt:
`BUILD SUCCESSFUL`, APK `out/upbox-0437e04.apk`, Signer-SHA-256
`1d4812f7390ffdf56439a00b8b90cb4ac82c60263f37f3939c946f59eb8bd4cc`.

## Testgerät und Methode

Das AVD `upbox-nogms` nutzt `system-images;android-36;default;x86_64`
(Pixel-7-Profil, 1080 × 2400, 420 dpi) und wurde mit dem Release-APK
installiert. Es enthält **kein** Google-Paket:

```text
$ adb -s emulator-5556 shell pm list packages | grep -Ei 'google|gms|vending|gsa|systemintelligence'
(none)
$ adb -s emulator-5556 shell pm list packages | wc -l
182
```

`com.android.quicksearchbox` ist die AOSP-Quick-Search-Box und kein
Google-Dienst. Ebenfalls nicht vorhanden:

- Google App / GSA (`com.google.android.googlequicksearchbox`)
- Play Store (`com.android.vending`)
- Android System Intelligence (`com.google.android.as`)
- Google Lens (`com.google.ar.lens`)
- irgendein `com.google.android.gms`-Paket (auch kein microG in diesem AVD)

Die für dieses Audit wichtigen Dienste fehlen ebenfalls:

```text
$ adb -s emulator-5556 shell cmd package query-services \
    -a com.android.launcher3.WINDOW_OVERLAY
No services found

$ adb -s emulator-5556 shell service list | \
    grep -Ei 'search_ui|prediction|contextual|smartspace'
(none)
```

Für die Netzwerkprüfungen war das AVD zunächst im Flugmodus. Nach dem
Einschalten von WLAN (`AndroidWifi`, 10.0.2.16) funktionierten DNS und
HTTPS; `ping api.fontsource.org`, `ping www.google.com` und der
Fontsource-Download liefen durch. Netzwerkabhängige Ergebnisse unten sind
deshalb mit „online“ markiert.

Screenshots liegen nur in `out/screens/` (gitignored) und werden nicht
committet.

## Scan

### Befehl und Trefferzahl

Der Scan umfasst Lawnchair-Code und -Ressourcen sowie das Upbox-Overlay.
Tests, Build-Ausgaben, `OWNERS` und die generierten Flowerpot-Kataloge sind
ausgeschlossen; Flowerpot wurde separat geprüft (siehe unten).

```bash
rg -n --no-heading -P \
  -g '!**/tests/**' -g '!**/test/**' -g '!**/androidTest/**' \
  -g '!**/*Test.kt' -g '!**/*Test.java' \
  -g '!**/build/**' -g '!**/.gradle/**' -g '!**/OWNERS' \
  -e 'com\.google\.android\.(?!material\.|msdl\.|common\.|protobuf\.)' \
  -e 'com\.google\.firebase' -e 'play-services' \
  -e 'com_google_android_gms|gms_fonts' \
  -e 'googleapis\.com' -e 'gstatic\.com' -e 'https?://[^" ]*google\.com' \
  -e 'safetynet|SafetyNet|Play Integrity|IntegrityManager|IntegrityToken' \
  -e 'com\.google\.ar\.lens' -e 'com\.android\.vending|market://' \
  work/lawnchair/src work/lawnchair/res work/lawnchair/AndroidManifest.xml \
  work/AndroidManifest.xml work/src work/res work/quickstep/src work/quickstep/res \
  work/quickstep/AndroidManifest.xml work/upbox/src work/upbox/res
```

**Ergebnis: 230 Treffer in 62 Dateien.** Die vollständige Zuordnung steht im
Anhang; dort ist jede Zeile entweder einem Feature (`G1`–`G10`) oder als
irrelevant (`I`) mit Begründung markiert.

Treffer nach Gruppe:

| Gruppe | Treffer | Bedeutung |
| --- | ---: | --- |
| `G7` Standard-Workspace | 118 | Google-Apps in `default_workspace_*.xml` (Play-Store-Einträge separat unter `G8`) |
| `G8` Play-Store-Aktionen | 42 | `com.android.vending`, `market://`, `play.google.com`, Store-Downloads |
| `I` irrelevant | 28 | tote Ressourcen, Kommentare, Filterlisten, Protobuf-Namensraum, Policy-Links |
| `G1` Feed | 20 | FeedBridge, LauncherClient, Overlay-Anbindung |
| `G2` At a Glance | 10 | GSA-Widget/Reader/Modes |
| `G4` QSB-Anbieter | 5 | Google, Google Go, YouTube |
| `G6` Lens | 4 | Lens-Erkennung in Quickstep/QSB |
| `G5` Web-Suche | 2 | Google-Suggest-API |
| `G3` Hotseat | 1 | Google-Suchleiste |

### Was der Scan nicht findet

Explizit **null Treffer** gab es für:

- `com.google.android.gms` (Play Services) und `com.google.android.gsf`
- Firebase (`com.google.firebase`, `firebase`)
- Play-Services-/Firebase-Gradle-Abhängigkeiten (`play-services-*`)
- SafetyNet / Play Integrity (`SafetyNet`, `IntegrityManager`, `IntegrityToken`)
- `googleapis.com` und `gstatic.com`

Die fünf Treffer auf `com_google_android_gms` stehen ausschließlich in der
ungenutzten `work/res/values/font_certs.xml` (GMS-Font-Zertifikate). Es gibt
keinen Code, der sie referenziert; der Font-Provider der Play-Dienste wurde
im Fonts-Task durch Fontsource ersetzt.

### Zusätzliche Scans außerhalb des Primärscans

Die generierten App-Kataloge enthalten Google-Paketnamen als Daten, nicht als
Dienstabhängigkeit:

```bash
rg -n 'com\.google\.' work/lawnchair/assets/flowerpot | wc -l   # 41 in 16 Dateien
rg -n 'com\.google\.|play\.google|google\.com' work/flowerpot | wc -l  # 43 (Tooling)
```

Beide Gruppen sind irrelevant: Flowerpot dient nur der Kategorisierung
installierter Apps; nicht installierte Pakete werden nie ausgewertet. Das
Python-Tooling unter `work/flowerpot/` erzeugt nur diese Listen und läuft
nicht im Launcher. Im Overlay (`work/upbox/src`, `work/upbox/res`) gibt es
außer zwei `com.google.android.msdl`-Imports (lokales AOSP-Haptikmodul) und
Pixelarticons-Namen wie `google`/`google-chrome` keine Google-Referenzen.

## Zusammenfassung

Aufwand: `S` ≈ bis 0,5 Tag und bis ~30 Patchzeilen, `M` ≈ 1–2 Tage und
~30–120 Zeilen, `L` > 2 Tage bzw. > 120 Zeilen. „Patchzeilen“ sind
geschätzte geänderte Zeilen im Upbox-Patchstack, keine Produktionszeilen.

| ID | Feature | Google-Abhängigkeit | Datei:Zeile (Auswahl) | Verhalten ohne Google | Vorschlag | Aufwand | Status |
| --- | --- | --- | --- | --- | --- | --- | --- |
| G1 | Google-Feed / Minus One | GSA/Pixel-Launcher-Overlay (`WINDOW_OVERLAY`) | `FeedBridge.kt:39,49–57,182`; `LauncherClient.java:425`; `OverlayCallbackImpl.kt:149–154`; `HomeScreenPreferences.kt:147–158` | Schalter „Show feed“ ist aktiv, obwohl kein Provider existiert; Einschalten bewirkt nichts, keine Feed-Seite | Behalten, aber nur bei tatsächlich vorhandenem Bridge anbieten; FOSS-Provider (HomeFeeder GPL-3.0, Smartspacer GPL-3.0) dokumentieren | S, ~10 Zeilen | open |
| G2 | At a Glance / Smartspace | GSA-Widget und -Settings-Intent | `SmartspaceMode.kt:50,59`; `SmartspaceQsb.kt:43,57,59`; `SmartSpaceHostView.kt:108`; `SmartspaceWidgetReader.kt:151,162–164` | Lawnchair-Modus funktioniert; Google/Google Search sind sichtbar, aber deaktiviert; Wetterquelle fehlt | Google-Modi ohne GSA ausblenden statt nur deaktivieren; Lawnchair/Smartspacer behalten | S, ~10 Zeilen | fixed |
| G3 | Hotseat-Suchleiste | GSA-Paket | `HotseatMode.kt:47` | „Google search bar“ deaktiviert; Lawnchair-Leiste funktioniert | Eintrag ohne GSA ausblenden | S, ~5 Zeilen | fixed |
| G4 | QSB-Suchanbieter | Google App, Google Go, YouTube | `Google.kt:27,30`; `GoogleGo.kt:12,15`; `Youtube.kt:13`; `PreferenceManager2.kt:323–325` | Standard kippt nach Live-Info auf Google; Tippen öffnet `google.com` im Browser; Google Go/YouTube nur mit Play Store | Remote-Defaults validieren; Standard App Search oder DuckDuckGo; Google-Einträge ohne App ausblenden | M, ~35 Zeilen | fixed |
| G5 | Web-Suchvorschläge | Google Suggest (`google.com/complete/search`) | `BuiltInWebSearchProviders.kt:39,86`; `config.xml:103`; `PreferenceManager2.kt:642–643` | Funktioniert online, sendet aber alle Suchanfragen an Google | Standard auf DuckDuckGo/Startpage; Google nur bewusst wählbar; Remote-Default filtern | S, ~10 Zeilen | fixed |
| G6 | Lens-Aktionen | `com.google.ar.lens` | `QuickstepPreferences.kt:41`; `LawnchairOverviewActionsView.kt:86`; `ImageActionUtils.java:335`; `LawnQsbLayout.kt:224` | Auf AVD vollständig versteckt; keine Crashs | Behalten, keine Änderung | S, 0 | fixed |
| G7 | Standard-Workspace | Google-Apps und Play Store in Layouts | `default_workspace_5x5.xml:82–118`; `default_workspace_splitdisplay_4x6.xml:4–69`; `default_workspace_7x3.xml:27–62` | Fehlende Apps werden übersprungen; Home wirkt leer, Google-Ordner/Play-Store-Icons fehlen | Überspringen behalten; optional neutralen Ordner statt Google-Ordner anlegen | M, ~120 Zeilen (optional) | fixed |
| G8 | Play-Store-Aktionen | Play Store / `market://` | `QsbSearchProvider.kt:99,107`; `IconPackPreferences.kt:198,207`; `config.xml:38`; `default_workspace_*.xml` | Download-Symbol öffnet Play-Store-Webseite; im AOSP-Browser `ERR_UNKNOWN_URL_SCHEME`; Icon-Pack-Link tot | Play-only-Aktionen ohne Store ausblenden; F-Droid/Aurora oder offizielle Webseite anbieten | M, ~30 Zeilen | fixed |
| G9 | Schriften | GMS-Font-Provider (entfernt), Restzertifikate | `FontCache.kt:33–35,500–508,520–524`; `font_certs.xml:3–12`; `UpboxFontsource.kt:49–51,298–300` | Funktioniert vollständig über Fontsource; frische TTFs wurden ohne GMS geladen | Behalten; `font_certs.xml` löschen | S, ~14 Zeilen | fixed |
| G10 | ASI-Suche („Global search via ASI“) | `android.app.search.SearchUiManager` (Android System Intelligence) | `LawnchairSearchAlgorithm.kt:227–235`; `LawnchairASISearchAlgorithm.kt:97,131–133` | Auf AVD versteckt (Recents deaktiviert); auf Geräten mit Lawnchair als Recents-Provider und ohne ASI droht `checkNotNull`-Abbruch | Systemdienst und Kompatibilitätsergebnis prüfen; Eintrag sonst ausblenden | S, ~20 Zeilen | fixed |
| G11 | System-Predictions | `AppPredictionManager` (ASI) | `PredictionMode.kt:37` | „System“ wird nicht angeboten; Standard Lawnchair funktioniert | Behalten | S, 0 | open |
| G12 | Contextual Search / Assistant | `ContextualSearchManager`, `ACTION_ASSIST` | `ContextualSearchInvoker.kt:69,167`; `OpenAssistantHandler.kt:15–44` | Kein Contextual-Search-Feature; Fallback auf Assistant bzw. Spracheingabe-Einstellungen | Behalten | S, 0 | open |

Hinweise zur Umsetzung: G4/G5 nutzen Brave Search als Default (Remote-`google` wird ignoriert, bestehende
Nutzerauswahl bleibt, Google bleibt wählbar). G8 nutzt ausschließlich `market://details?id=<pkg>` und blendet
Aktionen ohne Handler aus. G7 verweist über die Device-Profile auf das neutrale `default_workspace_upbox.xml`.
G9 löscht die ungenutzte `font_certs.xml`. G10 prüft `SearchUiManager` und fängt Kompatibilitätsfehler ab.
G1 bleibt bewusst offen (Feed ist nicht Teil dieser Aufgabe); G11/G12 bleiben unverändert und funktionieren
ohne Google-Dienste.

## Details

### G1 – Google-Feed / Minus One

**Abhängigkeit.** Lawnchair implementiert die Minus-One-Seite nicht selbst,
sondern bindet einen Overlay-Dienst über `com.android.launcher3.WINDOW_OVERLAY`.
Die eingebauten Bridges sind die Google App/GSA
(`com.google.android.googlequicksearchbox`) und der Pixel Launcher
(`com.google.android.apps.nexuslauncher`); dazu kommen FOSS-fähige
Custom-Bridges (`app.lawnchair.lawnfeed`, Smartspacer, HomeFeeder usw.).
`FeedBridge.kt:39` setzt `shouldUseFeed` für normale Release-Builds auf
`true`; `FeedBridge.kt:182` lässt `useBridge()` deshalb auch dann `true`
liefern, wenn keine passende Bridge installiert ist. `resolveBridge()` findet
dann zwar keinen Dienst (`FeedBridge.kt:49–57`), aber
`OverlayCallbackImpl.minusOneAvailable()` (`:149–154`) und damit der Schalter
in `HomeScreenPreferences.kt:147–158` bleiben aktiv.

**Ohne Google.** Auf `upbox-nogms` gibt es keinen `WINDOW_OVERLAY`-Dienst
(`query-services`: „No services found“). „Show feed“ ist trotzdem
`enabled=true`; nach dem Einschalten erscheint kein „Feed provider“, und ein
Wischen von der Startseite öffnet keine Feed-Seite. Die App stürzt nicht ab,
aber das Feature ist eine leere Zusage. Das ist **degradiert bis broken**,
nicht „hidden“.

**Vorschlag: behalten und korrekt gaten.** `minusOneAvailable()` und
`FeedPreference` sollten auf `FeedBridge.resolveBridge() != null` bzw. eine
echte installierte Bridge prüfen. Ohne Bridge: Schalter ausblenden und
`enable_feed` ignorieren. Die Google-Bridge kann für Geräte mit GMS erhalten
bleiben; für die FOSS-Seite sind HomeFeeder (GPL-3.0) und Smartspacer
(GPL-3.0) bereits über die Whitelist erreichbar. Kein neuer Code-Dependency.

**Aufwand:** S, ca. 10 Upstream-Patchzeilen (FeedBridge, OverlayCallback,
HomeScreenPreferences).

### G2 – At a Glance / Smartspace

**Abhängigkeit.** Die Modi `Google` und `Google Search` prüfen auf
`com.google.android.googlequicksearchbox` (`SmartspaceMode.kt:50,59`) und
binden das GSA-Smartspace-Widget (`SmartspaceQsb.kt:57–59`). Der Reader liest
Wetter/Kalender aus dem GSA-Widget (`SmartspaceWidgetReader.kt:151,162–164`)
und öffnet die GSA-Smartspace-Einstellungen (`SmartSpaceHostView.kt:108`).

**Ohne Google.** Der Standardmodus `Lawnchair` zeigt Datum/Uhrzeit und die
lokalen Quellen (Batterie, Taschenlampe, Now Playing, Onboarding). In den
Einstellungen sind `Google` und `Google Search` sichtbar, aber
`enabled=false`; „What to show“ enthält keine Wetterquelle. Wird ein
Google-Modus aus einem Backup wiederhergestellt, setzt `Workspace.java:694–700`
ihn beim Start auf `Lawnchair` zurück. **Funktioniert/degrades gracefully.**

**Vorschlag: behalten, ohne GSA ausblenden.** Die deaktivierten Einträge
können ausgeblendet werden; der Lawnchair-Modus und Smartspacer (GPL-3.0)
bleiben. Optional kann der GSA-Reader entfernt werden, wenn keine
Google-Unterstützung mehr gewünscht ist. Aufwand S, ca. 10 Zeilen (nur
Darstellung).

### G3 – Hotseat-Suchleiste

**Abhängigkeit.** `GoogleSearchHotseat` prüft auf GSA
(`HotseatMode.kt:47`) und würde die Google-Suchleiste als Hotseat-Widget
verwenden.

**Ohne Google.** Der Eintrag „Google search bar“ ist im Auswahldialog
deaktiviert (`enabled="false"`); die Lawnchair-Suchleiste ist Standard und
funktioniert. `Hotseat.java:146–150` fällt bei einem nicht verfügbaren Modus
auf `LawnchairHotseat` zurück. **Degradiert/hidden.**

**Vorschlag:** Eintrag ohne GSA ausblenden. S, ca. 5 Zeilen.

### G4 – QSB-Suchanbieter

**Abhängigkeit.** Die Anbieter `Google` (`com.google.android.googlequicksearchbox`),
`Google Go` (`com.google.android.apps.searchlite`) und `YouTube`
(`com.google.android.youtube`) setzen die jeweilige App voraus. Der
Standardwert kommt aus `config.xml` (`google`) bzw. aus den Live-Informationen
von `lawnchair.app`; `PreferenceManager2.kt:323–325` übernimmt
`dock_search_bar_provider` ungeprüft als Default.

**Ohne Google.** Nach einem frischen Start war der QSB zunächst App Search
und öffnete den lokalen App-Drawer. Sobald die Einstellungen einmal geöffnet
wurden, lädt `SyncLiveInformation` die Remote-Features
(`dock_search_bar_provider=google`, `web_suggestion_provider=google`). Nach
einem Kaltstart war Google ausgewählt; ein Tippen auf die Suchleiste öffnete
`https://www.google.com/` im WebView-Browser. Google Go und YouTube sind mit
„App required“ deaktiviert; ihr Download-Symbol führt in die Play-Store-Sackgasse
(siehe G8). **Degradiert: Website-Fallback funktioniert, ist aber eine
Google-Nutzung ohne Google-App.**

**Vorschlag: ersetzen/validieren.** Remote-Defaults gegen die installierten
Pakete prüfen (Google nur übernehmen, wenn GSA installiert ist); für
`APP_AND_WEBSITE` als Default nur die App werten, nicht die Website. Default
auf App Search oder DuckDuckGo (bereits implementiert, kein neuer Code) und
Google-Einträge ohne App ausblenden. Aufwand M, ca. 35 Zeilen in
`PreferenceManager2`, `QsbSearchProvider` und der Anbieterliste.

### G5 – Web-Suchvorschläge

**Abhängigkeit.** `GoogleWebSearchProvider` fragt
`https://www.google.com/complete/search` ab und baut Such-URLs auf
`google.com` (`BuiltInWebSearchProviders.kt:39,86`). Der Default ist
`google` (`config.xml:103`, `PreferenceManager2.kt:642–643`); die
Web-Vorschläge sind standardmäßig aktiv.

**Ohne Google.** Online funktionieren Vorschläge und „Search on Google“ auch
ohne GMS; im Test erschienen „From the web“-Vorschläge und der Suchbefehl.
Es werden aber Suchbegriffe an Google übertragen. **Funktioniert, verstößt
gegen die De-Google-Regel.**

**Vorschlag: ersetzen.** DuckDuckGo ist bereits als
`DuckDuckGoWebSearchProvider` vorhanden; Startpage/Kagi sind ebenfalls
implementiert. Default auf einen dieser Anbieter ändern und Remote-`google`
ignorieren. Für maximale Unabhängigkeit ist ein selbst gehostetes SearXNG
(AGPL-3.0) über den bestehenden Custom-Provider möglich; dafür ist keine neue
Bibliothek nötig. Aufwand S, ca. 10 Zeilen.

### G6 – Lens

**Abhängigkeit.** Lens wird über `com.google.ar.lens` erkannt bzw. gestartet
(`QuickstepPreferences.kt:41`, `LawnchairOverviewActionsView.kt:86`,
`ImageActionUtils.java:335`, `LawnQsbLayout.kt:224–245`).

**Ohne Google.** Auf dem AVD ist Lens nicht installiert. Die Quickstep-Seite
zeigt keine Lens-Aktion; die Overview-Action wird per
`isLensAvailable()` weggelassen, das QSB-Lens-Icon ist `null`. Kein Crash,
kein toter Eintrag. **Hidden.**

**Vorschlag: behalten, keine Änderung.** Aufwand S/0.

### G7 – Standard-Workspace

**Abhängigkeit.** Die mitgelieferten Layouts enthalten einen Google-Ordner
(GSA, Gmail, Maps, YouTube, Drive, YouTube Music, Play Movies, Duo, Photos),
Play-Store- und Kamera-Einträge sowie im Split-Display-Layout ein
GSA-Wetter-Widget und Google-Apps
(`default_workspace_5x5.xml:82–118`,
`default_workspace_splitdisplay_4x6.xml:4–69`,
`default_workspace_7x3.xml:27–62`, `default_workspace_8x3.xml:27–62`).

**Ohne Google.** Beim frischen Start auf `upbox-nogms` wurden fehlende
Favoriten übersprungen: sichtbar blieben die AOSP-Apps (Phone, Messaging,
Contacts, WebView Browser Tester) und die Standard-Hotseat; Google-Ordner
und Play Store fehlten, es gab keinen Crash. Die Startseite ist dadurch
allerdings leerer. Der Split-Display-/Tablet-Fall wurde auf dem
Phone-Profil nicht ausgeführt; die Loader-Logik überspringt fehlende
Komponenten auch dort. **Degradiert (kosmetisch).**

**Vorschlag: Überspringen behalten; optional ersetzen.** Ein neutraler
„Tools“-Ordner oder ein bewusst leeres Layout wäre ehrlicher als ein
Google-Ordner, der nie erscheint. Aufwand M, ca. 120 Zeilen über die
Workspace-XMLs; ohne Änderung 0.

### G8 – Play-Store-Aktionen

**Abhängigkeit.** Download-Buttons und Store-Links verwenden
`market://details?id=…` und fallen auf `https://play.google.com/...` zurück
(`QsbSearchProvider.kt:99,107`, `IconPackPreferences.kt:198,207`,
`config.xml:38`). Auch mehrere Suchanbieter (Firefox, Pixel Search, Sesame)
verlinken ihre Play-Store-Seite; die Default-Workspaces enthalten
`com.android.vending` und `market://details?id=com.android.launcher`.

**Ohne Google.** Auf dem AVD gibt es keinen Play Store. Ein Tippen auf den
Download-Button von Google Go öffnete den WebView Browser Tester, der
`intent://play.google.com/...` mit `ERR_UNKNOWN_URL_SCHEME` ablehnte – eine
sichtbare Sackgasse. Mit einem echten Browser würde lediglich die
Play-Store-Webseite erscheinen; installieren lässt sich dort ohne Play Store
nichts. **Broken/degradiert.**

**Vorschlag: verstecken oder ersetzen.** Play-only-Anbieter (Google Go,
YouTube, Pixel Search, Sesame) ohne Store ausblenden; für FOSS-Apps
(Firefox, F-Droid, Aurora Store) auf offizielle Webseiten bzw.
`https://f-droid.org/packages/…` verweisen. Icon-Pack-Suche nur anzeigen,
wenn ein Store oder Browser vorhanden ist. F-Droid (GPL-3.0) und Aurora Store
(GPL-3.0) sind die naheliegenden FOSS-Alternativen. Aufwand M, ca. 30 Zeilen.

### G9 – Schriften

**Abhängigkeit.** Der ursprüngliche Lawnchair-Font-Picker nutzte den
GMS-Font-Provider (`FontRequest`/`FontsContract`). Der Fonts-Task hat das
durch Fontsource ersetzt: `FontCache.GoogleFont.load()` und
`composeFontFamily` gehen über `UpboxFontsource`
(`FontCache.kt:500–508,520–524`), die API liegt unter
`api.fontsource.org`, die TTFs unter `cdn.jsdelivr.net`. Übrig ist die
ungenutzte `work/res/values/font_certs.xml` mit den GMS-Zertifikaten.

**Ohne Google.** Nach `pm clear` und mit aktivem WLAN lud der Picker frische
TTFs (Dateizeit 09:48) und zeigte sie in ihrer jeweiligen Schrift an; die
General-Schrift wurde auf „Abel Regular“ umgestellt. Es gab keinen
GMS-Zugriff. **Funktioniert vollständig.** Fontsource ist MIT-lizenziert;
die einzelnen Schriften stehen unter ihren jeweiligen Lizenzen, überwiegend
SIL OFL 1.1.

**Vorschlag: behalten, aufräumen.** `font_certs.xml` entfernen (keine
Referenzen) und den Patch-Stack frei von GMS-Font-Resten halten. Aufwand S,
ca. 14 Zeilen (Datei löschen).

### G10 – ASI-Suche („Global search via ASI“)

**Abhängigkeit.** `LawnchairASISearchAlgorithm` verwendet
`android.app.search.SearchUiManager`, einen Systemdienst, den auf Pixel-
Geräten Android System Intelligence bereitstellt. `isASISearchEnabled()`
(`LawnchairSearchAlgorithm.kt:227–235`) prüft nur SDK-Version und
Recents-Status, nicht die Existenz des Dienstes; `checkSearchCompatibility`
und `createSearchSession` rufen `requireSystemService<SearchUiManager>()`
(`LawnchairASISearchAlgorithm.kt:97,131–133`) ohne Null-Schutz auf.

**Ohne Google.** Auf `upbox-nogms` ist Lawnchair nicht der Recents-Provider
(`config_recentsComponentName` zeigt auf AOSP), deshalb ist
`isRecentsEnabled=false`; der ASI-Eintrag erscheint gar nicht. Es gab keinen
Crash. Auf einem ROM, auf dem Lawnchair Recents stellt, aber ASI fehlt, würde
der Eintrag angeboten und der `checkNotNull`-Fehler im Hintergrund-Executor
den Prozess beenden. **Auf dem Testgerät hidden, latent broken.**

**Vorschlag: gaten.** `isASISearchEnabled` soll
`context.getSystemService(SearchUiManager::class.java) != null` und das
Ergebnis von `deviceSearch` prüfen; die Kompatibilitätsprüfung soll
Ausnahmen abfangen. Aufwand S, ca. 20 Zeilen.

### G11 – System-Predictions

`SystemPredictor.isAvailable` prüft `AppPredictionManager` auf `null`
(`PredictionMode.kt:37`). Auf dem AVD fehlt der Dienst; die Auswahl zeigte
nur „Lawnchair“ und „Off“, Standard ist Lawnchair. Keine Änderung nötig.

### G12 – Contextual Search und Assistant

`ContextualSearchInvoker` prüft `hasSystemFeature(FEATURE_CONTEXTUAL_SEARCH)`
und den Manager; ohne Treffer fällt die Home-Taste auf Assistant zurück
(`ContextualSearchInvoker.kt:69,167`). Der Assistant-Handler fällt ohne
konfigurierten Assistant auf die Spracheingabe-Einstellungen zurück
(`OpenAssistantHandler.kt:15–44`). Auf dem AVD ist beides nicht vorhanden;
die Gesten-/Tastenaktion endet ohne Crash. Keine Änderung nötig.

## Top 5 nach Nutzerimpact

1. **G4/G5 – Google als Standard für QSB und Web-Vorschläge.** Betrifft die
   häufigste Suche; nach dem Live-Info-Abruf kippt der Default auf Google,
   und die Suchleiste öffnet ohne Google-App google.com. Höchster Impact
   durch Alltagsnutzung und Datenschutz.
2. **G1 – Feed-Schalter ohne Feed.** „Show feed“ ist aktiv, der Nutzer
   erwartet eine Minus-One-Seite, bekommt aber nichts. Klarer Funktionsbruch.
3. **G8 – Play-Store-Downloads als Sackgasse.** Sichtbare Download-Buttons
   und Icon-Pack-Links führen ohne Play Store ins Leere bzw. auf eine
   Fehlerseite.
4. **G2/G3 – Google-Modi sichtbar, aber deaktiviert.** At a Glance und
   Hotseat zeigen Google-Einträge, die ohne GSA nie funktionieren; sie
   verwirren, sind aber immerhin deaktiviert.
5. **G7 – Leerer erster Startbildschirm.** Google-Ordner und Play-Store-Icons
   fehlen; die fehlenden Apps werden sauber übersprungen, die Startseite
   wirkt aber unvollständig.

Nicht in den Top 5, aber sicherheitsrelevant: **G10 (ASI)** ist auf dem
Testgerät versteckt, kann auf ROMs mit Lawnchair als Recents-Provider aber
einen Prozessabbruch auslösen.

## Vorgeschlagene Reihenfolge der Fixes

1. **G10 ASI-Guard (S).** Schnell, verhindert einen möglichen Crash, bevor
   an der Suchoberfläche gearbeitet wird.
2. **G4/G5 Suchdefaults (M).** Remote-Defaults validieren, Google nur bei
   installierter GSA zulassen, Standard auf App Search/DuckDuckGo; größter
   Nutzerimpact.
3. **G1 Feed-Gating (S).** Schalter und Provider-Zeile an eine echte Bridge
   binden; Feed bleibt für FOSS-Provider nutzbar.
4. **G8 Play-Store-Aktionen (M).** Play-only-Einträge ausblenden,
   FOSS-/F-Droid-Wege anbieten, Icon-Pack-Suche gaten.
5. **G2/G3 Google-Einträge ausblenden (S).** At a Glance und Hotseat ohne
   GSA aufräumen.
6. **G7 Standard-Workspace (M, optional).** Neutralen Ordner statt
   Google-Ordner; oder bewusst leer lassen.
7. **G9/G13 Aufräumarbeiten (S).** `font_certs.xml`, tote
   Calendar/Clock-Strings und die ungenutzte QSB-Permission entfernen.

## Anhang: vollständige Trefferzuordnung

Legende: `G1` Feed, `G2` At a Glance, `G3` Hotseat, `G4` QSB-Anbieter,
`G5` Web-Suche, `G6` Lens, `G7` Standard-Workspace, `G8` Play Store,
`I` irrelevant. Die Zeilenangaben sind 1-basiert; jede Zeile des Scans ist
genau einer Gruppe zugeordnet.

| Datei | Treffer (Zeilen) | Zuordnung / Begründung |
| --- | --- | --- |
| `work/lawnchair/AndroidManifest.xml` | 26 | `I`: ungenutzte QSB-Permission; keine Referenz im Code, ohne Pixel Launcher ohnehin nicht erteilt |
| `work/lawnchair/res/values/config.xml` | 38 | `G8`: generischer App-Markt-Intent (`market://search`) |
| `work/lawnchair/res/values/config.xml` | 20, 40, 45, 53, 55, 57 | `I`: 20/40 tote Google-Calendar/Clock-Komponenten (kein Code-Referenz); 45 nur Label/Icon-Wahl für Wallpaper-Picker (tatsächlicher Intent ist generisch); 53/55/57 Filterliste zum Ausblenden von Google-Apps |
| `work/lawnchair/res/xml/default_workspace_3x3.xml` | 71 | `G8`: Play-Store-Markt-URI |
| `work/lawnchair/res/xml/default_workspace_4x4.xml` | 84 | `G8`: Play-Store-Markt-URI |
| `work/lawnchair/res/xml/default_workspace_4x5.xml` | 82–83, 85–86, 88–89, 91–92, 94–95, 97–98, 100–101, 103–104, 106–107, 151 | `G7`: Google-Ordner mit GSA, Gmail, Maps, YouTube, Drive, YouTube Music, Videos, Duo, Photos; Zeile 151 Google Deskclock |
| `work/lawnchair/res/xml/default_workspace_4x5.xml` | 115–116, 118 | `G8`: Play Store / Markt-URI |
| `work/lawnchair/res/xml/default_workspace_5x5.xml` | 82–83, 85–86, 88–89, 91–92, 94–95, 97–98, 100–101, 103–104, 106–107 | `G7`: Google-Ordner (wie 4x5) |
| `work/lawnchair/res/xml/default_workspace_5x5.xml` | 115–116, 118 | `G8`: Play Store / Markt-URI |
| `work/lawnchair/res/xml/default_workspace_5x6.xml` | 82–83, 85–86, 88–89, 91–92, 94–95, 97–98, 100–101, 103–104, 106–107 | `G7`: Google-Ordner |
| `work/lawnchair/res/xml/default_workspace_5x6.xml` | 115–116, 118 | `G8`: Play Store / Markt-URI |
| `work/lawnchair/res/xml/default_workspace_5x7.xml` | 82–83, 85–86, 88–89, 91–92, 94–95, 97–98, 100–101, 103–104, 106–107 | `G7`: Google-Ordner |
| `work/lawnchair/res/xml/default_workspace_5x7.xml` | 115–116, 118 | `G8`: Play Store / Markt-URI |
| `work/lawnchair/res/xml/default_workspace_6x5.xml` | 56 | `G8`: Play-Store-Markt-URI |
| `work/lawnchair/res/xml/default_workspace_6x6.xml` | 82–83, 85–86, 88–89, 91–92, 94–95, 97–98, 100–101, 103–104, 106–107 | `G7`: Google-Ordner |
| `work/lawnchair/res/xml/default_workspace_6x6.xml` | 115–116, 118 | `G8`: Play Store / Markt-URI |
| `work/lawnchair/res/xml/default_workspace_splitdisplay_4x6.xml` | 4, 6, 11, 13, 18, 27, 38–39, 44–45, 50–51, 56–57, 69 | `G7`: Google-Apps und GSA-Wetter-Widget; Zeilen 56–57 zusätzlich `G2` (Google-Smartspace) |
| `work/lawnchair/res/xml/default_workspace_splitdisplay_4x6.xml` | 32–33 | `G8`: Play Store |
| `work/lawnchair/res/xml/grayscale_icon_map.xml` | 5, 8 | `I`: Theme-Icon-Zuordnung für Google Calendar/Clock; ohne diese Apps wirkungslos |
| `work/lawnchair/src/app/lawnchair/FeedBridge.kt` | 43, 76, 167–168 | `G1`: Pixel-Bridge, GSA-Fallback, Whitelist-Einträge |
| `work/lawnchair/src/app/lawnchair/hotseat/HotseatMode.kt` | 47 | `G3`: GSA-Verfügbarkeitsprüfung |
| `work/lawnchair/src/app/lawnchair/nexuslauncher/OverlayCallbackImpl.kt` | 16–20 | `G1`: Importe des vendorten Launcher-Client |
| `work/lawnchair/src/app/lawnchair/nexuslauncher/SmartSpaceHostView.kt` | 108 | `G2`: GSA-Smartspace-Settings-Intent |
| `work/lawnchair/src/app/lawnchair/nexuslauncher/SmartspaceQsb.kt` | 43, 57, 59 | `G2`: GSA-Widget-Optionen, Paket und Provider-Klasse |
| `work/lawnchair/src/app/lawnchair/overview/LawnchairOverviewActionsView.kt` | 86 | `G6`: Lens-Verfügbarkeit |
| `work/lawnchair/src/app/lawnchair/predictions/LawnchairPredictionEngine.kt` | 195 | `I`: Kommentar mit Issue-Tracker-Link, kein Laufzeitcode |
| `work/lawnchair/src/app/lawnchair/qsb/LawnQsbLayout.kt` | 224 | `G6`: Lens-Paket |
| `work/lawnchair/src/app/lawnchair/qsb/providers/Firefox.kt` | 16 | `G8`: Play-Store-Link zum Installieren des FOSS-Browsers |
| `work/lawnchair/src/app/lawnchair/qsb/providers/FirefoxBeta.kt` | 16 | `G8`: Play-Store-Link |
| `work/lawnchair/src/app/lawnchair/qsb/providers/FirefoxNightly.kt` | 16 | `G8`: Play-Store-Link |
| `work/lawnchair/src/app/lawnchair/qsb/providers/Google.kt` | 27, 30 | `G4`: GSA-Paket und Google-Website |
| `work/lawnchair/src/app/lawnchair/qsb/providers/GoogleGo.kt` | 12, 15 | `G4`: Google-Go-Paket und Website |
| `work/lawnchair/src/app/lawnchair/qsb/providers/PixelSearch.kt` | 14 | `G8`: Play-Store-Link |
| `work/lawnchair/src/app/lawnchair/qsb/providers/QsbSearchProvider.kt` | 99, 107 | `G8`: Markt-Intent und Play-Store-Fallback |
| `work/lawnchair/src/app/lawnchair/qsb/providers/Sesame.kt` | 13 | `G8`: Play-Store-Link |
| `work/lawnchair/src/app/lawnchair/qsb/providers/Youtube.kt` | 13 | `G4`: YouTube-Paket |
| `work/lawnchair/src/app/lawnchair/search/algorithms/engine/provider/web/BuiltInWebSearchProviders.kt` | 39, 86 | `G5`: Google-Suggest-Endpunkt und Such-URL |
| `work/lawnchair/src/app/lawnchair/smartspace/model/SmartspaceMode.kt` | 50, 59 | `G2`: Verfügbarkeit der Google-Modi |
| `work/lawnchair/src/app/lawnchair/smartspace/provider/SmartspaceWidgetReader.kt` | 151, 162–164 | `G2`: Google-Wetter-URL, GSA-Paket, Widget- und Weather-Klasse |
| `work/lawnchair/src/app/lawnchair/ui/popup/LawnchairShortcut.kt` | 130, 352, 355 | `G8`: Play Store als eine von mehreren Store-Quellen; generisch, kein Google-only-Zwang |
| `work/lawnchair/src/app/lawnchair/ui/preferences/components/FeedPreference.kt` | 62 | `G1`: GSA als Fallback-Anzeige |
| `work/lawnchair/src/app/lawnchair/ui/preferences/destinations/QuickstepPreferences.kt` | 41 | `G6`: Lens-Verfügbarkeit |
| `work/lawnchair/src/app/lawnchair/ui/preferences/destinations/icons/IconPackPreferences.kt` | 198, 207 | `G8`: Markt- und Play-Store-Link für Icon-Packs |
| `work/lawnchair/src/app/lawnchair/ui/theme/ExtendedFontVariation.kt` | 9 | `I`: reiner Doku-Link zu fonts.google.com |
| `work/lawnchair/src/app/lawnchair/util/AppsList.kt` | 60 | `I`: Kommentar mit Issue-Tracker-Link |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/BaseClientService.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/IScrollCallback.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/ISerializableScrollCallback.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/LauncherClient.java` | 1, 134, 425 | `G1`: Paketname, GSA-Scheme, GSA-Fallback |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/LauncherClientBridge.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/LauncherClientCallbacks.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/LauncherClientService.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/lawnchair/src/com/google/android/libraries/launcherclient/StaticInteger.java` | 1 | `G1`: vendorter Launcher-Client, Paketname |
| `work/quickstep/res/values/strings.xml` | 299 | `I`: Datenschutz-/ToS-Links im Taskbar-Edu-Text; externe Browser-Links, kein Dienst |
| `work/quickstep/src/com/android/launcher3/model/WellbeingModel.java` | 286 | `I`: Kommentar mit Issue-Tracker-Link |
| `work/quickstep/src/com/android/launcher3/taskbar/TaskbarEduTooltipController.kt` | 72, 74 | `I`: externe Google-Policy-URLs, nur bei Nutzerklick geöffnet |
| `work/quickstep/src/com/android/launcher3/taskbar/growth/proto/nudge/button.proto` | 18, 22 | `I`: Protobuf-Namensraum, kein Google-Dienst |
| `work/quickstep/src/com/android/launcher3/taskbar/growth/proto/nudge/image.proto` | 18, 20 | `I`: Protobuf-Namensraum, kein Google-Dienst |
| `work/quickstep/src/com/android/launcher3/taskbar/growth/proto/nudge/payload.proto` | 18, 20 | `I`: Protobuf-Namensraum, kein Google-Dienst |
| `work/quickstep/src/com/android/quickstep/util/ImageActionUtils.java` | 335 | `G6`: Lens-Paket für Bildaktion |
| `work/res/values/font_certs.xml` | 3–5, 7, 12 | `I`: tote GMS-Font-Zertifikate; keine Code-Referenz, durch Fontsource ersetzt |
| `work/res/xml/default_workspace_3x3.xml` | 68 | `G8`: Play-Store-Markt-URI |
| `work/res/xml/default_workspace_4x4.xml` | 84 | `G8`: Play-Store-Markt-URI |
| `work/res/xml/default_workspace_5x5.xml` | 95 | `G8`: Play-Store-Markt-URI |
| `work/res/xml/default_workspace_5x8.xml` | 53 | `G8`: Play-Store-Markt-URI |
| `work/res/xml/default_workspace_6x5.xml` | 53 | `G8`: Play-Store-Markt-URI |
| `work/res/xml/default_workspace_7x3.xml` | 27–28, 35–36, 51, 62 | `G7`: Google Dialer, Messages, Chrome, Camera |
| `work/res/xml/default_workspace_7x3.xml` | 43–44 | `G8`: Play Store |
| `work/res/xml/default_workspace_8x3.xml` | 27–28, 35–36, 51, 62 | `G7`: Google Dialer, Messages, Chrome, Camera |
| `work/res/xml/default_workspace_8x3.xml` | 43–44 | `G8`: Play Store |
| `work/src/com/android/launcher3/model/LoaderTask.java` | 624 | `I`: Kommentar mit Issue-Tracker-Link |

Damit sind 230/230 Treffer zugeordnet. Die zusätzlichen Flowerpot-Treffer
(41 + 43) sind oben als Daten/Tooling begründet und nicht Teil der 230.

## Grenzen des Audits

- Runtime geprüft wurde das Phone-Profil des AVD `upbox-nogms`; das
  Split-Display-/Tablet-Layout und echte Multi-User-/Work-Profile wurden nicht
  erneut durchgespielt.
- Einige Zustände (Google-Modus per Backup wiederhergestellt, Recents-Provider
  Lawnchair, Play Store vorhanden) wurden nur aus dem Code abgeleitet, weil
  sie auf dem AOSP-AVD nicht herstellbar sind. Das ist an den jeweiligen
  Stellen als „Code“ bzw. „latent“ gekennzeichnet.
- Die Screenshots sind Belege, aber nicht Teil des Commits; sie liegen unter
  `out/screens/audit-*.png`.
- Dieses Dokument ändert keinen Code und keinen Patch. Die Aufwände und
  Patchzeilen sind Schätzungen für die späteren Fixes.
