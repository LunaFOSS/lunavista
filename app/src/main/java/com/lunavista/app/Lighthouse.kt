package com.lunavista.app

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** A striped light station on a granite promontory. The distant layer doubles as its reflection. */
internal class Lighthouse(seed: Int, private val cache: SpriteCache) {
    private val random = Random(seed xor 0x54a1d)
    private fun jitter(size: Float) = (random.nextFloat() * 2f - 1f) * size
    private fun paint() = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iron = paint()
    private val steel = paint()
    private val white = paint()
    private val ivory = paint()
    private val shadow = paint()
    private val red = paint()
    private val crimson = paint()
    private val scarlet = paint()
    private val lens = paint()
    private val flame = paint()
    private val window = paint()
    private val rock = paint()
    private val slate = paint()
    private val granite = paint()
    private val rim = paint()
    private val heath = paint()
    private val meadow = paint()
    private val grass = paint()
    private val moss = paint()
    private val bank = paint()
    private val spray = paint()
    private val thrift = paint()
    private val daisy = paint()
    private val gold = paint()
    private var dusk = 0f

    fun light(tone: Illumination) {
        fun Paint.set(night: Int, low: Int, day: Int) { color = rgb(tone(night, low, day)) }
        iron.set(0x050b20, 0x241b39, 0x172e43)
        steel.set(0x344465, 0x815569, 0x536d7a)
        white.set(0x8096be, 0xffdda6, 0xfff9dd)
        ivory.set(0x536690, 0xe6a48c, 0xe5edf0)
        shadow.set(0x25355b, 0x916883, 0x8eb3c9)
        red.set(0x8c2541, 0xe53a36, 0xe33633)
        crimson.set(0x451732, 0x93233d, 0xa1223d)
        scarlet.set(0xd8524c, 0xff7551, 0xff6441)
        lens.set(0xffc75e, 0xffb755, 0x77c3d8)
        flame.set(0xfffce4, 0xfff7bb, 0xfff5cc)
        window.set(0xffbb51, 0xffd579, 0x2d526c)
        rock.set(0x0b152f, 0x392d48, 0x253a50)
        slate.set(0x19284a, 0x68405a, 0x495972)
        granite.set(0x293d63, 0xab6264, 0x808b96)
        rim.set(0x485e8c, 0xffb279, 0xe6c897)
        heath.set(0x081629, 0x252338, 0x113e41)
        meadow.set(0x112d3e, 0x574435, 0x457642)
        grass.set(0x294457, 0xaa7436, 0x91b548)
        moss.set(0x435d68, 0xffb951, 0xe3d265)
        spray.set(0x97c4ef, 0xffd3b4, 0xedfff4)
        thrift.set(0xaf7399, 0xff7468, 0xf0618c)
        daisy.set(0x9ab0d3, 0xffdca5, 0xfffbe2)
        gold.set(0xc58e69, 0xffac34, 0xffc54b)
        bank.shader = linear(836f, 1000f, meadow.color, heath.color)
        dusk = (1f - tone.day * 1.67f).coerceAtLeast(0f)
    }

    // Fixed silhouettes share their paints, so a time change only updates the palette.
    private class Layer(val path: Path, val fill: Paint)
    private class Print {
        private val layers = ArrayList<Layer>()
        fun part(fill: Paint, shape: Path.() -> Unit) {
            layers.add(Layer(Path().apply(shape), fill))
        }
        fun polygon(fill: Paint, vararg points: Int) = part(fill) {
            moveTo(points[0].toFloat(), points[1].toFloat())
            for (i in 2 until points.size step 2) lineTo(points[i].toFloat(), points[i+1].toFloat())
            close()
        }
        fun draw(c: Canvas) {
            for (i in layers.indices) {
                val layer = layers[i]
                c.drawPath(layer.path, layer.fill)
            }
        }
    }

    private fun Path.box(x: Float, y: Float, end: Float, bottom: Float) =
        addRect(x, y, end, bottom, Path.Direction.CW)

    private val tower = Print().apply {
        // The keeper's cottage and chimney sit behind the tower.
        polygon(shadow, -103,389, -103,355, -84,339, -66,355, -66,387)
        polygon(ivory, -66,356, -15,356, -15,385, -66,388)
        polygon(crimson, -95,347, -95,327, -87,327, -87,342)
        polygon(iron, -96,326, -86,326, -86,329, -96,329)
        polygon(crimson, -110,357, -84,334, -28,334, -10,358, -68,358, -84,341, -105,359)
        polygon(red, -84,334, -28,334, -10,355, -66,355)
        polygon(white, -108,357, -84,336, -65,355, -21,355, -21,358, -66,358, -84,340, -106,359)
        part(iron) {
            box(-89f, 369f, -81f, 389f)
            box(-89f, 350f, -81f, 358f)
            for (j in 0..1) box(-61f + 15*j, 364f, -51f + 15*j, 378f)
        }
        part(window) {
            box(-88f, 351f, -82f, 357f)
            for (j in 0..1) box(-60f + 15*j, 365f, -52f + 15*j, 377f)
        }
        part(white) {
            for (j in 0..1) {
                box(-56.6f + 15*j, 364f, -55.4f + 15*j, 378f)
                box(-61f + 15*j, 369f, -51f + 15*j, 370f)
            }
        }
        // Curved bands and three values of each hue describe the round, tapered masonry.
        val start = 201f
        fun radius(y: Float) = 19f + (y - start) * .098f
        fun curve(y: Float, u: Float) = y + (y - 286f) * .037f * (1f-u*u)
        fun band(fill: Paint, top: Float, foot: Float, a: Float, b: Float) = part(fill) {
            for (k in 0..8) {
                val u = a + (b-a) * k / 8f
                if (k == 0) moveTo(radius(top)*u, curve(top,u))
                else lineTo(radius(top)*u, curve(top,u))
            }
            for (k in 8 downTo 0) {
                val u = a + (b-a) * k / 8f
                lineTo(radius(foot)*u, curve(foot,u))
            }
            close()
        }
        band(ivory, start, 382f, -1f, 1f)
        band(shadow, start, 382f, -1f, -.38f)
        band(white, start, 382f, .22f, 1f)
        for (i in 0..1) {
            val top = 236f + i * 71f
            band(red, top, top + 35f, -1f, 1f)
            band(crimson, top, top + 35f, -1f, -.38f)
            band(scarlet, top, top + 35f, .52f, .91f)
        }
        polygon(steel, -37,375, 37,375, 40,385, -40,385)
        polygon(shadow, -14,375, 37,375, 40,385, -13,385)
        for (i in 0..3) {
            val y = 248f + i * 36f
            val w = if (i == 3) 8f else 4.3f
            val bottom = if (i == 3) 382f else y + 12f
            part(white) { addRoundRect(-w-2f, y-4f, w+2f, bottom+1f, w, w, Path.Direction.CW) }
            part(iron) {
                addRoundRect(-w, y-2f, w, bottom, w, w, Path.Direction.CW)
                box(-w, y+3f, w, bottom)
            }
            part(window) { box(-w+1.5f, y+2f, w-1.5f, y+9f) }
            part(iron) { box(-.64f, y, .64f, y+10f) }
            part(steel) { box(-w-2f, bottom-1f, w+2f, bottom+1.5f) }
        }
        // Corbels, balcony, iron safety rail and the glazed lantern room.
        polygon(steel, -28,200, 28,200, 19,215, -19,215)
        polygon(iron, -31,197, 31,197, 29,204, -30,204)
        polygon(iron, -19,164, 19,164, 19,197, -19,197)
        polygon(lens, -15,168, 15,168, 15,190, -15,190)
        part(flame) {
            addOval(-7f, 169f, 7f, 189f, Path.Direction.CW)
            box(-14f, 178f, 15f, 180f)
        }
        part(iron) {
            for (side in -1..1 step 2) box(8f*side-1f, 166f, 8f*side+1f, 191f)
            box(-30f, 185f, 30f, 187f)
            box(-30f, 191f, 30f, 192f)
            for (i in -4..4) box(i*7.2f-.77f, 185f, i*7.2f+.77f, 198f)
            box(-1.3f, 121f, 1.3f, 153f)
            addCircle(0f, 141f, 5f, Path.Direction.CW)
        }
        polygon(crimson, -24,164, -7,146, 7,146, 24,164)
        polygon(red, -9,164, -3,146, 7,146, 24,164)
        polygon(scarlet, 7,163, 3,146, 7,146, 20,163)
        polygon(iron, -24,163, 24,163, 24,167, -24,167)
        part(gold) {
            addCircle(0f, 121f, 2.1f, Path.Direction.CW)
            box(0f, 163f, 24f, 164f)
            box(3f, 197f, 31f, 198f)
        }
    }

    private val beam = paint().apply {
        shader = LinearGradient(0f, 0f, 1120f, 0f,
            intArrayOf(0x60fff4b9, 0x2dffefb4, 0x09ffe4a6, 0x00ffe4a6),
            floatArrayOf(0f, .26f, .75f, 1f), Shader.TileMode.CLAMP)
    }
    private val cone = Path().apply {
        moveTo(0f, -6f)
        lineTo(1120f, -112f)
        lineTo(1120f, 136f)
        lineTo(0f, 6f)
        close()
    }
    private val glow = Paint().apply {
        shader = RadialGradient(0f, 0f, 1f,
            intArrayOf(0xfffff9d3.toInt(), 0xcaffd35b.toInt(), 0x48ffb83b, 0x00ffa139),
            floatArrayOf(0f, .08f, .31f, 1f), Shader.TileMode.CLAMP)
    }

    private val stationBody = Sprite(-112f, 116f, 42f, 391f)
    private val graniteBlock = Sprite(-50f, -44f, 54f, 2f)
    private val flowers = Sprite(-26f, -70f, 26f, 3f)

    private fun station(c: Canvas, t: Float, visible: Boolean) {
        if (visible) cache.draw(c, stationBody, cache.scale.coerceIn(1f, 3.4f), gpuOnly = true) {
            tower.draw(it)
        }
        if (dusk <= 0f) return
        val phase = .51f * t
        val side = cos(phase)
        val facing = sin(phase)
        c.withTranslation(0f, 179f) {
            // As the lamp turns toward the viewer its shaft foreshortens and the lens flares.
            if (abs(side) > .015f) withTranslation(0f, 0f) {
                scale(side, .28f + .72f * abs(side))
                beam.alpha = (dusk * (137f + 59f * facing)).toInt()
                for (i in 0..3) {
                    drawPath(cone, beam)
                    scale(1f, .82f)
                }
            }
            val flare = facing.coerceAtLeast(0f)
            val radius = 77f + 75f * flare * flare * flare
            glow.alpha = (dusk * (189f + 65f * facing)).toInt()
            scale(radius, radius)
            drawCircle(0f, 0f, 1f, glow)
        }
    }

    private class Cape(val start: Float, val end: Float, val face: Print, val trees: List<Tree>, top: Float) {
        val image = Sprite(start - 38f, top - 3f, end + 3f, 517f)
        val density = minOf(2.5f, 2040f / image.bounds.width(),
            sqrt(500_000f / (image.bounds.width() * image.bounds.height())))
    }
    private class Tree(val x: Float, val y: Float, val height: Float)

    // The fractured rock columns dip slightly to the left. A continuous grass lip ties them together.
    private fun cape(wooded: Boolean, vararg ridge: Int): Cape {
        val start = ridge.first().toFloat()
        val end = ridge[ridge.size-2].toFloat()
        val p = Print()
        val trees = ArrayList<Tree>()
        val outline = Path()
        val facets = Path()
        val cracks = Path()
        val catches = Path()
        val turf = Path()
        val tips = Path()
        outline.moveTo(start, 512f)
        var x = start
        var y = 512f
        var top = y
        var k = 2
        while (x < end) {
            val u = minOf(x + 24f + jitter(11f), ridge[k].toFloat())
            val a = (u - ridge[k-2]) / (ridge[k] - ridge[k-2])
            val v = (ridge[k-1] + a*(ridge[k+1] - ridge[k-1]) + jitter(2.6f)).coerceAtMost(512f)
            if (u == ridge[k].toFloat()) k += 2
            val h = 512f - y
            val d = 512f - v
            val run = u-x
            val m = x + run*(.42f + jitter(.19f))
            val broken = (y+v)*.5f + jitter(3f)
            top = minOf(top, broken - 6f, v - 4f)
            val fault = m - h*.084f
            val cut = broken + (512f-broken)*(.48f + jitter(.26f))
            val toe = u - .16f*d
            outline.lineTo(m, broken)
            outline.lineTo(u, v)
            facets.moveTo(x, y)
            facets.lineTo(m, broken)
            facets.lineTo(u, v)
            facets.lineTo(toe, 512f)
            facets.lineTo(fault, cut)
            facets.lineTo(x - .16f*h, 512f)
            facets.close()
            cracks.moveTo(m, broken)
            cracks.lineTo(u, v)
            cracks.lineTo(u - d*.038f, v + d*.34f)
            cracks.lineTo(fault + run*.28f, cut - 4f)
            cracks.lineTo(toe-run*.22f, 512f)
            cracks.lineTo(fault, cut)
            cracks.close()
            catches.moveTo(m, broken)
            catches.lineTo(u, v)
            catches.lineTo(u-.04f*d, v+.18f*d)
            catches.lineTo(m, broken + .08f*h)
            catches.close()
            if (wooded && h > 18f) {
                val thickness = minOf(17f+jitter(6f), h*.35f)
                turf.moveTo(x-.6f, y+5f)
                turf.lineTo(x-.6f, y-4f)
                turf.lineTo(m, broken-5f)
                turf.lineTo(u+.6f, v-4f)
                turf.lineTo(u+.6f, v+3f)
                turf.lineTo(m, broken+thickness)
                turf.close()
                tips.moveTo(x, y-3f)
                tips.lineTo(m, broken-6f)
                tips.lineTo(u, v-4f)
                tips.lineTo(m, broken+1f)
                tips.close()
                if (x !in 1040f..1290f && run > 15f && abs(y-v) < 14f)
                    trees.add(Tree(m, broken, 34f+jitter(22f)))
            }
            x = u
            y = v
        }
        outline.lineTo(end, 512f)
        outline.close()
        p.part(rock) { addPath(outline) }
        p.part(slate) { addPath(facets) }
        p.part(granite) { addPath(cracks) }
        p.part(rim) { addPath(catches) }
        p.part(meadow) { addPath(turf) }
        p.part(grass) { addPath(tips) }
        return Cape(start, end, p, trees, top)
    }

    private val cliffs = arrayOf(
        cape(true, -600,512, -380,412, -200,428, -50,330, 180,382, 238,458, 350,474, 382,512),
        cape(false, 403,512, 435,477, 457,447, 497,456, 518,493, 556,512),
        cape(true, 625,512, 674,462, 740,446, 817,402, 899,421, 1008,398, 1050,386,
            1132,382, 1191,385, 1216,397, 1226,425, 1241,432, 1248,475, 1265,489, 1287,512),
        cape(false, 1373,512, 1394,492, 1400,466, 1429,448, 1449,458, 1468,494, 1492,512),
        cape(false, 1501,512, 1516,481, 1531,474, 1553,512),
        cape(true, 1780,512, 1852,468, 1867,401, 1968,374, 2085,425, 2207,439,
            2299,433, 2321,477, 2365,512),
        cape(true, 2468,512, 2537,452, 2661,404, 2709,341, 2797,331, 3020,512)
    )

    fun background(c: Canvas, origin: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        val end = origin + width
        c.withTranslation(-origin, 0f) {
            for (cape in cliffs) {
                if (cape.end + 57f < origin || cape.start - 57f > end) continue
                if (s.art.trees != TreeStyle.NONE) for (i in cape.trees.indices) {
                    val tree = cape.trees[i]
                    if (tree.x < origin - 54f || tree.x > end + 54f) continue
                    trees.draw(c, s.art.trees, tree.x, tree.y, tree.height, t, s.wind, i, true)
                }
                // The reflected cliff uses the same rock faces and grass.
                cache.draw(c, cape.image, cache.scale.coerceIn(1f, cape.density), gpuOnly = true) {
                    cape.face.draw(it)
                }
            }
            if (s.art.landmarks) {
                val visible = end > 1042f && origin < 1196f
                if (visible || dusk > 0f) withTranslation(1154f, 0f) { station(c, t, visible) }
            }
        }
    }

    private val boulder = Print().apply {
        polygon(rock, -48,0, -41,-18, -19,-39, 1,-42, 20,-36, 34,-15, 47,-9, 52,0)
        polygon(slate, -48,0, -41,-18, -19,-39, 1,-42, -12,-18, -9,-8)
        polygon(granite, -12,-18, 1,-42, 20,-36, 34,-15, 11,-21, 4,-9)
        polygon(rim, -20,-38, 1,-42, 20,-36, 25,-29, 4,-35)
        polygon(slate, 18,-13, 34,-15, 47,-9, 52,0, 39,-6, 24,-5)
    }
    private fun rockFace(c: Canvas) {
        cache.draw(c, graniteBlock, (cache.scale * 2f).coerceIn(1f, 5.75f), gpuOnly = true) {
            boulder.draw(it)
        }
    }
    private class Stack(val x: Float, val y: Float, val sx: Float, val sy: Float)
    private val skerries = arrayOf(
        Stack(225f, 613f, 2.2f, 2.5f), Stack(315f, 625f, .9f, .51f),
        Stack(787f, 590f, .87f, 1.15f), Stack(921f, 695f, 2.3f, 1.27f),
        Stack(1023f, 717f, 1.19f, .82f), Stack(1083f, 729f, .42f, .27f),
        Stack(1351f, 604f, .45f, .26f), Stack(1417f, 596f, 1.13f, 1.65f),
        Stack(1472f, 608f, .84f, .47f), Stack(1768f, 677f, 1.61f, 2.84f),
        Stack(1844f, 694f, 1.14f, .76f), Stack(2219f, 575f, .78f, .65f),
        Stack(2387f, 716f, 2.35f, 1.43f), Stack(2470f, 732f, 1.57f, .84f)
    )
    private fun inlet(c: Canvas, origin: Float, width: Float, t: Float) {
        for (i in skerries.indices) {
            val stone = skerries[i]
            val x = stone.x - origin
            val half = stone.sx * 85f
            if (x < -half || x > width+half) continue
            val wash = sin(1.34f*t + i)
            c.withTranslation(x, stone.y) {
                scale(stone.sx, 1f)
                spray.alpha = 148
                drawOval(-62f-wash*9f, -5f, 64f+wash*8f, 4f, spray)
                drawOval(-47f+wash*11f, 7f, 34f+wash*12f, 9f, spray)
                spray.alpha = (148f + 72f*wash).toInt()
                drawOval(-37f, 12f, 2f+wash*12f, 13.8f, spray)
                scale(1f, stone.sy)
                rockFace(c)
            }
        }
    }

    private fun edge(x: Float): Float {
        val d = x-1230f
        return 818f + 46f*cos(d*.011f) + 17f*sin(d*.019f) - 14f*sin(d*.041f)
    }
    // Keep groups of whole blades so scrolling never exposes a seam.
    // Most of this 3,500-unit panorama is outside the viewport on a phone.
    private class GrassPatch(val path: Path) {
        @Suppress("DEPRECATION")
        val image = RectF().also { path.computeBounds(it, true) }.let {
            Sprite(it.left - 2f, it.top - 2f, it.right + 2f, it.bottom + 2f)
        }
    }
    private val patches = ArrayList<GrassPatch>()
    private val shelf = Print().apply {
        val ground = Path()
        val gravel = Path()
        val line = Path()
        var clumps = Path()
        var patchStart = -520f
        ground.moveTo(-520f, 1030f)
        var x = -520f
        var y = edge(x)
        ground.lineTo(x, y)
        while (x < 3000f) {
            val u = x + 60f + jitter(29f)
            val v = edge(u) + jitter(8f)
            val m = x + .62f*(u-x)
            val h = (y+v)*.5f - 12f
            ground.lineTo(m, h)
            ground.lineTo(u, v)
            line.moveTo(x,y)
            line.lineTo(m,h)
            line.lineTo(u,v)
            line.lineTo(m+5f, h+14f)
            line.close()
            gravel.moveTo(x,y)
            gravel.lineTo(m,h)
            gravel.lineTo(m + 9f,h + 38f+jitter(16f))
            gravel.lineTo(x - 16f,y + 26f)
            gravel.close()
            repeat(14) {
                val a = x + random.nextFloat()*(u-x)
                val b = edge(a) + 25f + jitter(19f)
                val length = 15f + jitter(13f)
                clumps.moveTo(a-4f,b+6f)
                clumps.quadTo(a-1f,b-7f,a+length*.65f,b-length)
                clumps.lineTo(a+1f,b+5f)
                clumps.close()
            }
            if (u - patchStart >= 195f || u >= 3000f) {
                patches.add(GrassPatch(clumps))
                clumps = Path()
                patchStart = u
            }
            x = u
            y = v
        }
        ground.lineTo(x,1030f)
        ground.close()
        part(bank) { addPath(ground) }
        part(grass) { addPath(gravel) }
        part(moss) { addPath(line) }
    }

    private val pines = floatArrayOf(
        -440f, -230f, 100f, 241f, 297f, 523f, 762f, 841f, 976f, 1032f,
        1404f, 1466f, 1592f, 1748f, 2065f, 2134f, 2249f, 2542f, 2605f, 2873f
    )
    private val heights = FloatArray(pines.size) { i ->
        when (i) {
            8 -> 335f
            9 -> 151f
            10 -> 227f
            11 -> 374f
            else -> 281f + jitter(135f)
        }
    }
    private val roots = FloatArray(pines.size) { edge(pines[it]) + 58f }
    private val pineOrder = pines.indices.sortedBy { roots[it] }.toIntArray()
    private val bloom = Print().apply {
        part(heath) {
            for (i in -3..3) {
                val dx = 8f*i
                moveTo(-4f, 1f)
                quadTo(dx*.3f, -29f, dx, -45f + 2f*abs(i))
                quadTo(dx*.5f, -24f, 3f, 0f)
                close()
            }
        }
        for (i in -1..1) {
            val x = i*16f
            val y = -47f - jitter(13f)
            part(grass) {
                moveTo(-1f,0f)
                lineTo(x-1f, y)
                lineTo(x+1f, y)
                lineTo(1f,0f)
                close()
            }
            part(if (i==0) daisy else thrift) {
                for (j in 0..5) {
                    val a = 1.0472f*j
                    addCircle(x+4.6f*cos(a), y+4.6f*sin(a), 3.2f, Path.Direction.CW)
                }
            }
            part(gold) { addCircle(x,y,3.3f,Path.Direction.CW) }
        }
    }
    private class Detail(val x: Float, val y: Float, val size: Float, val pitch: Float)
    private val details = Array(91) {
        val x = -520f + it*39f + jitter(15f)
        val y = edge(x) + 44f + random.nextFloat() * (970f-edge(x))
        Detail(x, y, .68f+jitter(.35f), .93f+jitter(.34f))
    }.sortedBy { it.y }

    fun foreground(c: Canvas, left: Float, offset: Float, width: Float, t: Float, s: VistaSettings, trees: Botany) {
        inlet(c, left + offset * .56f, width, t)
        val origin = left + offset
        val end = origin + width
        c.withTranslation(-origin, 0f) {
            shelf.draw(c)
            for (i in patches.indices) {
                val patch = patches[i]
                val bounds = patch.image.bounds
                if (bounds.right < origin || bounds.left > end) continue
                cache.draw(c, patch.image, cache.scale.coerceIn(1f, 2.3f), gpuOnly = true) {
                    it.drawPath(patch.path, meadow)
                }
            }
            // Both lists are already in ground order. Keep the original pine
            // index for its wind and shape even when a rock is drawn first.
            val treeCount = if (s.art.trees == TreeStyle.NONE) 0 else pineOrder.size
            val detailCount = if (s.art.details.isEmpty()) 0 else details.size
            var tree = 0
            var detail = 0
            while (tree < treeCount || detail < detailCount) {
                if (tree < treeCount && (detail == detailCount || roots[pineOrder[tree]] <= details[detail].y)) {
                    val i = pineOrder[tree++]
                    val x = pines[i]
                    val radius = when (s.art.trees) {
                        TreeStyle.CLASSIC, TreeStyle.SPRUCE, TreeStyle.FROST -> heights[i] * .4f + 8f
                        else -> 323f
                    }
                    if (x < origin - radius || x > end + radius) continue
                    val y = roots[i]
                    drawOval(x-39f, y-5f, x+18f, y+4f, heath)
                    trees.draw(c, s.art.trees, x, y, heights[i], t, s.wind, i)
                    continue
                }
                val i = detail++
                val item = details[i]
                if (item.x < origin-60f || item.x > end+60f) continue
                withTranslation(item.x, item.y) {
                    scale(if (i%2 == 0) item.size else -item.size, item.size*item.pitch)
                    if (s.art.detailAt(i) == DetailStyle.ROCK) {
                        drawOval(-55f, -7f, 58f, 6f, heath)
                        rockFace(c)
                    } else {
                        rotate(12f * s.wind * sin(t * 1.7f + i))
                        cache.draw(c, flowers, (cache.scale * 1.2f).coerceIn(1f, 4f), gpuOnly = true) {
                            bloom.draw(it)
                        }
                    }
                }
            }
        }
    }
}
