package com.lunavista.app

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.withTranslation
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

/** Three banks of buildings around a sheltered harbor. The quay is at y=512. */
internal class Skyline(seed: Int, private val cache: SpriteCache) {
    private class Block(val left: Float, val right: Float, var top: Float = 512f) {
        val face = Path()
        val shade = Path()
        val trim = Path()
        val darkWindows = Path()
        val coolWindows = Path()
        val warmWindows = Path()

        fun draw(c: Canvas, p: Facade) {
            c.drawPath(face, p.face)
            c.drawPath(shade, p.shade)
            c.drawPath(trim, p.trim)
            c.drawPath(darkWindows, p.dark)
            c.drawPath(coolWindows, p.cool)
            c.drawPath(warmWindows, p.warm)
        }
    }

    private class Facade {
        val face = Paint(Paint.ANTI_ALIAS_FLAG)
        val shade = Paint(Paint.ANTI_ALIAS_FLAG)
        val trim = Paint(Paint.ANTI_ALIAS_FLAG)
        val dark = Paint(Paint.ANTI_ALIAS_FLAG)
        val cool = Paint(Paint.ANTI_ALIAS_FLAG)
        val warm = Paint(Paint.ANTI_ALIAS_FLAG)
    }

    private val random = Random(seed)
    private val banks = Array(3) { level -> Array(22) { i -> block(level, -530f + 160f * i) } }
    private val colors = Array(3) { Facade() }
    private val crown = tower()
    private val towerColumn = banks[0].indexOfFirst { 1134f in it.left..it.right }
    // All three rows move together in both the skyline and its reflection.
    // Combine each column once, with a texture only as tall as its highest roof.
    private val skyline = Array(banks[0].size) { i ->
        val back = banks[0][i]
        val top = if (i == towerColumn) crown.top else minOf(back.top, banks[1][i].top, banks[2][i].top)
        Sprite(back.left - 3f, top, back.right + 3f, 514f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val beam = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val halo = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(0f, 0f, 1f, intArrayOf(0xeaffc072.toInt(), 0x54ff9954, 0x00ff935d),
            floatArrayOf(0f, .32f, 1f), Shader.TileMode.CLAMP)
    }
    private var lamps = 0f
    private var bridgeColor = 0
    private var highlight = 0

    fun light(d: Daylight, minutes: Float, mist: Float) {
        val day = daylightFraction(minutes)
        val warm = (1f - abs(day - .48f) * 2.1f).coerceAtLeast(0f)
        lamps = (1f - (day - .13f) * 1.93f).coerceIn(0f, 1f)
        val haze = mix(d.horizon, mix(0x33394d, 0xabbbcd, day), .19f + .59f * mist)
        val peach = mix(0xffcc9a, 0xffe2c2, day)
        for (i in colors.indices) {
            val p = colors[i]
            val distance = (2 - i) * .5f
            val night = mix(0x0c1836, 0x394173, distance)
            val noon = mix(0x4f75a1, 0x91b2cb, distance)
            val tinted = mix(mix(night, noon, day), 0x99679b, warm * (.26f + distance * .4f))
            val face = mix(tinted, haze, .18f * distance + mist * .30f)
            val shade = mix(face, 0x101532, .33f - distance * .15f)
            val foot = mix(face, haze, .09f + distance * .29f)
            val edge = mix(0x696bb4, peach, (day + warm).coerceAtMost(1f))
            p.face.shader = linear(270f, 512f, face, foot)
            p.shade.shader = linear(280f, 512f, shade, mix(shade, foot, .22f))
            p.trim.shader = linear(290f, 512f, mix(face, edge, .69f), mix(foot, edge, .24f))
            p.dark.color = rgb(mix(shade, 0x0c1232, .3f))
            p.cool.color = rgb(mix(face, mix(0xafd2fc, 0xd1ecff, day), .73f - .53f * distance))
            p.warm.color = rgb(mix(0xdce6ea, 0xffbc70, lamps))
            p.warm.alpha = ((.63f + .37f * lamps) * (1f - .55f * distance - .19f * mist) * 255f).toInt()
        }
        bridgeColor = rgb(mix(mix(0x08112a, 0x344e74, day), haze, .21f * mist))
        highlight = rgb(mix(0xffc57c, 0xfff0dd, day))
    }

    private fun Path.box(l: Float, top: Float, r: Float, bottom: Float) {
        addRect(l, top, r, bottom, Path.Direction.CW)
    }

    // Batch each finish per block. Hundreds of individual windows become a few draw calls.
    private fun block(level: Int, left: Float): Block {
        val b = Block(left, left + 160f)
        var x = left
        while (x < b.right - 6f) {
            val w = minOf(random.nextInt(19, 46).toFloat(), b.right - x)
            val center = x + w * .5f
            val harbor = (abs(center - 1330f) / 190f).coerceAtMost(1f)
            val rise = .45f + .55f * abs(sin(center * .008f - .6f))
            val height = when (level) {
                0 -> 60f + random.nextInt(52, 179) * rise * (.28f + .72f * harbor)
                1 -> 32f + random.nextInt(50, 167) * (.18f + .82f * harbor)
                else -> 14f + random.nextInt(9, 53) * harbor
            }
            val roof = 512f - height
            // The tallest antenna or curved roof rises up to 14.4 units.
            b.top = minOf(b.top, roof - 17f)
            val edge = x + w
            val corner = edge - w * (.15f + random.nextFloat() * .25f)
            val type = random.nextInt(5)
            b.face.box(x, roof, edge, 512f)
            b.shade.box(corner, roof, edge, 512f)
            b.trim.box(x, roof, x + 1f, 512f)
            when (type) {
                0 -> {
                    b.face.box(x + 3f, roof - 6f, edge - 2f, roof)
                    b.shade.box(corner, roof - 6f, edge - 2f, roof)
                    b.trim.box(x + 3f, roof - 6f, corner, roof - 5f)
                    b.shade.box(center, roof - 14f, center + 1.2f, roof - 6f)
                }
                1 -> {
                    b.face.moveTo(x, roof)
                    b.face.lineTo(edge, roof - 13f)
                    b.face.lineTo(edge, roof)
                    b.face.close()
                    b.shade.box(edge - 1.5f, roof - 13f, edge, roof)
                }
                2 -> b.face.addRoundRect(x, roof - w * .32f, edge, roof + w * .48f,
                    w * .34f, w * .34f, Path.Direction.CW)
                else -> {
                    b.shade.box(x + w * .2f, roof - 3f, center, roof)
                    b.trim.box(x, roof, corner, roof + 1f)
                }
            }
            if (type == 1 || type == 2) {
                var mullion = x + 3f
                while (mullion < corner) {
                    b.trim.box(mullion, roof, mullion + .72f, 512f)
                    mullion += 5f
                }
            }
            val spacing = if (level == 0) 6f else if (level == 2) 7f else 5f
            var y = roof + 4f
            while (y < 504f) {
                val lit = random.nextFloat()
                var col = x + 2.1f
                while (col < edge - 3f) {
                    val roll = random.nextFloat()
                    val windows = when {
                        roll < lit * .43f -> b.warmWindows
                        roll < .39f -> b.coolWindows
                        roll < .68f && level > 0 -> b.darkWindows
                        else -> null
                    }
                    windows?.box(col, y, col + spacing * .50f, y + if (type == 3) 1.25f else spacing * .53f)
                    col += spacing
                }
                y += spacing + .9f
            }
            x = edge + random.nextInt(1, 6)
        }
        return b
    }

    /** Stepped limestone setbacks with three luminous fins and a copper lantern. */
    private fun tower() = Block(-39f, 39f, 187f).apply {
        face.box(-.85f, 191f, .85f, 244f)
        trim.box(-1.6f, 207f, 1.6f, 237f)
        for (tier in 0..4) {
            val w = 6f + tier * 5.5f
            val y = 220f + tier * 17f
            val bottom = if (tier == 4) 512f else y + 17f
            face.box(-w, y, w, bottom)
            shade.box(w * .46f, y, w, bottom)
            trim.box(-w, y, -w + 1.9f, bottom)
            trim.box(-w, y, w, y + 1.5f)
            if (tier < 4) {
                warmWindows.box(-w + 2.2f, y + 3f, w - 2.2f, y + 4.3f)
                for (j in -tier..tier) {
                    val x = j * 5.5f
                    warmWindows.box(x - .79f, y + 7f, x + .79f, bottom - 1f)
                }
            }
        }
        for (column in -4..4) {
            val x = column * 5.45f
            val start = 288f + abs(column) * 2.2f
            trim.box(x - 2.6f, start, x - 1.87f, 502f)
            darkWindows.box(x - 1.65f, start + 1f, x + 1.65f, 502f)
            for (row in 0..33) {
                val y = start + 3f + row * 5.8f
                val p = if (column % 3 == 0 || random.nextFloat() < .43f) warmWindows else coolWindows
                if (random.nextFloat() < .68f) p.box(x - 1.18f, y, x + 1.18f, y + 3.25f)
            }
        }
        for (j in -1..1) {
            val x = j * 6f
            trim.box(x - .8f, 227f + abs(j) * 13f, x + .8f, 291f)
        }
        face.box(-38f, 400f, 38f, 512f)
        shade.box(28f, 400f, 38f, 512f)
        trim.box(-38f, 400f, -36f, 512f)
    }

    private val cables = Path().apply {
        moveTo(1140f, 464f)
        quadTo(1189f, 443f, 1242f, 350f)
        quadTo(1335f, 514f, 1428f, 350f)
        quadTo(1481f, 443f, 1530f, 464f)
    }
    private val hangers = Path().apply {
        for (i in -19..19) {
            val distance = abs(i * 10f)
            val side = ((distance - 93f) / 102f).coerceAtLeast(0f)
            val top = if (distance <= 93f) 432f - 82f * distance * distance / (93f * 93f)
                else 350f + 186f * side - 72f * side * side
            moveTo(1335f + i * 10f, top)
            lineTo(1335f + i * 10f, deck(i * 10f))
        }
    }
    private val road = Path().apply {
        moveTo(1140f, 467f)
        quadTo(1335f, 437f, 1530f, 467f)
    }
    private fun deck(dx: Float) = 452f + 15f * dx * dx / (195f * 195f)

    private fun lightPoint(c: Canvas, x: Float, y: Float, r: Float, strength: Float) {
        if (strength < .01f) return
        halo.alpha = (strength * 187).toInt()
        c.withTranslation(x, y) {
            c.scale(r, r)
            c.drawCircle(0f, 0f, 1f, halo)
        }
        fill.color = highlight
        fill.alpha = (strength * 255).toInt()
        c.drawCircle(x, y, 1.52f, fill)
    }

    private val bridgeBody = Sprite(1134f, 330f, 1536f, 514f)

    private fun suspension(c: Canvas) {
        beam.color = bridgeColor
        beam.strokeWidth = .83f
        c.drawPath(hangers, beam)
        beam.strokeWidth = 2.55f
        c.drawPath(cables, beam)
        beam.strokeWidth = 7f
        c.drawPath(road, beam)
        c.withTranslation(0f, -3f) {
            beam.color = highlight
            beam.strokeWidth = 1.25f
            c.drawPath(road, beam)
        }
        for (i in 0..1) {
            val x = 1242f + i * 186f
            fill.color = bridgeColor
            c.drawRect(x - 4.75f, 343f, x + 4.75f, 512f, fill)
            c.drawRect(x - 7f, 350f, x + 7f, 355f, fill)
            c.drawRect(x - 8f, 445f, x + 8f, 450f, fill)
            c.drawRect(x - 10f, 489f, x + 10f, 512f, fill)
            fill.color = highlight
            c.drawRect(x - 4.75f, 344f, x - 3.47f, 444f, fill)
            lightPoint(c, x, 342f, 10f, lamps)
        }
    }

    private fun bridge(c: Canvas, t: Float) {
        cache.draw(c, bridgeBody, cache.scale.coerceIn(1f, 2.6f), gpuOnly = true) { suspension(it) }
        for (i in 0..8) {
            val dx = ((t * (13f + i % 3) + i * 131f) % 390f - 195f) * (if (i % 2 == 0) 1f else -1f)
            val x = 1335f + dx
            val y = deck(dx) - 5.3f
            fill.color = if (i % 2 == 0) rgb(0xffdfaf) else rgb(0xff8572)
            c.drawRoundRect(x - 2f, y - 1f, x + 2f, y + 1f, 1f, 1f, fill)
        }
    }

    private val posts = FloatArray(120 * 4) { i ->
        when (i % 4) {
            1 -> 495f
            3 -> 505f
            else -> (i / 4 - 19) * 31f
        }
    }
    private val lights = SpriteBatch(RectF(-11f, -11f, 11f, 11f), 2, capacity = 192,
        tinted = true, permanent = true)

    private fun quay(c: Canvas, origin: Float, end: Float, t: Float) {
        fill.color = bridgeColor
        c.drawRect(origin, 503f, end, 512f, fill)
        val start = ceil((origin - 11f) / 31f).toInt().coerceAtLeast(-19)
        val last = floor((end + 11f) / 31f).toInt().coerceAtMost(100)
        if (start > last) return
        fill.strokeWidth = 1.4f
        c.drawLines(posts, (start + 19) * 4, (last - start + 1) * 4, fill)
        if (lamps < .01f) return
        if (lights.draw(c, cache, 3f, { target, i ->
            if (i == 0) {
                halo.alpha = 255
                target.scale(9.5f, 9.5f)
                target.drawCircle(0f, 0f, 1f, halo)
            } else {
                fill.color = Color.WHITE
                target.drawCircle(0f, 0f, 9.5f, fill)
            }
        }) {
            for (i in start..last) {
                val strength = lamps * (.87f + .11f * sin(i + .6f * t))
                if (strength < .01f) continue
                val x = i * 31f
                add(0, x, 495f, color = 0xffffff or ((strength * 187).toInt() shl 24))
                add(1, x, 495f, 1.52f / 9.5f,
                    color = (highlight and 0xffffff) or ((strength * 255).toInt() shl 24))
            }
        }) return
        for (i in start..last) {
            lightPoint(c, 31f * i, 495f, 9.5f, lamps * (.87f + .11f * sin(i + .6f * t)))
        }
    }

    fun draw(c: Canvas, origin: Float, width: Float, t: Float) {
        val end = origin + width
        c.withTranslation(-origin, 0f) {
            for (i in skyline.indices) {
                val block = banks[0][i]
                if (block.left >= end || block.right <= origin) continue
                cache.draw(c, skyline[i], cache.scale.coerceAtMost(2.3f)) { target ->
                    block.draw(target, colors[0])
                    banks[1][i].draw(target, colors[1])
                    if (i == towerColumn) target.withTranslation(1134f, 0f) {
                        crown.draw(target, colors[1])
                    }
                    banks[2][i].draw(target, colors[2])
                }
            }
            if (origin < 1174f && end > 1094f)
                lightPoint(c, 1134f, 190f, 14f, .65f + .34f * cos(t * 2.7f))
            if (origin < 1530f && end > 1140f) bridge(c, t)
            quay(c, origin, end, t)
        }
    }
}
