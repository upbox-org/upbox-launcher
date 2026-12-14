# Pixelarticons (free set)

This directory documents the icon set used by the work-profile badge icon
picker. The drawables are generated into `upbox/res/drawable/pixelart_*.xml`;
the generated Kotlin catalogs are
`upbox/src/app/upbox/badge/model/PixelArtIconNames.kt` and
`upbox/src/app/upbox/badge/PixelArtResources.kt`.

## Source and version

| Field | Value |
| --- | --- |
| Project | Pixelarticons by Gerrit Halfmann |
| Repository | <https://github.com/halfmage/pixelarticons> |
| Package | npm `pixelarticons` |
| Version | **2.4.2** (latest release at import time, 2026-12-14) |
| Archive | <https://registry.npmjs.org/pixelarticons/-/pixelarticons-2.4.2.tgz> |
| SHA-256 | `1c12c5d08b837bf5684d1f0398a19eb8d8793549dcd4884c1267d6f2464cb500` |
| License | MIT |
| Icons imported | **1036** free icons (the complete free set stated by the upstream README) |
| Pro icons | none; the paid Pro set is not part of the npm package and is not used |

The npm archive contains only the free set. `scripts/import-pixelarticons.sh`
verifies the archive checksum, the MIT license, the upstream README statement
of 1036 free icons, and that the `svg/` directory contains exactly 1036 files
before it writes anything. The conversion keeps the 24x24 viewport, uses only
`<path>` data (with `fillAlpha` for the two 0.1-opacity paths), and emits
`pixelart_<name>.xml` with `-` replaced by `_`.

Run `./scripts/import-pixelarticons.sh` to regenerate the drawables. Normal
builds use the committed files and need no network. `--check` verifies that the
committed output still matches the pinned archive.

## License

MIT License

Copyright (c) 2019 Gerrit Halfmann

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
