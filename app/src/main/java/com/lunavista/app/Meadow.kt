package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Low pastures, a mill on the ridge and a track that opens out towards the viewer. */
internal class Meadow(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x3744fb)
    private fun noise(n: Float) = (random.nextFloat() * 2f - 1f) * n
    private val millX = 1154f + noise(14f)
    private val phase = noise(120f)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val field = Array(5) { Paint(Paint.ANTI_ALIAS_FLAG) }
    private val blooms = IntArray(5)
    private var wood = 0
    private var timber = 0
    private var brick = 0
    private var plaster = 0
    private var cool = 0
    private var cream = 0
    private var pane = 0
    private var road = 0
    private var verge = 0
    private var shadow = 0
    private var foliage = 0
    private var grass = 0

    private fun paint(color: Int, alpha: Int = 255): Paint {
        ink.color = color or (alpha shl 24)
        return ink
    }

    fun light(tone: Illumination) {
        wood = tone(0x090d20, 0x38213b, 0x432c2a)
        timber = tone(0x303855, 0xb56b54, 0xbb7743)
        brick = tone(0x261b36, 0x982e30, 0xc33d27)
        plaster = tone(0x5a668d, 0xffcc9a, 0xffedc8)
        cool = tone(0x31395e, 0xc37d79, 0xc7b59d)
        cream = tone(0x909dbd, 0xffecbd, 0xfffbee)
        pane = tone(0xffbe64, 0xffd68e, 0x225261)
        road = tone(0x363e60, 0xe99879, 0xe9be80)
        verge = tone(0x182843, 0x90585a, 0xb2874e)
        shadow = tone(0x020818, 0x351e48, 0x153c35)
        foliage = tone(0x09132b, 0x25213b, 0x154a31)
        grass = tone(0x193342, 0x666038, 0x83b635)
        blooms[0] = tone(0x78405b, 0xfc5241, 0xf33837)
        blooms[1] = tone(0x999cc1, 0xffebcc, 0xfffce5)
        blooms[2] = tone(0xbf895f, 0xffb02d, 0xffd139)
        blooms[3] = tone(0x544a94, 0xbe81c9, 0x867af3)
        blooms[4] = tone(0x975884, 0xff83a2, 0xff688c)
        val wheat = tone(0x384268, 0xffb65c, 0xe5dd67)
        val lime = tone(0x263d50, 0xc29448, 0xb1c84b)
        val turf = tone(0x13273f, 0x525038, 0x498e3c)
        field[0].shader = linear(512f, 568f, wheat, grass)
        field[1].shader = linear(523f, 643f, grass, turf)
        field[2].shader = linear(563f, 710f, lime, turf)
        field[3].shader = linear(665f, 838f, grass, foliage)
        field[4].shader = linear(773f, 1000f, turf, foliage)
    }

    private fun height(x: Float, row: Int): Float {
        val u = x + phase
        return when (row) {
            0 -> 512f
            1 -> 534f + 10f * sin(u * .013f) + 7f * cos(x * .023f)
            2 -> 565f + 13f * sin(x * .015f) + 5f * sin(u * .027f)
            3 -> 668f + 32f * sin(u * .009f) + 9f * cos(x * .017f)
            else -> 811f + 45f * sin(x * .0083f) - 22f * cos(u * .012f)
        }
    }

    // Each opaque ridge only needs to cover the lowest point of the
    // next one, including its two wave amplitudes and an AA margin.
    private val bottoms = floatArrayOf(559f, 591f, 717f, 886f, 1020f)
    private val slopes = Array(field.size) { row ->
        Path().apply {
            if (row == 0) return@apply
            moveTo(-540f, bottoms[row])
            for (x in -540..3000 step 6) lineTo(x.toFloat(), height(x.toFloat(), row))
            lineTo(3000f, bottoms[row])
            close()
        }
    }

    private class Patch(val color: Int, val path: Path, val left: Float, val right: Float,
                        val depth: Float, val halfDepth: Float)
    private class Sprig(val x: Float, val y: Float, val size: Float, val tint: Int, val lean: Float,
                        val onTrack: Boolean)
    private val patches = Array(field.size) { ArrayList<Patch>() }
    private val sprigs = ArrayList<Sprig>()

    init {
        // Distant rows of poppies, buttercups and lavender break into distinct flowers nearby.
        for (row in 1..4) {
            var x = -510f
            while (x < 2970f) {
                val path = Path()
                val width = 146f + noise(76f)
                val gap = row * (5f + random.nextFloat() * 10f)
                val tint = random.nextInt(blooms.size)
                val bounds = RectF()
                repeat(53) {
                    val f = random.nextFloat()
                    val px = x + f * width
                    val spread = sin(f * 3.14159f)
                    val py = height(px, row) + gap + row * (noise(4.8f) + 4f) * spread
                    val r = (.36f + row * .52f) * (1f + noise(.56f))
                    path.addOval(px - r, py - r * .59f, px + r, py + r * .59f, Path.Direction.CW)
                    bounds.union(px - r, py - r * .59f, px + r, py + r * .59f)
                }
                patches[row].add(Patch(tint, path, bounds.left - 3f, bounds.right + 3f,
                    depth(bounds.centerY()), (depth(bounds.bottom) - depth(bounds.top)) * .5f))
                x += width * (.82f + noise(.34f))
            }
        }
        for (i in 0..48) {
            val x = -450f + i * 70 + noise(18f)
            val tint = random.nextInt(blooms.size)
            val base = 964f + noise(55f)
            repeat(random.nextInt(7, 12)) { j ->
                val px = x + noise(53f)
                val y = base + noise(38f)
                sprigs.add(Sprig(px, y, .65f + noise(.35f),
                    if (j % 4 == 0) random.nextInt(5) else tint, noise(.38f),
                    abs(px - center(y)) < breadth(y) + 6f))
            }
        }
        sprigs.sortBy { it.y }
    }

    private fun bend(x: Float, a: Float, b: Float): Float = a + (b - a) * x * x * (3f - 2f * x)
    private fun center(y: Float): Float = when {
        y < 657f -> bend((y - 586f) / 71f, millX, 1305f)
        y < 776f -> bend((y - 657f) / 119f, 1305f, 1127f)
        y < 923f -> bend((y - 776f) / 147f, 1127f, 1340f)
        else -> 1340f - .013f * (y - 923f) * (y - 923f)
    }

    private fun breadth(y: Float): Float {
        val z = (y - 586f) / 414f
        return 6f + z * (21f + z * 59f)
    }

    private fun ribbon(lo: Float, hi: Float) = Path().apply {
        moveTo(millX + lo * 6f, 586f)
        for (y in 588..1010 step 2) lineTo(center(y.toFloat()) + lo * breadth(y.toFloat()), y.toFloat())
        for (y in 1010 downTo 586 step 2) lineTo(center(y.toFloat()) + hi * breadth(y.toFloat()), y.toFloat())
        close()
    }
    private val lane = ribbon(-1f, 1f)
    private val shoulder = ribbon(-1.1f, 1.06f)
    private val tracks = ribbon(-.68f, -.48f).apply { addPath(ribbon(.45f, .71f)) }

    // The same depth function anchors the windmill door, the track and the gate to one another.
    private fun depth(y: Float) = .38f + (y - 586f) * (.62f / 414f)

    private sealed class FieldItem(val x: Float, val y: Float, val order: Float = y)
    private class Tree(x: Float, y: Float, val height: Float, val variant: Int) : FieldItem(x, y)
    private class Post(x: Float, y: Float, val lean: Float, val previous: Post?) :
        FieldItem(x, y, if (previous == null) y else (y + previous.y) * .5f)

    // The fence curves in front of some trees and behind others. Sort each
    // short span by its midpoint once. Its ends still project independently.
    private val fieldItems = ArrayList<FieldItem>(31).apply {
        for (side in -1..1 step 2) {
            var previous: Post? = null
            for (i in 0..9) {
                val x = center(720f) + side * (60f + 58f*i + i*i*2f)
                val y = 720f + 8f*i + 8f * sin(i * 1.2f)
                val post = Post(x, y, 3f * sin(i * 2.1f + side), previous)
                add(post)
                previous = post
            }
        }
        for (i in 0..10) {
            val x = when (i) {
                5 -> 960f
                6 -> 1451f
                else -> -529f + i * 324f + 39f * cos(i * .85f + phase)
            }
            val h = if (i == 6) 280f else 207f + 42f * cos(i * 1.13f)
            add(Tree(x, 789f + 36f * sin(i * 2.4f), h, i))
        }
        sortBy { it.order }
    }

    fun draw(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val a = s.art
        val far = left + offset * .24f
        c.withTranslation(-far, 0f) {
            drawRect(-540f, 512f, 3000f, bottoms[0], field[0])
            if (a.landmarks) {
                if (620f in far - 82f..far + width + 82f) mill(this, 620f, 534f, .46f, t, s.wind)
                if (1750f in far - 82f..far + width + 82f) mill(this, 1750f, 534f, .53f, t + 3f, s.wind)
            }
            if (a.trees != TreeStyle.NONE) {
                for (i in 0..40) {
                    val x = -420f + i * 82f + 22f * sin(phase + i)
                    if (x !in far - 80f..far + width + 80f || abs(x - millX) < 86f) continue
                    trees.draw(this, a.trees, x, 537f, 46f + 25f * cos(i * 1.95f), t, s.wind, i, true)
                }
            }
        }
        c.withTranslation(-left - offset * depth(0f), 0f) {
            // A continuous horizontal shear makes the near end of the road slide faster.
            skew(-offset * .62f / 414f, 0f)
            val flowers = DetailStyle.MEADOW in a.details
            for (row in 1..4) {
                drawPath(slopes[row], field[row])
                if (!flowers) continue
                val rowPatches = patches[row]
                for (i in rowPatches.indices) {
                    val p = rowPatches[i]
                    val bound = left + offset * p.depth
                    val pad = abs(offset) * p.halfDepth
                    if (p.right < bound - pad || p.left > bound + width + pad) continue
                    drawPath(p.path, paint(blooms[p.color], 103 + row * 30))
                }
            }
            if (a.landmarks) {
                drawPath(shoulder, paint(verge))
                drawPath(lane, paint(road))
                drawPath(tracks, paint(plaster, 91))
            }
        }
        if (a.landmarks) {
            val x = millX - left - offset * depth(586f)
            if (x in -158f..width + 158f) mill(c, x, 586f, 1f, t, s.wind)
        }
        for (i in fieldItems.indices) {
            val item = fieldItems[i]
            val y = item.y
            val x = item.x - left - offset * depth(y)
            when (item) {
                is Post -> if (a.landmarks) fence(c, item, x, left, offset, width)
                is Tree -> {
                    val h = item.height
                    if (a.trees == TreeStyle.NONE || x !in -h..width + h) continue
                    c.drawOval(x - h * .14f, y - 6f, x + h * .39f, y + 9f, paint(shadow, 112))
                    trees.draw(c, a.trees, x, y, h, t, s.wind, item.variant)
                }
            }
        }
        if (a.details.isNotEmpty()) foreground(c, left, offset, width, t, s)
    }

    private val wall = polygon(-46,-4, -27,-155, 27,-155, 46,-4, 43,0, -40,0)
    private val wallShade = polygon(8,-155, 27,-155, 46,-4, 43,0, 12,0)
    private val roof = Path().apply {
        moveTo(-36f,-151f)
        cubicTo(-22f,-170f,-22f,-179f,0f,-185f)
        cubicTo(23f,-179f,22f,-170f,36f,-151f)
        close()
    }
    private val sail = polygon(-1,-39, 14,-43, 22,-132, -1,-132)
    private val stone = polygon(-10,0, -7,-7, 0,-11, 8,-8, 12,0)
    private val leaf = polygon(0,0, -15,-17, -7,-14, 0,-3, 7,-24, 9,-16)
    private val petals = Path().apply {
        for (i in 0..4) {
            val u = i * 1.25664f
            addCircle(4f * sin(u), -39f + 4f * cos(u), 3.4f, Path.Direction.CW)
        }
    }
    private fun polygon(vararg xy: Int) = Path().apply {
        moveTo(xy[0].toFloat(), xy[1].toFloat())
        for (i in 2 until xy.size step 2) lineTo(xy[i].toFloat(), xy[i+1].toFloat())
        close()
    }

    private val millBody = Sprite(-59f, -191f, 59f, 4f)
    private val millBlade = Sprite(-8f, -139f, 28f, 4f)

    private fun drawBody(c: Canvas) = with(c) {
        drawPath(wall, paint(plaster))
        drawPath(wallShade, paint(cool))
        drawRect(-45f, -13f, 45f, 0f, paint(brick))
        drawRoundRect(-11f, -32f, 11f, 0f, 8f, 8f, paint(wood))
        drawRect(-11f, -16f, 11f, 0f, ink)
        drawRect(-8f,-24f, 8f, 0f, paint(timber))
        drawRect(-1f, -24f, 1f, 0f, paint(wood))
        for (level in 0..2) {
            val top = -132f + level * 39f
            drawRect(-11f, top, 5f, top + 19f, paint(wood))
            drawRect(-9f, top+2f, 3f, top+16f, paint(pane))
            drawRect(-4f, top, -2f, top+17f, paint(wood))
            drawRect(-10f, top+7f, 4f, top+9f, ink)
            drawRect(-16f, top, -12f, top+17f, paint(brick))
            drawRect(6f, top, 10f, top+17f, ink)
        }
        drawPath(roof, paint(brick))
        drawRect(-35f,-155f,35f,-149f, paint(wood))
        drawCircle(0f,-184f, 3f, paint(timber))
        // Timber braces support the wraparound gallery.
        ink.strokeWidth = 3f
        for (dir in -1..1 step 2) drawLine(34f*dir,-47f,52f*dir,-69f, ink)
        drawRect(-55f,-71f,55f,-66f,paint(wood))
        drawRect(-55f,-84f,55f,-81f,ink)
        for (i in -5..5) drawRect(i*10f-1f,-83f,i*10f+1f,-70f,ink)
        drawRect(-55f,-72f,55f,-70f,paint(timber))
    }

    private fun drawBlade(c: Canvas) = with(c) {
        drawPath(sail, paint(cream))
        drawRect(-3f,-135f,2f,0f,paint(wood))
        drawRect(-2f,-134f,.5f,-21f,paint(timber))
        ink.strokeWidth = 1.65f
        drawLine(14f,-43f,22f,-132f,paint(wood))
        for (i in 0..9) {
            val v = i / 9f
            val py = -43f - v * 89f
            drawLine(-4f, py, 16f + 8f*v, py, paint(wood, if (i < 3 || i == 9) 255 else 93))
        }
    }

    private fun mill(c: Canvas, x: Float, y: Float, size: Float, t: Float, wind: Float) {
        c.withTranslation(x, y) {
            scale(size, size)
            drawOval(-53f, -4f, 93f, 6f, paint(shadow, 109))
            val density = cache.scale.coerceIn(.75f, 3.5f)
            cache.draw(c, millBody, density, gpuOnly = true) { drawBody(it) }
            translate(0f,-156f)
            rotate(23f + (t * (2f + wind * 38f) / (.76f + .24f * size)) % 360f)
            repeat(4) {
                cache.draw(c, millBlade, density, gpuOnly = true) { drawBlade(it) }
                rotate(90f)
            }
            drawCircle(0f,0f,10f,paint(wood))
            drawCircle(0f,0f,6f,paint(brick))
            drawCircle(0f,0f,2f,paint(cream))
        }
    }

    private fun fence(c: Canvas, post: Post, x: Float, left: Float, offset: Float, width: Float) {
        val y = post.y
        val previous = post.previous
        if (previous != null) {
            val lastX = previous.x - left - offset * depth(previous.y)
            if (maxOf(lastX,x) > -12f && minOf(lastX,x) < width + 12f) {
                for (h in 0..1) {
                    val dy = 12f + h * 13f
                    ink.strokeWidth = 5.2f
                    c.drawLine(lastX, previous.y-dy, x, y-dy, paint(wood))
                    ink.strokeWidth = 1.6f
                    c.drawLine(lastX, previous.y-dy-2f, x, y-dy-2f, paint(timber))
                }
            }
        }
        if (x !in -18f..width + 18f) return
        val u = x + post.lean
        ink.strokeWidth = 8f
        c.drawLine(x, y, u, y-34f, paint(wood))
        ink.strokeWidth = 2.4f
        c.drawLine(x-2f, y, u-2f, y-34f, paint(timber))
        c.drawCircle(u, y-33f, 3.4f, paint(road))
    }

    // Keep stones in the same sheet so a mixed planting retains its depth order.
    private val planting = SpriteBatch(RectF(-18f, -50f, 23f, 5f), count = 6)

    private fun sprig(c: Canvas, tint: Int) = with(c) {
        if (tint < blooms.size) {
            drawPath(leaf, paint(grass))
            ink.strokeWidth = 1.85f
            drawLine(0f,0f,0f,-39f,paint(foliage))
            drawPath(petals, paint(blooms[tint]))
            drawCircle(0f,-39f,2.9f,paint(if (tint == 2) wood else blooms[2]))
        } else {
            drawOval(-11f,-1f,20f,2f,paint(shadow,108))
            drawPath(stone, paint(cool))
            ink.strokeWidth = 2.3f
            drawLine(-7f,-7f,0f,-10f,paint(plaster))
        }
    }

    private fun foreground(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings) {
        val density = (cache.scale * 1.2f).coerceIn(.8f, 4f)
        if (!planting.draw(c, cache, density, ::sprig) {
            plant(c, left, offset, width, t, s, this)
        }) plant(c, left, offset, width, t, s, null)
    }

    private fun plant(c: Canvas, left: Float, offset: Float, width: Float, t: Float,
                      s: VistaSettings, batch: SpriteBatch?) {
        val art = s.art
        for (i in sprigs.indices) {
            val p = sprigs[i]
            val x = p.x - left - offset * depth(p.y)
            if (x < -36f || x > width + 36f || p.y > 1046f || (art.landmarks && p.onTrack)) continue
            val flower = art.detailAt(i) == DetailStyle.MEADOW
            if (!flower && i % 3 != 0) continue
            val tint = if (flower) p.tint else blooms.size
            val lean = if (flower) p.lean - s.wind * .21f * sin(1.7f*t - p.x*.02f) else 0f
            if (batch != null) batch.add(tint, x, p.y, p.size, skewX = lean)
            else c.withTranslation(x, p.y) {
                scale(p.size, p.size)
                if (flower) skew(lean, 0f)
                sprig(c, tint)
            }
        }
    }
}
