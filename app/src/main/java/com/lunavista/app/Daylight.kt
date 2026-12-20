package com.lunavista.app

import android.graphics.LinearGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.roundToInt

// Scene colors are 24-bit sRGB until the Canvas boundary.
internal fun rgb(color: Int) = color or 0xff000000.toInt()
internal fun linear(y0: Float, y1: Float, a: Int, b: Int) =
    LinearGradient(0f, y0, 0f, y1, rgb(a), rgb(b), Shader.TileMode.CLAMP)

internal fun mix(a: Int, b: Int, weight: Float): Int {
    val t = weight.coerceIn(0f, 1f)
    fun channel(shift: Int): Int {
        val v = (a shr shift) and 255
        val w = (b shr shift) and 255
        return (v + (w - v) * t).roundToInt() shl shift
    }
    return channel(16) or channel(8) or channel(0)
}

internal data class Daylight(
    val zenith: Int,
    val horizon: Int,
    val peak: Int,
    val haze: Int,
    val distantGrass: Int,
    val distantPine: Int,
    val grass: Int,
    val pine: Int,
    val cloud: Int,
    val starlight: Float,
) {
    companion object {
        // Mirror the stops around noon so dawn and dusk share the same pink haze.
        private val stops = arrayOf(
            // minute / zenith / horizon / peak / haze / far grass & pines / near grass & pines / cloud / starlight
            210 to Daylight(0x000005,0x181861,0x02020d,0x181867,0x1c213f,0x151a37,0x191e2b,0x101824,0x77779c,1f),
            240 to Daylight(0x0a1030,0x352370,0x120c1b,0x362466,0x242442,0x1d1b39,0x1d222b,0x141a22,0x9c798e,.83f),
            270 to Daylight(0x192555,0x602d82,0x241622,0x662881,0x332c41,0x292039,0x21262b,0x151d23,0xb17b94,.59f),
            300 to Daylight(0x3645a0,0x953f9f,0x472138,0x9e3c86,0x453242,0x382036,0x2a2e2d,0x1b2423,0xe0a799,.27f),
            330 to Daylight(0x5a71f9,0xd85abc,0x763852,0xdf568f,0x5b4040,0x502d38,0x35382b,0x252e23,0xffd29e,.04f),
            360 to Daylight(0x8397ff,0xdf85b1,0x895452,0xe68d8e,0x62543f,0x584037,0x3a4129,0x283424,0xffe2bd,0f),
            390 to Daylight(0xaac5ff,0xf5cba4,0x917250,0xe8b483,0x6b673d,0x585132,0x434e2b,0x314024,0xfff3d2,0f),
            420 to Daylight(0xa6d4ff,0xf2ddba,0x8d8764,0xe4cda9,0x6f7646,0x5d603d,0x4b592d,0x354925,0xfff8e8,0f),
            450 to Daylight(0x94ddff,0xdef4ec,0x898c7c,0xdce8d4,0x76864f,0x5f704d,0x515f2e,0x394e26,0xfffff8,0f),
            480 to Daylight(0x84e1ff,0xd1f6ff,0x83898a,0xd4f6ff,0x788e5b,0x637854,0x556930,0x3e5924,0xffffff,0f),
        )

        fun at(clockMinutes: Float): Daylight {
            val m = 720f - abs(clockMinutes.coerceIn(0f, 1440f) - 720f)
            if (m <= stops.first().first) return stops.first().second
            for (i in 1 until stops.size) {
                val (end, b) = stops[i]
                if (end < m) continue
                val (start, a) = stops[i - 1]
                val k = (m - start) / (end - start)
                return Daylight(
                    mix(a.zenith, b.zenith, k), mix(a.horizon, b.horizon, k),
                    mix(a.peak, b.peak, k), mix(a.haze, b.haze, k),
                    mix(a.distantGrass, b.distantGrass, k), mix(a.distantPine, b.distantPine, k),
                    mix(a.grass, b.grass, k), mix(a.pine, b.pine, k),
                    mix(a.cloud, b.cloud, k), a.starlight + (b.starlight - a.starlight) * k
                )
            }
            return stops.last().second
        }
    }
}

/** Midnight is 0, high noon is 1, with a long, warm interval at either horizon. */
internal fun daylightFraction(minutes: Float) = ((720f - abs(minutes - 720f) - 250f) / 220f).coerceIn(0f, 1f)

internal fun VistaSettings.lightAt(minutes: Float): Daylight {
    val d = Daylight.at(minutes)
    if (art.palette == SkyPalette.CLASSIC) return d
    val sun = daylightFraction(minutes)
    val blue = ((sun - .58f) / .42f).coerceIn(0f, 1f)
    val top = mix(mix(d.zenith, 0x0c1439, .71f * d.starlight), 0x2176cd, blue * .84f)
    val low = mix(mix(d.horizon, 0x55579e, .44f * d.starlight), 0xffedd2, blue * .43f)
    return when (art.palette) {
        SkyPalette.SOFT -> d.copy(
            zenith = mix(top, mix(0x493965, 0xe6deff, sun), .47f),
            horizon = mix(low, mix(0x8a619d, 0xffeddd, sun), .46f))
        SkyPalette.SPRING -> d.copy(
            zenith = mix(top, mix(mix(0x24225f, 0xa183dc, sun), 0x4fbefe, blue), .69f),
            horizon = mix(low, mix(mix(0x76549d, 0xff92b1, (sun * 1.9f).coerceAtMost(1f)),
                0xfff9ed, blue), .74f))
        SkyPalette.AMBER -> d.copy(
            zenith = mix(top, mix(0x351848, 0x355497, sun), .53f),
            horizon = mix(low, mix(0x662d63, 0xff894a, (sun * 2.5f).coerceAtMost(1f)), .81f))
        else -> d.copy(zenith = top, horizon = low)
    }
}

/** Blend each material's night, sunset and noon colors before applying haze. */
internal class Illumination(minutes: Float, private val d: Daylight, private val haze: Float) {
    val day = daylightFraction(minutes)
    operator fun invoke(night: Int, sunset: Int, noon: Int): Int {
        val base = if (day <= .43f) mix(night, sunset, day / .43f)
                   else mix(sunset, noon, (day - .43f) / .57f)
        return mix(base, mix(d.horizon, 0x889098, .65f), haze * .56f)
    }
}
