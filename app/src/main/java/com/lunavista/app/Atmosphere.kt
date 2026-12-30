package com.lunavista.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import androidx.core.graphics.withClip
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal class Atmosphere {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint()
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloudShade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shape = Path()
    private val random = Random(2934)
    private class Bank(val x: Float, val y: Float, val scale: Float, val speed: Float)
    private val clouds = List(64) {
        Bank((it % 16 + random.nextFloat()) * 220f, 44f + random.nextFloat() * 349f,
            .42f + random.nextFloat() * .85f, .48f + random.nextFloat() * .48f)
    }
    private val cumulus = Path().apply {
        moveTo(-148f, 1f)
        quadTo(-131f, -6f, -100f, -7f)
        cubicTo(-98f, -20f, -76f, -25f, -63f, -20f)
        cubicTo(-61f, -36f, -48f, -47f, -30f, -45f)
        cubicTo(-14f, -90f, 49f, -82f, 52f, -37f)
        cubicTo(62f, -44f, 83f, -35f, 87f, -20f)
        cubicTo(110f, -22f, 114f, -13f, 117f, -9f)
        quadTo(139f, -8f, 153f, 0f)
        quadTo(42f, 9f, -148f, 1f)
        close()
    }
    private val underside = Path().apply {
        moveTo(-129f, 1f)
        quadTo(-96f, -2f, -78f, -1f)
        quadTo(-60f, -15f, -34f, -11f)
        cubicTo(-20f, -31f, 27f, -39f, 42f, -17f)
        quadTo(59f, -22f, 70f, -10f)
        lineTo(139f, 0f)
        quadTo(-21f, 10f, -129f, 1f)
        close()
    }
    private val wisp = Path().apply {
        moveTo(-190f, 2f)
        cubicTo(-84f, 3f, -18f, -53f, 78f, -35f)
        quadTo(16f, -39f, 0f, -21f)
        quadTo(94f, -31f, 174f, -8f)
        cubicTo(83f, -17f, -10f, 8f, -190f, 2f)
        close()
    }
    private val crescent = Path().apply {
        moveTo(9f, -38f)
        cubicTo(-43f, -24f, -16f, 40f, 32f, 15f)
        cubicTo(7f, 61f, -53f, 32f, -38f, -13f)
        quadTo(-27f, -43f, 9f, -38f)
        close()
    }

    var centerY = 0f
        private set
    private var radius = 0f
    private var disk = 0
    private var moon = false
    private var origin = 0f
    private var haze = 0f
    val center get() = origin

    fun light(d: Daylight, minutes: Float, mist: Float) {
        val day = daylightFraction(minutes)
        val altitude = -cos(minutes * kotlin.math.PI.toFloat() / 720f)
        moon = day < .2f
        val warm = 1f - abs(day - .52f) * 1.92f
        // Sun and moon exchange places below the horizon.
        centerY = if (moon) 174f + 394f * (1f + altitude) * 1.38f
            else 147f + 372f * (1f - altitude) * .83f
        radius = if (moon) 36f else 43f + 24f * warm
        origin = WORLD * .5f + 40f + 48f * sin((minutes - 720f) * kotlin.math.PI.toFloat() / 720f)
        haze = mist
        disk = if (moon) 0xe1efff else mix(0xfff9da, 0xffd07c, warm)
        val halo = if (moon) 0xb0caff else mix(0xfff5c1, 0xff9748, warm)
        glow.shader = RadialGradient(0f, 0f, radius * 4.6f,
            intArrayOf(halo or 0xcc000000.toInt(), halo or 0x70000000, halo or 0x28000000, halo),
            floatArrayOf(0f, .22f, .51f, 1f), Shader.TileMode.CLAMP)
        val white = mix(d.cloud, mix(0xa2adbc, 0x28274c, d.starlight), mist)
        val low = mix(white, d.zenith, .46f)
        cloudPaint.shader = LinearGradient(0f, -75f, 0f, 14f, rgb(white), rgb(mix(white, low, .52f)), Shader.TileMode.CLAMP)
        cloudShade.color = rgb(low)
    }

    fun diskRadius(style: SkyStyle): Float = when {
        style == SkyStyle.NONE || centerY > 540f -> 0f
        style == SkyStyle.STRIPES -> radius * 1.62f
        style == SkyStyle.SOFT -> radius * 1.14f
        moon && style == SkyStyle.HALO -> 42f
        else -> radius
    }

    fun disk(c: Canvas, left: Float, style: SkyStyle) {
        val r = diskRadius(style)
        if (r == 0f) return
        val y = centerY
        c.withTranslation(origin - left, y) {
            val alpha = (1f - haze * .78f) * ((540f - y) / 82f).coerceIn(0f, 1f)
            if (style != SkyStyle.STRIPES) {
                glow.alpha = (alpha * if (moon) 148 else 244).toInt()
                c.drawCircle(0f, 0f, radius * 4.6f, glow)
            }
            fill.color = rgb(disk)
            fill.alpha = (alpha * if (style == SkyStyle.SOFT) 150 else 255).toInt()
            when {
                style == SkyStyle.STRIPES -> {
                    // Section the disc into a flat top and progressively thinner bands.
                    for (i in 0..6) {
                        val top = if (i == 0) -r else r * (-.30f + .22f * (i - 1))
                        val bottom = if (i == 0) -.32f * r else top + r * (.215f - .019f * i)
                        fill.color = rgb(mix(disk, if (moon) 0xb39fe0 else 0xff5d6d, i / 6f))
                        fill.alpha = (alpha * 255).toInt()
                        c.withClip(-r, top, r, bottom) { c.drawCircle(0f, 0f, r, fill) }
                    }
                }
                moon && style == SkyStyle.HALO -> c.drawPath(crescent, fill)
                else -> c.drawCircle(0f, 0f, r, fill)
            }
        }
    }

    fun clouds(c: Canvas, width: Float, left: Float, seconds: Double, windSeconds: Double, s: VistaSettings) {
        val style = s.art.clouds
        val travel = 4.0 * seconds + 118.0 * windSeconds
        val total = s.clouds * clouds.size
        for (i in clouds.indices) {
            if (i >= total) break
            val a = clouds[i]
            val x = ((a.x + travel * a.speed) % 3520.0).toFloat() - 520f - left
            if (x < -270f || x > width + 270f) continue
            val opacity = (total - i).coerceAtMost(1f) * (.54f + haze * .36f) * (1f - a.y / 985f)
            cloudPaint.alpha = (opacity * 223).toInt()
            cloudShade.alpha = (opacity * 120).toInt()
            c.withTranslation(x, a.y) {
                c.scale(if (i % 2 == 1) -a.scale else a.scale, a.scale * a.speed)
                when (style) {
                    CloudStyle.BILLOW -> {
                        c.drawPath(cumulus, cloudPaint)
                        c.drawPath(underside, cloudShade)
                        c.drawOval(-133f, 12f, -53f, 17f, cloudPaint)
                    }
                    CloudStyle.WISP -> {
                        c.drawPath(wisp, cloudPaint)
                        c.drawOval(-108f, 6f, 91f, 10f, cloudPaint)
                    }
                    CloudStyle.CUTOUT -> {
                        c.drawRoundRect(-138f, -14f, 109f, 4f, 9f, 9f, cloudPaint)
                        c.drawRoundRect(-85f, -32f, 152f, -15f, 9f, 9f, cloudPaint)
                        c.drawRoundRect(-28f, -49f, 90f, -33f, 8f, 8f, cloudPaint)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun star(c: Canvas, x: Float, y: Float, size: Float, style: StarStyle, ink: Paint) {
        val r = if (style == StarStyle.DIAMOND) 2f + 2f * size else 2.7f + size * 3f
        val w = r * .65f
        shape.rewind()
        shape.moveTo(x, y - r)
        if (style == StarStyle.DIAMOND) {
            shape.lineTo(x + w, y)
            shape.lineTo(x, y + r)
            shape.lineTo(x - w, y)
        } else {
            shape.quadTo(x, y, x + w, y)
            shape.quadTo(x, y, x, y + r)
            shape.quadTo(x, y, x - w, y)
            shape.quadTo(x, y, x, y - r)
        }
        shape.close()
        c.drawPath(shape, ink)
    }
}
