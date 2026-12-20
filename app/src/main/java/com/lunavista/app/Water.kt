package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.core.graphics.withTranslation
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

internal class Water(seed: Int, private val cache: SpriteCache) {
    private val base = Paint()
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var waves: WaveMesh? = null
    private val tideLayers by lazy(LazyThreadSafetyMode.NONE) { Array(6) { Path() } }
    private val random = Random(seed xor 119)
    private val glints = FloatArray(256) { random.nextFloat() }
    private val highlights by lazy(LazyThreadSafetyMode.NONE) {
        SpriteBatch(RectF(-19f, -4f, 19f, 4f), 2, glints.size, tinted = true, permanent = true)
    }
    // The two ripples advance by a constant angle at each 18-unit sample.
    private val sinStep = sin(18.0 * .018)
    private val cosStep = cos(18.0 * .018)
    private val sinFine = sin(18.0 * .033)
    private val cosFine = cos(18.0 * .033)
    private var shine = 0
    private var deep = 0
    private var foam = 0
    private var shimmer = 0

    fun light(tone: Illumination, kind: SceneKind) {
        val ocean = kind == SceneKind.BEACH || kind == SceneKind.COAST
        val lake = kind == SceneKind.LAKE
        val horizon = tone(0x333f81, 0xd594ab, if (ocean) 0x559dbe else 0x9ac4c9)
        deep = tone(0x0c2146, 0x514989, if (ocean) 0x1665a3 else 0x295a78)
        val middle = tone(0x15335b, 0x7875ab, when {
            ocean -> 0x1facc4
            lake -> 0x398b9f
            else -> 0x487e95
        })
        val edge = tone(0x14445a, 0xab8ba8, if (ocean) 0x79e4cd else 0x387881)
        fun tint(value: Int, alpha: Int) = value or ((when (kind) {
            SceneKind.BEACH -> 255
            SceneKind.COAST -> (alpha + 255) / 2
            else -> alpha
        }) shl 24)
        base.shader = LinearGradient(0f, 512f, 0f, 915f,
            intArrayOf(tint(horizon, 110), tint(deep, 103), tint(middle, 145), tint(edge, 239), rgb(edge)),
            if (ocean) floatArrayOf(0f, .053f, .23f, .58f, 1f)
            else floatArrayOf(0f, .18f, .52f, .80f, 1f), Shader.TileMode.CLAMP)
        shine = tone(0xc4d6ff, 0xffda94, 0xfffada)
        foam = tone(0x74a2cb, 0xffd4cc, 0xf4ffef)
        shimmer = tone(0x5f75bd, 0xffb5b2, 0xa5feff)
    }

    fun draw(c: Canvas, width: Float, origin: Float, sunX: Float, t: Float, s: VistaSettings) {
        val style = s.art.water
        val ocean = s.scene == SceneKind.BEACH
        val time = t * (.55f + 1.5f * s.wind)
        c.drawRect(0f, 512f, width, 1000f, base)
        c.drawRect(0f, 512f, width, 513.3f, paint(foam, 117))
        val graphic = style == WaterStyle.INK
        val amp = when (style) {
            WaterStyle.SWELL -> 1f
            WaterStyle.INK -> .62f
            WaterStyle.SILK -> .31f
        }
        // Low strips move in and out of phase. Advance the two unit vectors
        // along each strip instead of calling sine twice per vertex.
        val start = (origin / 18f).toInt() * 18f - 36f
        val count = (width / 18f).toInt() + 6
        val rows = 12
        val mesh = if (cache.accelerated && Build.VERSION.SDK_INT >= 29) {
            waves?.takeIf { it.samples == count + 1 } ?: WaveMesh(count + 1, rows).also { waves = it }
        } else null
        mesh?.begin(cache.scale)
        for (i in 0 until rows) {
            val z = (i + .5f) / rows
            val y = 514f + z * z * (if (ocean) 260f else 390f)
            val depth = (.88f + z * z * 7f) * amp
            val phase = time * (.69f + z * .65f) * (if (i % 2 == 0) 1 else -1) + i
            val bottom = y + 1.6f * depth
            val color = (if (i % 3 == 1) deep else shimmer) or ((if (graphic) 112 else 48) shl 24)
            if (mesh == null) path.rewind()
            val a = phase + start * .018
            val b = phase * .74f + start * .033
            var u = sin(a)
            var v = cos(a)
            var p = sin(b)
            var q = cos(b)
            for (j in 0..count) {
                val x = start + j * 18f
                val crest = y + depth * (u + .45 * p).toFloat()
                if (mesh != null) mesh.point(x - origin, crest, bottom, color)
                else if (j == 0) path.moveTo(x - origin, crest) else path.lineTo(x - origin, crest)
                val nextU = u * cosStep + v * sinStep
                val nextP = p * cosFine + q * sinFine
                v = v * cosStep - u * sinStep
                q = q * cosFine - p * sinFine
                u = nextU
                p = nextP
            }
            if (mesh == null) {
                path.lineTo(width + 65f, bottom)
                path.lineTo(-65f, bottom)
                path.close()
                ink.color = color
                c.drawPath(path, ink)
            }
        }
        mesh?.draw(c)
        val limit = if (ocean) 260f else 378f
        val reflectSky = s.art.sky != SkyStyle.NONE
        // Tint and scale shared masks per glint, keeping overlapping highlights in draw order.
        if (cache.accelerated && cache.scale >= 1f && highlights.draw(c, cache, 2f, { target, i ->
            ink.color = Color.WHITE
            if (i == 0) target.drawOval(-16f, -1.5f, 16f, 1.5f, ink)
            else target.drawRect(-16f, -2f, 16f, 2f, ink)
        }) {
            glints(width, origin, sunX, time, graphic, amp, limit, reflectSky) { x, y, half, h, color ->
                if (graphic) add(1, x, y + h, half / 16f, h / 2f, color = color)
                else add(0, x, y, half / 16f, h / 1.5f, color = color)
            }
        }) return
        glints(width, origin, sunX, time, graphic, amp, limit, reflectSky) { x, y, half, h, color ->
            ink.color = color
            if (graphic) c.drawRect(x - half, y, x + half, y + h * 2f, ink)
            else c.drawOval(x - half, y - h, x + half, y + h, ink)
        }
    }

    private inline fun glints(width: Float, origin: Float, sunX: Float, time: Float, graphic: Boolean,
                              amp: Float, limit: Float, reflectSky: Boolean,
                              draw: (Float, Float, Float, Float, Int) -> Unit) {
        for (i in glints.indices) {
            val u = glints[i]
            val v = glints[(i + 79) % 256]
            val z = u * u
            val reflect = i < 79 && reflectSky
            val center = if (reflect) sunX + (v - .5f) * (36f + 122f * z) else v * 2900f - 220f - origin
            // At most 33 units wide either side of center, plus 11 of drift.
            if (center < -45f || center > width + 45f) continue
            val phase = i * .941f + time * (1f + u)
            val rise = sin(phase)
            val glimmer = .5f + .5f * rise
            val x = center + rise * (if (reflect) 8f else 11f)
            val half = (if (reflect) 2f + glimmer * 14f else 6f + 15f * glimmer) * (.53f + z)
            if (x + half < -1f || x - half > width + 1f) continue
            val y = 514f + z * limit + (z * 4f + .5f) * cos(phase) * amp
            val h = (.68f + z * 1.4f) * if (graphic) 1.46f else 1f
            val color = if (reflect) shine else if (i % 3 == 0) deep else shimmer
            val alpha = if (reflect) (40f + 173f * glimmer) * (1f - .9f * z) else 37f + 81f * glimmer
            draw(x, y, half, h, color or (alpha.toInt() shl 24))
        }
    }

    private fun paint(color: Int, alpha: Int): Paint {
        ink.color = color or (alpha shl 24)
        return ink
    }

    // Continuous beach tide line, evaluated in world space so sand and foam track the same pan.
    fun shoreline(x: Float) = 758f + 37f * sin((x - 1110f) * .007f) + 17f * sin(x * .013f)

    fun tide(c: Canvas, width: Float, origin: Float, t: Float, wind: Float, sand: Paint, style: WaterStyle) {
        val time = t * (1f + wind)
        val rise = if (style == WaterStyle.SILK) 4f else 14f
        val start = (origin / 9f).toInt() * 9f - 27f
        val count = (width / 9f).toInt() + 7
        // All six layers follow the same tide. Sample each point once.
        val layers = tideLayers
        for (p in layers) p.rewind()
        for (i in 0..count) {
            val x = start + 9f * i
            val wave = rise * (sin(.79f * time + x * .009f) + .44f * sin(time * 1.17f - x * .029f))
            val lace = 2.15f * sin(x * .224f + time) + 2.23f * cos(x * .14f + time * 2f)
            val shore = shoreline(x)
            for (layer in layers.indices) {
                val y = when (layer) {
                    0 -> shore - 64f - 15f * sin(.03f * x - time) + wave * .5f
                    1 -> shore - 26f + wave + lace
                    2 -> shore - 12f + wave + lace * .5f
                    3 -> shore + wave + lace
                    4 -> shore + wave + 7f + lace * .89f
                    else -> shore + 34f + 5f * sin(x * .03f)
                }
                if (i == 0) layers[layer].moveTo(x, y) else layers[layer].lineTo(x, y)
            }
        }
        // Opaque sand starts no lower than y=844, dry sand by y=851.
        // Stop the translucent foam and wet tint shortly below those edges.
        for (layer in layers.indices) {
            val bottom = if (layer < 5) 856f else 1001f
            layers[layer].lineTo(start + 9f * count, bottom)
            layers[layer].lineTo(start, bottom)
            layers[layer].close()
        }
        c.withTranslation(-origin, 0f) {
            drawPath(layers[0], paint(foam, 69))
            drawPath(layers[1], paint(foam, 149))
            drawPath(layers[2], paint(deep, 54))
            drawPath(layers[3], paint(foam, 240))
            drawPath(layers[4], sand)
            drawPath(layers[4], paint(deep, 53))
            drawPath(layers[5], sand)
        }
    }
}
