package com.lunavista.app

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

private const val SKY_PARALLAX = .045f

internal fun sceneScale(width: Int, height: Int) = max(height / 1000f, width / (WORLD + 340f))

internal fun skyTravel(width: Float) = minOf(width * .15f, max(320f, WORLD - width) * SKY_PARALLAX * .5f)

internal fun travelPixels(width: Int, height: Int): Float {
    val scale = sceneScale(width, height)
    return max(320f * scale, WORLD * scale - width)
}

/** Center the camera range and cap foreground travel at 82% of the screen width per page. */
internal fun pagePan(offset: Float, pageStep: Float, width: Int, height: Int): Float {
    if (!offset.isFinite() || pageStep.isInfinite()) return .5f
    if (width <= 0 || height <= 0) return offset.coerceIn(0f, 1f)
    // Some launchers never report a page step. Treat them as a two-page layout.
    val step = if (pageStep > 0f && pageStep <= 1f) pageStep else 1f
    val span = (.82f * width / (step * travelPixels(width, height))).coerceAtMost(1f)
    return .5f + (offset.coerceIn(0f, 1f) - .5f) * span
}

/**
 * Launcher offsets can arrive at half the display rate or in bursts. Carry
 * velocity between vsyncs with the exact solution of a critically damped spring.
 * Only the latest offset matters, and the camera never leads the launcher.
 */
internal class PanMotion {
    var position = .5f
        private set
    var target = .5f
        private set
    val moving get() = position != target
    private var lastFrame = 0L
    private var velocity = 0f

    fun snap(value: Float) {
        target = value
        position = value
        velocity = 0f
        lastFrame = 0L
    }

    fun aim(value: Float) {
        target = value
        if (!moving) snap(value)
    }

    fun advance(nanos: Long, framePeriodMs: Float = 1000f / 60f): Float {
        if (!moving) {
            lastFrame = nanos
            return position
        }
        val elapsed = if (lastFrame == 0L) framePeriodMs else (nanos - lastFrame) * 1e-6f
        // Limit the first step to one refresh so an idle interval cannot cause a jump.
        val dt = elapsed.coerceIn(0f, if (velocity == 0f) framePeriodMs else 28f)
        if (dt == 0f) return position
        lastFrame = nanos

        val distance = position - target
        if (distance * velocity > 0f) velocity = 0f // reversal
        val rate = 1f / 12f // per millisecond
        val decay = exp(-rate * dt)
        val drift = (velocity + distance * rate) * dt
        val remaining = (distance + drift) * decay
        if (remaining * distance <= 0f || abs(remaining) < .00007f) {
            snap(target)
        } else {
            position = target + remaining
            velocity = (velocity - drift * rate) * decay
        }
        return position
    }
}
