#!/usr/bin/env python3
"""Check on a running emulator that widgets stay on the home screen and know their size.

usage: scripts/pin_widget_check.py [--serial emulator-5554] [--out DIR] [scenario ...]

Needs an image with adb root (google_apis), Wobblechair as home app and no other use of the
device. The script installs the test app of scripts/build-widget-dummy.sh, runs every scenario
with a fresh copy of it and removes it at the end, together with its widgets. Scenarios:

  direct          pin without the permission dialog; the other sizes are compared with this one
  dialog          pin with the dialog, and the same after a launcher restart
  killed          the launcher is killed while the app is in front, then pin and go home
  killed_dialog   the same with the dialog
  killed_twice    the launcher is killed again before going home
  killed_twice_dialog
  cancel          cancel the sheet and the dialog of a pinned widget
  picker          add the widget from the widget picker with the dialog
  picker_cancel   cancel that dialog
  restored        set up a widget in the state a restored backup leaves it in
  restored_cancel cancel that dialog once, then set the widget up
  resize          drag the resize handle of a pinned widget

Every scenario takes a screenshot of the home screen. Look at them: the script only compares
the widget ids and sizes of Android, the launcher database and the text on the screen.
"""
import argparse
import os
import re
import sqlite3
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

LAUNCHER = "app.lawnchair.upbox"
APP = "org.upbox.dummy.widget"
HOST_ID = 1024
WIDGETS_XML = "/data/system/users/0/appwidgets.xml"
DATABASES = "/data/data/%s/databases" % LAUNCHER
# What RestoreDbTask writes for every widget of a backup: id not valid, provider not ready, UI
# not ready.
RESTORED = 1 | 2 | 4
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


class CheckError(Exception):
    pass


class Device:
    def __init__(self, adb, serial, out):
        self.base = [adb, "-s", serial]
        self.out = out

    def adb(self, *args, timeout=60, check=True, binary=False):
        done = subprocess.run(self.base + list(args), capture_output=True, timeout=timeout)
        if check and done.returncode:
            raise CheckError("adb %s: %s" % (" ".join(args), done.stderr.decode().strip()))
        return done.stdout if binary else done.stdout.decode(errors="replace").replace("\r", "")

    def sh(self, command, check=True, timeout=60):
        return self.adb("shell", command, check=check, timeout=timeout)

    def shot(self, name):
        path = os.path.join(self.out, name + ".png")
        with open(path, "wb") as target:
            target.write(self.adb("exec-out", "screencap", "-p", binary=True))
        return path

    def nodes(self):
        for _ in range(4):
            self.sh("rm -f /sdcard/upbox-pin.xml; uiautomator dump /sdcard/upbox-pin.xml", check=False)
            text = self.sh("cat /sdcard/upbox-pin.xml", check=False)
            try:
                return [Node(n) for n in ET.fromstring(text[text.index("<?xml"):]).iter("node")]
            except (ValueError, ET.ParseError):
                time.sleep(1)
        return []

    def find(self, **want):
        return next((n for n in self.nodes() if n.matches(want)), None)

    def wait(self, timeout=40, **want):
        end = time.time() + timeout
        while time.time() < end:
            node = self.find(**want)
            if node:
                return node
            time.sleep(0.5)
        self.shot("missing")
        raise CheckError("not on the screen: %s" % want)

    def tap(self, node):
        self.sh("input tap %d %d" % node.center)

    def home(self):
        self.sh("input keyevent KEYCODE_HOME")
        end = time.time() + 60
        while time.time() < end:
            if re.search(r"mCurrentFocus=.*%s/" % re.escape(LAUNCHER), self.sh("dumpsys window")):
                time.sleep(2)
                return
            time.sleep(1)
        raise CheckError("the launcher did not come to the front")

    def launcher_pid(self):
        return self.sh("pidof %s" % LAUNCHER, check=False).strip()

    def kill_launcher(self):
        pid = self.launcher_pid()
        if not pid:
            return
        self.sh("kill -9 %s" % pid)
        end = time.time() + 10
        while time.time() < end and self.launcher_pid() == pid:
            time.sleep(0.3)
        if self.launcher_pid() == pid:
            raise CheckError("the launcher survived kill -9")

    def restart_launcher(self):
        self.open_app()
        self.kill_launcher()
        self.home()
        time.sleep(4)

    def open_app(self, pin=False):
        self.sh("am start -W -n %s/.PinActivity%s" % (APP, " --ez pin true" if pin else ""))

    def allow_bind(self, allowed):
        self.sh("appwidget %s --package %s --user 0" % ("grantbind" if allowed else "revokebind", LAUNCHER))

    def widgets(self):
        """Android's widgets of the test app as {id: (min width, min height)}."""
        text = self.sh("abx2xml %s - 2>/dev/null || cat %s" % (WIDGETS_XML, WIDGETS_XML))
        root = ET.fromstring(text[text.index("<"):])
        hosts = {h.get("tag") for h in root.iter("h")
                 if h.get("pkg") == LAUNCHER and int(h.get("id"), 16) == HOST_ID}
        providers = {p.get("tag") for p in root.iter("p") if p.get("pkg") == APP}
        result = {}
        for g in root.iter("g"):
            if g.get("h") in hosts and (g.get("p") in providers or g.get("p") is None):
                result[int(g.get("id"), 16)] = tuple(
                    int(g.get(key, "0"), 16) for key in ("min_width", "min_height"))
        return result

    def database(self):
        names = self.sh("ls -t %s/launcher*.db" % DATABASES).split()
        return next(n for n in names if not n.endswith(("-journal", "-wal", "-shm")))

    def saved(self):
        """The launcher's widgets of the test app as {id: restored flags}."""
        path = self.database()
        with tempfile.TemporaryDirectory() as folder:
            local = os.path.join(folder, "launcher.db")
            for suffix in ("", "-wal", "-journal"):
                if self.sh("ls %s%s" % (path, suffix), check=False).strip():
                    self.adb("pull", path + suffix, local + suffix)
            with sqlite3.connect(local) as db:
                rows = db.execute("SELECT appWidgetId, restored FROM favorites "
                                  "WHERE appWidgetProvider LIKE ?", (APP + "/%",)).fetchall()
        return dict(rows)

    def find_widget(self, **want):
        """The widget on the home screen, searched from the current page to the left and right."""
        width, height = map(int, re.search(r"(\d+)x(\d+)", self.sh("wm size")).groups())
        for direction in (0, 1, 1, 1, -1, -1, -1, -1, -1):
            if direction:
                ends = (width * 85 // 100, width * 15 // 100)[::direction]
                self.sh("input swipe %d %d %d %d 250" % (ends[0], height * 60 // 100, ends[1], height * 60 // 100))
                time.sleep(1.5)
            node = self.find(**(want or {"text": r"Widget \d+ size .*"}))
            if node:
                return node
        return None


class Node:
    def __init__(self, node):
        self.text = node.get("text") or ""
        self.desc = node.get("content-desc") or ""
        self.kind = (node.get("class") or "").split(".")[-1]
        self.id = (node.get("resource-id") or "").split("/")[-1]
        self.package = node.get("package") or ""
        self.bounds = tuple(map(int, re.findall(r"-?\d+", node.get("bounds"))))

    @property
    def center(self):
        left, top, right, bottom = self.bounds
        return (left + right) // 2, (top + bottom) // 2

    def matches(self, want):
        return all(re.fullmatch(pattern, getattr(self, key)) for key, pattern in want.items())


class Checks:
    def __init__(self, device):
        self.d = device
        self.reference = None
        self.failures = []

    # Steps

    def fresh_app(self, allowed):
        d = self.d
        d.adb("uninstall", APP, check=False)
        d.sh("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
        d.home()
        time.sleep(2)
        d.adb("install", "-r", os.path.join(ROOT, "out/dummyapps/upbox-dummy-widget.apk"))
        d.allow_bind(allowed)
        time.sleep(2)
        self.expect("starts without widgets", d.widgets(), {})

    def confirm(self, dialog, accept=True):
        d = self.d
        d.tap(d.wait(text="Add to home screen|Add automatically", package=re.escape(LAUNCHER)))
        if dialog:
            self.answer(accept)

    def answer(self, accept=True):
        button = self.d.wait(id="button1" if accept else "button2")
        self.d.shot("%s-dialog" % self.name)
        self.d.tap(button)
        time.sleep(2)

    def expect(self, what, got, want):
        good = got == want
        print("  %s: %s%s" % ("ok" if good else "FAILED", what, "" if good else " (got %s, want %s)" % (got, want)))
        if not good:
            self.failures.append("%s: %s" % (self.name, what))

    def one_widget(self, when, size=None):
        """Exactly one widget, known to Android and the launcher, with the right size."""
        d = self.d
        # Android writes its widget file a moment after every change.
        for _ in range(6):
            widgets = d.widgets()
            if list(widgets.values()) == [size or self.reference]:
                break
            time.sleep(1)
        self.expect("%s: one widget in Android" % when, len(widgets), 1)
        self.expect("%s: size" % when, next(iter(widgets.values()), None), size or self.reference)
        return next(iter(widgets), None)

    def on_home(self, when, size=None, tap=True):
        """The widget is on the home screen, shows its size and reacts to a tap."""
        d = self.d
        number = self.one_widget(when, size)
        self.expect("%s: in the launcher database" % when, d.saved(), {number: 0})
        node = d.find_widget()
        d.shot("%s-%s" % (self.name, when.replace(" ", "-")))
        if node is None:
            self.expect("%s: on the home screen" % when, None, "the widget")
            return None
        width, height = size or self.reference
        self.expect("%s: text" % when, re.sub(r" taps \d+", "", node.text),
                    "Widget %s size %dx%d" % (number, width, height))
        if tap:
            taps = int(node.text.split()[-1])
            # The widget shows its resize frame after it was added. Close it first.
            d.home()
            node = d.find_widget() or node
            d.tap(node)
            time.sleep(2)
            node = d.find(text=r"Widget \d+ size .*")
            self.expect("%s: reacts to a tap" % when, node and int(node.text.split()[-1]), taps + 1)
        return number

    # Scenarios

    def direct(self):
        self.fresh_app(allowed=True)
        self.d.open_app(pin=True)
        self.confirm(dialog=False)
        time.sleep(3)
        self.expect("has a size", all(self.reference), True)
        self.one_widget("after the sheet")
        self.d.home()
        self.on_home("at home")
        self.d.restart_launcher()
        self.on_home("after a restart")

    def dialog(self):
        self.fresh_app(allowed=False)
        self.d.open_app(pin=True)
        self.confirm(dialog=True)
        self.one_widget("after the dialog")
        self.d.home()
        self.on_home("at home")
        self.d.restart_launcher()
        self.on_home("after a restart")

    def killed(self, dialog=False, twice=False):
        d = self.d
        self.fresh_app(allowed=not dialog)
        d.open_app()
        button = d.wait(text="Tap to pin the widget")
        d.kill_launcher()
        d.sh("logcat -c", check=False)
        d.tap(button)
        self.confirm(dialog)
        time.sleep(3)
        self.one_widget("before home")
        if twice:
            d.open_app()
            d.kill_launcher()
        d.home()
        time.sleep(4)
        self.on_home("at home")
        log = d.sh("logcat -d", check=False)
        self.expect("no cleanup in the log",
                    re.findall(r"Deleting widget not found in db.*|Removing invalid widget.*", log), [])
        d.restart_launcher()
        self.on_home("after a restart")

    def killed_dialog(self):
        self.killed(dialog=True)

    def killed_twice(self):
        self.killed(twice=True)

    def killed_twice_dialog(self):
        self.killed(dialog=True, twice=True)

    def cancel(self):
        d = self.d
        self.fresh_app(allowed=False)
        d.open_app(pin=True)
        d.tap(d.wait(text="Cancel", package=re.escape(LAUNCHER)))
        time.sleep(2)
        self.nothing("after the sheet")
        d.tap(d.wait(text="Tap to pin the widget"))
        self.confirm(dialog=True, accept=False)
        self.nothing("after the dialog")
        d.sh("input keyevent KEYCODE_BACK")
        d.home()
        self.nothing("at home")

    def nothing(self, when):
        d = self.d
        self.expect("%s: no widget id" % when, d.widgets(), {})
        self.expect("%s: nothing in the launcher database" % when, d.saved(), {})

    def open_picker(self):
        d = self.d
        d.home()
        d.home()
        width, height = map(int, re.search(r"(\d+)x(\d+)", d.sh("wm size")).groups())
        for share in (55, 40, 65, 30):
            y = height * share // 100
            d.sh("input swipe %d %d %d %d 1200" % (width // 2, y, width // 2, y))
            time.sleep(2)
            entry = d.find(text="Widgets")
            if entry:
                break
            d.home()
        else:
            raise CheckError("no home screen menu")
        d.tap(entry)
        time.sleep(3)
        d.tap(d.wait(text="Search", package=re.escape(LAUNCHER)))
        d.sh("input text 'Upbox%sDummy%sWidget'")
        time.sleep(3)
        d.sh("input keyevent KEYCODE_ESCAPE", check=False)
        if not d.find(id="widget_preview_container"):
            d.tap(d.wait(id="app_title", text="Upbox Dummy Widget"))
        d.tap(d.wait(id="widget_preview_container"))
        d.tap(d.wait(id="widget_add_button"))

    def picker(self):
        self.fresh_app(allowed=False)
        self.open_picker()
        self.answer()
        time.sleep(3)
        self.one_widget("after the dialog")
        self.on_home("at home")
        self.d.restart_launcher()
        self.on_home("after a restart")

    def picker_cancel(self):
        self.fresh_app(allowed=False)
        self.open_picker()
        self.answer(accept=False)
        self.nothing("after the dialog")
        self.d.home()
        self.nothing("at home")

    def make_restored(self):
        """Pins a widget and gives it the state that it has after a backup was restored."""
        d = self.d
        self.fresh_app(allowed=True)
        d.open_app(pin=True)
        self.confirm(dialog=False)
        time.sleep(3)
        d.home()
        number = self.one_widget("pinned")
        d.open_app()
        d.allow_bind(False)
        d.kill_launcher()
        d.sh("sqlite3 %s \"UPDATE favorites SET restored=%d WHERE appWidgetId=%d\"" % (
            d.database(), RESTORED, number))
        d.home()
        time.sleep(4)
        node = d.find_widget(kind="PendingAppWidgetHostView")
        d.shot("%s-pending" % self.name)
        if node is None:
            raise CheckError("the restored widget does not ask for its setup")
        return node

    def restored(self):
        d = self.d
        d.tap(self.make_restored())
        self.answer()
        self.one_widget("after the dialog")
        self.on_home("at home")
        d.restart_launcher()
        self.on_home("after a restart")

    def restored_cancel(self):
        d = self.d
        node = self.make_restored()
        d.tap(node)
        self.answer(accept=False)
        self.expect("still asks for its setup", bool(d.find(kind=node.kind)), True)
        d.tap(node)
        self.answer()
        self.on_home("at home")

    def resize(self):
        d = self.d
        self.fresh_app(allowed=False)
        d.open_app(pin=True)
        self.confirm(dialog=True)
        d.home()
        node = d.find_widget()
        if node is None:
            raise CheckError("no widget to resize")
        before = self.one_widget("before")
        x, y = node.center
        d.sh("input swipe %d %d %d %d 1000" % (x, y, x, y))
        time.sleep(2)
        d.shot("resize-frame")
        left, top, right, bottom = node.bounds
        cell = (bottom - top) // 2
        d.sh("input swipe %d %d %d %d 1500" % (x, bottom, x, bottom + cell * 3 // 2))
        time.sleep(3)
        d.sh("input keyevent KEYCODE_BACK")
        time.sleep(1)
        after = d.widgets()
        self.expect("same id", list(after), [before])
        width, height = after.get(before, (0, 0))
        self.expect("taller (%sx%s)" % (width, height), height > self.reference[1], True)
        self.on_home("resized", size=(width, height))
        d.restart_launcher()
        self.on_home("after a restart", size=(width, height))

    def measure_reference(self):
        """The size of the widget without the dialog, after a restart of the launcher."""
        self.name = "reference"
        self.fresh_app(allowed=True)
        self.d.open_app(pin=True)
        self.confirm(dialog=False)
        time.sleep(3)
        self.d.shot("reference-pinned")
        self.d.home()
        self.d.restart_launcher()
        self.d.shot("reference")
        widgets = self.d.widgets()
        if len(widgets) != 1:
            raise CheckError("the first pinned widget is not there: %s" % widgets)
        self.reference = next(iter(widgets.values()))
        print("==> size without the dialog: %dx%d dp" % self.reference)

    def run(self, names):
        self.measure_reference()
        for name in names:
            self.name = name
            before = len(self.failures)
            print("==> %s" % name, flush=True)
            try:
                getattr(self, name)()
            except (CheckError, subprocess.TimeoutExpired) as error:
                self.d.shot("%s-error" % name)
                self.failures.append("%s: %s" % (name, error))
            failed = self.failures[before:]
            print("%s: %s%s" % ("FAIL" if failed else "PASS", name,
                                " (%s)" % "; ".join(failed) if failed else ""), flush=True)


SCENARIOS = ("direct", "dialog", "killed", "killed_dialog", "killed_twice", "killed_twice_dialog",
             "cancel", "picker", "picker_cancel", "restored", "restored_cancel", "resize")


def sdk():
    for path in (os.environ.get("ANDROID_SDK_ROOT"), os.environ.get("ANDROID_HOME"),
                 os.path.expanduser("~/opt/android-sdk"), os.path.expanduser("~/Android/Sdk")):
        if path and os.path.isdir(path):
            return path
    raise SystemExit("FAIL: Android SDK not found (set ANDROID_SDK_ROOT)")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial", default="emulator-5554")
    parser.add_argument("--out", default=os.path.join(ROOT, "out/pin-widget/screens"))
    parser.add_argument("scenario", nargs="*")
    args = parser.parse_args()
    unknown = set(args.scenario) - set(SCENARIOS)
    if unknown:
        parser.error("unknown scenario: %s" % ", ".join(sorted(unknown)))
    if not args.serial.startswith("emulator-"):
        parser.error("only emulators, not %s" % args.serial)
    os.makedirs(args.out, exist_ok=True)
    subprocess.run([os.path.join(ROOT, "scripts/build-widget-dummy.sh")], check=True, stdout=subprocess.DEVNULL)
    device = Device(os.path.join(sdk(), "platform-tools/adb"), args.serial, args.out)
    device.adb("root", check=False)
    time.sleep(3)
    device.adb("wait-for-device")
    if "uid=0" not in device.sh("id"):
        raise SystemExit("FAIL: no adb root on %s" % args.serial)
    had_permission = LAUNCHER in "".join(re.findall(
        r"<b [^>]*>", device.sh("abx2xml %s - 2>/dev/null || cat %s" % (WIDGETS_XML, WIDGETS_XML))))
    stay_on = device.sh("settings get global stay_on_while_plugged_in").strip()
    device.sh("settings put global stay_on_while_plugged_in 7")
    checks = Checks(device)
    try:
        checks.run(args.scenario or SCENARIOS)
    except CheckError as error:
        checks.failures.append("size without the dialog: %s" % error)
    finally:
        device.adb("uninstall", APP, check=False)
        device.allow_bind(had_permission)
        device.sh("settings put global stay_on_while_plugged_in %s" % stay_on)
        device.sh("rm -f /sdcard/upbox-pin.xml", check=False)
        device.sh("input keyevent KEYCODE_HOME", check=False)
        device.adb("unroot", check=False)
    if checks.failures:
        print("FAIL: %d check(s) failed" % len(checks.failures))
        for failure in checks.failures:
            print("  - %s" % failure)
        return 1
    print("PASS: all scenarios passed, now look at the screenshots in %s" % args.out)
    return 0


if __name__ == "__main__":
    sys.exit(main())
