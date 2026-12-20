package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal const val WORLD = 2460f

// All paths live in a 1000-unit-high panorama. Only the camera and treetops move.
internal class Landscape(seed: Int) {
    private val random = Random(seed)
    private val variation = if (seed == VistaSettings.DEFAULT_SEED) 0f else 1f
    private fun noise(size: Float) = (random.nextFloat() * 2f - 1f) * size
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tree = Path()
    private class Range(val path: Path, val peak: Float, val foot: Float) {
        lateinit var light: Shader
    }
    private class Fir(
        val x: Float, val y: Float, val h: Float, val width: Float,
        val shade: Int, val slant: Float, val phase: Float,
    )
    private class Grove(val ridge: Path, val firs: List<Fir>, val coveredBelow: Float) {
        lateinit var grass: Shader
        val needle = Array(12) { Paint(Paint.ANTI_ALIAS_FLAG) }
    }

    // Overlap separate summits so mist builds up between successive ridges.
    private fun peak(x: Float, y: Float, half: Float, foot: Float): Range {
        val cx = x + noise(115f) * variation
        val top = y + noise(40f) * variation
        val path = Path()
        val n = 24
        for (i in -n..n) {
            val a = kotlin.math.abs(i.toFloat() / n)
            val px = cx + i * half / n
            val py = top + a * (foot - top) + noise(7f) + 6f * sin(i * .67f)
            if (i == -n) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return Range(path, top, foot)
    }

    private val ridges = listOf(
        peak(1040f, 245f, 396f, 563f), peak(1185f, 253f, 343f, 563f),
        peak(1743f, 306f, 285f, 553f), peak(846f, 290f, 360f, 582f),
        peak(1178f, 350f, 274f, 607f), peak(1680f, 334f, 249f, 566f),
        peak(1115f, 388f, 294f, 639f),
    )

    private fun grove(rear: Boolean): Grove {
        val base = if (rear)
            floatArrayOf(607f,540f,514f,522f,538f,660f,700f,668f,560f,525f,507f,448f,410f)
        else
            floatArrayOf(548f,551f,700f,891f,838f,728f,674f,593f,475f,463f,628f,801f,846f)
        val shift = noise(340f) * variation
        for (i in base.indices) base[i] += noise(104f) * variation
        fun height(x: Float): Float {
            val p = ((x + shift) / WORLD).coerceIn(0f, 1f) * (base.size - 1)
            val i = minOf(p.toInt(), base.size - 2)
            val f = .5f - .5f * cos(PI.toFloat() * (p - i))
            return base[i] * (1 - f) + base[i + 1] * f + 10f * sin(x * .009f)
        }

        val ridge = Path()
        ridge.moveTo(-440f, 1080f)
        var lowest = 0f
        for (x in -440..2900 step 10) {
            val y = height(x.toFloat())
            lowest = maxOf(lowest, y)
            ridge.lineTo(x.toFloat(), y)
        }
        ridge.lineTo(2900f,1080f)
        ridge.close()

        val trees = ArrayList<Fir>()
        for (row in 0..3) {
            val size = (if (rear) 86f else 109f) * (1 + .32f * row)
            val step = size * (.235f + .082f * row)
            var x = -450f
            while (x < WORLD + 450) {
                val h = size * (.96f + noise(.22f))
                val y = height(x) + size * (.245f + .172f * row + noise(.165f))
                val shade = random.nextInt(0, 12)
                if (row < 2 || random.nextFloat() > .13f) {
                    trees.add(Fir(x, y, h, h * (.309f + noise(.055f)), shade,
                        noise(.071f), noise(1.5f)))
                }
                x += step * (1f + noise(.39f))
            }
        }
        return Grove(ridge, trees, minOf(1000f, lowest + 10f))
    }

    private val back = grove(true)
    private val front = grove(false)

    // Shuffling the seed changes the valley depths as well as the tree positions.
    fun coveredBelow(rear: Boolean) = if (rear) back.coveredBelow else front.coveredBelow

    fun light(light: Daylight, overcast: Float) {
        val haze = mix(light.haze, 0x858b93, overcast * .4f)
        for (range in ridges) {
            range.light = linear(range.peak, range.foot,
                mix(light.peak, haze, overcast * .22f), haze)
        }
        setLights(back, light.distantGrass, light.distantPine, haze, overcast, true)
        setLights(front, light.grass, light.pine, haze, overcast, false)
    }

    private fun setLights(grove: Grove, turf: Int, leaf: Int, haze: Int, mist: Float, rear: Boolean) {
        val base = mix(turf, haze, mist * (if (rear) .25f else .08f))
        grove.grass = linear(460f, 1010f, mix(base, 0xffffff, .026f),
            mix(base, 0, if (rear) .37f else .34f))
        for (i in grove.needle.indices) {
            val tone = if (i < 8) mix(leaf, 0, (8-i) * (if (rear) .033f else .048f))
                       else mix(leaf, 0xffffff, (i-8) * .021f)
            val needle = mix(tone, haze, mist * (if (rear) .26f else .08f))
            grove.needle[i].shader = linear(376f, 1040f, mix(needle, leaf, .1f), mix(needle, 0, .30f))
        }
    }

    fun mountains(c: Canvas, origin: Float) {
        c.withTranslation(-origin, 0f) {
            for (r in ridges) {
                fill.shader = r.light
                c.drawPath(r.path, fill)
            }
        }
    }

    fun woods(c: Canvas, origin: Float, width: Float, t: Float, wind: Float, rear: Boolean,
              trees: Botany, style: TreeStyle) {
        val layer = if (rear) back else front
        c.withTranslation(-origin, 0f) {
            fill.shader = layer.grass
            c.drawPath(layer.ridge, fill)
            if (style == TreeStyle.NONE) return@withTranslation
            val stride = when (style) {
                TreeStyle.CLASSIC -> 1
                TreeStyle.SPRUCE -> if (rear) 2 else 3
                TreeStyle.PALM -> 9
                else -> 5
            }
            val right = origin + width
            // Derive variant and wind phase from the grove index so culling never changes them.
            if (style != TreeStyle.CLASSIC) {
                val narrow = style == TreeStyle.SPRUCE || style == TreeStyle.FROST
                trees.grove(c, style, rear) { batch ->
                    for (i in layer.firs.indices step stride) {
                        val fir = layer.firs[i]
                        val reach = if (narrow) fir.h * .37f + 6f else 145f
                        if (fir.x < origin - reach || fir.x > right + reach) continue
                        trees.draw(c, style, fir.x, fir.y, fir.h * 1.12f, t, wind, i / stride, rear, batch)
                    }
                }
                return@withTranslation
            }
            val time = t * (.9f + wind * 1.75f)
            for (i in layer.firs.indices) {
                val fir = layer.firs[i]
                val x = fir.x
                val reach = fir.h * .37f + 6f
                if (x < origin - reach || x > right + reach) continue
                val y = fir.y
                val w = fir.width
                val swell = .82f * sin(time - x * .008f) + .37f * sin(time * 1.87f + fir.phase)
                val tip = x + fir.h * (fir.slant + wind * (.075f + .09f * swell))
                val lean = (tip - x) * .14f
                tree.rewind()
                tree.moveTo(x - w, y + lean)
                tree.lineTo(tip, y - fir.h)
                tree.lineTo(x + w, y - lean)
                tree.close()
                c.drawPath(tree, layer.needle[fir.shade])
            }
        }
    }
}
