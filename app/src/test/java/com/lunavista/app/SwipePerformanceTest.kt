package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RenderNode
import java.time.LocalDateTime
import java.util.IdentityHashMap
import java.util.Locale
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SwipePerformanceTest {
    private val width = 1280
    private val height = 2856
    private val noon = LocalDateTime.of(2026, 1, 14, 12, 0)
    private val bamboo = VistaSettings(scene = SceneKind.BAMBOO, autoTime = false)
    private val cases = listOf("Winter" to bamboo.copy(winterBamboo = true), "Bamboo" to bamboo,
        "Sakura" to VistaSettings(scene = SceneKind.SAKURA, autoTime = false),
        "Garden" to VistaSettings(scene = SceneKind.GARDEN, autoTime = false))

    // One mesh can cover the entire screen several times. Count overlapping
    // textured triangles, including their transparent areas. Clip each one to
    // the screen before summing. This measures geometry, not actual GPU time.
    private class Work(image: Bitmap) : DrawCounter(image) {
        var area = 0.0
        var vertices = 0
        var points = 0
        private val transform = Matrix()
        private val counts = IdentityHashMap<Path, Int>()
        private val a = FloatArray(16)
        private val b = FloatArray(16)

        override fun drawPath(path: Path, paint: Paint) {
            super.drawPath(path, paint)
            points += counts.getOrPut(path) { path.approximate(.5f).size / 3 }
        }

        private fun clip(src: FloatArray, n: Int, dst: FloatArray, axis: Int, edge: Float): Int {
            var j = 0
            var prev = n - 2
            for (i in 0 until n step 2) {
                val inside = (src[i + axis] < edge) == (edge > 0f)
                if (inside != ((src[prev + axis] < edge) == (edge > 0f))) {
                    val k = (edge - src[prev + axis]) / (src[i + axis] - src[prev + axis])
                    dst[j++] = src[prev] + k * (src[i] - src[prev])
                    dst[j++] = src[prev + 1] + k * (src[i + 1] - src[prev + 1])
                }
                if (inside) {
                    dst[j++] = src[i]
                    dst[j++] = src[i + 1]
                }
                prev = i
            }
            return j
        }

        @Suppress("DEPRECATION")
        override fun drawVertices(mode: VertexMode, vertexCount: Int, verts: FloatArray,
            vertOffset: Int, texs: FloatArray?, texOffset: Int, colors: IntArray?, colorOffset: Int,
            indices: ShortArray?, indexOffset: Int, indexCount: Int, paint: Paint) {
            super.drawVertices(mode, vertexCount, verts, vertOffset, texs, texOffset, colors,
                colorOffset, indices, indexOffset, indexCount, paint)
            if (texs == null || indices == null || mode != VertexMode.TRIANGLES) return
            vertices += vertexCount / 2
            getMatrix(transform)
            for (i in indexOffset until indexOffset + indexCount step 3) {
                for (k in 0..2) {
                    val p = vertOffset + indices[i + k] * 2
                    a[2*k] = verts[p]
                    a[2*k+1] = verts[p+1]
                }
                transform.mapPoints(a, 0, a, 0, 3)
                var n = clip(a, 6, b, 0, 0f)
                n = clip(b, n, a, 0, width.toFloat())
                n = clip(a, n, b, 1, 0f)
                n = clip(b, n, a, 1, height.toFloat())
                for (j in 4 until n step 2) {
                    area += .5 * abs((a[j-2] - a[0]) * (a[j+1] - a[1]) -
                        (a[j-1] - a[1]) * (a[j] - a[0]))
                }
            }
        }
    }

    @Test fun denseGrovesKeepBatchesOnWiderSurfaces() {
        val seeds = if (System.getProperty("vista.profileScenes") == "pan") -12..12 else -1..1
        for (w in listOf(width, 2 * width)) {
            val c = DrawCounter(Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888))
            for (seed in seeds) {
                val scene = VistaScene()
                val winter = bamboo.copy(seed = seed, minutes = 60, winterBamboo = true, wind = 1f, snow = 1f)
                for (pan in listOf(1f, .15f, 0f, .5f)) {
                    c.reset()
                    scene.drawAt(c, winter, noon, 5.0, 5.0, pan, accelerated = true, panning = true)
                    assertTrue("seed=$seed width=$w pan=$pan paths=${c.paths}", c.paths < 80)
                    assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
                }
            }
        }
    }

    @Test fun outerPageSwipes() {
        val profile = System.getProperty("vista.profileScenes") == "pan"
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val node = RenderNode("Swipe").apply { setPosition(0, 0, width, height) }
        for ((name, settings) in cases) {
            val scene = VistaScene()
            for (pages in listOf(3, 5, 7)) {
                val step = 1f / (pages - 1)
                // From the penultimate page to the edge and back on both sides.
                val side = if (profile) 48 else 4
                val positions = FloatArray(2 * side) { i ->
                    val dx = abs((i % side) * 2f / side - 1f) * step
                    pagePan(if (i < side) dx else 1f - dx, step, width, height)
                }
                fun draw(c: Canvas, i: Int) {
                    val t = 5.0 + i / 120.0
                    scene.drawAt(c, settings, noon, t, t * settings.wind,
                        positions[i % positions.size], accelerated = true, panning = true)
                }
                val counter = Work(image)
                repeat(positions.size) { draw(counter, it) }
                val frames = positions.size.toDouble()
                val fill = counter.area / (frames * width * height)
                assertTrue(scene.sprites.pixels <= 4 * 1024 * 1024)
                // These are geometry budgets. Host scheduling does not affect them.
                if (settings.scene == SceneKind.BAMBOO) {
                    val limit = when (pages) { 3 -> 2.15; 5 -> 2.95; else -> 3.2 }
                    assertTrue("$name $pages pages, mesh coverage $fill", fill in 1.0..limit)
                    assertTrue("$name ${counter.draws / frames} draws", counter.draws < frames * 55)
                }
                if (settings.scene == SceneKind.SAKURA) {
                    assertTrue("Sakura ${counter.points / frames} path points", counter.points < frames * 22000)
                }
                if (!profile) continue
                fun record(i: Int) {
                    node.recordFrame(width, height) { draw(it, i) }
                }
                repeat(if (pages == 3) 12000 else 1500) { record(it) }
                val times = LongArray(2400) {
                    val before = System.nanoTime()
                    record(it)
                    System.nanoTime() - before
                }.sorted()
                println(String.format(Locale.ROOT, "pan,%s,%d,%.2f,%.2f,%.1f,%.3f,%.1f,%d,%.1f,%.1f",
                    name, pages, counter.draws / frames, counter.paths / frames, counter.points / frames,
                    fill, counter.vertices / frames, scene.sprites.pixels, times[1200] / 1e3, times[2279] / 1e3))
                if (settings.scene != SceneKind.GARDEN) for (i in listOf(0, 12, 24, 60, 72)) {
                    image.eraseColor(0)
                    draw(Canvas(image), i)
                    image.export("pan/${name}_${pages}_$i")
                }
            }
        }
    }
}
