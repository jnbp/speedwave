#!/usr/bin/env python3
"""Takes pictures of the pages that no store picture shows, in German, to look a change over.

    python3 tools/store/look.py phone|watch <staging APK> <output folder>

The small watch is in English. ONLY_TILE=true takes only the tile, in both languages.
"""
import math
import os
import re
import sys
import time

import rides
from screenshots import APP, Ride, adb, find, open_app, prepare, press, save, seed, shell, strings, tap


class Track(Ride):
    """Rides along given points, over and over: (second, metres east, metres north, height, speed)."""

    def __init__(self, points, fast=1):
        super().__init__()
        self.points = points
        self.fast = fast

    def run(self):
        begin = time.time()
        while not self.over.is_set():
            now = time.time()
            at = min(int((now - begin) * self.fast), len(self.points) - 1)
            _, east, north, height, speed = self.points[at]
            lat = rides.LAT + north / 111_195
            lon = rides.LON + east / (111_195 * math.cos(math.radians(rides.LAT)))
            # The emulator has an air pressure sensor, which stands still by itself.
            adb("emu", "sensor", "set", "pressure", f"{1013.25 * (1 - height / 44330) ** 5.255:.3f}", must=False)
            adb("emu", "geo", "fix", f"{lon:.7f}", f"{lat:.7f}", f"{height:.1f}", "9", f"{speed * 3.6 / 1.852:.2f}", must=False)
            time.sleep(max(0.0, 1 - (time.time() - now)))


def sprints():
    points, north = [], 0.0
    for second in range(400):
        part = second % 24
        speed = 0.0 if part < 6 else min(9.5, (part - 6) * (1.15 + 0.1 * (second // 24))) if part < 17 else max(0.0, 9 - (part - 17) * 2.2)
        north += speed
        points.append((second, 0.0, north, 48.0, speed))
    return points


def descents():
    points, second, north, height = [], 0, 0.0, 400.0
    for top in (9, 12, 10, 13, 11):
        for seconds, speed, climb in ((8, 0, 0), (34, top, -2.0), (8, 0, 0), (34, 5, 2.0)):
            for i in range(seconds):
                now = min(speed, i * 2.5)
                north += now
                height += climb
                points.append((second, 0.0, north, height, now))
                second += 1
    return points


def size():
    return tuple(map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1]))


def try_(what, *args):
    """One page that cannot be reached must not cost the others."""
    try:
        what(*args)
    except SystemExit as e:
        print("MISSED", what.__name__, args[:1], str(e)[:300], flush=True)
        save(OUT, f"look_missed_{what.__name__}_{int(time.time()) % 10000}")


OUT = "raw/de-DE"


def library():
    more = [
        rides.made_of("look-1", 0, 9, "snow", "descents;8.33;1", rides.day_of_descents()),
        rides.made_of("look-2", 1, 12, "skateboard", "laps;8.33;0", rides.laps()),
        rides.made_of("look-3", 2, 12, "bike", "sprint;8.33;0", sprints()),
    ]
    owner = shell(f"stat -c %U /data/data/{APP}").strip()
    for name, data in more:
        shell(f"cat > /data/data/{APP}/files/sessions/{name}", input=data)
    shell(f"chown -R {owner}:{owner} /data/data/{APP}/files")


def phone(apk):
    adb("root")
    adb("wait-for-device")
    shell("settings put global hide_error_dialogs 1")
    time.sleep(40)
    text = strings("app", "values-de")
    prepare(apk, OUT, "de-DE")
    # As on a real phone: things move.
    shell("settings put global animator_duration_scale 1; settings put global transition_animation_scale 1; cmd uimode night no")
    width, height = size()

    def intro():
        open_app(".MainActivity", text["skip"])
        spot = find(text["next"])
        for page in range(1, 6):
            time.sleep(1.5)
            save(OUT, f"look_intro_{page}")
            press(spot)
        time.sleep(2)
        save(OUT, "look_home_empty")

    def pages():
        seed({"profile": "bike", "voice": "middle"})
        library()
        open_app(".MainActivity", text["start"])
        save(OUT, "look_home")
        wheel = (width // 2, int(height * 0.79))
        # Halfway between two choices, the finger still on the wheel.
        shell(f"input motionevent DOWN {int(width * .7)} {wheel[1]}")
        for part in (.64, .56, .48, .39):
            shell(f"input motionevent MOVE {int(width * part)} {wheel[1]}")
        time.sleep(1)
        save(OUT, "look_home_turning")
        shell(f"input motionevent UP {int(width * .39)} {wheel[1]}")
        time.sleep(1.5)
        save(OUT, "look_home_turned")
        for _ in range(4):
            shell(f"input swipe {int(width * .85)} {wheel[1]} {int(width * .15)} {wheel[1]} 250")
            time.sleep(1)
        time.sleep(1.5)
        save(OUT, "look_home_day")
        for _ in range(4):
            shell(f"input swipe {int(width * .15)} {wheel[1]} {int(width * .85)} {wheel[1]} 250")
            time.sleep(1)
        tap(text["settings"])
        time.sleep(1)
        save(OUT, "look_settings_1")
        for name, page in (("vibration", "vibration"), ("voice", "voice"), ("whole_day", "day")):
            tap(text[name])
            time.sleep(1.5)
            save(OUT, f"look_{page}")
            if page == "day":
                shell(f"input swipe {int(width * .7)} {int(height * .3)} {int(width * .86)} {int(height * .45)} 600")
                time.sleep(1)
                save(OUT, "look_day_night")
            if page == "vibration":
                shell(f"input swipe {int(width * .5)} {int(height * .62)} {int(width * .5)} {int(height * .2)} 300")
                time.sleep(1)
                save(OUT, "look_vibration_2")
            # Halfway back: the page below shows.
            shell(f"input motionevent DOWN 2 {height // 2}")
            for x in (30, 90, 170, 260):
                shell(f"input motionevent MOVE {x} {height // 2}")
            save(OUT, f"look_back_{page}")
            shell(f"input motionevent UP 300 {height // 2}")
            time.sleep(1)
        for i in range(2, 6):
            shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .25)} 300")
            time.sleep(1)
            save(OUT, f"look_settings_{i}")
        shell(f"input swipe {width // 2} {int(height * .25)} {width // 2} {int(height * .9)} 150")
        shell(f"input swipe {width // 2} {int(height * .25)} {width // 2} {int(height * .9)} 150")
        shell(f"input swipe {width // 2} {int(height * .25)} {width // 2} {int(height * .9)} 150")
        time.sleep(1)
        for name in ("mode", "duration_setting", "row_lock", "row_stop"):
            tap(text[name])
            time.sleep(1.5)
            save(OUT, f"look_sheet_{name}")
            shell("input keyevent KEYCODE_BACK")
            time.sleep(1)
        shell("cmd uimode night yes")
        time.sleep(3)
        save(OUT, "look_settings_night")
        shell("cmd uimode night no")
        time.sleep(2)

    def results():
        open_app(".MainActivity", text["start"])
        for i, name in enumerate(("day", "laps", "sprints")):
            shell(f"input tap {width // 2} {int(height * (0.17 + 0.085 * i))}")
            time.sleep(4)
            save(OUT, f"look_result_{name}")
            shell(f"input swipe {width // 2} {int(height * .8)} {width // 2} {int(height * .3)} 300")
            time.sleep(1)
            save(OUT, f"look_result_{name}_2")
            shell("input keyevent KEYCODE_BACK")
            time.sleep(1.5)

    def map_():
        open_app(".MainActivity", text["start"])
        shell(f"input tap {width // 2} {int(height * 0.255)}")
        time.sleep(3)
        tap(text["view_map"])
        time.sleep(20)
        save(OUT, "look_map")

    def live(mode, track, seconds):
        seed({"profile": "none", "mode": mode, "sprint": "30", "voice": "middle", "limitMin": "1440" if mode == "descents" else "0"})
        open_app(".MainActivity", text["start"])
        with track:
            tap(text["start"])
            time.sleep(4)
            stop = find(text["stop"])
            time.sleep(seconds)
            save(OUT, f"look_live_{mode}")
            if mode == "all":
                shell("cmd statusbar expand-notifications")
                time.sleep(3)
                save(OUT, "look_notice")
                shell("cmd statusbar collapse")
                shell("input keyevent KEYCODE_HOME")
                time.sleep(4)
                save(OUT, "look_chip")
                shell(f"am start -n {APP}/.MainActivity")
                time.sleep(3)
                spot = find(text["lock"], tries=6)
                if spot:
                    press(spot)
                    shell(f"input tap {width // 2} {height // 2}")
                    time.sleep(0.6)
                    save(OUT, "look_locked")
                shell("input keyevent KEYCODE_SLEEP")
                time.sleep(3)
                shell("input keyevent KEYCODE_WAKEUP")
                time.sleep(3)
                save(OUT, "look_lockscreen")
                shell("wm dismiss-keyguard")
                shell(f"am force-stop {APP}; rm -rf /data/data/{APP}/no_backup/open")
                return
            press(stop)
            time.sleep(5)
            save(OUT, f"look_after_{mode}")
        shell(f"am force-stop {APP}")

    try_(intro)
    try_(pages)
    try_(results)
    try_(map_)
    try_(live, "descents", Track(descents()), 150)
    try_(live, "laps", Track(rides.laps()), 140)
    try_(live, "sprint", Track(sprints()), 85)
    try_(live, "all", Ride(), 45)


def watch(apk, language="de-DE"):
    shell("dumpsys battery unplug; settings put system screen_off_timeout 1800000; settings put global hide_error_dialogs 1", must=False)
    time.sleep(40)
    text = strings("wear", "values-de" if language == "de-DE" else "values")
    prepare(apk, OUT, language)
    shell("settings put global animator_duration_scale 1", must=False)
    width, height = size()

    def turn(by, times=1):
        for _ in range(times):
            shell(f"input rotaryencoder scroll --axis SCROLL,{by}", must=False)
            time.sleep(0.25)

    def up():
        shell(f"input swipe {width // 2} {int(height * .62)} {width // 2} {int(height * .08)} 400")
        time.sleep(2)

    def intro():
        open_app(".wear.MainActivity", text["next"])
        for page in range(1, 4):
            save(OUT, f"look_intro_{page}")
            if page < 3:
                tap(text["next"])
        tap(text["lets_go"])
        time.sleep(2)
        save(OUT, "look_start")

    def start():
        open_app(".wear.MainActivity", text["start"])
        turn(-1, 3)
        time.sleep(1)
        save(OUT, "look_start_turned")
        for _ in range(12):
            shell(f"input tap {int(width * .85)} {int(height * .4)}")
            time.sleep(0.3)
        time.sleep(1.5)
        save(OUT, "look_start_day")
        shell(f"input tap {width // 2} {int(height * .36)}")
        time.sleep(2)
        save(OUT, "look_day")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        # Back to an open end.
        for _ in range(12):
            shell(f"input tap {int(width * .15)} {int(height * .4)}")
            time.sleep(0.3)
        time.sleep(1.5)
        up()
        save(OUT, "look_start_2")
        tap(text["settings"])
        time.sleep(1)
        save(OUT, "look_settings")

    def setting(name, page):
        for _ in range(14):
            spot = find(text[name], tries=1)
            if spot and height * .15 < spot[1] < height * .85:
                break
            shell(f"input swipe {width // 2} {int(height * .6)} {width // 2} {int(height * .35)} 400")
            time.sleep(1)
        if not spot:
            raise SystemExit(f"Not on screen: {name}")
        press(spot)
        time.sleep(1)
        save(OUT, f"look_{page}")

    def deeper(name, page):
        tap(text[name])
        time.sleep(1.2)
        save(OUT, f"look_{page}")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)
        shell("input keyevent KEYCODE_BACK")
        time.sleep(1)

    def live(mode, taps, track, seconds):
        # The modes are tapped through on the start page.
        open_app(".wear.MainActivity", text["start"])
        # One tap goes on to the next mode.
        for _ in range(taps):
            shell(f"input tap {width // 2} {int(height * .655)}")
            time.sleep(1)
        save(OUT, f"look_start_{mode}")
        with track:
            tap(text["start"])
            time.sleep(seconds)
            save(OUT, f"look_live_{mode}")
            if mode == "all":
                turn(-1)
                time.sleep(1.5)
                save(OUT, "look_live_crown")
                for _ in range(4):
                    up()
                save(OUT, "look_live_last")
                tap(text["lock"])
                time.sleep(1)
                shell(f"input tap {width // 2} {height // 2}")
                time.sleep(0.4)
                save(OUT, "look_locked")
                turn(-4)
                time.sleep(1)
                save(OUT, "look_unlocked")
            # The button at the foot.
            shell(f"input tap {width // 2} {int(height * .9)}")
            time.sleep(4)
            save(OUT, f"look_after_{mode}")
        shell(f"am force-stop {APP}")

    def wheel():
        """The wheel for a number, and the page that asks for the location."""
        open_app(".wear.MainActivity", text["start"])
        up()
        tap(text["settings"])
        setting("sprint_target" if find(text["sprint_target"], tries=1) else "warn", "wheel")

    def denied():
        shell(f"am force-stop {APP}; pm revoke {APP} android.permission.ACCESS_FINE_LOCATION; pm revoke {APP} android.permission.ACCESS_COARSE_LOCATION")
        open_app(".wear.MainActivity", text["start"])
        tap(text["start"])
        time.sleep(3)
        save(OUT, "look_permission")
        shell("input keyevent KEYCODE_BACK")
        time.sleep(2)
        save(OUT, "look_denied")

    try_(intro)

    def settings():
        open_app(".wear.MainActivity", text["start"])
        up()
        tap(text["settings"])

    try_(settings)
    try_(setting, "vibration", "vibration_list")
    try_(deeper, "buzz_strength", "vibration")
    try_(setting, "voice", "voice_list")
    try_(live, "all", 0, Ride(), 45)
    try_(start)
    try_(live, "descents", 1, Track(descents()), 150)
    try_(live, "laps", 1, Track(rides.laps()), 140)
    try_(live, "sprint", 1, Track(sprints()), 85)
    try_(wheel)
    try_(denied)


def tile(apk, folder):
    """The tile after a ride, in both languages: the picture shown when somebody adds it."""
    shell("dumpsys battery unplug; settings put system screen_off_timeout 1800000; settings put global hide_error_dialogs 1", must=False)
    time.sleep(40)
    debug = "am broadcast -a com.google.android.wearable.app.DEBUG_SURFACE --es operation"
    part = f"--ecn component {APP}/.wear.SpeedTile"
    for language, values in (("en-US", "values"), ("de-DE", "values-de")):
        out = os.path.join(folder, language)
        prepare(apk, out, language)
        text = strings("wear", values)
        open_app(".wear.MainActivity", text["next"])
        tap(text["next"])
        tap(text["next"])
        tap(text["lets_go"])
        with Ride():
            tap(text["start"])
            time.sleep(45)
            width, height = size()
            shell(f"input tap {width // 2} {int(height * .9)}")
            time.sleep(5)
        shell("input keyevent KEYCODE_HOME")
        print(shell(f"{debug} add-tile {part}", must=False))
        time.sleep(8)
        for i in range(4):
            print(shell(f"{debug.replace('DEBUG_SURFACE', 'DEBUG_SYSUI')} show-tile --ei index 0", must=False))
            time.sleep(10)
            save(out, f"look_tile_{i}")


if __name__ == "__main__":
    small = sys.argv[1] == "watch-small"
    OUT = os.path.join(sys.argv[3], "en-US" if small else "de-DE")
    if os.environ.get("ONLY_TILE") == "true":
        tile(sys.argv[2], sys.argv[3])
    elif small:
        watch(sys.argv[2], "en-US")
    else:
        {"phone": phone, "watch": watch}[sys.argv[1]](sys.argv[2])
