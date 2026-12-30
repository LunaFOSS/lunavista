package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Sky details share the landscape's 1000-unit vertical scale. Each scene owns its paths. */
internal class SeasonalEffects {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = .72f
    }
    private val shape = Path()
    private val ornaments by lazy(LazyThreadSafetyMode.NONE) { SkyOrnaments() }
    private val heart = Path().apply {
        moveTo(0f, -4f)
        cubicTo(-4f, -12f, -16f, -4f, 0f, 8f)
        cubicTo(16f, -4f, 4f, -12f, 0f, -4f)
        close()
    }
    private val rayX = FloatArray(24) { cos(2 * PI * it / 24).toFloat() }
    private val rayY = FloatArray(24) { sin(2 * PI * it / 24).toFloat() }
    private val sparks by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-7f, -3f, 7f, 3f), 2, capacity = 96, tinted = true, permanent = true)
    }
    private val edge = FloatArray(113)
    private val violet = Sprite(0f, 0f, 32f, 136f)
    private val green = Sprite(0f, 0f, 32f, 136f)
    private val strip = FloatArray(edge.size * 4)
    private val sampling = FloatArray(strip.size)

    fun draw(c: Canvas, event: Occasion, width: Float, t: Float, daylight: Daylight,
             cache: SpriteCache? = null, diskX: Float = 0f, diskY: Float = 0f, radius: Float = 0f) {
        val night = daylight.starlight
        when (event) {
            Occasion.FIREWORKS -> {
                // Reserve the whole flight, from the launch trail to the last spark.
                val obstacle = radius > 0f && diskY - radius < 390f
                val left = if (obstacle) diskX - radius - 10f else width
                val right = if (obstacle) diskX + radius + 10f else 0f
                val cached = cache?.accelerated == true &&
                    sparks.draw(c, cache, cache.scale.coerceIn(1.5f, 4f), { target, slot ->
                        ink.color = -1
                        ink.strokeWidth = 1.3f
                        if (slot == 0) target.drawLine(-5f, 0f, 5f, 0f, ink)
                        else target.drawCircle(0f, 0f, 1.4f, ink)
                    }) { fireworks(c, width, left, right, t, night, this) }
                if (!cached) fireworks(c, width, left, right, t, night, null)
            }
            Occasion.BATS -> bats(c, width, t, night, diskX, diskY, radius)
            Occasion.RAINBOW -> ornaments.rainbow(c, width)
            Occasion.AURORA -> {
                curtain(c, width, t, 117f, 0xbaa7ff, night, violet, cache)
                curtain(c, width, t + 8f, 174f, 0x58f8ce, night, green, cache)
            }
            Occasion.AUTO, Occasion.NONE -> Unit
            else -> {
                // Stay left of the entire solar and lunar paths. Reserve both ends of a
                // swipe and the full animated envelope, including the star's halo.
                val x = width * .25f
                val scale = ((x - skyTravel(width)) / 50f).coerceIn(.2f, 1f)
                c.withTranslation(x, 106f) {
                    c.scale(scale, scale)
                    if (event == Occasion.HEARTS) {
                        val drift = 14f * sin(.36f * t)
                        val y = 7f * sin(.83f * t)
                        drawHeart(c, drift - 12f, y, 1.55f, -11f, mix(0xd33e6c, 0xff7396, night))
                        drawHeart(c, drift + 12f, y - 10f + 4f * sin(t), 1.05f, 12f, mix(0xf46888, 0xffb3bb, night))
                    } else ornaments.draw(c, event, t, -111f / scale, cache)
                }
            }
        }
    }

    private fun fireworks(c: Canvas, width: Float, left: Float, right: Float,
                          t: Float, night: Float, batch: SpriteBatch?) {
        val edge = skyTravel(width) + 5f
        val end = width - edge
        val leftEnd = minOf(left, end)
        val rightStart = maxOf(right, edge)
        // A large striped sun can leave too little space on one side of a phone.
        // Launch from the wider opening and stagger the heights in that case.
        val useRight = leftEnd - edge < 48f && end - rightStart > leftEnd - edge
        val useLeft = end - rightStart < 48f && !useRight
        val start = if (useRight) rightStart else edge
        val stop = if (useRight) end else leftEnd
        burst(c, start, stop, width * .30f, 155f, (t + 1.2f) % 6f, mix(0xbd4556, 0xff947d, night), batch)
        burst(c, if (useLeft) edge else rightStart, if (useLeft) leftEnd else end, width * .68f, 96f,
            (t + 5.2f) % 6f, mix(0x6651c7, 0xc499ff, night), batch)
        burst(c, start, stop, width * .50f, 204f, (t + 3.2f) % 6f, mix(0xce7a1a, 0xffdb8a, night), batch)
    }

    private fun drawHeart(c: Canvas, x: Float, y: Float, scale: Float, tilt: Float, color: Int) {
        c.withTranslation(x, y) {
            c.rotate(tilt)
            c.scale(scale, scale)
            ink.color = color or 0xdb000000.toInt()
            c.drawPath(heart, ink)
            ink.color = 0x9bfff3ec.toInt()
            c.drawOval(-5.6f, -5f, -3f, -3.3f, ink)
        }
    }

    // A short rising ember, then decelerating sparks with a shared gravitational drop.
    private fun burst(c: Canvas, start: Float, end: Float, target: Float, y: Float,
                      age: Float, color: Int, batch: SpriteBatch?) {
        if (age >= 2.9f || end <= start) return
        val span = minOf(60f, (end - start) * .5f)
        val x = maxOf(start + span, minOf(target, end - span))
        val scale = span / 60f
        ink.color = rgb(color)
        if (age < .7f) {
            val remaining = 1f - age / .7f
            val top = y + 160f * remaining * remaining
            ink.strokeWidth = 1.4f
            ink.alpha = 150
            c.drawLine(x, top, x, top + 18f * remaining, ink)
            c.drawCircle(x, top, 1.9f, ink)
            return
        }
        val u = (age - .7f) / 2.2f
        val expansion = scale * (1f - (1f - u) * (1f - u) * (1f - u))
        val drop = scale * 43f * u * u
        val stroke = 1.65f - .75f * u
        if (batch == null) ink.strokeWidth = stroke
        for (i in rayX.indices) {
            val radius = expansion * (if (i % 2 == 0) 58f else 36f)
            val tail = radius * (.72f + .24f * u)
            val dx = rayX[i]
            val dy = rayY[i]
            val px = x + dx * radius
            val py = y + dy * radius + drop
            val tx = x + dx * tail
            val ty = y + dy * tail + drop * .82f
            val alpha = ((205 + 32 * sin(i * 3f + 22f * u)) * (1f - u * u)).toInt()
            if (batch != null) {
                val vx = px - tx
                val vy = py - ty
                val length = sqrt(vx * vx + vy * vy)
                val tint = color or (alpha shl 24)
                batch.add(0, (tx + px) * .5f, (ty + py) * .5f, length / 10f, stroke / 1.3f,
                    degrees = atan2(vy, vx) * 57.29578f, color = tint)
                batch.add(1, px, py, (1.8f - u) / 1.4f, color = tint)
            } else {
                ink.alpha = alpha
                c.drawLine(tx, ty, px, py, ink)
                c.drawCircle(px, py, 1.8f - u, ink)
            }
        }
    }

    private fun bats(c: Canvas, width: Float, t: Float, night: Float,
                     diskX: Float, diskY: Float, radius: Float) {
        ink.color = 0xee211932.toInt()
        outline.color = 0xaba9e3 or ((124 * night).toInt() shl 24)
        val margin = skyTravel(width) + 22f
        val span = width + 2f * margin
        for (i in 0..4) {
            val x = (span * (.14f + i * .175f) + t * (44f + 4f * i)) % span - margin
            val flight = 143f + sin(t * 1.2f + i * 2.7f) * 14f + sin(i * 4f) * 37f
            val approach = if (radius == 0f) 0f else
                ((radius + 118f - abs(x - diskX)) / 96f).coerceIn(0f, 1f)
            val y = flight - (flight - (diskY - radius - 24f)).coerceAtLeast(0f) * approach * approach * (3f - 2f * approach)
            val beat = sin(t * (12f + i) + i * 2.3f)
            val size = .72f + .16f * (i % 3)
            c.withTranslation(x, y) {
                c.rotate(9f * cos(t + i))
                c.scale(size, size)
                shape.rewind()
                // Mirror the scalloped wings about the body, keeping the ears still.
                for (side in -1..1 step 2) {
                    val s = side.toFloat()
                    shape.moveTo(0f, -2f)
                    shape.lineTo(2f * s, -4.5f)
                    shape.lineTo(2f * s, -1f)
                    shape.quadTo(7f * s, -6f - 7f * beat, 16f * s, -2f - 9f * beat)
                    shape.quadTo(12f * s, -2f * beat, 10f * s, 2f - 2f * beat)
                    shape.quadTo(7f * s, -1f, 5f * s, 3f)
                    shape.quadTo(3f * s, 1f, 0f, 6f)
                    shape.close()
                }
                if (night > 0f) c.drawPath(shape, outline)
                c.drawPath(shape, ink)
            }
        }
    }

    private fun band(i: Int, color: Int, night: Float): Boolean {
        val fade = 1f - i / 27f
        val alpha = ((18f + 13f * night) * fade * fade).toInt()
        if (alpha == 0) return false
        ink.color = mix(0xa68bff, color, fade) or (alpha shl 24)
        return true
    }

    // Each successive ribbon moves up 4 units and left 1.5. Where the
    // wave slopes upward the ribbons spread apart, and on the way down
    // they overlap more. Composite the full range of slopes in a small
    // texture, with slope on the horizontal axis and height on the vertical.
    private fun gradient(c: Canvas, color: Int, night: Float) {
        for (i in 0 until 27) {
            if (!band(i, color, night)) break
            val left = i * 5f
            val right = i * 3f
            shape.rewind()
            shape.moveTo(0f, left)
            shape.lineTo(32f, right)
            shape.lineTo(32f, right + 21f)
            shape.lineTo(0f, left + 21f)
            shape.close()
            c.drawPath(shape, ink)
        }
    }

    private fun curtain(c: Canvas, width: Float, t: Float, baseline: Float, color: Int, night: Float,
                        sheet: Sprite, cache: SpriteCache?) {
        val dx = (width + 200f) / edge.lastIndex
        val frequency = 5.7f / width.coerceIn(400f, 1050f)
        for (i in edge.indices) {
            val x = dx * i - 100f
            val phase = x * frequency + .28f * t
            edge[i] = baseline + 24f * sin(phase) + 8f * sin(phase * 2.6f - .5f * t)
        }
        if (cache?.accelerated == true && Build.VERSION.SDK_INT >= 29) {
            val entry = cache.raster(sheet, 2f) { gradient(it, color, night) }
            if (entry != null) {
                // The steepest wave has slope (24 + 8 * 2.6) * 5.7 / 400,
                // inside the -2/3 .. +2/3 range represented by the texture.
                for (i in edge.indices) {
                    val x = dx * i - 100f
                    val j = 4 * i
                    strip[j] = x
                    strip[j + 1] = edge[i]
                    strip[j + 2] = x
                    strip[j + 3] = edge[i] - sheet.bounds.height()
                    val end = minOf(i + 2, edge.lastIndex)
                    val slope = if (end == i) 0f else (edge[end] - edge[i]) / (dx * (end - i))
                    val u = (.5f + .75f * slope) * entry.bitmap.width
                    sampling[j] = u
                    sampling[j + 1] = 0f
                    sampling[j + 2] = u
                    sampling[j + 3] = entry.bitmap.height.toFloat()
                }
                c.drawVertices(Canvas.VertexMode.TRIANGLE_STRIP, strip.size, strip, 0, sampling, 0,
                    null, 0, null, 0, 0, cache.texture(entry))
                return
            }
        }
        // Draw individual bands when the textured mesh or its cached gradient is unavailable.
        shape.rewind()
        shape.moveTo(-100f, edge[0])
        for (i in 1..edge.lastIndex) shape.lineTo(dx * i - 100f, edge[i])
        for (i in edge.lastIndex downTo 0) shape.lineTo(dx * i - 100f, edge[i] - 21f)
        shape.close()
        c.withTranslation(0f, 0f) {
            for (i in 0 until 27) {
                if (!band(i, color, night)) break
                c.drawPath(shape, ink)
                c.translate(-1.5f, -4f)
            }
        }
    }
}
