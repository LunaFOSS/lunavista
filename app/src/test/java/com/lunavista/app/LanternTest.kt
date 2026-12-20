package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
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
class LanternTest {
    private val now = LocalDateTime.of(2026, 8, 16, 19, 0)
    private val sky = AccentStyle.SKY_LANTERNS
    private val water = AccentStyle.TORO_NAGASHI

    private fun view(kind: SceneKind, vararg lanterns: AccentStyle): VistaSettings {
        val s = VistaSettings(scene = kind, autoTime = false, minutes = 19 * 60)
        return s.withArt(s.art.copy(accents = s.art.accents + lanterns))
    }

    @Test fun eachEffectStaysInItsOwnPartOfTheLandscape() {
        val w = 360
        val h = 800
        val pixels = IntArray(w * h)
        val reference = IntArray(w * h)
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val renderer = VistaScene()
        fun render(s: VistaSettings, data: IntArray) {
            renderer.drawAt(Canvas(b), s, now, 4.0, .96, .5f, accelerated = true)
            b.getPixels(data, 0, w, 0, 0, w, h)
        }
        for (kind in SceneKind.entries) {
            val base = view(kind)
            assertFalse(water in base.art.accents || sky in base.art.accents)
            render(base, reference)
            render(view(kind, sky), pixels)
            assertFalse(kind.label, pixels.contentEquals(reference))
            assertTrue(kind.label, (w * h / 2 until pixels.size).all { pixels[it] == reference[it] })
            render(view(kind, water), pixels)
            assertEquals(kind.label, kind.hasWater, !pixels.contentEquals(reference))
            assertTrue(kind.label, (0 until w * h / 2).all { pixels[it] == reference[it] })
            render(base, pixels)
            assertArrayEquals(kind.label, reference, pixels)
        }
    }

    @Test fun bothStreamsMoveSmoothlyAfterDaysAndRepeatAtTheSameTime() {
        val settings = view(SceneKind.SHRINE, sky, water)
        val cache = SpriteCache()
        val lanterns = Lanterns(settings.seed, cache)
        fun render(t: Double, flying: Boolean): Bitmap {
            val b = Bitmap.createBitmap(900, 2000, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.scale(2f, 2f)
            cache.begin(settings, 2f, 450f, scrubbing = false, accelerated = true)
            for (near in listOf(false, true)) {
                if (flying) lanterns.sky(c, 450f, 1005f, 0f, t, t * .24, 1f, near)
                else lanterns.water(c, 450f, 1005f, 0f, t, t * .24, 1f, settings, near)
            }
            return b
        }
        val t = 86400.0 * 5
        for (flying in listOf(true, false)) {
            val a = render(t, flying)
            assertFalse(a.sameAs(render(t + 1.0 / 60, flying)))
            assertTrue(a.sameAs(render(t, flying)))
        }
        assertTrue(cache.pixels in 1..100_000)
    }
}
