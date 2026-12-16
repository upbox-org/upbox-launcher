#!/usr/bin/env python3
"""Build the 54x54 guide layer and a palette for Aseprite / LibreSprite."""
import math

from PIL import Image

G = 54
img = Image.new("RGBA", (G, G), (0, 0, 0, 0))
px = img.load()
for y in range(G):
    for x in range(G):
        d = math.hypot(x + 0.5 - G / 2, y + 0.5 - G / 2)
        if not (9 <= x < 45 and 9 <= y < 45):
            px[x, y] = (230, 60, 60, 110)    # never visible (outside 72 dp viewport)
        elif d > 16.5:
            px[x, y] = (240, 190, 40, 90)    # visible on some masks only
        elif d > 15.5:
            px[x, y] = (60, 200, 90, 160)    # edge of the 66 dp safe circle
img.save("guide-54.png")
img.resize((540, 540), Image.NEAREST).save("guide-54-preview-10x.png")

palette = [
    ("Background", "1E1B2E"),
    ("Floor shadow", "0E0C17"),
    ("Outline", "14111F"),
    ("Wood dark", "8A4B2A"),
    ("Wood mid", "C9773B"),
    ("Wood light", "F2A541"),
    ("Wood highlight", "FFD38A"),
    ("Accent dark", "2E8C86"),
    ("Accent light", "4FD1C5"),
    ("Coaster", "E8E2D0"),
]
with open("wobblechair.gpl", "w", encoding="utf-8") as f:
    f.write("GIMP Palette\nName: Wobblechair\nColumns: 5\n#\n")
    for name, h in palette:
        r, g, b = (int(h[i:i + 2], 16) for i in (0, 2, 4))
        f.write(f"{r:3d} {g:3d} {b:3d}\t{name}\n")
print("ok")
