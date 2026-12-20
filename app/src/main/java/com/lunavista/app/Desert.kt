package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

internal class Desert(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x72db4a)
    private fun noise(span: Float) = (random.nextFloat() * 2f - 1f) * span
    private val sand = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rock = Path()
    private var shadow = 0
    private var shale = 0
    private var ledge = 0
    private var sun = 0
    private var sage = 0
    private var poppy = 0
    private var pollen = 0

    private class Plant(val x: Float, val y: Float, val h: Float, val variant: Int)
    private class Detail(val x: Float, val y: Float, val size: Float, val tilt: Float)

    /** Each sand ridge has a short, shaded slip face and a long, gently rising windward slope. */
    private inner class Dune(
        val depth: Float, val top: Float, val rise: Float, summit: Float, period: Float, base: Float
    ) {
        val body = Path()
        val shade = Path()
        val edge = Path()
        val ripples = Path()
        val face = Paint(Paint.ANTI_ALIAS_FLAG)
        val lee = Paint(Paint.ANTI_ALIAS_FLAG)
        val plants = ArrayList<Plant>()
        val details = ArrayList<Detail>()
        val stones by lazy(LazyThreadSafetyMode.NONE) {
            SpriteBatch(RectF(-1.4f, -1.1f, 2.5f, .45f), details.size,
                columns = 8, maxPixels = 670_000)
        }
        private val span = period * (1f + noise(.11f))
        private val crest = summit + noise(span * .054f)
        private val ridge = FloatArray(35) { top + noise(rise * .18f) }
        private val valley = FloatArray(35) { top + rise * (1f + noise(.13f)) }
        private val stops = FloatArray(35)

        init {
            val first = crest - span * 17
            for (i in 0 until ridge.lastIndex) {
                val x = first + span * i
                if (x > WORLD + 580f) break
                val a = ridge[i]
                val b = valley[i]
                val d = ridge[i + 1]
                val drop = span * (.32f + noise(.072f))
                val run = span - drop
                stops[i] = drop
                val low = x + drop
                val end = x + span
                if (end < -580f) continue
                if (body.isEmpty) {
                    body.moveTo(x, base)
                    body.lineTo(x, a)
                }
                body.cubicTo(x + drop / 3f, a, low - drop / 3f, b, low, b)
                body.cubicTo(low + run / 3f, b, end - run / 3f, d, end, d)

                // A crescent of shade curls back beneath the ridge.
                shade.moveTo(x, a)
                shade.cubicTo(x + drop / 3f, a, low - drop / 3f, b, low, b)
                shade.cubicTo(low + run * .083f, b, low + run * .166f, b + (d-b) * .0625f,
                    low + run * .25f, b + (d-b) * .15625f)
                shade.cubicTo(low, b + rise * .44f, x + drop * .34f, b + rise * .22f,
                    x - drop * .67f, b + rise * .53f)
                shade.cubicTo(x + drop * .73f, b - rise * .14f, x + drop * .69f, a + rise * .6f, x, a)
                shade.close()
                edge.moveTo(low, b)
                edge.cubicTo(low + run / 3f, b, end - run / 3f, d, end, d)
                edge.cubicTo(end - run * .32f, d + rise * .062f, low + run * .35f, b + rise * .056f, low, b)
                edge.close()

                if (depth < .6f) continue
                // Tapered wind marks follow a short section of the exposed face.
                val start = end - run * (.37f + noise(.07f))
                repeat(9) { j ->
                    val x0 = start + noise(17f) - j * 5f
                    val w = run * (.26f + noise(.047f)) * (1f - j * .056f)
                    val y0 = maxOf(height(x0) + 4f,
                        d + rise * (.56f + .048f * j + j * j * .003f) + noise(1f))
                    val h = rise * (.36f - j * .016f)
                    ripples.moveTo(x0, y0)
                    ripples.quadTo(x0 + w * .4f, y0 - h * .76f, x0 + w, y0 - h)
                    ripples.quadTo(x0 + w * .4f, y0 - h * .76f + depth * 2.9f, x0, y0)
                    ripples.close()
                }
            }
            body.lineTo(4000f, base)
            body.close()
        }

        private fun height(x: Float): Float {
            val pos = (x - crest) / span + 17
            val i = pos.toInt().coerceIn(0, ridge.lastIndex - 1)
            val u = pos - i
            val split = stops[i] / span
            val f = if (u < split) u / split else (1f - u) / (1f - split)
            val y = if (u < split) ridge[i] else ridge[i + 1]
            return y + (valley[i] - y) * f * f * (3f - 2f * f)
        }

        fun plant(at: Int, size: Int, variant: Int) {
            val x = at + noise(size * .05f)
            plants.add(Plant(x, height(x) + size * .11f, size * (1f + noise(.10f)), variant))
        }

        fun scatter() {
            var x = -450f
            while (x < 2940f) {
                val size = depth * (9f + noise(5f))
                val offset = 12f + random.nextFloat() * 128f
                repeat(random.nextInt(2, 6)) { i ->
                    val px = x + noise(28f) * depth
                    var py = height(px) + (offset + noise(11f)) * depth
                    val scale = if (i == 0) size else size * (.48f + noise(.22f))
                    // Leave space at a cactus foot for the tallest windblown flower.
                    for (plant in plants) {
                        if (abs(px - plant.x) < plant.h * .08f + scale * 1.55f)
                            py = maxOf(py, plant.y + scale * 2.2f + 2f)
                    }
                    details.add(Detail(px, py, scale, noise(.4f)))
                }
                x += 138f + noise(65f)
            }
        }
    }

    private val dunes = arrayOf(
        // Valley bottoms never exceed top + 1.13 * rise. Stop each face
        // below the deepest valley in front instead of filling to the floor.
        Dune(.34f, 517f, 16f, 1243f, 271f, 590f),
        Dune(.46f, 539f, 36f, 1109f, 397f, 664f),
        Dune(.62f, 579f, 66f, 1329f, 503f, 786f),
        Dune(.79f, 664f, 98f, 1093f, 598f, 922f),
        Dune(1f, 786f, 111f, 1398f, 723f, 1010f)
    )

    init {
        with(dunes[1]) {
            for (x in 58..2430 step 397) {
                plant(x, 27, 3)
                plant(x + 18, 17, 4)
            }
        }
        with(dunes[2]) {
            for (x in 135..2440 step 531) plant(x, 52, 1)
            plant(1226, 32, 0)
        }
        with(dunes[3]) {
            for (x in listOf(188, 541, 928, 1480, 1900, 2260)) plant(x, 121, x)
            plant(1335, 74, 2)
            scatter()
        }
        with(dunes[4]) {
            for (x in listOf(-25, 342, 738, 1778, 2148, 2490)) {
                plant(x, random.nextInt(202, 300), x + 27)
            }
            plant(1095, 313, 0)
            plant(1390, 208, 5)
            plant(1443, 99, 3)
            scatter()
        }
    }

    fun light(tone: Illumination) {
        sun = tone(0x636397, 0xffbb88, 0xffecad)
        val gold = tone(0x393963, 0xff986a, 0xffc467)
        val red = tone(0x161b3e, 0xba4150, 0xdf662b)
        val rust = tone(0x10122d, 0x842c49, 0xbe4d26)
        val plum = tone(0x070921, 0x421d3d, 0x802531)
        sand.shader = linear(512f, 555f, sun, gold)
        for (i in dunes.indices) {
            val dune = dunes[i]
            val base = dune.top + dune.rise * 1.87f
            val edge = mix(sun, gold, i * .22f)
            val slope = mix(gold, red, .24f + i * .19f)
            dune.face.shader = linear(dune.top - dune.rise * .08f, base, edge, slope)
            dune.lee.shader = linear(dune.top, base, mix(rust, plum, i * .12f), mix(red, gold, .67f))
        }
        shadow = plum
        shale = tone(0x101730, 0x713552, 0x904036)
        ledge = tone(0x202640, 0xac4e55, 0xcd6740)
        sage = tone(0x0c1929, 0x494044, 0x455c40)
        poppy = tone(0x632f57, 0xff6258, 0xf54044)
        pollen = tone(0x776589, 0xffb449, 0xffda4c)
    }

    fun draw(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val style = s.art
        c.drawRect(0f, 512f, width, 546f, sand)
        for (dune in dunes) {
            val origin = left + offset * dune.depth
            c.withTranslation(-origin, 0f) {
                drawPath(dune.body, dune.face)
                drawPath(dune.shade, dune.lee)
                drawPath(dune.edge, paint(sun, 161))
                if (dune.depth >= .6f) drawPath(dune.ripples, paint(shadow, 56))
                if (style.trees != TreeStyle.NONE) {
                    for (i in dune.plants.indices) {
                        val p = dune.plants[i]
                        if (p.x + p.h < origin || p.x - p.h > origin + width) continue
                        val r = p.h * .057f
                        drawOval(p.x - r, p.y - .16f*r, p.x + 4f*r, p.y + .34f*r, paint(shadow, 101))
                        trees.draw(this, style.trees, p.x, p.y, p.h, t, s.wind, p.variant, dune.depth < .8f)
                    }
                }
                if (style.details.isEmpty() || dune.details.isEmpty()) return@withTranslation
                if (cache.accelerated && cache.scale >= 1f &&
                    style.details.size == 1 && DetailStyle.ROCK in style.details) {
                    val density = minOf(cache.scale * 14f * dune.depth, sqrt(106000f / (dune.details.size + 7)))
                    if (dune.stones.draw(this, cache, density, { target, i ->
                            groundShadow(target)
                            stone(target, dune.details[i].tilt)
                        }) {
                            for (i in dune.details.indices) {
                                val p = dune.details[i]
                                if (p.x + 2.5f * p.size < origin || p.x - 1.4f * p.size > origin + width) continue
                                add(i, p.x, p.y, p.size)
                            }
                        }) return@withTranslation
                }
                for (i in dune.details.indices) {
                    val detail = dune.details[i]
                    if (detail.x < origin - 42f || detail.x > origin + width + 42f) continue
                    withTranslation(detail.x, detail.y) {
                        scale(detail.size, detail.size)
                        groundShadow(this)
                        if (style.detailAt(i) == DetailStyle.ROCK) stone(this, detail.tilt)
                        else flowers(this, detail.tilt + s.wind * .24f * sin(t * 2f + detail.x))
                    }
                }
            }
        }
    }

    private fun paint(color: Int, alpha: Int = 255): Paint {
        ink.color = color or (alpha shl 24)
        return ink
    }

    private fun groundShadow(c: Canvas) {
        c.drawOval(-1.1f, -.14f, 2.25f, .22f, paint(shadow, 90))
    }

    private fun stone(c: Canvas, tilt: Float) {
        rock.rewind()
        rock.moveTo(-1.2f, 0f)
        rock.lineTo(-.62f, -.74f)
        rock.lineTo(tilt, -.86f)
        rock.lineTo(.83f, -.52f + tilt)
        rock.lineTo(1.12f, .04f)
        rock.close()
        c.drawPath(rock, paint(shale))
        rock.rewind()
        rock.moveTo(-1.2f, 0f)
        rock.lineTo(-.62f, -.74f)
        rock.lineTo(tilt, -.86f)
        rock.lineTo(.09f, -.36f)
        rock.lineTo(-.52f, -.07f)
        rock.close()
        c.drawPath(rock, paint(ledge))
    }

    private fun flowers(c: Canvas, sway: Float) {
        ink.strokeWidth = .1f
        for (i in -1..1) {
            val x = sway + i * .61f
            val y = if (i == 0) -1.92f else -1.08f + i * sway
            c.drawLine(0f, 0f, x, y, paint(sage))
            c.drawCircle(x, y, .28f, paint(if (i > 0) poppy else pollen))
            c.drawCircle(x, y, .1f, paint(shadow))
        }
    }
}
