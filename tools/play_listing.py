#!/usr/bin/env python3
"""Puts the store entry in fastlane/metadata/android on Google Play: texts, icon, feature graphic and
screenshots of phone and watch, in every language there.

    PLAY_SERVICE_ACCOUNT_JSON=... python3 tools/play_listing.py --package io.github.jnbp.speedwave

Everything is one edit: it arrives as a whole or not at all. The change is kept back from review
wherever Google Play allows that; if it would go to review by itself, nothing is changed unless
--send says so. Used by .github/workflows/listing.yml.
"""
import argparse
import json
import os
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

from play_release import API, ROOT, TOKEN_URL, _request, _sign, jwt_unsigned

UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/"
LIMITS = {"title": 30, "short_description": 80, "full_description": 4000}
FIELDS = {"title": "title", "short_description": "shortDescription", "full_description": "fullDescription"}


def read_listing(metadata, locale):
    """The texts of one language, checked against the limits of Google Play."""
    out = {"language": locale}
    for name, limit in LIMITS.items():
        with open(os.path.join(metadata, locale, name + ".txt"), encoding="utf-8") as f:
            text = f.read().strip()
        if not text or len(text) > limit:
            raise ValueError(f"{locale}/{name}.txt has {len(text)} characters, allowed are 1 to {limit}")
        out[FIELDS[name]] = text
    return out


def read_images(metadata, locale):
    """{image type: [files in their order]} of one language."""
    folder = os.path.join(metadata, locale, "images")
    out = {kind: [os.path.join(folder, kind + ".png")] for kind in ("icon", "featureGraphic")}
    for kind in ("phoneScreenshots", "wearScreenshots"):
        files = sorted(f for f in os.listdir(os.path.join(folder, kind)) if f.endswith(".png"))
        if not 2 <= len(files) <= 8:
            raise ValueError(f"{locale}/{kind} holds {len(files)} pictures, allowed are 2 to 8")
        out[kind] = [os.path.join(folder, kind, f) for f in files]
    return out


def send_file(url, token, path):
    with open(path, "rb") as f:
        request = urllib.request.Request(url, data=f.read(), method="POST", headers={"Authorization": "Bearer " + token, "Content-Type": "image/png"})
    try:
        with urllib.request.urlopen(request, timeout=120) as answer:
            answer.read()
    except urllib.error.HTTPError as e:
        raise RuntimeError(f"{os.path.basename(path)}: HTTP {e.code}: {e.read().decode('utf-8', 'replace')[:500]}") from None


def main():
    parser = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    parser.add_argument("--package", required=True)
    parser.add_argument("--metadata", default=os.path.join(ROOT, "fastlane", "metadata", "android"))
    parser.add_argument("--send", action="store_true", help="also when the change goes to review by itself")
    args = parser.parse_args()
    locales = sorted(d for d in os.listdir(args.metadata) if os.path.isdir(os.path.join(args.metadata, d)))
    entries = {locale: (read_listing(args.metadata, locale), read_images(args.metadata, locale)) for locale in locales}

    account = json.loads(os.environ["PLAY_SERVICE_ACCOUNT_JSON"])
    unsigned = jwt_unsigned(account["client_email"], int(time.time()))
    token = _request(TOKEN_URL, method="POST", form=True, data={
        "grant_type": "urn:ietf:params:oauth:grant-type:jwt-bearer", "assertion": unsigned + "." + _sign(unsigned, account["private_key"])})["access_token"]
    package = urllib.parse.quote(args.package)
    edit = _request(f"{API}{package}/edits", token, method="POST", data={})["id"]
    base = f"{API}{package}/edits/{edit}"
    try:
        for locale, (texts, images) in entries.items():
            _request(f"{base}/listings/{locale}", token, method="PUT", data=texts)
            for kind, files in images.items():
                _request(f"{base}/listings/{locale}/{kind}", token, method="DELETE")
                for path in files:
                    send_file(f"{UPLOAD}{package}/edits/{edit}/listings/{locale}/{kind}?uploadType=media", token, path)
                print(f"{locale} {kind}: {len(files)}")
        try:
            _request(f"{base}:commit?changesNotSentForReview=true", token, method="POST")
            print("Saved. Not sent for review.")
        except RuntimeError as e:
            if "changesNotSentForReview" not in str(e):
                raise
            if not args.send:
                raise RuntimeError("Google Play would send this change for review by itself. Start again with --send if that is wanted.\n" + str(e)) from None
            _request(f"{base}:commit", token, method="POST")
            print("Saved.")
    except Exception:
        try:
            _request(base, token, method="DELETE")
        except RuntimeError:
            pass  # An edit left open expires by itself.
        raise
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (RuntimeError, ValueError, OSError) as error:
        print(f"::error::{error}")
        sys.exit(1)
