#!/usr/bin/env python3
"""Emulator gate for Payments Training Hub Lite 3.0.0.

Installs the APK, launches it, and screenshots the live website
rendered inside the app: home, courses, pricing, free lessons.
Each screenshot must be a real, non-blank PNG (the app no longer
sets FLAG_SECURE), the process must stay alive, Back must work,
and logcat must show no app crash. Screenshots and hierarchy
dumps land in the output dir as proof.
"""

import argparse
import os
import shutil
import subprocess
import sys
import time

PACKAGE = "com.paymentstraininghub.lite"
MAIN_ACTIVITY = PACKAGE + "/com.paymentstraininghub.app.MainActivity"
PAGES = [
    ("01-home", None),
    ("02-courses", "https://www.paymentstraininghub.com/courses"),
    ("03-pricing", "https://www.paymentstraininghub.com/pricing"),
    ("04-free-lessons", "https://www.paymentstraininghub.com/free-lessons"),
    ("05-signin", "https://www.paymentstraininghub.com/signin"),
    ("06-lesson", "https://www.paymentstraininghub.com/lessons/ch4s4"),
]
MIN_SCREENSHOT_BYTES = 20000


def find_adb():
    found = shutil.which("adb")
    if found:
        return found
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        home = os.environ.get(var)
        if home:
            candidate = os.path.join(home, "platform-tools", "adb")
            if os.path.isfile(candidate):
                return candidate
    return "adb"


ADB = find_adb()


class CheckFailure(Exception):
    pass


def log(message):
    print("[smoke] " + message, flush=True)


def adb(*args, timeout=180, check=False):
    proc = subprocess.run(
        [ADB] + list(args), capture_output=True, text=True,
        timeout=timeout, errors="replace",
    )
    if check and proc.returncode != 0:
        raise CheckFailure(
            "adb %s failed (%s): %s" % (" ".join(args), proc.returncode, proc.stderr.strip())
        )
    return proc.stdout


def alive():
    return adb("shell", "pidof", PACKAGE, timeout=30).strip() != ""


def screenshot(out_dir, name):
    path = os.path.join(out_dir, name + ".png")
    proc = subprocess.run(
        [ADB, "exec-out", "screencap", "-p"], capture_output=True, timeout=60
    )
    if proc.returncode != 0 or proc.stdout[:8] != b"\x89PNG\r\n\x1a\n":
        raise CheckFailure("screencap failed for " + name)
    with open(path, "wb") as handle:
        handle.write(proc.stdout)
    log("screenshot %s: %d bytes" % (name, len(proc.stdout)))
    if len(proc.stdout) < MIN_SCREENSHOT_BYTES:
        raise CheckFailure(
            "screenshot %s looks blank (%d bytes)" % (name, len(proc.stdout))
        )
    return path


def dump(out_dir, name):
    adb("shell", "uiautomator", "dump", "/sdcard/window_dump.xml", timeout=60)
    subprocess.run(
        [ADB, "pull", "/sdcard/window_dump.xml", os.path.join(out_dir, name + ".xml")],
        capture_output=True, timeout=60,
    )


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    os.makedirs(args.out, exist_ok=True)

    adb("wait-for-device", timeout=300)
    deadline = time.time() + 300
    while adb("shell", "getprop", "sys.boot_completed", timeout=30).strip() != "1":
        if time.time() > deadline:
            raise CheckFailure("emulator boot timeout")
        time.sleep(5)
    log("emulator booted")

    adb("install", "-r", args.apk, timeout=300, check=True)
    log("APK installed")
    adb("logcat", "-c", timeout=60)

    for name, url in PAGES:
        if url is None:
            adb("shell", "am", "start", "-n", MAIN_ACTIVITY, timeout=60, check=True)
        else:
            adb(
                "shell", "am", "start", "-a", "android.intent.action.VIEW",
                "-d", url, "-n", MAIN_ACTIVITY, timeout=60, check=True,
            )
        # Live site load on a software-rendered emulator: generous wait.
        time.sleep(25)
        if not alive():
            raise CheckFailure("app process gone on " + name)
        screenshot(args.out, name)
        dump(args.out, name)
        log(name + " rendered, process alive")

    adb("shell", "input", "keyevent", "4", timeout=30)  # Back
    time.sleep(5)
    if not alive():
        raise CheckFailure("app process gone after Back")
    screenshot(args.out, "07-after-back")
    log("back navigation ok")

    logcat = adb("logcat", "-d", timeout=120)
    with open(os.path.join(args.out, "logcat.txt"), "w") as handle:
        handle.write(logcat)
    for marker in ("FATAL EXCEPTION", "Process " + PACKAGE + " has died"):
        if marker in logcat and PACKAGE in logcat:
            # Only fail when the fatal block names our package nearby.
            idx = logcat.find(marker)
            if PACKAGE in logcat[max(0, idx - 500): idx + 2000]:
                raise CheckFailure("crash marker in logcat: " + marker)
    log("PASS: install, home, courses, pricing, free lessons, back, no crash")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except CheckFailure as exc:
        log("FAIL: " + str(exc))
        sys.exit(1)
