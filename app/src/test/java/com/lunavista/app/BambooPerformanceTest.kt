package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderNode
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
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
class BambooPerformanceTest {
    private val width = 1280
    private val height = 2856
    private val noon = LocalDateTime.of(2026, 1, 14, 12, 0)
    private val original = VistaSettings(scene = SceneKind.BAMBOO)
    private val winter = original.copy(winterBamboo = true)
    private val snow = winter.copy(snow = .75f)

    // Exercise the wallpaper's sprite choices on native Skia. The raster target
    // measures desktop draw costs and cannot measure phone GPU or display timing.
    private fun VistaScene.frame(c: Canvas, s: VistaSettings, t: Double, pan: Float) {
        drawAt(c, s, noon, t, t * s.wind, pan, accelerated = true)
    }

    @Test fun winterSpritesStayWithinBudgetAndSettleAfterPanning() {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val scene = VistaScene()
        val positions = floatArrayOf(.5f, pagePan(0f, .5f, width, height),
            pagePan(1f, .5f, width, height), .5f)
        fun sweep() {
            for (pan in positions) {
                scene.frame(canvas, snow, 6.0, pan)
                assertTrue(scene.sprites.accelerated)
                assertTrue(scene.sprites.pixels in 1..4 * 1024 * 1024)
            }
        }
        sweep()
        val pixels = scene.sprites.pixels
        val center = image.copy(Bitmap.Config.ARGB_8888, false)
        scene.frame(canvas, snow, 6.0, positions[1])
        assertFalse(center.sameAs(image))
        sweep()
        assertEquals(pixels, scene.sprites.pixels)
        assertTrue(center.sameAs(image))
    }

    @Test fun bothSeasonsBatchTheBranchesAcrossTheWholeGrove() {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val scene = VistaScene()
        val c = DrawCounter(image)
        for (season in listOf(original, winter)) {
            for (pan in listOf(.5f, 0f, .2f, .8f, 1f)) {
                c.reset()
                scene.frame(c, season, 2.3, pan)
                assertTrue("paths=${c.paths}", c.paths < 55)
                assertTrue("batches=${c.batches}", c.batches in 1..115)
                assertTrue(scene.sprites.pixels < 4 * 1024 * 1024)
            }
        }
    }

    @Suppress("DEPRECATION")
    @Test fun rootedFlowersStayOnTheCorrectSideOfStoneLanternsDuringPans() {
        data class Base(val x: Float, val y: Float, val scale: Float, val order: Int)
        val plants = ArrayList<Base>()
        val lamps = ArrayList<Base>()
        // At this viewport one world unit equals one pixel. Capture just the
        // three stems of each wildflower and the stone lantern sprite.
        val c = object : DrawCounter(Bitmap.createBitmap(448, 1000, Bitmap.Config.ARGB_8888)) {
            fun base(): Base {
                val xy = floatArrayOf(0f, 0f, 1f, 0f)
                matrix.mapPoints(xy)
                return Base(xy[0], xy[1], xy[2] - xy[0], plants.size + lamps.size)
            }
            override fun drawLines(pts: FloatArray, offset: Int, count: Int, paint: Paint) {
                if (count == 12) plants.add(base())
            }
            override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
                if (dst.top == -158f && dst.bottom == 9f) lamps.add(base())
            }
        }
        val scene = VistaScene()
        val art = original.art.copy(details = setOf(DetailStyle.MEADOW), accents = emptySet())
        for (s in listOf(original, winter)) for (pan in listOf(.35f, .5f, .65f)) {
            plants.clear()
            lamps.clear()
            scene.frame(c, s.withArt(art), 2.3, pan)
            assertTrue(lamps.isNotEmpty() && plants.isNotEmpty())
            assertTrue(plants.zipWithNext().all { (a, b) -> a.y <= b.y })
            for (lamp in lamps) for (plant in plants) {
                val dy = plant.y - lamp.y
                if (dy < 0f) assertTrue(plant.order < lamp.order)
                if (dy > 40f) assertTrue(plant.order > lamp.order)
                if (dy in 0f..1.84f * plant.scale) {
                    assertTrue(abs(plant.x - lamp.x) > 30f * lamp.scale + plant.scale)
                }
            }
        }
    }

    @Category(RenderTool::class)
    @Test fun commandRecordingDuringSwipes() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileBamboo"))
        val node = RenderNode("Grove")
        node.setPosition(0, 0, width, height)
        for ((name, settings) in listOf("original" to original, "winter" to winter)) {
            val scene = VistaScene()
            fun record(i: Int) {
                node.recordFrame(width, height) { canvas ->
                    val pan = pagePan(.5f + .5f * kotlin.math.sin(i * .08f), .5f, width, height)
                    scene.frame(canvas, settings, 3.0 + i / 120.0, pan)
                }
            }
            repeat(960) { record(it) }
            val times = LongArray(960) { i ->
                val start = System.nanoTime()
                record(i)
                System.nanoTime() - start
            }.sorted()
            println("Bamboo $name CPU recording median=${times[480] / 1000} p95=${times[911] / 1000} µs")
        }
    }

    @Category(RenderTool::class)
    @Test fun compareBambooAtRestAndDuringHomeSwipe() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileBamboo"))
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val still = FloatArray(36) { .5f }
        val swipe = homeSwipePositions(width, height, still.size)
        for ((name, settings) in listOf("original" to original, "winter" to winter, "winter+snow" to snow)) {
            val scene = VistaScene()
            val counted = VistaScene()
            val counter = DrawCounter(image)
            // Time the software fallback with its normal vector paths. Count
            // accelerated commands separately, without rasterizing them on CPU.
            fun render(t: Double, pan: Float) =
                scene.drawAt(canvas, settings, noon, t, t * settings.wind, pan, accelerated = false)
            fun sample(label: String, positions: FloatArray, fps: Int) {
                repeat(8) { render(6.0 + (it - 8.0) / fps, .5f) }
                val times = LongArray(positions.size) { i ->
                    val t = 6.0 + i.toDouble() / fps
                    val start = System.nanoTime()
                    render(t, positions[i])
                    System.nanoTime() - start
                }
                times.sort()
                val n = times.size
                val median = (times[(n - 1) / 2] + times[n / 2]) / 2e6
                val p95 = times[ceil(n * .95).toInt() - 1] / 1e6
                counter.reset()
                counted.frame(counter, settings, 6.0 + (n - 1.0) / fps, positions.last())
                println(String.format(Locale.ROOT,
                    "Bamboo %s %s software median=%.2f p95=%.2f max=%.2f ms GPU pixels=%d draws=%d paths=%d sprites=%d batches=%d",
                    name, label, median, p95, times.last() / 1e6, counted.sprites.pixels,
                    counter.draws, counter.paths, counter.bitmaps, counter.batches))
            }
            sample("still", still, 60)
            sample("swipe", swipe, 120)
        }
    }
}
