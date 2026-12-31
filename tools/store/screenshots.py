#!/usr/bin/env python3
"""Takes the store pictures of the phone or watch app on a running emulator, in English and German.

    python3 tools/store/screenshots.py phone|watch <staging APK> <output folder>

A made-up ride comes through the emulator's GPS, so the pictures show the real app at work.
"""
import math
import os
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET

import rides

APP = "io.github.jnbp.speedwave"
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
LOCALES = {"en-US": "values", "de-DE": "values-de"}


def adb(*args, must=True, **options):
    result = subprocess.run(["adb", *args], capture_output=True, timeout=180, **options)
    if must and result.returncode:
        raise SystemExit(f"adb {args[:3]}: {result.stderr.decode(errors='replace')[:800]}")
    return result.stdout


def shell(command, **options):
    return adb("shell", command, **options).decode(errors="replace")


def strings(module, folder):
    found = {}
    for part in ("shared", module):
        tree = ET.parse(os.path.join(ROOT, part, "src", "main", "res", folder, "strings.xml"))
        found.update({e.get("name"): (e.text or "").replace("\\'", "'") for e in tree.getroot()})
    return found


def find(text, tries=25):
    """The middle of the first element with this text or description, or None."""
    for _ in range(tries):
        # Gone first: while the screen moves, a dump can fail and would leave the old one behind.
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", must=False)
        try:
            for node in ET.fromstring(shell("cat /sdcard/ui.xml", must=False)).iter("node"):
                if text in (node.get("text"), node.get("content-desc")):
                    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
                    return (left + right) // 2, (top + bottom) // 2
        except ET.ParseError:
            pass
        time.sleep(1)
    return None


def press(spot):
    shell(f"input tap {spot[0]} {spot[1]}")
    time.sleep(1.5)


def tap(text):
    spot = find(text)
    if spot is None:
        print(shell("cat /sdcard/ui.xml", must=False)[:4000])
        raise SystemExit(f"Not on screen: {text}")
    press(spot)


class Ride:
    """Rides on while the pictures are taken: a steady pace with one sprint near the start and, with [rest], one stop."""

    def __init__(self, rest=True):
        self.rest = rest
        self.over = threading.Event()
        self.thread = threading.Thread(target=self.run, daemon=True)

    def run(self):
        begin = last = time.time()
        way = 0.0
        while not self.over.is_set():
            now = time.time()
            t = now - begin
            kmh = min(1.0, t / 14) * (26 + 5 * math.sin(t / 11) + 1.5 * math.sin(t / 3.1)) + 13 * math.exp(-(((t - 34) / 9) ** 2))
            if self.rest and 58 <= t < 84:
                kmh = 0.0
            elif self.rest and t >= 84:
                kmh *= min(1.0, (t - 84) / 12)
            way += kmh / 3.6 * (now - last)
            last = now
            lat, lon = rides.place(way)
            # Longitude, latitude, altitude, satellites, speed in knots.
            adb("emu", "geo", "fix", f"{lon:.7f}", f"{lat:.7f}", "48", "9", f"{kmh / 1.852:.2f}", must=False)
            time.sleep(max(0.0, 1 - (time.time() - now)))

    def __enter__(self):
        self.thread.start()

    def __exit__(self, *_):
        self.over.set()
        self.thread.join(10)


def save(folder, name):
    with open(os.path.join(folder, name + ".png"), "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))
    print(folder, name, flush=True)


def prepare(apk, folder, locale):
    os.makedirs(folder, exist_ok=True)
    shell(f"pm clear {APP}", must=False)
    adb("install", "-r", "-g", apk)
    shell(f"cmd locale set-app-locales {APP} --locales {locale}")


def seed(settings):
    """Puts the rides and settings where the app keeps them; needs an image that allows root."""
    owner = shell(f"stat -c %U /data/data/{APP}").strip()
    home = f"/data/data/{APP}/files"
    shell(f"mkdir -p {home}/sessions")
    for name, data in rides.library():
        shell(f"cat > {home}/sessions/{name}", input=data)
    shell(f"cat > {home}/settings.txt", input="\n".join(f"{k}\t1\t{v}" for k, v in sorted(settings.items())).encode())
    # The introduction has been seen, and a backup was made last night.
    shell(f"mkdir -p {home}/../shared_prefs")
    night = int(time.mktime(time.localtime()[:3] + (3, 12, 0, 0, 0, -1))) * 1000
    notes = f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><boolean name=\"intro_seen\" value=\"true\" /><long name=\"backup_ms\" value=\"{night}\" /></map>\n"
    shell(f"cat > {home}/../shared_prefs/device.xml", input=notes.encode())
    shell(f"chown -R {owner}:{owner} {home} {home}/../shared_prefs && restorecon -R {home} {home}/../shared_prefs")


def open_app(activity, sign):
    """Starts the app anew until [sign] is on the screen: a young emulator likes to put windows of its own on top."""
    for _ in range(6):
        shell(f"am force-stop {APP}")
        shell("input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard", must=False)
        shell(f"am start -W -n {APP}/{activity}")
        time.sleep(8)
        if find(sign, tries=3):
            return
        shell("input keyevent KEYCODE_BACK")
        time.sleep(10)
    seen = re.findall(r'(?:text|content-desc)="([^"]+)"', shell("cat /sdcard/ui.xml", must=False))
    log = shell("logcat -d -b crash", must=False).splitlines()
    crash = "\n".join([line for line in log if "Caused by" in line or "FATAL" in line][-8:] + log[-12:])
    raise SystemExit(f"The app does not show: {sign}\nOn screen: {seen}\n{crash}")


def phone(apk, out):
    adb("root")
    adb("wait-for-device")
    shell("settings put global hide_error_dialogs 1")
    time.sleep(40)
    shell("settings put global sysui_demo_allowed 1")
    for locale, values in LOCALES.items():
        text = strings("app", values)
        folder = os.path.join(out, locale)
        prepare(apk, folder, locale)
        shell("cmd uimode night no")
        open_app(".MainActivity", text["skip"])
        for page in range(1, 6):
            save(folder, f"look_intro_{page}")
            tap(text["next"] if page < 5 else text["lets_go"])
        shell(f"am force-stop {APP}")
        # A tidy status bar. Again for every language: a change of the network brings back the real one.
        for command in ("enter", "battery -e level 100 -e plugged false", "network -e wifi show -e level 4 -e mobile hide", "notifications -e visible false", "clock -e hhmm 1008", "status -e location hide"):
            shell(f"am broadcast -a com.android.systemui.demo -e command {command}")
        seed({"profile": "bike"})
        shell("cmd uimode night no")
        open_app(".MainActivity", text["start"])
        save(folder, "5_history")
        with Ride():
            tap(text["start"])
            time.sleep(100)
            save(folder, "1_dial")
            # Found once: they stay where they are.
            spots = {name: find(text[name]) for name in ("view_dial", "view_curve", "stop")}
            if None in spots.values():
                raise SystemExit(f"Not on screen: {spots}")
            press(spots["view_curve"])
            time.sleep(2)
            save(folder, "2_curve")
            shell("cmd uimode night yes")
            time.sleep(4)
            press(spots["view_dial"])
            time.sleep(2)
            save(folder, "6_dark")
            shell("cmd uimode night no")
            time.sleep(4)
            press(spots["stop"])
            time.sleep(5)
        tap(text["done"])
        # The newest seeded ride: the row carries its distance, so the place counts, not a text.
        width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
        shell(f"input tap {width // 2} {int(height * 0.29)}")
        time.sleep(4)
        save(folder, "4_result")
        tap(text["view_map"])
        time.sleep(20)
        save(folder, "3_map")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        tap(text["review"])
        time.sleep(3)
        save(folder, "7_review")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        tap(text["settings"])
        for _ in range(9):
            shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .2)} 200")
        time.sleep(1)
        save(folder, "look_settings")


def watch(apk, out):
    # Off the charger, or its screen covers the app.
    shell("dumpsys battery unplug; settings put system screen_off_timeout 1800000; settings put global hide_error_dialogs 1", must=False)
    time.sleep(40)
    for locale, values in LOCALES.items():
        text = strings("wear", values)
        folder = os.path.join(out, locale)
        prepare(apk, folder, locale)
        open_app(".wear.MainActivity", text["next"])
        save(folder, "look_intro")
        tap(text["next"])
        tap(text["next"])
        tap(text["lets_go"])
        width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])

        def next_page():
            shell(f"input swipe {width // 2} {int(height * .62)} {width // 2} {int(height * .08)} 500")
            time.sleep(4)

        with Ride():
            tap(text["start"])
            time.sleep(100)
            for name in ("1_dial", "2_number", "3_curve", "4_map"):
                save(folder, name)
                next_page()
            shell(f"am force-stop {APP}")


if __name__ == "__main__":
    {"phone": phone, "watch": watch}[sys.argv[1]](*sys.argv[2:])
