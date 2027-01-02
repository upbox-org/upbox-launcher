#!/usr/bin/env python3
"""Tests for scripts/launcher_crashes.py with DropBox texts of real emulator boots."""
from __future__ import annotations

import subprocess
import sys
import tempfile
from datetime import datetime
from pathlib import Path

TOOL = Path(__file__).resolve().parent / "launcher_crashes.py"
LINE = "=" * 40


def epoch(text: str) -> int:
    """Seconds of a local time of the emulator, which runs at UTC+1 here."""
    return int(datetime.strptime(text + "+0100", "%Y-%m-%d %H:%M:%S%z").timestamp())


def crash(time, uptime_ms, body, runtime_ms=30000, process="app.lawnchair.upbox", tag="system_app_crash"):
    return (
        f"{LINE}\n{time} {tag} (text, 4094 bytes)\nSystemUptimeMs: {uptime_ms}\n"
        f"Process: {process}\nPID: 1199\nProcess-Runtime: {runtime_ms}\n"
        f"Timestamp: {time}.615+0100\n\n{body}\n"
    )


def kmsg(time, restart=None, shutdown_ms=None):
    tail = "[  270.383720] logd: logdr: UID=0 GID=0 PID=2704"
    if restart:
        tail = (
            f"[  {restart - 0.06:.6f}] init: powerctl_shutdown_time_ms:{shutdown_ms}:2\n"
            f"[  {restart:.6f}] reboot: Restarting system with command 'shell'"
        )
    return f"{LINE}\n{time} SYSTEM_LAST_KMSG (text, 4633 bytes)\nisPrevious: true\n\n{tail}\n"


TASKBAR = """java.lang.RuntimeException: Error receiving broadcast Intent { act=android.intent.action.USER_UNLOCKED }
\tat android.app.LoadedApk$ReceiverDispatcher$Args.lambda$getRunnable$0(LoadedApk.java:1847)
Caused by: java.lang.RuntimeException: Adding window failed
\tat com.android.launcher3.taskbar.TaskbarManagerImpl.addTaskbarRootViewToWindow(r8:56)
Caused by: java.lang.RuntimeException: bad array lengths
\tat android.os.Parcel.readFloatArray(Parcel.java:1978)
\tat android.view.IWindowSession$Stub$Proxy.addToDisplayAsUser(IWindowSession.java:1289)"""
CONSUMER = """java.lang.RuntimeException: Unable to create service com.android.quickstep.TouchInteractionService
Caused by: java.lang.RuntimeException: InputChannel is not initialized.
\tat android.view.InputEventReceiver.nativeInit(Native Method)
\tat com.android.systemui.shared.system.InputConsumerController.registerInputConsumer(r8:45)"""
QPR2 = """java.lang.RuntimeException: Adding window failed
\tat android.view.ViewRootImpl.setView(ViewRootImpl.java:1659)
Caused by: java.lang.IllegalStateException: DEAD_OBJECT
\tat android.view.IWindowSession$Stub$Proxy.addToDisplayAsUser(IWindowSession.java:1196)
Caused by: android.os.RemoteException: Remote stack trace:
\tat android.view.SurfaceControl.nativeCreate(Native Method)"""
NO_APK = """java.lang.NullPointerException: Attempt to invoke virtual method 'android.content.res.Configuration \
android.content.res.Resources.getConfiguration()' on a null object reference
\tat android.app.ConfigurationController.updateLocaleListFromAppContext(ConfigurationController.java:285)"""
ADB = """android.app.RemoteServiceException$CrashedByAdbException: shell-induced crash
\tat android.app.ActivityThread.throwRemoteServiceException(ActivityThread.java:2291)"""
NATIVE = "signal 6 (SIGABRT), code -1 (SI_QUEUE), fault addr --------\nAbort message: 'no space'"

STARTED = epoch("2026-12-29 06:58:00")
NOW = epoch("2026-12-29 07:02:10")
AT = "2026-12-29 07:00:42"
NEXT = kmsg("2026-12-29 07:02:55", 108.166, 11090)
PUSH = f"push_started {epoch('2026-12-29 07:00:40')}\npush_ended {epoch('2026-12-29 07:00:44')}\n"
checks = 0


def check(name, entries, status, *expected, marks=f"started {STARTED}\n", boot_start=NOW, header=True):
    """Run the tool and expect this exit status and these texts ("!text" must be absent)."""
    global checks
    with tempfile.TemporaryDirectory() as folder:
        dump, marks_file = Path(folder, "dump"), Path(folder, "marks")
        dump.write_text(("Drop box contents: 9 entries\n\n" if header else "") + "\n".join(entries))
        marks_file.write_text(marks)
        result = subprocess.run(
            [sys.executable, TOOL, dump, "--marks", marks_file,
             "--boot-start", str(boot_start), "--utc-offset=+0100"],
            capture_output=True, text=True, check=False,
        )
    output = result.stdout + result.stderr
    wrong = [text for text in expected if (text[1:] in output) if text[0] == "!"]
    wrong += [text for text in expected if text[0] != "!" and text not in output]
    if result.returncode != status or wrong:
        sys.exit(f"FAIL: {name}: exit {result.returncode}, expected {status}, wrong {wrong}\n{output}")
    checks += 1


check("no crash", [NEXT], 0, "PASS: no launcher crash since setup began at 2026-12-29 06:58:00")
# The two crashes of the reboot, and the same texts at every other time.
check("taskbar window in the shutdown", [crash(AT, 99899, TASKBAR), NEXT], 0,
      f"WARN: launcher crash {AT} system_app_crash: a reboot had already stopped SurfaceFlinger", "shutdown 97.1 to 108.2 s",
      "bad array lengths", "PASS: no other launcher crash")
check("input consumer in the shutdown", [crash(AT, 99899, CONSUMER), NEXT], 0, "WARN: launcher crash")
check("taskbar window on QPR2", [crash(AT, 99899, QPR2), NEXT], 0, "WARN: launcher crash",
      "s): java.lang.IllegalStateException: DEAD_OBJECT")
check("QPR2 before the shutdown", [crash(AT, 96000, QPR2), NEXT], 1, "FAIL: launcher crash")
check("before the shutdown", [crash(AT, 96000, TASKBAR), NEXT], 1, f"FAIL: launcher crash {AT}", "!WARN")
check("in the current boot", [crash(AT, 99899, TASKBAR), NEXT], 1, "FAIL: launcher crash",
      boot_start=epoch("2026-12-29 06:59:02"))
check("no kernel log yet", [crash(AT, 99899, TASKBAR)], 1, "FAIL: launcher crash")
check("next boot was a cold start", [crash(AT, 99899, TASKBAR), kmsg("2026-12-29 07:02:55"), NEXT], 1,
      "FAIL: launcher crash")
check("kernel log of the boot before", [crash(AT, 99899, TASKBAR), kmsg("2026-12-29 07:00:50", 108.166, 11090)],
      1, "FAIL: launcher crash")
# Any other crash counts, no matter when.
check("other crash in the shutdown", [crash(AT, 99899, ADB), NEXT], 1, "CrashedByAdbException: shell-induced crash")
check("am crash before the reboot", [crash(AT, 60000, ADB), NEXT], 1, "FAIL: launcher crash")
check("native crash", [crash(AT, 60000, NATIVE, tag="system_app_native_crash")], 1, "FAIL: launcher crash", "signal 6")
check("sub-process", [crash(AT, 60000, ADB, process="app.lawnchair.upbox:bugReport")], 1, "FAIL: launcher crash")
check("both kinds", [crash(AT, 99899, TASKBAR), crash("2026-12-29 07:01:42", 20000, ADB), NEXT], 1,
      "WARN: launcher crash", "FAIL: launcher crash")
# The APK was missing.
check("started without its APK", [crash(AT, 45619, NO_APK, 1052)], 0, "WARN: launcher crash", "replacing the APK",
      marks=f"started {STARTED}\n{PUSH}")
check("same crash after the push", [crash("2026-12-29 07:00:59", 45619, NO_APK, 1052)], 1, "FAIL: launcher crash",
      marks=f"started {STARTED}\n{PUSH}")
check("same crash without a push", [crash(AT, 45619, NO_APK, 1052)], 1, "FAIL: launcher crash")
# What counts at all.
check("before setup", [crash("2026-12-29 06:57:59", 5000, ADB)], 0, "PASS: no launcher crash")
check("other app", [crash(AT, 5000, ADB, process="com.android.systemui")], 0, "PASS: no launcher crash")
check("no marks", [crash("2026-12-27 06:57:59", 5000, ADB)], 1, "checking the whole DropBox", "FAIL: launcher crash",
      marks="")
check("lost text", [f"{LINE}\n{AT} system_app_crash (contents lost)\n"], 0, "WARN", "process unknown")
check("unreadable DropBox", [], 2, "could not be read", header=False)
print(f"PASS: launcher crash report ({checks} checks)")
