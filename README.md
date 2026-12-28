# Qibla

[![Build and test](https://github.com/RamezCh/qibla/actions/workflows/build.yml/badge.svg)](https://github.com/RamezCh/qibla/actions/workflows/build.yml) [![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-0B6B50)](LICENSE)

A simple Android app that shows the direction of the qibla, with or without internet, in English, Arabic, Indonesian, Urdu, Hindi, Bengali, Turkish, French and German. It tells you when a reading can't be trusted and offers another way.

<p>
  <img src="docs/images/screenshots/arrow.png" width="24%" alt="A green arrow and the words: You are facing the qibla">
  <img src="docs/images/screenshots/map.png" width="24%" alt="A map with a green line towards the qibla and a blue beam for the way you face">
  <img src="docs/images/screenshots/warning.png" width="24%" alt="A grey arrow and the words: Don't rely on this. Metal, magnets or electronics nearby disturb the compass">
  <img src="docs/images/screenshots/room.png" width="24%" alt="An outer wall chosen on the map, with instructions for pointing the phone at it">
</p>
<p>
  <img src="docs/images/screenshots/arrow-ar.png" width="24%" alt="The arrow in Arabic">
  <img src="docs/images/screenshots/map-ar.png" width="24%" alt="The map in Arabic">
  <img src="docs/images/screenshots/ways-ar.png" width="24%" alt="The list of ways in Arabic">
</p>

<sub>Screenshots from a virtual phone placed at Trafalgar Square, London. Map © OpenMapTiles, data © OpenStreetMap contributors.</sub>

## Four ways to find it

![Compass: turn until the arrow is green. Sun: lay the long edge along a thin, straight shadow. Moon: face the moon. Map: tap a wall, street or landmark, then point the phone to match.](docs/images/drawings/ways.svg)

| Way | Good for | Works offline | Disturbed by metal or magnets |
|---|---|---|---|
| **Compass** | A quick answer, away from metal | Yes | Yes, and the app warns you when it notices |
| **Sun** | A clear day, using the shadow of something thin and straight, like a pole | Yes | No |
| **Moon** | A clear night | Yes | No |
| **Map** | Indoors, or near metal | In areas you saved | No |

With the sun, the moon or the map, you first line the phone up with something you can see. The app then tells you how far to turn, and the phone's motion sensor follows you round to the qibla. After a short time, or if you leave the app, it asks you to line up again.

Want to know why this works, and what can go wrong? [How it works, in everyday words](docs/how-it-works.md) explains each way without jargon.

## How far to trust it

- **Green** means you face the qibla and the reading looks good. A doubtful reading never turns green.
- The direction is the shortest path to the Kaaba over the Earth's surface.
- The compass is corrected for the difference between magnetic and true north.
- **No phone can promise an exact direction.** Some disturbances can't be detected, so compare two ways when it matters.

The app is still being tested on real phones. If it points the wrong way for you, [here is how to report it](CONTRIBUTING.md#report-a-wrong-direction) without sharing where you live.

## Private by design

No account, no ads, no tracking. Your location is never sent to the developer, and it is cleared when you leave the app. Only maps you save, and a city you agree to save, stay on your phone. While the map is shown, the map service sees which area you view. Details are in the [privacy policy](PRIVACY.md).

## Build it yourself

There is no ready-made download yet. The app needs Android 8 or newer, and doesn't need Google Play Services. To build it you need JDK 17 or newer and the Android SDK:

```
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

The app files are then in `app/build/outputs/apk/debug`. Most phones need the `arm64-v8a` one.

Want to help? See [CONTRIBUTING.md](CONTRIBUTING.md).

## Licence and credits

[GPL-3.0](LICENSE). Map tiles by [OpenFreeMap](https://openfreemap.org) and OpenMapTiles, map data © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, cities by [GeoNames](https://www.geonames.org) (CC BY 4.0), magnetic model WMM2025 by NOAA NCEI and the British Geological Survey. The libraries are listed in the app under Licences.
