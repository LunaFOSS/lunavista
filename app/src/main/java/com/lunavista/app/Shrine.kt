package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A sea gate on the tide line, seen from the end of a lantern-lined approach. */
internal class Shrine(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x2b0714)
    private val noise = FloatArray(256) { random.nextFloat() }
    private val red = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scarlet = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wine = Paint(Paint.ANTI_ALIAS_FLAG)
    private val roof = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slate = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG)
    private val straw = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG)
    private val flame = Paint(Paint.ANTI_ALIAS_FLAG)
    private val wood = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grain = Paint(Paint.ANTI_ALIAS_FLAG)
    private val timber = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stone = Paint(Paint.ANTI_ALIAS_FLAG)
    private val facet = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shade = Paint(Paint.ANTI_ALIAS_FLAG)
    private val moss = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grass = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ground = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glow = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xfffed65d.toInt(), 0x78ff9825, 0x00ff7613),
            floatArrayOf(0f, .37f, 1f), Shader.TileMode.CLAMP)
    }
    private var dusk = 0f

    fun light(tone: Illumination) {
        red.color = rgb(tone(0xad263d, 0xe53724, 0xe33720))
        scarlet.color = rgb(tone(0xe74437, 0xff7040, 0xff6133))
        wine.color = rgb(tone(0x561932, 0x992033, 0x9f2220))
        roof.color = rgb(tone(0x080f21, 0x301e38, 0x17283b))
        slate.color = rgb(tone(0x253253, 0x564263, 0x335665))
        gold.color = rgb(tone(0xf5aa40, 0xffc45a, 0xf3ac34))
        straw.color = rgb(tone(0xa35429, 0xbc682f, 0xad6626))
        paper.color = rgb(tone(0xcbd6ee, 0xffefd5, 0xfffae7))
        flame.color = rgb(tone(0xffe585, 0xffdf7d, 0xffedb5))
        timber.color = rgb(tone(0x161427, 0x53263c, 0x59312c))
        wood.color = rgb(tone(0x35233a, 0x965047, 0x965137))
        grain.color = rgb(tone(0x533143, 0xce7253, 0xbb7449))
        stone.color = rgb(tone(0x303b5c, 0x8c6b79, 0x85949a))
        facet.color = rgb(tone(0x566389, 0xd9a080, 0xc4c7b9))
        shade.color = tone(0x070818, 0x2d1128, 0x132632) or 0x84000000.toInt()
        moss.color = rgb(tone(0x121e35, 0x484337, 0x254e42))
        grass.color = rgb(tone(0x35435a, 0xad783f, 0x91a449))
        ground.shader = linear(788f, 1008f, tone(0x29314a, 0xaa6239, 0xa4994d), moss.color)
        dusk = (1f - tone.day * 1.52f).coerceAtLeast(0f)
    }

    // Paint references are shared between the fixed paths and changed only by light().
    private class Print {
        private class Part(val color: Paint, val path: Path)
        private val parts = ArrayList<Part>()
        fun mark(color: Paint, draw: Path.() -> Unit) {
            parts.add(Part(color, Path().apply(draw)))
        }
        fun cut(color: Paint, vararg points: Int) = mark(color) {
            moveTo(points[0].toFloat(), points[1].toFloat())
            for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i + 1].toFloat())
            close()
        }
        fun draw(c: Canvas) {
            for (i in parts.indices) {
                val p = parts[i]
                c.drawPath(p.path, p.color)
            }
        }
    }

    private fun Path.box(x0: Float, y0: Float, x1: Float, y1: Float) =
        addRect(x0, y0, x1, y1, Path.Direction.CW)

    // One half of the gate. Shorter bracing posts stand either side of each main pillar.
    private val pillar = Print().apply {
        mark(wine) {
            box(67f, 432f, 82f, 512f)
            box(127f, 432f, 142f, 512f)
            box(59f, 438f, 150f, 451f)
            box(62f, 471f, 146f, 479f)
        }
        mark(red) {
            box(60f, 439f, 149f, 448f)
            box(62f, 471f, 146f, 476f)
            for (x in 67..127 step 60) box(x.toFloat(), 432f, x + 10f, 501f)
        }
        mark(roof) {
            for (x in 67..127 step 60) {
                box(x - 1.5f, 429f, x + 16.5f, 434f)
                box(x - .7f, 497f, x + 15.7f, 512f)
            }
        }
        cut(wine, 76,270, 104,270, 123,512, 86,512)
        cut(red, 76,270, 97,270, 114,512, 86,512)
        cut(scarlet, 79,270, 85,270, 95,490, 88,490)
        cut(wine, 76,275, 106,274, 107,302, 77,308)
        cut(roof, 84,486, 122,486, 124,512, 85,512)
        cut(slate, 88,487, 96,487, 97,512, 89,512)
        mark(gold) {
            box(84f, 484f, 122f, 487f)
            box(66f, 433f, 83f, 435f)
            box(126f, 433f, 143f, 435f)
            box(70f, 288f, 111f, 291f)
        }
        cut(wine, 66,278, 115,276, 111,288, 70,288)
        cut(scarlet, 66,278, 111,276, 109,282, 69,284)
        cut(wine, 79,346, 110,346, 111,360, 80,369)
    }

    private val lintel = Print().apply {
        // Upswept black cap with a fine gilt lip above the two lacquered cross beams.
        mark(wine) {
            moveTo(-173f, 254f)
            quadTo(0f, 284f, 173f, 254f)
            lineTo(160f, 271f)
            quadTo(0f, 294f, -160f, 271f)
            close()
            box(-145f, 327f, 145f, 350f)
            box(-16f, 277f, 16f, 330f)
        }
        mark(red) {
            moveTo(-177f, 248f)
            quadTo(0f, 282f, 177f, 248f)
            lineTo(169f, 266f)
            quadTo(0f, 288f, -169f, 266f)
            close()
            box(-145f, 327f, 145f, 345f)
            box(-13f, 277f, 13f, 330f)
        }
        mark(scarlet) {
            box(-145f, 326f, 145f, 330f)
            moveTo(-175f, 252f)
            quadTo(0f, 285f, 175f, 252f)
            quadTo(0f, 293f, -175f, 252f)
        }
        mark(roof) {
            moveTo(-186f, 224f)
            cubicTo(-114f, 252f, 114f, 252f, 186f, 224f)
            lineTo(177f, 252f)
            quadTo(0f, 281f, -177f, 252f)
            close()
            box(-147f, 326f, -135f, 350f)
            box(135f, 326f, 147f, 350f)
            box(-20f, 274f, 20f, 334f)
        }
        mark(slate) {
            moveTo(-186f, 224f)
            cubicTo(-114f, 252f, 114f, 252f, 186f, 224f)
            lineTo(183f, 233f)
            quadTo(0f, 270f, -183f, 233f)
            close()
        }
        mark(gold) {
            moveTo(-178f, 249f)
            quadTo(0f, 279f, 178f, 249f)
            lineTo(177f, 252f)
            quadTo(0f, 282f, -177f, 252f)
            close()
            for (side in -1..1 step 2) {
                val x = side * 93f
                addCircle(x, 337f, 3.4f, Path.Direction.CW)
                addCircle(141f * side, 337f, 2.1f, Path.Direction.CW)
                addCircle(173f * side, 238f, 3.2f, Path.Direction.CW)
            }
            box(-17f, 277f, 17f, 331f)
        }
        mark(roof) { box(-14.5f, 280f, 14.5f, 328f) }
        mark(gold) {
            for (i in 0..4) {
                val a = i * 1.256637f
                addCircle(6f * sin(a), 304f - 6f * cos(a), 4.1f, Path.Direction.CW)
            }
            addCircle(0f, 287f, 1.7f, Path.Direction.CW)
            addCircle(0f, 321f, 1.7f, Path.Direction.CW)
        }
        mark(roof) { addCircle(0f, 304f, 2.6f, Path.Direction.CW) }
        // A sagging braided rope stays attached at both ends while the papers catch the breeze.
        mark(straw) {
            moveTo(-85f, 354f)
            quadTo(0f, 393f, 85f, 354f)
            lineTo(85f, 361f)
            quadTo(0f, 402f, -85f, 361f)
            close()
        }
        mark(gold) {
            for (i in -10..10) {
                val x = i * 8f
                val y = 373f - .00272f * x * x
                moveTo(x - 3f, y)
                lineTo(x + 1f, y)
                lineTo(x + 4f, y + 7f)
                lineTo(x, y + 7f)
                close()
            }
        }
    }

    private val paperStrip = Print().apply {
        cut(paper, -4,0, 3,0, 3,6, 8,6, 8,14, 3,14, 3,24, -4,24, -4,12, 1,12, 1,8, -4,8)
        cut(facet, 1,8, 8,6, 8,8)
        cut(facet, -4,12, 3,12, 3,15)
    }

    // Share each pillar between its mirror on the far side of the gate
    // and both reflections. A single rectangular image of the whole gate
    // would spend most of its pixels storing the empty space between posts.
    private val post = Sprite(57f, 268f, 152f, 514f)
    private val roofBeam = Sprite(-188f, 222f, 188f, 384f)
    private val streamer = Sprite(-6f, -2f, 10f, 26f)
    private val island = Sprite(-182f, 457f, 178f, 514f)
    private val temple = Sprite(-71f, -67f, 71f, 2f)
    private val lampBody = Sprite(-47f, -155f, 58f, 10f)
    private val walkway = Sprite(-128f, 688f, 128f, 1012f)
    private val stones = Sprite(-28f, -29f, 39f, 4f)
    private val flowers = Sprite(-36f, -48f, 36f, 3f)

    private fun Print.draw(c: Canvas, sprite: Sprite, density: Float) {
        cache.draw(c, sprite, density, gpuOnly = true) { draw(it) }
    }

    private fun gate(c: Canvas, t: Float, wind: Float) {
        val density = cache.scale.coerceIn(1f, 2.9f)
        pillar.draw(c, post, density)
        c.withTranslation(0f, 0f) {
            scale(-1f, 1f)
            pillar.draw(this, post, density)
        }
        lintel.draw(c, roofBeam, density)
        for (i in -2..2) {
            val x = 30f * i
            val y = 380f - .0028f * x * x
            c.withTranslation(x, y) {
                rotate(-wind * (23f + 13f * sin(t * 2.1f + i * .8f)))
                paperStrip.draw(this, streamer, (cache.scale * 1.3f).coerceIn(1f, 4f))
            }
        }
    }

    private val islet = Print().apply {
        cut(slate, -180,512, -159,505, -151,499, -112,487, -95,475, -51,469, 63,469,
            95,480, 135,489, 144,499, 163,501, 176,512)
        cut(stone, -180,512, -159,505, -151,499, -112,487, -141,505, -154,508)
        cut(stone, -92,511, -64,481, -28,472, -48,485, -57,503)
        cut(stone, 52,512, 78,487, 115,492, 87,495, 80,508)
        cut(moss, -153,499, -119,482, -85,469, -23,459, 57,461, 107,477, 147,496,
            103,488, 80,489, 51,482, -15,480, -54,478, -98,493)
        cut(grass, -109,483, -60,466, 24,461, 98,477, 35,473, -24,472)
    }
    private val pavilion = Print().apply {
        mark(roof) {
            box(-53f, -6f, 53f, 0f)
            box(-43f, -39f, 43f, -5f)
        }
        mark(flame) {
            for (i in -2..2) box(16f * i - 5f, -33f, 16f * i + 5f, -13f)
        }
        mark(red) {
            for (i in -3..3) box(15f * i - 2f, -37f, 15f * i + 2f, -4f)
            box(-56f, -12f, 56f, -9f)
            box(-52f, -40f, 52f, -34f)
        }
        mark(roof) {
            moveTo(-69f, -42f)
            quadTo(-48f, -40f, -25f, -64f)
            lineTo(25f, -64f)
            quadTo(48f, -40f, 69f, -42f)
            quadTo(0f, -28f, -69f, -42f)
        }
        cut(slate, -65,-42, -26,-63, -20,-63, -38,-43)
        mark(gold) {
            box(-28f, -65f, 28f, -62f)
            box(-50f, -7f, 50f, -5f)
        }
    }

    fun background(c: Canvas, origin: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val end = origin + width
        c.withTranslation(-origin, 0f) {
            for (i in 0..5) {
                val side = if (i % 2 == 0) -1 else 1
                val x = 1230f + side * (359f + i / 2 * 540f + 57f * noise[i])
                val size = .85f + .34f * noise[i + 8]
                if (x + size * 195f < origin || x - size * 195f > end) continue
                withTranslation(x, 512f * (1f - size)) {
                    scale(size, size)
                    islet.draw(this, island, cache.scale.coerceIn(1f, 2.5f))
                    if (s.art.trees != TreeStyle.NONE) for (j in -2..2) {
                        val dx = j * 51f + side * 7f
                        val h = 35f + 56f * noise[i * 5 + j + 20]
                        trees.draw(this, s.art.trees, dx, 475f + j * j * 3f, h, t, s.wind, i + j + 2, true)
                    }
                    if (s.art.landmarks && i % 3 != 1) {
                        withTranslation(-side * 12f, 478f) {
                            pavilion.draw(this, temple, (cache.scale * 1.2f).coerceIn(1f, 3.5f))
                        }
                    }
                }
            }
            if (s.art.landmarks && origin < 1416f && end > 1044f) {
                withTranslation(1230f, 0f) { gate(this, t, s.wind) }
            }
        }
    }

    private val lantern = Print().apply {
        cut(slate, -34,0, -34,-8, -24,-14, 24,-14, 34,-8, 34,0)
        cut(stone, -34,-8, -24,-16, 24,-16, 34,-8)
        cut(stone, -22,-16, -22,-21, -12,-26, -10,-59, -24,-66, 24,-66, 10,-59, 12,-26, 22,-21, 22,-16)
        cut(facet, -22,-20, -12,-26, -10,-59, -19,-63, -3,-60, -4,-24)
        cut(slate, 6,-25, 5,-59, 10,-59, 12,-26, 22,-21)
        cut(slate, -31,-73, 31,-73, 26,-63, -26,-63)
        cut(facet, -32,-73, -21,-77, 21,-77, 32,-73)
        mark(stone) { box(-21f, -109f, 21f, -76f) }
        mark(roof) { box(-17f, -107f, 17f, -79f) }
        mark(flame) { box(-14f, -104f, 14f, -82f) }
        mark(slate) {
            box(-6f, -105f, -4f, -80f)
            box(4f, -105f, 6f, -80f)
            box(-16f, -95f, 16f, -93f)
            moveTo(-44f, -108f)
            quadTo(-23f, -112f, -8f, -132f)
            lineTo(8f, -132f)
            quadTo(23f, -112f, 44f, -108f)
            quadTo(0f, -101f, -44f, -108f)
        }
        mark(stone) {
            moveTo(-44f, -108f)
            quadTo(-23f, -112f, -8f, -132f)
            lineTo(-1f, -132f)
            quadTo(-5f, -115f, -13f, -106f)
            close()
            addCircle(0f, -140f, 7f, Path.Direction.CW)
        }
        cut(stone, -6,-141, 0,-153, 6,-141)
        cut(facet, -8,-132, -32,-111, -14,-122)
        mark(facet) { box(-10f, -134f, 10f, -131f) }
    }

    private fun lamp(c: Canvas, x: Float, y: Float, size: Float, t: Float) {
        c.withTranslation(x, y) {
            scale(size, size)
            cache.draw(this, lampBody, (cache.scale * 1.1f).coerceIn(1f, 3.5f), gpuOnly = true) {
                it.drawOval(-45f, -5f, 56f, 8f, shade)
                lantern.draw(it)
            }
            if (dusk > 0f) {
                glow.alpha = (dusk * (197f + 11f * sin(t * 2.3f + x))).toInt()
                translate(0f, -93f)
                scale(67f, 67f)
                drawCircle(0f, 0f, 1f, glow)
            }
        }
    }

    // Both rails and the plank ends converge at a single point on the horizon.
    private fun halfWidth(y: Float) = (y - 512f) * .245f
    private val pier = Print().apply {
        cut(shade, -53,730, 53,730, 99,844, -99,844)
        cut(timber, -52,721, 52,721, 124,1010, -124,1010)
        for (i in 0 until 17) {
            val y = 721f + 8f * i + .53f * i * i
            val b = y + 7f + i * .99f
            val w = halfWidth(y)
            val v = halfWidth(b)
            mark(if (i % 4 == 2) grain else wood) {
                moveTo(-w, y)
                lineTo(w, y)
                lineTo(v, b)
                lineTo(-v, b)
                close()
            }
            mark(if (i % 4 == 2) wood else grain) {
                box(-w, y, w, y + i * .07f + .65f)
                val x = (noise[76 + i] - .7f) * w
                val m = (y + b) * .5f
                moveTo(x, m)
                quadTo(x + .22f * w, m + .24f * (b - y), x + .68f * w, m)
                lineTo(x + .24f * w, m + .04f * (b - y))
                close()
            }
            mark(timber) {
                for (side in -1..1 step 2) addCircle(side * .84f * w, (y + b) * .5f, w * .015f, Path.Direction.CW)
            }
        }
        for (side in -1..1 step 2) {
            var lastX = 0f
            var lastY = 0f
            for (i in 0..3) {
                val y = 731f + i * 47f + i * i * 12f
                val w = halfWidth(y)
                val x = side * w
                val r = .083f * w
                val top = y - 7.2f * r
                if (i > 0) mark(timber) {
                    moveTo(lastX, lastY)
                    quadTo((x + lastX) * .5f, top + 2.7f * r, x, top + r)
                    lineTo(x, top + 1.48f * r)
                    quadTo((x + lastX) * .5f, top + 3.1f * r, lastX, lastY + r * .34f)
                    close()
                }
                mark(timber) { box(x - r, top, x + r, y + r) }
                mark(grain) { box(x - r, top, x - .25f * r, y + r) }
                mark(roof) { box(x - r, top - .43f * r, x + r, top + .72f * r) }
                mark(gold) {
                    box(x - r, top + .72f * r, x + r, top + .99f * r)
                    addOval(x - r, top - .76f * r, x + r, top - .18f * r, Path.Direction.CW)
                }
                lastX = x
                lastY = top + r
            }
        }
    }

    private fun shore(x: Float) = 812f + 16f * cos(.017f * (x - 1230f)) + 9f * sin(.034f * x)
    // Keep the first pair at the pier. The other pairs sit between the
    // possible tree positions, including the full 105-unit variation.
    private val lampDistances = floatArrayOf(158f, 425f, 822f, 1167f)
    private val bank = Path().apply {
        moveTo(-540f, 1010f)
        for (x in -540..3000 step 8) lineTo(x.toFloat(), shore(x.toFloat()))
        lineTo(3000f, 1010f)
        close()
    }
    private val stoneGroup = Print().apply {
        cut(slate, -26,0, -20,-15, -5,-27, 16,-24, 29,-6, 25,1)
        cut(stone, -26,0, -20,-15, -5,-27, 5,-16, -3,-6)
        cut(facet, -20,-15, -5,-27, 16,-24, 4,-19)
        cut(stone, 6,2, 14,-8, 29,-10, 37,2)
        cut(facet, 6,2, 14,-8, 23,-9, 15,1)
    }
    private val lily = Print().apply {
        mark(grass) {
            moveTo(0f, 0f)
            quadTo(-10f, -16f, -5f, -38f)
            quadTo(-6f, -20f, 3f, 0f)
            moveTo(0f, 0f)
            quadTo(3f, -18f, 11f, -23f)
            quadTo(7f, -7f, 0f, 0f)
        }
        mark(scarlet) {
            for (j in 0..4) {
                addCircle(-5f + sin(j * 1.257f) * 5f, -36f + cos(j * 1.257f) * 5f, 3.8f, Path.Direction.CW)
            }
        }
        mark(gold) { addCircle(-5f, -36f, 3f, Path.Direction.CW) }
    }

    private fun detail(c: Canvas, style: DetailStyle?, t: Float, wind: Float, index: Int) {
        c.drawOval(-30f, -4f, 40f, 6f, shade)
        when (style) {
            DetailStyle.MEADOW -> {
                c.rotate(8f * wind * sin(t * 1.4f + index))
                cache.draw(c, flowers, (cache.scale * 1.2f).coerceIn(1f, 4f), gpuOnly = true) { target ->
                    for (i in -1..1) target.withRotation(i * 28f) { lily.draw(this) }
                }
            }
            DetailStyle.SHELLS -> {
                c.rotate(42f * index)
                for (i in -3..3) c.withRotation(i * 18f) {
                    drawOval(-4f, -23f, 4f, 1f, if (i % 2 == 0) paper else facet)
                }
            }
            DetailStyle.ROCK -> stoneGroup.draw(c, stones, (cache.scale * 1.2f).coerceIn(1f, 4f))
            null -> Unit
        }
    }

    fun foreground(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val origin = left + offset
        val end = origin + width
        val art = s.art
        c.withTranslation(-origin, 0f) {
            drawPath(bank, ground)
            for (i in 0..55) {
                val x = -500f + i * 64f + noise[i] * 41f
                if (x < origin - 65f || x > end + 65f) continue
                val y = shore(x) + 8f + 21f * noise[i + 72]
                drawOval(x - 47f, y - 10f, x + 54f, y + 9f, moss)
                drawOval(x - 37f, y - 13f, x + 18f, y - 4f, grass)
            }
            if (art.landmarks && origin < 1360f && end > 1100f) {
                withTranslation(1230f, 0f) {
                    pier.draw(this, walkway, cache.scale.coerceIn(1f, 2.5f))
                }
            }
            if (art.trees != TreeStyle.NONE) {
                for (i in 0..9) {
                    val side = if (i % 2 == 0) -1 else 1
                    val x = 1230f + side * (252f + i / 2 * 345f + (if (i < 2) 0f else noise[i] * 105f))
                    val h = if (i < 2) 368f - 52f * i else 211f + noise[i + 40] * 180f
                    if (x + h < origin || x - h > end) continue
                    val y = shore(x) + 65f
                    drawOval(x - 53f, y - 5f, x + 79f, y + 10f, shade)
                    trees.draw(this, art.trees, x, y, h, t, s.wind, i)
                }
            }
            if (art.landmarks) {
                for (i in 0 until lampDistances.size * 2) {
                    val side = if (i % 2 == 0) -1 else 1
                    val x = 1230f + side * lampDistances[i / 2]
                    if (x < origin - 74f || x > end + 74f) continue
                    lamp(this, x, if (i < 2) 910f else shore(x) + 58f, if (i < 2) 1.06f else .79f, t)
                }
            }
            if (art.details.isNotEmpty()) {
                for (i in 0..51) {
                    val side = if (i % 2 == 0) -1 else 1
                    val x = 1230f + side * (30f + i / 2 * 66f + noise[i + 35] * 33f)
                    if (x < origin - 40f || x > end + 40f || art.landmarks && abs(x - 1230f) < 152f) continue
                    val y = 948f + 45f * noise[i + 150]
                    val size = .54f + .55f * noise[i + 91]
                    withTranslation(x, y) {
                        scale(size * side, size)
                        detail(this, art.detailAt(i), t, s.wind, i)
                    }
                }
            }
        }
    }
}
