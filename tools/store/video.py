#!/usr/bin/env python3
"""Films the phone app on a running emulator for the declaration of the foreground service in the Play Console.

    python3 tools/store/video.py <staging APK> <output folder>

First start with the two permissions, a measurement with a made-up ride, another app, the screen off
and on again, and stop from the notification. marks.json says what happens when, for the captions.
"""
import json
import os
import re
import subprocess
import sys
import time

from screenshots import APP, Ride, adb, find, open_app, press, shell, strings


def main(apk, out):
    os.makedirs(out, exist_ok=True)
    text = strings("app", "values")
    adb("root")
    adb("wait-for-device")
    shell("settings put global hide_error_dialogs 1; settings put system screen_off_timeout 1800000; settings put secure lock_screen_show_notifications 1")
    time.sleep(40)
    shell("cmd uimode night no")
    # Without -g: the film shows the app asking for its permissions.
    adb("install", "-r", apk)
    shell(f"pm clear {APP}")
    shell(f"cmd locale set-app-locales {APP} --locales en-US")
    open_app(".MainActivity", text["skip"])

    film = subprocess.Popen(["adb", "shell", "screenrecord --size 720x1600 --bit-rate 5000000 --time-limit 179 /sdcard/film.mp4"])
    time.sleep(2)
    begin = time.time()
    marks = []

    def mark(what):
        marks.append((round(time.time() - begin, 1), what))
        print(marks[-1], flush=True)

    def tap(*names):
        for _ in range(8):
            for name in names:
                spot = find(name, tries=1)
                if spot:
                    return press(spot)
        shell("screencap -p /sdcard/fail.png")
        adb("pull", "/sdcard/fail.png", os.path.join(out, "fail.png"), must=False)
        raise SystemExit(f"Not on screen: {names}\n{shell('cat /sdcard/ui.xml', must=False)[:3000]}")

    with Ride(rest=False):
        mark("intro")
        tap(text["next"])
        mark("permission")
        tap(text["allow"])
        tap("While using the app", "Only while using the app")
        tap("Allow")
        tap(text["next"])
        tap(text["next"])
        tap(text["lets_go"])
        mark("start")
        tap(text["start"])
        mark("live")
        time.sleep(12)
        mark("home")
        shell("input keyevent KEYCODE_HOME")
        time.sleep(4)
        shell("cmd statusbar expand-notifications")
        mark("notification")
        time.sleep(7)
        shell("cmd statusbar collapse")
        time.sleep(1)
        mark("off")
        shell("input keyevent KEYCODE_SLEEP")
        time.sleep(7)
        shell("input keyevent KEYCODE_WAKEUP")
        mark("on")
        time.sleep(5)
        shell("wm dismiss-keyguard")
        time.sleep(1)
        shell(f"am start -n {APP}/.MainActivity")
        mark("still")
        time.sleep(6)
        shell("input keyevent KEYCODE_HOME")
        time.sleep(1)
        shell("cmd statusbar expand-notifications")
        mark("stop")
        time.sleep(3)
        # By place: the notification changes all the time, so its elements cannot be read.
        width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
        press((width // 5, int(height * 0.381)))
        time.sleep(3)
        shell("cmd statusbar collapse")
        running = "isForeground=true" in shell(f"dumpsys activity services {APP}")
        mark("stopped")
        shell(f"am start -n {APP}/.MainActivity")
        time.sleep(6)
        mark("end")
    shell("pkill -INT screenrecord", must=False)
    film.wait(20)
    time.sleep(2)
    adb("pull", "/sdcard/film.mp4", os.path.join(out, "film.mp4"))
    with open(os.path.join(out, "marks.json"), "w") as f:
        json.dump(marks, f, indent=1)
    if running:
        raise SystemExit("Stop in the notification did not end the measurement")


if __name__ == "__main__":
    main(*sys.argv[1:])
