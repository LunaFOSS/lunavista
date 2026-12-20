package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.ceil
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RainBenchmarkTest {
    private val width = 1280
    private val height = 2856
    private val now = LocalDateTime.of(2026, 12, 14, 18, 40)

    @Category(RenderTool::class)
    @Test fun heavyRainAtRestAndDuringHomeSwipe() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileRain"))
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val counter = DrawCounter(image)
        val idle = FloatArray(30) { .5f }
        val swipe = homeSwipePositions(width, height, idle.size)
        for (kind in SceneKind.entries) {
            val settings = VistaSettings(scene = kind, rain = 1f, wind = .55f, clouds = .8f)
            val scene = VistaScene()
            val counted = VistaScene()
            fun draw(renderer: VistaScene, target: Canvas, seconds: Double, pan: Float) {
                renderer.drawAt(target, settings, now, seconds, seconds * settings.wind, pan,
                    accelerated = target === counter)
            }
            repeat(8) { i ->
                val t = 6.0 + (i - 8) / 60.0
                draw(scene, canvas, t, .5f)
                draw(counted, counter, t, .5f)
            }
            fun sample(label: String, positions: FloatArray, start: Double, fps: Int) {
                val times = LongArray(positions.size) { i ->
                    val t = start + i.toDouble() / fps
                    val before = System.nanoTime()
                    draw(scene, canvas, t, positions[i])
                    System.nanoTime() - before
                }
                counter.reset()
                for (i in positions.indices) {
                    draw(counted, counter, start + i.toDouble() / fps, positions[i])
                }
                times.sort()
                val n = times.size
                val median = (times[(n - 1) / 2] + times[n / 2]) / 2e6
                val p95 = times[ceil(n * .95).toInt() - 1] / 1e6
                println(String.format(Locale.ROOT,
                    "Rain %s %s median=%.2f p95=%.2f max=%.2f ms draws=%.1f paths=%.1f bitmaps=%.1f",
                    kind, label, median, p95, times.last() / 1e6,
                    counter.draws.toDouble() / n, counter.paths.toDouble() / n, counter.bitmaps.toDouble() / n))
            }
            sample("idle", idle, 6.0, 60)
            sample("swipe", swipe, 6.5, 120)
            // Exercise the hardware renderer's sprite decisions on native Skia
            // for visual comparison, independently of the software timing pass.
            scene.drawAt(canvas, settings, now, 6.5 + 29.0 / 120, (6.5 + 29.0 / 120) * settings.wind,
                swipe.last(), accelerated = true)
            image.export("rain/" + kind.name)
        }
    }
}
