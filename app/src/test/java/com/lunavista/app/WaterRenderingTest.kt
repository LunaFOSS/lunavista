package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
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
class WaterRenderingTest {
    @Test fun batchedSunlightFollowsTheVectorReflectionAcrossEveryWaterStyle() {
        val settings = VistaSettings(scene = SceneKind.BEACH)
        val cache = SpriteCache()
        val water = Water(settings.seed, cache)
        val image = Bitmap.createBitmap(900, 540, Bitmap.Config.ARGB_8888)
        val c = Canvas(image).apply {
            scale(2f, 2f)
            translate(0f, -510f)
        }
        val counter = DrawCounter(image)
        for (style in WaterStyle.entries) {
            val s = settings.withArt(settings.art.copy(water = style))
            val minute = 720f + 240f * style.ordinal
            water.light(Illumination(minute, s.lightAt(minute), .15f), s.scene)
            cache.relight()
            fun render(accelerated: Boolean, sun: Float): IntArray {
                cache.begin(s, 2f, 450f, scrubbing = false, accelerated = accelerated)
                image.eraseColor(Color.BLACK)
                water.draw(c, 450f, 1000f, sun, 2.75f, s)
                return IntArray(900 * 540).also { image.getPixels(it, 0, 900, 0, 0, 900, 540) }
            }
            val reference = render(false, 218f)
            val noSun = render(false, -200f)
            val batched = render(true, 218f)
            // Allow antialiasing differences at the edges. A missing, mistinted
            // or displaced reflection would leave a much larger error.
            val light = difference(reference, noSun)
            val error = difference(reference, batched)
            assertTrue("$style error=$error light=$light", light > 0 && error * 3 < light)
            counter.reset()
            water.draw(counter, 450f, 1000f, 218f, 2.75f, s)
            assertEquals(2, counter.batches)
            assertEquals(0, counter.paths)
            assertTrue(counter.draws <= 4)
        }
    }

    private fun difference(first: IntArray, second: IntArray): Long {
        var sum = 0L
        for (i in first.indices) {
            val a = first[i]
            val b = second[i]
            if (a == b) continue
            sum += abs((a and 255) - (b and 255))
            sum += abs((a shr 8 and 255) - (b shr 8 and 255))
            sum += abs((a shr 16 and 255) - (b shr 16 and 255))
        }
        return sum
    }

    @Test fun drySandFullyCoversTheShorterFoamLayersEvenInStrongWind() {
        val water = Water(782, SpriteCache())
        water.light(Illumination(720f, Daylight.at(720f), 0f), SceneKind.BEACH)
        val sand = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW }
        // Inspect only the strip straddling the last row of wet sand.
        val image = Bitmap.createBitmap(2800, 12, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(2800 * 12)
        val c = Canvas(image).apply { translate(0f, -854f) }
        for (style in WaterStyle.entries) for (i in 0..3) {
            image.eraseColor(Color.TRANSPARENT)
            water.tide(c, 2800f, -170.25f, i * 7.71f, 1f, sand, style)
            image.getPixels(pixels, 0, 2800, 0, 0, 2800, 12)
            assertTrue("$style at $i", pixels.all { it == sand.color })
        }
    }
}
