#!/usr/bin/env python3
"""Show how the icon looks under common launcher masks, plus the themed version.

Usage: python3 preview.py foreground.png [--mono mono.png] [--bg "#1E1B2E"]
Writes preview.png (open it, nothing is installed).
"""
import argparse

from PIL import Image, ImageDraw

G, S = 54, 4          # 54 px art, 4x scale -> 216 px per tile
V0, V1 = 9 * S, 45 * S  # visible 72 dp viewport inside the 108 dp canvas


def hexrgb(h):
    h = h.lstrip("#")
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def tile(fg, bg, shape):
    canvas = Image.new("RGBA", (G * S, G * S), bg)
    canvas.alpha_composite(fg.resize((G * S, G * S), Image.NEAREST))
    canvas = canvas.crop((V0, V0, V1, V1))
    w = V1 - V0
    mask = Image.new("L", (w, w), 0)
    d = ImageDraw.Draw(mask)
    if shape == "circle":
        d.ellipse((0, 0, w - 1, w - 1), fill=255)
    elif shape == "squircle":
        d.rounded_rectangle((0, 0, w - 1, w - 1), radius=w // 3, fill=255)
    else:
        d.rounded_rectangle((0, 0, w - 1, w - 1), radius=w // 8, fill=255)
    out = Image.new("RGBA", (w, w), (0, 0, 0, 0))
    out.paste(canvas, (0, 0), mask)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("foreground")
    ap.add_argument("--mono")
    ap.add_argument("--bg", default="#1E1B2E")
    a = ap.parse_args()
    fg = Image.open(a.foreground).convert("RGBA")
    mono_src = Image.open(a.mono).convert("RGBA") if a.mono else fg
    mono = Image.new("RGBA", mono_src.size, (0, 0, 0, 0))
    mono.paste((40, 58, 85, 255), (0, 0), mono_src.split()[3])

    tiles = [tile(fg, hexrgb(a.bg), s) for s in ("circle", "squircle", "square")]
    tiles.append(tile(mono, (220, 227, 240, 255), "circle"))
    w = tiles[0].width
    sheet = Image.new("RGBA", (4 * (w + 16) + 16, w + 32 + 64), (245, 245, 245, 255))
    for i, t in enumerate(tiles):
        sheet.alpha_composite(t, (16 + i * (w + 16), 16))
        small = t.resize((48, 48), Image.LANCZOS)  # roughly real home-screen size
        sheet.alpha_composite(small, (16 + i * (w + 16) + (w - 48) // 2, w + 28))
    sheet.save("preview.png")
    print("wrote preview.png (circle, squircle, rounded square, themed; small row ~ real size)")


if __name__ == "__main__":
    main()
