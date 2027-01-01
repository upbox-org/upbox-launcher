#!/usr/bin/env python3
"""Pixel, bounds and order checks for the Recents screen, used by emu-recents-smoke.sh.

Commands:
  raw2png RAW PNG               convert `screencap` raw output into a PNG
  solid PNG RRGGBB WxH          write a solid colour PNG
  edges PNG RRGGBB              first and last 5 rows and columns show this colour
  edges-free PNG RRGGBB         no pixel of those rows and columns shows this colour
  absent PNG RRGGBB             no pixel of the whole image shows this colour
  same PNG X,Y X,Y              both points show the same colour
  overlap UI_XML WINDOWS STATE  the Recents bars stay on screen, clear of the cards,
                                the action buttons and each other; STATE lists the bars that have to
                                be visible: any of search,info,strip or none
  blobs PNG WINDOWS BG COUNT CARD...
                                the same for rotated content, where uiautomator reports
                                launcher coordinates: on the solid background BG there
                                are COUNT bars, each one separate from every card (blobs
                                with a CARD colour) and no search window
  order UI_XML VIEW CHIP CENTRE QUERY APP...
                                in a dump of all windows Recents draws its apps as VIEW
                                (cards, stack or grid) and in no other way, the sort chip
                                names CHIP, the icon strip lists the APPs in this order
                                from its right end to the left, the cards show all apps that
                                contain QUERY (- for no search) in this order, lists from
                                their start, with "Oldest first" up to their end, one card
                                stands exactly in the middle of the row and its icon is
                                marked, which is the app CENTRE (- for any app, covered
                                while the keyboard hides the icon strip)
  find UI_XML ATTRIBUTE REGEX   print the middle of the first node with this attribute
  find-last UI_XML ATTRIBUTE REGEX
                                the same for the last one, which is the icon of an app

Every command prints one summary line and exits with status 1 on a finding.
"""
import re
import struct
import sys
import xml.etree.ElementTree as ET
import zlib

EDGE = 5
TOLERANCE = 24
CENTRE_TOLERANCE = 8
CHIP_TEXT = "Change sort order. Current order: "
# The one order whose lists open at their end, where the newest app is.
OLDEST_FIRST = "Oldest first"


def png_write(path, width, height, rows):
    def chunk(kind, data):
        body = kind + data
        return struct.pack(">I", len(data)) + body + struct.pack(">I", zlib.crc32(body))

    raw = b"".join(b"\0" + row for row in rows)
    with open(path, "wb") as out:
        out.write(b"\x89PNG\r\n\x1a\n")
        out.write(chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0)))
        out.write(chunk(b"IDAT", zlib.compress(raw, 1)))
        out.write(chunk(b"IEND", b""))


def png_read(path):
    with open(path, "rb") as source:
        data = source.read()
    if data[:8] != b"\x89PNG\r\n\x1a\n":
        raise SystemExit("%s is not a PNG file" % path)
    pos, idat, header = 8, [], None
    while pos + 8 <= len(data):
        length = struct.unpack(">I", data[pos:pos + 4])[0]
        kind, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b"IHDR":
            header = struct.unpack(">IIBBBBB", body)
        elif kind == b"IDAT":
            idat.append(body)
    if header is None or header[2] != 8 or header[3] not in (2, 6) or header[6]:
        raise SystemExit("%s has an unsupported PNG format" % path)
    width, height = header[0], header[1]
    bpp = 3 if header[3] == 2 else 4
    stride = width * bpp
    raw = zlib.decompress(b"".join(idat))
    rows, prev = [], bytearray(stride)
    for y in range(height):
        start = y * (stride + 1)
        kind, row = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        if kind:
            for i in range(stride):
                left = row[i - bpp] if i >= bpp else 0
                up = prev[i]
                corner = prev[i - bpp] if i >= bpp else 0
                if kind == 1:
                    guess = left
                elif kind == 2:
                    guess = up
                elif kind == 3:
                    guess = (left + up) >> 1
                else:
                    base = left + up - corner
                    pa, pb, pc = abs(base - left), abs(base - up), abs(base - corner)
                    guess = left if pa <= pb and pa <= pc else up if pb <= pc else corner
                row[i] = (row[i] + guess) & 255
        rows.append(row)
        prev = row
    return width, height, bpp, rows


def colour(text):
    value = text.lstrip("#")
    return tuple(int(value[i:i + 2], 16) for i in (0, 2, 4))


def near(row, x, bpp, want):
    base = x * bpp
    return all(abs(row[base + i] - want[i]) <= TOLERANCE for i in range(3))


def edge_bands(width, height):
    """The four border bands as name, x range and y range."""
    return (
        ("top", range(width), range(EDGE)),
        ("bottom", range(width), range(height - EDGE, height)),
        ("left", range(EDGE), range(height)),
        ("right", range(width - EDGE, width), range(height)),
    )


def cmd_raw2png(raw_path, png_path):
    with open(raw_path, "rb") as source:
        data = source.read()
    width, height, pixel_format = struct.unpack("<III", data[:12])
    size = width * height * 4
    if pixel_format != 1 or len(data) - size not in (12, 16):
        raise SystemExit("unexpected screencap data (%dx%d format %d, %d bytes)"
                         % (width, height, pixel_format, len(data)))
    body, stride = data[len(data) - size:], width * 4
    png_write(png_path, width, height,
              [body[y * stride:(y + 1) * stride] for y in range(height)])
    return True, "%dx%d" % (width, height)


def cmd_solid(path, text, size):
    width, height = (int(v) for v in size.split("x"))
    png_write(path, width, height, [bytes(colour(text) + (255,)) * width] * height)
    return True, "%s #%s" % (size, text)


def cmd_edges(path, text, forbidden=False):
    width, height, bpp, rows = png_read(path)
    want, ok, parts = colour(text), True, []
    for name, xs, ys in edge_bands(width, height):
        hits = sum(near(rows[y], x, bpp, want) for y in ys for x in xs)
        total = len(xs) * len(ys)
        good = hits == 0 if forbidden else hits == total
        ok = ok and good
        parts.append("%s %d/%d" % (name, hits, total))
    return ok, "%dx%d #%s pixels: %s" % (width, height, text, ", ".join(parts))


def cmd_absent(path, text):
    width, height, bpp, rows = png_read(path)
    want = colour(text)
    hits = sum(near(row, x, bpp, want) for row in rows for x in range(0, width, 2))
    return hits == 0, "%dx%d #%s pixels: %d" % (width, height, text, hits)


def cmd_same(path, *points):
    _, _, bpp, rows = png_read(path)
    places = [tuple(int(v) for v in point.split(",")) for point in points]
    seen = [tuple(rows[y][x * bpp:x * bpp + 3]) for x, y in places]
    return near(rows[places[0][1]], places[0][0], bpp, seen[1]), ", ".join(
        "%s #%02x%02x%02x" % ((point,) + pixel) for point, pixel in zip(points, seen))


def overlaps(a, b):
    return min(a[2], b[2]) > max(a[0], b[0]) and min(a[3], b[3]) > max(a[1], b[1])


def node_box(node):
    """Bounds of a UI node, or None without them."""
    match = re.fullmatch(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", node.get("bounds") or "")
    return tuple(int(v) for v in match.groups()) if match else None


def search_window(dump):
    """Frame of the visible search window in display coordinates, or None."""
    for block in re.split(r"\n(?=  Window #\d+ )", dump):
        if "UpboxRecentsSearch" not in block.split("\n", 1)[0]:
            continue
        frame = re.search(r"\bframe=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", block)
        shown = re.search(r"\bisVisible=true", block) and "mViewVisibility=0x0" in block
        if frame and shown:
            return tuple(int(v) for v in frame.groups())
    return None


def cmd_overlap(xml_path, dump_path, state):
    root = ET.parse(xml_path).getroot()
    with open(dump_path, encoding="utf-8", errors="replace") as source:
        dump = source.read()
    expected = {name for name in state.split(",") if name != "none"}
    bars, cards, actions, screen = {}, [], [], [0, 0, 0, 0]
    for node in root.iter("node"):
        box = node_box(node)
        if not box:
            continue
        screen = [min(screen[0], box[0]), min(screen[1], box[1]),
                  max(screen[2], box[2]), max(screen[3], box[3])]
        name = (node.get("resource-id") or "").rsplit("/", 1)[-1]
        kind = node.get("class") or ""
        if box[0] >= box[2] or box[1] >= box[3]:
            continue
        if kind.endswith("RecyclerView"):
            bars["strip"] = box
        elif re.search(r"\d [GM]B .*\u00b7 ", node.get("content-desc") or ""):
            bars["info"] = box
        elif name.startswith("action_") and kind.endswith("Button"):
            actions.append((name, box))
        elif name in ("task_view_single", "snapshot", "icon", "app_chip"):
            cards.append((name, box))
    window = search_window(dump)
    if window:
        bars["search"] = window
    findings = []
    if not cards:
        findings.append("no task card found")
    if set(bars) != expected:
        findings.append("visible bars %s, expected %s"
                        % (sorted(bars) or "none", sorted(expected) or "none"))
    items = sorted(bars.items()) + actions
    for index, (name, box) in enumerate(items):
        if box[0] < screen[0] or box[1] < screen[1] or box[2] > screen[2] or box[3] > screen[3]:
            findings.append("%s %s leaves the screen %s" % (name, box, tuple(screen)))
        for other, other_box in cards + items[index + 1:]:
            if overlaps(box, other_box):
                findings.append("%s %s covers %s %s" % (name, box, other, other_box))
    summary = "bars %s, cards %s" % (dict(items), cards)
    return not findings, "; ".join(findings + [summary])


def blob_boxes(path, background, card_colours, step=4):
    """Boxes of connected foreign areas on the background as (is_card, box)."""
    width, height, bpp, rows = png_read(path)
    columns, lines = width // step, height // step
    grid = [[not near(rows[y * step], x * step, bpp, background) for x in range(columns)]
            for y in range(lines)]
    boxes = []
    for y in range(lines):
        for x in range(columns):
            if not grid[y][x]:
                continue
            grid[y][x] = False
            stack, box, size, card = [(x, y)], [x, y, x, y], 0, 0
            while stack:
                cx, cy = stack.pop()
                size += 1
                card += any(near(rows[cy * step], cx * step, bpp, c) for c in card_colours)
                box = [min(box[0], cx), min(box[1], cy), max(box[2], cx), max(box[3], cy)]
                for nx, ny in ((cx - 1, cy), (cx + 1, cy), (cx, cy - 1), (cx, cy + 1)):
                    if 0 <= nx < columns and 0 <= ny < lines and grid[ny][nx]:
                        grid[ny][nx] = False
                        stack.append((nx, ny))
            if size >= 60:
                scaled = (box[0] * step, box[1] * step, (box[2] + 1) * step, (box[3] + 1) * step)
                boxes.append((card * 3 > size, scaled))
    return width, height, boxes


def cmd_blobs(path, dump_path, background, count, *card_colours):
    width, height, boxes = blob_boxes(path, colour(background), [colour(c) for c in card_colours])
    with open(dump_path, encoding="utf-8", errors="replace") as source:
        window = search_window(source.read())
    cards = [box for card, box in boxes if card]
    bars = [box for card, box in boxes if not card]
    findings = []
    if window:
        findings.append("search window visible at %s" % (window,))
        findings += ["search window covers %s" % (box,)
                     for box in cards + bars if overlaps(window, box)]
    if not cards:
        findings.append("no task card found")
    if len(bars) != int(count):
        findings.append("%d separate bars, expected %s (a missing bar lies on a card)"
                        % (len(bars), count))
    for index, box in enumerate(bars):
        if box[0] <= 0 or box[1] <= 0 or box[2] >= width or box[3] >= height:
            findings.append("bar %s touches the screen edge" % (box,))
        findings += ["bar %s covers %s" % (box, other)
                     for other in cards + bars[index + 1:] if overlaps(box, other)]
    return not findings, "; ".join(findings + ["%dx%d bars %s, cards %s"
                                               % (width, height, bars, cards)])


def apps_in(node):
    """Label, box and mark of the apps below a node. Labels lose states such as "locked"."""
    return [((item.get("content-desc") or "").split(",")[0], node_box(item),
             item.get("selected") == "true")
            for item in node.iter("node") if item.get("content-desc") and node_box(item)]


def strip_findings(strip, box, apps):
    """Findings and a summary for the icon strip, which lists the first of the apps at its right
    end in every layout. Apps may only be missing where the strip ends at its edge, and the
    visible ones have to be exactly one section of the order."""
    labels = [app for app, _, _ in strip]
    wanted = list(reversed(apps))
    if len(set(wanted)) != len(wanted):
        return ["an app is expected twice: %s" % wanted], ""
    if not labels or labels[0] not in wanted:
        return ["icon strip %s, expected %s" % (labels, wanted)], ""
    left = wanted.index(labels[0])
    section = wanted[left:left + len(labels)]
    if labels != section:
        return ["icon strip %s, expected %s from left to right" % (labels, wanted)], ""
    right = len(wanted) - left - len(labels)
    gap = strip[1][1][0] - strip[0][1][2] if len(strip) > 1 else 0
    findings = []
    if left and strip[0][1][0] - box[0] > gap:
        findings.append("icon strip has room at its left end, but %s missing" % wanted[:left])
    if right and box[2] - strip[-1][1][2] > gap:
        findings.append("icon strip has room at its right end, but %s missing" % wanted[-right:])
    if not left and not right:
        return findings, "strip compared whole, %d apps" % len(labels)
    part = "section" if left and right else "left end" if right else "right end"
    return findings, "strip compared at its %s, %d of %d apps visible (%s to %s)" % (
        part, len(labels), len(wanted), labels[0], labels[-1])


def cmd_order(xml_path, view, chip, centre, query, *apps):
    views, strip, strip_box, chips, middle = {}, [], None, [], 0
    for node in ET.parse(xml_path).getroot().iter("node"):
        name = (node.get("resource-id") or "").rsplit("/", 1)[-1]
        text = node.get("content-desc") or ""
        if text.startswith(CHIP_TEXT):
            chips.append(text[len(CHIP_TEXT):])
        if name == "drag_layer":
            middle = node_box(node)[2] // 2
        if name == "task_view_single":
            views.setdefault("cards", []).extend(apps_in(node)[:1])
        for child in node:
            kind = (child.get("class") or "").rsplit(".", 1)[-1]
            if kind == "RecyclerView" and name == "drag_layer":
                strip, strip_box = apps_in(child), node_box(child)
            elif kind in ("RecyclerView", "GridView"):
                views["stack" if kind == "RecyclerView" else "grid"] = apps_in(child)
    # The first card of the row is on the right, the lists start at the top left.
    seen = {kind: [app for app, _, _ in sorted(
        items, key=lambda item: -sum(item[1][::2]) if kind == "cards" else (item[1][1], item[1][0]))]
        for kind, items in views.items() if items}
    findings = []
    if set(seen) != {view}:
        findings.append("Recents draws %s, expected %s" % (sorted(seen) or "no cards", view))
    if chips != [chip]:
        findings.append("sort chip %s, expected %s" % (chips, chip))
    wanted = [app for app in apps if query == "-" or query.lower() in app.lower()]
    cards = seen.get(view, [])
    start = wanted.index(cards[0]) if cards and cards[0] in wanted else 0
    opens_at = len(wanted) - len(cards) if chip == OLDEST_FIRST else 0
    if (not cards or cards != wanted[start:start + len(cards)]
            or (view != "cards" and start != opens_at)):
        findings.append("cards %s, expected %s" % (cards, wanted))
    covered = centre == "covered"
    compared = "strip covered"
    if not covered:
        wrong, compared = strip_findings(strip, strip_box, apps)
        findings += wrong
    marked = [app for app, _, mark in strip if mark]
    front = [app for app, box, _ in views.get("cards", [])
             if abs(box[0] + box[2] - 2 * middle) <= CENTRE_TOLERANCE]
    if not covered and (len(marked) != 1 or centre not in ("-", marked[0])):
        findings.append("marked icon %s, expected %s" % (marked, centre))
    if view == "cards" and (len(front) != 1 if covered else front != marked):
        findings.append("card in the middle %s, marked icon %s" % (front or "none", marked))
    summary = "%s %s, chip %s, marked %s, %s" % (view, cards, chips, marked, compared)
    return not findings, "; ".join(findings + [summary])


def cmd_find(xml_path, attribute, wanted, which=0):
    boxes = [node_box(node) for node in ET.parse(xml_path).getroot().iter("node")
             if node_box(node) and re.fullmatch(wanted, node.get(attribute) or "")]
    if not boxes:
        return False, "no node with %s %s" % (attribute, wanted)
    left, top, right, bottom = boxes[which]
    return True, "%d %d" % ((left + right) // 2, (top + bottom) // 2)


def main(argv):
    commands = {
        "raw2png": (cmd_raw2png, 2),
        "solid": (cmd_solid, 3),
        "edges": (cmd_edges, 2),
        "edges-free": (lambda path, text: cmd_edges(path, text, True), 2),
        "absent": (cmd_absent, 2),
        "same": (cmd_same, 3),
        "overlap": (cmd_overlap, 3),
        "blobs": (cmd_blobs, 5),
        "order": (cmd_order, 6),
        "find": (cmd_find, 3),
        "find-last": (lambda *args: cmd_find(*args, which=-1), 3),
    }
    given = len(argv) - 2
    if (given < 0 or argv[1] not in commands or given < commands[argv[1]][1] or
            (argv[1] not in ("blobs", "order") and given != commands[argv[1]][1])):
        sys.stderr.write(__doc__)
        return 2
    ok, message = commands[argv[1]][0](*argv[2:])
    print(message)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv))
