#!/usr/bin/env python3
"""Builds the pages of the website in web/ from the texts below, in German and English.

    python3 tools/site.py

The section with screenshots appears once tools/store/frame.py has put them into web/img.
"""
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
WEB = os.path.join(ROOT, "web")
SITE = "https://speedwave.bapo.me/"
CODE = "https://github.com/jnbp/speedwave"
UPDATED = ("30.12.2026", "30 December 2026")

SHOTS = [("1_dial", "Tacho", "Dial"), ("2_curve", "Verlauf", "Curve"), ("3_map", "Karte", "Map"), ("4_result", "Auswertung", "Result"), ("5_history", "Alle Messungen", "All rides"), ("6_dark", "Dunkel", "Dark"), ("7_review", "Rückblick", "Looking back")]
WATCH = [("1_dial", "Tacho auf der Uhr", "Dial on the watch"), ("2_number", "Zahl auf der Uhr", "Number on the watch"), ("3_curve", "Verlauf auf der Uhr", "Curve on the watch"), ("4_map", "Strecke auf der Uhr", "Route on the watch")]

HOME = {
    "de": dict(
        title="Speedwave: GPS-Tacho für Handy und Uhr", description="Sieh dein Tempo live auf Handy und Uhr. Android und Wear OS, kostenlos und Open Source, ohne Konto, Werbung und Tracking.",
        skip="Zum Inhalt springen", other="English", h1="Wie schnell bist du?",
        lead="Speedwave misst dein Tempo per GPS: auf dem Rad, auf dem Board, auf Ski, zu Fuß oder im Auto. Du siehst es live auf dem Handy und auf der Uhr.",
        soon="Bald bei Google Play", code="Code auf GitHub", push="Gas geben", hold="Gedrückt halten und beschleunigen", styles=("Drehskala", "Bogen", "Zeiger"), style_label="Art des Tachos", dial="Ein Tacho zum Ausprobieren",
        facts=[
            ("Vier Ansichten", "Tacho, große Zahl, Karte oder der Verlauf deiner Fahrt im Vergleich zu deiner schnellsten."),
            ("Handy und Uhr zusammen", "Auf der Uhr starten, auf dem Handy stoppen, oder andersherum. Jedes Gerät misst auch allein."),
            ("Ehrliche Werte", "Maximum, Durchschnitt mit und ohne Pausen, Strecke und Zeit. Ausreißer des GPS zählen nicht."),
            ("Jede Fahrt für sich", "Zwischen zwei Stopps liegt eine Fahrt mit eigenem Maximum. Beim Skifahren zählt der Lift nicht mit."),
            ("Endet von selbst", "Nach langem Stillstand fragt Speedwave nach und stoppt dann, oder nach einer Zeit, die du wählst."),
            ("Immer in Reichweite", "Widgets, Schnelleinstellungen, Kachel, Komplikationen, Live-Benachrichtigung und Always-on-Anzeige."),
        ], shots="So sieht es aus",
        private="Deine Fahrten gehören dir", private_text=[
            "Kein Konto, keine Werbung, kein Tracking. Deine Messungen bleiben auf deinen Geräten und in deinem eigenen Google-Backup. GPS läuft nur zwischen Start und Stopp.",
            "Speedwave ist Open Source unter der GPL-3.0. Läuft ab Android 12 und Wear OS 4, auf Deutsch und Englisch."],
        warning="GPS-Tempo kann etwas abweichen und ersetzt nicht den Tacho eines Fahrzeugs. Behalte die Straße im Blick.",
        releases="Versionen auf GitHub", imprint="Impressum", privacy="Datenschutz", source="Quellcode", map="Karten: OpenFreeMap © OpenMapTiles © OpenStreetMap-Mitwirkende",
    ),
    "en": dict(
        title="Speedwave: GPS speedometer for phone and watch", description="See your speed live on phone and watch. Android and Wear OS, free and open source, no account, no ads, no tracking.",
        skip="Skip to content", other="Deutsch", h1="How fast are you?",
        lead="Speedwave measures your speed with GPS: on the bike, on a board, on skis, on foot or in the car. You see it live on your phone and on your watch.",
        soon="Soon on Google Play", code="Code on GitHub", push="Speed up", hold="Press and hold to speed up", styles=("Rotating", "Arc", "Needle"), style_label="Kind of dial", dial="A dial to try out",
        facts=[
            ("Four views", "A dial, one big number, a map, or the curve of your run against your fastest one."),
            ("Phone and watch together", "Start on the watch, stop on the phone, or the other way round. Each of them also measures alone."),
            ("Honest numbers", "Maximum, average with and without breaks, distance and time. Glitches of the GPS do not count."),
            ("Every run on its own", "Between two stops lies one run with its own maximum. When skiing, the lift is left out."),
            ("Ends by itself", "After a long standstill Speedwave asks and then stops, or after a time you choose."),
            ("Always within reach", "Widgets, quick settings tile, watch tile, complications, live notification and always-on display."),
        ], shots="What it looks like",
        private="Your rides are yours", private_text=[
            "No account, no ads, no tracking. Your rides stay on your devices and in your own Google backup. GPS runs only between start and stop.",
            "Speedwave is open source under the GPL-3.0. It needs Android 12 or Wear OS 4 and later, and speaks English and German."],
        warning="GPS speed can be off by a little and does not replace the speedometer of a vehicle. Keep your eyes on the road.",
        releases="Releases on GitHub", imprint="Legal notice (German)", privacy="Privacy", source="Source code", map="Maps: OpenFreeMap © OpenMapTiles © OpenStreetMap contributors",
    ),
}

MAIL = {"de": '<img class="mail" src="{base}img/contact-mail.svg" alt="E-Mail-Adresse (als Bild)" width="188" height="22">', "en": '<img class="mail" src="{base}img/contact-mail.svg" alt="E-mail address (as a picture)" width="188" height="22">'}

PRIVACY = {
    "de": ("Datenschutzerklärung", f"Stand: {UPDATED[0]}", [
        ("", ["<p>Diese Erklärung gilt für die App Speedwave (Android und Wear OS) und für diese Website. Kurz gesagt: kein Konto, kein eigener Server, keine Werbung, kein Tracking, keine Analyse und keine Absturzberichte. Ich erhalte keine Daten von dir.</p>"]),
        ("Verantwortlicher", ['<p>Joel Barriga Polzin<br>E-Mail: {mail}<br>Anschrift: siehe <a href="https://bapo.me/rechtliches.html#impressum">Impressum</a></p>']),
        ("Standort", ["<p>Die App nutzt deinen genauen Standort, um Tempo, Strecke und die Linie auf der Karte zu berechnen, und zwar nur zwischen Start und Stopp einer Messung. Während einer Messung läuft sie weiter, auch wenn der Bildschirm aus ist; eine Benachrichtigung zeigt das an. Außerhalb einer Messung fragt sie den Standort nicht ab.</p>",
                      "<p>Gespeichert werden Zeit, Position, Tempo, Höhe und Genauigkeit, und zwar auf deinem Handy und deiner Uhr und, falls eingeschaltet, in deinem Google-Backup. Jede Messung kannst du in der App löschen. Mit der Deinstallation verschwinden die Daten von diesem Gerät. Das andere Gerät behält seine Kopie, und eine Kopie im Google-Backup bleibt, bis du sie dort löschst oder Google sie entfernt.</p>"]),
        ("Handy und Uhr", ["<p>Messungen, Live-Werte und Einstellungen gehen über die Google-Play-Dienste (Wearable Data Layer) zwischen deinen Geräten hin und her. Sind sie nicht direkt verbunden, kann Google die Daten über eigene Server weiterleiten.</p>"]),
        ("Karte", ["<p>Nur solange die Karte in der Handy-App zu sehen ist, lädt sie Kartenbilder von OpenFreeMap (tiles.openfreemap.org). Dabei sieht dieser Dienst deine IP-Adresse und den angezeigten Ausschnitt, also ungefähr die Gegend deiner Fahrt; während einer Messung folgt der Ausschnitt deiner Position. Deine aufgezeichnete Strecke wird nicht gesendet. Öffnest du die Karte nicht, wird nichts geladen.</p>"]),
        ("Backup", ["<p>Wenn das Android-Backup eingeschaltet ist, sichert Android Messungen und Einstellungen in deinem eigenen Google-Konto oder überträgt sie auf ein neues Gerät. Das steuerst du in den Systemeinstellungen. Ich habe darauf keinen Zugriff.</p>"]),
        ("Teilen", ["<p>Ein Bild oder eine GPX-Datei verlässt die App nur, wenn du sie selbst teilst. Eine GPX-Datei enthält die genaue Strecke mit Uhrzeiten, das Bild keine Karte.</p>"]),
        ("Benachrichtigungen", ["<p>Die App zeigt die laufende Messung und eine Nachfrage nach langem Stillstand an. Das passiert auf deinem Gerät, es gibt keinen Push-Dienst.</p>"]),
        ("Stimme", ["<p>Die Ansagen sind Aufnahmen, die in der App stecken. Fehlt eine davon, liest die Sprachausgabe deines Systems den Satz vor, zum Beispiel ein Tempo oder eine Strecke. Die Stimme ist aus, bis du sie einschaltest.</p>"]),
        ("Diese Website", ["<p>Die Website setzt keine Cookies, enthält kein Tracking und lädt nichts von Dritten. Sie liegt bei GitHub Pages (GitHub, Inc.). GitHub protokolliert als Hoster technisch bedingt Anfragen, zum Beispiel IP-Adresse und Zeit. Auf diese Protokolle habe ich keinen Zugriff.</p>"]),
        ("Rechtsgrundlagen", ["<p>Standort und Benachrichtigungen: deine Einwilligung über die Berechtigung im System (Art. 6 Abs. 1 lit. a DSGVO), die du dort jederzeit widerrufen kannst. Kartenbilder: um die Funktion zu liefern, die du aufrufst (Art. 6 Abs. 1 lit. b DSGVO). Protokolle beim Hoster: berechtigtes Interesse an Betrieb und Sicherheit (Art. 6 Abs. 1 lit. f DSGVO).</p>"]),
        ("Deine Rechte", ["<p>Du hast das Recht auf Auskunft, Berichtigung, Löschung, Einschränkung der Verarbeitung, Datenübertragbarkeit und Widerspruch. Da ich keine Daten von dir speichere, kann ich dazu nur bestätigen, dass nichts vorliegt. Du kannst dich außerdem bei einer Aufsichtsbehörde beschweren, zum Beispiel bei der Berliner Beauftragten für Datenschutz und Informationsfreiheit.</p>"]),
        ("Änderungen", [f'<p>Ändert sich, welche Daten die App sendet, passe ich diese Erklärung an. Frühere Fassungen stehen in der Versionsgeschichte auf <a href="{CODE}">GitHub</a>.</p>']),
    ]),
    "en": ("Privacy policy", f"Last updated: {UPDATED[1]}", [
        ("", ["<p>This policy covers the app Speedwave (Android and Wear OS) and this website. In short: no account, no server of my own, no ads, no tracking, no analytics and no crash reports. I receive no data from you.</p>"]),
        ("Controller", ['<p>Joel Barriga Polzin<br>E-mail: {mail}<br>Postal address: see the <a href="https://bapo.me/rechtliches.html#impressum" hreflang="de">legal notice</a></p>']),
        ("Location", ["<p>The app uses your precise location to work out speed, distance and the line on the map, and only between start and stop of a measurement. A running measurement goes on while the screen is off; a notification shows that. Outside of a measurement the app does not ask for your location.</p>",
                      "<p>It saves time, position, speed, altitude and accuracy, on your phone and your watch and, if it is on, in your Google backup. You can delete each ride in the app. Uninstalling removes the data from that device. The other device keeps its copy, and a copy in your Google backup stays until you delete it there or Google removes it.</p>"]),
        ("Phone and watch", ["<p>Rides, live values and settings travel between your devices through Google Play services (Wearable Data Layer). If the devices are not directly connected, Google may relay the data over its servers.</p>"]),
        ("Map", ["<p>Only while the map is on the screen of the phone app, it loads map tiles from OpenFreeMap (tiles.openfreemap.org). That service then sees your IP address and the part of the map shown, and so roughly the area of your ride; during a measurement the map follows your position. Your recorded track is not sent. If you do not open the map, nothing is loaded.</p>"]),
        ("Backup", ["<p>If Android's backup is on, Android saves your rides and settings in your own Google account or moves them to a new device. You control this in the system settings. I have no access to it.</p>"]),
        ("Sharing", ["<p>A picture or a GPX file leaves the app only when you share it yourself. A GPX file contains the exact track with times, the picture contains no map.</p>"]),
        ("Notifications", ["<p>The app shows the running measurement and a question after a long standstill. This happens on your device, there is no push service.</p>"]),
        ("Voice", ["<p>The announcements are recordings inside the app. If one is missing, the text-to-speech of your system reads the sentence, a speed or a distance for example. The voice is off until you turn it on.</p>"]),
        ("This website", ["<p>The website sets no cookies, contains no tracking and loads nothing from third parties. It is hosted on GitHub Pages (GitHub, Inc.). As the host, GitHub logs requests for technical reasons, for example IP address and time. I have no access to these logs.</p>"]),
        ("Legal bases", ["<p>Location and notifications: your consent through the system permission (Art. 6(1)(a) GDPR), which you can withdraw there at any time. Map tiles: to provide the function you open (Art. 6(1)(b) GDPR). Logs of the host: legitimate interest in operation and security (Art. 6(1)(f) GDPR).</p>"]),
        ("Your rights", ["<p>You have the right of access, rectification, erasure, restriction of processing, data portability and objection. As I store no data about you, I can only confirm that there is none. You can also complain to a supervisory authority, for example the Berlin Commissioner for Data Protection and Freedom of Information.</p>"]),
        ("Changes", [f'<p>If it changes which data the app sends, I will update this policy. Earlier versions are in the history on <a href="{CODE}">GitHub</a>.</p>']),
    ]),
}


def page(lang, base, here, there, title, description, body, script=""):
    t = HOME[lang]
    other = "en" if lang == "de" else "de"
    urls = {lang: SITE + here, other: SITE + there}
    privacy = base + ("datenschutz/" if lang == "de" else "en/privacy/")
    home = base if lang == "de" else base + "en/"
    # An empty link would point at the page itself only by accident of the browser.
    home = home or "./"
    return f"""<!DOCTYPE html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'self'; img-src 'self'; script-src 'self'; font-src 'self'; base-uri 'none'; form-action 'none'">
<meta name="theme-color" content="#EFE7FA" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#1B1326" media="(prefers-color-scheme: dark)">
<title>{title}</title>
<meta name="description" content="{description}">
<link rel="icon" href="{base}img/icon.svg" type="image/svg+xml">
<link rel="canonical" href="{urls[lang]}">
<link rel="alternate" hreflang="de" href="{urls['de']}">
<link rel="alternate" hreflang="en" href="{urls['en']}">
<meta property="og:type" content="website">
<meta property="og:title" content="Speedwave">
<meta property="og:description" content="{description}">
<meta property="og:url" content="{urls[lang]}">
<meta property="og:image" content="{SITE}img/og.png">
<link rel="preload" href="{base}fonts/archivo.woff2" as="font" type="font/woff2" crossorigin>
<link rel="stylesheet" href="{base}site.css">{script}
</head>
<body>
<a class="skip" href="#main">{t['skip']}</a>
<header class="wrap top"><a class="brand" href="{home}"><img src="{base}img/icon.svg" alt="" width="38" height="38">Speedwave</a><a class="lang" href="{base}{there}" hreflang="{other}" lang="{other}">{t['other']}</a></header>
<main id="main">
{body}
</main>
<footer class="foot"><div class="wrap"><span>{t['map']}</span><nav><a href="{CODE}">{t['source']}</a><a href="https://bapo.me/rechtliches.html#impressum">{t['imprint']}</a><a href="{privacy}">{t['privacy']}</a></nav></div></footer>
</body>
</html>
"""


def dial(t):
    chosen = "".join(f'<button type="button" data-style="{key}" aria-pressed="{"true" if key == "rotating" else "false"}">{name}</button>' for key, name in zip(("rotating", "arc", "needle"), t["styles"]))
    return f"""<div class="dial">
<svg viewBox="-14 -14 228 228" role="group" aria-label="{t['dial']}">
<rect x="207" y="84" width="8" height="32" rx="4" fill="#57505F"/><circle cx="100" cy="100" r="112" fill="#2C2733"/><circle cx="100" cy="100" r="111" fill="none" stroke="#5A5263" stroke-width="1.6"/><circle cx="100" cy="100" r="100"/>
<g class="ring" aria-hidden="true"></g>
<text class="now" x="100" y="115" font-size="54" font-weight="600" fill="#FFF" text-anchor="middle" letter-spacing="-2" aria-hidden="true">47</text>
<text x="100" y="134" font-size="10.5" font-weight="500" fill="#FFF" text-anchor="middle" aria-hidden="true">Max. <tspan class="max" fill="#FFB59B">63</tspan> km/h</text>
<g class="push" role="button" tabindex="0" aria-pressed="false" aria-label="{t['hold']}"><title>{t['hold']}</title><path d="M41 149Q100 144 159 149C155 176 129 193 100 193C71 193 45 176 41 149Z" fill="#D8C2FF" stroke="#D8C2FF" stroke-width="5" stroke-linejoin="round"/><text x="100" y="171" font-size="13.5" font-weight="650" fill="#2B1452" text-anchor="middle">{t['push']}</text></g>
</svg>
<div class="styles" role="group" aria-label="{t['style_label']}">{chosen}</div>
</div>"""


def shots(lang, base, t):
    column = 1 if lang == "de" else 2
    if not os.path.exists(os.path.join(WEB, "img", f"1_dial-{lang}.webp")):
        return ""
    phones = "".join(f'<figure><img class="phone" src="{base}img/{s[0]}-{lang}.webp" alt="" width="540" height="1200" loading="lazy"><figcaption>{s[column]}</figcaption></figure>' for s in SHOTS)
    watches = "".join(f'<img src="{base}img/watch_{s[0]}-{lang}.webp" alt="{s[column]}" width="388" height="388" loading="lazy">' for s in WATCH)
    return f'<section class="shots"><div class="wrap"><h2>{t["shots"]}</h2></div><div class="row" tabindex="0" role="group" aria-label="{t["shots"]}">{phones}</div><div class="wrap wrists">{watches}</div></section>'


def home(lang):
    t = HOME[lang]
    base = "" if lang == "de" else "../"
    facts = "".join(f"<div><h3>{a}</h3><p>{b}</p></div>" for a, b in t["facts"])
    text = "".join(f"<p>{p}</p>" for p in t["private_text"])
    # PLAY: turn the span "soon" into a link to
    # https://play.google.com/store/apps/details?id=io.github.jnbp.speedwave at the public release.
    body = f"""<div class="hero">
<svg class="wave" viewBox="0 0 1200 400" preserveAspectRatio="none" aria-hidden="true"><path class="far" d="M0 210C90 210 130 150 230 150S390 230 480 200S640 70 760 90S930 220 1020 200S1140 130 1200 150V400H0Z"/><path class="near" d="M0 330C160 330 220 250 380 270S620 350 780 310S1040 250 1200 300V400H0Z"/></svg>
<div class="wrap"><div><h1>{t['h1']}</h1><p class="lead">{t['lead']}</p><div class="get"><a class="button" href="{CODE}">{t['code']}</a><span class="soon">{t['soon']}</span></div></div>
{dial(t)}</div></div>
<section class="deep"><div class="wrap facts">{facts}</div></section>
{shots(lang, base, t)}
<section class="wrap plain"><h2>{t['private']}</h2><div>{text}<p>{t['warning']}</p><p><a href="{CODE}/releases">{t['releases']}</a></p></div></section>"""
    here, there = ("", "en/") if lang == "de" else ("en/", "")
    return page(lang, base, here, there or "./" if base == "" else there, t["title"], t["description"], body, f'\n<script src="{base}dial.js" defer></script>')


def privacy(lang):
    title, date, parts = PRIVACY[lang]
    base = "../" if lang == "de" else "../../"
    body = f'<article class="wrap text"><h1>{title}</h1><p>{date}</p>'
    for heading, texts in parts:
        body += (f"<h2>{heading}</h2>" if heading else "<br>") + "".join(texts)
    body = body.replace("{mail}", MAIL[lang].replace("{base}", base)) + "</article>"
    here, there = ("datenschutz/", "en/privacy/") if lang == "de" else ("en/privacy/", "datenschutz/")
    return page(lang, base, here, there, f"{title}: Speedwave", HOME[lang]["description"], body)


if __name__ == "__main__":
    for path, text in (("index.html", home("de")), ("en/index.html", home("en")), ("datenschutz/index.html", privacy("de")), ("en/privacy/index.html", privacy("en"))):
        target = os.path.join(WEB, path)
        os.makedirs(os.path.dirname(target), exist_ok=True)
        with open(target, "w", encoding="utf-8") as f:
            f.write(text)
