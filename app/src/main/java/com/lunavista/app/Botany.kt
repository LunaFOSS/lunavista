package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.os.Build
import androidx.core.graphics.withRotation
import androidx.core.graphics.withTranslation
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Reusable paper-cut silhouettes. The ground is y=0 and the crown reaches y=-100. */
internal class Botany(seed: Int, private val cache: SpriteCache) {
    private enum class Tone(val noon: Int, val midnight: Int) {
        FOREST(0x144839, 0x071122), NEEDLES(0x27705a, 0x102035),
        LEAF(0x419251, 0x10283a), FOLD(0x77ae47, 0x183345), SUN(0xb6ce61, 0x254056),
        TRUNK(0x613d30, 0x080f1d), BARK(0x97623e, 0x10182b),
        WOOD(0xc58a53, 0x192438), GOLD(0xf1be74, 0x2b3450),
        SPINE(0x24695a, 0x0a182a), JADE(0x489677, 0x132939),
        PETAL(0xed5461, 0x6c3353), POLLEN(0xffcd64, 0x95604f),
        ICE(0xb5d6ed, 0x314875), SNOW(0xf5fcff, 0x7090be),
        SCARLET(0xcb3234, 0x451831), RUSSET(0x992444, 0x28132b), FLAME(0xff7532, 0x7c3543),
        BLOOM(0xf88ca6, 0x743a63), BLUSH(0xffbdcd, 0x985684), PEARL(0xffe6e3, 0xb083a9)
    }

    private class Part(val tone: Tone, val width: Float, val path: Path)

    private class Art {
        val parts = ArrayList<Part>()
        @Suppress("DEPRECATION")
        private fun image(): Sprite {
            val box = RectF()
            val partBox = RectF()
            for (part in parts) {
                part.path.computeBounds(partBox, true)
                val pad = 2f + part.width * .5f
                partBox.inset(-pad, -pad)
                box.union(partBox)
            }
            return Sprite(box.left, box.top, box.right, box.bottom)
        }
        // Near and far trees use different paints, so their cache entries must stay separate.
        val distant by lazy(LazyThreadSafetyMode.NONE) { image() }
        val nearby by lazy(LazyThreadSafetyMode.NONE) { image() }

        fun layer(tone: Tone, width: Float = 0f, build: Path.() -> Unit) {
            parts.add(Part(tone, width, Path().apply(build)))
        }
    }

    // A grove reuses the same fills for every tree until the light changes.
    // Keep outlines separate so their widths and caps cannot affect a fill.
    private val near = Array(Tone.entries.size) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val far = Array(Tone.entries.size) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val classic = Path().apply {
        moveTo(-16f, 0f)
        lineTo(0f, -100f)
        lineTo(16f, 0f)
        close()
    }
    private val random = Random(seed)
    private val palms = arrayOf(Palm(30f), Palm(17f), Palm(43f))
    private val firs = Array(3) { spruce(it) }
    private val oaks = Array(3) { broadleaf(it) }
    private val cacti = Array(3) { cactus(it) }
    private val maples by lazy(LazyThreadSafetyMode.NONE) { Array(3) { maple(it) } }
    private val bamboo by lazy(LazyThreadSafetyMode.NONE) { Array(3) { bamboo(it) } }
    private val cherry by lazy(LazyThreadSafetyMode.NONE) { Array(3) { cherry(it) } }
    private val snowy by lazy(LazyThreadSafetyMode.NONE) { Array(3) { spruce(it, true) } }
    private val groves = arrayOfNulls<Grove>(TreeStyle.entries.size * 2)

    // In a grove all three silhouettes use the same origin at the foot of
    // the trunk. The mirror, size and moving shear belong to each instance.
    internal class Grove(cell: RectF, count: Int) {
        val batch = SpriteBatch(cell, count, columns = 1, maxPixels = 1_440_000)
        val maxDensity = minOf(2040f / (cell.height() * count),
            sqrt(1_425_000f / (cell.width() * cell.height() * count)))
    }

    private fun shapes(style: TreeStyle): Array<Art>? = when (style) {
        TreeStyle.SPRUCE -> firs
        TreeStyle.BROADLEAF -> oaks
        TreeStyle.CACTUS -> cacti
        TreeStyle.FROST -> snowy
        TreeStyle.MAPLE -> maples
        TreeStyle.BAMBOO -> bamboo
        TreeStyle.BLOSSOM -> cherry
        else -> null
    }

    private fun grove(style: TreeStyle, distant: Boolean): Grove? {
        val index = style.ordinal * 2 + if (distant) 1 else 0
        groves[index]?.let { return it }
        val art = shapes(style) ?: return null
        val cell = RectF()
        for (tree in art) cell.union(tree.nearby.bounds)
        return Grove(cell, art.size).also { groves[index] = it }
    }

    private fun paintTree(c: Canvas, style: TreeStyle, distant: Boolean, i: Int) {
        paintParts(c, shapes(style)!![i], if (distant) far else near)
    }

    // Use only for an uninterrupted row of trees. The reflected row reuses
    // the same sheet under the caller's waterline transform.
    inline fun grove(c: Canvas, style: TreeStyle, distant: Boolean, row: (SpriteBatch?) -> Unit) {
        if (cache.accelerated && Build.VERSION.SDK_INT >= 29) {
            val grove = grove(style, distant)
            if (grove != null) {
                val density = when {
                    // The tallest far-bank tree reaches only 75 world units.
                    cache.scene == SceneKind.LAKE -> (cache.scale * .92f).coerceIn(1.2f, 3f)
                    distant -> (cache.scale * 1.7f).coerceIn(1.2f, 4.8f)
                    else -> (cache.scale * 2.25f).coerceIn(1.6f, 6.25f)
                }
                if (grove.batch.draw(c, cache, minOf(density, grove.maxDensity), { target, i ->
                        paintTree(target, style, distant, i)
                    }) { row(this) }) return
            }
        }
        row(null)
    }

    fun light(light: Daylight, mist: Float) {
        val brightness = ((light.zenith shr 8) and 255) / 225f
        val day = (1f - light.starlight) * (.56f + .44f * brightness)
        val veil = mix(light.haze, mix(0xb1bfca, 0x293147, light.starlight), .63f)
        for (tone in Tone.entries) {
            val warm = mix(tone.noon, light.cloud, .16f * (1f - brightness))
            val color = mix(tone.midnight, warm, day)
            near[tone.ordinal].color = rgb(mix(color, veil, mist * .31f))
            far[tone.ordinal].color = rgb(mix(color, veil, .27f + mist * .38f))
        }
    }

    /** The low bit of [variant] mirrors the tree. The remaining bits select one of three shapes. */
    fun draw(c: Canvas, style: TreeStyle, x: Float, y: Float, height: Float, t: Float,
             wind: Float, variant: Int, distant: Boolean = false, batch: SpriteBatch? = null) {
        if (style == TreeStyle.NONE || height <= 0f) return
        val colors = if (distant) far else near
        val index = (variant ushr 1) % 3
        val direction = if (variant and 1 == 0) 1f else -1f
        val swaying = wind != 0f && style != TreeStyle.CACTUS
        val phase = if (swaying) t * (.93f + wind * 1.14f) + (variant and 63) * 2.4f + x * .003f else 0f
        val gust = if (swaying) wind * (.68f + .5f * sin(phase) + .23f * sin(phase * 1.69f)) else 0f
        val skew = -.033f * direction * gust
        if (batch != null) {
            batch.add(index, x, y, direction * height * .01f, height * .01f, skewX = skew)
            return
        }
        val density = if (distant) (cache.scale * 1.45f).coerceIn(1.2f, 4.2f)
            else (cache.scale * 2.25f).coerceIn(1.6f, 6.25f)
        // Keep oversized foreground trees sharp at their full vector size.
        // Software Canvas resamples skewed bitmaps on the CPU. Retain its
        // vector path for larger trees, particularly the tall narrow firs.
        val projected = height * cache.scale
        val raster = if (projected <= density * 135f && (cache.accelerated ||
                (distant && projected <= 215f && style != TreeStyle.SPRUCE))) density else 0f
        c.withTranslation(x, y) {
            c.scale(direction * height * .01f, height * .01f)
            if (swaying) c.skew(skew, 0f)
            when (style) {
                TreeStyle.PALM -> palms[index].draw(c, colors, phase, wind, direction, raster)
                TreeStyle.CLASSIC -> c.drawPath(classic, colors[Tone.FOREST.ordinal])
                else -> drawArt(c, shapes(style)!![index], colors, raster)
            }
        }
    }

    private fun drawArt(c: Canvas, art: Art, colors: Array<Paint>, density: Float) {
        if (density == 0f) return paintParts(c, art, colors)
        val image = if (colors === far) art.distant else art.nearby
        cache.draw(c, image, density) { paintParts(it, art, colors) }
    }

    private fun paintParts(c: Canvas, art: Art, colors: Array<Paint>) {
        for (i in art.parts.indices) {
            val part = art.parts[i]
            val fill = colors[part.tone.ordinal]
            if (part.width == 0f) {
                c.drawPath(part.path, fill)
            } else {
                stroke.color = fill.color
                stroke.strokeWidth = part.width
                c.drawPath(part.path, stroke)
            }
        }
    }

    private fun jitter(amount: Float) = (random.nextFloat() * 2f - 1f) * amount

    private inner class Palm(private val lean: Float) {
        // Each frond follows its own curved midrib. The rear fronds sit in cooler shade.
        private val leaves = arrayOf(
            frond(-14f, -20f, -21f, Tone.NEEDLES, Tone.LEAF),
            frond(35f, -26f, -6f, Tone.FOREST, Tone.LEAF),
            frond(-32f, -20f, -7f, Tone.FOREST, Tone.NEEDLES),
            frond(16f, 1f, 26f, Tone.FOREST, Tone.NEEDLES),
            frond(-21f, -2f, 23f, Tone.FOREST, Tone.LEAF),
            frond(20f, -27f, -18f, Tone.LEAF, Tone.FOLD),
            frond(-30f, -34f, -10f, Tone.NEEDLES, Tone.FOLD),
            frond(41f, -19f, 8f, Tone.NEEDLES, Tone.FOLD),
            frond(-41f, -18f, 6f, Tone.LEAF, Tone.SUN),
            frond(29f, -8f, 18f, Tone.FOREST, Tone.LEAF),
            frond(-25f, -6f, 14f, Tone.NEEDLES, Tone.FOLD)
        )
        private val trunk by lazy(LazyThreadSafetyMode.NONE) { makeTrunk() }
        private fun makeTrunk() = Art().apply {
            fun center(u: Float) = lean * (u + .16f * sin(PI.toFloat() * u))
            fun radius(u: Float) = 1.65f + 1.4f * (1f - u) + 1.9f * (1f - 12f * u).coerceAtLeast(0f)
            fun strip(tone: Tone, edge: Float) = layer(tone) {
                for (i in 0..32) {
                    val u = i / 32f
                    val left = center(u) - radius(u)
                    if (i == 0) moveTo(left, 0f) else lineTo(left, -76f * u)
                }
                for (i in 32 downTo 0) {
                    val u = i / 32f
                    lineTo(center(u) + edge * radius(u), -76f * u)
                }
                close()
            }
            strip(Tone.TRUNK, 1f)
            strip(Tone.BARK, .49f)
            strip(Tone.WOOD, -.29f)
            layer(Tone.TRUNK) {
                for (i in 1..19) {
                    val u = i / 20f
                    val x = center(u)
                    val y = -76f * u
                    val r = radius(u)
                    moveTo(x - r, y)
                    quadTo(x, y + 1.9f, x + r, y + 1f)
                    quadTo(x, y + 1f, x - r, y)
                }
            }
            layer(Tone.GOLD, .34f) {
                for (i in 1..18) {
                    val u = i / 20f
                    val x = center(u) - radius(u)
                    val y = -76f * u + .9f
                    moveTo(x, y)
                    lineTo(x + radius(u) * .75f, y + .61f)
                }
            }
        }
        private val fruit by lazy(LazyThreadSafetyMode.NONE) { makeFruit() }
        private fun makeFruit() = Art().apply {
            layer(Tone.TRUNK) {
                addOval(-4.7f, -.4f, -.5f, 4.8f, Path.Direction.CW)
                addOval(-.1f, -.8f, 4.2f, 4.6f, Path.Direction.CW)
                addOval(-2f, 1f, 2.1f, 6.2f, Path.Direction.CW)
            }
            layer(Tone.WOOD) {
                addCircle(-3f, 1.6f, 1.09f, Path.Direction.CW)
                addCircle(1.45f, 1.24f, 1.03f, Path.Direction.CW)
                addCircle(-.53f, 3.2f, 1.22f, Path.Direction.CW)
            }
        }

        // Normalize each frond into its own tile. Restore its tight bounds
        // before rotating, so even a tiny reflected palm only needs one crown.
        private val nearCrown by lazy(LazyThreadSafetyMode.NONE) { crown() }
        private val farCrown by lazy(LazyThreadSafetyMode.NONE) { crown() }

        private fun crown() = SpriteBatch(RectF(0f, 0f, 1f, 1f), 12, columns = 4,
            capacity = 12, maxPixels = 1_540_000)

        private fun part(i: Int) = if (i < leaves.size) leaves[i].value else fruit

        private fun angle(i: Int, phase: Float, wind: Float, sign: Float) =
            if (i == leaves.size || wind == 0f) 0f else sign * wind *
                (3f * sin(phase * 1.35f + i * .87f) + 1.5f * cos(phase + i))

        private fun crown(c: Canvas, colors: Array<Paint>, phase: Float, wind: Float, sign: Float): Boolean {
            val distant = colors === far
            // Reserve the largest tiles for the focal pair on the beach.
            val side = when {
                distant -> minOf(98f, cache.scale * 43f)
                cache.scene != SceneKind.BEACH -> minOf(150f, cache.scale * 76f)
                lean == 17f -> minOf(356f, cache.scale * 162f)
                else -> minOf(249f, cache.scale * 136f)
            }.coerceAtLeast(24f)
            val sheet = if (distant) farCrown else nearCrown
            return sheet.draw(c, cache, kotlin.math.ceil(side), { target, i ->
                val art = part(i)
                val box = art.nearby.bounds
                target.scale(1f / box.width(), 1f / box.height())
                target.translate(-box.left, -box.top)
                paintParts(target, art, colors)
            }) {
                for (i in 0..leaves.size) {
                    add(i, 0f, 0f, degrees = angle(i, phase, wind, sign), bounds = part(i).nearby.bounds)
                }
            }
        }

        fun draw(c: Canvas, colors: Array<Paint>, phase: Float, wind: Float, sign: Float, density: Float) {
            val close = colors === near && cache.accelerated
            if (!close || Build.VERSION.SDK_INT < 30 || !c.quickReject(trunk.nearby.bounds)) {
                drawArt(c, trunk, colors, density)
            }
            c.translate(lean, -76f)
            if (Build.VERSION.SDK_INT >= 30 && c.quickReject(-60f, -54f, 60f, 54f)) return
            if (cache.accelerated && crown(c, colors, phase, wind, sign)) return
            for (i in leaves.indices) {
                val leaf = leaves[i].value
                val tilt = angle(i, phase, wind, sign)
                c.withRotation(tilt) {
                    if (!close || Build.VERSION.SDK_INT < 30 || !c.quickReject(leaf.nearby.bounds)) {
                        drawArt(c, leaf, colors, density)
                    }
                }
            }
            drawArt(c, fruit, colors, density)
        }
    }

    // Sample the shared random sequence eagerly so later species keep their shapes
    // even in scenes that skip building the palm fronds.
    private fun frond(length: Float, control: Float, tip: Float, shade: Tone, sun: Tone): Lazy<Art> {
        val side = if (length < 0f) -1f else 1f
        val span = length * side + jitter(2.2f)
        val end = tip + jitter(1.65f)
        val arch = control + jitter(2f)
        val count = 11 + (span * .25f).toInt()
        val lengths = FloatArray(2 * (count - 1)) { 6.3f + jitter(1.3f) }
        return lazy(LazyThreadSafetyMode.NONE) { frondArt(side, span, end, arch, shade, sun, lengths) }
    }

    private fun frondArt(side: Float, span: Float, end: Float, arch: Float, shade: Tone,
                         sun: Tone, lengths: FloatArray) = Art().apply {
        fun x(u: Float) = span * u * (1.14f - .14f * u)
        fun y(u: Float) = 2f * arch * u * (1f - u) + end * u * u
        val count = 1 + lengths.size / 2
        var next = 0
        // Alternate tapered leaflets with occasional longer gaps in the silhouette.
        fun vane(tone: Tone, scale: Float) = layer(tone) {
            for (i in 1 until count) {
                val u = i.toFloat() / count
                val a = u - .89f / count
                val b = u + .88f / count
                val dx = span * (1.14f - .28f * u)
                val dy = 2f * (arch + (end - 2f * arch) * u)
                val reach = lengths[next++] * sqrt(sin(PI.toFloat() * u))
                val s = reach / sqrt(dx * dx + dy * dy)
                val tx = x(u) + (dx * .71f - dy * scale) * s
                val ty = y(u) + (dy * .71f + dx * scale) * s + reach * .19f
                moveTo(side * x(a), y(a))
                quadTo(side * (tx * .58f + x(a) * .42f), (ty + y(a)) * .5f - .8f, side * tx, ty)
                quadTo(side * (tx * .48f + x(b) * .52f), (ty + y(b)) * .5f - .28f, side * x(b), y(b))
                close()
            }
        }
        vane(shade, .93f)
        vane(sun, -.49f)
        layer(shade, 1.08f) {
            moveTo(0f, 0f)
            quadTo(side * span * .57f, arch, side * span, end)
        }
        layer(sun, .43f) {
            moveTo(0f, -.28f)
            quadTo(side * span * .57f, arch - .55f, side * span, end)
        }
    }

    private fun spruce(index: Int, frost: Boolean = false) = Art().apply {
        layer(Tone.TRUNK, 4.8f) { moveTo(0f, -2.4f); lineTo(0f, -83f) }
        for (level in 6 downTo 0) {
            val top = -100f + level * 10f
            val spread = (7.5f + level * 2.45f) * (.86f + index * .14f)
            val length = 22f + level * 1.4f
            layer(Tone.FOREST) {
                for (dir in -1..1 step 2) {
                    val w = spread * dir
                    moveTo(0f, top)
                    lineTo(.55f * w, top + length * .55f)
                    lineTo(.34f * w, top + length * .51f)
                    lineTo(.83f * w, top + length * .79f)
                    lineTo(.62f * w, top + length * .75f)
                    lineTo(w, top + length + if (frost) 0f else jitter(1.9f))
                    lineTo(0f, top + length * .87f)
                    close()
                }
            }
            layer(if (frost) Tone.ICE else Tone.NEEDLES) {
                moveTo(0f, top)
                lineTo(-spread * .81f, top + length * .91f)
                lineTo(-spread * .27f, top + length * .75f)
                lineTo(.9f, top + length * .82f)
                close()
            }
            if (frost) layer(Tone.SNOW) {
                val y = top + length * .68f
                moveTo(-spread * .8f, y)
                quadTo(-spread * .28f, top + 6f, 0f, top - 1.2f)
                quadTo(spread * .23f, top + 6f, spread * .76f, y - 1f)
                quadTo(spread * .55f, y + 1f, spread * .38f, y - 4f)
                quadTo(0f, y + 2f, -spread * .2f, y - 3f)
                quadTo(-spread * .65f, y + 1f, -spread * .8f, y)
                close()
            }
        }
    }

    private fun bamboo(index: Int) = Art().apply {
        for (stalk in -1..1) {
            val tip = if (stalk == 0) -98f else -76f + stalk * (index * 7f - 5f)
            val lean = -stalk * .125f + .025f * index
            fun x(y: Float) = 3f * stalk + lean * y
            layer(Tone.FOREST, 3.5f) {
                moveTo(x(0f), 0f)
                lineTo(x(tip), tip)
            }
            layer(Tone.FOLD, 1.8f) {
                for (n in 0..7) {
                    val y = tip * n / 8
                    moveTo(x(y) - .46f, y)
                    lineTo(x(y + tip / 8) - .46f, y + tip / 8 + 2.6f)
                }
            }
            for (n in 3..8) {
                val y = tip * n / 8
                val dir = if ((n + index) % 2 == 0) -1f else 1f
                layer(if (n % 3 == 0) Tone.LEAF else Tone.NEEDLES) {
                    for (k in -2..2) {
                        val u = x(y) + dir * 6
                        val v = y - 4f
                        moveTo(x(y), y)
                        lineTo(u, v)
                        quadTo(u + dir * 5f, v + k * 2f - 3f, u + dir * (15f - k * k), v + 4.5f * k)
                        quadTo(u + dir * 6f, v + k * 2f + .5f, u, v + .8f)
                        close()
                    }
                }
            }
        }
    }

    private fun maple(index: Int) = Art().apply {
        val span = 29f + 3f * index
        layer(Tone.TRUNK) {
            moveTo(-7f, 0f)
            cubicTo(4f, -21f, -17f, -27f, -2f, -48f)
            lineTo(-span, -57f)
            lineTo(-3f, -52f)
            lineTo(-18f, -71f)
            lineTo(0f, -55f)
            lineTo(9f, -84f)
            lineTo(3f, -43f)
            lineTo(span + 3f, -65f)
            lineTo(0f, -36f)
            quadTo(-6f, -28f, 7f, 0f)
            close()
        }
        fun crown(x: Float, y: Float, size: Float) {
            for (level in 0..2) {
                val tone = when (level) { 0 -> Tone.RUSSET; 1 -> Tone.SCARLET; else -> Tone.FLAME }
                layer(tone) {
                    val r = size * (1f - level * .15f)
                    for (n in 0..52) {
                        val angle = n * (2f * PI.toFloat() / 52)
                        val reach = r * (.92f + .06f * cos(9f * angle + index) + if (n % 2 == 0) .1f else -.1f)
                        val px = x + reach * cos(angle) - level * size * .08f
                        val py = y + reach * .48f * sin(angle) - level * size * .16f
                        if (n == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
            }
        }
        crown(-span, -54f, 20f)
        crown(span, -62f, 24f)
        crown(-13f, -71f, 27f)
        crown(8f, -81f, 24f)
    }

    private fun cherry(index: Int) = Art().apply {
        val reach = 32f + 4f * index
        layer(Tone.TRUNK) {
            moveTo(-7f, 0f)
            cubicTo(5f, -22f, -12f, -33f, 1f, -53f)
            lineTo(-reach, -73f)
            lineTo(2f, -59f)
            lineTo(10f, -90f)
            lineTo(5f, -49f)
            lineTo(reach, -67f)
            lineTo(2f, -42f)
            quadTo(1f, -23f, 7f, 0f)
            close()
        }
        layer(Tone.BARK, 1.4f) {
            moveTo(-3f, -.7f)
            cubicTo(5f, -19f, -10f, -30f, 3f, -54f)
        }
        fun flowers(x: Float, y: Float, r: Float) {
            layer(Tone.BLOOM) {
                addOval(x - r, y - .55f * r, x + r, y + .65f * r, Path.Direction.CW)
                for (i in 0..7) addCircle(x + r * cos(i * .785f), y + r * .45f * sin(i * .785f),
                    r * .33f, Path.Direction.CW)
            }
            layer(Tone.BLUSH) {
                for (i in 0..6) addCircle(x + (i - 3) * r * .33f,
                    y - .37f * r - sin(i * .56f) * r * .23f, r * (.33f + .09f * cos(i * 2.3f)), Path.Direction.CW)
            }
            layer(Tone.PEARL) {
                for (i in 0..11) addCircle(x + r * sin(i * 8.37f), y + r * (.37f * cos(1.68f * i) - .38f),
                    r * (.042f + .03f * sin(i * 8f)), Path.Direction.CW)
            }
        }
        flowers(-reach * .82f, -70f, 15f)
        flowers(reach * .76f, -64f, 14f)
        flowers(8f, -82f, 19f)
        flowers(-11f, -75f, 16f)
        flowers(3f, -62f, 10f)
    }

    private fun broadleaf(index: Int) = Art().apply {
        val spread = 19f + index * 3f
        layer(Tone.TRUNK) {
            moveTo(-6f, 0f)
            quadTo(-1f, -24f, -4f, -47f)
            lineTo(-spread, -65f)
            lineTo(-1f, -52f)
            lineTo(1f, -78f)
            lineTo(3f, -42f)
            lineTo(spread, -60f)
            lineTo(4f, -36f)
            quadTo(2f, -18f, 6f, 0f)
            close()
        }
        layer(Tone.WOOD) {
            moveTo(-5f, 0f)
            quadTo(-1f, -24f, -3f, -44f)
            quadTo(1f, -10f, -5f, 0f)
        }
        fun cluster(x: Float, y: Float, r: Float, base: Tone, lit: Tone) {
            layer(base) {
                addCircle(x, y, r, Path.Direction.CW)
                for (i in 0..8) {
                    val a = i * .698f
                    addCircle(x + cos(a) * r * .88f, y + sin(a) * r * .78f,
                        r * (.43f + jitter(.10f)), Path.Direction.CW)
                }
            }
            layer(lit) {
                addCircle(x - r * .74f, y - r * .32f, r * .41f, Path.Direction.CW)
                addCircle(x - r * .33f, y - r * .65f, r * .51f, Path.Direction.CW)
                addCircle(x + r * .26f, y - r * .73f, r * .38f, Path.Direction.CW)
            }
        }
        cluster(-spread, -65f, 15f, Tone.FOREST, Tone.LEAF)
        cluster(spread, -58f, 14f, Tone.FOREST, Tone.NEEDLES)
        cluster(spread * .74f, -78f, 14f, Tone.NEEDLES, Tone.LEAF)
        cluster(0f, -79f, 17f, Tone.LEAF, Tone.FOLD)
        cluster(-spread * .61f, -67f, 15f, Tone.LEAF, Tone.FOLD)
        cluster(6f, -59f, 13f, Tone.NEEDLES, Tone.LEAF)
    }

    private fun cactus(index: Int) = Art().apply {
        val left = -68f - index * 5f
        val right = -50f + jitter(5f)
        fun rib(tone: Tone, w: Float, offset: Float) = layer(tone, w) {
            moveTo(-18f + offset, left)
            lineTo(-18f + offset, -55f)
            quadTo(-18f + offset, -43f, offset, -43f)
            moveTo(16f + offset, right)
            lineTo(16f + offset, -36f)
            quadTo(16f + offset, -27f, offset, -27f)
        }
        rib(Tone.SPINE, 10.8f, 0f)
        rib(Tone.JADE, 6.6f, -1.6f)
        rib(Tone.FOLD, 1.1f, -3.5f)
        layer(Tone.SPINE, 14f) { moveTo(0f, -7f); lineTo(0f, -88f) }
        layer(Tone.JADE, 9f) { moveTo(-2f, -4.5f); lineTo(-2f, -89f) }
        layer(Tone.FOLD, 1.1f) {
            moveTo(-4.5f, -2f)
            lineTo(-4.5f, -89f)
            moveTo(-.6f, -2f)
            lineTo(-.6f, -92f)
        }
        layer(Tone.GOLD) {
            for (i in 1..13) {
                addCircle(-4.5f, -6.5f * i, .54f, Path.Direction.CW)
                addCircle(-.6f, -6.5f * i - 2f, .44f, Path.Direction.CW)
            }
        }
        layer(Tone.PETAL) {
            for (i in 0..4) {
                val a = i * 1.257f
                addCircle(-2f + 2.6f * cos(a), -95f + 2.6f * sin(a), 2.3f, Path.Direction.CW)
            }
        }
        layer(Tone.POLLEN) { addCircle(-2f, -95f, 1.9f, Path.Direction.CW) }
    }
}
