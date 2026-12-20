package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Two depths of rain and snow. Position and speed stay continuous. Group
 * vector strokes by width and opacity, or tint snow masks in one mesh. */
internal class Precipitation(random: Random) {
    private class Particle(random: Random, snow: Boolean) {
        val x = random.nextFloat()
        val y = random.nextFloat()
        private val size = random.nextFloat()
        private val speed = random.nextFloat()
        val group = (size * SIZES).toInt() * OPACITIES + (speed * OPACITIES).toInt()
        val fall = if (snow) 76f + 115f * size else 824f + speed * 557f
        val length = if (snow) 0f else maxOf(19f + size * 20f, fall / 55f)
        val drift = .21f + speed * .57f
    }

    private val flakes = Array(440) { Particle(random, snow = true) }
    private val drops = Array(315) { Particle(random, snow = false) }
    private val snowBatch by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-4f, -4f, 4f, 4f), SIZES * 2, capacity = flakes.size,
            tinted = true, permanent = true)
    }
    private val snowInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    // Both depths and both types reuse the same storage after each draw.
    private val used = IntArray(SIZES * OPACITIES)
    private val points = run {
        val snowSizes = IntArray(used.size)
        val rainSizes = IntArray(used.size)
        for (p in flakes) snowSizes[p.group] += 2
        for (p in drops) rainSizes[p.group] += 4
        Array(used.size) { FloatArray(maxOf(snowSizes[it], rainSizes[it])) }
    }

    fun draw(c: Canvas, width: Float, seconds: Double, windSeconds: Double,
             s: VistaSettings, front: Boolean, bottom: Float, veil: Int = 0,
             cache: SpriteCache? = null) {
        val depth = if (front) 1f else .55f
        val flow = windSeconds * 225.0 * depth
        val density = (width / 820f).coerceIn(.6f, 1.5f)
        if (s.rain > 0f) {
            val count = (s.rain * 205 * density).toInt().coerceAtMost(drops.size)
            val span = width + 36f
            val travel = flow % span
            for (i in 0 until count) {
                val p = drops[i]
                val y = ((p.y * 1050f + seconds * p.fall * depth) % 1050.0).toFloat() - 39f
                if (y > bottom + 1f || y + p.length * depth < -1f) continue
                val position = p.x * span + travel
                val x = (if (position >= span) position - span else position).toFloat() - 18f
                // Match the streak to its actual velocity. The fastest drops
                // travel farther in one refresh than a short streak is long.
                val length = p.length * depth
                val end = x + length * s.wind * 225f / p.fall
                if (maxOf(x, end) < -1f || minOf(x, end) > width + 1f) continue
                val data = points[p.group]
                val j = used[p.group]
                data[j] = x
                data[j + 1] = y
                data[j + 2] = end
                data[j + 3] = y + length
                used[p.group] = j + 4
            }
            flush(c, depth, veil, snow = false)
        }
        if (s.snow > 0f) {
            val count = (s.snow * 290 * density).toInt().coerceAtMost(flakes.size)
            if (count == 0) return
            for (i in 0 until count) {
                val p = flakes[i]
                // Reduce to screen coordinates before converting to Float. Large
                // elapsed times would otherwise quantize motion into little jumps.
                val y = ((p.y * 1020f + seconds * p.fall * depth) % 1020.0).toFloat() - 10f
                if (y > bottom + 4f || y < -4f) continue
                val drift = sin((y / 150f + p.x) * PI.toFloat()) * 12f
                val x = wrapFlake(p.x * width + flow * p.drift + drift, width)
                val data = points[p.group]
                val j = used[p.group]
                data[j] = x
                data[j + 1] = y
                used[p.group] = j + 2
            }
            // Match each mask to its displayed diameter, including the smaller
            // rear flakes. Keep cells on integer texels for symmetric edges.
            if (cache?.accelerated == true) {
                val densityPx = (cache.scale * 8f).roundToInt().coerceIn(8, 40) / 8f
                if (snowBatch.draw(c, cache, densityPx, { canvas, slot ->
                        val size = ((slot % SIZES) + .5f) / SIZES
                        val distance = if (slot < SIZES) 1f else .55f
                        canvas.drawCircle(0f, 0f, (.9f + 2.4f * size) * distance, snowInk)
                    }) {
                        flush(c, depth, veil, snow = true, batch = this)
                    }) return
            }
            flush(c, depth, veil, snow = true)
        }
    }

    private fun flush(c: Canvas, depth: Float, veil: Int, snow: Boolean, batch: SpriteBatch? = null) {
        val base = if (snow) 0xf6f9ff else 0xc4d8ef
        val color = if (veil ushr 24 == 0) base else mix(base, veil, (veil ushr 24) / 255f)
        if (batch == null) {
            paint.color = rgb(color)
            paint.strokeCap = if (snow) Paint.Cap.ROUND else Paint.Cap.BUTT
        }
        var previousSize = -1
        for (group in used.indices) {
            val count = used[group]
            if (count == 0) continue
            val sizeIndex = group / OPACITIES
            val opacity = (group % OPACITIES + .5f) / OPACITIES
            val alpha = ((if (snow) 98f + 142f * opacity else 80f + 89f * opacity) * depth).toInt()
            if (batch != null) {
                val slot = sizeIndex + if (depth == 1f) 0 else SIZES
                val tint = color or (alpha shl 24)
                val xy = points[group]
                for (i in 0 until count step 2) batch.add(slot, xy[i], xy[i + 1], color = tint)
            } else {
                if (sizeIndex != previousSize) {
                    val size = (sizeIndex + .5f) / SIZES
                    paint.strokeWidth = (if (snow) 1.8f + 4.8f * size else .7f + .64f * size) * depth
                    previousSize = sizeIndex
                }
                paint.alpha = alpha
                if (snow) c.drawPoints(points[group], 0, count, paint)
                else c.drawLines(points[group], 0, count, paint)
            }
            used[group] = 0
        }
    }

    companion object {
        private const val SIZES = 6
        private const val OPACITIES = 5

        // Wrap after adding the sway and only once the whole flake is offscreen.
        internal fun wrapFlake(x: Double, width: Float): Float {
            val span = width + 8.0
            return ((x + span + 4.0) % span - 4.0).toFloat()
        }
    }
}
