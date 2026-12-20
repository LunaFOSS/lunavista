package com.lunavista.app

import android.graphics.Canvas
import androidx.core.graphics.withTranslation
import androidx.core.graphics.withClip
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.roundToInt
import kotlin.random.Random

/** Each renderer owns its scene so mutable paints, paths and sprite caches stay local. */
class VistaScene {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sky = Paint()
    private val vapor = Paint(Paint.ANTI_ALIAS_FLAG)
    private val underCloud = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fogPaint = Paint()
    private var rainHaze = 0
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val seasonalEffects = SeasonalEffects()
    private var lastMinute = -1
    private var lastMist = -1f
    private var lastSeed = 0
    private var lastScene: SceneKind? = null
    private var lastWinter = false
    private var lastPalette: SkyPalette? = null
    private var lastPeaks: PeakStyle? = null
    private lateinit var land: Terrain
    internal val sprites get() = land.sprites
    private val atmosphere = Atmosphere()
    private lateinit var light: Daylight
    private val random = Random(4161)
    private data class Particle(val x: Float, val y: Float, val size: Float, val speed: Float)
    private fun particles(count: Int) = Array(count) {
        Particle(random.nextFloat(), random.nextFloat(), random.nextFloat(), random.nextFloat())
    }
    private val stars = particles(480)
    private val starSheet by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-6f, -6f, 6f, 6f), count = 3, capacity = 320, tinted = true, permanent = true)
    }
    private val clouds = particles(239)
    private val weather = Precipitation(random)
    private val spectrum = intArrayOf(0xff645b, 0xffb351, 0xffeb7e, 0x73d990, 0x70bdf9, 0xaaa1ef, 0xdf99f4)

    private fun radial(color: Int, opacity: Int): Shader = RadialGradient(0f, 0f, 1f,
        intArrayOf(color or (opacity shl 24), color or ((opacity * .66f).toInt() shl 24), color),
        floatArrayOf(0f, .47f, 1f), Shader.TileMode.CLAMP)

    private fun prepare(s: VistaSettings, date: LocalDateTime) {
        val tick = (s.lightMinute(date) * 6).toInt()
        val mist = (max(s.rain, s.snow) * .72f + s.fog * .45f +
            max(0f, s.clouds - .5f) * .72f).coerceIn(0f, 1f)
        val winter = s.scene == SceneKind.BAMBOO && s.winterBamboo
        val newTerrain = lastScene == null || lastSeed != s.seed
        val changed = newTerrain || lastScene != s.scene || lastPeaks != s.art.peaks ||
            lastPalette != s.art.palette || lastMist != mist || lastWinter != winter
        if (!changed && tick == lastMinute) return
        val next = s.lightAt(tick / 6f)
        val relight = changed || light != next || daylightFraction(lastMinute / 6f) != daylightFraction(tick / 6f)
        if (newTerrain) land = Terrain(s.seed)
        if (relight) sprites.relight(gradual = !changed && s.autoTime && tick == lastMinute + 1)
        lastScene = s.scene
        lastWinter = winter
        lastPalette = s.art.palette
        lastPeaks = s.art.peaks
        lastSeed = s.seed
        lastMinute = tick
        lastMist = mist
        // The sun and moon move with each ten-second tick even when terrain lighting stays constant.
        atmosphere.light(next, tick / 6f, mist)
        if (!relight) return
        light = next
        val gray = mix(0xadbacc, 0x252b42, light.starlight)
        sky.shader = linear(0f, 615f, mix(light.zenith, gray, mist * .89f),
            mix(light.horizon, gray, mist * .72f))
        land.light(light, tick / 6f, mist, s.scene, s.art.peaks, winter)
        val white = mix(light.cloud, gray, mist * .67f)
        vapor.shader = radial(white, 235)
        underCloud.shader = radial(mix(light.peak, gray, .17f), 163)
        rainHaze = mix(light.haze, gray, .875f)
        fogPaint.shader = linear(180f, 820f, mix(light.haze, gray, .75f), gray)
        glow.shader = radial(0xffe5a1, 132)
    }

    fun draw(canvas: Canvas, settings: VistaSettings, date: LocalDateTime,
             elapsedSeconds: Float, pan: Float, widthPx: Int = canvas.width, heightPx: Int = canvas.height) {
        drawAt(canvas, settings, date, elapsedSeconds.toDouble(), elapsedSeconds.toDouble() * settings.wind,
            pan, widthPx, heightPx)
    }

    internal fun drawAt(canvas: Canvas, settings: VistaSettings, date: LocalDateTime,
                        seconds: Double, windSeconds: Double, pan: Float,
                        widthPx: Int = canvas.width, heightPx: Int = canvas.height,
                        scrubbing: Boolean = false, accelerated: Boolean = canvas.isHardwareAccelerated,
                        panning: Boolean = false) {
        if (heightPx <= 0 || widthPx <= 0) return
        prepare(settings, date)
        val scale = sceneScale(widthPx, heightPx)
        val width = widthPx / scale
        sprites.begin(settings, scale, width, scrubbing, accelerated, panning)
        val left = (WORLD - width) * .5f
        val offset = (pan.coerceIn(0f, 1f) - .5f) * travelPixels(widthPx, heightPx) / scale
        val t = seconds.toFloat()
        val s = settings
        val art = s.art
        val event = s.event(date)
        val fog = max(s.fog, max(s.rain * .24f, s.snow * .36f))
        val wet = s.snow > 0f || s.rain > 0f
        // With no intervening terrain, combine the two haze passes. Drops between them
        // can absorb a flat tint, but a fog gradient over the drops needs its own pass.
        val merge = fog > 0f && (!wet || s.fog == 0f) && s.scene != SceneKind.DESERT &&
            !(s.scene == SceneKind.FOREST && s.distantTrees)
        val veil = if (merge) (fog * .53f * 255f).toInt() else 0
        val front = land.foregroundLimit(s)
        val back = land.backgroundLimit(s, front)
        // An opaque continuous ridge hides everything down to y=820.
        // Leave a safety margin above and below for low-resolution previews.
        val skyBottom = minOf(back, when (art.peaks) {
            PeakStyle.ROLLING -> 380f
            PeakStyle.ALPINE -> 368f
            PeakStyle.FUJI -> 436f
            PeakStyle.MESAS -> 466f
            else -> if (s.scene == SceneKind.BEACH) 520f else back
        })
        canvas.withClip(0f, 0f, widthPx.toFloat(), heightPx.toFloat()) {
            canvas.scale(scale, scale)
            canvas.translate(0f, min(0f, (heightPx / scale - 1000f) * .5f))
            // Distant terrain stops at the middle layer. Rear precipitation extends to the foreground.
            canvas.withClip(0f, 0f, width, back) {
                canvas.drawRect(0f, 0f, width, skyBottom, sky)
                if (skyBottom < 512f && back > 810f) canvas.drawRect(0f, 810f, width, back, sky)
                val skyLeft = left + offset * .045f
                if (art.stars != StarStyle.NONE && light.starlight > 0f)
                    stars(canvas, width, t, skyLeft, art.stars)
                if (AccentStyle.AURORA in art.accents && event != Occasion.AURORA)
                    seasonalEffects.draw(canvas, Occasion.AURORA, width, t, light, sprites)
                if (AccentStyle.METEORS in art.accents && light.starlight > 0f) meteors(canvas, width, t)
                atmosphere.disk(canvas, skyLeft, art.sky)
                if (event == Occasion.RAINBOW) rainbow(canvas, width)
                if (s.clouds > 0f) when (art.clouds) {
                    CloudStyle.NONE -> Unit
                    CloudStyle.CLASSIC -> clouds(canvas, width, left + offset * .08f, seconds, windSeconds, s)
                    else -> atmosphere.clouds(canvas, width, left + offset * .08f, seconds, windSeconds, s)
                }
                if (event == Occasion.STAR) holidayStar(canvas, width, t)
                seasonalEffects.draw(canvas, event, width, t, light, sprites)
                land.background(canvas, width, left, offset, s, seconds, windSeconds, atmosphere.center - skyLeft)
                if (merge) {
                    val a = (fog * .68f * 255f).toInt()
                    val opacity = a + veil - (a * veil + 127) / 255
                    if (s.fog > 0f) {
                        fogPaint.alpha = opacity
                        canvas.drawRect(0f, 0f, width, back, fogPaint)
                    } else canvas.drawColor(rainHaze or (opacity shl 24))
                } else if (fog > 0f) mist(canvas, width, fog * .68f, s.fog > 0f)
            }
            canvas.withClip(0f, 0f, width, front) {
                land.middle(canvas, width, left, offset, s, t)
                if (wet) weather.draw(canvas, width, seconds, windSeconds, s, false, front,
                    rainHaze or (veil shl 24), cache = sprites)
                if (!merge && fog > 0f) mist(canvas, width, fog * .53f, s.fog > 0f)
            }
            land.front(canvas, width, left, offset, s, seconds, windSeconds)
            if (fog > 0f) mist(canvas, width, fog * .13f, s.fog > 0f)
            if (wet) weather.draw(canvas, width, seconds, windSeconds, s, true, 1000f, cache = sprites)

            // One neutral fill covers the entire wallpaper, including lights
            // and precipitation. Changing strength doesn't invalidate artwork.
            val dim = s.dimming
            if (dim.enabled) {
                val day = if (dim.easeAtNight) daylightFraction(lastMinute / 6f) else 1f
                val alpha = (dim.percent * 255f / 100f * day).roundToInt()
                if (alpha > 0) canvas.drawColor(alpha shl 24)
            }
        }
    }

    private fun meteors(c: Canvas, width: Float, t: Float) {
        for (i in 0..2) {
            val phase = ((t + .35f + i * 4.57f) % 14f) / 1.09f
            if (phase >= 1f) continue
            val x = width * (.69f + i * .103f) - phase * (175f + i * 46f)
            val y = 39f + i * 29f + phase * 125f
            val brightness = sin(phase * PI.toFloat()) * light.starlight
            paint.color = rgb(0xd6eeff)
            for (j in 0..13) {
                val f = 1f - j / 14f
                val dx = 6.2f + i
                paint.alpha = (216f * brightness * f * f).toInt()
                paint.strokeWidth = 1.9f * f
                c.drawLine(x + j * dx, y - j * 4f, x + (j + 1) * dx, y - (j + 1) * 4f, paint)
            }
            paint.alpha = (255f * brightness).toInt()
            c.drawCircle(x, y, 2.1f, paint)
        }
    }

    private fun stars(c: Canvas, width: Float, t: Float, x0: Float, style: StarStyle) {
        // Tint white shapes per vertex so twinkling, size and pulse stay
        // independent, without recording hundreds of tiny paths at night.
        if (sprites.accelerated && sprites.scale >= 1f &&
            starSheet.draw(c, sprites, sprites.scale.coerceIn(1f, 4f), artwork = { target, i ->
                paint.color = -1
                when (i) {
                    0 -> target.drawCircle(0f, 0f, 1f, paint)
                    1 -> atmosphere.star(target, 0f, 0f, 1f, StarStyle.DIAMOND, paint)
                    else -> atmosphere.star(target, 0f, 0f, .6f, StarStyle.GLINT, paint)
                }
            }) { drawStars(c, width, t, x0, style, this) }) return
        drawStars(c, width, t, x0, style, null)
    }

    private fun drawStars(c: Canvas, width: Float, t: Float, x0: Float, style: StarStyle, batch: SpriteBatch?) {
        for (point in stars) {
            val x = point.x * WORLD - x0
            if (x !in 0f..width) continue
            val y = point.y * 407f
            val pulse = .84f + .16f * cos(2f * t + point.speed * 40f)
            val alpha = ((71f + 155f * point.speed) * pulse * light.starlight * (1f - point.y * .72f)).toInt()
            if (alpha == 0) continue
            val color = 0xf0f6ff or (alpha shl 24)
            if (batch != null) {
                when {
                    style == StarStyle.DUST -> {
                        batch.add(0, x, y, .48f + point.size * .92f, color = color)
                        val dust = 0xf0f6ff or ((alpha / 2) shl 24)
                        batch.add(0, x + 8f + point.speed * 25f, y + point.size * 16f, .72f, color = dust)
                        batch.add(0, x - 11f, y - 17f * point.speed, .82f, color = dust)
                    }
                    style == StarStyle.DIAMOND -> batch.add(1, x, y, (2f + 2f * point.size * pulse) / 4f, color = color)
                    style == StarStyle.GLINT && point.speed > .76f ->
                        batch.add(2, x, y, (2.7f + point.size * pulse * 3f) / 4.5f, color = color)
                    else -> batch.add(0, x, y, .42f + point.size * .64f, color = color)
                }
                continue
            }
            paint.color = color
            when {
                style == StarStyle.DUST -> {
                    c.drawCircle(x, y, .48f + point.size * .92f, paint)
                    paint.alpha /= 2
                    c.drawCircle(x + 8f + point.speed * 25f, y + point.size * 16f, .72f, paint)
                    c.drawCircle(x - 11f, y - 17f * point.speed, .82f, paint)
                }
                style == StarStyle.DIAMOND || style == StarStyle.GLINT && point.speed > .76f ->
                    atmosphere.star(c, x, y, point.size * pulse, style, paint)
                else -> c.drawCircle(x, y, .42f + point.size * .64f, paint)
            }
        }
    }

    private fun holidayStar(c: Canvas, width: Float, t: Float) {
        val x = width * .60f
        val y = 146f
        val span = 12f + 1.5f * sin(t * 1.6f)
        ellipse(c, x, y, span * 3, span * 3, glow)
        paint.color = rgb(0xfff7d5)
        paint.strokeWidth = 1.45f
        c.drawLine(x - .72f * span, y, x + .72f * span, y, paint)
        c.drawLine(x, y - span, x, y + span, paint)
        c.drawCircle(x, y, 3.4f, paint)
    }

    private fun rainbow(c: Canvas, width: Float) {
        val radius = min(652f, max(335f, width * .45f))
        val x = width * .54f
        val y = radius + 121f
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5.3f
        for (i in spectrum.indices) {
            paint.color = spectrum[i] or 0x55000000
            c.drawCircle(x, y, radius - i * 5f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun ellipse(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, p: Paint) {
        c.withTranslation(x, y) {
            c.scale(rx, ry)
            c.drawCircle(0f, 0f, 1f, p)
        }
    }

    private fun clouds(c: Canvas, width: Float, left: Float, seconds: Double, windSeconds: Double, s: VistaSettings) {
        val travel = 2.0 * seconds + 195.0 * windSeconds
        val total = clouds.size * s.clouds
        for (i in clouds.indices) {
            if (i >= total) break
            val a = clouds[i]
            val y = a.y * (349f + s.clouds * 87f) - 20f
            val drift = (travel * (.6f + a.speed * .8f) % 3220.0).toFloat()
            val x = (a.x * 3220f + drift) % 3220f - 380f - left
            val w = (88f + 119f * a.size) * (.91f + s.clouds * .36f)
            if (x + w < 0f || x - w > width) continue
            val h = w * (.177f + a.speed * .103f)
            val opacity = min(1f, total - i) * (1f - y * .00148f)
            underCloud.alpha = (opacity * 240).toInt().coerceIn(0, 255)
            vapor.alpha = (opacity * 243).toInt().coerceIn(0, 255)
            ellipse(c, x, y + h * .50f, w, h, underCloud)
            ellipse(c, x - w * .10f, y - h * .23f, w, h, vapor)
        }
    }

    private fun mist(c: Canvas, width: Float, strength: Float, fog: Boolean) {
        val alpha = (strength * 255).toInt()
        if (alpha == 0) return
        if (fog) {
            fogPaint.alpha = alpha
            c.drawRect(0f, 0f, width, 1000f, fogPaint)
        } else {
            // Rain and snow have a much lighter veil. Use its midpoint color
            // instead of shading three extra gradients over the whole display.
            c.drawColor(rainHaze or (alpha shl 24))
        }
    }
}
