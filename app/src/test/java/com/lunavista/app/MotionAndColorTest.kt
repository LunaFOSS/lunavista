package com.lunavista.app

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class MotionAndColorTest {
    private val date = LocalDateTime.of(2026, 1, 1, 0, 0)
    private val base = VistaSettings()

    @Test fun anySingleChannelCanCrossTheThreshold() {
        assertTrue(base.shareDynamicColors)
        assertEquals(12, base.colorThreshold)
        val initial = AndroidPalette.choose(base, date, null)
        for (shift in listOf(16, 8, 0)) {
            val near = initial.copy(color = initial.color + (30 shl shift))
            val far = initial.copy(color = initial.color + (31 shl shift))
            assertEquals(near, AndroidPalette.choose(base, date, near))
            assertEquals(initial, AndroidPalette.choose(base, date, far))
            assertEquals(initial, AndroidPalette.choose(base.copy(colorThreshold = 0), date, near))
            assertEquals(far, AndroidPalette.choose(base.copy(colorThreshold = 50), date, far))
        }
    }

    @Test fun dawnAccumulatesAgainstTheLastPublishedSky() {
        val start = date.withHour(4)
        val initial = AndroidPalette.choose(base, start, null)
        var held = initial
        var changes = 0
        repeat(120) { minute ->
            val time = start.plusMinutes(minute.toLong())
            val next = AndroidPalette.choose(base, time, held)
            if (next != held) {
                assertEquals(AndroidPalette.skyColor(base, time), next.color)
                changes++
            }
            held = next
        }
        assertTrue(changes in 3..10)
        assertNotEquals(initial, held)
    }

    @Test fun sceneDetailsCannotTriggerThemeChangesAndFixedModeIgnoresTime() {
        val initial = AndroidPalette.choose(base, date, null)
        val edited = base.copy(occasion = Occasion.BATS, snow = 1f, clouds = 1f, seed = 21,
            tilt = true, colorThreshold = 0, autoTime = false, minutes = 0)
        assertSame(initial, AndroidPalette.choose(edited, date.plusHours(12), initial))
        val fixed = edited.copy(shareDynamicColors = false, staticColor = initial.color + 1)
        val held = AndroidPalette.choose(fixed, date, initial)
        assertFalse(held.dynamic)
        assertEquals(fixed.staticColor, held.color)
        assertEquals(held, AndroidPalette.choose(fixed.copy(autoTime = true), date.plusHours(12), held))
        assertEquals(initial, AndroidPalette.choose(base, date, held))
    }

    @Test fun foregroundMovesLessThanAScreenPerHomePage() {
        for ((w, h) in listOf(1080 to 2400, 2400 to 1080, 900 to 900)) {
            for (count in 2..10) {
                val step = 1f / (count - 1)
                val start = pagePan(0f, step, w, h)
                val next = pagePan(step, step, w, h)
                val distance = (next - start) * travelPixels(w, h)
                assertTrue(distance > 0f && distance <= w * .82f + .01f)
                assertEquals(.5f, pagePan(.5f, step, w, h), .00001f)
                assertEquals(1f - start, pagePan(1f, step, w, h), .00001f)
            }
        }
        assertEquals(.5f, pagePan(0f, Float.POSITIVE_INFINITY, 1080, 2400), 0f)
        assertEquals(pagePan(0f, 1f, 1080, 2400), pagePan(0f, -1f, 1080, 2400), 0f)
        assertEquals(.5f, pagePan(Float.NaN, 0f, 1080, 2400), 0f)
    }

    @Test fun burstyLauncherUpdatesStillMoveEvenlyAt120Hz() {
        val w = 1280
        val h = 2856
        val camera = PanMotion()
        camera.snap(pagePan(0f, .5f, w, h))
        val distances = mutableListOf<Float>()
        for (i in 0..60) {
            // One launcher update per pair of 120 Hz display frames.
            if (i % 2 == 0) camera.aim(pagePan(.5f * i / 60f, .5f, w, h))
            val previous = camera.position
            val current = camera.advance(1_000_000_000L + i * 1_000_000_000L / 120, 1000f / 120)
            if (i >= 20) distances.add((current - previous) * travelPixels(w, h))
        }
        val expected = .82 * w / 60
        assertEquals(expected, distances.average(), .1)
        assertTrue(distances.max() - distances.min() < expected * .07)
    }

    @Test fun startAfterIdleMatchesOneVsyncAndAReversalNeverOvershoots() {
        for (hz in listOf(60, 90, 120)) {
            fun start(gapNanos: Long): PanMotion = PanMotion().apply {
                advance(1_000_000_000L)
                aim(.85f)
                advance(1_000_000_000L + gapNanos, 1000f / hz)
            }
            val idle = start(100_000_000L)
            assertEquals(start(1_000_000_000L / hz).position, idle.position, .000001f)
            val before = idle.position
            idle.aim(.31f)
            assertTrue(idle.advance(1_110_000_000L) < before)
            idle.aim(idle.position - .001f)
            idle.advance(1_142_000_000L)
            assertEquals(idle.target, idle.position, 0f)
            assertFalse(idle.moving)
        }
    }

    @Test fun panTracksLatestOffsetWithoutOvershootingAt60And120Hz() {
        fun simulate(hz: Int): Float {
            val motion = PanMotion()
            val first = 1_000_000_000L
            motion.advance(first)
            motion.aim(.1f)
            motion.aim(.76f)
            var at50ms = 0f
            for (i in 1..hz / 2) {
                val old = motion.position
                val current = motion.advance(first + 1_000_000_000L * i / hz)
                if (i == hz / 20) at50ms = current
                assertTrue(current >= old && current <= .76f)
                if (i <= hz / 10) assertTrue(current > old)
            }
            assertFalse(motion.moving)
            motion.snap(.2f)
            assertFalse(motion.moving)
            assertEquals(.2f, motion.position, 0f)
            return at50ms
        }
        val sixty = simulate(60)
        assertTrue(sixty in .70f.. .75f)
        assertEquals(sixty, simulate(120), .00001f)
    }
}
