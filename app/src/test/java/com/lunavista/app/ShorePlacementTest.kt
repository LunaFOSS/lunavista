package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShorePlacementTest {
    // Render the full panorama at world scale to include the outermost pairs.
    private val width = WORLD.toInt()
    private val image = Bitmap.createBitmap(width, 1000, Bitmap.Config.ARGB_8888)
    private val scene = VistaScene()
    private val noon = LocalDateTime.of(2026, 6, 16, 12, 0)

    private fun strip(s: VistaSettings, y: Int, h: Int): IntArray {
        scene.drawAt(Canvas(image), s, noon, 2.0, 2.0 * s.wind, .5f, accelerated = true)
        return IntArray(width * h).also { image.getPixels(it, 0, width, 0, y, width, h) }
    }

    @Test fun shrineMaplesAndStoneLampPostsHaveSeparateFootprints() {
        val s = VistaSettings(scene = SceneKind.SHRINE)
        val art = s.art.copy(details = emptySet(), accents = emptySet())
        val plain = strip(s.withArt(art.copy(landmarks = false, trees = TreeStyle.NONE)), 825, 15)
        val trees = strip(s.withArt(art.copy(landmarks = false)), 825, 15)
        val lamps = strip(s.withArt(art.copy(trees = TreeStyle.NONE)), 825, 15)
        // Exclude the pier and its central pair of lamps.
        assertTrue(plain.indices.none { i ->
            i % width !in 900..1560 && plain[i] != trees[i] && plain[i] != lamps[i]
        })
    }

    @Test fun arcticDetailsStayOffTheOuterBendOfTheStream() {
        val s = VistaSettings(scene = SceneKind.ARCTIC)
        val plain = strip(s.withArt(s.art.copy(details = emptySet())), 875, 60)
        for (style in listOf(DetailStyle.ROCK, DetailStyle.MEADOW)) {
            val decorated = strip(s.withArt(s.art.copy(details = setOf(style))), 875, 60)
            assertTrue(plain.indices.any { i -> plain[i] != decorated[i] })
            assertTrue(plain.indices.none { i -> i % width in 1270..1410 && plain[i] != decorated[i] })
        }
    }

    @Test fun coastPineOccludesTheBoulderJustBehindIt() {
        val s = VistaSettings(scene = SceneKind.COAST, wind = 0f)
        val art = s.art.copy(accents = emptySet())
        // The boulder at (2133, 822) sits behind the trunk at (2134, 827).
        val tree = strip(s.withArt(art.copy(details = emptySet())), 810, 1)
        val stone = strip(s.withArt(art.copy(trees = TreeStyle.NONE)), 810, 1)
        val both = strip(s.withArt(art), 810, 1)
        assertTrue(tree[2134] != stone[2134])
        assertTrue(both[2134] == tree[2134])
    }
}
