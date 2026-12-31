<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/hero-dark.png">
  <img src="docs/images/hero.png" width="100%" alt="Speedwave: your speed, live on phone and watch. Four watches with a rotating scale, a closed arc, a needle and a speed curve.">
</picture>

<br>

[![Build](https://github.com/jnbp/speedwave/actions/workflows/build.yml/badge.svg)](https://github.com/jnbp/speedwave/actions/workflows/build.yml)
[![Android](https://img.shields.io/badge/Android-12%2B-553A82?logo=android&logoColor=white)](#install)
[![Wear OS](https://img.shields.io/badge/Wear%20OS-4%2B-553A82?logo=wearos&logoColor=white)](#install)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-2A1B42)](LICENSE)
[![No ads, no account](https://img.shields.io/badge/no%20ads%20%C2%B7%20no%20account-2A1B42)](#privacy-and-battery)

**Press start, go, and see how fast you are.**

[Features](#features) · [Install](#install) · [How it works](#how-it-works) · [Build](#build) · [Privacy](#privacy-and-battery) · [Roadmap](#roadmap)

</div>

<br>

Speedwave measures your speed with GPS, on the bike, on a board, on skis, on foot or in the car. Phone and watch show the same measurement, and each of them can also measure alone.

<!-- pictures -->
<table>
<tr><td align="center"><img src="docs/images/app/1_dial.png" width="190" alt="Your speed at a glance"></td><td align="center"><img src="docs/images/app/2_curve.png" width="190" alt="Race your fastest run"></td><td align="center"><img src="docs/images/app/3_map.png" width="190" alt="See where you rode"></td><td align="center"><img src="docs/images/app/4_result.png" width="190" alt="Every run, side by side"></td></tr>
<tr><td align="center"><img src="docs/images/app/watch_1_dial.png" width="190" alt="Dial on the watch"></td><td align="center"><img src="docs/images/app/watch_2_number.png" width="190" alt="Number on the watch"></td><td align="center"><img src="docs/images/app/watch_3_curve.png" width="190" alt="Curve on the watch"></td><td align="center"><img src="docs/images/app/watch_4_map.png" width="190" alt="Map on the watch"></td></tr>
</table>
<!-- /pictures -->

> [!NOTE]
> Version 0.1.0 is an early version. It has been tried on emulators, and tests on real rides are still to come; see the [roadmap](#roadmap).

## Features

<table>
<tr>
<td width="33%" valign="top"><b>Four views</b><br>A dial, one big number, the curve of your run against your fastest one, or a map.</td>
<td width="33%" valign="top"><b>Your dial</b><br>A rotating scale, an arc or a needle, in the colours of your wallpaper.</td>
<td width="33%" valign="top"><b>Phone and watch</b><br>Start on one, stop on the other. If you like, both measure and fill each other's gaps.</td>
</tr>
<tr>
<td valign="top"><b>Honest numbers</b><br>Maximum, average with and without breaks, distance and time. Glitches of the receiver are filtered out.</td>
<td valign="top"><b>Runs</b><br>Every run between two stops counts on its own. Or count descents without the way up, laps with their times, or sprints from 0 to a speed of your choice.</td>
<td valign="top"><b>Never forgotten</b><br>Speedwave asks after a long standstill and then ends by itself, or after a time you choose. A whole day goes through all breaks and saves the battery on the way.</td>
</tr>
<tr>
<td valign="top"><b>One tap away</b><br>Widgets, a quick settings tile, a watch tile, complications and a live notification. The crown of the watch sets how long, and a lock keeps out accidental touches.</td>
<td valign="top"><b>Felt and heard</b><br>Watch or phone vibrate at a new maximum and more strongly at a record. If you like, a voice tells you speed, distance and more through your headphones.</td>
<td valign="top"><b>Look back</b><br>Your year at a glance, the best of each activity, a picture to share and GPX export.</td>
</tr>
</table>

The app speaks English and German, and km/h, mph and m/s.

## Install

You need a phone with **Android 12 or later**, a watch with **Wear OS 4 or later**, or both.

1. Download the APKs of the same version from [Releases](https://github.com/jnbp/speedwave/releases).
2. Open `speedwave-<version>.apk` on the phone.
3. On the watch, turn on **Developer options** (tap the build number seven times) and **Wireless debugging**, and choose **Pair new device**. Then install the watch app from a computer with [adb](https://developer.android.com/tools/adb):

   ```
   adb pair <address and port shown for pairing>
   adb connect <address and port of wireless debugging>
   adb install speedwave-wear-<version>.apk
   ```

Phone and watch app must come from the same place. They are signed with the same key, and only then do they find each other.

## How it works

```mermaid
flowchart LR
    P[GPS of the phone] --> F[Filter for glitches]
    W[GPS of the watch] --> F
    F --> E[Speed engine]
    E --> L[Live views, tiles, widgets]
    E --> R[Runs, averages, distance]
    R --> S[Saved on phone and watch]
```

The speed comes from the receiver itself, which measures it much more precisely than the distance between two positions would. A saved ride holds only what the receiver reported, a few bytes for each second. Everything you see is worked out from that, so a better filter also improves old rides.

| Module | What it is |
|---|---|
| [`core`](core) | The speed engine, file format, settings and GPX. Plain Kotlin without Android, with unit tests |
| [`shared`](shared) | Recording service, storage, the link between phone and watch, dials and charts |
| [`app`](app) | The phone app: screens, map, widgets, quick settings tile (Jetpack Compose) |
| [`wear`](wear) | The watch app: screens, always-on display, tile, complications (Wear Compose) |

## Build

Open the folder in Android Studio and run `app` on the phone or `wear` on the watch, or use the command line. You need JDK 21 or later; Gradle fetches the JDK it runs on by itself.

```
./gradlew :app:assembleDebug :wear:assembleDebug
./gradlew :core:test
```

On a Mac, a double-click on `tools/install-on-mac.command` builds both apps and installs them on the connected devices.

You do not need a computer for it: every push to `main` and every pull request builds both apps on GitHub, and the APKs are attached to the [run](https://github.com/jnbp/speedwave/actions/workflows/build.yml). The workflow **Release** builds the signed APKs as a draft release, see [docs/release.md](docs/release.md).

**Self-test:** tap the version text at the end of the settings seven times. A made-up ride of 78 seconds runs through everything but the receiver, and a report shows whether the numbers came out right.

## Privacy and battery

- No account, no ads, no analytics. The app has no server. Your rides stay on your phone and watch, and in Android's own backup if you use it.
- GPS runs only between start and stop. Outside of a measurement the app never asks for your location.
- Only the map loads something: tiles from [OpenFreeMap](https://openfreemap.org), while it is on the screen.

The full text is in [docs/privacy.md](docs/privacy.md).

## Roadmap

- Tests with real rides on more phones and watches
- Google Play

Ideas and bug reports are welcome in the [issues](https://github.com/jnbp/speedwave/issues).

## License

[GPL-3.0](LICENSE) with an [additional permission for app stores and Google Play services](LICENSE-EXCEPTION.md). Libraries, font and map data have their own licenses, see [NOTICE](NOTICE). Map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors.

Android, Wear OS and Google Play are trademarks of Google LLC. Speedwave is an independent project.
