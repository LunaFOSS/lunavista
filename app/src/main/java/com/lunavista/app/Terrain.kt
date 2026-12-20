package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import androidx.core.graphics.withClip
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Layers below the sky. All horizontal positions are in the same panorama as the camera. */
internal class Terrain(seed: Int) {
    val sprites = SpriteCache()
    private val mountains = Ranges(seed, sprites)
    private val woods by lazy { Landscape(seed) }
    private val plants = Botany(seed, sprites)
    private val water = Water(seed, sprites)
    private val accents = Accents(sprites)
    private val lanterns by lazy(LazyThreadSafetyMode.NONE) { Lanterns(seed, sprites) }
    private var dusk = 0f
    private val desert by lazy { Desert(seed, sprites) }
    private val city by lazy { Skyline(seed, sprites) }
    private val garden by lazy { Garden(seed, sprites) }
    private val arctic by lazy { Arctic(seed, sprites) }
    private val meadow by lazy { Meadow(seed, sprites) }
    private val sakura by lazy { Sakura(seed, sprites) }
    private val shrine by lazy { Shrine(seed, sprites) }
    private val bamboo by lazy { Bamboo(seed, sprites) }
    private val coast by lazy { Lighthouse(seed, sprites) }
    private val shore = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val accent = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lamp = Paint()
    private val shape = Path()
    private val random = Random(seed)
    private val numbers = FloatArray(256) { random.nextFloat() }
    private val seedShift = if (seed == VistaSettings.DEFAULT_SEED) 0f else numbers[0] * 204f - 102f
    private var leaf = 0
    private var stem = 0
    private var bloom = 0
    private var yellow = 0
    private var metal = 0
    private var stone = 0
    private var edge = 0
    private var lampTone = 0

    fun light(d: Daylight, minutes: Float, mist: Float, scene: SceneKind, peaks: PeakStyle, winter: Boolean) {
        val lit = Illumination(minutes, d, mist)
        dusk = ((.93f - lit.day) / .78f).coerceIn(0f, 1f)
        mountains.light(d, mist, winter && peaks == PeakStyle.ROLLING)
        plants.light(d, mist)
        accents.light(lit)
        if (scene == SceneKind.FOREST || peaks == PeakStyle.CLASSIC) woods.light(d, mist)
        if (scene.hasWater) water.light(lit, scene)
        when (scene) {
            SceneKind.BEACH, SceneKind.LAKE, SceneKind.FOREST -> Unit // Only shared layers.
            SceneKind.DESERT -> desert.light(lit)
            SceneKind.CITY -> {
                city.light(d, minutes, mist)
                val alpha = (142 * (1f - lit.day)).toInt()
                lamp.shader = RadialGradient(0f, 0f, 73f, 0xffae34 or (alpha shl 24), 0xffae34, Shader.TileMode.CLAMP)
            }
            SceneKind.GARDEN -> garden.light(lit)
            SceneKind.MEADOW -> meadow.light(lit)
            SceneKind.ARCTIC -> arctic.light(lit)
            SceneKind.SAKURA -> sakura.light(lit)
            SceneKind.SHRINE -> shrine.light(lit)
            SceneKind.BAMBOO -> bamboo.light(lit, winter)
            SceneKind.COAST -> coast.light(lit)
        }
        leaf = lit(0x102639, 0x46443a, 0x548833)
        stem = lit(0x071324, 0x2e2a38, 0x205438)
        bloom = lit(0x864c8d, 0xf38ca3, 0xf85f69)
        yellow = lit(0xad8c73, 0xffbe6c, 0xffdb62)
        metal = lit(0x070c1e, 0x201c36, 0x283d56)
        stone = lit(0x13182e, 0x654556, 0x6d7786)
        edge = lit(0x373e62, 0xcc8981, 0xc0beb4)
        lampTone = lit(0xffd686, 0xffe2a1, 0xfff3dc)
        shore.shader = when (scene) {
            SceneKind.BEACH -> linear(746f, 1020f, lit(0x394160, 0xecac85, 0xffe4ae), lit(0x151d39, 0xab6861, 0xe9ae65))
            SceneKind.CITY -> linear(856f, 1000f, stone, metal)
            else -> linear(829f, 980f, leaf, stem)
        }
    }

    // Conservative bounds for opaque ground, with room for edge antialiasing.
    fun foregroundLimit(s: VistaSettings) = when (s.scene) {
        SceneKind.SAKURA, SceneKind.ARCTIC, SceneKind.BAMBOO, SceneKind.MEADOW -> 520f
        SceneKind.GARDEN -> 872f
        SceneKind.LAKE -> 888f
        SceneKind.COAST -> 920f
        SceneKind.FOREST -> if (s.nearbyTrees) woods.coveredBelow(rear = false) else 1000f
        // Even the highest tide recedes onto opaque sand by y=852.
        SceneKind.SHRINE, SceneKind.CITY, SceneKind.BEACH -> 856f
        SceneKind.DESERT -> 1000f
    }

    fun backgroundLimit(s: VistaSettings, front: Float) = when {
        s.scene == SceneKind.DESERT -> 520f
        s.scene == SceneKind.FOREST && s.distantTrees -> minOf(front, woods.coveredBelow(rear = true))
        else -> front
    }

    fun background(c: Canvas, width: Float, left: Float, offset: Float, s: VistaSettings,
                   seconds: Double, windSeconds: Double, sunX: Float) {
        val t = seconds.toFloat()
        val effects = s.art.accents
        val mountainX = left + offset * Ranges.PARALLAX
        val farX = left + offset * .245f
        fun distant(reflected: Boolean) {
            if (s.art.peaks == PeakStyle.CLASSIC) woods.mountains(c, mountainX)
            else mountains.draw(c, s.art.peaks, mountainX, width,
                compact = sprites.accelerated && (s.scene == SceneKind.BAMBOO ||
                    (s.scene == SceneKind.SAKURA && s.art.trees == TreeStyle.BLOSSOM) ||
                    s.scene == SceneKind.COAST || (s.scene == SceneKind.BEACH && s.art.trees == TreeStyle.PALM)))
            if (!reflected && AccentStyle.SKY_LANTERNS in effects) {
                lanterns.sky(c, width, left, offset, seconds, windSeconds, dusk, near = true)
            }
            if (s.scene == SceneKind.CITY) city.draw(c, farX, width, t)
            if (s.scene == SceneKind.LAKE) farBank(c, farX, width, s, t)
            if (s.scene == SceneKind.SHRINE) shrine.background(c, farX, width, t, s, plants)
            if (s.scene == SceneKind.COAST) coast.background(c, farX, width, t, s, plants)
            if (s.scene == SceneKind.GARDEN) garden.background(c, farX, width, t, s, plants)
        }
        // Mountains hide the far lanterns. Buildings can hide both layers.
        if (AccentStyle.SKY_LANTERNS in effects) {
            lanterns.sky(c, width, left, offset, seconds, windSeconds, dusk, near = false)
        }
        distant(reflected = false)
        if (s.scene.hasWater) {
            if (s.scene != SceneKind.BEACH) {
                // Reuse the distant scenery for its foreshortened reflection below the waterline.
                c.withClip(0f, 512f, width, 1000f) {
                    c.translate(0f, 512f)
                    c.scale(1f, -.68f)
                    c.translate(0f, -512f)
                    distant(reflected = true)
                }
            }
            water.draw(c, width, left + offset * .36f, sunX, t, s)
            // The boat sits at y=597. Put it between the distant and near floats.
            val floats = AccentStyle.TORO_NAGASHI in effects
            if (floats) lanterns.water(c, width, left, offset, seconds, windSeconds, dusk, s, near = false)
            if (AccentStyle.SAILBOAT in effects) accents.draw(c, width, left, offset, t, AccentStyle.SAILBOAT)
            if (floats) lanterns.water(c, width, left, offset, seconds, windSeconds, dusk, s, near = true)
        }
        if (AccentStyle.BALLOON in effects) accents.draw(c, width, left, offset, t, AccentStyle.BALLOON)
        if (AccentStyle.BIRDS in effects) accents.draw(c, width, left, offset, t, AccentStyle.BIRDS)
    }

    private fun farBank(c: Canvas, origin: Float, width: Float, s: VistaSettings, t: Float) {
        val style = s.art.trees
        val step = when (style) {
            TreeStyle.CLASSIC, TreeStyle.SPRUCE -> 18
            else -> 48
        }
        c.withTranslation(-origin, 0f) {
            ink.color = rgb(mix(stem, edge, .46f))
            c.drawRect(-500f, 506f, 2960f, 514f, ink)
            if (style == TreeStyle.NONE) return@withTranslation
            plants.grove(c, style, distant = true) { batch ->
                for (x in -400..2900 step step) {
                    if (x < origin - 72f || x > origin + width + 72f) continue
                    val j = (x + 400) / step
                    val h = 18f + numbers[j] * 32f + 25f * sin(x * .011f) * cos(x * .016f)
                    plants.draw(c, style, x.toFloat(), 511f, h, t, s.wind, j, true, batch)
                }
            }
        }
    }

    private fun rearOrigin(left: Float, offset: Float) = left + offset * .48f

    fun middle(c: Canvas, width: Float, left: Float, offset: Float, s: VistaSettings, t: Float) {
        if (s.scene == SceneKind.FOREST && s.distantTrees) {
            woods.woods(c, rearOrigin(left, offset), width, t, s.wind, true, plants, s.art.trees)
        }
        if (s.scene == SceneKind.DESERT) desert.draw(c, left, offset, width, t, s, plants)
    }

    fun front(c: Canvas, width: Float, left: Float, offset: Float, s: VistaSettings,
              seconds: Double, windSeconds: Double) {
        val t = seconds.toFloat()
        when (s.scene) {
            SceneKind.SAKURA -> sakura.draw(c, left, offset, width, t, s, plants)
            SceneKind.BAMBOO -> bamboo.draw(c, left, offset, width, t, s, plants)
            SceneKind.SHRINE -> shrine.foreground(c, left, offset, width, t, s, plants)
            SceneKind.COAST -> coast.foreground(c, left, offset, width, t, s, plants)
            SceneKind.GARDEN -> garden.foreground(c, left, offset, width, t, s, plants)
            SceneKind.MEADOW -> meadow.draw(c, left, offset, width, t, s, plants)
            SceneKind.ARCTIC -> arctic.draw(c, left, offset, width, t, s, plants)
            SceneKind.FOREST -> {
                // When the near ridge is off, its decorations rest on the remaining ridge.
                val origin = if (s.nearbyTrees) left + offset else rearOrigin(left, offset)
                ground(c, width, origin, s, t)
            }
            else -> ground(c, width, left + offset, s, t)
        }
        val selected = s.art.accents
        if (AccentStyle.PETALS in selected) accents.petals(c, width, seconds, windSeconds)
        if (AccentStyle.WHITE_PETALS in selected) accents.petals(c, width, seconds, windSeconds, white = true)
        if (AccentStyle.BUTTERFLIES in selected) accents.butterflies(c, width, offset, t)
        if (AccentStyle.FIREFLIES in selected) accents.fireflies(c, width, left, offset, t)
    }

    private val lakeBank by lazy {
        Path().apply {
            moveTo(-500f, 1000f)
            for (x in -500..2980 step 8) lineTo(x.toFloat(), bank(x.toFloat()))
            lineTo(2980f, 1000f)
            close()
        }
    }

    private fun ground(c: Canvas, width: Float, origin: Float, s: VistaSettings, t: Float) {
        val beach = s.scene == SceneKind.BEACH
        val urban = s.scene == SceneKind.CITY
        if (s.scene == SceneKind.DESERT) return
        if (s.scene == SceneKind.FOREST) {
            if (s.nearbyTrees) woods.woods(c, origin, width, t, s.wind, false, plants, s.art.trees)
            if (!s.nearbyTrees && !s.distantTrees) return
        }
        if (beach) water.tide(c, width, origin, t, s.wind, shore, s.art.water)
        c.withTranslation(-origin, 0f) {
            when (s.scene) {
                SceneKind.BEACH -> {
                    if (!sprites.accelerated || !sand.draw(c, sprites, minOf(3.5f, sprites.scale * 1.24f),
                            { target, i ->
                                if (i == 0) {
                                    ink.color = -1
                                    target.drawCircle(0f, 0f, 16f, ink)
                                } else shellArt(target, i == 1)
                            }) {
                            beachDetails(c, origin, width, s, this)
                        }) beachDetails(c, origin, width, s, null)
                }
                SceneKind.LAKE -> {
                    c.drawPath(lakeBank, shore)
                }
                SceneKind.CITY -> promenade(c, origin, width)
                else -> Unit
            }
            if (s.scene != SceneKind.FOREST && s.art.trees != TreeStyle.NONE) {
                for (i in 0..8) {
                    val centerPair = i == 4 || i == 5
                    val x = 1020f + (i - 4) * 403f + seedShift + when {
                        !centerPair -> (numbers[32 + i] - .5f) * 226f
                        beach && i == 4 && s.art.trees == TreeStyle.PALM -> -40f
                        beach && i == 5 -> 20f
                        else -> 0f
                    }
                    if (x < origin - 500f || x > origin + width + 500f) continue
                    val count = when {
                        beach && !centerPair && i % 3 == 0 -> 2
                        s.scene != SceneKind.LAKE -> 1
                        s.art.trees == TreeStyle.BROADLEAF -> 1
                        else -> 2 + (numbers[54 + i] * 2.9f).toInt()
                    }
                    for (j in count - 1 downTo 0) {
                        val root = x + j * (if (i % 2 == 0) -56f else 56f)
                        val y = when {
                            beach -> water.shoreline(root) + 125f
                            urban -> 908f
                            else -> bank(root) + 53f
                        }
                        val height = when {
                            beach -> when (i) {
                                4 -> 584f
                                5 -> 312f
                                else -> (245f + 362f * numbers[41 + i]) * if (j == 0) 1f else .63f
                            }
                            urban -> 213f + 132f * numbers[i]
                            else -> (275f + 191f * numbers[i] - j * 63f)
                        }
                        val variant = if (beach && centerPair) i - 2 else i + j
                        if (s.art.trees != TreeStyle.NONE) {
                            val radius = when (s.art.trees) {
                                TreeStyle.CLASSIC, TreeStyle.SPRUCE, TreeStyle.FROST -> height * .34f + 6f
                                TreeStyle.PALM -> height * 1.2f + 6f
                                else -> height * .83f + 6f
                            }
                            if (root + maxOf(radius, 28f) < origin ||
                                root - maxOf(radius, 28f) > origin + width) continue
                            ink.color = 0x36202036
                            c.drawOval(root - 27f, y - 5f, root + height * .24f, y + 6f, ink)
                            plants.draw(c, s.art.trees, root, y, height, t, s.wind, variant)
                        }
                    }
                }
            }
            if (s.art.details.isEmpty()) return@withTranslation
            for (i in 0 until 48) {
                val x = -447f + i * 71f + numbers[i] * 42f
                if (x < origin - 100f || x > origin + width + 100f) continue
                val y = 954f + numbers[i + 92] * 59f
                val size = .48f + .77f * numbers[i + 41]
                when (s.art.detailAt(i, beach)) {
                    DetailStyle.ROCK -> stone(c, x, y, size, i)
                    DetailStyle.MEADOW -> flowers(c, x, y, size, t, s.wind, i)
                    else -> Unit
                }
            }
        }
    }

    private fun bank(x: Float) = 834f + 33f * sin((x - 1170f) * .012f) + 10f * cos(x * .034f)

    private fun promenade(c: Canvas, origin: Float, width: Float) {
        val right = origin + width
        c.drawRect(origin, 844f, right, 1000f, shore)
        ink.color = rgb(metal)
        ink.alpha = 86
        for (i in 0..4) {
            val y = 851f + 10f * i + i * i * 6f
            c.drawRect(origin, y, right, y + 1.5f, ink)
        }
        ink.strokeWidth = 1.2f
        for (x in -500..2980 step 70) {
            if (x.toFloat() in (origin - 92f)..(right + 92f))
                c.drawLine(x.toFloat(), 844f, x - 80f, 1000f, ink)
        }
        ink.alpha = 255
        c.drawRect(origin, 758f, right, 765f, ink)
        c.drawRect(origin, 831f, right, 836f, ink)
        for (i in 0..90) {
            val x = 1316f + (i - 45) * 40f
            if (x < origin - 80f || x > right + 80f) continue
            ink.color = rgb(metal)
            c.drawRect(x - 2f, 762f, x + 2f, 848f, ink)
            if (i % 12 != 9) continue
            c.drawRect(x - 3f, 641f, x + 3f, 866f, ink)
            c.drawRoundRect(x - 7f, 804f, x + 7f, 868f, 3f, 3f, ink)
            c.drawCircle(x, 632f, 21f, ink)
            c.withTranslation(x, 632f) { c.drawCircle(0f, 0f, 73f, lamp) }
            ink.color = rgb(lampTone)
            c.drawCircle(x, 632f, 17f, ink)
        }
    }

    private val sand by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-20f, -20f, 20f, 20f), 3, tinted = true)
    }

    private fun beachDetails(c: Canvas, origin: Float, width: Float, s: VistaSettings, batch: SpriteBatch?) {
        for (i in 0..245) {
            val x = numbers[i] * 3130f - 335f
            if (x < origin - 10f || x > origin + width + 10f) continue
            val y = water.shoreline(x) + 47f + 240f * numbers[255 - i]
            if (y > 1006f) continue
            val r = 1.1f + numbers[(i + 5) % 256] * 3f
            val color = if (i % 2 == 0) 0x44fffbea else 0x375f3830
            if (batch != null) batch.add(0, x, y, r / 16f, .42f * r / 16f, color = color)
            else {
                ink.color = color
                c.drawOval(x - r, y - .42f * r, x + r, y + .42f * r, ink)
            }
        }
        if (DetailStyle.SHELLS !in s.art.details) return
        // Flatten shells vertically after rotation to keep their perspective aligned with the beach.
        for (i in 0 until 48) {
            if (i % 3 == 0) continue
            val x = -447f + i * 71f + numbers[i] * 42f
            if (x < origin - 24f || x > origin + width + 24f) continue
            val y = water.shoreline(x) + 69f + numbers[93 + i] * 111f
            val size = .48f + .77f * numbers[i + 41]
            val angle = numbers[i] * 160f - 80f
            if (batch != null) {
                batch.add(0, x + 2f * size, y + 1.5f * size * .73f,
                    size * 13f / 16f, size * 4.5f * .73f / 16f, color = 0x47382836)
                batch.add(if (i % 4 == 0) 1 else 2, x, y, size, degrees = angle, flattenY = .73f)
            } else c.withTranslation(x, y) {
                c.scale(size, size * .73f)
                ink.color = 0x47382836
                c.drawOval(-11f, -3f, 15f, 6f, ink)
                c.rotate(angle)
                shellArt(c, i % 4 == 0)
            }
        }
    }

    private fun shellArt(c: Canvas, star: Boolean) {
        if (star) {
            ink.color = rgb(mix(bloom, yellow, .37f))
            shape.rewind()
            for (i in 0..9) {
                val a = .62832f * i
                val r = if (i % 2 == 0) 17f else 6f
                if (i == 0) shape.moveTo(r, 0f) else shape.lineTo(r * cos(a), r * sin(a))
            }
            shape.close()
            c.drawPath(shape, ink)
            accent.color = rgb(yellow)
            for (i in 0..4) c.drawCircle(8f * cos(i * 1.2566f), 8f * sin(i * 1.2566f), 1.1f, accent)
        } else {
            val shell = mix(edge, yellow, .38f)
            for (i in -3..3) {
                c.rotate(i * 20f)
                ink.color = rgb(mix(shell, if (i % 2 == 0) 0xffffff else bloom, .23f))
                c.drawRoundRect(-3f, -11f, 3f, 6f, 3f, 3f, ink)
                c.rotate(-i * 20f)
            }
        }
    }

    private fun stone(c: Canvas, x: Float, y: Float, size: Float, index: Int) {
        c.withTranslation(x, y) {
            c.scale(size * if (index % 2 == 0) 1f else -1f, size)
            ink.color = 0x450c1021
            c.drawOval(-60f, -7f, 61f, 10f, ink)
            shape.rewind()
            shape.moveTo(-43f, 0f)
            shape.lineTo(-29f, -22f)
            shape.lineTo(12f, -31f)
            shape.lineTo(31f, -24f)
            shape.lineTo(45f, -1f)
            shape.lineTo(20f, 4f)
            shape.close()
            ink.color = rgb(stone)
            c.drawPath(shape, ink)
            shape.rewind()
            shape.moveTo(-43f, 0f)
            shape.lineTo(-29f, -22f)
            shape.lineTo(12f, -31f)
            shape.lineTo(-15f, -16f)
            shape.close()
            ink.color = rgb(edge)
            c.drawPath(shape, ink)
        }
    }

    private val wildflowers by lazy(LazyThreadSafetyMode.NONE) { Wildflowers(numbers) }

    private val petals = Path().apply {
        for (i in 0..4) {
            val a = i * 1.2566f
            addCircle(cos(a), sin(a), .83f, Path.Direction.CW)
        }
    }

    private fun flowers(c: Canvas, x: Float, y: Float, size: Float, t: Float, wind: Float, index: Int) {
        val gust = wind * (12f + 18f * sin(t * 1.8f + x * .03f))
        if (sprites.accelerated && wildflowers.draw(c, sprites, petals, leaf, stem, bloom, yellow,
                x, y, size, gust, index)) return
        val radius = size * 5f
        for (i in 0..9) {
            val dx = (i - 5f) * 10f + gust
            val tip = x + dx * size
            val high = y - size * (25f + 65f * numbers[index + i * 14])
            shape.rewind()
            shape.moveTo(x - 4f, y + 4f)
            shape.quadTo(x + dx * .32f, high + 8f, tip, high)
            shape.quadTo(x + dx * .40f, high + 12f, x + 6f, y)
            shape.close()
            ink.color = rgb(if (i % 3 == 0) leaf else stem)
            c.drawPath(shape, ink)
            if (i % 4 == 1) {
                accent.color = rgb(if (i % 2 + index % 3 == 1) bloom else yellow)
                c.withTranslation(tip, high) {
                    scale(radius, radius)
                    rotate(x * 57.29578f)
                    drawPath(petals, accent)
                }
                ink.color = rgb(stem)
                c.drawCircle(tip, high, radius * .5f, ink)
            }
        }
    }
}
