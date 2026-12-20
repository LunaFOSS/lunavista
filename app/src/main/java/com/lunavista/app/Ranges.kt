package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Build paths for the selected peak style once, then update their gradients as the light changes. */
internal class Ranges(private val seed: Int, private val cache: SpriteCache) {
    companion object {
        const val PARALLAX = .122f
    }

    private var viewWidth = 0f
    private var viewScale = 0f
    private var compactStrip = false
    private lateinit var skyline: Sprite
    private lateinit var footer: Paint
    private var stripDensity = 1f
    private class Shape(val path: Path, val ink: Paint, val left: Float, val right: Float)
    private class Wash(
        val y0: Int, val y1: Int, val top: Int, val base: Int, val darkTop: Int, val darkBase: Int
    ) {
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    }

    private val shapes = ArrayList<Shape>()
    private val washes = ArrayList<Wash>()
    private val bounds = RectF()
    private var current = PeakStyle.NONE
    private var sky = Daylight.at(720f)
    private var fog = 0f
    private var snow = false
    private var random = Random(seed)
    private fun jitter(amount: Float) = (random.nextFloat() * 2f - 1f) * amount

    private fun wash(
        y0: Int, y1: Int, top: Int, base: Int, darkTop: Int = 0x090f29, darkBase: Int = 0x192346
    ): Paint {
        val wash = Wash(y0, y1, top, base, darkTop, darkBase)
        washes.add(wash)
        return wash.ink
    }

    fun light(light: Daylight, mist: Float, winter: Boolean) {
        snow = winter
        sky = light
        fog = mist
        // The zenith's green channel approximates the brightness of the selected sky palette.
        val sun = (((light.zenith shr 8) and 255) / 225f).coerceIn(0f, 1f)
        val dawn = (1f - abs(sun - .49f) * 2f).coerceIn(0f, 1f)
        val air = mix(light.haze, mix(0x242a45, 0xabb7c0, sun), mist * .79f)
        fun tint(day: Int, night: Int): Int {
            // Preserve the overlap of the rolling hills in winter, with pale
            // snowfields catching more skylight than the wooded slopes.
            val noon = if (snow) mix(0x40618d, 0xf5fcff, (((day shr 8) and 255) - 80) / 125f) else day
            val color = mix(night, noon, sun * (1.43f - .43f * sun))
            return mix(mix(color, light.horizon, dawn * .37f), air, mist * .62f)
        }
        for (w in washes) {
            w.ink.shader = linear(w.y0.toFloat(), w.y1.toFloat(),
                tint(w.top, w.darkTop), tint(w.base, w.darkBase))
        }
    }

    fun draw(c: Canvas, style: PeakStyle, origin: Float, width: Float, compact: Boolean) {
        if (style == PeakStyle.NONE || style == PeakStyle.CLASSIC) return
        if (style != current) {
            viewWidth = 0f
            current = style
            shapes.clear()
            washes.clear()
            random = Random(seed)
            when (style) {
                PeakStyle.FUJI -> fuji()
                PeakStyle.ALPINE -> alpine()
                PeakStyle.ROLLING -> rolling()
                PeakStyle.MESAS -> mesas()
                PeakStyle.ISLANDS -> islands()
                else -> return
            }
            light(sky, fog, snow)
        }
        c.withTranslation(-origin, 0f) {
            val islands = style == PeakStyle.ISLANDS
            if (cache.scale < 1f || (islands && !cache.accelerated)) {
                drawShapes(c, origin, origin + width)
                return@withTranslation
            }

            // The camera travels only a fraction of a page at mountain depth.
            // One strip covers every visible summit and its lake reflection.
            if (viewWidth != width || viewScale != cache.scale || compactStrip != compact) {
                compactStrip = compact
                viewWidth = width
                viewScale = cache.scale
                val half = width * .5f + maxOf(WORLD - width, 320f) * .5f * PARALLAX + 4f
                val top = when (style) {
                    PeakStyle.ISLANDS -> 435f
                    PeakStyle.ALPINE -> 191f
                    PeakStyle.ROLLING -> 282f
                    else -> 225f
                }
                skyline = Sprite(WORLD / 2 - half, top, WORLD / 2 + half, if (islands) 522f else 552f, 1_440_000)
                val area = skyline.bounds.width() * skyline.bounds.height()
                // Reserve room for the moving canopy, cliffs and foreground
                // artwork when these overlap the distant slopes.
                val budget = if (compact) 570_000f else 1_425_000f
                stripDensity = minOf(cache.scale, 2040f / (half * 2), sqrt(budget / area))
            }
            // Below the last valley every column has the very same gradient.
            // The overlap is wholly behind opaque paint, avoiding a texture seam.
            if (!islands) c.drawRect(origin, 546f, origin + width, 820f, footer)
            cache.draw(c, skyline, stripDensity) { target ->
                drawShapes(target, skyline.bounds.left, skyline.bounds.right)
            }
        }
    }

    private fun drawShapes(c: Canvas, first: Float, last: Float) {
        for (i in shapes.indices) {
            val s = shapes[i]
            if (s.right >= first && s.left <= last) c.drawPath(s.path, s.ink)
        }
    }

    @Suppress("DEPRECATION")
    private fun add(path: Path, ink: Paint) {
        path.computeBounds(bounds, true)
        shapes.add(Shape(path, ink, bounds.left, bounds.right))
    }

    // Local coordinates span -100..100 horizontally and 0..100 from summit to foot.
    // Trim strata and facets once at creation to avoid issuing clipPath calls every frame.
    private inner class Rock(
        val x: Float, val y: Float, val radius: Float, val bottom: Float, val lean: Float = 0f
    ) {
        private var outline: Path? = null
        fun face(ink: Paint, vararg points: Int) {
            val path = Path()
            for (i in points.indices step 2) {
                val v = points[i + 1] * .01f
                val px = x + radius * points[i] * .01f + lean * v
                val py = y + (bottom - y) * v
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            path.close()
            val rim = outline
            if (rim == null) outline = path
            else if (!path.op(rim, Path.Op.INTERSECT) || path.isEmpty) return
            add(path, ink)
        }
    }

    private fun ridge(ink: Paint, step: Int = 6, bottom: Float = 820f, height: (Float) -> Float) {
        val p = Path()
        if (bottom == 820f) footer = ink
        p.moveTo(-520f, bottom)
        for (x in -520..3000 step step) p.lineTo(x.toFloat(), height(x.toFloat()))
        p.lineTo(3000f, bottom)
        p.close()
        add(p, ink)
    }

    private fun alpine() {
        val far = wash(266, 483, 0x85a8bf, 0xcce8e8, 0x131936, 0x232b55)
        val stone = wash(217, 525, 0x486788, 0xb6d7d9)
        val shelf = wash(220, 475, 0x86adbf, 0xc8e0e2, 0x18223f, 0x253055)
        val fold = wash(235, 505, 0x2b476b, 0x90b8c8, 0x050b20, 0x141d3a)
        val ice = wash(211, 403, 0xfefdf2, 0xcce7eb, 0x596489, 0x263158)
        val blueIce = wash(229, 365, 0xcde4f0, 0x87acc7, 0x323f68, 0x1e2949)
        val foothill = wash(370, 557, 0x426788, 0x9bbebc)
        val near = wash(420, 663, 0x315775, 0x78a3a9, 0x060c21, 0x0b1430)
        val phase = jitter(95f)
        ridge(far, 8, 472f) { x ->
            302f + 27f * sin(x * .023f) + 18f * cos((x + phase) * .044f) + jitter(10f)
        }
        fun summit(at: Int, top: Int, span: Int, tall: Boolean) {
            val r = Rock(at + jitter(20f), top + jitter(14f), span + jitter(28f), 534f, jitter(52f))
            with(r) {
                val shoulder = random.nextInt(20, 32)
                face(stone, -106,100, -79,70, -65,61, -60,51, -54,50, -42,32, -36,35, -31,27,
                    -27,28, -18,15, -12,14, -6,4, -2,5, 0,0, 4,3, 8,12, 16,18, 21,shoulder,
                    26,shoulder-3, 31,31, 37,40, 40,39, 50,53, 62,57, 71,71, 80,75, 108,100)
                face(shelf, -110,105, -110,-5, 0,-5, -6,24, -19,49, -19,43, -35,69,
                    -34,59, -51,77, -48,68, -84,100)
                face(fold, 0,1, 6,18, 12,23, 10,27, 26,56, 16,48, 37,83, 4,48, -7,61,
                    1,40, -3,42, 2,25, -4,27)
                face(fold, 25,shoulder, 37,48, 35,46, 63,86, 33,57, 21,53, 30,51)
                face(stone, -40,33, -34,39, -23,32, -42,58, -44,53, -72,86)
                if (tall) {
                    face(blueIce, -46,-2, 56,-2, 54,49, 30,32, 35,42, 20,29, 24,37, 6,22,
                        4,23, 9,36, -5,27, -18,44, -22,34, -37,46)
                    face(ice, -52,-4, 1,-4, -1,9, -7,16, -5,20, -18,34, -15,24,
                        -27,36, -25,30, -40,42, -36,35, -51,45)
                    face(ice, -2,1, 4,4, 7,10, 21,26, 16,24, 6,14)
                    face(ice, -31,42, -46,59, -40,48, -48,54, -41,43, -41,48)
                } else {
                    face(shelf, 0,0, 25,38, 7,19, 4,21)
                }
            }
        }
        for (x in -210..2850 step 445) summit(x, random.nextInt(248, 296), 314, true)
        summit(1378, 261, 245, true)
        summit(1142, 215, 309, true)
        summit(918, 329, 207, false)
        summit(1525, 341, 234, false)
        ridge(foothill, 11, 518f) { x ->
            418f + 28f * sin((x + phase) * .017f) + 12f * cos(x * .032f) + jitter(4f)
        }
        ridge(near, 7) { x ->
            470f + 27f * sin((x + phase) * .012f) + 9f * cos(x * .020f) + jitter(1.8f)
        }
    }

    private fun fuji() {
        val blue = wash(237, 485, 0x4261b1, 0xc0d9f9, 0x252456, 0x575581)
        val lilac = wash(242, 446, 0x8c89de, 0xe1e5ff, 0x39376d, 0x756da5)
        val ravine = wash(260, 440, 0x324c9b, 0x9cb7eb, 0x191941, 0x464970)
        val snow = wash(229, 335, 0xffffff, 0xfff5fa, 0xc2d6ff, 0x767db8)
        val ice = wash(235, 340, 0xddeafe, 0x9fbef3, 0x6479ba, 0x3c5191)
        val mist = wash(390, 560, 0x97a8d5, 0xfbe2f3, 0x343360, 0x63597e)
        val pines = wash(441, 620, 0x677fb5, 0xdbbddc, 0x21214e, 0x544571)
        ridge(mist, 9, 473f) { x -> 397f + 17f * sin(x * .015f) + 9f * cos(x * .044f) + jitter(2f) }
        // The wide concave skirt rises into a narrow, broken crater rim.
        with(Rock(1230f, 234f, 484f, 486f)) {
            face(blue, -100,100, -75,87, -53,72, -35,55, -24,41, -15,26,
                -9,14, -5,3, -4,1, -3,2, -2,1, 0,2, 3,0, 5,2, 12,21, 21,39,
                29,50, 41,63, 59,77, 78,89, 100,100)
            face(lilac, -103,101, -103,-4, 1,-4, -2,22, -14,58, -10,51, -29,78, -73,100)
            face(blue, -5,11, -7,29, -20,54, -34,65, -24,55, -27,57, -13,39)
            face(ravine, 2,7, 4,22, 9,40, 14,50, 10,46, 24,72, 12,60, 6,45)
            face(ravine, 7,13, 17,32, 20,42, 37,64, 23,53, 27,60, 15,43)
            face(ice, -30,-3, 30,-3, 22,40, 10,22, 13,33, 8,24, 10,36, 7,31,
                5,20, 4,25, 2,17, 0,35, -1,28, -4,44, -7,24, -12,30, -20,40, -23,38)
            face(snow, -30,-4, 21,-4, 8,8, 5,6, 3,9, 8,23, 2,12, 0,21, -1,14,
                -4,32, -4,19, -7,27, -6,16, -9,26, -14,33, -10,23, -19,35,
                -25,45, -25,29)
            face(snow, -6,27, -9,39, -19,53, -12,40)
            face(ice, 6,26, 8,31, 10,41, 7,35)
        }
        ridge(mist, 6, 505f) { x -> 439f + 16f * cos((x - 1230f) * .019f) + 6f * sin(x * .041f) + jitter(1.5f) }
        ridge(pines, 4) { x -> 471f + 15f * cos((x - 1250f) * .018f) + 7f * sin(x * .037f) + jitter(2f) }
    }

    private fun rolling() {
        val ridges = arrayOf(
            wash(294, 443, 0x83a9ac, 0xc7ded1, 0x1b2346, 0x272e54),
            wash(314, 465, 0x679a95, 0xafcdb1, 0x121e3c, 0x222e4c),
            wash(355, 488, 0x528778, 0x96bb93, 0x0e1d36, 0x1a2843),
            wash(398, 539, 0x37736a, 0x77a880, 0x0a162d, 0x17283b),
            wash(441, 655, 0x245959, 0x608c66, 0x081125, 0x132238)
        )
        val light = arrayOf(
            wash(345, 468, 0x9db676, 0x759b77, 0x1a2941, 0x16253c),
            wash(374, 524, 0xbccb78, 0x83a568, 0x233145, 0x112034),
            wash(438, 564, 0x97b963, 0x5e904e, 0x1a2e3d, 0x142339)
        )
        for (n in ridges.indices) {
            val phase = jitter(380f)
            val offset = jitter(140f)
            fun hill(x: Float): Float {
                val u = x + phase
                return 330f + n * 36f + 23f * sin(u * (.015f - n * .0014f)) +
                    11f * cos(u * .021f + offset) + 4f * cos(u * .037f)
            }
            // The next opaque ridge covers everything below its lowest point.
            // Its three waves have amplitudes 23 + 11 + 4. Keep an extra 8 units
            // of overlap for antialiasing, also in the foreshortened reflection.
            val bottom = if (n == ridges.lastIndex) 820f else 330f + (n + 1) * 36f + 38f + 8f
            ridge(ridges[n], 5, bottom, ::hill)
            if (n < 2) continue
            val fields = Path()
            val pines = Path()
            var x = -483f
            while (x < 2900f) {
                val length = 190f + jitter(57f)
                val size = 12f + n * 2.5f + jitter(8f)
                fields.moveTo(x, hill(x))
                for (i in 1..48) {
                    val px = x + length * i / 48
                    fields.lineTo(px, hill(px))
                }
                for (i in 47 downTo 0) {
                    val px = x + length * i / 48
                    fields.lineTo(px, hill(px) + size * sin(i * .06545f))
                }
                fields.close()
                var px = x + length * random.nextFloat()
                repeat(random.nextInt(2, 7)) {
                    val py = hill(px) + 1f
                    val h = (3f + 2f * n) * (1f + jitter(.5f))
                    val w = h * .15f
                    pines.moveTo(px - w, py)
                    pines.quadTo(px - w, py - h * .72f, px, py - h)
                    pines.quadTo(px + w, py - h * .66f, px + w, py)
                    pines.close()
                    px += w * 2f + random.nextFloat() * 10
                }
                x += length + 146f + jitter(81f)
            }
            add(fields, light[n - 2])
            add(pines, ridges[n])
        }
    }

    private fun mesas() {
        val far = wash(340, 517, 0xba6960, 0xf4bf87, 0x201634, 0x2f2450)
        val cliff = wash(244, 514, 0xa13a2b, 0xda7950, 0x1b1025, 0x351f39)
        val shadow = wash(258, 525, 0x672439, 0xb34d3a, 0x0d0a1e, 0x281430)
        val lit = wash(239, 504, 0xffb454, 0xe3612a, 0x48243b, 0x40213a)
        val rim = wash(225, 452, 0xffdf90, 0xf98941, 0x68405c, 0x442944)
        val stripe = wash(252, 470, 0xcf6239, 0x9e3826, 0x311333, 0x23112a)
        val apron = wash(430, 550, 0xc6542d, 0xffb356, 0x210e23, 0x41203b)
        val sand = wash(473, 691, 0x963025, 0xeb8040, 0x140d22, 0x301632)
        ridge(far, 12, 502f) { x ->
            val q = (sin(x * .019f) * 1.6f + .64f * cos(x * .048f)).coerceIn(-1f, 1f)
            404f + 39f * q + 12f * sin(x * .009f) + jitter(2f)
        }
        fun butte(at: Int, top: Int, span: Int, tower: Boolean) {
            val crown = if (tower) 15 else random.nextInt(30, 48)
            val a = -crown
            val b = crown
            val ledge = random.nextInt(54, 67)
            with(Rock(at + jitter(9f), top + jitter(13f), span + jitter(6f), 535f, jitter(15f))) {
                face(cliff, -110,100, a-21,72, a-13,71, a-10,ledge, a-6,ledge-3, a-3,31,
                    a,30, a,15, a-3,14, a-3,8, a,7, a+1,1, -8,2, -6,0, b,0, b+1,6,
                    b+4,7, b+2,15, b,18, b+1,39, b+4,40, b+8,ledge, b+15,ledge+1,
                    b+21,69, b+35,76, b+43,77, 110,100)
                face(lit, -115,-1, a/3,0, a/3,10, a/2,11, a/2,38, a/2-5,42,
                    a/2-4,ledge, a/2+7,ledge, a-3,79, -85,100, -117,100)
                face(shadow, b/3,0, 116,-5, 116,102, 51,100, 11,79, b+2,74,
                    b/3+4,55, b/3+6,30, b/3,27)
                face(stripe, -93,19, 95,15, 95,18, -93,22)
                face(stripe, -94,48, 96,50, 96,55, -94,53)
                face(rim, -62,-2, 57,-2, 57,2, -62,5)
                face(rim, a-13,26, a+3,21, a+2,47, a-6,55)
                face(shadow, -3,11, 1,15, -2,44, -2,67, -7,74, -6,47)
                face(lit, -65,73, -22,68, -12,68, -46,76, -58,82)
            }
        }
        for (x in -250..2870 step 387) butte(x, random.nextInt(297, 353), 203, false)
        butte(1362, 249, 154, false)
        butte(1454, 277, 83, true)
        butte(1076, 285, 146, false)
        butte(1159, 269, 79, true)
        butte(1201, 334, 47, true)
        ridge(apron, 7, 519f) { x -> 470f + 13f * cos(x * .022f) + 7f * sin(x * .041f) + jitter(2f) }
        ridge(sand, 8) { x -> 492f + 12f * sin(x * .013f) + 5f * cos(x * .023f) }
    }

    private fun islands() {
        val distant = wash(440, 514, 0x5198a5, 0x96c1bc, 0x151d38, 0x24345a)
        val rock = wash(441, 515, 0x20596a, 0x41858a, 0x091024, 0x152749)
        val glint = wash(449, 514, 0x609b86, 0x6fa298, 0x172540, 0x183354)
        val trees = wash(436, 499, 0x24655b, 0x397a6b, 0x101e35, 0x0a1931)
        fun cliff(at: Int, top: Int, span: Int) {
            val x = at + jitter(7f)
            val y = top + jitter(5f)
            with(Rock(x, y, span + jitter(5f), 517f)) {
                face(rock, -100,100, -90,83, -69,73, -58,59, -45,57, -31,22, -27,19,
                    -23,5, -9,8, 0,0, 11,12, 22,9, 29,18, 33,51, 45,52,
                    52,65, 57,62, 69,81, 88,86, 98,100)
                face(glint, -113,101, -76,0, -8,0, -33,68, -20,59, -44,77, -79,101)
                face(glint, 10,3, 21,13, 8,62, 6,65)
                face(trees, -76,-3, 80,-3, 75,77, 44,56, 29,60, 28,34, 4,42,
                    5,25, -11,34, -19,26, -40,59, -57,67, -77,79)
            }
        }
        // A low, open channel keeps the solar disc in view at the horizon.
        with(Rock(1024f + jitter(15f), 461f + jitter(4f), 159f, 516f)) {
            face(distant, -100,100, -81,70, -55,63, -29,12, -19,14, -16,0, 0,13,
                11,37, 37,48, 69,84, 89,85, 100,100)
        }
        cliff(1096, 462, 102)
        cliff(1169, 493, 42)
        cliff(1514, 446, 133)
        cliff(1407, 473, 61)
    }
}
