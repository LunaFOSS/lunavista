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
class WinterBambooTest {
    private val now = LocalDateTime.of(2026, 1, 14, 12, 0)
    private val original = VistaSettings(scene = SceneKind.BAMBOO, autoTime = false)
    private val snow = original.copy(winterBamboo = true)

    @Test fun changeSeasonImmediatelyWithoutMovingTheCameraOrChangingOtherScenes() {
        val renderer = VistaScene()
        fun view(s: VistaSettings, scene: VistaScene = renderer, pan: Float = .5f): Bitmap {
            val b = Bitmap.createBitmap(540, 1200, Bitmap.Config.ARGB_8888)
            scene.drawAt(Canvas(b), s, now, 3.0, .72, pan, accelerated = true)
            assertTrue(scene.sprites.pixels in 1..4 * 1024 * 1024)
            return b
        }
        val before = view(original)
        val covered = view(snow)
        assertFalse(before.sameAs(covered))
        assertTrue(view(snow, VistaScene()).sameAs(covered))
        assertTrue(before.sameAs(view(original)))
        for (look in Look.entries) {
            val night = snow.withLook(look).copy(minutes = 60, seed = 99, snow = .45f)
            view(night, pan = 0f)
            assertTrue(view(night, pan = 1f).sameAs(view(night, VistaScene(), 1f)))
        }
        val garden = original.copy(scene = SceneKind.GARDEN)
        assertTrue(view(garden.copy(winterBamboo = true)).sameAs(view(garden, VistaScene())))
    }
}
