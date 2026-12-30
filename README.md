# Luna Vista

Luna Vista is a live wallpaper for Android 9 (API 28) and later. Pick a landscape, set the time of day and swipe across your home screens to explore it. The sky follows your local clock by default. Everything runs offline unless you turn on live weather.

[View all 12 scenes](.github/images/scenes.png) · [Build and verify](#build-and-verify) · [Contributing](CONTRIBUTING.md) · [Releases](https://github.com/LunaFOSS/lunavista/releases)

<img src=".github/images/scenes.png" width="480" alt="Twelve Luna Vista landscapes at different hours">

## Features

- **Twelve scenes** include a beach, a mountain lake, forested hills, a city waterfront, a desert, a meadow, the Arctic, a lighthouse coast and four Japanese landscapes. Bamboo has a winter setting with snow on the branches and steps.
- **Individual layers** let you mix trees, peaks, sky colors, clouds, stars, water and foreground details. Start from Signature, Soft or Graphic. Each scene remembers your choices.
- **Motion and light** follow the hour and wind. Combine birds, petals, fireflies, floating paper lanterns and other effects. In **Special days**, choose an effect to keep it on, or use **Auto → Dates** to pick celebrations, change their effects and add your own yearly dates.
- **Profiles and schedules** let you save wallpapers, rotate through them at chosen times, shuffle daily and transfer settings with a JSON file.
- **Display controls** include optional dimming, tilt, manual panning and three frame rate modes. Android can use changing sky colors or a single fixed color.
- **Weather** can be set manually or supplied by [Open-Meteo](https://open-meteo.com/). Location access is optional.

## Getting started

Open Luna Vista and choose a scene. Drag **Time of day** to explore the colors, or turn on **Device time**. Tap the preview for full screen. Tap **Set wallpaper** to open Android's wallpaper picker and confirm your choice.

Try **Shrine** around 7:30 PM with **Customize layers → In motion → Tōrō nagashi** and **Sky lanterns**. To make a bright landscape easier to read behind icons, turn on **Dim wallpaper**. If Android's task switcher hangs when the theme changes, try switching off **Android colors → Dynamic colors**. The sky still changes.

## Installation and updates

Look for official APKs on [GitHub Releases](https://github.com/LunaFOSS/lunavista/releases). The installable file is named `LunaVista-<version>.apk`. Each release also includes an APK checksum, a signing certificate report and the R8 mapping for decoding crash reports.

**Switching signing keys**

Android cannot update a debug-signed build in place with a release-signed APK. Before uninstalling Luna Vista, use **Profiles → Export settings** to save both your current wallpaper and your profiles and schedule outside the app. Verify that you can open the file. After installing the new build, import it, set the wallpaper again and reconfigure live weather if needed. [Android app signing](https://developer.android.com/studio/publish/app-signing) explains how updates work.

## Privacy

You can use manual weather without a network request and enter coordinates for live weather without granting location permission. By default, live weather uses a fixed area rounded to 0.1°. Choose the rounding level and review the area before confirming. Full precision can reveal your exact location.

When enabled, live weather sends the selected coordinates to Open-Meteo. The service also sees the request's IP address. Background location updates are a separate opt-in. They run when a weather check is due and the wallpaper or editor is visible. Saved profiles and exports exclude live weather locations and readings. **Turn off and clear** removes the saved area and weather data.

See the [Open-Meteo terms](https://open-meteo.com/en/terms).

## Build and verify

Use the checked-in Gradle wrapper. CI uses JDK 25, Android SDK platform 37.0, Build Tools 36.0.0 and platform tools. Set `ANDROID_HOME` or put `sdk.dir=/path/to/Android/Sdk` in an untracked `local.properties`. Use `gradlew.bat` on Windows.

```sh
./gradlew :check :app:assembleDebug :app:assembleRelease
```

This runs source checks, JVM and Robolectric tests, release lint and both builds. The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Release builds are optimized and unsigned by default. For a local test APK signed with the debug key, run the following command.

```sh
./gradlew :app:assembleRelease -PsignReleaseWithDebugKey=true
```

See [release signing](CONTRIBUTING.md#release-signing) and [GitHub releases](CONTRIBUTING.md#github-releases).

## About the project

I used Kaka’s *Forest Live Wallpaper* for years after it was removed from Google Play, carrying a copy from one phone to the next. The way the sky changed color throughout the day and the little surprises that appeared on holidays inspired Luna Vista.

I wanted to bring that changing sky to other landscapes, too. In Luna Vista, you can mix trees, mountains and sky colors to capture the familiar look of *Forest*--but you can also go far, far beyond. From a beach at sunrise to a lantern-lit shrine at dusk, Luna Vista allows you to find a scene that fits you.

Luna Vista draws its own scenes using Android Canvas. The editor is built with Kotlin and Jetpack Compose. OpenAI Codex contributed substantially to development, testing and documentation.

Report reproducible problems through [GitHub Issues](https://github.com/LunaFOSS/lunavista/issues). Please redact location data and personal notifications from screenshots.

## License

Luna Vista is free software under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). It comes without warranty. See [third-party notices](THIRD_PARTY_NOTICES.md) for library licenses and weather data attribution.
