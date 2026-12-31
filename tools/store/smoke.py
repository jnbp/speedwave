#!/usr/bin/env python3
"""Starts the signed phone app on a running emulator, takes it through a short ride, and fails if it crashes.

    python3 tools/store/smoke.py <APK>
"""
import subprocess
import sys
import time

from screenshots import APP, Ride, adb, find, open_app, shell, strings, tap


def main(apk):
    shell("settings put global hide_error_dialogs 1")
    time.sleep(40)
    adb("install", "-r", "-g", apk)
    adb("logcat", "-c")
    text = strings("app", "values")
    open_app(".MainActivity", text["skip"])
    for _ in range(4):
        tap(text["next"])
    tap(text["lets_go"])
    with Ride():
        tap(text["start"])
        time.sleep(30)
        tap(text["stop"])
        time.sleep(5)
    # The result of the ride, and from there back to the start page.
    tap(text["done"])
    found = find(text["start"])
    crashes = adb("logcat", "-d", "-b", "crash").decode(errors="replace")
    running = subprocess.run(["adb", "shell", "pidof", APP], capture_output=True).stdout.strip()
    if APP in crashes or not running or found is None:
        raise SystemExit(f"The app crashed or got stuck:\n{crashes}")
    print("The signed app starts, measures a ride and shows its result.")


if __name__ == "__main__":
    main(*sys.argv[1:])
