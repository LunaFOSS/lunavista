package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDateTime
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BankAndFenceTest {
    private val scene = VistaScene()
    private val noon = LocalDateTime.of(2026, 4, 8, 12, 0)
    private val width = 1400

    private fun strip(settings: VistaSettings, pan: Float, y: Int, height: Int): Bitmap {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image).apply { translate(0f, -y.toFloat()) }
        scene.drawAt(canvas, settings, noon, 2.0, 2.0 * settings.wind, pan,
            heightPx = 1000, accelerated = true)
        return image
    }

    @Test fun bankPlantingsLeaveLanternsAndTrunksClear() {
        val garden = VistaSettings(scene = SceneKind.GARDEN, autoTime = false, wind = 1f)
        val full = garden.withArt(garden.art.copy(accents = emptySet()))
        val bare = full.withArt(full.art.copy(details = emptySet()))
        val ground = bare.withArt(bare.art.copy(trees = TreeStyle.NONE, landmarks = false))
        for (pan in listOf(.25f, .5f, .75f)) {
            fun pixels(settings: VistaSettings) = IntArray(width * 70).also {
                strip(settings, pan, 862, 70).getPixels(it, 0, width, 0, 0, width, 70)
            }
            val plain = pixels(ground)
            val bank = pixels(bare)
            val planted = pixels(full)
            var count = 0
            for (i in bank.indices) {
                if (bank[i] == plain[i]) continue
                count++
                assertEquals(bank[i], planted[i])
            }
            assertTrue(count > 0)
        }
    }

    @Test fun meadowFenceStaysInFrontOfTheMoreDistantTree() {
        val meadow = VistaSettings(scene = SceneKind.MEADOW, autoTime = false, wind = 0f)
        val full = meadow.withArt(meadow.art.copy(trees = TreeStyle.CLASSIC, accents = emptySet()))
        val noTree = full.withArt(full.art.copy(trees = TreeStyle.NONE))
        val noFence = full.withArt(full.art.copy(landmarks = false))
        // The right-hand post at (1772, 783) crosses the trunk rooted at y=757.
        for (pan in listOf(.4f, .5f, .6f)) {
            val offset = (pan - .5f) * travelPixels(width, 1000)
            val x = (1772f - (WORLD - width) * .5f - offset * .675f).roundToInt()
            val post = strip(noTree, pan, 753, 8).getPixel(x, 0)
            assertTrue(post != strip(noFence, pan, 753, 8).getPixel(x, 0))
            assertEquals(post, strip(full, pan, 753, 8).getPixel(x, 0))
        }
    }
}
