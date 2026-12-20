package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF

/** Counts drawing commands separately from timed passes on a real Canvas or RenderNode. */
internal open class DrawCounter(bitmap: Bitmap) : Canvas(bitmap) {
    var draws = 0
    var paths = 0
    var bitmaps = 0
    var batches = 0

    fun reset() {
        draws = 0
        paths = 0
        bitmaps = 0
        batches = 0
    }

    override fun drawPath(path: Path, paint: Paint) {
        draws++
        paths++
    }

    override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
        draws++
        bitmaps++
    }

    override fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) {
        draws++
        bitmaps++
    }

    override fun drawVertices(mode: VertexMode, vertexCount: Int, verts: FloatArray,
        vertOffset: Int, texs: FloatArray?, texOffset: Int, colors: IntArray?, colorOffset: Int,
        indices: ShortArray?, indexOffset: Int, indexCount: Int, paint: Paint) {
        draws++
        batches++
    }

    override fun drawColor(color: Int) { draws++ }
    override fun drawRect(l: Float, t: Float, r: Float, b: Float, p: Paint) { draws++ }
    override fun drawOval(l: Float, t: Float, r: Float, b: Float, p: Paint) { draws++ }
    override fun drawCircle(x: Float, y: Float, radius: Float, p: Paint) { draws++ }
    override fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, p: Paint) { draws++ }
    override fun drawArc(l: Float, t: Float, r: Float, b: Float, start: Float, sweep: Float,
                         useCenter: Boolean, p: Paint) { draws++ }
    override fun drawLine(x1: Float, y1: Float, x2: Float, y2: Float, p: Paint) { draws++ }
    override fun drawLines(pts: FloatArray, offset: Int, count: Int, paint: Paint) { draws++ }
    override fun drawPoints(pts: FloatArray, offset: Int, count: Int, paint: Paint) { draws++ }
}
