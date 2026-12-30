"""Everything the voice can say, as short pieces that the app puts together: "Neues Maximum" + "52"."""
from num2words import num2words

SAMPLE = {
    "de": "Neues Maximum: zweiundfünfzig Kilometer pro Stunde. Abfahrt vier: eins Komma acht Kilometer.",
    "en": "New top speed: fifty-two kilometres per hour. Run four: one point eight kilometres.",
}
LANGUAGE = {"de": "German", "en": "English"}

# A colon or comma keeps the voice up: something follows.
PIECES = {
    "de": {
        "max": "Neues Maximum:", "record": "Neuer Rekord:", "speed": "Tempo:", "top": "Maximum:", "run": "Abfahrt:",
        "lap": "Runde:", "best_lap": "Beste Runde:", "sprint": "Sprint:", "best_sprint": "Bester Sprint:", "ride": "Fahrt:",
        "limit": "Dein Limit:", "distance": "Strecke:", "battery": "Akku:", "average": "Durchschnitt:",
        "km": "Kilometer.", "one_km": "Ein Kilometer.", "miles": "Meilen.", "one_mile": "Eine Meile.", "percent": "Prozent.",
        "minutes": "Minuten.", "one_minute": "Eine Minute.", "seconds": "Sekunden.", "hours": "Stunden.", "one_hour": "Eine Stunde.",
        "started": "Messung gestartet.", "stopped": "Messung beendet.", "paused": "Pause.", "resumed": "Weiter geht’s.",
        "ends_soon": "Die Zeit ist gleich um.", "battery_stop": "Wenig Akku. Die Messung wird gespeichert.", "ready": "Ich bin bereit.",
    },
    "en": {
        "max": "New top speed:", "record": "New record:", "speed": "Speed:", "top": "Top speed:", "run": "Run:",
        "lap": "Lap:", "best_lap": "Best lap:", "sprint": "Sprint:", "best_sprint": "Best sprint:", "ride": "Ride:",
        "limit": "Your limit:", "distance": "Distance:", "battery": "Battery:", "average": "Average:",
        "km": "Kilometres.", "one_km": "One kilometre.", "miles": "Miles.", "one_mile": "One mile.", "percent": "Percent.",
        "minutes": "Minutes.", "one_minute": "One minute.", "seconds": "Seconds.", "hours": "Hours.", "one_hour": "One hour.",
        "started": "Recording started.", "stopped": "Recording stopped.", "paused": "Paused.", "resumed": "Off we go again.",
        "ends_soon": "Your time is almost up.", "battery_stop": "Battery low. Saving your recording.", "ready": "I am ready.",
    },
}
POINT = {"de": "Komma", "en": "Point"}
TOP = 250


def pieces(language):
    """Name of the file to what is said in it."""
    found = dict(PIECES[language])
    for n in range(TOP + 1):
        found[f"n{n}"] = num2words(n, lang=language).replace(" and ", " and ").capitalize() + "."
    for n in range(10):
        found[f"p{n}"] = f"{POINT[language]} {num2words(n, lang=language)}."
    return found
