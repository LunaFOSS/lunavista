package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import java.time.LocalDate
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
    private val animated = listOf(Occasion.FIREWORKS, Occasion.HEARTS, Occasion.BATS, Occasion.AURORA)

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

    @Test fun skyDetailsAreVisibleAnimateAndKeepTheCanvasTransform() {
        val effects = SeasonalEffects()
        for (width in listOf(450, 2100)) {
            for (light in listOf(Daylight.at(720f), Daylight.at(0f))) {
                fun frame(event: Occasion, seconds: Float): Bitmap {
                    val bitmap = Bitmap.createBitmap(width, 300, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    val count = canvas.saveCount
                    effects.draw(canvas, event, width.toFloat(), seconds, light)
                    assertEquals(count, canvas.saveCount)
                    return bitmap
                }
                val clear = frame(Occasion.NONE, 0f)
                for (effect in animated) {
                    val first = frame(effect, 0f)
                    assertFalse(effect.name, first.sameAs(clear))
                    assertFalse(effect.name, first.sameAs(frame(effect, .85f)))
                    assertTrue(effect.name, first.sameAs(frame(effect, 0f)))
                }
            }
        }
    }
}
