package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint

/**
 * All the ripples in a single mesh. Each sample has four vertices from just
 * above the crest to just below the level base. The outer two are transparent
 * so the edges stay smooth as the ripples rise and fall by fractions of a pixel.
 */
internal class WaveMesh(val samples: Int, rows: Int) {
    private val paint = Paint().apply { color = Color.WHITE }
    private val xy = FloatArray(rows * samples * 8)
    private val colors = IntArray(rows * samples * 4)
    private val triangles = ShortArray(rows * (samples - 1) * 18).apply {
        var k = 0
        for (row in 0 until rows) for (j in 0 until samples - 1) {
            // Join the top fade, body and bottom fade in painter's order.
            for (edge in 0..2) {
                val a = (row * samples + j) * 4 + edge
                this[k++] = a.toShort()
                this[k++] = (a + 1).toShort()
                this[k++] = (a + 4).toShort()
                this[k++] = (a + 4).toShort()
                this[k++] = (a + 1).toShort()
                this[k++] = (a + 5).toShort()
            }
        }
    }
    private var half = 0f
    private var scale = 1f
    private var next = 0

    fun begin(scale: Float) {
        half = .5f / scale
        this.scale = scale
        next = 0
    }

    fun point(x: Float, top: Float, bottom: Float, color: Int) {
        val i = next
        next += 4
        val j = i * 2
        xy[j] = x
        xy[j + 1] = top - half
        xy[j + 2] = x
        xy[j + 3] = minOf(top + half, bottom - half)
        xy[j + 4] = x
        xy[j + 5] = maxOf(top + half, bottom - half)
        xy[j + 6] = x
        xy[j + 7] = bottom + half
        // A narrow distant ripple covers only a fraction of a pixel.
        val coverage = (bottom - top) * scale
        val ink = if (coverage >= 1f) color else (color and 0xffffff) or
            (((color ushr 24) * coverage + .5f).toInt() shl 24)
        colors[i + 1] = ink
        colors[i + 2] = ink
    }

    fun draw(c: Canvas) {
        c.drawVertices(Canvas.VertexMode.TRIANGLES, xy.size, xy, 0, null, 0, colors, 0,
            triangles, 0, triangles.size, paint)
    }
}
