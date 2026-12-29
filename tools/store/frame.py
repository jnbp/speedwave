#!/usr/bin/env python3
"""Turns the raw screenshots into the pictures for Google Play, the README and the website.

    python3 tools/store/frame.py <folder with phone/ and watch/ of screenshots.py>

Phone pictures for Google Play get a caption above the whole phone, 1080 x 1920 pixels. The pictures
of the watch stay as they are, as Google Play asks for. Needs Chrome and Pillow.
"""
import os
import shutil
import sys
from html import escape

from PIL import Image, ImageDraw

from art import METADATA, ROOT, shot

# Name: English, German, background, text
CAPTIONS = {
    "1_dial": ("Your speed at a glance", "Dein Tempo auf einen Blick", "#E4D7F5", "#2A1B42"),
    "2_curve": ("Race your fastest run", "Fahr gegen deine schnellste Fahrt", "#F8DACF", "#4A2115"),
    "3_map": ("See where you rode", "Sieh, wo du unterwegs warst", "#D3E9D6", "#12361B"),
    "4_result": ("Every run, side by side", "Alle Fahrten im Vergleich", "#D5E3FA", "#12305A"),
    "5_history": ("All your rides in one place", "Alle Messungen an einem Ort", "#E4D7F5", "#2A1B42"),
    "6_dark": ("Easy on the eyes at night", "Nachts angenehm dunkel", "#241833", "#F3ECFB"),
    "7_review": ("Look back on your year", "Blick zurück auf dein Jahr", "#F8DACF", "#4A2115"),
}
WATCH = ("1_dial", "2_number", "3_curve", "4_map")


def play(raw, metadata):
    for index, locale in enumerate(("en-US", "de-DE")):
        target = os.path.join(metadata, locale, "images", "phoneScreenshots")
        for name, (*captions, back, ink) in CAPTIONS.items():
            picture = os.path.abspath(os.path.join(raw, "phone", locale, name + ".png"))
            shot(
                f'<div style="height: 330px; padding: 0 80px; display: flex; align-items: center; justify-content: center; text-align: center; color: {ink}; font-size: 84px; line-height: 1.06; letter-spacing: -2.4px; font-weight: 650; text-wrap: balance">{escape(captions[index])}</div>'
                f'<img src="file://{picture}" style="display: block; width: 652px; margin: 0 auto; border-radius: 64px; border: 13px solid #1E1928; box-shadow: 0 30px 70px rgba(20, 10, 40, .28)">',
                1080, 1920, os.path.join(target, name + ".png"), back,
            )
        target = os.path.join(metadata, locale, "images", "wearScreenshots")
        os.makedirs(target, exist_ok=True)
        for name in WATCH:
            shutil.copy(os.path.join(raw, "watch", locale, name + ".png"), target)


def round_picture(path, size):
    """A picture of the watch as one sees it: round, with a dark rim."""
    big = Image.open(path).convert("RGB").resize((size * 2, size * 2))
    edge = size // 14 * 2
    out = Image.new("RGBA", (size * 2 + edge * 2,) * 2, (0, 0, 0, 0))
    ImageDraw.Draw(out).ellipse((0, 0, out.width - 1, out.height - 1), fill="#2C2733")
    mask = Image.new("L", big.size, 0)
    ImageDraw.Draw(mask).ellipse((0, 0, big.width - 1, big.height - 1), fill=255)
    out.paste(big, (edge, edge), mask)
    return out.resize((out.width // 2, out.height // 2), Image.LANCZOS)


def pages(raw):
    """Smaller pictures for the README and the website."""
    for locale, short in (("en-US", "en"), ("de-DE", "de")):
        for name in CAPTIONS:
            picture = Image.open(os.path.join(raw, "phone", locale, name + ".png")).convert("RGB")
            picture.thumbnail((540, 1200), Image.LANCZOS)
            os.makedirs(os.path.join(ROOT, "web", "img"), exist_ok=True)
            picture.save(os.path.join(ROOT, "web", "img", f"{name}-{short}.webp"), quality=86)
            if short == "en":
                os.makedirs(os.path.join(ROOT, "docs", "images", "app"), exist_ok=True)
                picture.save(os.path.join(ROOT, "docs", "images", "app", name + ".png"), optimize=True)
        for name in WATCH:
            picture = round_picture(os.path.join(raw, "watch", locale, name + ".png"), 340)
            picture.save(os.path.join(ROOT, "web", "img", f"watch_{name}-{short}.webp"), quality=88)
            if short == "en":
                picture.save(os.path.join(ROOT, "docs", "images", "app", f"watch_{name}.png"), optimize=True)


def readme():
    """Puts the pictures where the README has its marks."""
    path = os.path.join(ROOT, "README.md")
    with open(path, encoding="utf-8") as f:
        text = f.read()
    cell = lambda name, width, alt: f'<td align="center"><img src="docs/images/app/{name}.png" width="{width}" alt="{alt}"></td>'
    phone = "".join(cell(n, 190, CAPTIONS[n][0]) for n in ("1_dial", "2_curve", "3_map", "4_result"))
    watch = "".join(cell("watch_" + n, 190, n[2:].capitalize() + " on the watch") for n in WATCH)
    table = f"<!-- pictures -->\n<table>\n<tr>{phone}</tr>\n<tr>{watch}</tr>\n</table>\n<!-- /pictures -->"
    before, rest = text.split("<!-- pictures -->")
    with open(path, "w", encoding="utf-8") as f:
        f.write(before + table + rest.split("<!-- /pictures -->")[1])


if __name__ == "__main__":
    readme()
    play(sys.argv[1], METADATA)
    pages(sys.argv[1])
