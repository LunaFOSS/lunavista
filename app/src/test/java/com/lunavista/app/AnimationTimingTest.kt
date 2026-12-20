package com.lunavista.app

import java.time.LocalDateTime
import kotlin.math.roundToLong
import org.junit.Assert.*
import org.junit.Test

class AnimationTimingTest {
    private val day = LocalDateTime.of(2026, 4, 2, 12, 0)

    @Test fun allScenesFollowActiveWeatherAndEffects() {
        for (kind in SceneKind.entries) {
            val scene = VistaSettings(scene = kind)
            val calm = scene.withArt(scene.art.copy(accents = emptySet()))
            assertEquals(30, calm.ambientFps(day, false))
            assertEquals(60, calm.copy(snow = .1f).ambientFps(day, false))
            assertEquals(60, calm.copy(rain = 1f).ambientFps(day, false))
            for (effect in listOf(AccentStyle.PETALS, AccentStyle.WHITE_PETALS)) {
                val petals = calm.withArt(calm.art.copy(accents = setOf(effect, AccentStyle.BIRDS)))
                assertEquals(60, petals.ambientFps(day, false))
            }
            val holiday = day.withDayOfYear(1)
            assertEquals(60, calm.ambientFps(holiday, false))
            assertEquals(30, calm.copy(occasion = Occasion.NONE).ambientFps(holiday, false))
        }
    }

    @Test fun selectedRateAndBatterySaverOverrideAdaptive() {
        val base = VistaSettings()
        assertEquals(60, base.copy(animationMode = AnimationMode.SMOOTH).ambientFps(day, false))
        assertEquals(20, base.copy(animationMode = AnimationMode.ECO, snow = .7f).ambientFps(day, false))
        for (mode in AnimationMode.entries) {
            assertEquals(10, base.copy(animationMode = mode, rain = .6f).ambientFps(day, true))
        }
    }

    @Test fun schedulingIncludesRenderCostAndAlignsToDisplayTicks() {
        val pacing = FramePacing()
        val start = 500_000_000_000_000L
        fun check(hz: Float?, target: Int, ticks: Int, actualHz: Float = hz ?: 60f) {
            pacing.setDisplayRate(hz)
            val period = (1e9 / actualHz).roundToLong()
            for (work in listOf(0L, period / 3, period * 9 / 10, period * ticks - 1)) {
                val delay = pacing.delayMs(start, start + work, target)
                val next = (work + delay * 1_000_000L) / period + 1
                assertEquals("hz=$hz, target=$target, work=$work", ticks.toLong(), next)
            }
            assertEquals(0L, pacing.delayMs(start, start + 300_000_000L, target))
        }
        for (hz in listOf(59.94f, 60f, 60.01f, 90f, 120f)) {
            check(hz, 60, if (hz < 61) 1 else 2)
            check(hz, 30, (hz / 30).roundToLong().toInt())
            check(hz, 10, (hz / 10).roundToLong().toInt())
        }
        check(120f, 20, 6)
        check(null, 30, 2)
        check(Float.NaN, 30, 2, 60f)
    }

    @Test fun fastEffectsUseEvenDisplayTicksWithoutTimerWakeups() {
        val pacing = FramePacing()
        val start = 500_000_000_000L
        for (hz in listOf(60f, 90f, 119.88f, 120f, 144f)) {
            pacing.setDisplayRate(hz)
            val period = (1e9 / hz).roundToLong()
            val gate = pacing.fastTickAfter(start, 60)
            val frames = (1..6).first { start + it * period >= gate }
            assertEquals(if (hz <= 60) 1 else if (hz <= 120) 2 else 3, frames)
            assertTrue(start + frames * period - 500_000L >= gate)
            assertEquals(0L, pacing.fastTickAfter(start, 30))
        }
    }

    @Test fun animationTimeExcludesPausesAndIntegratesWindWithoutRepositioning() {
        val clock = AnimationClock()
        val start = 500_000_000_000_000L
        clock.advance(start, .5f)
        clock.advance(start + 8_333_333, .5f)
        clock.advance(start, 1f)
        clock.advance(start + 8_333_333, 1f)
        assertEquals(.008333333, clock.seconds, 1e-10)
        assertEquals(.0041666665, clock.windSeconds, 1e-10)
        clock.suspendTime()
        val resume = start + 100_000_000_000
        clock.advance(resume, 1f)
        assertEquals(.008333333, clock.seconds, 1e-10)
        clock.advance(resume + 20_000_000, 1f)
        assertEquals(.0241666665, clock.windSeconds, 1e-10)
        clock.advance(resume + 5_000_000_000, 0f)
        assertEquals(.153333333, clock.seconds, 1e-10)
        assertEquals(.0241666665, clock.windSeconds, 1e-10)
    }
}
