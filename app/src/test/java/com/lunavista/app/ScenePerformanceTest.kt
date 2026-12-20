package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import java.time.LocalDateTime
import java.util.Locale
import kotlin.math.sin
import org.junit.Assert.assertTrue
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
class ScenePerformanceTest {
    private val now = LocalDateTime.of(2026, 1, 14, 12, 0)
    private val width = 1280
    private val height = 2856

    private fun scenarios(kind: SceneKind): List<Pair<String, VistaSettings>> {
        val defaults = VistaSettings(scene = kind, autoTime = false, occasion = Occasion.NONE)
        val night = defaults.copy(minutes = 60)
        val stacked = night.copy(rain = .7f, snow = .85f, wind = .8f, clouds = 1f, fog = .45f,
            winterBamboo = true, occasion = Occasion.FIREWORKS)
            .withDimming(Dimming(enabled = true))
            .withArt(night.art.copy(stars = StarStyle.DUST,
                accents = AccentStyle.entries.filterTo(mutableSetOf()) { it.available(kind) },
                details = DetailStyle.entries.filterTo(mutableSetOf()) { it.available(kind) }))
        return listOf("day" to defaults, "soft" to night.withLook(Look.SOFT),
            "graphic" to night.withLook(Look.GRAPHIC),
            "rain" to defaults.copy(minutes = 1120, clouds = .8f, rain = 1f, wind = .55f),
            "snow" to night.copy(winterBamboo = true, snow = 1f, clouds = .65f),
            "stacked" to stacked)
    }

    private fun VistaScene.record(c: Canvas, s: VistaSettings, i: Int) {
        val pan = pagePan(.5f + .5f * sin(i * .08f), .5f, width, height)
        val t = 5.0 + i / 120.0
        drawAt(c, s, now, t, t * s.wind, pan, accelerated = true)
    }

    // Separate command counts from the timing run. Recording a RenderNode
    // exercises the CPU side of the hardware path, without timing a device GPU.
    @Test fun allScenesDuringSwipes() {
        val profile = System.getProperty("vista.profileScenes")
        val benchmark = profile == "true" || profile == "images"
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val counter = DrawCounter(image)
        val node = RenderNode("Vista")
        node.setPosition(0, 0, width, height)
        // Exercise every scene before collecting CPU samples so the first
        // few settings do not pay for loading the shared drawing classes.
        if (benchmark) {
            val warm = VistaScene()
            for (kind in SceneKind.entries) {
                for ((_, s) in scenarios(kind)) repeat(900) { i ->
                    node.recordFrame(width, height) { warm.record(it, s, i) }
                }
            }
        }
        for (kind in SceneKind.entries) {
            for ((name, settings) in scenarios(kind)) {
                val scene = VistaScene()
                val count = if (benchmark) 80 else 5
                counter.reset()
                repeat(count) { scene.record(counter, settings, it) }
                assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
                // Generous limits catch accidental loss of batching without
                // relying on elapsed-time assertions on a shared build host.
                val limit = if (name == "day") 300 else 500
                assertTrue("$kind $name draws ${counter.draws / count}",
                    counter.draws < count * limit)
                if (!benchmark) continue
                fun frame(i: Int) {
                    node.recordFrame(width, height) { scene.record(it, settings, i) }
                }
                repeat(1200) { frame(it) }
                val times = LongArray(480) {
                    val start = System.nanoTime()
                    frame(it)
                    System.nanoTime() - start
                }
                times.sort()
                println(String.format(Locale.ROOT, "scene,%s,%s,%.1f,%.1f,%.1f,%d,%.1f,%.1f", kind, name,
                    counter.draws.toFloat() / count, counter.paths.toFloat() / count,
                    counter.batches.toFloat() / count, scene.sprites.pixels, times[240] / 1e3, times[455] / 1e3))
                if (profile == "images") {
                    image.eraseColor(0)
                    scene.record(Canvas(image), settings, 32)
                    image.export("scenes/${kind}_$name")
                }
            }
        }
    }

    @Test fun flowerBladesRemainAnchoredAndTrackWind() {
        val original = VistaSettings(scene = SceneKind.FOREST, autoTime = false, clouds = 0f)
        val s = original.withArt(original.art.copy(trees = TreeStyle.NONE, peaks = PeakStyle.NONE,
            sky = SkyStyle.NONE, accents = emptySet()))
        val size = 900
        val image = Bitmap.createBitmap(size, 2000, Bitmap.Config.ARGB_8888)
        val scene = VistaScene()
        val canvas = Canvas(image)
        fun strip(settings: VistaSettings, pan: Float, hardware: Boolean): IntArray {
            scene.drawAt(canvas, settings, now, 5.1, 1.1, pan, accelerated = hardware)
            return IntArray(size * 240).also { image.getPixels(it, 0, size, 0, 1760, size, 240) }
        }
        for (pan in listOf(.1f, .5f, .9f)) {
            for (wind in listOf(0f, .25f, 1f)) {
                val settings = s.copy(wind = wind)
                val vector = strip(settings, pan, false)
                val mesh = strip(settings, pan, true)
                var total = 0L
                for (i in vector.indices) for (shift in 0..16 step 8) {
                    total += kotlin.math.abs(((mesh[i] shr shift) and 255) - ((vector[i] shr shift) and 255))
                }
                val error = total / (vector.size * 3.0)
                assertTrue("pan=$pan wind=$wind difference=$error", error < 2.0)
            }
        }
    }

    @Category(RenderTool::class)
    @Test fun customTreeAndMountainCombinations() {
        assumeTrue(System.getProperty("vista.profileScenes") == "custom")
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val counter = DrawCounter(image)
        for (kind in SceneKind.entries) {
            val scene = VistaScene()
            val loaded = scenarios(kind).last().second
            for (trees in TreeStyle.entries) for (peaks in PeakStyle.entries) {
                val s = loaded.withArt(loaded.art.copy(trees = trees, peaks = peaks))
                counter.reset()
                repeat(5) { scene.record(counter, s, it * 20) }
                assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
                println("custom,$kind,$trees,$peaks,${counter.draws / 5},${counter.paths / 5},${scene.sprites.pixels}")
            }
        }
    }
}
