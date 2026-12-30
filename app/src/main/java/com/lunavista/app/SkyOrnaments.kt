package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

internal class SkyOrnaments {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val glow = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0x84ffe5a1.toInt(), 0x57ffe5a1, 0x00ffe5a1),
            floatArrayOf(0f, .47f, 1f), Shader.TileMode.CLAMP)
    }
    private val path = Path()
    private val holidays by lazy(LazyThreadSafetyMode.NONE) { HolidayOrnaments() }
    private val spectrum = intArrayOf(0xff645b, 0xffb351, 0xffeb7e, 0x73d990, 0x70bdf9, 0xaaa1ef, 0xdf99f4)
    private val bulbs = intArrayOf(0xffbd62, 0xff8d74, 0x8beed3, 0xffde82, 0x94c6ff, 0xff8d74, 0xffbd62)

    fun draw(c: Canvas, event: Occasion, t: Float, top: Float, cache: SpriteCache?) {
        when (event) {
            Occasion.STAR -> {
                val span = 12f + 1.5f * sin(t * 1.6f)
                halo(c, 0f, 0f, span * 3f)
                paint.color = rgb(0xfff7d5)
                paint.strokeWidth = 1.45f
                c.drawLine(-.72f * span, 0f, .72f * span, 0f, paint)
                c.drawLine(0f, -span, 0f, span, paint)
                c.drawCircle(0f, 0f, 3.4f, paint)
            }
            Occasion.LANTERNS -> {
                lantern(c, -15f, 7f, 1f, t, top)
                lantern(c, 16f, -12f, .74f, t + 1.5f, top)
            }
            Occasion.KITE -> kite(c, t)
            Occasion.LIGHTS -> lights(c, t, top)
            Occasion.BLOSSOM -> blossom(c, t)
            else -> holidays.draw(c, event, t, top, cache)
        }
    }

    private fun halo(c: Canvas, x: Float, y: Float, radius: Float) {
        c.withTranslation(x, y) {
            c.scale(radius, radius)
            c.drawCircle(0f, 0f, 1f, glow)
        }
    }

    fun rainbow(c: Canvas, width: Float) {
        val radius = (width * .45f).coerceIn(335f, 652f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5.3f
        for (i in spectrum.indices) {
            paint.color = spectrum[i] or 0x55000000
            c.drawCircle(width * .5f, radius + 26f, radius - i * 5f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun lantern(c: Canvas, x: Float, y: Float, size: Float, t: Float, top: Float) {
        val sway = sin(t * .85f)
        val center = x + 4f * sway
        paint.color = 0xaa59364d.toInt()
        paint.strokeWidth = .9f
        c.drawLine(x, top, center, y, paint)
        c.withTranslation(center, y) {
            c.scale(size, size)
            c.rotate(-5f * sway)
            halo(c, 0f, 0f, 28f + 2f * sin(t * 2f))
            paint.color = rgb(0x823449)
            c.drawRoundRect(-6f, -15f, 6f, 15f, 1.5f, 1.5f, paint)
            paint.color = rgb(0xcf3c42)
            c.drawOval(-14f, -12f, 14f, 12f, paint)
            paint.color = rgb(0xff6841)
            c.drawOval(-10f, -12f, 10f, 12f, paint)
            paint.color = rgb(0xffbd62)
            c.drawOval(-5f, -12f, 5f, 12f, paint)
            paint.color = rgb(0xffdc87)
            for (side in -1..1 step 2) {
                c.drawLine(-6f, side * 12f, 6f, side * 12f, paint)
            }
            c.drawCircle(0f, 16f, 1.9f, paint)
            c.rotate(8f * sin(t * 1.3f), 0f, 17f)
            paint.color = rgb(0xe84542)
            c.drawRoundRect(-2f, 18f, 2f, 28f, 1f, 1f, paint)
            paint.color = rgb(0xffc15e)
            c.drawLine(0f, 18f, 0f, 27f, paint)
        }
    }

    private fun kite(c: Canvas, t: Float) {
        c.withTranslation(6f * sin(.55f * t), -12f + 4f * cos(.95f * t)) {
            c.rotate(19f + 7f * sin(.8f * t))
            val wave = 8f * sin(1.7f * t)
            path.rewind()
            path.moveTo(0f, 20f)
            path.cubicTo(wave, 30f, -wave, 35f, wave, 51f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            paint.color = 0xbd463e65.toInt()
            c.drawPath(path, paint)
            paint.style = Paint.Style.FILL
            for (side in -1..1 step 2) {
                path.rewind()
                path.moveTo(0f, -19f)
                path.lineTo(16f * side, -5f)
                path.lineTo(0f, 21f)
                path.close()
                paint.color = rgb(if (side < 0) 0x24acb6 else 0xff784c)
                c.drawPath(path, paint)
                path.rewind()
                path.moveTo(0f, -19f)
                path.lineTo(16f * side, -5f)
                path.lineTo(0f, -5f)
                path.close()
                paint.color = rgb(if (side < 0) 0x83f0df else 0xffcf64)
                c.drawPath(path, paint)
            }
            paint.color = rgb(0xfff6cf)
            c.drawLine(0f, -19f, 0f, 21f, paint)
            c.drawLine(-16f, -5f, 16f, -5f, paint)
            for (i in 0..2) {
                val y = 29f + 9f * i
                val x = wave * if (i == 2) .65f else .23f
                paint.color = rgb(if (i == 1) 0x64daca else 0xffb459)
                c.drawOval(x - 5f, y - 2f, x, y + 2f, paint)
                c.drawOval(x, y - 2f, x + 5f, y + 2f, paint)
            }
        }
    }

    private fun lights(c: Canvas, t: Float, top: Float) {
        val sway = 3f * sin(.7f * t)
        path.rewind()
        path.moveTo(-45f, top)
        path.lineTo(-45f, -111f)
        path.quadTo(sway, 136f, 45f, -111f)
        path.lineTo(45f, top)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = 0xaa514863.toInt()
        c.drawPath(path, paint)
        paint.style = Paint.Style.FILL
        for (i in bulbs.indices) {
            val f = (i - 3) * .21f
            val x = f * 45f + .5f * sway * (1f - f * f)
            val y = 12.5f - 123.5f * f * f
            halo(c, x, y + 5f, 13f + 3f * sin(t * 1.45f + i))
            paint.color = rgb(0x665061)
            c.drawRect(x - 1.5f, y, x + 1.5f, y + 3f, paint)
            paint.color = rgb(bulbs[i])
            c.drawOval(x - 3.1f, y + 2f, x + 3.1f, y + 10f, paint)
            paint.color = rgb(0xfff6df)
            c.drawCircle(x, y + 6f, 1.65f, paint)
        }
    }

    private fun blossom(c: Canvas, t: Float) {
        halo(c, 0f, 0f, 43f)
        c.rotate(5f * sin(t * .7f))
        for (ring in 0..1) {
            val reach = 24f - ring * 7f + 2f * sin(t * 1.35f + ring)
            for (i in 0..7) {
                paint.color = rgb(if (ring == 0) 0xee704d else 0xffb746)
                c.drawOval(-6.5f, -reach, 6.5f, 0f, paint)
                paint.color = rgb(if (ring == 0) 0xffad55 else 0xffdb72)
                c.drawOval(-3.5f, -reach, 3.5f, -6f, paint)
                c.rotate(45f)
            }
            c.rotate(22.5f)
        }
        paint.color = rgb(0xb74845)
        c.drawCircle(0f, 0f, 6f, paint)
        paint.color = rgb(0xffde82)
        c.drawCircle(0f, 0f, 3f, paint)
    }
}
