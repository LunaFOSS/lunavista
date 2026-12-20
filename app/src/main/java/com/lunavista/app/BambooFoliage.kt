package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withSave
import kotlin.math.cos
import kotlin.math.sin

/** Keep the shadow, trunk, branches and roots of each stalk in painter's order.
 * Packing all four together lets a single mesh cover a full depth of the grove. */
internal class BambooFoliage(private val cell: RectF, sprays: Array<Path>, snow: Array<Path>) {
    private val xy = FloatArray(384 * 8)
    private val uv = FloatArray(xy.size)
    private val triangles = ShortArray(xy.size / 2 * 3)
    private var size = 0
    private var indices = 0
    private var uScale = 1f
    private var vScale = 1f
    private val full = floatArrayOf(cell.left, cell.top, cell.right, cell.top,
        cell.right, cell.bottom, cell.left, cell.bottom)

    // Sprays use equal-sized cells but point in different directions. Bound each by
    // four sides and four diagonal tangents, including the snow so both seasons
    // can reuse the same outline at any angle.
    private val outlines = Array(4) { i ->
        val points = Path(sprays[i]).apply { addPath(snow[i]) }.approximate(.125f)
        var l = Float.MAX_VALUE
        var t = l
        var r = -l
        var b = -l
        var minSum = l
        var minDiff = l
        var maxSum = r
        var maxDiff = r
        for (j in points.indices step 3) {
            val x = points[j + 1]
            val y = points[j + 2]
            l = minOf(l, x)
            t = minOf(t, y)
            r = maxOf(r, x)
            b = maxOf(b, y)
            minSum = minOf(minSum, x + y)
            maxSum = maxOf(maxSum, x + y)
            minDiff = minOf(minDiff, x - y)
            maxDiff = maxOf(maxDiff, x - y)
        }
        // Expand by the cell gutter for antialiasing and bilinear filtering.
        floatArrayOf(l - 4f, minSum - l - 4f, minSum - t - 4f, t - 4f,
            maxDiff + t + 4f, t - 4f, r + 4f, r - maxDiff - 4f,
            r + 4f, maxSum - r + 4f, maxSum - b + 4f, b + 4f,
            minDiff + b - 4f, b + 4f, l - 4f, l - minDiff + 4f)
    }

    // Four large sprays above four 3/4-size tips. The spare space on the
    // right of the second row holds the lighter leaves at ground level.
    fun leafArea(tips: Boolean) = cell.width() * 4f * cell.height() * (if (tips) 1.75f else 1f)

    // Store a long thin culm sideways in strips under the foliage. Split at
    // shared edges and sample two extra texels on either side for filtering.
    // This fits the leaf sheet without allocating a tall, mostly empty bitmap.
    inner class Sheet(row: Int, diameter: Float, reach: Float, density: Float) {
        val width = cell.width() * 4f
        val leaves = cell.height() * (if (row > 1) 1.75f else 1f)
        val strips = when (row) { 0 -> 4; 1 -> 3; else -> 2 }
        val length = (reach + 2f) / strips
        val thickness = (diameter * 1.65f + 4f) * 1.9f / density
        val slot = width * .86f
        val sprite = Sprite(0f, 0f, width, leaves + strips * thickness, maxPixels = 1_010_000)

        inline fun raster(c: Canvas, body: (Canvas) -> Unit, shadow: (Canvas) -> Unit, mound: (Canvas) -> Unit) {
            for (i in 0 until strips) c.withSave {
                val y = leaves + thickness * i
                clipRect(0f, y, slot, y + thickness)
                translate(4f, y + thickness * .5f)
                rotate(90f)
                scale(thickness / 24f, (slot - 8f) / length)
                translate(0f, length * i - 2f)
                body(this)
            }
            // Two small tiles to the right, centered in their own gutters.
            c.withSave {
                translate((slot + width) * .5f, leaves + thickness * .5f)
                scale((width - slot) / 3.5f, thickness / .56f)
                shadow(this)
            }
            c.withSave {
                translate((slot + width) * .5f, leaves + thickness * 1.5f)
                scale((width - slot) / 164f, thickness / 38f)
                mound(this)
            }
        }
    }

    fun reserve(c: Canvas, texture: Paint) {
        // At most four strips, eight sprays, two roots, one shadow and a snow cap.
        if (size + 6 * 8 + 10 * 16 > xy.size) draw(c, texture)
    }

    fun base(sheet: Sheet, x: Float, y: Float, w: Float, h: Float, mound: Boolean) {
        val i = size
        xy[i] = x - w
        xy[i+1] = y - h
        xy[i+2] = x + w
        xy[i+3] = y - h
        xy[i+4] = x + w
        xy[i+5] = y + h
        xy[i+6] = x - w
        xy[i+7] = y + h
        val v = sheet.leaves + if (mound) sheet.thickness else 0f
        map(sheet.slot, v, sheet.width, v + sheet.thickness)
    }

    fun trunk(sheet: Sheet, x: Float, y: Float, diameter: Float, pitch: Float, lean: Float) {
        // The joints taper from radius 10.8 by .003 per unit of height.
        // Narrow the geometry and UVs together, keeping two texels clear
        // of the snow. Small previews can need the whole strip.
        val inset = 1.15f / 24f - 2f / (sheet.thickness * vScale)
        val taper = .003f * sheet.length / 24f
        val w = diameter * 1.2f
        var trim = maxOf(0f, inset)
        var r = (.5f - trim) * w
        var bottom = 2f * pitch
        for (j in 0 until sheet.strips) {
            val top = (2f - (j + 1) * sheet.length) * pitch
            val endTrim = maxOf(0f, inset + (j + 1) * taper)
            val endR = (.5f - endTrim) * w
            val i = size
            xy[i] = x + lean * bottom - r
            xy[i+1] = y + bottom
            xy[i+2] = x + lean * top - endR
            xy[i+3] = y + top
            xy[i+4] = x + lean * top + endR
            xy[i+5] = y + top
            xy[i+6] = x + lean * bottom + r
            xy[i+7] = y + bottom
            val v = sheet.leaves + j * sheet.thickness
            map(4f, v, sheet.slot - 4f, v + sheet.thickness,
                trim * sheet.thickness, endTrim * sheet.thickness)
            if (y + top < -1f) break
            bottom = top
            trim = endTrim
            r = endR
        }
    }

    private fun map(left: Float, top: Float, right: Float, bottom: Float,
                    insetLeft: Float = 0f, insetRight: Float = 0f) {
        val i = size
        uv[i] = left * uScale
        uv[i+1] = (top + insetLeft) * vScale
        uv[i+2] = right * uScale
        uv[i+3] = (top + insetRight) * vScale
        uv[i+4] = right * uScale
        uv[i+5] = (bottom - insetRight) * vScale
        uv[i+6] = left * uScale
        uv[i+7] = (bottom - insetLeft) * vScale
        finish(4)
    }

    private fun finish(count: Int) {
        val first = size / 2
        for (i in first + 1 until first + count - 1) {
            triangles[indices++] = first.toShort()
            triangles[indices++] = i.toShort()
            triangles[indices++] = (i + 1).toShort()
        }
        size += count * 2
    }

    fun begin(entry: SpriteCache.Entry, sheet: Sprite) {
        uScale = entry.bitmap.width / sheet.bounds.width()
        vScale = entry.bitmap.height / sheet.bounds.height()
    }

    fun place(c: Canvas, slot: Int, small: Boolean) {
        if (small) {
            c.translate(cell.width() * .75f * slot, cell.height())
            c.scale(.75f, .75f)
        } else c.translate(cell.width() * slot, 0f)
        c.translate(-cell.left, -cell.top)
    }

    fun add(slot: Int, small: Boolean, x: Float, y: Float, sx: Float, sy: Float, angle: Float) {
        val radians = angle * .017453293f
        val cos = if (angle == 0f) 1f else cos(radians)
        val sin = if (angle == 0f) 0f else sin(radians)
        val xx = sx * cos
        val yx = sx * sin
        val xyScale = -sy * sin
        val yy = sy * cos
        val scale = if (small) .75f else 1f
        val u = (slot * cell.width() - cell.left) * scale
        val v = (if (small) cell.height() else 0f) - cell.top * scale
        // Keep the whole rectangle on tiny previews where the four-unit
        // margin would be smaller than the filter footprint.
        val outline = if (scale * minOf(uScale, vScale) < .5f) full
            else outlines[if (slot == 4) 1 else slot]
        for (j in outline.indices step 2) {
            val dx = outline[j]
            val dy = outline[j+1]
            val i = size + j
            xy[i] = x + dx * xx + dy * xyScale
            xy[i+1] = y + dx * yx + dy * yy
            uv[i] = (u + dx * scale) * uScale
            uv[i+1] = (v + dy * scale) * vScale
        }
        finish(outline.size / 2)
    }

    fun draw(c: Canvas, texture: Paint) {
        if (size == 0) return
        c.drawVertices(Canvas.VertexMode.TRIANGLES, size, xy, 0, uv, 0, null, 0, triangles, 0,
            indices, texture)
        size = 0
        indices = 0
    }
}
