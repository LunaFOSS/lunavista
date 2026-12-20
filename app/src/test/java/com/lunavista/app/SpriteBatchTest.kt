package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
class SpriteBatchTest {
    @Test fun vertexTintsMultiplyTheBitmapAndKeepPainterOrderAcrossFlushes() {
        val image = Bitmap.createBitmap(64, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(image)
        val sheet = SpriteBatch(RectF(-6f, -5f, 6f, 5f), count = 3, capacity = 2,
            columns = 2, tinted = true, permanent = true)
        val cache = SpriteCache()
        val paint = Paint()
        var builds = 0
        fun frame() {
            cache.begin(VistaSettings(), 2f, 32f, scrubbing = false, accelerated = true)
            assertTrue(sheet.draw(canvas, cache, 2f, artwork = { target, i ->
                builds++
                paint.color = when (i) {
                    0 -> Color.WHITE
                    1 -> 0x80ffffff.toInt()
                    else -> Color.YELLOW
                }
                target.drawRect(-4f, -3f, 4f, 3f, paint)
            }) {
                add(0, 10f, 10f, color = 0x8000ff00.toInt())
                add(1, 24f, 10f, color = 0x800000ff.toInt())
                add(2, 40f, 10f, color = Color.CYAN)
                add(0, 55f, 10f, sx = -2f, sy = 1f, degrees = 90f, color = Color.MAGENTA)
                add(0, 14f, 10f, color = Color.RED)
            })
        }
        repeat(2) {
            image.eraseColor(Color.TRANSPARENT)
            frame()
            assertEquals(0x8000ff00.toInt(), image.getPixel(8, 10))
            assertEquals(0x400000ff, image.getPixel(24, 10))
            assertEquals(Color.GREEN, image.getPixel(40, 10))
            assertEquals(Color.MAGENTA, image.getPixel(55, 16))
            assertEquals(Color.TRANSPARENT, image.getPixel(60, 10))
            assertEquals(Color.RED, image.getPixel(12, 10))
            assertEquals(3, builds)
            cache.relight()
        }
    }

    @Test fun unavailableBatchesLeaveTheCallerFreeToDrawNormally() {
        val image = Bitmap.createBitmap(32, 32, Bitmap.Config.ARGB_8888)
        val sheet = SpriteBatch(RectF(0f, 0f, 12f, 12f), count = 4)
        for (accelerated in listOf(false, true)) {
            val cache = SpriteCache(if (accelerated) 10 else 10_000)
            cache.begin(VistaSettings(), 1f, 32f, scrubbing = false, accelerated = accelerated)
            assertFalse(sheet.draw(Canvas(image), cache, 1f, artwork = { _, _ -> fail() }) { fail() })
            assertEquals(0, cache.pixels)
        }
    }

    @Test fun bambooGrowsInBothForestRowsAndInTheReflectedLakeBank() {
        val canvas = DrawCounter(Bitmap.createBitmap(1280, 2856, Bitmap.Config.ARGB_8888))
        val noon = LocalDateTime.of(2026, 1, 14, 12, 0)
        val scene = VistaScene()
        for (kind in listOf(SceneKind.FOREST, SceneKind.LAKE)) {
            val s = VistaSettings(scene = kind, wind = 1f, clouds = 0f)
            val custom = s.withArt(s.art.copy(trees = TreeStyle.BAMBOO, accents = emptySet(), details = emptySet()))
            for (pan in listOf(.5f, 0f, 1f, .5f)) {
                canvas.reset()
                scene.drawAt(canvas, custom, noon, 2.5, 2.5, pan, accelerated = true)
                assertTrue("$kind at $pan", canvas.batches >= 2)
                assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
            }
        }
    }
}
