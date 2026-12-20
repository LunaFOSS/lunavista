package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A spring walk under the cherries. The path, rails and roots share one ground plane. */
internal class Sakura(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x51c41)
    private fun vary(radius: Float) = (random.nextFloat() * 2f - 1f) * radius
    private val brush = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lawn = Paint()
    private val walk = Paint(Paint.ANTI_ALIAS_FLAG)
    private val halo = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f, 0xffffb25c.toInt(), 0x00ff7733, Shader.TileMode.CLAMP)
    }
    private var glow = 0f

    // The drawing order within each spray runs from shaded buds to the stamens.
    private enum class Tint(val night: Int, val low: Int, val noon: Int) {
        WOOD(0x130f29, 0x52263e, 0x573449),
        BARK(0x2c2046, 0x9f4756, 0x985465),
        RIM(0x725578, 0xffab79, 0xf7a08a),
        ROSE(0x582c62, 0xc64773, 0xe96e9c),
        PINK(0x794878, 0xf47088, 0xff9fbf),
        BLUSH(0x9e719c, 0xffa89e, 0xffc7d9),
        SILK(0xc49cbe, 0xffd6b3, 0xffe6ec),
        PEARL(0xe0d4f7, 0xfff0d0, 0xfffef9),
        PAPER(0xffda88, 0xffe397, 0xfff2cf),
        HEART(0x8a4068, 0xe75550, 0xf56486),
        GOLD(0xffc16e, 0xffc055, 0xffbd49),
        LACQUER(0xc92c58, 0xd33850, 0xcb2744),
        RED(0xff813e, 0xff8645, 0xff5e55),
        LEAF(0x102039, 0x4d4149, 0x2c8263),
        LIME(0x53677b, 0xffb25b, 0xe0f98a),
        SHADOW(0x100e2c, 0x70285c, 0x96558d),
        STONE(0x262548, 0x8d5971, 0x948296),
        EDGE(0x6d668c, 0xf8a788, 0xe5bcc4)
    }

    private val near = IntArray(Tint.entries.size)
    private val far = IntArray(near.size)
    private val filtered = Paint(Paint.FILTER_BITMAP_FLAG)
    private val misted = Paint(Paint.FILTER_BITMAP_FLAG)
    private fun paint(tint: Tint, alpha: Int = 255): Paint {
        brush.color = near[tint.ordinal] or (alpha shl 24)
        return brush
    }

    fun light(tone: Illumination) {
        val haze = tone(0x584e86, 0xffb797, 0xffedf5)
        // Match the distant palette while sharing the same orchard art across
        // all five depths. SRC_ATOP preserves the alpha of each blossom.
        misted.colorFilter = PorterDuffColorFilter(haze or (99 shl 24), PorterDuff.Mode.SRC_ATOP)
        for (tint in Tint.entries) {
            val color = tone(tint.night, tint.low, tint.noon)
            near[tint.ordinal] = color
            far[tint.ordinal] = mix(color, haze, .39f)
        }
        lawn.shader = linear(516f, 1000f, tone(0x444567, 0xfdb173, 0xe5f698),
            tone(0x192c49, 0x735069, 0x69b982))
        walk.shader = linear(525f, 1000f, tone(0x8982ae, 0xffdfab, 0xfff6d7),
            tone(0x493757, 0xe68986, 0xffb9c6))
        glow = (1f - tone.day * 1.38f).coerceAtLeast(0f)
    }

    // Merge all the petals of each shade into one cached path per crown.
    private class Eye(val x: Float, val y: Float, val radius: Float)
    private inner class Layer(val eyes: ArrayList<Eye>? = null) {
        private val paths = arrayOfNulls<Path>(near.size)
        operator fun get(tint: Tint): Path =
            paths[tint.ordinal] ?: Path().also { paths[tint.ordinal] = it }

        @Suppress("DEPRECATION")
        fun includeBounds(box: RectF) {
            val bounds = RectF()
            for (path in paths) {
                if (path == null) continue
                path.computeBounds(bounds, true)
                box.union(bounds)
            }
        }

        fun draw(c: Canvas, colors: IntArray, alpha: Int = 255, first: Int = 0, end: Int = paths.size) {
            for (i in first until end) {
                val path = paths[i] ?: continue
                brush.color = colors[i] or (alpha shl 24)
                c.drawPath(path, brush)
            }
        }
    }

    private fun Path.puff(x: Float, y: Float, rx: Float, ry: Float, lobes: Int) {
        val step = 6.283185f / lobes
        val angle = vary(3f)
        val first = 1f + vary(.12f)
        moveTo(x + rx * first * cos(angle), y + ry * first * sin(angle))
        for (i in 1..lobes) {
            val a = angle + step * i
            val j = if (i == lobes) first else 1f + vary(.12f)
            val k = 1.19f + vary(.17f)
            quadTo(x + rx * k * cos(a - step * .5f), y + ry * k * sin(a - step * .5f),
                x + rx * j * cos(a), y + ry * j * sin(a))
        }
        close()
    }

    // Five cleft petals, a carmine eye and a dusting of gold.
    private fun Layer.flower(x: Float, y: Float, r: Float, color: Tint) {
        val start = vary(3f)
        val petals = this[color]
        for (i in 0..4) {
            val a = start + 1.256637f * i
            val u = r * cos(a)
            val v = r * sin(a)
            petals.moveTo(x, y)
            petals.cubicTo(x + v * .38f, y - u * .38f, x + u + v * .55f, y + v - u * .55f,
                x + u + v * .11f, y + v - u * .11f)
            petals.lineTo(x + u * .83f, y + v * .83f)
            petals.lineTo(x + u - v * .11f, y + v + u * .11f)
            petals.cubicTo(x + u - v * .55f, y + v + u * .55f, x - v * .38f, y + u * .38f, x, y)
            petals.close()
        }
        this[Tint.HEART].addCircle(x, y, r * .25f, Path.Direction.CW)
        this[Tint.GOLD].addCircle(x, y, r * .11f, Path.Direction.CW)
        eyes?.add(Eye(x, y, r * .25f))
    }

    private fun Layer.spray(x: Float, y: Float, r: Float, pale: Boolean, close: Boolean) {
        this[if (pale) Tint.PINK else Tint.ROSE].puff(x, y, r, r * .62f, 15)
        for (i in 0..8) {
            val a = i * .69813f
            val u = x + r * .68f * cos(a)
            val v = y + r * (.42f * sin(a) - .14f)
            val w = r * (.43f + vary(.12f))
            this[if (pale) Tint.BLUSH else Tint.PINK].puff(u, v, w, w * .82f, 9)
        }
        for (i in 0..5) {
            val u = x + r * (i * .28f - .7f)
            val v = y + r * (vary(.12f) - .29f)
            val w = r * (.42f + vary(.12f))
            this[if (pale) Tint.SILK else Tint.BLUSH].puff(u, v, w, w * .78f, 10)
            this[if (pale) Tint.PEARL else Tint.SILK].puff(u + w * .1f, v - w * .4f, w * .73f, w * .46f, 8)
        }
        if (!close) return
        repeat(31) {
            val u = vary(1.08f)
            val v = vary(.69f) * sqrt((1.19f - u * u).coerceAtLeast(0f))
            val tint = if (it % 3 == 0) Tint.BLUSH else Tint.PEARL
            this[tint].addCircle(x + u * r, y + v * r, r * (.034f + vary(.021f)), Path.Direction.CW)
        }
        for (i in 0..3) {
            val u = x + r * (i * .49f - .75f + vary(.13f))
            val v = y + r * (.42f + vary(.28f))
            flower(u, v, r * (.147f + vary(.064f)), if (i == 1) Tint.SILK else Tint.PEARL)
        }
    }

    // Tapered Bézier ribbons give even the oldest, twisting limbs a slender sunlit edge.
    private fun Layer.bough(w: Float, tip: Float, vararg xy: Int, grounded: Boolean = false) {
        val n = if (w < 5f) 6 else 18
        val points = FloatArray((n + 1) * 4)
        for (i in 0..n) {
            val u = i.toFloat() / n
            val v = 1f - u
            fun point(j: Int) = v*v*v*xy[j] + 3*v*v*u*xy[j+2] + 3*v*u*u*xy[j+4] + u*u*u*xy[j+6]
            fun tangent(j: Int) = v*v*(xy[j+2]-xy[j]) + 2*v*u*(xy[j+4]-xy[j+2]) + u*u*(xy[j+6]-xy[j+4])
            val dx = tangent(0)
            val dy = tangent(1)
            val scale = (w * v + tip * u) / sqrt(dx*dx + dy*dy).coerceAtLeast(.01f)
            points[4*i] = point(0)
            points[4*i+1] = point(1)
            points[4*i+2] = -dy * scale
            points[4*i+3] = dx * scale
        }
        // The orchard trunks meet level ground even when the trunk leans.
        if (grounded) {
            points[2] = w * 1.28f
            points[3] = 0f
        }
        fun band(tint: Tint, lo: Float, hi: Float) {
            val path = this[tint]
            for (i in 0..n) {
                val j = 4*i
                val x = points[j] + lo * points[j+2]
                val y = points[j+1] + lo * points[j+3]
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (i in n downTo 0) {
                val j = 4*i
                path.lineTo(points[j] + hi * points[j+2], points[j+1] + hi * points[j+3])
            }
            if (grounded) path.quadTo(w * (lo + hi) * .64f, 2f, points[0] + lo * points[2], points[1])
            path.close()
        }
        band(Tint.WOOD, -1f, 1f)
        if (w >= 5f) band(Tint.BARK, .18f, 1f)
        if (w >= 10f) band(Tint.RIM, .83f, 1f)
    }

    // The framing trees are close enough to see the roots spread along the
    // ground. Keep the trunk and its flared foot in one continuous silhouette.
    private fun Layer.trunk() {
        this[Tint.WOOD].apply {
            moveTo(-66f, 1f)
            cubicTo(-17f, -15f, 3f, -41f, 0f, -106f)
            cubicTo(-4f, -199f, -58f, -290f, -16f, -433f)
            lineTo(20f, -421f)
            cubicTo(-19f, -296f, 55f, -186f, 59f, -92f)
            cubicTo(61f, -47f, 31f, -19f, 68f, -3f)
            quadTo(60f, 0f, 42f, -3f)
            cubicTo(32f, -5f, 31f, -2f, 46f, 7f)
            cubicTo(27f, 7f, 23f, 1f, 13f, 2f)
            cubicTo(1f, 3f, -4f, 11f, -20f, 10f)
            quadTo(-10f, 4f, -9f, -2f)
            cubicTo(-17f, -8f, -41f, 4f, -66f, 1f)
            close()
        }
        this[Tint.BARK].apply {
            moveTo(-20f, 10f)
            cubicTo(10f, -18f, 35f, -48f, 34f, -103f)
            cubicTo(32f, -194f, -35f, -298f, 5f, -426f)
            lineTo(20f, -421f)
            cubicTo(-19f, -296f, 55f, -186f, 59f, -92f)
            cubicTo(61f, -47f, 31f, -19f, 68f, -3f)
            cubicTo(37f, -7f, 38f, -16f, 40f, -33f)
            quadTo(27f, -7f, 46f, 7f)
            quadTo(26f, 4f, 20f, -16f)
            cubicTo(11f, -11f, -1f, 9f, -20f, 10f)
            close()
        }
        this[Tint.RIM].apply {
            moveTo(17f, -422f)
            lineTo(20f, -421f)
            cubicTo(-19f, -296f, 55f, -186f, 59f, -92f)
            cubicTo(61f, -47f, 31f, -19f, 68f, -3f)
            cubicTo(22f, -16f, 55f, -52f, 54f, -92f)
            cubicTo(51f, -184f, -23f, -298f, 17f, -422f)
            close()
        }
    }

    private val centers = SpriteBatch(RectF(-1.12f, -1.12f, 1.12f, 1.12f), count = 1, capacity = 64)

    private inner class Cherry(private val archTop: Float? = null) {
        val back = Layer()
        val wood = Layer()
        val flowers = Layer(if (archTop != null) ArrayList() else null)

        // Measure the seeded outlines once. During a swipe only the translated
        // roots and the rotation of the crowns change. Keep fine boughs on the
        // nearest trees in vector form, even on high-density displays.
        private fun sprite(first: Layer, second: Layer? = null): Sprite {
            val box = RectF()
            first.includeBounds(box)
            second?.includeBounds(box)
            box.inset(-3f, -3f)
            // Only the tops of the two framing trees can reach past the sky.
            // Keep 12 extra units for the full wind arc and texture filtering.
            if (archTop != null) box.top = maxOf(box.top, archTop - 12f)
            return Sprite(box.left, box.top, box.right, box.bottom, maxPixels = 760_000)
        }
        private val trunk by lazy(LazyThreadSafetyMode.NONE) { sprite(back, wood) }
        private val canopy by lazy(LazyThreadSafetyMode.NONE) { sprite(flowers) }
        private val trunkDensity by lazy(LazyThreadSafetyMode.NONE) { density(trunk, 118_000f) }
        private val canopyDensity by lazy(LazyThreadSafetyMode.NONE) {
            density(canopy, if (archTop != null) 745_000f else 152_000f)
        }

        private fun density(sprite: Sprite, pixels: Float): Float {
            val box = sprite.bounds
            return sqrt(pixels / (box.width() * box.height()))
        }

        private var base: SpriteCache.Entry? = null
        private var crown: SpriteCache.Entry? = null

        fun prepare() {
            if (archTop == null) {
                base = cache.raster(trunk, minOf(cache.scale * 1.45f, trunkDensity)) { target ->
                    back.draw(target, near)
                    wood.draw(target, near)
                }
            }
            val density = minOf(cache.scale * (if (archTop != null) 1f else 2f), canopyDensity)
            crown = cache.raster(canopy, density) {
                flowers.draw(it, near, end = Tint.HEART.ordinal)
            }
        }

        fun release() {
            base = null
            crown = null
        }

        fun draw(c: Canvas, height: Float, distant: Boolean, wind: Float, t: Float) {
            // The caller already saves and restores around each root. Rotate
            // in place for the last layer instead of adding a second save.
            val angle = wind * .56f * sin(t * 1.31f)
            if (cache.accelerated && cache.scale > 1f) {
                val palette = if (distant) far else near
                val filter = if (distant) misted else filtered
                val stem = base
                if (height < 350f && stem != null) c.drawBitmap(stem.bitmap, null, trunk.bounds, filter)
                else {
                    back.draw(c, palette)
                    wood.draw(c, palette)
                }
                if (angle != 0f) c.rotate(angle)
                val bloom = crown
                if (bloom != null) {
                    c.drawBitmap(bloom.bitmap, null, canopy.bounds, filter)
                    details(c)
                } else flowers.draw(c, palette)
            } else if (distant) {
                // The tallest distant tree projects at 158 * 1.14 / 220 of world scale.
                val density = (cache.scale * .82f).coerceIn(.5f, 2.2f)
                cache.draw(c, trunk, density, gpuOnly = cache.scale > 1f) { target ->
                    back.draw(target, far)
                    wood.draw(target, far)
                }
                if (angle != 0f) c.rotate(angle)
                cache.draw(c, canopy, density, gpuOnly = cache.scale > 1f) { target -> flowers.draw(target, far) }
            } else {
                back.draw(c, near)
                wood.draw(c, near)
                if (angle != 0f) c.rotate(angle)
                flowers.draw(c, near)
            }
        }

        // Draw the tiny colored centers at full screen resolution on top of
        // the cached crown. They share its rotation even at full wind.
        private fun details(c: Canvas) {
            val eyes = flowers.eyes ?: return
            if (!centers.draw(c, cache, 14f, artwork = { target, _ ->
                target.drawCircle(0f, 0f, 1f, paint(Tint.HEART))
                target.drawCircle(0f, 0f, .44f, paint(Tint.GOLD))
            }) {
                for (i in eyes.indices) {
                    val eye = eyes[i]
                    add(0, eye.x, eye.y, eye.radius)
                }
            }) flowers.draw(c, near, first = Tint.HEART.ordinal)
        }
    }

    // A pair of long boughs frame the sky. Coordinates are measured from the left root,
    // with the second tree reflected and shortened so the twigs never meet symmetrically.
    private fun archY(k: Int) = if (k == 0) 871f else 891f
    private fun archHeight(k: Int) = if (k == 0) 866f else 841f
    private val arches = Array(2) { k ->
        Cherry(archTop = -archY(k) * 866f / archHeight(k)).apply {
            back.spray(-42f, -569f, 124f, false, false)
            back.spray(18f, -761f, 155f, true, false)
            back.spray(128f, -856f, 127f, k == 0, false)
            wood.apply {
                trunk()
                bough(22f, 5f, 0,-413, 32,-548, -52,-679, 76,-866)
                bough(17f, 2f, 10,-513, 97,-621, 16,-730, 239,-807)
                bough(9f, .5f, 73,-694, 139,-697, 117,-744, 212,-742)
                bough(4f, .2f, 128,-720, 159,-699, 176,-727, 210,-710)
                bough(11f, 1f, 19,-289, 27,-394, 106,-362, 111,-525)
                bough(6f, .5f, 75,-406, 113,-430, 129,-414, 163,-475)
                bough(4f, .3f, 105,-438, 93,-473, 55,-507, 69,-552)
                bough(12f, 1f, 10,-393, -124,-480, -63,-595, -197,-678)
                bough(6f, .4f, -45,-462, -118,-481, -161,-432, -224,-523)
                bough(9f, .2f, -1,-610, -44,-656, -106,-646, -140,-795)
                bough(4f, .1f, 104,-661, 152,-696, 120,-629, 172,-642)
                bough(1.8f, .1f, 143,-650, 151,-629, 143,-617, 159,-600)
            }
            flowers.apply {
                spray(-125f, -502f, 84f, false, true)
                spray(-154f, -705f, 124f, true, true)
                spray(51f, -516f, 61f, true, true)
                spray(109f, -483f, 42f, false, true)
                spray(129f, -441f, 32f, true, true)
                spray(31f, -663f, 80f, false, true)
                spray(108f, -671f, 44f, true, true)
                spray(2f, -823f, 126f, true, true)
                spray(118f, -789f, 81f, false, true)
                spray(218f, -837f, 98f, true, true)
                spray(192f, -753f, 43f, k == 1, true)
                for (i in 0..5) {
                    flower(143f + i * 5f + vary(5f), -650f + vary(10f), 7.5f + vary(2f), Tint.PEARL)
                    flower(157f + i * 10f + vary(4f), -717f + vary(9f), 9f + vary(3f), Tint.SILK)
                }
                flower(158f, -601f, 10f, Tint.PEARL)
                flower(149f, -622f, 6f, Tint.SILK)
            }
        }
    }

    private val orchard = Array(4) { k ->
        Cherry().apply {
            val pale = k % 2 == 0
            wood.apply {
                bough(12f, 2f, 0,0, 18,-62, -24,-113, 17,-186, grounded = true)
                bough(6f, .5f, 2,-55, -13,-107, -78,-93, -74,-154)
                bough(5f, .4f, 0,-79, 16,-106, 60,-88, 75,-142)
                bough(3f, .1f, 30,-99, 37,-113, 22,-132, 41,-154)
            }
            back.spray(-3f, -141f, 77f, false, false)
            flowers.spray(-61f, -132f + vary(12f), 49f, pale, false)
            flowers.spray(58f, -126f + vary(11f), 43f, !pale, false)
            flowers.spray(11f + vary(13f), -175f, 59f, pale, false)
        }
    }

    private val cherries = orchard + arches
    private val parallax = .00068f
    private fun depth(y: Float) = .168f + (y - 512f) * parallax
    private fun center(y: Float) = 29f * sin((y - 540f) * .0185f)
    private fun radius(y: Float): Float {
        val z = (y - 530f) / 470f
        return 6f + z * (49f + z * 88f)
    }

    private fun ribbon(width: Float) = Path().apply {
        moveTo(center(530f), 530f)
        for (y in 530..1010 step 3) lineTo(center(y.toFloat()) - width * radius(y.toFloat()), y.toFloat())
        for (y in 1010 downTo 530 step 3) lineTo(center(y.toFloat()) + width * radius(y.toFloat()), y.toFloat())
        close()
    }
    private val walkEdge = ribbon(1.08f)
    private val pavement = ribbon(1f)
    private val dapple = Path()
    private val fallen = Layer()
    private val slopes = Layer()
    private var lawnWidth = 0f
    private lateinit var lawnStrip: Sprite
    private var lawnDensity = 1f

    // Every object rests on the same ground plane. Its contact point fixes
    // both its parallax and its position in the painter's order for every pan.
    private sealed class Anchor(val y: Float)
    private class Root(val x: Float, y: Float, val h: Float, val variant: Int, val arch: Boolean) : Anchor(y)
    private class Tuft(val x: Float, y: Float, val size: Float, val angle: Float, val index: Int = -1) : Anchor(y)
    private inner class Posts(val index: Int, y: Float) : Anchor(y) {
        val size = .105f + (y - 530f) * .00253f
        val middle = center(y)
        val span = radius(y) + size * 35f
        val lamp = index == 2 || index == 5 || index == 8
        fun x(side: Int) = middle + side * span
    }
    private val posts = floatArrayOf(550f, 562f, 578f, 599f, 627f, 666f, 720f, 797f, 901f, 1045f)
        .mapIndexed { i, y -> Posts(i, y) }
    private val anchors = ArrayList<Anchor>()

    // The rails are straight chords between the posts, while the path curves.
    // Reserve a little room outside that actual line for leaves and rocks.
    private fun outsideFence(x: Float, y: Float, size: Float): Float {
        val i = posts.indexOfFirst { it.y >= y }
        if (i <= 0) return x
        val a = posts[i - 1]
        val b = posts[i]
        val side = if (x < center(y)) -1 else 1
        val rail = a.x(side) + (b.x(side) - a.x(side)) * (y - a.y) / (b.y - a.y)
        val inset = 18f * size + 5f * b.size - side * (x - rail)
        // Scatter crowded plants beyond the rail instead of lining them up.
        return if (inset > 0f) x + side * inset * 1.48f else x
    }

    // Test the full horizontal sweep once, in world space. A plant in front
    // must clear the root flare, including at the far ends of the panorama.
    private fun place(roots: List<Root>, tuft: Tuft, index: Int): Tuft {
        val size = tuft.size
        val bloom = 43f * size
        var y = tuft.y
        // Even behind a lamp, a stem ending exactly at its crossbar looks
        // planted on the wood. Allow for the whole sweep past either post.
        for (row in posts) {
            if (!row.lamp) continue
            val top = row.y - 194f * row.size
            if (y < top - 6f || y > top + 16f * row.size) continue
            val shift = abs(row.y - y) * parallax * WORLD * .5f
            if (abs(abs(tuft.x - row.middle) - row.span) < 45f * row.size + shift) {
                y += bloom + 18f * row.size
            }
        }
        var x = outsideFence(tuft.x, y, size)
        for (root in roots) {
            val gap = y - root.y
            val foot = root.h * .013f
            if (gap < -foot || gap > foot + bloom) continue
            val shift = abs(gap) * parallax * WORLD * .5f
            if (abs(x - root.x) > root.h * .085f + 29f * size + shift) continue
            // Set the clump on the nearer bank with space for a full bloom.
            y = root.y + foot + bloom + 3f + .36f * maxOf(0f, gap)
            x = outsideFence(tuft.x, y, size)
        }
        return Tuft(x, y, size, tuft.angle, index)
    }

    init {
        val roots = ArrayList<Root>()
        for (side in -1..1 step 2) {
            for (i in 0..33) {
                val y = 528f + i * 13f + vary(7f)
                val x = center(y) + side * (radius(y) + vary(37f) + 28f)
                val w = 26f + i * 3.5f
                dapple.moveTo(x - w, y + 5f)
                dapple.quadTo(x + 12f, y - 3f - i, x + w, y - 5f)
                dapple.quadTo(x - 22f, y + 4f + i * .65f, x - w, y + 5f)
            }
            for (row in 0..4) {
                val height = when (row) {
                    0 -> 78f
                    1 -> 158f
                    2 -> 278f
                    3 -> 436f
                    else -> 593f
                }
                val y = 524f + row * (44f + row * 11f)
                for (i in 0..(1790f / (height * .79f)).toInt()) {
                    val x = side * (height * (.58f + i * .79f) + vary(height * .08f))
                    if (row == 4 && i == 0) continue
                    roots.add(Root(x, y + vary(height * .036f), height + vary(height * .14f),
                        random.nextInt(24), false))
                }
            }
            val k = if (side == -1) 0 else 1
            roots.add(Root(side * (242f + vary(7f)), archY(k), archHeight(k), k, true))
        }
        anchors.addAll(roots)
        anchors.addAll(posts)
        for (i in 0..240) {
            val x = vary(1670f)
            val y = 766f + vary(245f)
            val z = (y - 500f) / 500f
            slopes[if (i % 3 == 0) Tint.LEAF else Tint.LIME]
                .puff(x, y, 58f + vary(28f) + z * 67f, 4f + z * 21f, 10)
        }
        // Small drifts gather by the verge. A few petals blow across the middle of the walk.
        repeat(670) {
            val z = random.nextFloat()
            val y = 530f + z * 480f
            val gap = if (it % 3 == 0) vary(1.1f) else (if (it % 2 == 0) 1f else -1f) + vary(.28f)
            val x = center(y) + radius(y) * gap
            val r = (.46f + z * 3.4f) * (1f + vary(.51f))
            val h = r * (.45f + vary(.23f))
            val tilt = vary(.56f) * r
            val color = when (it % 6) {
                0 -> Tint.ROSE
                1 -> Tint.PINK
                else -> Tint.PEARL
            }
            fallen[color].apply {
                moveTo(x - r, y - tilt)
                cubicTo(x - r, y - h - tilt, x + r, y - h + tilt, x + r, y + tilt)
                quadTo(x, y + h * 1.35f, x - r, y - tilt)
            }
        }
        val tufts = ArrayList<Tuft>()
        for (i in 0..54) {
            val x = (i - 27) * 60f + vary(27f)
            for (j in 0..6) {
                val y = if (j < 4) 970f + vary(56f) else 797f + vary(99f)
                val px = x + vary(43f)
                if (abs(px - center(y)) > radius(y) + 12f) {
                    val size = (.92f + vary(.35f)) * (y - 460f) / 520f
                    tufts.add(Tuft(px, y, size, vary(23f)))
                }
            }
        }
        // Set color and detail type before moving clumps so one placement cannot reshuffle its neighbors.
        tufts.sortBy { it.y }
        for (i in tufts.indices) anchors.add(place(roots, tufts[i], i))
        anchors.sortBy { it.y }
    }

    // The lawn, path and shadows are stationary on the same sheared plane.
    // Cover their full pan range once, including the most distant home pages.
    // Leave the much finer fallen petals separate at display resolution.
    private fun ground(width: Float, trees: TreeStyle): SpriteCache.Entry? {
        if (!cache.accelerated || cache.scale <= 1f || trees != TreeStyle.BLOSSOM) return null
        if (width != lawnWidth) {
            lawnWidth = width
            val half = width * .5f + maxOf(WORLD - width, 320f) * .5f * depth(1002f) + 6f
            lawnStrip = Sprite(-half, 512f, half, 1002f)
            val bounds = lawnStrip.bounds
            lawnDensity = minOf(2040f / bounds.width(), sqrt(440_000f / (bounds.width() * bounds.height())))
        }
        return cache.raster(lawnStrip, lawnDensity) { target ->
            target.drawRect(lawnStrip.bounds, lawn)
            drawGround(target, trees)
        }
    }

    private fun drawGround(c: Canvas, trees: TreeStyle) {
        slopes.draw(c, near, 65)
        c.drawPath(walkEdge, paint(Tint.EDGE))
        c.drawPath(pavement, walk)
        if (trees != TreeStyle.NONE) c.drawPath(dapple, paint(Tint.SHADOW, 37))
    }

    fun draw(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val art = s.art
        val origin = left - WORLD * .5f
        val strip = ground(width, art.trees)
        if (strip == null) c.drawRect(0f, 512f, width, 1001f, lawn)
        c.withTranslation(-origin - offset * depth(0f), 0f) {
            skew(-offset * parallax, 0f)
            if (strip != null) drawBitmap(strip.bitmap, null, lawnStrip.bounds, filtered)
            else drawGround(this, art.trees)
            if (art.trees == TreeStyle.BLOSSOM) fallen.draw(this, near, 222)
        }

        if (art.trees == TreeStyle.BLOSSOM && cache.accelerated && cache.scale > 1f) {
            // Resolve all four orchard variants and both arches, including offscreen trees.
            // This keeps first-time rasterization out of swipes while the cache staggers lighting updates.
            try {
                for (tree in cherries) tree.prepare()
                drawAnchors(c, origin, offset, width, t, s, trees)
            } finally {
                // Only the shared, bounded cache should retain a bitmap.
                for (tree in cherries) tree.release()
            }
        } else drawAnchors(c, origin, offset, width, t, s, trees)
    }

    private fun drawAnchors(c: Canvas, origin: Float, offset: Float, width: Float, t: Float,
                            s: VistaSettings, trees: Botany) {
        val density = (cache.scale * 1.4f).coerceIn(.75f, 4f)
        if (s.art.details.isNotEmpty() && planting.draw(c, cache, density, ::groundCover) {
            drawRows(c, origin, offset, width, t, s, trees, density, this)
        }) return
        drawRows(c, origin, offset, width, t, s, trees, density, null)
    }

    private fun drawRows(c: Canvas, origin: Float, offset: Float, width: Float, t: Float,
                         s: VistaSettings, trees: Botany, density: Float, batch: SpriteBatch?) {
        val art = s.art
        val hasTrees = art.trees != TreeStyle.NONE
        val hasDetails = art.details.isNotEmpty()
        // Preserve the seeded flower colors and wind phases when an object is
        // hidden or disabled. Only break a batch at an intervening object.
        var treeIndex = 0
        for (i in anchors.indices) {
            val item = anchors[i]
            val y = item.y
            when (item) {
                is Tuft -> {
                    if (!hasDetails) continue
                    val x = item.x - origin - offset * depth(y)
                    if (x < -40f || x > width + 40f) continue
                    plant(c, x, item, t, s, density, batch)
                }
                is Root -> {
                    val j = treeIndex++
                    if (!hasTrees) continue
                    val x = item.x - origin - offset * depth(y)
                    val h = item.h
                    val reach = if (art.trees != TreeStyle.BLOSSOM) h else if (item.arch) h * .42f else h * .62f
                    if (x < -reach || x > width + reach) continue
                    batch?.flush()
                    c.drawOval(x - h * .091f, y - h * .009f, x + h * .084f, y + h * .013f, paint(Tint.SHADOW, 91))
                    val variant = item.variant
                    if (art.trees == TreeStyle.BLOSSOM) {
                        c.withTranslation(x, y) {
                            val scale = h / (if (item.arch) 866f else 220f)
                            scale(if (variant % 2 == 1) -scale else scale, scale)
                            val tree = if (item.arch) arches[variant] else orchard[variant % orchard.size]
                            tree.draw(this, h, y < 645f, s.wind, t + j * .67f)
                        }
                    } else {
                        trees.draw(c, art.trees, x, y, if (item.arch) h * .68f else h, t, s.wind, variant, y < 645f)
                    }
                }
                is Posts -> if (art.landmarks) {
                    batch?.flush()
                    rails(c, item, origin, offset, width, t, s.wind)
                }
            }
        }
    }

    private val shortPost = Sprite(-14f, -61f, 11f, 7f)
    private val lampPost = Sprite(-16f, -199f, 45f, 7f)
    private val paperLantern = Sprite(-18f, -4f, 18f, 75f)
    private val railPair = FloatArray(8)

    private fun rails(c: Canvas, row: Posts, origin: Float, offset: Float, width: Float, t: Float, wind: Float) {
        val i = row.index
        val y = row.y
        val size = row.size
        val lamp = row.lamp
        val density = (cache.scale * (if (lamp) 1.12f else 1.46f)).coerceIn(.75f, 4f)
        for (side in -1..1 step 2) {
            val x = row.x(side) - origin - offset * depth(y)
            if (i > 0) {
                val last = posts[i - 1]
                val lastX = last.x(side) - origin - offset * depth(last.y)
                if (minOf(x, lastX) < width + 5f && maxOf(x, lastX) > -5f) {
                    railPair[0] = lastX
                    railPair[2] = x
                    railPair[4] = lastX
                    railPair[6] = x
                    for (rim in 0..1) {
                        val h = 18f + rim * 2f
                        railPair[1] = last.y - last.size * h
                        railPair[3] = y - size * h
                        railPair[5] = last.y - last.size * (h + 26f)
                        railPair[7] = y - size * (h + 26f)
                        brush.strokeWidth = size * (if (rim == 0) 5f else 1.6f)
                        c.drawLines(railPair, 0, 8, paint(if (rim == 0) Tint.WOOD else Tint.RIM))
                    }
                }
            }
            val reach = if (lamp) 100f else size * 14f + 3f
            if (x < -reach || x > width + reach) continue
            c.withTranslation(x, y) {
                scale(-side * size, size)
                cache.draw(this, if (lamp) lampPost else shortPost, density) { target -> post(target, lamp) }
                if (lamp) {
                    translate(31f, -178f)
                    if (wind != 0f) rotate(wind * (5.3f + 9f * sin(t * 1.83f + side * i)))
                    lantern(this, t + side * i, density)
                }
            }
        }
    }

    private fun post(c: Canvas, lamp: Boolean) {
        val top = if (lamp) -194f else -56f
        c.drawOval(-10f, -2f, 7f, 3f, paint(Tint.SHADOW, 116))
        c.drawRect(-5f, top, 5f, 1f, paint(Tint.WOOD))
        c.drawRect(1f, top, 4f, 1f, paint(Tint.BARK))
        c.drawOval(-5f, top - 1f, 5f, top + 2f, paint(Tint.RIM))
        for (j in 0..1) {
            val h = -21f - j * 26f
            c.drawRect(-5.7f, h, 5.7f, h + 5f, paint(Tint.BARK))
            c.drawRect(-5.7f, h, 5.7f, h + 1.4f, paint(Tint.RIM))
        }
        if (lamp) {
            brush.strokeWidth = 4f
            c.drawLine(2f, -159f, 20f, -180f, paint(Tint.WOOD))
            c.drawRect(-12f, -184f, 41f, -178f, paint(Tint.WOOD))
            c.drawRect(-12f, -185f, 41f, -183f, paint(Tint.RIM))
        }
    }

    private fun lantern(c: Canvas, t: Float, density: Float) {
        if (glow > 0f) c.withTranslation(0f, 38f) {
            scale(72f, 72f)
            halo.alpha = ((166f + 8f * sin(t * 2.3f)) * glow).toInt()
            drawCircle(0f, 0f, 1f, halo)
        }
        cache.draw(c, paperLantern, density) { target -> lanternBody(target) }
    }

    private fun lanternBody(c: Canvas) {
        c.drawRect(-1f, -1f, 1f, 19f, paint(Tint.WOOD))
        c.drawOval(-15f, 15f, 15f, 59f, paint(Tint.LACQUER))
        c.drawOval(-12f, 16f, 12f, 58f, paint(Tint.RED))
        c.drawOval(-8f, 17f, 8f, 57f, paint(Tint.PAPER, (88 + 167 * glow).toInt()))
        brush.strokeWidth = 1f
        for (i in -3..3) {
            val half = 14.8f * sqrt(1f - i*i*.052f)
            c.drawLine(-half, 37f + 5f*i, half, 37f + 5f*i, paint(Tint.LACQUER, 117))
        }
        c.drawRoundRect(-9f, 14f, 9f, 18f, 1f, 1f, paint(Tint.WOOD))
        c.drawRoundRect(-9f, 56f, 9f, 60f, 1f, 1f, paint(Tint.WOOD))
        c.drawRect(-2f, 60f, 2f, 72f, paint(Tint.LACQUER))
        c.drawCircle(0f, 62f, 2.4f, paint(Tint.GOLD))
        c.drawRect(-.6f, 65f, .6f, 72f, paint(Tint.RED))
    }

    private val daisy = Array(3) { i ->
        Layer().apply {
            this[Tint.LEAF].apply {
                addRect(-1f, -35f, 1f, 0f, Path.Direction.CW)
                moveTo(0f, 0f)
                quadTo(-11f, -8f, -15f, -26f)
                quadTo(-5f, -22f, 0f, -7f)
                quadTo(3f, -23f, 17f, -19f)
                quadTo(8f, -4f, 0f, 0f)
            }
            flower(0f, -35f, 8f, when (i) {
                0 -> Tint.PINK
                1 -> Tint.PEARL
                else -> Tint.PAPER
            })
        }
    }
    private val daisySprites = Array(daisy.size) { Sprite(-18f, -47f, 20f, 3f) }
    private val stone = Layer().apply {
        this[Tint.STONE].apply {
            moveTo(-18f, 0f)
            lineTo(-11f, -13f)
            lineTo(1f, -17f)
            lineTo(12f, -14f)
            lineTo(18f, 0f)
        }
        this[Tint.EDGE].apply {
            moveTo(-11f, -13f)
            lineTo(1f, -17f)
            lineTo(12f, -14f)
            lineTo(5f, -10f)
        }
    }

    private val planting = SpriteBatch(RectF(-22f, -47f, 28f, 7f), count = 4)

    private fun groundCover(c: Canvas, index: Int) {
        if (index == daisy.size) {
            c.drawOval(-19f, -3f, 25f, 4f, paint(Tint.SHADOW, 109))
            stone.draw(c, near)
        } else daisy[index].draw(c, near)
    }

    private fun plant(c: Canvas, x: Float, p: Tuft, t: Float,
                      s: VistaSettings, density: Float, batch: SpriteBatch?) {
        val i = p.index
        val flower = s.art.detailAt(i) == DetailStyle.MEADOW
        if (!flower && i % 3 != 0) return
        val index = if (flower) i % daisy.size else daisy.size
        val angle = if (flower) p.angle + 12f * s.wind * sin(t * 1.51f - p.x * .012f) else 0f
        if (batch != null) batch.add(index, x, p.y, p.size, degrees = angle)
        else c.withTranslation(x, p.y) {
            scale(p.size, p.size)
            if (flower) {
                rotate(angle)
                cache.draw(this, daisySprites[index], density) { target -> groundCover(target, index) }
            } else groundCover(c, index)
        }
    }
}
