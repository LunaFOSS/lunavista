package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDate
import java.time.MonthDay
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SeasonalEffectsTest {
    private val animated = Occasion.entries.filter { it.isEffect && it != Occasion.RAINBOW }

    @Test fun autoUsesTheLocalCalendarAndCanBeOverridden() {
        val dates = mapOf(
            "01-01" to Occasion.FIREWORKS, "02-14" to Occasion.HEARTS, "03-17" to Occasion.RAINBOW,
            "07-04" to Occasion.FIREWORKS, "10-31" to Occasion.BATS, "12-21" to Occasion.AURORA,
            "12-25" to Occasion.STAR, "12-31" to Occasion.FIREWORKS
        )
        val auto = VistaSettings()
        val forced = auto.copy(occasion = Occasion.BATS)
        val off = auto.copy(occasion = Occasion.NONE)
        for (day in 1..366) {
            val date = LocalDate.ofYearDay(2028, day)
            val midnight = date.atStartOfDay()
            assertEquals(dates[date.toString().substring(5)] ?: Occasion.NONE, auto.event(midnight))
            assertEquals(Occasion.BATS, forced.event(midnight))
            assertEquals(Occasion.NONE, off.event(midnight))
        }
    }

    @Test fun customDatesWinAndSharedEffectsAreIndependentOfOneAnother() {
        val calendar = SpecialDays(SpecialDay.defaults - SpecialDay.US_INDEPENDENCE +
            (SpecialDay.CHILDRENS_DAY to Occasion.KITE), mapOf(
                MonthDay.of(12, 25) to Occasion.HEARTS, MonthDay.of(2, 29) to Occasion.BLOSSOM))
        val settings = VistaSettings(autoTime = false, minutes = 720, specialDays = calendar)
        fun at(date: String) = settings.event(LocalDate.parse(date).atStartOfDay())
        assertEquals(Occasion.NONE, at("2027-07-04"))
        assertEquals(Occasion.FIREWORKS, at("2027-12-31"))
        assertEquals(Occasion.KITE, at("2027-05-05"))
        assertEquals(Occasion.HEARTS, at("2027-12-25"))
        assertEquals(Occasion.NONE, at("2027-02-28"))
        assertEquals(Occasion.BLOSSOM, at("2028-02-29"))
        assertEquals(Occasion.NONE, at("2028-03-01"))
        assertEquals(Occasion.NONE, SpecialDays(emptyMap()).effectOn(LocalDate.of(2028, 1, 1)))
    }

    @Test @Config(sdk = [28, 35])
    fun lunarDatesUseTheLocalCivilDayAndRollOverIntoTheNextYear() {
        for ((day, expected) in listOf(
            SpecialDay.LUNAR_NEW_YEAR to "2027-02-06",
            SpecialDay.LANTERN_FESTIVAL to "2027-02-20",
            SpecialDay.EID_AL_FITR to "2026-03-20",
            SpecialDay.HANUKKAH to "2026-12-05",
            SpecialDay.PASSOVER to "2026-04-02"
        )) {
            val date = LocalDate.parse(expected)
            val selected = SpecialDays(mapOf(day to day.effect))
            assertEquals(day.name, date, day.nextDate(date.minusDays(60)))
            assertEquals(Occasion.NONE, selected.effectOn(date.minusDays(1)))
            assertEquals(day.name, day.effect, selected.effectOn(date))
            assertEquals(Occasion.NONE, selected.effectOn(date.plusDays(1)))
            assertTrue(day.nextDate(date.plusDays(1)) > date.plusDays(340))
            assertEquals("Returning to $date", date, day.nextDate(date))
        }
    }

    @Test fun overlappingCelebrationsUseCalendarOrderUntilTheFirstIsUnchecked() {
        val date = LocalDate.of(2027, 12, 25)
        val days = SpecialDays(listOf(SpecialDay.HANUKKAH, SpecialDay.CHRISTMAS).associateWith { it.effect })
        assertEquals(Occasion.STAR, days.effectOn(date))
        val single = days.copy(celebrations = days.celebrations - SpecialDay.CHRISTMAS)
        assertEquals(Occasion.HANUKKIAH, single.effectOn(date))
    }

    @Test fun christmasStarKeepsItsDistanceFromTheMoonAcrossThePanorama() {
        val scene = VistaScene()
        val base = VistaSettings(clouds = 0f)
        val settings = base.withArt(base.art.copy(sky = SkyStyle.STRIPES, stars = StarStyle.NONE, accents = emptySet()))
        val midnight = LocalDate.of(2027, 12, 25).atStartOfDay()
        for (width in listOf(320, 450, 1800)) {
            val image = Bitmap.createBitmap(width, 250, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(image)
            val pixels = IntArray(image.width * image.height)
            fun center(color: Int): Float {
                var left = width
                var right = -1
                for (i in pixels.indices) {
                    if (pixels[i] != color) continue
                    left = minOf(left, i % width)
                    right = maxOf(right, i % width)
                }
                assertTrue("Missing sky detail at width $width", left <= right)
                return (left + right) * .5f
            }
            fun separation(pan: Float): Float {
                scene.draw(canvas, settings, midnight, 1f, pan, width, 1000)
                image.getPixels(pixels, 0, width, 0, 0, width, image.height)
                val gap = center(rgb(0xe1efff)) - center(rgb(0xfff7d5))
                assertTrue("Star halo touches the striped moon at width $width", gap > 100f)
                return gap
            }
            val baseline = separation(.5f)
            assertEquals(baseline, separation(0f), 1f)
            assertEquals(baseline, separation(1f), 1f)
        }
    }

    @Test fun skyDetailsAreVisibleAnimateAndKeepTheCanvasTransform() {
        val effects = SeasonalEffects()
        for (width in listOf(450, 2100)) {
            for (light in listOf(Daylight.at(720f), Daylight.at(0f))) {
                val cache = SpriteCache().apply {
                    begin(VistaSettings(), 2.4f, width.toFloat(), scrubbing = false, accelerated = width == 450)
                }
                fun frame(event: Occasion, seconds: Float): Bitmap {
                    val bitmap = Bitmap.createBitmap(width, 300, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    val count = canvas.saveCount
                    effects.draw(canvas, event, width.toFloat(), seconds, light, cache)
                    assertEquals(count, canvas.saveCount)
                    return bitmap
                }
                val clear = frame(Occasion.NONE, 0f)
                for (effect in animated) {
                    val first = frame(effect, 0f)
                    val allocated = cache.pixels
                    assertFalse(effect.name, first.sameAs(clear))
                    assertFalse(effect.name, first.sameAs(frame(effect, .85f)))
                    assertTrue(effect.name, first.sameAs(frame(effect, 0f)))
                    assertEquals(effect.name, allocated, cache.pixels)
                }
            }
        }
    }
}
