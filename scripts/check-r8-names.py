#!/usr/bin/env python3
"""Check that an APK still has the classes that other processes send by name.

usage: scripts/check-r8-names.py <apk>

SystemUI puts these Parcelables into a Bundle or writes them with
writeParcelable. Android then looks the class up by its name and reads its
static CREATOR field. If R8 renames or removes one of the two, the launcher
crashes with BadParcelableException. The keep rules are in
overlay/upbox/proguard-upbox.pro.
"""
import struct
import sys
import zipfile

SHARED = "com.android.wm.shell.shared."
CLASSES = {
    SHARED + "split.SplitBounds": "Recents animation of a split pair",
    SHARED + "bubbles.BubbleBarUpdate": "bubble bar update",
    SHARED + "bubbles.BubbleInfo": "bubbles in a BubbleBarUpdate",
    SHARED + "bubbles.RemovedBubble": "removed bubbles in a BubbleBarUpdate",
    SHARED + "bubbles.BubbleBarLocation": "location in a BubbleBarUpdate",
    SHARED + "bubbles.ParcelableFlyoutMessage": "message in a BubbleInfo",
}


def uleb128(data, pos):
    result = shift = 0
    while True:
        byte = data[pos]
        pos += 1
        result |= (byte & 0x7F) << shift
        if byte < 0x80:
            return result, pos
        shift += 7


def static_fields(dex):
    """Yield every class of one dex file with the names of its static fields."""
    # The header lists size and offset of strings, types, protos, fields, methods, classes.
    tables = struct.unpack_from("<12I", dex, 0x38)
    strings, types, fields, classes = tables[1], tables[3], tables[7], tables[10:12]

    def string(index):
        _, start = uleb128(dex, struct.unpack_from("<I", dex, strings + 4 * index)[0])
        return dex[start:dex.index(b"\0", start)].decode("utf-8", "replace")

    for number in range(classes[0]):
        item = struct.unpack_from("<8I", dex, classes[1] + 32 * number)
        name = string(struct.unpack_from("<I", dex, types + 4 * item[0])[0])
        names, data = set(), item[6]
        if data:
            count, pos = uleb128(dex, data)
            for _ in range(3):
                _, pos = uleb128(dex, pos)
            index = 0
            for _ in range(count):
                step, pos = uleb128(dex, pos)
                _, pos = uleb128(dex, pos)
                index += step
                names.add(string(struct.unpack_from("<HHI", dex, fields + 8 * index)[2]))
        yield name[1:-1].replace("/", "."), names


def main(argv):
    if len(argv) != 2 or argv[1].startswith("-"):
        sys.stderr.write(__doc__)
        return 2
    found = {}
    with zipfile.ZipFile(argv[1]) as apk:
        for entry in apk.namelist():
            if entry.startswith("classes") and entry.endswith(".dex"):
                found.update((name, fields) for name, fields in static_fields(apk.read(entry))
                             if name in CLASSES)
    problems = 0
    for name, use in CLASSES.items():
        if name not in found:
            problems += 1
            print("FAIL: %s is renamed or missing (%s)" % (name, use), file=sys.stderr)
        elif "CREATOR" not in found[name]:
            problems += 1
            print("FAIL: %s has no CREATOR field (%s)" % (name, use), file=sys.stderr)
    if problems:
        return 1
    print("PASS: R8 kept the names of all %d classes that SystemUI sends by name" % len(CLASSES))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
