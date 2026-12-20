package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.withTranslation
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.experimental.categories.Category
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GalleryTest {
    private val date = LocalDateTime.of(2026, 6, 22, 0, 0)
    private val views = SceneKind.entries.map { scene ->
        val minutes = when (scene) {
            SceneKind.BEACH -> 1040
            SceneKind.LAKE -> 485
            SceneKind.DESERT -> 1060
            SceneKind.FOREST -> 1124
            SceneKind.CITY -> 1158
            SceneKind.GARDEN -> 393
            SceneKind.MEADOW -> 540
            SceneKind.ARCTIC -> 1170
            SceneKind.SAKURA -> 615
            SceneKind.SHRINE -> 344
            SceneKind.BAMBOO -> 510
            SceneKind.COAST -> 1080
        }
        VistaSettings(scene = scene, autoTime = false, minutes = minutes)
    }
    private val scenes = views.map { VistaScene() }

    private fun render(s: VistaSettings, w: Int, h: Int, position: Float = .5f, t: Float = 3.7f,
                       renderer: VistaScene = scenes[s.scene.ordinal]): Bitmap {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        renderer.draw(Canvas(b), s, date, t, position)
        return b
    }

    @Category(RenderTool::class)
    @Test fun generateSceneGallery() {
        assumeTrue("Use -Pgallery=true to generate scene images", java.lang.Boolean.getBoolean("vista.gallery"))
        val width = 360
        val height = 800
        val columns = 4
        val rows = (views.size + columns - 1) / columns
        val sheet = Bitmap.createBitmap(width * columns, height * rows, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        for ((i, s) in views.withIndex()) {
            canvas.withTranslation((i % columns) * width.toFloat(), (i / columns) * height.toFloat()) {
                scenes[i].draw(canvas, s, date, 3.7f, .5f, width, height)
            }
            render(s, 258, 172).export("scene_${s.scene.name.lowercase()}")
        }
        sheet.export("scenes")
    }

    @Test fun everySceneStartsWithAnimatedSignatureArtAndRespondsToPan() {
        assertEquals(SceneKind.BEACH, VistaSettings().scene)
        for (s in views) {
            assertEquals(s.scene.label, Look.SIGNATURE, s.look)
            assertFalse(s.scene.label, render(s, 200, 430).sameAs(render(s, 200, 430, t = 9f)))
            assertFalse(s.scene.label, render(s, 200, 430, 0f).sameAs(render(s, 200, 430, 1f)))
        }
    }

    @Test fun editingAStyleMovesOnlyThatSelectionAndReusingRendererKeepsNoStaleLayers() {
        val base = views.first().copy(minutes = 0)
        val original = render(base, 310, 680)
        val changes = listOf(
            base.art.copy(trees = TreeStyle.SPRUCE), base.art.copy(peaks = PeakStyle.ALPINE),
            base.art.copy(stars = StarStyle.DIAMOND), base.art.copy(sky = SkyStyle.STRIPES),
            base.art.copy(clouds = CloudStyle.WISP), base.art.copy(water = WaterStyle.INK),
            base.art.copy(details = setOf(DetailStyle.ROCK)), base.art.copy(accents = setOf(AccentStyle.BALLOON)),
            base.art.copy(palette = SkyPalette.AMBER)
        )
        for (layer in changes) {
            val updated = base.withArt(layer)
            assertEquals(layer, updated.art)
            assertNull(updated.look)
            val changed = render(updated, 310, 680)
            assertFalse(layer.toString(), original.sameAs(changed))
            assertTrue(changed.sameAs(render(updated, 310, 680, renderer = VistaScene())))
            assertTrue(original.sameAs(render(base, 310, 680)))
        }
        val shared = VistaScene()
        for (s in views.reversed()) {
            for (look in Look.entries) {
                val selected = s.copy(minutes = 348).withLook(look)
                assertEquals(look, selected.look)
                assertTrue(render(selected, 400, 205, renderer = shared)
                    .sameAs(render(selected, 400, 205, renderer = VistaScene())))
            }
        }
    }

    @Test fun duskLayersComposeAndLandmarksAreOptional() {
        val s = VistaSettings(scene = SceneKind.GARDEN, autoTime = false, minutes = 1140)
        val empty = s.withArt(s.art.copy(accents = emptySet()))
        val both = setOf(AccentStyle.BIRDS, AccentStyle.FIREFLIES)
        val combo = s.withArt(s.art.copy(accents = both))
        val image = render(combo, 400, 800)
        for (style in both) {
            val one = s.withArt(s.art.copy(accents = setOf(style)))
            assertFalse(image.sameAs(render(one, 400, 800)))
        }
        val daytime = empty.copy(minutes = 720)
        assertTrue(render(daytime, 400, 800).sameAs(render(
            daytime.withArt(daytime.art.copy(accents = setOf(AccentStyle.FIREFLIES))), 400, 800)))
        for (scene in SceneKind.entries.filter { it.landmarkLabel != null }) {
            val base = s.copy(scene = scene)
            val plain = base.withArt(base.art.copy(landmarks = false))
            assertFalse(render(base, 300, 620).sameAs(render(plain, 300, 620)))
        }
        for (effect in AccentStyle.entries) {
            val withEffect = empty.withArt(empty.art.copy(accents = setOf(effect)))
            assertFalse(effect.label, render(empty, 475, 900, t = .2f).sameAs(
                render(withEffect, 475, 900, t = .2f)))
        }
    }

    @Test fun scenePresetsFitTheirLandscapesAndWhitePetalsLayerIndependently() {
        for (look in Look.entries) {
            for (scene in SceneKind.entries) {
                val style = look.art(scene)
                if (scene != SceneKind.DESERT) assertNotEquals(PeakStyle.MESAS, style.peaks)
                if (scene == SceneKind.MEADOW) {
                    assertEquals(PeakStyle.ROLLING, style.peaks)
                    assertTrue(DetailStyle.MEADOW in style.details)
                }
                assertTrue(style.accents.all { it.available(scene) })
                assertTrue(style.details.all { it.available(scene) })
            }
        }
        val spring = VistaSettings(scene = SceneKind.SAKURA, autoTime = false)
        assertEquals(setOf(AccentStyle.PETALS, AccentStyle.WHITE_PETALS), spring.art.accents)
        val image = render(spring, 380, 800)
        for (style in spring.art.accents) {
            val single = spring.withArt(spring.art.copy(accents = setOf(style)))
            assertFalse(image.sameAs(render(single, 380, 800)))
        }
    }
}
