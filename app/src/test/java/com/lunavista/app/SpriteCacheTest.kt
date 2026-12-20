package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SpriteCacheTest {
    private val now = LocalDateTime.of(2026, 9, 3, 18, 33)

    @Test fun reuseAcrossShiftsRespectsNewLightAndPixelBudget() {
        val s = VistaSettings()
        val cache = SpriteCache(100)
        val image = Bitmap.createBitmap(40, 32, Bitmap.Config.ARGB_8888)
        val c = Canvas(image)
        val sprite = Sprite(0f, 0f, 5f, 5f)
        var calls = 0
        fun draw(color: Int) = cache.draw(c, sprite, 2f) {
            calls++
            it.drawColor(color)
        }
        cache.begin(s, 2f, 20f, scrubbing = false, accelerated = true)
        draw(Color.RED)
        c.translate(10f, 5f)
        draw(Color.RED)
        assertEquals(1, calls)
        assertEquals(Color.RED, image.getPixel(12, 7))
        cache.relight()
        draw(Color.BLUE)
        assertEquals(Color.BLUE, image.getPixel(12, 7))
        assertEquals(2, calls)
        assertEquals(100, cache.pixels)
        cache.draw(c, Sprite(5f, 0f, 9f, 4f), 2f) { assertSame(c, it) }
        cache.begin(s.copy(scene = SceneKind.MEADOW), 2f, 20f, scrubbing = true, accelerated = true)
        assertEquals(0, cache.pixels)
        cache.draw(c, sprite, 2f) { assertSame(c, it) }
        assertEquals(0, cache.pixels)
    }

    @Test fun tinyDeviceTimeStepsSpreadUploadsAndExplicitRelightingIsImmediate() {
        val cache = SpriteCache()
        val s = VistaSettings()
        val canvas = Canvas(Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888))
        val big = Sprite(0f, 0f, 640f, 640f)
        val small = Sprite(0f, 0f, 16f, 16f)
        var builds = 0
        fun frame(panning: Boolean = false) {
            cache.begin(s, 1f, 32f, scrubbing = false, accelerated = true, panning = panning)
            cache.draw(canvas, big, 1f) { builds++ }
            cache.draw(canvas, small, 1f) { builds++ }
        }
        frame()
        assertEquals(2, builds)
        cache.relight(gradual = true)
        frame(panning = true)
        assertEquals(2, builds)
        frame()
        assertEquals(3, builds)
        frame(panning = true)
        assertEquals(3, builds)
        frame()
        assertEquals(4, builds)
        cache.relight()
        frame(panning = true)
        assertEquals(6, builds)
        cache.relight(gradual = true)
        frame(panning = true)
        val unseen = Sprite(0f, 0f, 20f, 20f)
        cache.draw(canvas, unseen, 1f) { builds++ }
        assertEquals(7, builds)
        cache.relight(gradual = true)
        frame(panning = true)
        assertEquals(9, builds)
    }

    @Test fun acceleratedLayersSurvivePanningRelightingAndSceneChanges() {
        val bitmap = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        val reference = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
        val shared = VistaScene()
        val pixels = IntArray(540 * 1200)
        fun render(scene: VistaScene, b: Bitmap, settings: VistaSettings, pan: Float) {
            b.eraseColor(0)
            scene.drawAt(Canvas(b), settings, now, 2.75, 2.75 * settings.wind, pan, accelerated = true)
            assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
        }
        for (kind in SceneKind.entries) {
            val s = VistaSettings(scene = kind, autoTime = false, minutes = 1080, rain = .7f)
            render(shared, bitmap, s, 0f)
            render(shared, bitmap, s, 1f)
            val changed = s.copy(minutes = 240, snow = .4f)
            render(shared, bitmap, changed, .5f)
            render(VistaScene(), reference, changed, .5f)
            assertTrue("stale texture in $kind", reference.sameAs(bitmap))
            bitmap.getPixels(pixels, 0, 540, 0, 0, 540, 1200)
            assertTrue("unpainted pixels in $kind", pixels.all { it ushr 24 == 255 })
        }
    }

    @Test fun resizingWithSameAspectRatioAndChangingSeedsIndependentlyRegeneratesScenery() {
        val scene = VistaScene()
        val settings = VistaSettings(scene = SceneKind.LAKE, seed = 26)
        val small = Bitmap.createBitmap(520, 1040, Bitmap.Config.ARGB_8888)
        val large = Bitmap.createBitmap(810, 1620, Bitmap.Config.ARGB_8888)
        val reference = Bitmap.createBitmap(810, 1620, Bitmap.Config.ARGB_8888)
        scene.draw(Canvas(small), settings, now, 1.3f, .5f)
        for (s in listOf(settings, settings.copy(seed = 18), settings.withLook(Look.GRAPHIC))) {
            scene.draw(Canvas(large), s, now, 1.3f, .5f)
            VistaScene().draw(Canvas(reference), s, now, 1.3f, .5f)
            assertTrue(reference.sameAs(large))
        }
    }
}
