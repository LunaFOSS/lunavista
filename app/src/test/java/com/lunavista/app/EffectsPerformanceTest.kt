package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EffectsPerformanceTest {
    private val cache = SpriteCache()
    private val settings = VistaSettings(scene = SceneKind.LAKE, snow = 1f)
    private val night = Daylight.at(0f)
    private val accents = Accents(cache).apply { light(Illumination(0f, night, 0f)) }
    private val weather = Precipitation(Random(9))
    private val lanterns = Lanterns(settings.seed, cache)
    private val seasonal = SeasonalEffects()

    // Compare each effect in isolation. Including any landscape or counting
    // empty pixels as matches would hide missing particles and broken tints.
    private val layers = mapOf<String, (Canvas) -> Unit>(
        "Petals" to { accents.petals(it, 450f, 6.0, 1.44) },
        "White petals" to { accents.petals(it, 450f, 6.0, 1.44, white = true) },
        "Butterflies" to { accents.butterflies(it, 450f, 0f, 6f) },
        "Fireflies" to { accents.fireflies(it, 450f, 1005f, 0f, 6f) },
        "Aurora" to { seasonal.draw(it, Occasion.AURORA, 450f, 6f, night, cache) },
        "Fireworks" to { seasonal.draw(it, Occasion.FIREWORKS, 450f, 6f, night, cache) },
        "Sky lanterns" to {
            for (near in listOf(false, true)) lanterns.sky(it, 450f, 1005f, 0f, 6.0, 1.44, 1f, near)
        },
        "Water lanterns" to {
            for (near in listOf(false, true)) lanterns.water(it, 450f, 1005f, 0f, 6.0, 1.44, 1f, settings, near)
        },
        "Snow" to {
            weather.draw(it, 450f, 6.0, 1.44, settings, false, 885f, 0x3f59669a, cache)
            weather.draw(it, 450f, 6.0, 1.44, settings, true, 1000f, cache = cache)
        }
    )

    @Test fun movingEffectsFitTogetherAndBatchAcrossDepths() {
        val canvas = DrawCounter(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888))
        cache.begin(settings, 2.856f, 450f, scrubbing = false, accelerated = true)
        fun frame() {
            canvas.reset()
            for (render in layers.values) render(canvas)
            assertEquals(13, canvas.draws)
            assertEquals(canvas.draws, canvas.batches)
            assertTrue("effect pixels=${cache.pixels}", cache.pixels in 1..245_760)
        }
        frame()
        val pixels = cache.pixels
        frame()
        assertEquals(pixels, cache.pixels)
    }

    @Test fun batchesPreserveColorCoverageAndPosition() {
        val output = Bitmap.createBitmap(900, 2000, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output).apply { scale(2f, 2f) }
        val reference = IntArray(output.width * output.height)
        val actual = IntArray(reference.size)
        val boat: (Canvas) -> Unit = { accents.draw(it, 450f, 1005f, 0f, 6f, AccentStyle.SAILBOAT) }
        for ((name, draw) in layers + ("Boat" to boat)) {
            fun render(accelerated: Boolean, pixels: IntArray) {
                cache.begin(settings, 2f, 450f, scrubbing = false, accelerated = accelerated)
                output.eraseColor(Color.BLACK)
                draw(canvas)
                output.getPixels(pixels, 0, output.width, 0, 0, output.width, output.height)
            }
            render(false, reference)
            render(true, actual)
            var error = 0L
            var light = 0L
            for (i in reference.indices) {
                if (reference[i] == Color.BLACK && actual[i] == Color.BLACK) continue
                for (shift in 0..16 step 8) {
                    val expected = (reference[i] shr shift) and 255
                    val measured = (actual[i] shr shift) and 255
                    error += abs(expected - measured)
                    light += expected
                }
            }
            assertTrue(name, light > 0)
            val ratio = error.toDouble() / light
            assertTrue("$name relative error=$ratio", ratio < .20)
        }
    }
}
