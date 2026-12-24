# Qibla

An Android app that shows the direction of the qibla, with or without internet, in English and Arabic. It tells you when a reading can't be trusted and offers another way.

## Ways to find the direction

| Way | Works offline | Not affected by magnets |
|---|---|---|
| Compass | Yes | No, but the app checks for disturbance |
| Sun (shadow) or moon | Yes | Yes |
| Map: a wall, street or landmark | In areas you saved | Yes |

After you line up with the sun, the moon or the map, the gyroscope follows your turns for a short time, and then the app asks you to line up again.

## Accuracy

The direction is the shortest path to the Kaaba on the WGS84 Earth model. The compass is corrected with the World Magnetic Model 2025. No phone can promise an exact direction: some disturbances can't be detected, so compare two ways when it matters.

## Build

You need JDK 17 or newer and the Android SDK.

```
./gradlew :app:assembleDebug :app:testDebugUnitTest
```

Android 8 or newer. No Google Play Services.

## Privacy

Your location is never stored or sent to the developer. See [PRIVACY.md](PRIVACY.md).

## Licence

[GPL-3.0](LICENSE). Map data © OpenStreetMap contributors, map tiles by OpenFreeMap and OpenMapTiles, cities by GeoNames (CC BY 4.0). The libraries are listed in the app under Licences.
