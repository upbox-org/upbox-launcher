# Wobblechair icon: template for the pixel editor

Recommended editors (both open source): **Pixelorama** (MIT, also available as a Flatpak) or **LibreSprite** (GPL).

## Contents

| File | Purpose |
| --- | --- |
| `art/icon/guide-54.png` | Guide layer, 54 × 54 px, only for drawing, never export |
| `art/icon/guide-54-preview-10x.png` | the same guide layer enlarged 10×, only for viewing |
| `art/icon/wobblechair.gpl` | palette with 10 colours (outline, wood in 4 shades, accent, coaster, shadow) |
| `scripts/icon/png2vd.py` | turns the PNGs into Android VectorDrawables (adaptive icon + monochrome layer) |
| `scripts/icon/preview.py` | shows the icon under round, squircle and square masks plus themed version |
| `scripts/icon/make_guide.py` | regenerates guide layer and palette (only needed for changes) |
| `scripts/icon/regenerate.sh` | regenerates the committed overlay resources from `art/icon/foreground.png` |

## Grid

- Canvas 54 × 54 px = 108 × 108 dp of the adaptive icon, 1 px = 2 dp.
- **Red:** never shown (outside the visible 72 dp area).
- **Yellow:** visible only with some masks, do not draw anything important here.
- **Green ring:** edge of the 66 dp safe zone (33 px diameter). The motif belongs completely inside the white circle.
- Do not draw the background; it is added as a solid colour layer (`--bg`).

## Workflow

1. Open `art/icon/guide-54.png` in the editor and load the `art/icon/wobblechair.gpl` palette.
2. Create two new layers: `foreground` (colour) and `mono` (one colour, only the shapes that should remain recognisable monochrome).
3. Use only a 1 px pencil, no antialiasing, no semi-transparent pixels.
4. Export the layers individually as PNGs (hide the other layers and the guide first): `foreground.png`, `mono.png`, each 54 × 54.
5. Check and convert:

```bash
python3 scripts/icon/preview.py art/icon/foreground.png --mono art/icon/mono.png
python3 scripts/icon/png2vd.py art/icon/foreground.png --mono art/icon/mono.png --bg "#1E1B2E" --out res
```

`png2vd.py` reports `WARN` if pixels are semi-transparent or outside the safe zone, and ends with `PASS` or `PASS with warnings`.

In this repository only `art/icon/foreground.png` is kept as source art, and the monochrome layer uses the same silhouette. Regenerate the committed resources with:

```bash
./scripts/icon/regenerate.sh
```

`regenerate.sh` writes `upbox_ic_launcher`, `upbox_ic_launcher_foreground`, `upbox_ic_launcher_monochrome` and `upbox_ic_launcher_background` into `overlay/upbox/res` and fails on `WARN` lines about semi-transparency or the safe zone.

## Why VectorDrawable instead of PNG

A 54 px grid cannot be scaled integrally at every Android density (hdpi would be a factor of 4.5, which makes pixels blurry). As a VectorDrawable every pixel is an exact rectangle and stays sharp at every density.
