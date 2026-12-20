package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Two independent lantern processions. The paper is cached in local coordinates.
 * Light, wind, and water are animated separately from the rigid frames. */
internal class Lanterns(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x3ab57)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f,
            intArrayOf(0xffffca57.toInt(), 0x8bff9b2a.toInt(), 0x32ff7424, 0x00ff6413),
            floatArrayOf(0f, .26f, .56f, 1f), Shader.TileMode.CLAMP)
    }

    private class Paper(val edge: Int, val light: Int, val tint: Int) {
        val raft = Sprite(-18f, -31f, 18f, 5f)
        val balloon = Sprite(-15f, -34f, 15f, 4f)
        val face = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(-3f, -13f, 17f, intArrayOf(rgb(0xfffbd7), rgb(light), rgb(tint)),
                floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
        }
        val silk = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(-1f, -4f, 30f, intArrayOf(rgb(0xfff9af), rgb(light), rgb(tint), rgb(edge)),
                floatArrayOf(0f, .22f, .70f, 1f), Shader.TileMode.CLAMP)
        }
    }

    private val paper = arrayOf(
        Paper(0xd54a29, 0xffd05e, 0xff8a34),
        Paper(0xe57b30, 0xffee9f, 0xffbf56),
        Paper(0xb53140, 0xffad62, 0xfa5440)
    )
    // Keep every light, its moving highlights, and its paper in drawing
    // order. Each pass shares one atlas and only changes positions and tint.
    private val flying by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-18f, -19f, 18f, 19f), 4, capacity = 160, tinted = true)
    }
    private val floating by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-18f, -19f, 18f, 19f), 5, capacity = 190, tinted = true)
    }

    private fun lanternArt(c: Canvas, index: Int, dusk: Float, sky: Boolean) {
        when (index) {
            HALO -> glow(c, 0f, 16f, 16f, 255f)
            RIPPLE -> c.drawOval(-16f, -4f, 16f, 4f, color(0xffffff))
            else -> {
                c.translate(0f, 15f)
                if (sky) skyPaper(c, paper[index], dusk) else paperBox(c, paper[index], dusk)
            }
        }
    }

    private companion object {
        const val HALO = 3
        const val RIPPLE = 4
    }

    private class Light(val x: Float, val phase: Float, val size: Float, val speed: Float,
                        val tint: Int)

    // Both ends of the loop stay outside even the widest panorama and its
    // full parallax range. A shared current keeps neighbors from overtaking.
    private val span = WORLD + 860f
    private fun stream(count: Int, shift: Float = 0f) = Array(count) { i ->
        Light((i + .14f + .72f * random.nextFloat()) * span / count + shift,
            (i * .618034f + random.nextFloat() * .35f) % 1f,
            .83f + .34f * random.nextFloat(), .86f + .28f * random.nextFloat(),
            random.nextInt(paper.size))
    }

    // Stagger the rows so their lights don’t line up at the horizon.
    private val flights = arrayOf(stream(59), stream(40, 36f), stream(25, -23f))
    private val floats = arrayOf(stream(36), stream(24, 14f), stream(17, 74f), stream(13, 42f))

    private fun color(value: Int, alpha: Int = 255): Paint {
        ink.color = value or (alpha shl 24)
        return ink
    }

    private fun glow(c: Canvas, y: Float, rx: Float, ry: Float, strength: Float) {
        if (strength < 1f) return
        halo.alpha = strength.toInt()
        c.withTranslation(0f, y) {
            scale(rx, ry)
            drawCircle(0f, 0f, 1f, halo)
        }
    }

    private val envelope = Path().apply {
        moveTo(-7f, 0f)
        cubicTo(-8.5f, -7f, -13f, -21f, -10.8f, -27f)
        cubicTo(-8f, -32f, 8f, -32f, 10.8f, -27f)
        cubicTo(13f, -21f, 8.5f, -7f, 7f, 0f)
        quadTo(0f, 3f, -7f, 0f)
        close()
    }
    private val crease = Path().apply {
        moveTo(4f, -30f)
        quadTo(8f, -23f, 4f, 0f)
        lineTo(7f, 0f)
        cubicTo(8.5f, -7f, 13f, -21f, 10.8f, -27f)
        quadTo(9f, -29f, 4f, -30f)
        close()
    }
    private val seams = Path().apply {
        moveTo(-5f, -29f)
        quadTo(-8f, -22f, -3.8f, -1f)
        quadTo(-6.4f, -23f, -5f, -29f)
        moveTo(-10.8f, -26f)
        quadTo(0f, -30f, 10.8f, -26f)
        quadTo(0f, -28.2f, -10.8f, -26f)
    }

    private fun skyPaper(c: Canvas, p: Paper, dusk: Float) {
        c.drawPath(envelope, p.silk)
        c.drawPath(crease, color(p.edge, 100))
        c.drawPath(seams, color(0xffedb8, 123))
        c.drawOval(-7.1f, -2.1f, 7.1f, 1.6f, color(p.edge))
        c.drawOval(-5.6f, -1.7f, 5.6f, .7f, color(p.light))
        c.drawOval(-1.7f, -6.1f, 1.6f, -.2f, color(0xffffee, (97 + 158 * dusk).toInt()))
    }

    fun sky(c: Canvas, width: Float, left: Float, offset: Float,
            seconds: Double, windSeconds: Double, dusk: Float, near: Boolean) {
        val density = (cache.scale * 1.14f).coerceIn(1.25f, 3.4f)
        if (cache.accelerated && flying.draw(c, cache, density, { canvas, index ->
                lanternArt(canvas, index, dusk, sky = true)
            }) {
                flights(c, width, left, offset, seconds, windSeconds, dusk, near, density, this)
            }) return
        flights(c, width, left, offset, seconds, windSeconds, dusk, near, density, null)
    }

    private fun flights(c: Canvas, width: Float, left: Float, offset: Float,
                        seconds: Double, windSeconds: Double, dusk: Float, near: Boolean,
                        density: Float, batch: SpriteBatch?) {
        for (row in flights.indices) {
            if ((row == flights.lastIndex) != near) continue
            val origin = left + offset * (.09f + row * .035f)
            val travel = (seconds * 1.1 + windSeconds * 11.0) * (.7 + row * .35)
            val distance = (travel + span) % span
            val riseRate = seconds * (.016 + row * .006)
            val spanScale = .205f + .27f * row + .096f * row * row
            for (a in flights[row]) {
                val base = ((a.x + distance) % span).toFloat() - 430f - origin
                if (base < -88f || base > width + 88f) continue
                val rise = (a.phase + row * row * .207 + riseRate * a.speed) % 1.0
                val y = 444f - rise.toFloat() * 522f
                val launch = ((444f - y) / 90f).coerceIn(0f, 1f)
                val scale = spanScale * a.size * launch * (.82f + .18f * sin(rise * PI).toFloat())
                if (scale < .025f || y < -53f * scale) continue
                val phase = a.x + seconds * a.speed
                val sway = sin(.61 * phase).toFloat()
                val x = base + 8f * sway + 4f * sin(.38 * phase).toFloat()
                if (x < -59f * scale || x > width + 59f * scale) continue
                val angle = 5f * sway + 2f * sin(phase).toFloat()
                val alpha = if (dusk > 0f) (dusk * (153f + 14f * sin(phase * 2.5).toFloat())).toInt() else 0
                if (batch != null) {
                    val radians = angle * .017453293f
                    val dx = sin(radians) * scale
                    val dy = -cos(radians) * scale
                    if (alpha > 0) batch.add(HALO, x + 12f * dx, y + 12f * dy,
                        51f * scale / 16f, 54f * scale / 16f, angle, color = 0xffffff or (alpha shl 24))
                    batch.add(a.tint, x + 15f * dx, y + 15f * dy, scale, degrees = angle)
                } else c.withTranslation(x, y) {
                    val p = paper[a.tint]
                    rotate(angle)
                    scale(scale, scale)
                    glow(this, -12f, 51f, 54f, alpha.toFloat())
                    cache.draw(this, p.balloon, density) { skyPaper(it, p, dusk) }
                }
            }
        }
    }

    private fun polygon(vararg xy: Int) = Path().apply {
        moveTo(xy[0].toFloat(), xy[1].toFloat())
        for (i in 2 until xy.size step 2) lineTo(xy[i].toFloat(), xy[i + 1].toFloat())
        close()
    }
    private val base = polygon(-16,-5, -7,-8, 16,-6, 16,-3, 6,2, -16,-1)
    private val rim = polygon(-16,-5, -7,-8, 16,-6, 6,-1)
    private val front = polygon(-12,-26, 5,-24, 5,-3, -12,-5)
    private val side = polygon(5,-24, 12,-27, 12,-6, 5,-3)
    private val lip = polygon(-12,-26, -5,-29, 12,-27, 5,-24)
    private val blossom = Path().apply {
        for (i in 0..4) {
            val t = 2.0 * PI * i / 5
            addCircle(-4f + 2.3f * cos(t).toFloat(), -15f + 2.3f * sin(t).toFloat(),
                1.45f, Path.Direction.CW)
        }
    }

    private fun paperBox(c: Canvas, p: Paper, dusk: Float) {
        c.drawPath(base, color(0x512633))
        c.drawPath(rim, color(0xa94c27))
        c.drawPath(front, p.face)
        c.drawPath(side, color(mix(p.tint, p.edge, .37f)))
        c.drawPath(lip, color(mix(p.edge, p.light, .36f)))
        c.drawOval(-8f, -27.8f, 8f, -25.4f, color(mix(p.tint, 0xfff5b4, dusk)))
        for (x in -12..5 step 17) {
            val y = if (x < 0) -26f else -24f
            c.drawRect(x - .44f, y, x + .44f, y + 21f, color(p.edge, 184))
        }
        c.drawPath(blossom, color(p.edge, 115))
        c.drawCircle(-4f, -15f, 1f, color(0xfff9cd))
    }

    private fun reflection(c: Canvas, p: Paper, phase: Double, dusk: Float, waves: Float,
                           batch: SpriteBatch?, cx: Float, cy: Float, scale: Float) {
        if (batch != null) {
            val alpha = (153f * dusk).toInt()
            if (alpha > 0) batch.add(HALO, cx, cy + 12f * scale,
                27f * scale / 16f, 39f * scale / 16f, color = 0xffffff or (alpha shl 24))
            batch.add(RIPPLE, cx + .5f * scale, cy + .25f * scale,
                20.5f * scale / 16f, 3.25f * scale / 4f, color = 0x79311733)
        } else {
            glow(c, 12f, 27f, 39f, 153f * dusk)
            c.drawOval(-20f, -3f, 21f, 3.5f, color(0x311733, 121))
        }
        for (j in 0..5) {
            val u = j / 6f
            val ripple = sin(phase + j * 2.29).toFloat()
            val x = (2f + 5f * u) * ripple * waves
            val y = 3.5f + j * 4.5f + u * 3f * ripple
            val w = (13f + 2f * ripple) * (1f - u * .69f)
            val tone = if (j % 3 == 0) p.tint else p.light
            val alpha = (63f + 124f * dusk) * (1f - u)
            if (batch != null) {
                val half = 1.65f - u
                batch.add(RIPPLE, cx + x * scale, cy + (y + half) * scale,
                    w * scale / 16f, half * scale / 4f, color = tone or (alpha.toInt() shl 24))
            } else c.drawOval(x - w, y, x + w, y + 3.3f - u * 2f, color(tone, alpha.toInt()))
        }
    }

    fun water(c: Canvas, width: Float, left: Float, offset: Float,
              seconds: Double, windSeconds: Double, dusk: Float, s: VistaSettings, near: Boolean) {
        val density = (cache.scale * 1.14f).coerceIn(1.25f, 3.4f)
        if (cache.accelerated && floating.draw(c, cache, density, { canvas, index ->
                lanternArt(canvas, index, dusk, sky = false)
            }) {
                procession(c, width, left, offset, seconds, windSeconds, dusk, s, near, density, this)
            }) return
        procession(c, width, left, offset, seconds, windSeconds, dusk, s, near, density, null)
    }

    private fun procession(c: Canvas, width: Float, left: Float, offset: Float,
                           seconds: Double, windSeconds: Double, dusk: Float, s: VistaSettings,
                           near: Boolean, density: Float, batch: SpriteBatch?) {
        val waves = when (s.art.water) {
            WaterStyle.SWELL -> 1.4f
            WaterStyle.SILK -> .65f
            WaterStyle.INK -> 1f
        }
        // Keep the closest row in open water, short of foam, lily pads or the pier.
        val limit = when (s.scene) {
            SceneKind.GARDEN, SceneKind.BEACH -> 622f
            SceneKind.SHRINE, SceneKind.COAST -> 683f
            SceneKind.CITY -> 706f
            else -> 730f
        }
        val start = if (near) 2 else 0
        val end = if (!near) 1 else if (limit < 640f) 2 else 3
        for (row in start..end) {
            val origin = left + offset * (.31f + .059f * row)
            val travel = ((seconds * 2.4 + windSeconds * 4.3) * (.55 + row * .31)) % span
            for (a in floats[row]) {
                val x = ((a.x + travel) % span).toFloat() - 430f - origin
                val scale = (.29f + .23f * row) * a.size
                if (x < -50f * scale || x > width + 50f * scale) continue
                val phase = seconds * 1.27 * a.speed + a.x
                val bob = sin(phase).toFloat()
                val level = when (row) {
                    0 -> 536f + a.phase * 15f
                    1 -> 565f + a.phase * 19f
                    2 -> 606f + a.phase * minOf(26f, limit - 606f)
                    else -> limit - 31f + a.phase * 31f
                }
                val y = level + waves * (1.4f * bob + .55f * sin(.57 * phase).toFloat())
                val p = paper[a.tint]
                val angle = waves * 2.1f * bob
                val alpha = if (dusk > 0f) (dusk * (167f + 12f * sin(2.8 * phase).toFloat())).toInt() else 0
                if (batch != null) {
                    reflection(c, p, phase, dusk, waves, batch, x, y, scale)
                    if (alpha > 0) batch.add(HALO, x, y - 13f * scale,
                        46f * scale / 16f, color = 0xffffff or (alpha shl 24))
                    val radians = angle * .017453293f
                    batch.add(a.tint, x + sin(radians) * 15f * scale, y - cos(radians) * 15f * scale,
                        scale, degrees = angle)
                } else c.withTranslation(x, y) {
                    scale(scale, scale)
                    reflection(this, p, phase, dusk, waves, null, x, y, scale)
                    glow(this, -13f, 46f, 46f, alpha.toFloat())
                    withRotation(angle) {
                        cache.draw(this, p.raft, density) { paperBox(it, p, dusk) }
                    }
                }
            }
        }
    }
}
