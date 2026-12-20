package com.lunavista.app

import java.time.LocalDateTime
import kotlin.math.abs

/** Sample the sky before weather and dimming so visual effects cannot trigger launcher theme changes. */
internal object AndroidPalette {
    data class Sample(val color: Int, val dynamic: Boolean)

    fun skyColor(settings: VistaSettings, now: LocalDateTime): Int {
        val light = settings.lightAt(settings.lightMinute(now))
        return rgb(mix(light.zenith, light.horizon, .5f))
    }

    fun choose(settings: VistaSettings, now: LocalDateTime, last: Sample?): Sample {
        if (!settings.shareDynamicColors) return Sample(rgb(settings.staticColor), false)
        val next = skyColor(settings, now)
        // A mode switch starts with the actual sky, even if the fixed color was similar.
        if (last == null || !last.dynamic) return Sample(next, true)
        if (last.color == next) return last

        // Compare with the last *published* sample so gradual changes accumulate. Use
        // integer percentages to keep the boundary exact, including 0 = any change.
        fun delta(shift: Int) = abs(((next shr shift) and 255) - ((last.color shr shift) and 255))
        val difference = maxOf(delta(16), delta(8), delta(0))
        return if (difference * 100 >= settings.colorThreshold * 255) Sample(next, true) else last
    }
}
