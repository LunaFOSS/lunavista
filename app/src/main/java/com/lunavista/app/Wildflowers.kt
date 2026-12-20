package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.Build
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Each tuft contains ten blades and three flowers. Sample the two quadratic
 * edges of a blade at the same heights along the curve. The wind only changes
 * the x coordinates. Keep the topology and texture coordinates across frames.
 */
internal class Wildflowers(private val noise: FloatArray) {
    private companion object {
        const val STEPS = 10
        const val VERTICES = (STEPS + 1) * 4 * 10 + 4 * 3
    }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sprite = Sprite(0f, 0f, 48f, 35f)
    private val xy = FloatArray(VERTICES * 2)
    private val uv = FloatArray(xy.size)
    private val faces = ShortArray((STEPS * 10 * 3 + 3) * 6)
    private val root = FloatArray(STEPS + 1)
    private val control = FloatArray(STEPS + 1)
    private val tip = FloatArray(STEPS + 1)

    init {
        for (i in 0..STEPS) {
            val u = i.toFloat() / STEPS
            root[i] = (1f-u) * (1f-u)
            control[i] = 2f * (1f-u) * u
            tip[i] = u * u
        }
        var vertex = 0
        var index = 0
        fun pair(u0: Float, u1: Float, v: Float) {
            uv[vertex * 2] = u0
            uv[vertex * 2 + 1] = v
            uv[vertex * 2 + 2] = u1
            uv[vertex * 2 + 3] = v
            vertex += 2
        }
        fun connect(span: Int) {
            for (j in vertex - span until vertex - 1) {
                faces[index++] = j.toShort()
                faces[index++] = (j + 1).toShort()
                faces[index++] = (j + span).toShort()
                faces[index++] = (j + span).toShort()
                faces[index++] = (j + 1).toShort()
                faces[index++] = (j + 1 + span).toShort()
            }
        }
        for (i in 0..9) {
            val u = if (i % 3 == 0) 2f else 26f
            for (j in 0..STEPS) {
                if (j > 0) connect(4)
                val v = if (j == 0) 26f else 29f
                pair(u - .5f, u + .5f, v)
                pair(u + 9.5f, u + 10.5f, v)
            }
            if (i % 4 == 1) {
                pair(0f, 24f, 0f)
                connect(2)
                pair(0f, 24f, 24f)
            }
        }
    }

    private var previousScale = 0f
    private val mappedYellow = FloatArray(uv.size)
    private val mapped = FloatArray(uv.size)

    fun draw(c: Canvas, cache: SpriteCache, petals: Path, leaf: Int, stem: Int, bloom: Int, yellow: Int,
             x: Float, y: Float, size: Float, gust: Float, index: Int): Boolean {
        if (Build.VERSION.SDK_INT < 29 || cache.scale < 1f) return false
        val density = kotlin.math.ceil(cache.scale).coerceAtMost(4f)
        val entry = cache.raster(sprite, density) { target ->
            for (column in 0..1) {
                val u = column * 24f
                ink.color = rgb(if (column == 0) leaf else stem)
                // The filter softens the sides without an antialias pass on each path.
                target.drawRect(u + 2f, 26f, u + 12f, 33f, ink)
                target.withTranslation(u + 12f, 12f) {
                    scale(5f, 5f)
                    ink.color = rgb(if (column == 0) bloom else yellow)
                    drawPath(petals, ink)
                    ink.color = rgb(stem)
                    drawCircle(0f, 0f, .5f, ink)
                }
            }
        } ?: return false
        val column = if (index % 3 == 0) 0 else 1
        if (density != previousScale) {
            previousScale = density
            for (i in uv.indices step 2) {
                val u = uv[i]
                val v = uv[i + 1]
                if (v <= 24f) {
                    mapped[i] = u * density
                    mappedYellow[i] = (u + 24f) * density
                } else {
                    val edge = kotlin.math.round(u)
                    mapped[i] = edge * density + (u - edge)
                    mappedYellow[i] = mapped[i]
                }
                mappedYellow[i+1] = v * density
                mapped[i+1] = v * density
            }
        }
        val dx = cos(x) * size * 12f
        val dy = sin(x) * size * 12f
        // Stretch the outer texel over one screen pixel on either edge,
        // including where the blade leans far over in a strong gust.
        val pixel = .5f / cache.scale
        var n = 0
        for (i in 0..9) {
            val lean = (i - 5f) * 10f + gust
            val height = size * (25f + 65f * noise[index + i * 14])
            val shift = lean * size
            val slope = shift / height
            val half = pixel * sqrt(1f + slope * slope)
            for (j in 0..STEPS) {
                val a = root[j]
                val b = control[j]
                val u = x + tip[j] * shift
                val v = y - (1f - a) * height
                val left = u - 4f*a + b * lean * .32f
                val right = u + 6f*a + b * lean * .40f
                val bottom = v + 4f*a + b*8f
                val top = v + b*12f
                val margin = minOf(half, (right - left) * .5f).coerceAtLeast(0f)
                xy[n++] = left - margin
                xy[n++] = bottom
                xy[n++] = left + margin
                xy[n++] = bottom
                xy[n++] = right - margin
                xy[n++] = top
                xy[n++] = right + margin
                xy[n++] = top
            }
            if (i % 4 == 1) {
                val cx = x + shift
                val cy = y - height
                xy[n++] = cx - dx + dy
                xy[n++] = cy - dy - dx
                xy[n++] = cx + dx + dy
                xy[n++] = cy + dy - dx
                xy[n++] = cx - dx - dy
                xy[n++] = cy - dy + dx
                xy[n++] = cx + dx - dy
                xy[n++] = cy + dy + dx
            }
        }
        c.drawVertices(Canvas.VertexMode.TRIANGLES, xy.size, xy, 0, if (column == 0) mapped else mappedYellow, 0, null, 0,
            faces, 0, faces.size, cache.texture(entry))
        return true
    }
}
