package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

/** Terrain draws the boat, balloon and birds before the foreground, then overlays petals and insects. */
internal class Accents(private val cache: SpriteCache) {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val movement = Path()
    private val main = Path().apply {
        moveTo(-3.5f, -76f)
        quadTo(-25f, -45f, -29f, -18f)
        quadTo(-18f, -15f, -3.5f, -16f)
        close()
    }
    private val jib = Path().apply {
        moveTo(.25f, -69f)
        quadTo(12f, -35f, 29f, -15f)
        quadTo(17f, -10f, .25f, -13f)
        quadTo(6f, -39f, .25f, -69f)
    }
    private val jibLight = Path().apply {
        moveTo(.7f, -66f)
        quadTo(13f, -31f, 29f, -15f)
        quadTo(21f, -13f, 12f, -14f)
        close()
    }
    private val hull = Path().apply {
        moveTo(-36f, -10f)
        quadTo(0f, -6f, 37f, -12f)
        quadTo(33f, -3f, 23f, 0f)
        lineTo(-26f, 0f)
        close()
    }
    private val keel = Path().apply {
        moveTo(-31f, -5f)
        quadTo(1f, -2f, 34f, -7f)
        quadTo(30f, -2f, 23f, 0f)
        lineTo(-26f, 0f)
        close()
    }
    private val balloon = Path().apply {
        moveTo(-7f, 33f)
        cubicTo(-14f, 22f, -31f, 12f, -31f, -7f)
        cubicTo(-31f, -46f, 31f, -46f, 31f, -7f)
        cubicTo(31f, 12f, 14f, 22f, 7f, 33f)
        close()
    }
    private val panel = Path().apply {
        moveTo(-5f, 33f)
        cubicTo(-8f, 21f, -21f, 10f, -21f, -8f)
        cubicTo(-21f, -45f, 21f, -45f, 21f, -8f)
        cubicTo(21f, 10f, 8f, 21f, 5f, 33f)
        close()
    }
    private val stripe = Path().apply {
        moveTo(-2f, 33f)
        cubicTo(-3f, 22f, -8f, 7f, -8f, -8f)
        cubicTo(-8f, -45f, 8f, -45f, 8f, -8f)
        cubicTo(8f, 7f, 3f, 22f, 2f, 33f)
        close()
    }
    private val panelShadow = Path().apply {
        moveTo(6f, -35f)
        cubicTo(24f, -24f, 22f, 17f, 2f, 33f)
        lineTo(7f, 33f)
        cubicTo(14f, 22f, 31f, 12f, 31f, -7f)
        quadTo(31f, -31f, 6f, -35f)
    }
    private var linen = 0
    private var shadow = 0
    private var poppy = 0
    private var orange = 0
    private var dark = 0
    private var amber = 0
    private var feather = 0
    private var night = 0f
    private val petalColors = IntArray(3)

    fun light(tone: Illumination) {
        linen = tone(0xa7b3d8, 0xffe8be, 0xfffbe7)
        shadow = tone(0x58658d, 0xe99979, 0xe3c393)
        poppy = tone(0x943957, 0xe74a5c, 0xe5443c)
        orange = tone(0xd15f48, 0xff8352, 0xff963b)
        dark = tone(0x071126, 0x4a2448, 0x193857)
        amber = tone(0xffce68, 0xffdc76, 0xffcc50)
        feather = tone(0x91a0cd, 0x543056, 0x22416a)
        night = (1f - 1.7f * tone.day).coerceAtLeast(0f)
        val pinkAlpha = (204f - 85f * night).toInt() shl 24
        val whiteAlpha = (250f - 66f * night).toInt() shl 24
        petalColors[0] = linen or pinkAlpha
        petalColors[1] = mix(linen, 0xff95b2, .55f) or pinkAlpha
        petalColors[2] = mix(0xfffefe, 0xd1d6ff, night) or whiteAlpha
    }

    fun draw(c: Canvas, width: Float, left: Float, offset: Float, t: Float, style: AccentStyle) {
        when (style) {
            AccentStyle.SAILBOAT -> {
                val x = 1273f + 7f * sin(t * .17f) - left - offset * .28f
                if (x > -48f && x < width + 94f) sailboat(c, x, t)
            }
            AccentStyle.BALLOON -> {
                val x = 1346f + 23f * sin(t * .089f) - left - offset * .082f
                if (x > -38f && x < width + 38f) airship(c, x, t)
            }
            AccentStyle.BIRDS -> {
                val span = width + 212f
                val progress = width * .66f + 46f - offset * .07f + 19f * t
                flock(c, width, progress % span - 24f, 153f, t, 1f)
                flock(c, width, (progress + .5f * span) % span - 24f, 112f, t + 3f, .68f)
            }
            // The foreground and high sky have separate draw passes.
            else -> Unit
        }
    }

    private val petal = Path().apply {
        moveTo(-4f, 0f)
        cubicTo(-1f, -4f, 5f, -4f, 4f, -1f)
        lineTo(2.6f, 0f)
        cubicTo(6f, 1f, 3f, 5f, -4f, 0f)
    }

    private val petals by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-6f, -5f, 6f, 5f), 4, capacity = 234)
    }

    private fun petalArt(c: Canvas, variant: Int) {
        if (variant == 3) {
            c.drawPath(petal, paint(0xc74c83, 100))
            c.translate(0f, -.7f)
        }
        ink.color = petalColors[minOf(variant, 2)]
        c.drawPath(petal, ink)
    }

    fun petals(c: Canvas, width: Float, seconds: Double, windSeconds: Double, white: Boolean = false) {
        val density = (cache.scale * 2.3f).coerceIn(2f, 6f)
        if (cache.accelerated && petals.draw(c, cache, density, ::petalArt) {
                drift(c, width, seconds, windSeconds, white, this)
            }) return
        drift(c, width, seconds, windSeconds, white, null)
    }

    private fun drift(c: Canvas, width: Float, seconds: Double, windSeconds: Double,
                      white: Boolean, batch: SpriteBatch?) {
        val travel = 12.0 * seconds + 111.0 * windSeconds
        val count = if (white) (width * .154f).toInt().coerceIn(42, 234)
            else (width * .092f).toInt().coerceIn(28, 145)
        // Starting on a different sequence keeps pink and white petals independent.
        val start = if (white) 229 else 0
        for (i in start until start + count) {
            val speed = .48f + (i * .381f % 1f)
            val y = ((i * 191.59f + seconds * 53.0 * speed) % 1032.0).toFloat() - 16f
            val drift = 19f * sin(y * .024f + i)
            val x = ((i * 311.7f + travel * speed) % (width + 62f)).toFloat() + drift - 31f
            val size = if (!white) speed else if (i % 5 == 0) 2.1f + speed * .54f else speed * 1.4f
            val margin = size * 7f + 1f
            if (x < -margin || x > width + margin || y < -margin || y > 1000f + margin) continue
            val angle = ((i * 49f + seconds * 62.0 * speed) % 360.0).toFloat()
            val tilt = if (white) .38f + .76f * cos(i + (1.7f + speed) * seconds).toFloat()
                else .28f + .66f * cos(i + 2.9 * seconds).toFloat()
            val variant = when {
                white -> if (size > 1.2f) 3 else 2
                i % 3 == 0 -> 0
                else -> 1
            }
            if (batch != null) batch.add(variant, x, y, size, size * tilt, angle)
            else c.withTranslation(x, y) {
                c.rotate(angle)
                c.scale(size, size * tilt)
                petalArt(c, variant)
            }
        }
    }

    private val wings by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-12f, -11f, 12f, 9f), 3, capacity = 6)
    }

    private fun butterflyArt(c: Canvas, variant: Int) {
        val color = when (variant) {
            0 -> orange
            1 -> mix(linen, 0x30b6ff, .6f)
            else -> poppy
        }
        for (side in 0..1) {
            c.scale(-1f, 1f)
            c.drawOval(0f, -9f, 10f, 1f, paint(dark))
            c.drawOval(0f, -7.6f, 8f, .5f, paint(color))
            c.drawCircle(4f, 3f, 4f, paint(color))
            c.drawCircle(6f, -5f, 1.3f, paint(linen))
        }
        c.drawOval(-1.3f, -4f, 1.3f, 5f, paint(dark))
    }

    fun butterflies(c: Canvas, width: Float, offset: Float, t: Float) {
        val density = (cache.scale * 1.1f).coerceIn(1.25f, 4f)
        if (cache.accelerated && wings.draw(c, cache, density, ::butterflyArt) {
                flutter(c, width, offset, t, this)
            }) return
        flutter(c, width, offset, t, null)
    }

    private fun flutter(c: Canvas, width: Float, offset: Float, t: Float, batch: SpriteBatch?) {
        for (i in 0..5) {
            val u = t * (.55f + i * .03f) + i * 49f
            val x = width * (.09f + .166f * i) + 46f * cos(u) - offset * .09f
            if (x < -15f || x > width + 15f) continue
            val y = 730f + 121f * sin(.56f * u) + 17f * cos(u * 3f)
            val open = .26f + .74f * (.5f + .5f * sin(17f * t + i))
            val angle = 32f * sin(u * 1.3f)
            val height = .82f + .17f * cos(u)
            if (batch != null) batch.add(i % 3, x, y, open, height, angle)
            else c.withTranslation(x, y) {
                c.rotate(angle)
                c.scale(open, height)
                butterflyArt(c, i % 3)
            }
        }
    }

    private val glow = Paint().apply {
        shader = RadialGradient(0f, 0f, 14f, 0xaeffee64.toInt(), 0x00f7fc68, Shader.TileMode.CLAMP)
    }
    private val lights by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-16f, -16f, 16f, 16f), 2, capacity = 220, tinted = true, permanent = true)
    }

    fun fireflies(c: Canvas, width: Float, left: Float, offset: Float, t: Float) {
        if (night <= 0f) return
        if (cache.accelerated && lights.draw(c, cache, cache.scale.coerceIn(1f, 2f), { target, slot ->
                glow.alpha = 255
                target.drawCircle(0f, 0f, 14f, if (slot == 0) glow else paint(0xffffa4))
            }) {
                flicker(c, width, left, offset, t, this)
            }) return
        flicker(c, width, left, offset, t, null)
    }

    private fun flicker(c: Canvas, width: Float, left: Float, offset: Float, t: Float, batch: SpriteBatch?) {
        for (i in 0..138) {
            val depth = (i % 7) * .05f
            val base = fireflyX[i] - left - offset * (.66f + depth)
            if (base < -50f || base > width + 50f) continue
            val phase = i * 47.14f
            val x = base + 34f * sin(t * (.32f + depth) + phase)
            if (x < -16f || x > width + 16f) continue
            val pulse = (.32f + .68f * sin(phase + t * (1.12f + depth * 2f))).coerceAtLeast(0f)
            val intensity = (255f * night * pulse).toInt()
            if (intensity == 0) continue
            val y = fireflyY[i] + 15f * sin(t * .93f - phase)
            val radius = 1.37f + depth * 3f
            if (batch != null) {
                val tint = 0xffffff or (intensity shl 24)
                batch.add(0, x, y, color = tint)
                batch.add(1, x, y, radius / 14f, color = tint)
            } else {
                glow.alpha = intensity
                c.withTranslation(x, y) { c.drawCircle(0f, 0f, 14f, glow) }
                c.drawCircle(x, y, radius, paint(0xffffa4, intensity))
            }
        }
    }

    private fun paint(color: Int, alpha: Int = 255): Paint {
        ink.color = color or (alpha shl 24)
        return ink
    }

    private companion object {
        val fireflyX = FloatArray(139) { (it * 398.43f % 2840f) - 190f }
        val fireflyY = FloatArray(139) { 620f + (it * 191.43f % 348f) }
    }

    private val wake by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-18f, -2f, 18f, 2f), 1, capacity = 23, tinted = true, permanent = true)
    }

    private fun reflection(c: Canvas, t: Float, batch: SpriteBatch?) {
        // The reflection and wake share one oval mask but follow different waves.
        for (i in 1..15) {
            val u = i / 16f
            val half = 26f * (1f - u) + 2f * sin(i * 1.62f + t)
            if (half <= 0f) continue
            val shift = (2f + 5f * u) * sin(i * 2.91f + 1.2f * t)
            val y = i * 2.73f + .65f * sin(t + i)
            val color = if (i <= 2) poppy else if (i % 3 == 0) shadow else linen
            val alpha = (111f * (1f - u)).toInt()
            if (batch != null) batch.add(0, shift, y + .885f, half / 16f, .885f,
                color = color or (alpha shl 24))
            else c.drawOval(shift - half, y, shift + half, y + 1.77f, paint(color, alpha))
        }
        for (i in 0..6) {
            val dx = -31f - i * 7f + sin(1.3f * t + i) * 5f
            val y = i * .6f + sin(2f * t + i * 1.75f)
            val alpha = 184 - 22 * i
            if (batch != null) batch.add(0, dx - 1f, y + .58f, 9f / 16f, .58f,
                color = linen or (alpha shl 24))
            else c.drawOval(dx - 10f, y, dx + 8f, y + 1.16f, paint(linen, alpha))
        }
    }

    private fun sailboat(c: Canvas, x: Float, t: Float) {
        val bob = sin(1.57f * t)
        c.withTranslation(x, 597f + 1.35f * bob) {
            c.drawOval(-39f, -1f, 35f, 3.1f, paint(dark, 100))
            val cached = cache.accelerated && wake.draw(c, cache, cache.scale.coerceIn(1.5f, 4f),
                { target, _ -> target.drawOval(-16f, -1f, 16f, 1f, paint(0xffffff)) }
            ) { reflection(c, t, this) }
            if (!cached) reflection(c, t, null)
            c.withRotation(1.56f * cos(t * 1.18f) + .56f * bob) {
                ink.strokeWidth = .7f
                c.drawLine(-1f, -74f, 34f, -10f, paint(dark, 170))
                c.drawLine(-31f, -16f, -1f, -14f, paint(dark))
                c.drawRect(-2.5f, -85f, -.6f, -7f, paint(dark))
                c.drawPath(main, paint(linen))
                c.drawPath(jib, paint(shadow))
                c.drawPath(jibLight, paint(linen))
                c.drawLine(-25.4f, -28f, -4f, -26f, paint(shadow, 130))
                c.drawLine(-19f, -43f, -4f, -41f, paint(shadow, 130))
                movement.rewind()
                movement.moveTo(-2.3f, -84f)
                movement.lineTo(-17f, -81f + 1.7f * sin(t * 3.4f))
                movement.lineTo(-2.3f, -78f)
                movement.close()
                c.drawPath(movement, paint(poppy))
                c.drawRoundRect(-16f, -13f, 8f, -7f, 2.3f, 2.3f, paint(linen))
                for (i in 0..2) c.drawRect(-13f + 6f * i, -12f, -9f + 6f * i, -9f, paint(dark))
                c.drawPath(hull, paint(poppy))
                c.drawPath(keel, paint(dark))
                c.drawCircle(-1.5f, -85f, 4f, paint(amber, (57f * night).toInt()))
                c.drawCircle(-1.5f, -85f, 1.2f, paint(amber))
            }
            c.drawOval(23f, -.6f, 42f, 1.2f, paint(linen, 193))
        }
    }

    private fun airship(c: Canvas, x: Float, t: Float) {
        c.withTranslation(x, 134f + 8f * cos(t * .33f)) {
            c.rotate(2.1f * sin(t * .47f))
            ink.strokeWidth = 1f
            c.drawLine(-6f, 32f, -4f, 45f, paint(dark))
            c.drawLine(6f, 32f, 4f, 45f, paint(dark))
            c.drawPath(balloon, paint(poppy))
            c.drawPath(panel, paint(linen))
            c.drawPath(stripe, paint(orange))
            c.drawPath(panelShadow, paint(dark, 68))
            c.drawRoundRect(-7.5f, 30f, 7.5f, 34f, 1.3f, 1.3f, paint(poppy))
            c.drawOval(-3f, 31f, 3f, 34f, paint(amber, (173f + 64f * sin(3f * t)).toInt()))
            c.drawRoundRect(-5f, 43f, 5f, 51f, 1.4f, 1.4f, paint(dark))
            c.drawRect(-5f, 43f, 5f, 45f, paint(orange))
        }
    }

    private fun flock(c: Canvas, width: Float, x: Float, y: Float, t: Float, scale: Float) {
        if (x < -21f * scale || x > width + 170f * scale) return
        c.withTranslation(x, y + 7f * sin(t * .37f)) {
            c.scale(scale, scale)
            movement.rewind()
            for (i in 0..7) {
                val row = (i + 1) / 2
                val dx = -row * 37f + 8f * sin(.4f * t + i)
                val center = x + dx * scale
                if (center < -13f || center > width + 13f) continue
                val dy = row * (if (i % 2 == 0) -11f else 13f) + 3f * cos(.83f * t + 2f * i)
                val flap = sin(4.8f * t + 2.3f * i)
                val size = 1f - .07f * row
                val tip = dy - size * (4f + 5f * flap)
                movement.moveTo(dx - 12f * size, tip)
                movement.quadTo(dx - 6f * size, dy - 7f * size, dx, dy)
                movement.quadTo(dx + 5f * size, dy - 7f * size, dx + 12f * size, tip)
                movement.quadTo(dx + 5f * size, dy - 4f * size, dx, dy + 3f * size)
                movement.quadTo(dx - 6f * size, dy - 4f * size, dx - 12f * size, tip)
            }
            c.drawPath(movement, paint(feather, 230))
        }
    }
}
