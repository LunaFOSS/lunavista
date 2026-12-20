package com.lunavista.app

import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// Align recurring checks to the device clock so delays in one callback cannot accumulate.
internal fun millisToNextMinute() = 60_000L - System.currentTimeMillis() % 60_000L

enum class AnimationMode(val label: String) {
    ADAPTIVE("Adaptive"), SMOOTH("Smooth"), ECO("Eco")
}

// Use resolved weather so automatic and manual precipitation share the same cadence.
// Panning follows display refreshes independently of this ambient target.
internal fun VistaSettings.ambientFps(now: LocalDateTime, savingPower: Boolean): Int {
    if (savingPower) return 10
    return when (animationMode) {
        AnimationMode.ECO -> 20
        AnimationMode.SMOOTH -> 60
        AnimationMode.ADAPTIVE -> {
            val effects = art.accents
            if (snow > 0f || rain > 0f || AccentStyle.PETALS in effects ||
                AccentStyle.WHITE_PETALS in effects || event(now) == Occasion.FIREWORKS) 60 else 30
        }
    }
}

/** Schedule from the frame timestamp so time spent preparing a frame counts toward its interval. */
internal class FramePacing {
    private var hz = 60f
    private var period = 16_666_667L
    val periodMs get() = period * 1e-6f

    fun setDisplayRate(rate: Float?) {
        hz = rate?.takeIf { it in 20f..360f } ?: 60f
        period = (1e9 / hz).roundToLong()
    }

    // Round the display rate first so a 60.01 Hz panel doesn't halve a 60 fps target.
    private fun stride(targetFps: Int) = ceil(hz.roundToInt().toDouble() / targetFps).toInt()

    // A half-period margin tolerates timestamp jitter while skipping intervening refreshes.
    fun fastTickAfter(frameNanos: Long, targetFps: Int): Long {
        if (targetFps < 60) return 0L
        val ticks = stride(targetFps)
        return if (ticks == 1) 0L else frameNanos + ticks * period - period / 2
    }

    fun delayMs(frameNanos: Long, nowNanos: Long, targetFps: Int): Long {
        val stride = stride(targetFps)
        if (stride <= 1) return 0L
        // Wake between ticks to leave Choreographer time to register for the target refresh.
        val wake = frameNanos + stride * period - period * 2 / 3
        return ((wake - nowNanos) / 1_000_000L).coerceAtLeast(0L)
    }
}

/** Frame timestamps and System.nanoTime() share a clock. Track only visible
 * time. Integrating wind prevents edits from moving particles retroactively. */
internal class AnimationClock {
    private var last = Long.MIN_VALUE
    var seconds = 0.0
        private set
    var windSeconds = 0.0
        private set

    fun suspendTime() {
        last = Long.MIN_VALUE
    }

    fun advance(frameNanos: Long, wind: Float) {
        val previous = last
        if (previous != Long.MIN_VALUE) {
            if (frameNanos <= previous) return
            // Ignore long gaps between callbacks during a stall or display handoff.
            val dt = (frameNanos - previous).coerceAtMost(125_000_000L) * 1e-9
            seconds += dt
            windSeconds += wind * dt
        }
        last = frameNanos
    }
}
