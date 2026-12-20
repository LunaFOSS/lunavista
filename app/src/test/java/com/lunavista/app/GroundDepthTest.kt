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
class GroundDepthTest {
    private val date = LocalDateTime.of(2026, 4, 3, 0, 37)
    private val cherry = VistaSettings(scene = SceneKind.SAKURA, autoTime = false,
        minutes = 37, occasion = Occasion.NONE)
    private val sakura = cherry.withArt(cherry.art.copy(accents = emptySet()))

    @Test fun rootedPlantsCannotPaintOverTheFrontCherriesOrLanterns() {
        // Airborne petals are allowed to pass in front, so isolate the planted details.
        val width = 810
        val height = 1800
        val image = Bitmap.createBitmap(width, 630, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image).apply { translate(0f, -1170f) }
        val scene = VistaScene()
        for (hardware in listOf(true, false)) for (pan in listOf(.12f, .28f, .4f, .5f, .6f, .72f, .88f)) {
            val s = sakura.copy(wind = 1f)
            fun pixels(details: Set<DetailStyle>): IntArray {
                val settings = s.withArt(s.art.copy(details = details))
                scene.drawAt(canvas, settings, date, 8.0, 8.0, pan, width, height,
                    accelerated = hardware, panning = true)
                return IntArray(width * image.height).also {
                    image.getPixels(it, 0, width, 0, 0, width, image.height)
                }
            }
            val bare = pixels(emptySet())
            for (details in listOf(setOf(DetailStyle.MEADOW), setOf(DetailStyle.ROCK, DetailStyle.MEADOW))) {
                val planted = pixels(details)
                var checked = 0
                var changed = 0
                for (i in bare.indices) {
                    if (bare[i] != planted[i]) changed++
                    val color = bare[i] and 0xffffff
                    // At 00:37 these are the solid wood and bark fills. Only
                    // lanterns have an amber core this bright on the ground.
                    val wood = color == 0x130f29 || color == 0x2c2046
                    val lantern = color shr 16 > 235 && (color shr 8 and 255) > 110
                    if (!wood && !lantern) continue
                    // Allow the antialiased edges to pick up a hint of what is behind them.
                    val covered = (0..16 step 8).any { shift ->
                        kotlin.math.abs((bare[i] shr shift and 255) - (planted[i] shr shift and 255)) > 6
                    }
                    if (covered) fail("detail on ${if (wood) "trunk" else "lamp"} at " +
                        "${i % width},${i / width} pan=$pan details=$details accelerated=$hardware")
                    checked++
                }
                assertTrue("missing objects at $pan", checked > 1_000)
                assertTrue("missing plantings at $pan", changed > 500)
            }
        }
    }

    @Test fun distantForestDetailsTrackTheVisibleRidge() {
        val forest = VistaSettings(scene = SceneKind.FOREST, nearbyTrees = false, wind = 0f)
        val s = forest.withArt(forest.art.copy(details = setOf(DetailStyle.ROCK), accents = emptySet()))
        val terrain = Terrain(s.seed)
        terrain.light(s.lightAt(720f), 720f, 0f, s.scene, s.art.peaks, false)
        fun ground(offset: Float): Bitmap {
            val image = Bitmap.createBitmap(620, 128, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image).apply { translate(0f, -872f) }
            terrain.front(canvas, 620f, 920f, offset, s, 0.0, 0.0)
            return image
        }
        val initial = ground(0f)
        val shifted = ground(100f)
        assertFalse(initial.sameAs(shifted))
        // Ignore a shadow's width at either edge, where rasterization clips a rock.
        val margin = 90
        assertTrue(Bitmap.createBitmap(initial, margin + 48, 0, 572 - 2 * margin, 128)
            .sameAs(Bitmap.createBitmap(shifted, margin, 0, 572 - 2 * margin, 128)))
    }
}
