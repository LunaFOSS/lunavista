# Third-party notices

Luna Vista is licensed under the [GNU General Public License, version 3 only](LICENSE) (`GPL-3.0-only`). The APK includes a copy at `assets/licenses/luna-license.txt`. Its dependencies and weather data retain their own licenses.

## Libraries

The [packaged notices](app/src/main/assets/third-party-notices.txt) include the Apache License 2.0 text and the exact Maven coordinates of the release dependencies, including transitive modules and platform metadata. The APK contains this file at `assets/third-party-notices.txt`. The optimizer can remove unused code.

| Component | Resolved versions | License | Source |
| --- | --- | --- | --- |
| AndroidX, including Jetpack Compose, Material 3, Material icons, Emoji2 and Graphics Path | Compose 1.12.0, Material 3 1.4.0, icons 1.7.8, Emoji2 1.4.0, Graphics Path 1.0.1 and other modules listed in the inventory | Apache-2.0 | [AndroidX](https://android.googlesource.com/platform/frameworks/support/) |
| Guava ListenableFuture | 1.0 | Apache-2.0 | [ListenableFuture](https://repo.maven.apache.org/maven2/com/google/guava/listenablefuture/1.0/) |
| JetBrains annotations | 23.0.0 | Apache-2.0 | [Annotations](https://repo.maven.apache.org/maven2/org/jetbrains/annotations/23.0.0/) |
| Kotlin standard library | 2.2.10 | Apache-2.0 | [Kotlin](https://repo.maven.apache.org/maven2/org/jetbrains/kotlin/kotlin-stdlib/2.2.10/) |
| Kotlin coroutines | 1.10.2 | Apache-2.0 | [Coroutines](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-coroutines-core/1.10.2/) |
| Kotlin serialization | 1.7.3 | Apache-2.0 | [Serialization](https://repo.maven.apache.org/maven2/org/jetbrains/kotlinx/kotlinx-serialization-core/1.7.3/) |
| JSpecify annotations | 1.0.0 | Apache-2.0 | [JSpecify](https://repo.maven.apache.org/maven2/org/jspecify/jspecify/1.0.0/) |

## Weather data

Optional live weather uses [Open-Meteo](https://open-meteo.com/) data under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). Luna Vista converts readings to animated cloud cover, wind, rain, snow and fog. The hosted forecast API has separate [terms of use](https://open-meteo.com/en/terms).

## Updating the inventory

After a dependency change, run `./gradlew :app:assembleRelease`. Compare the Maven coordinates in `app/build/outputs/sdk-dependencies/release/sdkDependencies.txt` with the packaged notices. Review the affected modules’ license declarations and any bundled notices, then update this page and the notices asset. Check the resulting APK for the updated asset before distribution.
