package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

/**
 * Reuse one sheet of small drawings for a whole layer, preserving painter's
 * order even when the objects overlap. Leave a transparent gutter inside
 * each cell for the texture filter. Coordinates are local to each drawing.
 */
internal class SpriteBatch(
    private val cell: RectF,
    private val count: Int,
    capacity: Int = 128,
    private val columns: Int = count,
    tinted: Boolean = false,
    permanent: Boolean = false,
    maxPixels: Int = 524288
) {
    private val rows = (count + columns - 1) / columns
    private val sheet = Sprite(0f, 0f, columns * cell.width(), rows * cell.height(), maxPixels, permanent)
    private val xy = FloatArray(capacity * 8)
    private val uv = FloatArray(xy.size)
    private val colors = if (tinted) IntArray(capacity * 4) else null
    private val triangles = ShortArray(capacity * 6) { i ->
        (i / 6 * 4 + when (i % 6) { 0, 3 -> 0; 1 -> 1; 2, 4 -> 2; else -> 3 }).toShort()
    }
    private var size = 0
    private var du = 0f
    private var dv = 0f
    private var canvas: Canvas? = null
    private var texture: Paint? = null

    // A failed allocation leaves the output untouched for the vector fallback.
    inline fun draw(c: Canvas, cache: SpriteCache, density: Float,
                    artwork: (Canvas, Int) -> Unit, frame: SpriteBatch.() -> Unit): Boolean {
        if (!cache.accelerated || Build.VERSION.SDK_INT < 29) return false
        val entry = cache.raster(sheet, density) { target ->
            for (i in 0 until count) {
                val x = (i % columns) * cell.width() - cell.left
                val y = (i / columns) * cell.height() - cell.top
                target.withTranslation(x, y) { artwork(target, i) }
            }
        } ?: return false
        du = entry.bitmap.width.toFloat() / columns
        dv = entry.bitmap.height.toFloat() / rows
        canvas = c
        texture = cache.texture(entry)
        try {
            frame()
            flush()
        } finally {
            size = 0
            canvas = null
            texture = null
        }
        return true
    }

    /** [flattenY] compresses the rotated sprite along the screen's vertical axis. */
    fun add(index: Int, x: Float, y: Float, sx: Float = 1f, sy: Float = sx,
            degrees: Float = 0f, skewX: Float = 0f, color: Int = Color.WHITE,
            bounds: RectF = cell, flattenY: Float = 1f) {
        if (size == xy.size) flush()
        val radians = degrees * .017453293f
        val cos = if (degrees == 0f) 1f else cos(radians)
        val sin = if (degrees == 0f) 0f else sin(radians)
        val xx = cos * sx
        val yx = sin * sx * flattenY
        val xyScale = xx * skewX - sin * sy
        val yy = yx * skewX + cos * sy * flattenY
        val left = x + bounds.left * xx + bounds.top * xyScale
        val top = y + bounds.left * yx + bounds.top * yy
        val i = size
        val w = bounds.width()
        val h = bounds.height()
        xy[i] = left
        xy[i + 1] = top
        xy[i + 2] = left + w * xx
        xy[i + 3] = top + w * yx
        xy[i + 4] = xy[i + 2] + h * xyScale
        xy[i + 5] = xy[i + 3] + h * yy
        xy[i + 6] = left + h * xyScale
        xy[i + 7] = top + h * yy

        val u = (index % columns) * du
        val v = (index / columns) * dv
        uv[i] = u
        uv[i + 1] = v
        uv[i + 2] = u + du
        uv[i + 3] = v
        uv[i + 4] = u + du
        uv[i + 5] = v + dv
        uv[i + 6] = u
        uv[i + 7] = v + dv
        if (colors != null) {
            val k = i / 2
            colors[k] = color
            colors[k + 1] = color
            colors[k + 2] = color
            colors[k + 3] = color
        }
        size += 8
    }

    /** Emit queued sprites before a nearer object, keeping this sheet active. */
    fun flush() {
        if (size == 0) return
        canvas!!.drawVertices(Canvas.VertexMode.TRIANGLES, size, xy, 0, uv, 0, colors, 0,
            triangles, 0, size / 8 * 6, texture!!)
        size = 0
    }
}
