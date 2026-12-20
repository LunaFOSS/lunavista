package com.lunavista.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A stone walk through moso bamboo. All grounded objects use the same depth as the steps. */
internal class Bamboo(seed: Int, private val cache: SpriteCache) {
    private var winter = false
    private val snow = BambooSnow(seed)
    private val random = Random(seed xor 0x64c85)
    private fun noise(amount: Float) = (random.nextFloat() * 2f - 1f) * amount
    private val bend = noise(14f)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val floor = Paint()
    private val shafts = Paint()
    private val lightPool = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f,
            intArrayOf(0xfffdce63.toInt(), 0x74ffa535, 0x00ff8b20),
            floatArrayOf(0f, .30f, 1f), Shader.TileMode.CLAMP)
    }
    private val stone = IntArray(3)
    private var sun = 0
    private var shade = 0
    private var mortar = 0
    private var moss = 0
    private var turf = 0
    private var glint = 0
    private var flower = 0
    private var lamp = 0
    private var dusk = 0f
    private fun ink(color: Int, alpha: Int = 255): Paint {
        paint.color = color or (alpha shl 24)
        return paint
    }

    private sealed class Root(val x: Float, val y: Float, val radius: Float)
    private class Lamp(x: Float, y: Float, val size: Float) : Root(x, y, 31f * size)
    private inner class Grove(val y: Float, val gap: Float, val spacing: Float, val diameter: Float, val row: Int) {
        val length = .38f + row * .18f
        val spread = if (row == 0) 11f else 24f
        val front = y + spread + 6f
        val roots = ArrayList<Root>()
        var detailEnd = 0

        // Reserve the footprint at every camera position once. A detail in
        // this band draws before the row, so place it behind any base it
        // could cross. The maximum shear is WORLD / 2 * .76 / 488 < 2.
        fun clearBase(x: Float, y: Float, size: Float): Float {
            if (y < this.y - spread - 6f) return y
            var result = y
            for (i in roots.lastIndex downTo 0) {
                val root = roots[i]
                val dy = result - root.y
                if (dy > size * 1.85f + 6f) break
                val margin = 2f + .1f * root.radius
                if (dy > -margin && abs(x - root.x) < root.radius + size * 1.03f + 2f * abs(dy)) {
                    result = root.y - margin
                }
            }
            return result
        }

        // Include the tallest possible stem in each row at minimum pitch.
        val sheet by lazy(LazyThreadSafetyMode.NONE) {
            foliage.Sheet(row, diameter, (y + 28f) / (.73f + row * .053f), length * maxLeafDensity)
        }
        var deep = 0
        var green = 0
        var lit = 0
        var leaf = 0
    }
    private class Branch(val height: Float, val reach: Float, index: Int) {
        val angle = 11f * sin(index.toFloat())
        val spray = index % 4
        val facing = if (index % 2 == 0) 1f else -1f
        // Include both leaf sprays, their rotated tips and the full wind arc.
        val left = reach * (if (facing < 0f) 210f else 50f) + 2f
        val right = reach * (if (facing > 0f) 210f else 50f) + 2f
    }
    private class Stem(
        x: Float, y: Float, val diameter: Float, val lean: Float, val pitch: Float,
        val variant: Int, length: Float, val alternate: Boolean
    ) : Root(x, y, diameter * .6f + 2f) {
        val branches = ArrayList<Branch>(4)
        val reach: Float
        init {
            reach = length * 1.16f * 210f + (abs(lean) + .009f) * (y + 86f) + 2f
            for (j in (1 + variant % 3)..12 step 3) {
                val h = (31f + 90f * j) * pitch
                if (y - h < -86f) break
                branches.add(Branch(h, length * (1f + .16f * cos(variant + j.toFloat())), variant + j))
            }
        }
    }

    fun light(tone: Illumination, winter: Boolean) {
        this.winter = winter
        dusk = (1f - tone.day * 1.3f).coerceAtLeast(0f)
        flower = tone(0x986090, 0xff9088, 0xf0749c)
        lamp = tone(0xffd362, 0xffbb55, 0xffefb3)
        val air: Int
        val trunk: Int
        if (winter) {
            snow.light(tone)
            sun = snow.powder
            shade = tone(0x030b20, 0x1a1c34, 0x093046)
            turf = tone(0x0a263e, 0x344854, 0x167474)
            moss = tone(0x27587a, 0x8b968a, 0x6ab7a7)
            mortar = tone(0x101a3d, 0x484165, 0x446587)
            glint = snow.blue
            stone[0] = tone(0x314878, 0x897c9d, 0x7d9cb6)
            stone[1] = tone(0x203563, 0x5e6081, 0x60829e)
            stone[2] = tone(0x415b90, 0xa696af, 0x9bb6d0)
            air = tone(0x455699, 0xedafad, 0xd1ecff)
            trunk = tone(0x184661, 0x486469, 0x269486)
        } else {
            sun = tone(0x525f96, 0xffc07b, 0xfff5a1)
            shade = tone(0x03091c, 0x15162c, 0x063333)
            turf = tone(0x091d32, 0x313334, 0x23563b)
            moss = tone(0x19384b, 0x82733b, 0x80aa39)
            mortar = tone(0x0b1026, 0x352b39, 0x314842)
            glint = tone(0x4d6283, 0xd89873, 0xd6d7a6)
            stone[0] = tone(0x243856, 0x866061, 0x8d9c88)
            stone[1] = tone(0x1f2d49, 0x73515b, 0x798c80)
            stone[2] = tone(0x354668, 0x996f64, 0xa7b198)
            air = tone(0x203864, 0xd98b74, 0xbadde0)
            trunk = tone(0x12405a, 0x635637, 0x398049)
        }
        for (i in grove.indices) {
            val layer = grove[i]
            val distance = (4 - i) / 4f
            val mist = distance * distance
            layer.deep = mix(shade, air, .65f * mist)
            layer.green = mix(mix(trunk, shade, .62f * (1f - distance)), air, .63f * mist)
            layer.lit = mix(mix(moss, sun, .64f * distance), air, .50f * mist)
            layer.leaf = mix(mix(shade, trunk, .86f * distance), air, .58f * mist)
        }
        val colors = if (winter) intArrayOf(rgb(snow.powder), rgb(mix(snow.powder, snow.blue, .3f)),
            rgb(snow.blue), rgb(snow.shade))
        else intArrayOf(rgb(mix(sun, moss, .46f)), rgb(moss), rgb(turf), rgb(shade))
        floor.shader = LinearGradient(0f, 512f, 0f, 1000f, colors,
            floatArrayOf(0f, .19f, .68f, 1f), Shader.TileMode.CLAMP)
        val ray = if (winter) sun else tone(0x92c5ff, 0xffb35b, 0xfff8aa)
        shafts.shader = LinearGradient(0f, 0f, 0f, 818f, ray or (0x65 shl 24), ray, Shader.TileMode.CLAMP)
        shafts.alpha = (57f + 178f * tone.day).toInt()
    }

    private fun poly(vararg xy: Int) = Path().apply {
        moveTo(xy[0].toFloat(), xy[1].toFloat())
        for (i in 2 until xy.size step 2) lineTo(xy[i].toFloat(), xy[i+1].toFloat())
        close()
    }

    // All the nodes of one culm are batched into a few fills. Branches meet these nodes.
    private val culm = poly(-10,0, -6,-1320, 6,-1320, 10,0)
    private val stripe = poly(-9,0, -5,-1320, -3,-1320, -5,0)
    private val side = poly(3,0, 2,-1320, 6,-1320, 10,0)
    private val joints = Path()
    private val rings = Path()
    private val sprays = Array(4) { k ->
        val path = Path()
        val length = 103f + noise(19f)
        val arc = -35f + 10f * k
        fun branchY(u: Float) = u * arc - 14f * sin(u * 3.14f)
        path.moveTo(0f,0f)
        path.quadTo(length * .43f, arc * .5f - 29f, length, arc)
        path.quadTo(length * .43f, arc * .5f - 24f, 0f, 3f)
        snow.branch(k, length, arc)
        for (n in 1..12) {
            val u = n / 12f
            val x = length * u
            val y = branchY(u)
            val dx = 26f + u * 20f + noise(14f)
            val dy = (if (n % 2 == 0) 27f else -35f) + u * 16f + noise(16f)
            if ((n + k) % 3 != 1) snow.leaf(k, x, y, dx, dy)
            val mid = x + dx * .57f
            val midY = y + dy * .5f - 11f
            path.moveTo(x,y)
            path.quadTo(mid - 4f, midY - 6f, x + dx, y + dy)
            path.quadTo(mid + 4f, midY + 6f, x, y)
            path.close()
        }
        path
    }

    // Snow moves with its leaves. Rasterize each pair once per depth and
    // light change, keeping the wind, lean and two independent pivots live.
    @Suppress("DEPRECATION")
    private val foliage = BambooFoliage(RectF().apply {
        val box = RectF()
        for (i in sprays.indices) {
            sprays[i].computeBounds(box, true)
            union(box)
            snow.sprays[i].computeBounds(box, true)
            union(box)
        }
        inset(-4f, -4f)
    }, sprays, snow.sprays)
    private val grove = arrayOf(
        Grove(528f, 70f, 24f, 6f, 0), Grove(582f, 101f, 45f, 10f, 1),
        Grove(679f, 136f, 65f, 16f, 2), Grove(810f, 177f, 105f, 26f, 3),
        Grove(949f, 212f, 165f, 42f, 4)
    )
    // Allow for every variant on every page, including the smaller second
    // sprays. Density is constant across a swipe, independent of draw order.
    private val maxLeafDensity = sqrt(1_360_000 / grove.sumOf {
        it.length.toDouble() * it.length * foliage.leafArea(it.row > 1)
    }).toFloat()

    private fun depth(y: Float) = .24f + (y - 512f) * (.76f / 488f)
    private fun center(y: Float) = 1238f + bend + 43f * sin((y - 496f) * .014f)
    private fun half(y: Float): Float {
        val u = (y - 512f) / 488f
        return 13f + u * (65f + 64f * u)
    }
    private val treads = Array(3) { Path() }
    private val noses = Path()
    private val grout = Path()
    private val border = Path()
    private val undergrowth = Path()
    private val sunspots = Path()
    private val walkSpots = Path()
    private val field = Sprite(-350f, 490f, 2810f, 1010f, 600_000)
    private val winterPath = Sprite(960f, 500f, 1510f, 1010f)
    private val rays = Path()
    private class Detail(val x: Float, val y: Float, val size: Float, val index: Int)
    private val details = ArrayList<Detail>()
    private val rocks = Array(3) { Sprite(-1.2f, -1.2f, 1.2f, .2f) }
    private val stones by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-1.2f, -1.25f, 1.2f, .2f), count = 3, capacity = 64)
    }
    private val blossoms = Sprite(-1f, -2.05f, 1f, -.55f)
    private val stems = FloatArray(12)

    init {
        for (n in 0..14) {
            val y = -31f - n * 90f
            val r = 10.8f + y * .003f
            joints.addOval(-r, y, r, y + 6f, Path.Direction.CW)
            rings.addOval(-r, y - 1.8f, r, y + .9f, Path.Direction.CW)
            val side = if (n % 3 == 0) -1f else 1f
            snow.joints.moveTo(-r * side, y)
            snow.joints.quadTo(-.73f * r * side, y - 8f, .18f * r * side, y - 2f)
            snow.joints.quadTo(.73f * r * side, y - 3f, r * side, y + .4f)
            snow.joints.quadTo(0f, y - 1f, -.68f * r * side, y + 1f)
            snow.joints.quadTo(-r * side, y + 2f, -r * side, y)
        }
        for ((i, layer) in grove.withIndex()) {
            val lamp = if (i == 0) null else {
                val y = layer.y - 10f
                val dir = if (i % 2 == 0) -1f else 1f
                Lamp(center(y) + (half(y) + 12f + 7f * i) * dir, y, .14f + .25f * i)
            }
            for (dir in -1..1 step 2) {
                var x = layer.gap + noise(9f)
                while (x < 1880f) {
                    val px = 1230f + dir*x
                    val dy = noise(layer.spread)
                    val lean = if (x < layer.gap + 19f) .052f * dir else noise(.125f)
                    val diameter = layer.diameter * (1f + noise(.33f))
                    // Leave the lantern plinth clear. Put competing stems in
                    // the back of this row without changing their spacing.
                    val h = if (lamp != null && abs(px - lamp.x) < lamp.radius + diameter * .55f)
                        layer.y - 20f + dy / 6f else layer.y + dy
                    val alternate = layer.roots.size % (if (i < 3) 4 else 2) == 0
                    val stem = Stem(px, h, diameter, lean, .84f + noise(.11f) + i*.053f,
                        random.nextInt(120), layer.length, alternate)
                    layer.roots.add(stem)
                    snow.shadow(stem.x, stem.y, stem.diameter)
                    x += layer.spacing * (1f + noise(.52f))
                }
            }
            if (lamp != null) layer.roots.add(lamp)
            layer.roots.sortBy { it.y }
        }
        // In perspective the treads grow both wider and deeper towards the bottom.
        var y = 512f
        var index = 0
        while (y < 1000f) {
            val h = 4.1f + index * 1.46f + noise(.84f)
            val next = y + h
            val end = next - h * .19f
            val l = center(y) - half(y) + noise(1.9f)
            val r = center(y) + half(y) + noise(1.9f)
            val a = center(end) - half(end) + noise(2f)
            val b = center(end) + half(end) + noise(2f)
            snow.step(y, end, l, r, a, b)
            val lower = center(next)
            grout.moveTo(l-2f, y-.6f)
            grout.lineTo(r+2f, y-.6f)
            grout.lineTo(lower + half(next) + 3f, next+.6f)
            grout.lineTo(lower - half(next) - 3f, next+.6f)
            grout.close()
            val count = if (index < 5 || index % 4 == 0) 1 else if (index % 2 == 0) 3 else 2
            for (j in 0 until count) {
                val u = j.toFloat()/count
                val v = (j+1f)/count
                val slab = treads[random.nextInt(3)]
                slab.moveTo(l + (r-l)*u, y)
                slab.lineTo(l + (r-l)*v - .8f, y + .42f)
                slab.lineTo(a + (b-a)*v - 1.2f, end - noise(.8f))
                slab.lineTo(a + (b-a)*u, end)
                slab.close()
            }
            noses.moveTo(a, end)
            noses.lineTo(b, end)
            noses.lineTo(b - 2f, end + h*.046f)
            noses.lineTo(a, end + h*.063f)
            noses.close()
            for (dir in -1..1 step 2) {
                val x = lower + dir * (half(next) + 4f)
                val w = 3f + h * .25f
                border.addOval(x-w, next - .23f*h, x+w, next + .19f*h, Path.Direction.CW)
                border.addOval(x-w + dir*w, next - .46f*h, x+w + dir*w, next + .15f*h, Path.Direction.CW)
            }
            y = next
            index++
        }
        repeat(320) {
            val px = noise(1740f) + 1230f
            val py = 519f + random.nextFloat() * 490f
            val s = 3f + depth(py) * 19f
            if (abs(px - center(py)) > half(py) + s) {
                val size = s * (.53f + noise(.28f))
                val row = grove.firstOrNull { py <= it.front }
                val base = row?.clearBase(px, py, size) ?: py
                val edge = center(base)
                val space = half(base) + s
                val x = if (px < edge) minOf(px, edge - space) else maxOf(px, edge + space)
                undergrowth.addOval(x-s, base-s*.33f, x+s, base+s*.2f, Path.Direction.CW)
                details.add(Detail(x, base, size, details.size))
            }
            val w = s + noise(.85f*s)
            val spots = if (abs(px - center(py)) < half(py) + w + 90f) walkSpots else sunspots
            spots.addOval(px-w, py-s*.11f, px+w, py+s*.11f, Path.Direction.CW)
        }
        // Each plant keeps its seeded color, detail type and wind phase through the depth sort.
        details.sortBy { it.y }
        var next = 0
        for (layer in grove) {
            while (next < details.size && details[next].y <= layer.front) next++
            layer.detailEnd = next
        }
        for (x in 80..2900 step 371) {
            var u = x.toFloat() + noise(115f)
            repeat(4) { i ->
                val w = if (i == 0) 42f else 11f + noise(7f)
                rays.moveTo(u, -2f)
                rays.lineTo(u+w, -2f)
                rays.lineTo(u+w-344f, 814f)
                rays.lineTo(u-412f, 814f)
                rays.close()
                u += w + 13f + noise(8f)
            }
        }
    }

    fun draw(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val art = s.art
        c.withTranslation(-left - offset * depth(0f), 0f) {
            skew(-offset * .76f / 488f, 0f)
            // Cache the wide, low-detail floor before its changing perspective
            // transform. Keep the sharp step edges at native screen resolution.
            cache.draw(this, field, .6f, gpuOnly = true) { target ->
                target.drawRect(field.bounds.left, 512f, field.bounds.right, 1010f, floor)
                if (winter) snow.ground(target, art.trees == TreeStyle.BAMBOO)
                target.drawPath(undergrowth, if (winter) ink(snow.shade, 78) else ink(shade, 91))
                target.drawPath(sunspots, ink(sun, 49))
            }
            drawPath(grout, ink(mortar))
            for (i in treads.indices) drawPath(treads[i], ink(stone[i]))
            drawPath(noses, ink(glint, 192))
            if (winter) {
                cache.draw(this, winterPath, minOf(cache.scale, 1.24f), gpuOnly = true) { target ->
                    snow.walk(target, turf)
                }
            } else drawPath(border, ink(moss))
            drawPath(walkSpots, ink(sun, 49))
        }
        // The nearest detail has a radius of about 18 world units.
        val density = (cache.scale * 19f).coerceIn(10f, 62f)
        val batched = cache.accelerated && art.details.size == 1 && DetailStyle.ROCK in art.details &&
            stones.draw(c, cache, density, artwork = { target, i -> rock(target, i) }) {
                drawGrove(c, left, offset, width, t, s, trees, density, this)
            }
        if (!batched) drawGrove(c, left, offset, width, t, s, trees, density, null)
    }

    private fun drawGrove(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings,
                          trees: Botany, density: Float, batch: SpriteBatch?) {
        val art = s.art
        var first = 0
        for (row in grove.indices) {
            val layer = grove[row]
            if (art.details.isNotEmpty()) {
                groundDetails(c, left, offset, width, t, s, density, batch, first, layer.detailEnd)
                batch?.flush()
                first = layer.detailEnd
            }
            val texture = if (art.trees == TreeStyle.BAMBOO && cache.accelerated &&
                android.os.Build.VERSION.SDK_INT >= 29) leafTexture(layer, row) else null
            for (i in layer.roots.indices) {
                val pole = layer.roots[i]
                val x = pole.x - left - offset * depth(pole.y)
                if (pole is Lamp) {
                    // The lamp sits between the stalks at its own depth.
                    val raysHere = row == 1 && art.trees != TreeStyle.NONE
                    val lampHere = art.landmarks && x in -145f..width + 145f
                    if (texture != null && (raysHere || lampHere)) foliage.draw(c, texture)
                    if (raysHere) c.withTranslation(-left - offset * .32f + 4f * sin(t * .24f), 0f) {
                        drawPath(rays, shafts)
                    }
                    if (lampHere) lantern(c, x, pole.y, pole.size, t)
                } else if (pole is Stem) {
                    if (art.trees == TreeStyle.BAMBOO) {
                        if (x in -pole.reach..width + pole.reach) stalk(c, x, width, pole, layer, row, t, s.wind, texture)
                    } else if (art.trees != TreeStyle.NONE && pole.alternate && x in -310f..width+310f) {
                        val h = pole.diameter * 8f + 62f
                        trees.draw(c, art.trees, x, pole.y, h, t, s.wind, pole.variant, row < 2)
                    }
                }
            }
            if (texture != null) foliage.draw(c, texture)
        }
        if (art.details.isNotEmpty()) {
            groundDetails(c, left, offset, width, t, s, density, batch, first, details.size)
        }
    }

    private fun rock(c: Canvas, tone: Int) {
        c.drawOval(-1f, -1f, 1f, 0f, ink(stone[tone]))
        if (winter) {
            c.drawOval(-.96f, -1.16f, .91f, -.35f, ink(snow.blue))
            c.drawOval(-.97f, -1.18f, .79f, -.51f, ink(snow.powder))
        } else c.drawOval(-.7f, -1f, .2f, -.76f, ink(glint))
    }

    private fun groundDetails(c: Canvas, left: Float, offset: Float, width: Float, t: Float,
                              s: VistaSettings, density: Float, batch: SpriteBatch?, first: Int, end: Int) {
        for (slot in first until end) {
            val p = details[slot]
            val i = p.index
            val x = p.x - left - offset * depth(p.y)
            val limit = p.size * 1.03f + 2f
            if (x !in -limit..width + limit) continue
            if (batch != null) {
                batch.add(i % 3, x, p.y, p.size)
                continue
            }
            c.withTranslation(x, p.y) {
                scale(p.size, p.size)
                if (s.art.detailAt(i) == DetailStyle.ROCK) {
                    val tone = i % 3
                    cache.draw(this, rocks[tone], density) { target -> rock(target, tone) }
                } else {
                    // All three tips move together. Keep the roots anchored.
                    val shift = s.wind * .24f * sin(1.8f * t + i)
                    for (j in -1..1) {
                        val index = (j + 1) * 4
                        stems[index + 2] = .54f * j + shift
                        stems[index + 3] = if (j == 0) -1.6f else -1f
                    }
                    paint.strokeWidth = .098f
                    drawLines(stems, 0, stems.size, ink(turf))
                    translate(shift, 0f)
                    cache.draw(this, blossoms, density) { target ->
                        for (j in -1..1) {
                            val u = .54f * j
                            val v = if (j == 0) -1.6f else -1f
                            target.drawCircle(u, v, .24f, ink(if (j == -1) flower else glint))
                            target.drawCircle(u, v, .09f, ink(sun))
                        }
                    }
                }
            }
        }
    }

    private fun spray(c: Canvas, i: Int, color: Int, frost: Int) {
        c.drawPath(sprays[i], ink(color))
        if (winter) c.drawPath(snow.sprays[i], ink(frost))
    }

    private fun leafTexture(layer: Grove, row: Int): Paint? {
        val density = layer.length * minOf(maxLeafDensity, cache.scale * 1.16f)
        val sheet = layer.sheet
        val entry = cache.raster(sheet.sprite, density) { target ->
            for (i in sprays.indices) {
                target.withSave {
                    foliage.place(this, i, false)
                    spray(this, i, layer.leaf, snow.powder)
                }
                if (row > 1) target.withSave {
                    foliage.place(this, i, true)
                    spray(this, i, layer.green, snow.blue)
                }
            }
            if (row > 1) target.withSave {
                foliage.place(this, 4, true)
                spray(this, 1, turf, snow.powder)
            }
            sheet.raster(target, { culmArt(it, layer) }, { it.drawOval(-1.5f, -.2f, 1.5f, .2f, ink(shade, 104)) },
                { if (winter) rootSnow(it) })
        } ?: return null
        foliage.begin(entry, sheet.sprite)
        return cache.texture(entry)
    }

    private fun stalk(c: Canvas, x: Float, width: Float, p: Stem, layer: Grove, row: Int, t: Float,
                      wind: Float, texture: Paint?) {
        val sway = wind * sin(t * .9f + p.variant * .42f)
        val lean = p.lean + sway * .009f
        val w = p.diameter
        if (texture != null) foliage.reserve(c, texture)
        if (x + 2f * w >= -2f && x - w <= width + 2f) {
            if (texture != null) foliage.base(layer.sheet, x + .5f*w, p.y + .02f*w, 1.75f*w, .28f*w, false)
            else c.drawOval(x-w, p.y - .18f*w, x+2f*w, p.y + .22f*w, ink(shade, 104))
        }
        val top = x - lean * p.y
        val edge = .55f * w + 2f
        if (maxOf(x, top) >= -edge && minOf(x, top) <= width + edge) {
            if (texture != null) foliage.trunk(layer.sheet, x, p.y, w, p.pitch, lean)
            else c.withTranslation(x, p.y) {
                skew(lean, 0f)
                scale(w * .05f, p.pitch)
                culmArt(this, layer)
            }
        }
        // Branches spring from alternate nodes and respond more freely to the breeze.
        for (i in p.branches.indices) {
            val branch = p.branches[i]
            val root = x - lean * branch.height
            val y = p.y - branch.height
            if (root < -branch.right || root > width + branch.left || y < -106f * branch.reach) continue
            val angle = branch.angle + 4f * sway
            val second = (branch.spray + 1) % 4
            val sx = branch.facing * branch.reach
            if (texture != null) {
                foliage.add(branch.spray, false, root, y, sx, branch.reach, angle)
                // Horizontal mirroring reverses the secondary rotation.
                if (row > 1) foliage.add(second, true, root, y, sx * .75f, branch.reach * .68f,
                    angle - branch.facing * (23f + 4f * sway))
            } else c.withTranslation(root, y) {
                rotate(angle)
                scale(sx, branch.reach)
                spray(this, branch.spray, layer.leaf, snow.powder)
                if (row > 1) {
                    rotate(-23f - 4f*sway)
                    scale(.75f, .68f)
                    spray(this, second, layer.green, snow.blue)
                }
            }
        }
        val scale = .13f * row
        val roots = 185f * scale + 2f
        val visibleRoots = row > 1 && x in -roots..width + roots
        if (texture != null) {
            if (visibleRoots) {
                foliage.add(4, true, x, p.y + 3f, scale, scale, 0f)
                foliage.add(2, false, x, p.y + 3f, -scale, scale, 0f)
            }
            if (winter && visibleRoots) foliage.base(layer.sheet, x, p.y + 3f, 82f*scale, 19f*scale, true)
        } else if (visibleRoots) c.withTranslation(x, p.y + 3f) {
            scale(scale, scale)
            spray(this, 1, turf, snow.powder)
            scale(-1f, 1f)
            spray(this, 2, layer.leaf, snow.powder)
            scale(-1f, 1f)
            if (winter) rootSnow(this)
        }
    }

    private fun rootSnow(c: Canvas) {
        c.drawOval(-59f, -10f, 76f, 11f, ink(snow.blue))
        c.drawOval(-38f, -15f, 67f, 7f, ink(snow.powder))
    }

    private fun culmArt(c: Canvas, layer: Grove) {
        c.drawPath(culm, ink(layer.green))
        c.drawPath(stripe, ink(layer.lit, 191))
        c.drawPath(side, ink(layer.deep))
        c.drawPath(joints, ink(layer.deep))
        c.drawPath(rings, ink(layer.lit))
        if (winter) c.drawPath(snow.joints, ink(snow.powder))
    }

    private val cap = Path().apply {
        moveTo(-48f,-113f)
        quadTo(-24f,-111f,-8f,-137f)
        lineTo(8f,-137f)
        quadTo(24f,-111f,48f,-113f)
        lineTo(37f,-104f)
        lineTo(-37f,-104f)
        close()
    }
    private val plinth = poly(-30,0, -25,-11, -16,-13, -10,-19, -10,-52,
        -19,-59, -24,-65, 24,-65, 19,-59, 10,-52, 10,-19, 16,-13, 25,-11, 30,0)
    private val capMoss = poly(-43,-113, -29,-116, -11,-130, -8,-137,
        8,-137, 16,-127, 25,-118, 17,-120, 12,-117, 5,-122, -14,-118, -26,-112)

    private val lampBody = Sprite(-50f, -153f, 50f, 8f)
    private val winterLamp = Sprite(-55f, -158f, 55f, 9f)

    private fun lantern(c: Canvas, x: Float, y: Float, size: Float, t: Float) {
        c.withTranslation(x,y) {
            scale(size, size)
            val pulse = .94f + .04f * sin(3.9f*t + size) + .02f * sin(6.2f*t)
            if (dusk > 0f) withTranslation(0f,-2f) {
                scale(94f,24f)
                lightPool.alpha = (125 * pulse * dusk).toInt()
                drawCircle(0f,0f,1f,lightPool)
            }
            cache.draw(this, if (winter || cache.accelerated) winterLamp else lampBody, (cache.scale * 1.14f).coerceIn(.6f, 3.5f)) { target ->
                target.drawOval(-38f,-4f,42f,5f,ink(shade,139))
                target.drawPath(plinth,ink(stone[1]))
                target.drawRect(-10f,-52f,-4f,-16f,ink(glint))
                target.drawRect(-26f,-106f,26f,-65f,ink(mortar))
                target.drawRect(-21f,-101f,21f,-71f,ink(lamp))
                target.drawRect(-10f,-101f,-7f,-71f,ink(mortar))
                target.drawRect(7f,-101f,10f,-71f,paint)
                target.drawRect(-22f,-89f,22f,-86f,paint)
                target.drawRect(-31f,-71f,31f,-64f,ink(stone[1]))
                target.drawRect(-31f,-71f,31f,-68f,ink(glint))
                target.drawPath(cap,ink(stone[0]))
                if (!winter) target.drawPath(capMoss,ink(moss))
                target.drawRect(-39f,-109f,39f,-104f,ink(mortar))
                target.drawCircle(0f,-143f,8f,ink(stone[2]))
                target.drawCircle(-2f,-146f,3f,ink(glint))
                if (winter) {
                    target.drawPath(snow.cap, ink(snow.blue))
                    target.withTranslation(0f, -3f) { drawPath(snow.cap, ink(snow.powder)) }
                    target.drawOval(-9f,-155f,9f,-146f,ink(snow.powder))
                    target.drawOval(-33f,-74f,-21f,-68f,paint)
                    target.drawOval(21f,-73f,32f,-68f,paint)
                    target.drawOval(-39f,-9f,3f,4f,paint)
                    target.drawOval(9f,-6f,37f,5f,ink(snow.blue))
                }
            }
            if (dusk > 0f) {
                translate(0f,-86f)
                scale(105f,105f)
                lightPool.alpha = (193 * pulse * dusk).toInt()
                drawCircle(0f,0f,1f,lightPool)
            }
        }
    }
}
