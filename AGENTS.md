# Working on Luna Vista

**Put smooth interaction and battery life first.** A live wallpaper shares the display, GPU and power budget with the launcher. Treat an extra wakeup, texture upload, queued frame or full-screen pass as a cost to justify. A change that makes the editor, a swipe or Recents hitch needs more work even if average drawing time improves.

Preserve the artwork, particle density, depth, motion speed, frame rate choices and privacy defaults. Make the same work cheaper before considering a visible tradeoff. Measure the affected cases before and after meaningful rendering changes. Keep instrumentation in tests or external profiling tools. The release app deliberately has no performance panel, frame history, per-frame tracing or report export.

All Kotlin paths below are under `app/src/main/java/com/lunavista/app/`. Matching tests live under `app/src/test/java/com/lunavista/app/`.

## Keep the code and documentation current

- Describe how the app works today. Keep change history, comparisons with previous versions and descriptions of removed behavior out of comments, test names and repository guides, including this file. Use Git history and release notes for those details.
- Use comments to explain constraints, tradeoffs and failure modes that the code alone cannot convey. Remove comments that repeat the implementation.
- Keep tests that protect distinct behavior, visual invariants or performance budgets. Combine duplicate checks. Run artwork generation and profiling only on request.
- Avoid aliases, migrations and fallbacks for obsolete app versions. Read and write only the current backup format for exports and saved profiles. Keep platform fallbacks for every supported Android version.

## Spend work only while visible

- `VistaWallpaper` animates only with both visibility and a live surface. On hide or teardown, cancel callbacks, clear pending frames, suspend animation time and unregister active sensors and weather listeners. Android can still request a single mandatory redraw while hidden.
- `VistaPlayback` shares timing and weather logic between wallpaper and preview. Recheck refresh rate and Battery Saver about once a second. Reuse wall time within the second and resolved weather until dirty or the minute changes. Tilt uses a filtered gravity or accelerometer reading only while active and enabled.
- Scheduled profiles use local wall-clock minute boundaries and catch up on resume. Keep scheduling independent of manual scene time, weather and frame callbacks. Avoid alarms, services and polling while hidden. The editor's minute clocks also follow its lifecycle.
- Weather is optional. Keep manual weather, Town rounding and fixed location as defaults. `WeatherFeed` shares one in-flight request and hourly refresh across visible consumers. An existing request can finish after hiding. Background location requires explicit opt-in and a visible consumer to start an automatic refresh. Use bounded lookups, never continuous GPS. Keep recent approximate fixes under ten minutes, preserve the last confirmed area on failure and fall back to manual conditions after six hours without fresh weather. Keep coordinates and readings out of profiles, exports and logs.

## Keep input ahead of drawing

- `VistaWallpaper` and `VistaPreview` schedule through Choreographer. Coalesce requests and let input promote a delayed ambient frame. Keep one pending callback per output. Avoid a runnable, coroutine or buffer per launcher offset or slider event.
- `SceneFrame` captures complete, immutable input with absolute times. `LatestFrame` replaces stale pending input and checks again **after** the potentially blocking canvas lock. Drawing an obsolete queue makes the wallpaper trail the finger. Preserve this behavior for both workers.
- `WallpaperRenderer` owns the mutable scene on a worker per live surface. Keep ordinary submissions asynchronous. Android's required redraw must post before returning. Serialize release with surface access, always unlock in a finally block and back off for 250 ms on a failed wallpaper lock or post.
- `PreviewRenderer` keeps one worker per preview and a separate queue per surface. Enqueue surface and texture release after outstanding draws. A stale lock must never consume a replacement surface's first frame. `PreviewTextures` uniformly center-crops the old frame until a correctly sized one arrives. Preserve the software bitmap fallback and rapid expand, collapse and reversal behavior.

## Protect motion and frame pacing

- In `AnimationTiming.kt`, Adaptive targets 30 fps and rises to 60 for rain, snow, either petal effect and fireworks. Smooth targets 60, Eco 20 and Battery Saver 10. Use the actual resolved conditions. Winter scenery alone does not enable falling snow.
- Round up to whole display intervals. A 60 fps target gives 45 fps on 90 Hz and 60 fps on 120 Hz. Count display ticks for fast effects. Sleep between slower frames relative to the frame start so drawing time counts. While panning, follow display cadence and return to ambient pacing when settled.
- `PanMotion` maps launcher offset and step to at most 0.82 screen widths per page within panorama bounds. Keep the critically damped spring, bounded first step, reversal handling and final snap. Offsets can arrive in bursts or before layout. Reproject on resize. `VistaSwipe` handles explicit touch panning separately.
- Integrate elapsed time and wind in Double from monotonic frame timestamps. Drop paused time and cap a stalled step at 125 ms. For fast periodic effects, reduce phase before converting to Float. This prevents jitter after days of uptime and keeps wind changes from teleporting particles.

## Budget each scene

- `VistaScene.prepare`, `Daylight` and `Terrain.light` separate layout, lighting and motion. Build deterministic geometry from the seed, lazily create scene-specific assets and reuse paths, paints, shaders and buffers. Preserve random draw order for saved layouts. Avoid allocating or sorting inside frame, tree and particle loops.
- Reuse unchanged lighting across ten-second ticks. On hardware, a single adjacent automatic lighting step may defer cached uploads during a swipe and spread them over idle frames (384 Ki pixels per refresh pass before deferring more). Manual edits, changes of art and clock jumps apply immediately. Dimming uses one final neutral fill over the entire scene.
- `SpriteCache` shares **4,194,304 ARGB pixels (16 MiB) per renderer** across all layers, masks and reflections. This bounds cached bitmap data only. Keep the 2048 px side limit, per-sprite caps, 96 Ki pixel reserve for late effects on hardware and remembered allocation failures. Preserve the direct drawing fallback. Android may still be presenting old bitmaps, so never force-recycle them.
- Keep sprite identity and density stable across camera position, per-instance size, rotation and wind. Use transforms at draw time. Invalidate only for inputs that affect the art or viewport. During time scrubbing, reuse small assets and permanent tinted masks, and avoid rebuilding large transient textures for every sample.
- `SpriteBatch` uses preallocated mesh arrays on accelerated API 29+ canvases. Leave transparent filter gutters, trim empty bounds and cull outside the viewport with room for sway. Preserve API 28, software and cache-miss paths. Check textured area as well as command count. A large transparent mesh can cost more than several small draws.
- Keep `VistaScene.drawAt` clipping to the visible portions of back, middle and front layers. Preserve precipitation depth, combined haze where possible, and explicit fog gradients. Anchor ground details to the same projection as their surroundings. Resolve placement and depth at layout time, then flush batches at occlusion boundaries so flowers stay clear of trunks, lanterns, paths and fences during a pan.
- **Sakura** prepares all four orchard variants and both framing trees before a swipe can reveal them. Keep tight wind-safe bounds, moving crowns and sharp detail over cached ground. **Bamboo** uses stable density across the grove, paired snow and leaf artwork with independent pivots, trimmed stalks and cached floor art with sharp steps. Test both seasons at the outer pages, where more of the grove is visible.

## Keep the editor and launcher responsive

- `VistaEditor` exposes independent derived settings slices. Keep intermediate time seeks local to the preview and clock. Merge writes into the latest draft and persist at checkpoints. Avoid saving on every slider sample or recomposing the whole editor. Coalesce multi-key preference callbacks before loading settings.
- In `EditorScreen` and `VistaPreview`, observe pointer down before touch slop without consuming gestures. Hold ambient rendering during a press, vertical drag and fling. Explicit slider edits still draw. Observe scroll state transitions instead of pixel offsets. Request a high UI refresh rate only while interacting. Keep the static card layers bounded (4096 px height), the clock separate, and profile thumbnails small and serial on a background dispatcher.
- **Protect Recents.** Frequent Android color notifications can reload the launcher. `AndroidPalette` samples only the sky. Ignore pan, particles, weather and dimming. Compare the largest RGB channel change against the last published sample so small changes accumulate. Preserve fixed color mode, the configurable threshold and the persisted sample across engine recreation.
- Keep color publication off the draw path. Wait three seconds after showing or changing settings, defer while moving and check automatic dynamic colors on minute boundaries. Notify only on a changed color. The picker preview must never publish or overwrite the real wallpaper's sample.

## Verify the affected paths

Run from this directory with the Gradle wrapper. See [README.md](README.md#build-and-verify) for the SDK requirements.

```sh
./gradlew :check :app:assembleDebug :app:assembleRelease
./gradlew :app:assembleRelease -PsignReleaseWithDebugKey=true
./gradlew :app:testDebugUnitTest --tests '*ScenePerformanceTest.allScenesDuringSwipes' -PprofileScenes=images
./gradlew :app:testDebugUnitTest --tests '*SwipePerformanceTest' -PprofileScenes=pan
./gradlew :app:testDebugUnitTest --tests '*ScenePerformanceTest.customTreeAndMountainCombinations' -PprofileScenes=custom
./gradlew :app:testDebugUnitTest --tests '*GalleryTest.generateSceneGallery' -Pgallery=true
```

- For focused profiling, pair `GardenSwipeTest` with `-PprofileGarden=true` (includes the Sakura slider), `BambooPerformanceTest` with `-PprofileBamboo=true`, `RainBenchmarkTest` with `-PprofileRain=true` or `WeatherMotionTest` with `-PprofileWeather=true` for snow.
- The gallery command generates the scene thumbnails and `scenes.png` under `app/build/previews/`. Review the images before updating the app resources or the README image.
- Save the XML in `app/build/test-results/testDebugUnitTest/` and images under `app/build/previews/` before the next run. Compare like-for-like inputs, command counts, paths, mesh area, cache pixels, median and p95. Check representative images for unintended visual changes. The suites cover 72 scene cases, 12 outer swipes and 840 custom combinations at the current scene count.
- For lifecycle and motion changes, exercise `WallpaperRendererTest`, `PreviewResizeTest`, `ControlsTest`, `MotionAndColorTest`, `AnimationTimingTest` and `WeatherMotionTest`. For new artwork check `SpriteCacheTest`, `SpriteBatchTest`, `GroundDepthTest`, `SakuraSwipeTest` and `BambooPerformanceTest`. Extend relevant regression cases when fixing a bug.
- Desktop recordings measure submission work. Only device checks establish smoothness, thermals and battery use. When a phone is available, try rapid reversals on 3, 5 and 7 pages in Sakura, Bamboo, Winter Bamboo and Garden. Check heavy rain, snow, time scrubbing, editor flings, preview resize, Recents, Battery Saver, hide and resume. Compare idle wakeups and missed frames with the same display, settings and scene. Report any untested paths explicitly.

Keep this guide current when changing a budget, ownership rule, timing policy or verification command. Explain the current constraints here and report change-specific measurements in the review.

## Keep local tests separate from distribution

- The first command above reproduces the CI tasks without signing credentials. The second is for a local, optimized preview. Never distribute a debug-signed build.
- See [CONTRIBUTING.md](CONTRIBUTING.md#github-releases) for signing and release checks. Preserve the verified unsigned APK and mapping through signing. Give only the signing step access to the keystore. Keep credentials and generated packages out of the source tree.
- A version tag starts the signing workflow and creates a draft in `LunaFOSS/lunavista`. Treat a tag push and publication as separate actions that each require an explicit request. Keep publication manual.
