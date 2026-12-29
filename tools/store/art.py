#!/usr/bin/env python3
"""Draws the title picture of the README, the feature graphics for Google Play, the store icon and
the picture for shared links.

    python3 tools/store/art.py

Needs Chrome. The watch faces are drawn like the app draws them, in colours it takes from a wallpaper.
"""
import math
import os
import shutil
import subprocess
import tempfile

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
METADATA = os.path.join(ROOT, "fastlane", "metadata", "android")
FONT = os.path.join(ROOT, "shared", "src", "main", "res", "font", "archivo.ttf")
FACE = f'@font-face {{ font-family: Archivo; src: url("file://{FONT}"); font-weight: 100 900 }}'

# accent, dim, mark, text on the button
VIOLET = ("#D8C2FF", "#5C4A78", "#FFB59B", "#2B1452")
GREEN = ("#A8DAB0", "#3B5741", "#F2C46D", "#0E3818")
BLUE = ("#AECBFA", "#3E5272", "#FFB4AB", "#0B305F")
CORAL = ("#FFB8A3", "#77473B", "#F4DD8A", "#561F0F")


def shot(body, width, height, path, back="transparent"):
    """Photographs a piece of HTML."""
    os.makedirs(os.path.dirname(path), exist_ok=True)
    chrome = next(filter(None, map(shutil.which, ("google-chrome", "google-chrome-stable", "chromium"))))
    page = f'<!DOCTYPE html><meta charset="utf-8"><style>{FACE} body {{ margin: 0; width: {width}px; height: {height}px; overflow: hidden; background: {back}; font-family: Archivo }}</style>{body}'
    with tempfile.TemporaryDirectory() as folder:
        source = os.path.join(folder, "page.html")
        with open(source, "w", encoding="utf-8") as f:
            f.write(page)
        subprocess.run(
            [chrome, "--headless", "--no-sandbox", "--hide-scrollbars", "--allow-file-access-from-files", "--default-background-color=00000000",
             f"--window-size={width},{height}", "--virtual-time-budget=2000", f"--user-data-dir={folder}/profile", f"--screenshot={path}", f"file://{source}"],
            check=True, capture_output=True, timeout=120,
        )


def at(radius, degrees):
    angle = math.radians(degrees)
    return 100 + radius * math.sin(angle), 100 - radius * math.cos(angle)


def line(a, b, degrees, color, width):
    (x1, y1), (x2, y2) = at(a, degrees), at(b, degrees)
    return f'<line x1="{x1:.2f}" y1="{y1:.2f}" x2="{x2:.2f}" y2="{y2:.2f}" stroke="{color}" stroke-width="{width}" stroke-linecap="round"/>'


def arc(radius, a, b, color, width, extra=""):
    (x1, y1), (x2, y2) = at(radius, a), at(radius, b)
    return f'<path d="M{x1:.2f} {y1:.2f}A{radius} {radius} 0 {int(b - a > 180)} 1 {x2:.2f} {y2:.2f}" fill="none" stroke="{color}" stroke-width="{width}" stroke-linecap="round" {extra}/>'


def words(value, x, y, size, color="#FFF", weight=600, anchor="middle", spacing=0):
    return f'<text x="{x}" y="{y}" font-family="Archivo" font-size="{size}" font-weight="{weight}" fill="{color}" text-anchor="{anchor}" letter-spacing="{spacing}">{value}</text>'


def hills(points, base, tension=0.5):
    """A soft curve through the points, closed at the base."""
    d = f"M{points[0][0]} {base}L{points[0][0]} {points[0][1]}"
    for (x1, y1), (x2, y2) in zip(points, points[1:]):
        m = (x2 - x1) * tension
        d += f"C{x1 + m:.1f} {y1} {x2 - m:.1f} {y2} {x2} {y2}"
    return d + f"L{points[-1][0]} {base}Z"


RUN = [(24, 137), (38, 121), (50, 126), (66, 92), (78, 101), (98, 74), (114, 98), (128, 90), (146, 122), (160, 117), (176, 137)]


def rotating(p, speed, top):
    """The scale turns under a fixed mark."""
    accent, dim, mark, _ = p
    o = ""
    for i in range(0, 81):
        d = (i - speed) * 4.4
        if abs(d) > 116:
            continue
        big = i % 10 == 0
        o += line(84, 73 if big else 78, d, accent if d <= 0 else dim, 3.4 if big else 1.7)
        if big and 10 < abs(d) < 108:
            x, y = at(63, d)
            o += words(i, f"{x:.1f}", f"{y + 3.6:.1f}", 10, "#FFF", 450)
    return o + line(84, 70, (top - speed) * 4.4, mark, 4.4) + line(88, 69, 0, mark, 4) + words(speed, 100, 116, 52, spacing=-2)


def closed(p, speed, top, end=60):
    """One arc that fills up."""
    accent, dim, mark, _ = p
    angle = lambda v: -112 + 224 * v / end
    return arc(80, angle(speed) + 11, 112, dim, 11) + arc(80, -112, angle(speed), accent, 11) + line(83, 77, angle(top), mark, 4.4) + words(speed, 100, 118, 60, spacing=-2.5)


def needle(p, speed, top, end=120):
    accent, dim, mark, _ = p
    angle = lambda v: -112 + 224 * v / end
    o = ""
    for i in range(0, end + 1, 4):
        big = i % 20 == 0
        o += line(84, 73 if big else 78, angle(i), accent if i <= speed else dim, 3.4 if big else 1.7)
        if big:
            x, y = at(61, angle(i))
            o += words(i, f"{x:.1f}", f"{y + 3.6:.1f}", 10, "#FFF", 450)
    return o + line(84, 70, angle(top), mark, 4.4) + line(45, 82, angle(speed), mark, 5) + words(speed, 100, 119, 46, spacing=-2)


def curve(p, speed, top):
    """This run in front of the fastest one."""
    accent, dim, mark, _ = p
    front = [(24, 137), (40, 127), (56, 104), (70, 111), (90, 82), (102, 88)]
    return (f'<path d="{hills(RUN, 137)}" fill="{dim}"/><path d="{hills(front, 137)}" fill="{accent}"/><circle cx="102" cy="88" r="5.5" fill="{mark}" stroke="#000" stroke-width="2.5"/>'
            + words(speed, 100, 62, 44, spacing=-2))


def watch(face, p, size, speed, top, unit="km/h", stop="Stop", short="Max.", style=""):
    text = "" if face is curve else f'<text x="100" y="134" font-family="Archivo" font-size="10.5" font-weight="500" fill="#FFF" text-anchor="middle">{short} <tspan fill="{p[2]}">{top}</tspan> {unit}</text>'
    screen = face(p, speed, top) + text
    screen += f'<path d="M41 149Q100 144 159 149C155 176 129 193 100 193C71 193 45 176 41 149Z" fill="{p[0]}" stroke="{p[0]}" stroke-width="5" stroke-linejoin="round"/>' + words(stop, 100, 171, 15, p[3], 650)
    return (f'<svg width="{size}" height="{size}" viewBox="-14 -14 228 228" style="{style}"><rect x="207" y="84" width="8" height="32" rx="4" fill="#57505F"/>'
            f'<circle cx="100" cy="100" r="112" fill="#2C2733"/><circle cx="100" cy="100" r="111" fill="none" stroke="#5A5263" stroke-width="1.6"/><circle cx="100" cy="100" r="100" fill="#000"/>'
            f'<clipPath id="round"><circle cx="100" cy="100" r="99"/></clipPath><g clip-path="url(#round)">{screen}</g></svg>')


def logo(size, radius):
    """The app icon: a dial over a hill. The whole square is filled; Google Play rounds it itself."""
    ticks = "".join(
        f'<line x1="{54 + 31 * math.sin(math.radians(d)):.2f}" y1="{54 - 31 * math.cos(math.radians(d)):.2f}" x2="{54 + (20 if d == 0 else 23.5) * math.sin(math.radians(d)):.2f}" '
        f'y2="{54 - (20 if d == 0 else 23.5) * math.cos(math.radians(d)):.2f}" stroke="{"#FFC9B3" if d == 0 else "#F7F2FD" if d < 0 else "#A58BCB"}" stroke-width="{6.5 if d == 0 else 6}" stroke-linecap="round"/>'
        for d in range(-90, 91, 30))
    return (f'<svg width="{size}" height="{size}" viewBox="18 18 72 72" style="border-radius: {radius}px; display: block"><rect width="108" height="108" fill="#553A82"/>{ticks}'
            '<path fill="#F7F2FD" d="M10 91C36 90 42 50 54 50C66 50 72 90 98 91V108H10Z"/></svg>')


def ground(width, height, far, near):
    """Two hill lines along the lower edge, like the curve in the app."""
    a = [(0, .80), (.10, .72), (.20, .78), (.34, .55), (.46, .70), (.60, .60), (.74, .76), (.88, .62), (1, .72)]
    b = [(0, .93), (.14, .86), (.28, .92), (.42, .80), (.56, .90), (.72, .83), (.86, .93), (1, .87)]
    to = lambda row: [(round(x * width), round(y * height)) for x, y in row]
    return f'<svg width="{width}" height="{height}" style="position: absolute; inset: 0"><path d="{hills(to(a), height)}" fill="{far}"/><path d="{hills(to(b), height)}" fill="{near}"/></svg>'


SHADOW = "position: absolute; filter: drop-shadow(0 22px 30px rgba(28, 14, 50, .32));"


def hero(dark):
    ink, soft = ("#F3ECFB", "#C9BCD8") if dark else ("#2A1B42", "#5E4F73")
    back, far, near = ("#1B1326", "#2C1F40", "#3B2A57") if dark else ("#EFE7FA", "#DCCDF1", "#C6B1E6")
    return (f'<div style="position: relative; width: 1600px; height: 760px; background: {back}; border-radius: 48px; overflow: hidden">{ground(1600, 760, far, near)}'
            f'<div style="position: absolute; left: 88px; top: 150px; color: {ink}">{logo(108, 26)}'
            f'<div style="font-size: 104px; font-weight: 700; letter-spacing: -4px; line-height: 1; margin: 34px 0 20px">Speedwave</div>'
            f'<div style="font-size: 37px; line-height: 1.32; color: {soft}; font-weight: 450">Your speed, live on<br>phone and watch.</div></div>'
            + watch(curve, CORAL, 344, 24, 38, style=SHADOW + "left: 700px; top: 398px")
            + watch(needle, BLUE, 352, 87, 104, style=SHADOW + "left: 1150px; top: 384px")
            + watch(closed, GREEN, 346, 32, 44, style=SHADOW + "left: 1222px; top: 38px")
            + watch(rotating, VIOLET, 462, 47, 63, style=SHADOW + "left: 822px; top: 18px")
            + "</div>")


def feature(claim, stop, width=1024, height=500):
    return (f'<div style="position: relative; width: {width}px; height: {height}px">{ground(width, height, "#DCCDF1", "#C6B1E6")}'
            f'<div style="position: absolute; left: 58px; top: {height // 2 - 158}px; color: #2A1B42">{logo(76, 18)}'
            f'<div style="font-size: 70px; font-weight: 700; letter-spacing: -2.6px; line-height: 1; margin: 24px 0 14px">Speedwave</div>'
            f'<div style="font-size: 28px; line-height: 1.3; color: #5E4F73; font-weight: 450">{claim}</div></div>'
            + watch(closed, GREEN, 238, 32, 44, stop=stop, style=SHADOW + f"left: {width - 268}px; top: 20px")
            + watch(curve, CORAL, 238, 24, 38, stop=stop, style=SHADOW + f"left: {width - 292}px; top: {height - 252}px")
            + watch(rotating, VIOLET, 372, 47, 63, stop=stop, style=SHADOW + f"left: {width - 584}px; top: {height // 2 - 186}px") + "</div>")


if __name__ == "__main__":
    images = os.path.join(ROOT, "docs", "images")
    shot(hero(False), 1600, 760, os.path.join(images, "hero.png"))
    shot(hero(True), 1600, 760, os.path.join(images, "hero-dark.png"))
    for locale, claim, stop in (("en-US", "Your speed, live on<br>phone and watch.", "Stop"), ("de-DE", "Dein Tempo, live auf<br>Handy und Uhr.", "Stopp")):
        target = os.path.join(METADATA, locale, "images")
        shot(feature(claim, stop), 1024, 500, os.path.join(target, "featureGraphic.png"), "#EFE7FA")
        shot(logo(512, 0), 512, 512, os.path.join(target, "icon.png"))
    shot(feature("Your speed, live on<br>phone and watch.", "Stop", 1200, 630), 1200, 630, os.path.join(ROOT, "web", "img", "og.png"), "#EFE7FA")
    with open(os.path.join(ROOT, "web", "img", "icon.svg"), "w", encoding="utf-8") as f:
        f.write(logo(72, 16).replace("<svg ", '<svg xmlns="http://www.w3.org/2000/svg" ', 1))
