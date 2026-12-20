package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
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
class WeatherMotionTest {
    private val now = LocalDateTime.of(2026, 12, 14, 17, 25)
    private val snowy = VistaSettings(scene = SceneKind.FOREST, snow = .58f, clouds = .68f)

    @Test fun snowMovesInEverySceneWithTheCameraStill() {
        val a = Bitmap.createBitmap(320, 716, Bitmap.Config.ARGB_8888)
        val b = Bitmap.createBitmap(320, 716, Bitmap.Config.ARGB_8888)
        val scene = VistaScene()
        for (kind in SceneKind.entries) {
            val s = snowy.copy(scene = kind)
            scene.draw(Canvas(a), s, now, 3f, .5f)
            scene.draw(Canvas(b), s.copy(snow = 0f), now, 3f, .5f)
            assertFalse(kind.label, a.sameAs(b))
            scene.draw(Canvas(b), s, now, 3f + 1f / 60, .5f)
            assertFalse(kind.label, a.sameAs(b))
            scene.draw(Canvas(b), s, now, 3f, .5f)
            assertTrue(kind.label, a.sameAs(b))
        }
    }

    private class BatchCanvas : Canvas() {
        var calls = 0
        data class Sample(val x: Float, val y: Float, val stroke: Float, val alpha: Int)
        val samples = ArrayList<Sample>()

        override fun drawPoints(pts: FloatArray, offset: Int, count: Int, paint: Paint) {
            assertEquals(Paint.Cap.ROUND, paint.strokeCap)
            calls++
            for (i in offset until offset + count step 2) {
                samples.add(Sample(pts[i], pts[i + 1], paint.strokeWidth, paint.alpha))
            }
        }

        override fun drawLines(pts: FloatArray, offset: Int, count: Int, paint: Paint) {
            calls++
            for (i in offset until offset + count step 4) {
                samples.add(Sample(pts[i], pts[i + 1], paint.strokeWidth, paint.alpha))
            }
        }
    }

    @Test fun bothWeatherLayersKeepSubframeMotionAfterDaysAndBatchTheirDraws() {
        val weather = Precipitation(Random(100))
        val start = 3 * 86400.0
        for (front in listOf(true, false)) for (snow in listOf(true, false)) {
            val heavy = if (snow) snowy.copy(snow = 1f) else snowy.copy(snow = 0f, rain = 1f)
            fun sample(time: Double): BatchCanvas {
                val canvas = BatchCanvas()
                weather.draw(canvas, 1700f, time, time * heavy.wind, heavy, front, 1000f)
                assertTrue(canvas.calls in 1..30)
                assertTrue(canvas.samples.size > 275)
                return canvas
            }
            val a = sample(start)
            val b = sample(start + 1.0 / 120)
            assertEquals(a.samples, sample(start).samples)
            // Match by particle within its batch, allowing for those crossing
            // the clip edge. Falling speeds use world units per second.
            val depth = if (front) 1f else .55f
            val range = if (snow) 75f..192f else 823f..1382f
            val moved = a.samples.count { old ->
                b.samples.any { next ->
                    old.stroke == next.stroke && old.alpha == next.alpha &&
                        abs(next.x - old.x) < 1.1f && (next.y - old.y) * 120 / depth in range
                }
            }
            assertTrue("front=$front, snow=$snow, count=$moved", moved > a.samples.size * .96)
        }
    }

    @Test fun snowWrapsEntirelyOutsideTheVisibleArea() {
        assertEquals(-3f, Precipitation.wrapFlake(-3.0, 420f), .0001f)
        assertEquals(423f, Precipitation.wrapFlake(-5.0, 420f), .0001f)
        assertEquals(-3f, Precipitation.wrapFlake(425.0, 420f), .0001f)
    }

    @Category(RenderTool::class)
    @Test fun desktopWeatherProfile() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileWeather"))
        val image = Bitmap.createBitmap(1280, 2856, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        for (kind in listOf(SceneKind.FOREST, SceneKind.GARDEN, SceneKind.SAKURA)) {
            val s = snowy.copy(scene = kind)
            val scene = VistaScene()
            scene.draw(canvas, s, now, 4.5f, .5f)
            image.export("weather-" + kind.name)
            repeat(8) { scene.draw(canvas, s, now, it / 60f, .5f) }
            val times = LongArray(42) { i ->
                val start = System.nanoTime()
                scene.draw(canvas, s, now, (i + 8) / 60f, .5f)
                System.nanoTime() - start
            }.sorted()
            println("Snow on $kind, median=${times[21] / 1e6} ms, p95=${times[39] / 1e6} ms")
        }
    }
}
