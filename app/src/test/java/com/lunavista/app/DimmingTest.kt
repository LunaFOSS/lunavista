package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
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
class DimmingTest {
    private val noon = LocalDateTime.of(2026, 5, 10, 12, 0)
    private val scene = VistaScene()

    private fun frame(s: VistaSettings, date: LocalDateTime = noon, gpu: Boolean = true): Bitmap {
        val image = createBitmap(360, 800)
        scene.drawAt(Canvas(image), s, date, 5.7, 5.7 * s.wind, .48f, accelerated = gpu)
        return image
    }

    @Test fun everySceneDimsAllLayersWithoutChangingItsAndroidColorsOrTextures() {
        for (kind in SceneKind.entries) {
            val original = VistaSettings(scene = kind, snow = .55f, fog = .12f, winterBamboo = true,
                occasion = Occasion.RAINBOW)
            val reference = frame(original)
            val budget = scene.sprites.pixels
            val dimmed = original.withDimming(Dimming(enabled = true))
            val sample = AndroidPalette.choose(original, noon, null)
            assertEquals(sample, AndroidPalette.choose(dimmed, noon, sample))
            val dark = frame(dimmed)
            assertFalse(kind.label, reference.sameAs(dark))
            assertTrue(kind.label, reference.sameAs(frame(original.withDimming(Dimming(false, 45, true)))))
            assertEquals(budget, scene.sprites.pixels)
            Canvas(reference).drawColor(Color.argb(64, 0, 0, 0))
            assertTrue(kind.label, reference.sameAs(dark))
        }
    }

    @Test fun easingUsesTheSceneClockAndWorksInTheSoftwarePreview() {
        val plain = VistaSettings(scene = SceneKind.SAKURA)
        val adaptive = plain.withDimming(Dimming(true, 40, true))
        val morning = noon.withHour(6)
        val midnight = noon.withHour(0)
        fun still(s: VistaSettings, time: LocalDateTime) = frame(s, time, gpu = false)
        assertTrue(still(plain, midnight).sameAs(still(adaptive, midnight)))
        assertFalse(still(plain, midnight).sameAs(still(plain.withDimming(Dimming(true, 40)), midnight)))
        assertTrue(still(plain.withDimming(Dimming(true, 20)), morning).sameAs(still(adaptive, morning)))
        assertTrue(still(plain.withDimming(Dimming(true, 40)), noon).sameAs(still(adaptive, noon)))
        for (time in listOf(morning, midnight, noon)) {
            val manual = adaptive.copy(minutes = time.hour * 60, autoTime = false)
            assertTrue(still(manual, noon).sameAs(still(adaptive, time)))
        }
    }

    @Test fun dimmingIsClippedToTheCurrentViewport() {
        val w = 336
        val h = 746
        val sheet = createBitmap(w * 2, h)
        val canvas = Canvas(sheet)
        val views = listOf(VistaSettings(scene = SceneKind.BAMBOO, winterBamboo = true),
            VistaSettings(scene = SceneKind.BEACH))
        for (s in views) {
            scene.drawAt(canvas, s, noon, 4.0, .96, .5f, w, h, accelerated = true)
            val left = Bitmap.createBitmap(sheet, 0, 0, w, h)
            canvas.withTranslation(w.toFloat(), 0f) {
                scene.drawAt(canvas, s.withDimming(Dimming(true, 45)), noon, 4.0, .96, .5f, w, h, accelerated = true)
            }
            assertTrue(s.scene.label, left.sameAs(Bitmap.createBitmap(sheet, 0, 0, w, h)))
            val bright = Color.blue(left.getPixel(w / 2, h / 3))
            val dim = Color.blue(sheet.getPixel(w + w / 2, h / 3))
            assertEquals(bright * .55, dim.toDouble(), 2.0)
        }
    }
}
