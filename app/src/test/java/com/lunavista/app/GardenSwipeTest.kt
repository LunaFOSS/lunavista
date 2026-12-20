package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDateTime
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
class GardenSwipeTest {
    private val now = LocalDateTime.of(2026, 6, 22, 18, 20)
    private val garden = VistaSettings(scene = SceneKind.GARDEN)

    @Test fun cherryColorsStayCurrentAfterAFullDayAndWhenChangingScenes() {
        val shared = VistaScene()
        for (scene in listOf(SceneKind.SAKURA, SceneKind.GARDEN)) {
            val w = if (scene == SceneKind.SAKURA) 760 else 480
            val h = if (scene == SceneKind.SAKURA) 348 else 1072
            val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val reference = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            for (minute in listOf(350, 720, 1100, 0, 350)) {
                val s = garden.copy(scene = scene, autoTime = false, minutes = minute)
                shared.draw(Canvas(frame), s, now, 2f, .5f)
                VistaScene().draw(Canvas(reference), s, now, 2f, .5f)
                assertTrue("$scene at $minute", frame.sameAs(reference))
            }
        }
    }

    @Category(RenderTool::class)
    @Test fun profileSakuraSlider() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileGarden"))
        val setting = VistaSettings(scene = SceneKind.SAKURA, autoTime = false)
        val preview = Bitmap.createBitmap(1280, 587, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(preview)
        val scene = VistaScene()
        fun sweep() = LongArray(60) { i ->
            val start = System.nanoTime()
            scene.draw(canvas, setting.copy(minutes = i * 24), now, i / 60f, .5f)
            System.nanoTime() - start
        }
        sweep()
        val samples = (sweep() + sweep()).sorted()
        println("Sakura slider, CPU draw in ms, median=${samples[60] / 1e6}, p95=${samples[113] / 1e6}")
    }

    // Time identical swipes on a software Canvas. Device pacing requires hardware measurements.
    @Category(RenderTool::class)
    @Test fun profileGardenSwipe() {
        assumeTrue(java.lang.Boolean.getBoolean("vista.profileGarden"))
        val w = 1280
        val h = 2856
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frame)
        val scene = VistaScene()
        val pan = FloatArray(60) { i -> pagePan(i / 59f, .5f, w, h) }
        fun sweep() = LongArray(pan.size) { i ->
            val start = System.nanoTime()
            scene.draw(canvas, garden, now, i / 120f, pan[i])
            System.nanoTime() - start
        }
        sweep()
        val samples = (sweep() + sweep()).sorted()
        println("Garden, CPU draw in ms, median=${samples[60] / 1e6}, p95=${samples[113] / 1e6}")
    }
}
