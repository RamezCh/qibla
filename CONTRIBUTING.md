# Contributing

Thank you for helping. Bug reports, translations and code are all welcome.

## Report a wrong direction

**Please don't post your address, exact coordinates, or a screenshot of the map around your home.** Issues are public. Your city or region is enough.

Open an [issue](https://github.com/RamezCh/qibla/issues) with:

- Your city or region, and your phone model
- The app version and the way you used (compass, room, street, landmark, sun or moon)
- The numbers for **Qibla** and **You face** under ⋯ in the app
- What the app said about the reading, for example "Good reading" or "Don't rely on this"
- The direction you expected, how you know it, and roughly how many degrees it differs
- Anything nearby made of metal, any magnets, and whether your phone case has one

If the problem only happens at one exact spot, try to repeat it at a public place, such as a square or a station, and share that place instead.

## Change the code

1. Fork the repository and create a branch.
2. Install JDK 17 or newer and the Android SDK, then run:

   ```
   ./gradlew :app:assembleDebug :app:testDebugUnitTest
   ```

3. Open a pull request that says what changes for the person using the app. The same build and tests run on it automatically.

For anything large, please open an issue first so we can agree on it.

A few rules keep the app what it is:

- **Never look surer than the reading.** Green is only for a direction that can be trusted. If you change how a reading is judged, add a test.
- **Keep it simple.** One clear instruction at a time, in plain words.
- **Keep it private.** No accounts, ads, tracking or Google Play Services, and no location stored or sent, apart from asking the map service for the area on screen.
- **Both languages.** New text goes in `app/src/main/res/values/strings.xml` and `values-ar/strings.xml`. If you don't speak one of them, say so in the pull request.
- **No private places** in code, tests or screenshots.

## Where things are

| Folder | What is in it |
|---|---|
| `app` | The Android app. The calculations are in `app/src/main/java/app/qibla/core` and can be tested without a phone. |
| `docs` | All pictures: `screenshots` of the app and `drawings` for the guides |
| `release` | Sending a version to the testers, with the notes for each version in `release/notes` |
| `website` | The [website](https://ramezch.github.io/qibla/) |

`PRIVACY.md`, `HOW-IT-WORKS.md` and `THE-MATHS.md` must stay where they are, because Google Play and shared links point to them.

By contributing, you agree that your work is shared under the [GPL-3.0](LICENSE).
