package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin

/** Small hanging decorations and sky motifs in the same 100-unit space as the holiday star. */
internal class HolidayOrnaments {
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val path = Path()
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, 0x9affebc0.toInt(), 0x00ffcf68, Shader.TileMode.CLAMP)
    }

    private val silver = Sprite(-42f, -29f, 42f, 30f, permanent = true)
    private val wood = Sprite(-44f, -24f, 44f, 26f, permanent = true)
    private val flower = Sprite(-21f, -21f, 21f, 21f, permanent = true)
    private val bread = Sprite(-32f, -29f, 32f, 31f, permanent = true)
    private val star = Path().apply {
        moveTo(0f, -10f)
        for (j in 1..15) {
            val angle = j * .3926991f
            val r = if (j % 2 == 0) 10f else 5.2f
            lineTo(r * sin(angle), -r * cos(angle))
        }
        close()
    }

    fun draw(c: Canvas, event: Occasion, t: Float, top: Float, cache: SpriteCache?) {
        when (event) {
            Occasion.HANUKKIAH -> {
                for (side in -1..1 step 2) {
                    c.cord(44f * side, -4f, top)
                    c.line(44f * side, -4f, 37f * side, 1f, .85f, 0xb49768)
                }
                c.still(cache, silver) { hanukkiah() }
                // On the first day only the raised shamash and rightmost candle are lit.
                c.flame(0f, -25f, t)
                c.flame(37f, -15f, t + 4f)
            }
            Occasion.KINARA -> {
                for (side in -1..1 step 2) c.cord(40f * side, 9f, top)
                c.still(cache, wood) { kinara() }
                c.flame(0f, -21f, t)
            }
            Occasion.FANOUS, Occasion.STAR_LIGHTS -> c.festivalLamps(t, top, event == Occasion.STAR_LIGHTS)
            Occasion.EARTH -> c.earth(t, top)
            Occasion.KOINOBORI -> c.koinobori(t, top)
            Occasion.TWIN_STARS -> c.starPair(t)
            Occasion.DOVE -> c.dove(t)
            Occasion.MARIGOLDS -> c.marigolds(t, top, cache)
            Occasion.MOON_RABBIT -> c.moonRabbit(t, top)
            Occasion.APPLE -> c.apple(t, top)
            Occasion.MATZAH -> c.pendant(t, top) {
                line(0f, -28f, 0f, -18f, 1f, 0xb49768)
                still(cache, bread) { matzah() }
            }
            else -> Unit
        }
    }

    private inline fun Canvas.still(cache: SpriteCache?, sprite: Sprite, art: Canvas.() -> Unit) {
        if (cache?.accelerated == true) {
            cache.draw(this, sprite, cache.scale.coerceIn(1.5f, 3.5f)) { it.art() }
        } else art()
    }

    private fun color(tint: Int): Paint {
        ink.color = rgb(tint)
        return ink
    }

    private inline fun Canvas.shape(fill: Int, outline: Float = 0f, trace: Path.() -> Unit) {
        path.rewind()
        path.trace()
        if (outline > 0f) {
            ink.style = Paint.Style.STROKE
            ink.strokeWidth = outline
        }
        drawPath(path, color(fill))
        ink.style = Paint.Style.FILL
    }

    private fun Canvas.line(x: Float, y: Float, x2: Float, y2: Float, width: Float, tint: Int) {
        ink.strokeWidth = width
        drawLine(x, y, x2, y2, color(tint))
    }

    private fun Canvas.halo(x: Float, y: Float, r: Float) = withTranslation(x, y) {
        scale(r, r)
        drawCircle(0f, 0f, 1f, glow)
    }

    private fun Canvas.cord(x: Float, y: Float, top: Float, sway: Float = 0f) {
        line(x - sway, top, x, y, .85f, 0xb49768)
        drawCircle(x, y - 2f, 2.1f, color(0xffd279))
    }

    private fun Canvas.flame(x: Float, y: Float, t: Float) {
        val tip = x + 1.5f * sin(t * 3.6f)
        val h = 10f + sin(t * 4.3f)
        halo(x, y - 4f, 16f + 2f * sin(t * 3.1f))
        shape(0xffac43) {
            moveTo(tip, y - h)
            cubicTo(x - 6f, y - 3f, x - 2f, y, x, y)
            cubicTo(x + 4f, y, x + 3f, y - 5f, tip, y - h)
        }
        drawOval(x - 1.7f, y - 6f, x + 1.7f, y, color(0xfffce2))
    }

    private fun Canvas.hanukkiah() {
        for (side in -1..1 step 2) {
            for (branch in 1..4) {
                val x = side * branch * 9.25f
                val y = branch * 4.4f
                shape(0xa9daff, 2.6f) {
                    moveTo(x, 1f)
                    cubicTo(x, y * .84f, x * .49f, y, 0f, y)
                }
            }
        }
        line(0f, -9f, 0f, 23f, 4.6f, 0x6aa6ec)
        line(-.9f, -8f, -.9f, 22f, 1.1f, 0xe1f7ff)
        drawRoundRect(-11f, 22f, 11f, 26f, 2f, 2f, color(0xbde6ff))
        drawRoundRect(-15f, 25f, 15f, 28f, 1f, 1f, color(0x457fd8))
        for (i in -4..4) {
            val x = i * 9.25f
            val y = if (i == 0) -9f else 1f
            line(x, y - 17f, x, y - 13f, 1f, 0x394778)
            drawRoundRect(x - 2.6f, y - 15f, x + 2.6f, y, 1f, 1f,
                color(if (i % 2 == 0) 0xf3fbff else 0x2a68ce))
            line(x - 1.6f, y - 14f, x - 1.6f, y - 3f, 1f, 0x94d9ff)
            drawRoundRect(x - 3.8f, y - 3f, x + 3.8f, y + .5f, 1f, 1f, color(0x568ee3))
            line(x - 3f, y - 3f, x + 3f, y - 3f, 1f, 0xf4fdff)
        }
    }

    private fun Canvas.kinara() {
        drawRoundRect(-18f, 18f, 18f, 24f, 2f, 2f, color(0x703e2d))
        drawRoundRect(-42f, 8f, 42f, 19f, 2f, 2f, color(0xab5c30))
        line(-41f, 9f, 41f, 9f, 2f, 0xf5b54f)
        for (i in -3..3) {
            val x = i * 11f
            val y = if (i == 0) -20f else -13f
            val wax = if (i < 0) 0xe53c46 else if (i > 0) 0x249755 else 0x201c2b
            line(x, y - 2f, x, y, 1.2f, 0x241c2c)
            drawRoundRect(x - 3.9f, y, x + 3.9f, 7f, 1.2f, 1.2f, color(wax))
            line(x - 2.5f, y + 1f, x - 2.5f, 4f, 1.1f, mix(wax, 0xffddaa, .45f))
            drawRect(x - 4.7f, 5f, x + 4.7f, 8f, color(0x65352b))
            withTranslation(x, 14f) {
                rotate(45f)
                drawRect(-2f, -2f, 2f, 2f, color(0xffcd67))
            }
        }
    }

    private fun Canvas.festivalLamps(t: Float, top: Float, stars: Boolean) {
        for (i in -1..1) {
            val sway = sin(.82f * t + i)
            val x = 25f * i + 3f * sway
            val y = if (i == 0) 2f else -13f + 3f * i
            val pendant = stars && i != 0
            val scale = if (i == 0) 1f else .58f
            cord(x, y - if (pendant) 9f else 27f * scale, top, 3f * sway)
            withTranslation(x, y) {
                rotate(-5f * sway)
                if (pendant) {
                    halo(0f, 0f, 19f + 3f * sway)
                    drawPath(star, color(0xffc452))
                    drawCircle(0f, 0f, 3.5f, color(0xfffae2))
                } else {
                    scale(scale, scale)
                    halo(0f, 0f, 40f + 3f * sway)
                    shape(0x12616c) {
                        moveTo(0f, -29f)
                        quadTo(2f, -20f, 14f, -13f)
                        lineTo(10f, 12f)
                        lineTo(0f, 22f)
                        lineTo(-10f, 12f)
                        lineTo(-14f, -13f)
                        quadTo(-2f, -20f, 0f, -29f)
                    }
                    drawRoundRect(-9.5f, -11f, 9.5f, 10f, 4f, 4f, color(0xffb846))
                    drawOval(-5.5f, -10f, 5.5f, 9f, color(0xfff2ae))
                    for (side in -1..1 step 2) {
                        line(6f * side, -12f, 5f * side, 11f, 1.5f, 0xbf712a)
                        line(13f * side, -12f, 10f * side, 11f, 1.3f, 0xfed67d)
                    }
                    line(-14f, -13f, 14f, -13f, 2.5f, 0xffd37d)
                    line(-10f, 12f, 10f, 12f, 2.5f, 0xffd37d)
                    line(0f, 20f, 0f, 26f, 1.5f, 0xfcb347)
                    drawCircle(0f, 26f, 2.4f, color(0xffce64))
                }
            }
        }
    }

    private fun Canvas.koinobori(t: Float, top: Float) {
        val sway = 2f * sin(.93f * t)
        line(-37f, top, -37f + sway, 23f, 1.3f, 0xecce94)
        for (i in 0..2) {
            val x = -37f + sway
            val y = -27f + 24f * i
            val wave = sin(2f * t - .8f * i)
            val body = when (i) {
                0 -> 0x435374
                1 -> 0xdf4542
                else -> 0x228dcc
            }
            drawCircle(x, y, 2f, color(0xffcb61))
            withTranslation(x, y) {
                rotate(-5f + wave * 3f)
                val size = 1f - i * .16f
                scale(size, size)
                line(0f, 0f, 10f, -8f, 1f, 0xffe6b4)
                line(0f, 0f, 10f, 8f, 1f, 0xffe6b4)
                val tail = 5f * wave
                shape(body) {
                    moveTo(10f, -8f)
                    cubicTo(38f, -14f, 54f, tail + 2f, 73f, tail - 9f)
                    lineTo(68f, tail)
                    lineTo(73f, tail + 9f)
                    cubicTo(54f, tail - 2f, 38f, 14f, 10f, 8f)
                }
                line(10f, -8f, 10f, 8f, 2.4f, 0xffcf62)
                drawCircle(20f, -1f, 5.7f, color(0xfff6dd))
                drawCircle(20f, -1f, 3.4f, color(0x172038))
                drawCircle(19f, -2f, 1.3f, color(0xffffff))
                shape(0xffdda3, 1.35f) {
                    for (j in 0..3) {
                        val sx = 29f + j * 6f
                        val sy = j * tail * .2f
                        val r = 3.8f - j * .45f
                        moveTo(sx, sy - 2f * r)
                        quadTo(sx + 7f, sy - r, sx, sy)
                        quadTo(sx + 7f, sy + r, sx, sy + 2f * r)
                    }
                }
                line(58f, tail * .75f, 66f, tail, 1f, 0xffcf62)
            }
        }
    }

    private fun Canvas.starPair(t: Float) {
        for (i in 1..16) {
            val u = i / 17f
            val x = u * 54f - 27f
            val y = 12f * cos(u * 3.14159f) + 4f * sin(t - u * 5f)
            drawCircle(x, y, 1.05f + .65f * sin(4f * t - i), color(0xfff4cc))
            drawCircle(x, y + sin(i * 9f) * 7f, .7f, color(0xa6e7ff))
        }
        for (i in -1..1 step 2) {
            val pulse = sin(1.7f * t + i)
            withTranslation(26f * i, -12f * i) {
                halo(0f, 0f, 21f + pulse * 2f)
                rotate(pulse * 6f)
                val size = 1f + .12f * pulse
                scale(size, size)
                shape(if (i < 0) 0xffbe69 else 0x9ceaff) {
                    moveTo(0f, -17f)
                    quadTo(2f, -2f, 13f, 0f)
                    quadTo(2f, 2f, 0f, 17f)
                    quadTo(-2f, 2f, -13f, 0f)
                    quadTo(-2f, -2f, 0f, -17f)
                }
                drawCircle(0f, 0f, 3.8f, color(0xfffef5))
            }
        }
    }

    private fun Canvas.dove(t: Float) {
        translate(4f * sin(t * .75f), 3f * cos(t * 1.1f))
        val wing = 7f * sin(t * 2.6f)
        shape(0xc0d4ee) {
            moveTo(-7f, 1f)
            quadTo(-2f, -16f, 19f, -26f + wing)
            quadTo(20f, -6f, 5f, 5f)
        }
        line(21f, -2f, 36f, 6f, 1.3f, 0x497c52)
        drawOval(27f, -8f, 32f, 2f, color(0xabd458))
        drawOval(33f, -1f, 41f, 5f, color(0x74b94d))
        drawOval(25f, 3f, 31f, 12f, color(0x74b94d))
        shape(0xffb846) {
            moveTo(16f, -9f)
            lineTo(27f, -4f)
            lineTo(17f, -1f)
        }
        shape(0xfffdf3) {
            moveTo(-14f, 2f)
            lineTo(-36f, 10f)
            lineTo(-30f, 13f)
            lineTo(-34f, 19f)
            lineTo(-26f, 18f)
            lineTo(-26f, 23f)
            lineTo(-12f, 11f)
            cubicTo(5f, 19f, 17f, 9f, 20f, -3f)
            cubicTo(24f, -13f, 13f, -17f, 8f, -9f)
            quadTo(2f, -1f, -14f, 2f)
        }
        drawCircle(16f, -8f, 1.5f, color(0x293557))
        shape(0xe2efff) {
            moveTo(7f, 3f)
            quadTo(-4f, -19f, -33f, -29f + wing)
            quadTo(-31f, -19f + wing, -24f, -15f)
            lineTo(-31f, -17f)
            quadTo(-27f, -7f, -20f, -6f)
            lineTo(-26f, -6f)
            quadTo(-17f, 10f, 7f, 3f)
        }
    }

    private fun Canvas.marigolds(t: Float, top: Float, cache: SpriteCache?) {
        val sway = 3f * sin(t * .8f)
        for (i in -1..1) {
            val x = 27f * i + sway
            val y = if (i == 0) 5f else -14f + i * 4f
            cord(x, y, top, sway)
            withTranslation(x, y) {
                rotate(2f * sway)
                val size = if (i == 0) 1f else .71f
                scale(size, size)
                still(cache, flower) { marigold() }
            }
            val fall = (t * .32f + (i + 1) / 3f) % 1f
            val px = x + 6f * sin(9f * fall)
            val py = y + 12f + 30f * fall
            val r = 2.6f * sin(3.14159f * fall)
            drawOval(px - r, py - .6f * r, px + r, py + .6f * r, color(0xffa428))
        }
    }

    private fun Canvas.marigold() {
        for (ring in 0..2) {
            val shade = when (ring) {
                0 -> 0xe5611c
                1 -> 0xff9617
                else -> 0xffc637
            }
            for (petal in 0..7) {
                drawCircle(0f, -13f + ring * 4.5f, 6f - ring, color(shade))
                rotate(45f)
            }
            rotate(22.5f)
        }
        drawCircle(0f, 0f, 4f, color(0xffdf68))
    }

    private inline fun Canvas.pendant(t: Float, top: Float, art: Canvas.() -> Unit) {
        val sway = sin(t * .83f)
        val x = 5f * sway
        cord(x, -28f, top, x)
        withTranslation(x, -28f) {
            rotate(-5f * sway)
            translate(0f, 28f)
            art()
        }
    }

    private fun Canvas.earth(t: Float, top: Float) = pendant(t, top) {
        drawCircle(0f, 0f, 29f, color(0xbbe6f9))
        drawCircle(0f, 0f, 27f, color(0x1562b6))
        drawCircle(-2f, -2f, 25f, color(0x299de0))
        shape(0x89d769) {
            moveTo(-25f, -8f)
            quadTo(-21f, -21f, -7f, -25f)
            lineTo(1f, -20f)
            lineTo(-2f, -15f)
            lineTo(-7f, -15f)
            lineTo(-4f, -10f)
            lineTo(-13f, -4f)
            lineTo(-16f, 1f)
            lineTo(-21f, -4f)
            close()
            moveTo(-16f, 0f)
            lineTo(-6f, 1f)
            lineTo(2f, 7f)
            lineTo(-4f, 16f)
            lineTo(-8f, 22f)
            lineTo(-11f, 13f)
            lineTo(-15f, 9f)
            close()
            moveTo(9f, -21f)
            quadTo(20f, -20f, 25f, -7f)
            lineTo(18f, -9f)
            lineTo(13f, -5f)
            lineTo(23f, 1f)
            lineTo(16f, 15f)
            lineTo(12f, 13f)
            lineTo(10f, 5f)
            quadTo(0f, 1f, 9f, -7f)
            lineTo(6f, -11f)
            lineTo(12f, -15f)
        }
        val drift = 3f * sin(t * .6f)
        drawOval(-18f + drift, -15f, -4f + drift, -12f, color(0xe6fcfd))
        drawOval(-1f + drift, 8f, 12f + drift, 10f, color(0xe6fcfd))
    }

    private fun Canvas.moonRabbit(t: Float, top: Float) = pendant(t, top) {
        halo(0f, 0f, 43f + 2f * sin(t * 1.52f))
        drawRoundRect(-7f, -29f, 7f, 29f, 2f, 2f, color(0x973644))
        drawCircle(0f, 0f, 27f, color(0xff9235))
        drawCircle(0f, -2f, 24f, color(0xffdc83))
        drawCircle(0f, -4f, 21f, color(0xffefbb))
        drawOval(-14f, -2f, 6f, 15f, color(0xb3553d))
        drawOval(-2f, -11f, 12f, 2f, color(0xb3553d))
        drawCircle(-14f, 5f, 4f, color(0xfff7e2))
        drawCircle(8f, -6f, 1.25f, color(0xfff7e2))
        for (ear in 0..1) withTranslation(3f, -9f) {
            rotate(-12f - 34f * ear + 3f * sin(2f * t))
            drawOval(-2.7f, -13f, 2.7f, 2f, color(0xb3553d))
        }
        line(-4f, 14f, 9f, 14f, 3f, 0xb3553d)
        line(0f, 29f, 0f, 34f, 1.5f, 0xffcc62)
        drawCircle(0f, 35f, 2f, color(0xffb743))
        line(0f, 38f, 0f, 43f, 4f, 0xd43339)
    }

    private fun Canvas.apple(t: Float, top: Float) = pendant(t, top) {
        line(0f, -28f, 2f, -9f, 3f, 0x683d28)
        shape(0x8acc53) {
            moveTo(1f, -15f)
            quadTo(2f, -30f, 21f, -27f)
            quadTo(15f, -14f, 1f, -15f)
        }
        shape(0xd52945) {
            moveTo(0f, -12f)
            cubicTo(-35f, -28f, -22f, 30f, -6f, 24f)
            quadTo(0f, 21f, 6f, 24f)
            cubicTo(22f, 30f, 35f, -28f, 0f, -12f)
        }
        drawOval(-18f, -11f, 0f, 16f, color(0xf34341))
        drawOval(-15f, -7f, -11f, 1f, color(0xffaaa0))
        val drip = 1.5f * sin(2f * t)
        shape(0xffb528) {
            moveTo(0f, -12f)
            cubicTo(10f, -18f, 21f, -15f, 22f, -4f)
            quadTo(16f, -9f, 16f, 4f + drip)
            cubicTo(16f, 9f + drip, 10f, 9f + drip, 10f, 3f)
            quadTo(11f, -5f, 6f, -4f)
            quadTo(-3f, 2f, 0f, -12f)
        }
        line(4f, -11f, 11f, -13f, 2f, 0xffec97)
    }

    private fun Canvas.matzah() {
        for (i in 0..1) withTranslation(i * 6f - 4f, 0f) {
            rotate(if (i == 0) -14f else 10f)
            drawRoundRect(-21f, -22f, 21f, 22f, 3f, 3f, color(0xc67638))
            drawRoundRect(-19f, -20f, 19f, 20f, 2f, 2f, color(if (i == 0) 0xf3bb69 else 0xffdf99))
            if (i == 1) {
                for (j in -3..3) {
                    val x = j * 5f
                    line(x, -17f, x, 17f, .8f, 0xf4bc6b)
                    for (k in -3..3) drawCircle(x, k * 5f, 1f, color(0xc5814b))
                }
            }
        }
        withTranslation(3f, 27f) {
            rotate(-43f)
            line(0f, 0f, 0f, -29f, 2f, 0x417743)
            for (i in 1..3) {
                for (side in -1..1 step 2) withTranslation(0f, -6f * i) {
                    rotate(54f * side)
                    drawOval(-3f, -14f, 3f, 0f, color(if (side > 0) 0x75b644 else 0x438749))
                }
            }
            drawOval(-3.4f, -32f, 3.4f, -21f, color(0x71ae48))
        }
    }
}
