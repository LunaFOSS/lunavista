package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDateTime
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SakuraSwipeTest {
    private val noon = LocalDateTime.of(2026, 4, 8, 12, 0)
    private val sakura = VistaSettings(scene = SceneKind.SAKURA, autoTime = false,
        wind = 1f, clouds = 0f, occasion = Occasion.NONE)

    @Test fun startingAtEitherEdgeWarmsBothArchesAndAllOrchardVariants() {
        val c = DrawCounter(Bitmap.createBitmap(1280, 2856, Bitmap.Config.ARGB_8888))
        val trees = sakura.withArt(sakura.art.copy(landmarks = false, details = emptySet(), accents = emptySet()))
        for ((edge, s) in listOf(0f to trees, 1f to trees.copy(seed = -153))) {
            val scene = VistaScene()
            fun frame(pan: Float) {
                c.reset()
                scene.drawAt(c, s, noon, 5.0, 5.0, pan, accelerated = true)
                assertTrue("Uncached crowns at $pan, paths=${c.paths}", c.paths < 65)
                assertTrue(scene.sprites.pixels in 1..4 * 1024 * 1024)
            }
            frame(edge)
            val pixels = scene.sprites.pixels
            for (pan in listOf(.25f, .5f, .75f, 1f - edge, edge)) {
                frame(pan)
                assertEquals("Unexpected allocation at $pan", pixels, scene.sprites.pixels)
            }
        }
    }

    @Test fun crownsAndLawnStayAlignedAtTheEndsOfThePanorama() {
        val cached = VistaScene()
        val vector = VistaScene()
        // Exercise both edges of the sheared ground, the two framing trees
        // at full wind and a second layout with a different seed and light.
        for ((w, h, s) in listOf(Triple(1280, 2856, sakura),
            Triple(1680, 1090, sakura.copy(seed = -153, minutes = 322)))) {
            val reference = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val expected = IntArray(w)
            val actual = IntArray(w)
            for ((i, pan) in listOf(0f, .5f, 1f).withIndex()) {
                val t = 1.1 + i * 2.4
                image.eraseColor(0)
                cached.drawAt(Canvas(image), s, noon, t, t, pan, accelerated = true)
                vector.drawAt(Canvas(reference), s, noon, t, t, pan, accelerated = false)
                var error = 0L
                for (y in 0 until h) {
                    image.getPixels(actual, 0, w, 0, y, w, 1)
                    reference.getPixels(expected, 0, w, 0, y, w, 1)
                    for (x in 0 until w) {
                        val a = actual[x]
                        val b = expected[x]
                        if (a ushr 24 != 255) fail("Unpainted at $x,$y for $w x $h pan=$pan")
                        error += abs((a and 255) - (b and 255)) +
                            abs(((a shr 8) and 255) - ((b shr 8) and 255)) +
                            abs(((a shr 16) and 255) - ((b shr 16) and 255))
                    }
                }
                val difference = error / (w * h * 3.0)
                assertTrue("$w x $h pan=$pan error=$difference", difference < 2.0)
            }
        }
    }
}
