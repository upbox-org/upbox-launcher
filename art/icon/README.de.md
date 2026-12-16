# Wobblechair-Icon: Vorlage für den Pixel-Editor

Empfohlene Editoren (beide Open Source): **Pixelorama** (MIT, auch als Flatpak) oder **LibreSprite** (GPL).

## Inhalt

| Datei | Zweck |
|---|---|
| `guide-54.png` | Hilfsebene, 54 × 54 px, nur zum Zeichnen, nie exportieren |
| `guide-54-preview-10x.png` | dieselbe Hilfsebene 10-fach vergrößert, nur zum Anschauen |
| `wobblechair.gpl` | Palette mit 10 Farben (Umriss, Holz in 4 Tönen, Akzent, Untersetzer, Schatten) |
| `png2vd.py` | macht aus den PNGs Android-VectorDrawables (adaptives Icon + einfarbige Ebene) |
| `preview.py` | zeigt das Icon unter runder, Squircle- und eckiger Maske plus Themed-Version |
| `make_guide.py` | erzeugt Hilfsebene und Palette neu (nur nötig bei Änderungen) |

## Raster

- Leinwand 54 × 54 px = 108 × 108 dp des adaptiven Icons, 1 px = 2 dp.
- **Rot:** wird nie angezeigt (außerhalb des sichtbaren 72-dp-Bereichs).
- **Gelb:** nur bei manchen Masken sichtbar, hier nichts Wichtiges zeichnen.
- **Grüner Ring:** Rand der 66-dp-Sicherheitszone (33 px Durchmesser). Das Motiv gehört komplett in den weißen Kreis.
- Hintergrund nicht zeichnen, er kommt als einfarbige Ebene (`--bg`) dazu.

## Ablauf

1. `guide-54.png` im Editor öffnen, Palette `wobblechair.gpl` laden.
2. Zwei neue Ebenen anlegen: `foreground` (farbig) und `mono` (eine Farbe, nur die Formen, die einfarbig erkennbar bleiben sollen).
3. Nur Bleistift mit 1 px, keine Kantenglättung, keine halbtransparenten Pixel.
4. Ebenen einzeln als PNG exportieren (andere Ebenen und Guide vorher ausblenden): `foreground.png`, `mono.png`, jeweils 54 × 54.
5. Prüfen und umwandeln:

```bash
python3 preview.py foreground.png --mono mono.png
python3 png2vd.py foreground.png --mono mono.png --bg "#1E1B2E" --out res
```

`png2vd.py` meldet `WARN`, wenn Pixel halbtransparent sind oder außerhalb der Sicherheitszone liegen, und endet mit `PASS` oder `PASS with warnings`.

## Warum VectorDrawable statt PNG

Ein 54-px-Raster lässt sich nicht auf alle Android-Dichten ganzzahlig skalieren (hdpi wäre Faktor 4,5, dadurch werden Pixel unscharf). Als VectorDrawable ist jeder Pixel ein exaktes Rechteck und bleibt auf jeder Dichte scharf.
