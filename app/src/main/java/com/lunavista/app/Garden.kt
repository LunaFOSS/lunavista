package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A five-storey pagoda and moon bridge on the far side of the koi pond. */
internal class Garden(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 743)
    private val noise = FloatArray(256) { random.nextFloat() }
    private val wood = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lacquer = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vermilion = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tile = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ridge = Paint(Paint.ANTI_ALIAS_FLAG)
    private val paper = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stone = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG)
    private val leaf = Paint(Paint.ANTI_ALIAS_FLAG)
    private val moss = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bank = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xfaffbd47.toInt(), 0x50ff9c38, 0x00ff7e23),
            floatArrayOf(0f, .42f, 1f), Shader.TileMode.CLAMP)
    }
    private var petal = 0
    private var cream = 0
    private var orange = 0
    private var water = 0
    private var dusk = 0f

    fun light(tone: Illumination) {
        wood.color = rgb(tone(0x120f23, 0x432435, 0x632e2c))
        lacquer.color = rgb(tone(0x581b33, 0x9e2742, 0xc33328))
        vermilion.color = rgb(tone(0xa13847, 0xf95a42, 0xf46139))
        gold.color = rgb(tone(0xe9a04a, 0xffbb64, 0xffc66a))
        tile.color = rgb(tone(0x090f22, 0x2c203a, 0x1c394a))
        ridge.color = rgb(tone(0x293559, 0x55415b, 0x466777))
        paper.color = rgb(tone(0xffba60, 0xffd488, 0xffecd0))
        edge.color = rgb(tone(0x424c7a, 0xaa7990, 0xc2c5b2))
        stone.color = rgb(tone(0x242d50, 0x664a68, 0x6d807d))
        leaf.color = rgb(tone(0x102339, 0x3c3d42, 0x245f48))
        moss.color = rgb(tone(0x253b53, 0x836044, 0x82ac56))
        petal = tone(0xb9789a, 0xff9ba5, 0xf988ae)
        cream = tone(0x92a4cc, 0xffdbbd, 0xfff6d7)
        orange = tone(0xd96043, 0xf45c31, 0xf34f25)
        water = tone(0x344276, 0xa681a0, 0x71b6b2)
        dusk = (1f - tone.day * 1.72f).coerceAtLeast(0f)
        bank.shader = linear(800f, 1010f, moss.color, leaf.color)
    }

    // Geometry stays fixed as the shared paints change with the sun.
    private class Illustration {
        private class Layer(val paint: Paint, val path: Path)
        private val layers = ArrayList<Layer>()
        fun layer(paint: Paint, build: Path.() -> Unit) {
            layers.add(Layer(paint, Path().apply(build)))
        }
        fun draw(c: Canvas) {
            for (i in layers.indices) {
                val part = layers[i]
                c.drawPath(part.path, part.paint)
            }
        }
    }
    private fun Path.box(l: Float, top: Float, r: Float, bottom: Float) =
        addRect(l, top, r, bottom, Path.Direction.CW)

    // The architecture is shared by the far shore and its reflection. Window
    // light and lantern halos are drawn over each image at the current time.
    private val pagodaSprite = Sprite(-92f, 168f, 92f, 494f)
    private val bridgeSprite = Sprite(-128f, 409f, 128f, 516f)
    private val lanternSprite = Sprite(-31f, -105f, 31f, 4f)

    private val pagoda = Illustration().apply {
        layer(stone) {
            box(-67f, 471f, 67f, 484f)
            box(-72f, 482f, 72f, 489f)
        }
        layer(edge) {
            box(-70f, 470f, 70f, 474f)
            for (i in 0..3) box(-14f - i, 476f + 4 * i, 14f + i, 478f + 4 * i)
        }
        for (level in 0..4) {
            val y = 426f - level * 45f
            val w = 87f - level * 8f
            val wall = w * .63f
            val bottom = if (level == 0) 471f else y + 29f
            layer(lacquer) { box(-wall, y, wall, bottom) }
            layer(paper) {
                for (i in -2..2) {
                    val x = i * wall * .36f
                    box(x - wall * .129f, y + 7f, x + wall * .129f, bottom - 3f)
                }
            }
            layer(wood) {
                for (i in -2..2) {
                    val x = i * wall * .36f
                    box(x - .58f, y + 7f, x + .58f, bottom)
                }
                box(-wall, y + 12f, wall, y + 13.1f)
                box(-wall, y + 5f, wall, y + 8f)
                if (level == 0) box(-9f, y + 17f, 9f, bottom)
            }
            layer(vermilion) {
                for (i in -3..2) {
                    val x = (i + .5f) * wall * .36f
                    box(x - 1.1f, y + 7f, x + 1.1f, bottom)
                }
                for (i in -4..4) {
                    val x = i * w * .19f
                    box(x - 1.6f, y, x + 1.6f, y + 5f)
                }
                if (level > 0) {
                    box(-wall - 6f, y + 20f, wall + 6f, y + 22f)
                    for (i in -5..5) box(i * wall / 5 - 1f, y + 19f, i * wall / 5 + 1f, bottom)
                }
            }
            layer(wood) {
                moveTo(-w, y - 9f)
                quadTo(0f, y, w, y - 9f)
                lineTo(.72f * w, y + 5f)
                lineTo(-.72f * w, y + 5f)
                close()
            }
            val cap = if (level == 4) 0f else .39f * w
            val peak = y - if (level == 4) 29f else 19f
            layer(tile) {
                moveTo(-w, y - 12f)
                quadTo(-.71f * w, y - 6f, -cap, peak)
                lineTo(cap, peak)
                quadTo(.71f * w, y - 6f, w, y - 12f)
                quadTo(0f, y + 12f, -w, y - 12f)
            }
            layer(ridge) {
                moveTo(-w, y - 12f)
                quadTo(-.71f * w, y - 6f, -cap, peak)
                quadTo(-.39f * w, y - 4f, -.63f * w, y - 6f)
                close()
                for (i in -5..5) {
                    val x = w * i / 6f
                    moveTo(x, y - 2f - 10f * i * i / 36f)
                    lineTo(x * .61f, y - 14f)
                    lineTo(x + 1.45f, y - 2f - 10f * i * i / 36f)
                }
            }
            layer(gold) {
                moveTo(-w, y - 12f)
                quadTo(0f, y + 9f, w, y - 12f)
                quadTo(0f, y + 12f, -w, y - 12f)
                addCircle(w, y - 12f, 1.7f, Path.Direction.CW)
                addCircle(-w, y - 12f, 1.7f, Path.Direction.CW)
            }
        }
        layer(tile) {
            box(-1.4f, 174f, 1.4f, 220f)
            for (i in 0..8) box(-3f - .42f * i, 184f + 3.5f * i, 3f + .42f * i, 186f + 3.5f * i)
        }
        layer(gold) {
            addCircle(0f, 174f, 2.7f, Path.Direction.CW)
            box(-6f, 212f, 6f, 214f)
        }
    }

    private val bridge = Illustration().apply {
        layer(wood) {
            moveTo(-123f, 485f)
            quadTo(0f, 403f, 123f, 485f)
            lineTo(116f, 512f)
            cubicTo(87f, 440f, -87f, 440f, -116f, 512f)
            close()
        }
        layer(lacquer) {
            moveTo(-123f, 485f)
            quadTo(0f, 403f, 123f, 485f)
            lineTo(122f, 500f)
            quadTo(0f, 412f, -122f, 500f)
            close()
            for (i in -6..6) {
                val x = i * 20f
                val y = 444f + 41f * x * x / (123f * 123f)
                box(x - 2.1f, y - 28f, x + 2.1f, y + 4f)
            }
        }
        layer(vermilion) {
            for (i in 0..2) {
                val y = 460f + i * 12f
                moveTo(-124f, y)
                quadTo(0f, y - 82f, 124f, y)
                lineTo(124f, y + 3.4f)
                quadTo(0f, y - 78.6f, -124f, y + 3.4f)
                close()
            }
        }
        layer(gold) {
            for (i in -6..6 step 2) {
                val x = i * 20f
                addCircle(x, 416f + 41f * x * x / (123f * 123f), 2.73f, Path.Direction.CW)
            }
        }
    }
    private val inlet = Path().apply {
        moveTo(-118f, 512f)
        cubicTo(-118f, 450f, 118f, 450f, 118f, 512f)
        close()
    }

    private val lantern = Illustration().apply {
        layer(stone) {
            box(-21f, -6f, 21f, 0f)
            box(-15f, -12f, 15f, -6f)
            box(-7f, -49f, 7f, -12f)
            box(-16f, -74f, 16f, -49f)
        }
        layer(edge) {
            box(-18f, -13f, 18f, -10f)
            box(-7f, -44f, -3f, -13f)
            box(-20f, -50f, 20f, -45f)
            addCircle(0f, -96f, 5f, Path.Direction.CW)
        }
        layer(paper) { box(-12f, -71f, 12f, -53f) }
        layer(tile) {
            box(-.93f, -71f, .93f, -53f)
            box(-12f, -63f, 12f, -61f)
            moveTo(-27f, -72f)
            quadTo(-7f, -80f, 0f, -97f)
            quadTo(7f, -80f, 27f, -72f)
            close()
        }
        layer(ridge) {
            moveTo(-27f, -72f)
            quadTo(-7f, -80f, 0f, -97f)
            lineTo(-7f, -72f)
            close()
        }
    }

    private fun glow(c: Canvas, x: Float, y: Float, radius: Float, t: Float) {
        if (dusk <= 0f) return
        halo.alpha = (dusk * (160f + 12f * sin(t * 2f + x))).toInt()
        c.withTranslation(x, y) {
            c.scale(radius, radius)
            c.drawCircle(0f, 0f, 1f, halo)
        }
    }

    private fun stoneLamp(c: Canvas, x: Float, y: Float, scale: Float, t: Float) {
        c.withTranslation(x, y) {
            c.scale(scale, scale)
            cache.draw(c, lanternSprite, (cache.scale * 1.4f).coerceIn(.75f, 4.25f)) { target ->
                lantern.draw(target)
            }
            glow(c, 0f, -62f, 51f, t)
        }
    }

    private fun paint(color: Int, a: Int = 255): Paint {
        ink.color = (color and 0xffffff) or (a shl 24)
        return ink
    }

    private var viewWidth = 0f
    private lateinit var hedge: Sprite
    private var hedgeDensity = 0f

    private fun bushes(c: Canvas, origin: Float, end: Float) {
        for (i in 0..86) {
            val x = i * 41f - 510f
            if (x < origin - 52f || x > end) continue
            c.drawOval(x, 492f - 9f * noise[i], x + 52f, 508f, leaf)
            c.drawOval(x + 4f, 496f - 11f * noise[85 + i], x + 39f, 506f, moss)
        }
    }

    // The narrow strip below the pagoda is identical in the reflection.
    // Include the full travel of the far shore on this screen.
    private fun hedge(c: Canvas, origin: Float, width: Float) {
        if (!cache.accelerated) return bushes(c, origin, origin + width)
        if (viewWidth != width) {
            val half = width * .5f + maxOf(WORLD - width, 320f) * .5f * .245f + 4f
            hedge = Sprite(WORLD * .5f - half, 480f, WORLD * .5f + half, 511f)
            hedgeDensity = minOf(3f, 2040f / (2f * half))
            viewWidth = width
        }
        val entry = hedge.bounds
        cache.draw(c, hedge, minOf(hedgeDensity, cache.scale)) { target ->
            if (target === c) bushes(c, origin, origin + width)
            else bushes(target, entry.left, entry.right)
        }
    }

    fun background(c: Canvas, origin: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val end = origin + width
        val density = (cache.scale * 1.1f).coerceIn(.75f, 2.95f)
        val art = s.art
        c.withTranslation(-origin, 0f) {
            c.drawRect(origin, 478f, end, 512f, leaf)
            for (i in 0..50) {
                val x = i * 70f - 510f + noise[i] * 29f
                if (x < origin - 138f || x > end + 138f) continue
                val size = if (abs(x - 1344f) < 132f) .49f else 1f
                trees.draw(c, art.trees, x, 486f, (76f + 106f * noise[i + 54]) * size, t, s.wind, i, true)
                if (x < origin - 65f || x > end + 61f) continue
                c.drawOval(x - 61f, 469f - 27f * noise[97 + i], x + 61f, 505f, leaf)
                c.drawOval(x - 61f, 477f - 15f * noise[55 + i], x + 65f, 512f, moss)
            }
            if (art.landmarks && end > 1057f && origin < 1235f) {
                c.withTranslation(1146f, 0f) {
                    cache.draw(c, pagodaSprite, density) { target -> pagoda.draw(target) }
                    for (i in 0..4) glow(c, 0f, 444f - 45f * i, 45f, t)
                }
            }
            c.drawRect(origin, 497f, end, 512f, stone)
            hedge(c, origin, width)
            if (art.landmarks) {
                for (i in -3..3) {
                    val x = 1034f + 524f * i
                    if (x > origin - 24f && x < end + 24f) stoneLamp(c, x, 502f, .52f, t)
                }
                if (origin < 1470f && end > 1218f) c.withTranslation(1344f, 0f) {
                    cache.draw(c, bridgeSprite, density) { target ->
                        target.drawPath(inlet, paint(water))
                        bridge.draw(target)
                    }
                    for (side in -1..1 step 2) {
                        c.drawOval(side * 100f - 4f, 456f, side * 100f + 4f, 467f, paper)
                        glow(c, side * 100f, 461f, 16f, t)
                    }
                }
            }
        }
    }

    private val carp = Path().apply {
        moveTo(21f, 0f)
        cubicTo(20f, -10f, 2f, -11f, -21f, -1.6f)
        lineTo(-21f, 1.6f)
        cubicTo(2f, 11f, 20f, 10f, 21f, 0f)
    }
    private val tail = Path().apply {
        moveTo(-19f, -1.5f)
        quadTo(-24f, -6f, -34f, -7f)
        lineTo(-29f, 0f)
        lineTo(-34f, 7f)
        quadTo(-24f, 6f, -19f, 1.5f)
        close()
    }

    private val carpSprites = Array(3) { Sprite(-24f, -12f, 24f, 12f) }

    private fun koi(c: Canvas, x: Float, y: Float, cosine: Float, sine: Float, t: Float, i: Int) {
        val scale = .79f + .12f * i
        val angle = atan2(36f * cosine, -102f * sine) * 180f / PI.toFloat()
        val flick = sin(t * 3.35f + i)
        val body = if (i == 1) orange else cream
        c.withTranslation(x, y) {
            c.scale(scale, scale * .65f)
            c.rotate(angle)
            c.drawOval(-26f, -2f, 19f, 12f, paint(tile.color, 63))
            c.withRotation(23f * flick, -19f, 0f) { c.drawPath(tail, paint(body, 159)) }
            for (side in -1..1 step 2) {
                c.withRotation(side * (33f + 7f * flick)) {
                    c.drawOval(-5f, side * 9f - 2.5f, 9f, side * 9f + 2.5f, paint(body, 170))
                }
            }
            cache.draw(c, carpSprites[i], (cache.scale * 1.3f).coerceIn(.9f, 4f), gpuOnly = true) { target ->
                target.drawPath(carp, paint(body, 215))
                target.drawOval(7f, -5.6f, 16f, 4f, paint(if (i == 1) cream else orange, 228))
                target.drawOval(-8f, -2.8f, 4f, 5.1f, paint(if (i == 2) tile.color else orange, 211))
                target.drawCircle(16f, -3.6f, .87f, tile)
                target.drawCircle(16f, 3.6f, .87f, tile)
            }
        }
    }

    private val lotus = Path().apply {
        moveTo(0f, 0f)
        quadTo(-9f, -8f, 0f, -18f)
        quadTo(9f, -8f, 0f, 0f)
    }
    private val blade = Path().apply {
        moveTo(-3f, 1f)
        quadTo(-6f, -36f, 4f, -63f)
        quadTo(0f, -27f, 3f, 1f)
    }
    private val bloomSprite = Sprite(-21f, -22f, 21f, 5f)
    private val padsSprite = Sprite(-46f, -22f, 70f, 22f)
    private val bladesSprite = Sprite(-47f, -67f, 47f, 8f)
    private val shellSprite = Sprite(-23f, -23f, 23f, 6f)

    private fun bloom(c: Canvas, x: Float, y: Float, size: Float) {
        c.withTranslation(x, y) {
            c.scale(size, size)
            cache.draw(c, bloomSprite, (cache.scale * 1.45f).coerceIn(.75f, 4.25f)) { target ->
                for (i in -2..2) target.withRotation(i * 31f) {
                    target.drawPath(lotus, paint(if (i % 2 == 0) petal else cream))
                }
                target.drawOval(-5f, -6f, 5f, -1f, gold)
            }
        }
    }

    private fun pads(c: Canvas) {
        for (i in 0..3) {
            val a = (i - 1) * 24f
            val b = sin(i * 1.83f) * 12f
            c.drawArc(a - 18f, b - 6f, a + 18f, b + 6f, 38f + i * 44f, 326f, true,
                if (i % 2 == 0) moss else leaf)
        }
    }

    private fun blades(c: Canvas) {
        for (j in -2..2) c.withRotation(j * 19f) {
            c.drawPath(blade, if (j % 2 == 0) leaf else moss)
        }
    }

    private fun shell(c: Canvas) {
        for (j in -3..3) c.withRotation(j * 19f) {
            c.drawOval(-3.8f, -19f, 3.8f, 0f, paint(if (j % 2 == 0) cream else petal))
        }
        c.drawOval(-4f, -4f, 4f, 1f, paint(cream))
    }

    private fun shore(x: Float) = 835f + 15f * cos((x - 1200f) * .014f) + 11f * sin(x * .025f)
    private val ground = Path().apply {
        moveTo(-530f, 1030f)
        for (x in -530..3020 step 10) lineTo(x.toFloat(), shore(x.toFloat()))
        lineTo(3020f, 1030f)
        close()
    }
    private val rock = Path().apply {
        moveTo(-35f, 0f)
        lineTo(-22f, -25f)
        lineTo(6f, -29f)
        lineTo(28f, -17f)
        lineTo(33f, 1f)
        lineTo(5f, 5f)
        close()
    }

    private class BankTree(val variant: Int, val x: Float, val y: Float, val height: Float,
                           val lampX: Float, val lampY: Float)
    private val bankTrees = Array(8) { index ->
        val i = index - 3
        val x = 982f + 506f * i
        val lampX = x - 132f
        BankTree(i + 4, x, shore(x) + 64f, 287f + 93f * noise[10 + i], lampX, shore(lampX) + 51f)
    }

    // The whole bank shares one translation. Leave room for the tallest
    // bloom and the blades' full wind arc even when mixing in shells or rocks.
    private class Detail(val index: Int, val x: Float, val y: Float, val size: Float)
    private val details = Array(53) { i ->
        val x = -508f + i * 66f + noise[i] * 46f
        val scale = .54f + noise[i + 54] * .68f
        val reach = 50f * scale
        var base = 0f
        for (tree in bankTrees) {
            if (abs(x - tree.x) < reach + .16f * tree.height) base = maxOf(base, tree.y)
            if (abs(x - tree.lampX) < reach + 28f) base = maxOf(base, tree.lampY)
        }
        val clearance = base + 4f
        val size = minOf(scale, (998f - clearance) / 68f)
        Detail(i, x, maxOf(921f + 79f * noise[i + 128], clearance + 68f * size), size)
    }.apply { sortBy { it.y } }

    fun foreground(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val pond = left + offset * .54f
        val padDensity = (cache.scale * 1.1f).coerceIn(.75f, 3.5f)
        c.withTranslation(-pond, 0f) {
            for (group in -3..3) {
                val center = 1230f + 547f * group
                if (center < pond - 273f || center > pond + width + 273f) continue
                for (i in 0..2) {
                    val u = t * (.19f + i * .025f) + group + 2f * i
                    val cosine = cos(u)
                    val x = center + 102f * cosine
                    if (x < pond - 42f || x > pond + width + 42f) continue
                    val sine = sin(u)
                    koi(c, x, 677f + i * 33f + 36f * sine, cosine, sine, t, i)
                }
                for (j in 0..1) {
                    val x = center + if (j == 0) -161f else 147f
                    if (x < pond - 70f || x > pond + width + 46f) continue
                    val y = (if (j == 0) 699f else 775f) + 1.6f * sin(t + group + j)
                    c.withTranslation(x, y) {
                        cache.draw(c, padsSprite, padDensity) { target -> pads(target) }
                        bloom(c, 0f, 3f, .86f)
                    }
                }
            }
        }
        val origin = left + offset
        c.withTranslation(-origin, 0f) {
            c.drawPath(ground, bank)
            for (tree in bankTrees) {
                val x = tree.x
                if (x < origin - 260f || x > origin + width + 275f) continue
                if (s.art.landmarks && x > origin + 60f && x < origin + width + 204f) {
                    stoneLamp(c, tree.lampX, tree.lampY, 1.33f, t)
                }
                trees.draw(c, s.art.trees, x, tree.y, tree.height, t, s.wind, tree.variant)
            }
            if (s.art.details.isEmpty()) return@withTranslation
            val detailDensity = (cache.scale * 1.3f).coerceIn(.75f, 4f)
            for (detail in details) {
                if (detail.x < origin - 62f || detail.x > origin + width + 62f) continue
                val i = detail.index
                c.withTranslation(detail.x, detail.y) {
                    c.scale(detail.size, detail.size)
                    val style = s.art.detailAt(i)
                    if (style == DetailStyle.MEADOW) {
                        c.withRotation(8f * s.wind * sin(t + i)) {
                            cache.draw(c, bladesSprite, detailDensity) { target -> blades(target) }
                        }
                        bloom(c, 1f, -46f, 1.15f)
                    } else if (style == DetailStyle.SHELLS) {
                        c.rotate(i * 47f)
                        cache.draw(c, shellSprite, detailDensity) { target -> shell(target) }
                    } else {
                        c.drawPath(rock, stone)
                        c.drawOval(-21f, -25f, 11f, -18f, edge)
                    }
                }
            }
        }
    }
}
