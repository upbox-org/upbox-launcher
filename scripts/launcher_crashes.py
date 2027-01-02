#!/usr/bin/env python3
"""Report the launcher crashes that Android kept in its DropBox, used by emu-recents.sh.

usage: scripts/launcher_crashes.py DUMP --marks FILE --boot-start EPOCH --utc-offset +HHMM

DUMP is the output of `dumpsys dropbox --print TAG` for the crash tags and
SYSTEM_LAST_KMSG. FILE has the lines "started EPOCH", "push_started EPOCH" and
"push_ended EPOCH" of the last setup in device time. Without "started" every
entry counts. EPOCH of --boot-start is the start of the current boot.

Each crash since then is one line with its time and cause. Two causes come from
the test setup, are proven in docs/development.md and only give a WARN:
  - `adb reboot` ends SurfaceFlinger before the apps. The window manager then
    throws OutOfResourcesException. Android 16.0 cannot send it and the launcher
    reads an empty reply, QPR2 sends it. Counts only between the start of the
    shutdown and the restart in the kernel log of that boot.
  - setup replaces the APK while Android starts the launcher. Counts only for a
    process that lived while the file was missing.
Everything else is a FAIL. Exit status: 0 no FAIL, 1 FAIL, 2 unusable input.
"""
from __future__ import annotations

import argparse
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

PACKAGE = "app.lawnchair.upbox"
CRASH_TAGS = {
    "system_app_crash",
    "data_app_crash",
    "system_app_native_crash",
    "data_app_native_crash",
}
HEADER_RE = re.compile(r"(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d) (\S+) \((.*)\)$")
PROCESS_RE = re.compile(rf"^Process: {re.escape(PACKAGE)}(?::\S+)?$", re.MULTILINE)
STAMP_RE = re.compile(r"^Timestamp: (\d{4}-\d\d-\d\d \d\d:\d\d:\d\d\.\d{3})\d*([+-]\d{4})$", re.MULTILINE)
# What the launcher sees when the window manager has no SurfaceFlinger: the message of
# the exception and a method that has to be in its stack. The last one is QPR2.
NO_SURFACES = (
    ("bad array lengths", "IWindowSession$Stub$Proxy.addToDisplay"),
    ("InputChannel is not initialized", "InputConsumerController.registerInputConsumer"),
    ("InputMonitor.getInputChannel()' on a null object", "InputMonitorCompat"),
    (": DEAD_OBJECT", "android.view.SurfaceControl.nativeCreate"),
)
APK_MISSING = (
    "Resources.getConfiguration()' on a null object",
    "ConfigurationController.updateLocaleListFromAppContext",
)
# No AVD gets from the restart to SYSTEM_BOOT this fast. A kernel log that is
# closer belongs to the boot before the crash.
MIN_BOOT_SECONDS = 10


def parse_zone(text: str) -> timezone:
    sign = -1 if text[0] == "-" else 1
    return timezone(sign * timedelta(hours=int(text[1:3]), minutes=int(text[3:5])))


def parse_entries(dump: str, zone: timezone) -> list[tuple[float, str, str, str]]:
    """Every DropBox entry as (epoch, tag, kind, text), oldest first."""
    entries = []
    for block in re.split(r"^={20,}\n", dump, flags=re.MULTILINE):
        head, _, text = block.partition("\n")
        match = HEADER_RE.match(head.strip())
        if match:
            when = datetime.strptime(match[1], "%Y-%m-%d %H:%M:%S").replace(tzinfo=zone)
            entries.append((when.timestamp(), match[2], match[3], text))
    return sorted(entries, key=lambda entry: entry[0])


def read_marks(path: Path) -> dict[str, float]:
    marks = {}
    for line in path.read_text().splitlines():
        name, _, value = line.partition(" ")
        if value.strip().isdigit():
            marks[name] = float(value)
    return marks


def shutdown_of(kmsg: str) -> tuple[float, float] | None:
    """Uptime in seconds at which the shutdown in this kernel log began and ended."""
    restart = re.search(r"^\[\s*(\d+\.\d+)\] reboot: Restarting system", kmsg, re.MULTILINE)
    length = re.search(r"init: powerctl_shutdown_time_ms:(\d+)", kmsg)
    if not restart or not length:
        return None
    return float(restart[1]) - int(length[1]) / 1000, float(restart[1])


def setup_cause(text, when, kmsgs, marks, boot_start) -> str | None:
    """The proven cause from the test setup, or None."""
    runtime = re.search(r"^Process-Runtime: (\d+)", text, re.MULTILINE)
    if all(part in text for part in APK_MISSING) and runtime:
        started = when - int(runtime[1]) / 1000
        if (
            "push_started" in marks
            and when >= marks["push_started"]
            and started <= marks.get("push_ended", float("inf"))
        ):
            return "setup was replacing the APK while Android started the launcher"

    uptime = re.search(r"^SystemUptimeMs: (\d+)", text, re.MULTILINE)
    if not uptime or when >= boot_start:
        return None
    if not any(message in text and method in text for message, method in NO_SURFACES):
        return None
    up = int(uptime[1]) / 1000
    later = next(((at, kmsg) for at, kmsg in kmsgs if at >= when), None)
    window = shutdown_of(later[1]) if later else None
    if not window or not window[0] <= up <= window[1]:
        return None
    if later[0] - when < window[1] - up + MIN_BOOT_SECONDS:
        return None
    return (
        "a reboot had already stopped SurfaceFlinger "
        f"(crash at {up:.1f} s uptime, shutdown {window[0]:.1f} to {window[1]:.1f} s)"
    )


def summary(text: str) -> str:
    """The innermost exception, or the abort message or signal of a native crash."""
    causes = re.findall(r"^Caused by: (?!android\.os\.RemoteException: Remote stack)(.+)$", text, re.MULTILINE)
    first = re.search(r"^(?:[a-z]\w*\.)+[\w$.]+(?:: .*)?$", text, re.MULTILINE)
    native = re.search(r"^Abort message: .+$|^signal \d+ .+$", text, re.MULTILINE)
    line = causes[-1] if causes else first[0] if first else native[0] if native else "no details"
    return line if len(line) <= 200 else line[:197] + "..."


def main() -> int:
    parser = argparse.ArgumentParser(add_help=False)
    parser.add_argument("dump", type=Path)
    parser.add_argument("--marks", type=Path, required=True)
    parser.add_argument("--boot-start", type=float, required=True)
    parser.add_argument("--utc-offset", required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[+-]\d{4}", args.utc_offset):
        parser.error(f"bad UTC offset {args.utc_offset!r}")

    dump = args.dump.read_text(errors="replace")
    if "Drop box contents:" not in dump:
        print("FAIL: the DropBox could not be read", file=sys.stderr)
        return 2
    zone = parse_zone(args.utc_offset)
    marks = read_marks(args.marks)
    entries = parse_entries(dump, zone)
    kmsgs = [(at, text) for at, tag, _, text in entries if tag == "SYSTEM_LAST_KMSG"]
    since = marks.get("started", 0.0)
    if since:
        began = datetime.fromtimestamp(since, zone).strftime("since setup began at %Y-%m-%d %H:%M:%S")
    else:
        began = "in the whole DropBox"
        print("WARN: no start of a setup on this AVD, checking the whole DropBox", file=sys.stderr)

    found = failed = 0
    for at, tag, kind, text in entries:
        if tag not in CRASH_TAGS:
            continue
        stamp = STAMP_RE.search(text)
        if stamp:
            at = datetime.strptime(stamp[1] + stamp[2], "%Y-%m-%d %H:%M:%S.%f%z").timestamp()
        if at < since:
            continue
        label = f"{datetime.fromtimestamp(at, zone):%Y-%m-%d %H:%M:%S} {tag}"
        if "contents lost" in kind:
            print(f"WARN: {label}: Android dropped the text, process unknown", file=sys.stderr)
            continue
        if not PROCESS_RE.search(text):
            continue
        found += 1
        cause = setup_cause(text, at, kmsgs, marks, args.boot_start)
        if cause:
            print(f"WARN: launcher crash {label}: {cause}: {summary(text)}", file=sys.stderr)
        else:
            failed += 1
            print(f"FAIL: launcher crash {label}: {summary(text)}", file=sys.stderr)
    if failed:
        return 1
    print(f"PASS: {'no other' if found else 'no'} launcher crash {began}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
