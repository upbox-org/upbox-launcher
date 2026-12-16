#!/usr/bin/env python3
"""Convert a 54x54 pixel-art PNG into Android adaptive-icon VectorDrawables.

One pixel = 2 viewport units in the 108x108 adaptive-icon viewport, so the
icon stays pixel-sharp at every screen density (no PNG scaling).

Usage:
  python3 png2vd.py foreground.png [--mono mono.png] [--bg "#1E1B2E"] [--out res]
                   [--name upbox_ic_launcher]

Writes (with the default name ic_launcher):
  res/drawable/ic_launcher_foreground.xml
  res/drawable/ic_launcher_monochrome.xml
  res/values/ic_launcher_background.xml
  res/mipmap-anydpi-v26/ic_launcher.xml
  res/mipmap-anydpi-v26/ic_launcher_round.xml
"""
import argparse
import math
import os
import shutil
import subprocess
import sys

try:
    from PIL import Image
except ImportError:  # ImageMagick fallback keeps the script usable without Pillow
    Image = None

GRID = 54
UNIT = 108 // GRID  # 2 viewport units per pixel
SAFE_RADIUS = 33 / 2  # 66 dp safe zone = 33 px diameter


class _MagickPixels:
    def __init__(self, data, size):
        self.data = data
        self.size = size

    def __getitem__(self, xy):
        x, y = xy
        offset = (y * self.size[0] + x) * 4
        return tuple(self.data[offset:offset + 4])


class _MagickImage:
    """Minimal ImageMagick reader exposing the PIL subset used by this script."""

    def __init__(self, path):
        magick = shutil.which("magick")
        convert = shutil.which("convert")
        identify = shutil.which("identify")
        if magick:
            tool = magick
            identify_cmd = [magick, "identify"]
        elif convert and identify:
            tool = convert
            identify_cmd = [identify]
        else:
            sys.exit("FAIL: Pillow is not installed and ImageMagick (magick or convert) was not found")
        dimensions = subprocess.check_output(
            [*identify_cmd, "-format", "%w %h", path], text=True
        ).split()
        self.size = (int(dimensions[0]), int(dimensions[1]))
        if self.size != (GRID, GRID):
            sys.exit(f"FAIL: {path} is {self.size[0]}x{self.size[1]}, expected {GRID}x{GRID}")
        data = subprocess.check_output([tool, path, "-depth", "8", "rgba:-"])
        if len(data) != GRID * GRID * 4:
            sys.exit(f"FAIL: {path} could not be decoded as 8-bit RGBA")
        self.data = data

    def load(self):
        return _MagickPixels(self.data, self.size)


def load(path):
    if Image is not None:
        img = Image.open(path).convert("RGBA")
        if img.size != (GRID, GRID):
            sys.exit(f"FAIL: {path} is {img.size[0]}x{img.size[1]}, expected {GRID}x{GRID}")
        return img
    return _MagickImage(path)


def check(img, name):
    px = img.load()
    partial, outside = 0, 0
    for y in range(GRID):
        for x in range(GRID):
            a = px[x, y][3]
            if 0 < a < 255:
                partial += 1
            if a and math.hypot(x + 0.5 - GRID / 2, y + 0.5 - GRID / 2) > SAFE_RADIUS:
                outside += 1
    if partial:
        print(f"WARN: {name}: {partial} semi-transparent pixels (antialiasing?) - pixel art should be 0 or 255 alpha")
    if outside:
        print(f"WARN: {name}: {outside} pixels outside the 66 dp safe circle - round masks may cut them")
    return partial == 0


def runs(img, colour_of):
    """Group horizontal runs of equal colour into path data per colour."""
    px = img.load()
    paths = {}
    for y in range(GRID):
        x = 0
        while x < GRID:
            c = colour_of(px[x, y])
            if c is None:
                x += 1
                continue
            start = x
            while x < GRID and colour_of(px[x, y]) == c:
                x += 1
            w = (x - start) * UNIT
            paths.setdefault(c, []).append(f"M{start * UNIT},{y * UNIT}h{w}v{UNIT}h-{w}z")
    return paths


def vector(paths):
    body = "\n".join(
        f'    <path android:fillColor="{c}" android:pathData="{"".join(d)}"/>'
        for c, d in paths.items()
    )
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    android:width="108dp" android:height="108dp"\n'
        '    android:viewportWidth="108" android:viewportHeight="108">\n'
        f"{body}\n</vector>\n"
    )


def colour(p):
    r, g, b, a = p
    if a == 0:
        return None
    return f"#{r:02X}{g:02X}{b:02X}" if a == 255 else f"#{a:02X}{r:02X}{g:02X}{b:02X}"


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)
    print(f"wrote {path}")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("foreground")
    ap.add_argument("--mono", help="separate monochrome PNG (recommended)")
    ap.add_argument("--bg", default="#1E1B2E")
    ap.add_argument("--out", default="res")
    ap.add_argument("--name", default="ic_launcher", help="resource base name (default ic_launcher)")
    a = ap.parse_args()
    name = a.name

    fg = load(a.foreground)
    ok = check(fg, "foreground")
    write(f"{a.out}/drawable/{name}_foreground.xml", vector(runs(fg, colour)))

    if a.mono:
        mono = load(a.mono)
        ok &= check(mono, "monochrome")
    else:
        mono = fg
        print("WARN: no --mono given, using the full foreground silhouette (inner details get lost)")
    write(
        f"{a.out}/drawable/{name}_monochrome.xml",
        vector(runs(mono, lambda p: "#FFFFFFFF" if p[3] else None)),
    )

    write(
        f"{a.out}/values/{name}_background.xml",
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
        f'    <color name="{name}_background">{a.bg}</color>\n</resources>\n',
    )
    adaptive = (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <background android:drawable="@color/{name}_background"/>\n'
        f'    <foreground android:drawable="@drawable/{name}_foreground"/>\n'
        f'    <monochrome android:drawable="@drawable/{name}_monochrome"/>\n'
        "</adaptive-icon>\n"
    )
    write(f"{a.out}/mipmap-anydpi-v26/{name}.xml", adaptive)
    write(f"{a.out}/mipmap-anydpi-v26/{name}_round.xml", adaptive)
    print("PASS" if ok else "PASS with warnings")


if __name__ == "__main__":
    main()
