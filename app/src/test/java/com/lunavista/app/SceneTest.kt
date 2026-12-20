package com.lunavista.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDateTime
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SceneTest {
    private val base = VistaSettings(scene = SceneKind.FOREST).withArt(
        Art(TreeStyle.CLASSIC, PeakStyle.CLASSIC, StarStyle.CLASSIC, CloudStyle.CLASSIC,
            SkyStyle.NONE, WaterStyle.SILK, emptySet(), palette = SkyPalette.CLASSIC)
    )
    private val noon = LocalDateTime.of(2026, 12, 19, 12, 0)
    private fun frame(minute: Int, pan: Float = .5f, s: VistaSettings = base,
                      width: Int = 1080, height: Int = 440): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        VistaScene().draw(Canvas(bmp), s.copy(autoTime = false, minutes = minute), noon, 3.7f, pan)
        return bmp
    }

    @Test fun dailyLightIsContinuousAcrossDawnDuskAndMidnight() {
        assertEquals(Daylight.at(0f), Daylight.at(1440f))
        assertEquals(Daylight.at(330f), Daylight.at(1110f))
        assertNotEquals(Daylight.at(270f), Daylight.at(330f))
        for (m in 0..1439) {
            val a = Daylight.at(m.toFloat())
            val b = Daylight.at(m + 1f)
            for (shift in listOf(16, 8, 0)) {
                assertTrue(abs(((a.horizon shr shift) and 255) - ((b.horizon shr shift) and 255)) <= 3)
            }
        }
        assertEquals(720f, base.lightMinute(noon), .01f)
        assertEquals(0f, base.copy(autoTime = false, minutes = 0).lightMinute(noon), .01f)
    }

    @Test fun staticWallpaperReportsChosenPaletteAcrossSettingsAndRestarts() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fixed = base.copy(shareDynamicColors = false, staticColor = 0xff803b92.toInt(), colorThreshold = 7)
        ProfileStore(context).save(fixed)
        val service = Robolectric.buildService(VistaWallpaper::class.java).create()
        val engine = service.get().onCreateEngine()
        val palette = engine.onComputeColors()
        val changed = fixed.copy(autoTime = false, minutes = 284, wind = .8f, seed = 96,
            autoScroll = true, tilt = true, occasion = Occasion.RAINBOW)
            .withArt(fixed.art.copy(stars = StarStyle.NONE))
        ProfileStore(context).save(changed)
        assertEquals(changed, VistaSettings.load(context))
        assertEquals(fixed.staticColor, palette?.primaryColor?.toArgb())
        assertEquals(palette, engine.onComputeColors())
        assertEquals(palette, service.get().onCreateEngine().onComputeColors())
        service.destroy()
    }

    @Test fun systemGetsOpaqueSkyWhenApplyingWallpaperAtDifferentTimes() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val service = Robolectric.buildService(VistaWallpaper::class.java).create()
        val palette = listOf(0, 350, 720).map { minute ->
            val s = base.copy(autoTime = false, minutes = minute)
            ProfileStore(context).save(s)
            val color = service.get().onCreateEngine().onComputeColors()!!.primaryColor.toArgb()
            assertEquals(255, color ushr 24)
            assertEquals(AndroidPalette.skyColor(s, noon), color)
            color
        }
        assertEquals(3, palette.distinct().size)
        service.destroy()
    }

    @Test fun scenesCoverTheViewportAtThePanLimitsAndWithLayersHidden() {
        val scene = VistaScene()
        for ((width, height) in listOf(390 to 820, 864 to 305)) {
            val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            val pixels = IntArray(width * height)
            fun checkFrame(settings: VistaSettings, pan: Float, accelerated: Boolean) {
                image.eraseColor(0)
                scene.drawAt(canvas, settings, noon, 7.33, 7.33 * settings.wind, pan, accelerated = accelerated)
                image.getPixels(pixels, 0, width, 0, 0, width, height)
                val gap = pixels.indexOfFirst { it ushr 24 != 255 }
                if (gap >= 0) fail("${settings.scene} ${width}x$height at pan=$pan, accelerated=$accelerated " +
                    "has a gap at ${gap % width}, ${gap / width}")
            }
            for (kind in SceneKind.entries) {
                val full = VistaSettings(scene = kind, seed = -237, wind = 1f, winterBamboo = true)
                val bare = VistaSettings(scene = kind, seed = 11, clouds = 0f).withArt(full.art.copy(
                    trees = TreeStyle.NONE, peaks = PeakStyle.NONE, details = emptySet(),
                    accents = emptySet(), landmarks = false))
                for (pan in listOf(0f, 1f)) {
                    checkFrame(full, pan, accelerated = true)
                    checkFrame(bare, pan, accelerated = false)
                    if (kind == SceneKind.FOREST) {
                        checkFrame(bare.copy(distantTrees = false), pan, accelerated = false)
                        checkFrame(bare.copy(nearbyTrees = false), pan, accelerated = false)
                    }
                }
            }
        }
    }

    @Test fun classicForestLayersMatchTheReferenceImages() {
        fun reference(file: String) = checkNotNull(javaClass.getResourceAsStream("/classic/$file.png"))
            .use { BitmapFactory.decodeStream(it) }
        assertTrue(reference("Sunset").sameAs(frame(1107)))
        assertTrue(reference("Home").sameAs(frame(1170, 1f, width = 480, height = 1068)))
    }

    @Test fun classicPaletteUsesTheSameDaylightCurveInEveryScene() {
        for (scene in SceneKind.entries) {
            val s = VistaSettings(scene = scene)
            val classic = s.withArt(s.art.copy(palette = SkyPalette.CLASSIC))
            for (m in 0..1439) assertEquals(Daylight.at(m.toFloat()), classic.lightAt(m.toFloat()))
        }
    }

    @Test fun forestFramesAreRepeatableAndRespondToSeedTimeAndPan() {
        val day = frame(720)
        assertTrue(day.sameAs(frame(720)))
        assertFalse(day.sameAs(frame(720, s = base.copy(seed = 845))))
        assertFalse(day.sameAs(frame(0)))
        val home = frame(1170, 1f, width = 480, height = 1068)
        assertFalse(home.sameAs(frame(1170, .48f, width = 480, height = 1068)))
    }
}
