package com.lunavista.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Region
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The stream, cottage and snow around its doorstep share a plane so they stay aligned on a swipe. */
internal class Arctic(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x6dc2a8)
    private fun noise(size: Float) = (random.nextFloat() * 2f - 1f) * size
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ice = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vapor = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lantern = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, 0xdfff9728.toInt(), 0x00ffb640, Shader.TileMode.CLAMP)
    }
    private var snow = 0
    private var blue = 0
    private var shade = 0
    private var rock = 0
    private var cedar = 0
    private var eave = 0
    private var wall = 0
    private var flame = 0
    private var berry = 0
    private val villageX = 1192f + noise(12f)

    private fun paint(color: Int, alpha: Int = 255): Paint {
        ink.color = color or (alpha shl 24)
        return ink
    }

    private class Plant(val x: Float, val y: Float, val h: Float, val variant: Int)
    private val groves = Array(4) { ArrayList<Plant>() }
    private val details = ArrayList<Plant>()

    private inner class Drift(val depth: Float, val y: Float, val rise: Float, scale: Float, base: Float) {
        private val phase = noise(120f)
        private val span = scale + noise(scale * .12f)
        fun height(x: Float) = y + rise * (.72f * sin((x + phase) / span) + .28f * cos(x * 1.9f / span))
        val wash = Paint(Paint.ANTI_ALIAS_FLAG)
        val body = Path().apply {
            moveTo(-530f, base)
            for (x in -530..3000 step 10) lineTo(x.toFloat(), height(x.toFloat()))
            lineTo(3000f, base)
            close()
        }
        val folds = Path().apply {
            var x = -520f
            while (x < 3000f) {
                val length = span * (1.8f + noise(.64f))
                val y0 = height(x) + rise * .53f
                val y1 = height(x + length) + rise * .79f
                moveTo(x, y0)
                cubicTo(x + .37f * length, y0, x + .65f * length, y1, x + length, y1)
                quadTo(x + .63f * length, y1 + rise * .69f, x, y0)
                close()
                x += length + noise(span * .53f)
            }
        }
    }

    private val slopes = arrayOf(
        // End each opaque wash just beyond the lowest point of the next
        // drift (y + rise). No need to shade the deep snow three times.
        Drift(.27f, 524f, 12f, 97f, 605f),
        Drift(.42f, 567f, 28f, 133f, 660f),
        Drift(.59f, 616f, 34f, 153f, 1010f)
    )
    private val rifts = Path()
    private val sparkles = Path()
    private val powder = Path()
    private val stream = Path().apply {
        moveTo(1298f, 639f)
        cubicTo(1408f, 641f, 1446f, 658f, 1367f, 681f)
        cubicTo(1254f, 718f, 998f, 737f, 1076f, 797f)
        cubicTo(1139f, 844f, 1299f, 866f, 1199f, 911f)
        cubicTo(1111f, 951f, 1022f, 974f, 946f, 1020f)
        lineTo(1360f, 1020f)
        cubicTo(1516f, 940f, 1490f, 866f, 1370f, 830f)
        cubicTo(1300f, 809f, 1142f, 784f, 1207f, 754f)
        cubicTo(1285f, 718f, 1495f, 691f, 1444f, 663f)
        quadTo(1405f, 635f, 1298f, 639f)
        close()
    }

    init {
        fun fir(layer: Int, at: Float, base: Float, size: Float) {
            groves[layer].add(Plant(at + noise(size * .045f), base, size * (1f + noise(.09f)), random.nextInt()))
        }
        // Groups break at the bottom of the pass. Vary the gaps independently of the summits.
        for (i in 0..1) {
            var x = -470f
            while (x < 2950f) {
                repeat(random.nextInt(2, 6)) {
                    val h = if (i == 0) 35f + noise(20f) else 78f + noise(41f)
                    if (i == 0 || x !in 1110f..1300f) fir(i, x, slopes[i].height(x) + 6f, h)
                    x += h * .32f
                }
                x += 74f + noise(37f) + 32f * i
            }
        }
        for (i in 2..3) {
            var x = -390f
            while (x < 2910f) {
                val h = if (i == 2) 155f + noise(59f) else 249f + noise(105f)
                val y = if (i == 2) 691f + noise(51f) else 894f + noise(63f)
                if (x !in 838f..1590f) {
                    fir(i, x, y, h)
                    fir(i, x + h * .26f, y + 19f, h * .61f)
                    fir(i, x - h * .17f, y + 28f, h * .42f)
                }
                x += if (i == 2) 154f + noise(46f) else 245f + noise(58f)
            }
        }
        fir(2, 986f, 671f, 115f)
        fir(2, 1064f, 688f, 196f)
        fir(2, 1105f, 693f, 127f)
        fir(2, 1328f, 656f, 169f)
        fir(2, 1370f, 665f, 127f)
        fir(2, 1475f, 707f, 222f)
        fir(3, 903f, 887f, 238f)
        fir(3, 996f, 910f, 343f)
        fir(3, 1046f, 931f, 169f)
        fir(3, 1445f, 813f, 268f)
        fir(3, 1505f, 874f, 357f)
        fir(3, 1497f, 972f, 152f)
        for (row in groves) row.sortBy { it.y }

        // Clip the crystalline facets once. Nothing in this channel moves like open water.
        repeat(102) {
            val y = 835f + noise(178f)
            val z = (y - 565f) / 450f
            val x = 1280f + noise(209f)
            val len = z * (104f + noise(63f))
            rifts.moveTo(x, y)
            rifts.lineTo(x + len, y + noise(7f) * z)
            rifts.lineTo(x + len * .55f, y + z * 5f)
            rifts.close()
        }
        rifts.op(stream, Path.Op.INTERSECT)
        repeat(146) {
            val x = 1230f + noise(1690f)
            val y = 828f + noise(170f)
            val length = 75f + noise(56f)
            val lift = noise(18f)
            powder.moveTo(x, y)
            powder.quadTo(x + length * .48f, y + lift, x + length, y + lift)
            powder.quadTo(x + length * .44f, y + lift + 8f, x, y)
            powder.close()
            if (y > 750f && x !in 1040f..1380f && random.nextBoolean()) {
                details.add(Plant(x, y, (y - 610f) * (.042f + noise(.025f)), random.nextInt()))
            }
        }
        details.add(Plant(1110f, 890f, 16f, 1))
        details.add(Plant(1381f, 794f, 11f, 0))
        placeDetails()
        repeat(188) {
            val x = 1230f + noise(1640f)
            val y = 834f + noise(166f)
            val r = 2.5f + noise(1.8f)
            sparkles.moveTo(x - r, y)
            sparkles.lineTo(x + r, y)
            sparkles.moveTo(x, y - 1.4f * r)
            sparkles.lineTo(x, y + 1.4f * r)
        }
    }

    // The river bends outside its central gap. Move obstructed roots onto
    // nearby open snow once per layout, preserving the seed and draw batches.
    private fun placeDetails() {
        val occupied = Region().apply { setPath(stream, Region(900, 600, 1550, 1040)) }
        for (tree in groves.last()) {
            val r = tree.h * .27f
            occupied.op((tree.x - r).toInt(), (tree.y - tree.h).toInt(),
                (tree.x + r).toInt(), (tree.y + 6f).toInt(), Region.Op.UNION)
        }
        val footprint = Region()
        for (i in details.indices) {
            val item = details[i]
            val r = (item.h * 1.35f).toInt() + 3
            val y = item.y.toInt()
            fun clear(x: Float): Boolean {
                footprint.set(x.toInt() - r, y - 6, x.toInt() + r, y + 6)
                return !footprint.op(occupied, Region.Op.INTERSECT)
            }
            var x = item.x
            var step = 0f
            while (!clear(x)) {
                // Probe alternating sides, starting at the original position.
                step = if (step > 0f) -step else 8f - step
                x = item.x + step
            }
            if (step != 0f) details[i] = Plant(x, item.y, item.h, item.variant)
            occupied.op(x.toInt() - r, y - 6, x.toInt() + r, y + 6, Region.Op.UNION)
        }
    }

    private val flare = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.25f
    }

    fun light(tone: Illumination) {
        snow = tone(0x849cce, 0xffede0, 0xfffffa)
        blue = tone(0x384f81, 0xb3a3d6, 0xb0dcf4)
        shade = tone(0x111f49, 0x5c5b9e, 0x5286ba)
        rock = tone(0x12223a, 0x575075, 0x386084)
        cedar = tone(0x733035, 0xd24d36, 0xd65339)
        eave = tone(0x100f21, 0x471f3d, 0x482437)
        wall = tone(0x341e30, 0xa03640, 0x963337)
        flame = tone(0xffdf78, 0xffefaf, 0xffdd74)
        berry = tone(0xa34359, 0xff4559, 0xee334b)
        lantern.alpha = (32f + 192f * (1f - tone.day)).toInt()
        for (i in slopes.indices) {
            val layer = slopes[i]
            layer.wash.shader = linear(layer.y - layer.rise, layer.y + 62f + i * i * 87f,
                mix(blue, snow, .52f + i * .24f), mix(blue, shade, .26f))
        }
        ice.shader = LinearGradient(0f, 640f, 0f, 1000f,
            intArrayOf(rgb(blue), rgb(tone(0x488fba, 0xe7bbd5, 0x89daea)),
                rgb(tone(0x1f6285, 0x8a8ad0, 0x5eb7d7)), rgb(tone(0x14375e, 0x5866ae, 0x2f84bb))),
            floatArrayOf(0f, .32f, .63f, 1f), Shader.TileMode.CLAMP)
        val gray = tone(0xadc5e2, 0xffefda, 0xf9feff)
        vapor.shader = LinearGradient(0f, -153f, 0f, -277f, gray or 0xc0000000.toInt(), gray, Shader.TileMode.CLAMP)
    }

    fun draw(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val art = s.art
        val spread = when (art.trees) {
            TreeStyle.FROST, TreeStyle.SPRUCE, TreeStyle.CLASSIC -> .34f
            else -> 1f
        }
        c.drawRect(0f, 512f, width, 546f, paint(snow))
        for (i in groves.indices) {
            // Keep the foreground firs rooted on the same bank as the ice during a swipe.
            val origin = left + offset * if (i == 3) slopes[2].depth else slopes[i].depth
            c.withTranslation(-origin, 0f) {
                if (i < slopes.size) {
                    val drift = slopes[i]
                    drawPath(drift.body, drift.wash)
                    drawPath(drift.folds, paint(shade, 57))
                }
                if (i == 2) {
                    drawPath(powder, paint(blue, 145))
                    if (origin < 1520f && origin + width > 942f) {
                        withTranslation(0f, -8f) { drawPath(stream, paint(snow)) }
                        withTranslation(0f, -4f) { drawPath(stream, paint(shade, 180)) }
                        withTranslation(0f, 6f) { drawPath(stream, paint(snow)) }
                        drawPath(stream, ice)
                        drawPath(rifts, paint(snow, 118))
                    }
                    flare.color = rgb(snow)
                    flare.alpha = (143f + 73f * sin(t * 1.6f)).toInt()
                    drawPath(sparkles, flare)
                }
                if (art.trees != TreeStyle.NONE) {
                    val row = groves[i]
                    for (j in row.indices) {
                        val a = row[j]
                        if (a.x + a.h * spread < origin || a.x - a.h * spread > origin + width) continue
                        val r = a.h * .13f
                        drawOval(a.x - r * .9f, a.y - r * .09f, a.x + 2f * r, a.y + r * .18f, paint(shade, 114))
                        trees.draw(this, art.trees, a.x, a.y, a.h, t, s.wind, a.variant, i < 2)
                        if (i > 1) drawOval(a.x - .74f * r, a.y - .09f * r,
                            a.x + .58f * r, a.y + .16f * r, paint(blue))
                    }
                }
                if (i == 2 && art.landmarks && origin <= villageX + 200f && origin + width >= villageX - 120f) {
                    withTranslation(villageX, 691f) { cabin(this, t, s.wind) }
                }
                if (i == 3 && art.details.isNotEmpty()) {
                    if (cache.accelerated && art.details.size == 1 && DetailStyle.ROCK in art.details &&
                        stones.draw(this, cache, (cache.scale * 22f).coerceIn(12f, 76f), { target, slot ->
                            detail(target, DetailStyle.ROCK, slot, 0f, 0f)
                        }) {
                            for (j in details.indices) {
                                val a = details[j]
                                if (a.x + 2.5f * a.h < origin || a.x - 1.35f * a.h > origin + width) continue
                                add(a.variant and 1, a.x, a.y, a.h)
                            }
                        }) return@withTranslation
                    for (j in details.indices) {
                        val a = details[j]
                        if (a.x < origin - 72f || a.x > origin + width + 72f) continue
                        withTranslation(a.x, a.y) {
                            scale(a.h, a.h)
                            art.detailAt(j)?.let { detail(this, it, a.variant, t, s.wind) }
                        }
                    }
                }
            }
        }
    }

    private fun polygon(vararg corners: Int) = Path().apply {
        moveTo(corners[0].toFloat(), corners[1].toFloat())
        for (i in 2 until corners.size step 2) lineTo(corners[i].toFloat(), corners[i + 1].toFloat())
        close()
    }

    private val facade = polygon(-77,0, -77,-56, -23,-120, 31,-56, 31,0)
    private val roof = polygon(-91,-55, -23,-132, 38,-144, 104,-65, 39,-49, -23,-111, -87,-45)
    private val cap = Path().apply {
        moveTo(-93f, -57f)
        quadTo(-63f, -100f, -24f, -138f)
        quadTo(10f, -148f, 41f, -148f)
        quadTo(79f, -107f, 105f, -70f)
        quadTo(105f, -59f, 95f, -63f)
        quadTo(89f, -59f, 78f, -60f)
        quadTo(51f, -48f, 37f, -57f)
        lineTo(-23f, -124f)
        lineTo(-83f, -52f)
        quadTo(-96f, -45f, -93f, -57f)
        close()
    }
    private val slope = polygon(-17,-132, 40,-144, 95,-72, 39,-61)
    private val corner = polygon(-77,-5, -109,6, -42,14, 34,6, 122,-7, 80,-17)
    private val smoke = Path()
    private val stone = polygon(-16,0, -13,-7, -7,-12, 6,-10, 12,-6, 15,0)
    private val crust = polygon(-15,-6, -11,-11, -7,-14, 7,-12, 13,-6, 5,-7, -1,-5, -6,-8)

    private val cottage = Sprite(-120f, -171f, 126f, 24f)

    private fun building(c: Canvas) {
        c.drawPath(corner, paint(shade, 150))
        c.drawPath(facade, paint(cedar))
        for (i in 1..7) c.drawLine(-77f, -i * 7f, 31f, -i * 7f, paint(wall, 129))
        c.withTranslation(31f, 0f) {
            skew(0f, -.2f)
            drawRect(0f, -60f, 56f, 0f, paint(wall))
            drawRect(0f, -55f, 56f, -43f, paint(eave, 157))
            window(this, 15f, -27f)
            window(this, 41f, -27f)
        }
        window(c, -57f, -29f)
        window(c, 10f, -29f)
        c.drawRect(-35f, -44f, -11f, 0f, paint(eave))
        c.drawRect(-32f, -41f, -14f, 0f, paint(wall))
        c.drawRect(-29f, -37f, -17f, -22f, paint(flame))
        c.drawCircle(-17f, -15f, 1.5f, paint(flame))
        c.drawRect(-39f, -4f, -7f, 1f, paint(eave))
        c.drawCircle(-23f, -76f, 12f, paint(eave))
        c.drawCircle(-23f, -76f, 8.5f, paint(flame))
        bars(c, -23f, -76f)
        c.drawPath(roof, paint(eave))
        c.drawPath(cap, paint(snow))
        c.drawPath(slope, paint(blue, 156))
        c.drawRect(33f, -158f, 48f, -116f, paint(wall))
        c.drawRect(43f, -158f, 48f, -116f, paint(eave))
        c.drawRect(30f, -162f, 51f, -155f, paint(eave))
        c.drawRoundRect(29f, -166f, 52f, -161f, 3f, 3f, paint(snow))
        c.drawOval(-116f, -7f, -37f, 12f, paint(snow))
        c.drawOval(-9f, -6f, 64f, 9f, paint(snow))
        c.withTranslation(-23f, 3f) {
            scale(89f, 16f)
            drawCircle(0f, 0f, 1f, lantern)
        }
    }

    private fun cabin(c: Canvas, t: Float, wind: Float) {
        cache.draw(c, cottage, minOf(3.25f, cache.scale), gpuOnly = true) { building(it) }
        // A widening plume moves with the same wind that bends the pines.
        smoke.rewind()
        for (i in 0..48) {
            val u = minOf(i, 48 - i) / 24f
            val sway = sin(12f * u - t * 1.1f) * u * 14f
            val x = 40f + sway + u * u * (26f + wind * 93f)
            val w = (4f + 16f * u) * (1f + .18f * cos(u * 16f - t * 1.5f))
            val y = -165f - 112f * u
            if (i == 0) smoke.moveTo(x - w, y) else smoke.lineTo(if (i < 24) x - w else x + w, y)
        }
        smoke.close()
        c.drawPath(smoke, vapor)
    }

    private fun window(c: Canvas, x: Float, y: Float) {
        c.drawRect(x - 11f, y - 14f, x + 11f, y + 14f, paint(eave))
        c.drawRect(x - 8f, y - 11f, x + 8f, y + 11f, paint(flame))
        c.drawRoundRect(x - 12f, y + 10f, x + 12f, y + 14f, 2f, 2f, paint(snow))
        bars(c, x, y)
    }

    private fun bars(c: Canvas, x: Float, y: Float) {
        c.withTranslation(x, y) {
            scale(27f, 31f)
            drawCircle(0f, 0f, 1f, lantern)
        }
        c.drawRect(x - 1f, y - 11f, x + 1f, y + 11f, paint(eave))
        c.drawRect(x - 9f, y - 1f, x + 9f, y + 1f, paint(eave))
    }

    private val stones by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-1.35f, -1.1f, 2.5f, .45f), 2, capacity = 64)
    }

    private fun detail(c: Canvas, style: DetailStyle, variant: Int, t: Float, wind: Float) {
        c.drawOval(-1f, -.16f, 2.3f, .24f, paint(shade, 105))
        if (style == DetailStyle.MEADOW) {
            ink.strokeWidth = .13f
            for (i in -1..1) {
                val x = i * .73f + wind * .23f * sin(t * 2f + i + (variant and 31))
                val y = if (i == 0) -2.2f else -1.45f
                c.drawLine(0f, 0f, x, y, paint(rock))
                c.drawCircle(x, y, .36f, paint(berry))
                c.drawCircle(x, y, .13f, paint(flame))
            }
            ink.strokeWidth = 0f
        } else {
            c.scale(if (variant and 1 == 0) .071f else -.071f, .059f)
            c.drawPath(stone, paint(rock))
            c.drawPath(crust, paint(snow))
        }
    }
}
