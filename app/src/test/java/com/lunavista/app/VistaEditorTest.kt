package com.lunavista.app

import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateObserver
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VistaEditorTest {
    @Test fun clockDragOnlyInvalidatesThePreviewAndClock() {
        val editor = VistaEditor()
        editor.select(SceneKind.GARDEN)
        val style = editor.style
        val invalidations = mutableListOf<String>()
        val observer = SnapshotStateObserver { it() }
        Snapshot.sendApplyNotifications()
        observer.start()
        try {
            val changed: (String) -> Unit = { invalidations.add(it) }
            observer.observeReads("style", changed) { editor.style }
            observer.observeReads("clock", changed) { editor.clock }
            observer.observeReads("layout", changed) { editor.layout }
            observer.observeReads("weather", changed) { editor.weather }
            observer.observeReads("preview", changed) { editor.current }
            observer.observeReads("calendar", changed) { editor.calendar }
            repeat(100) { editor.setClock(editor.clock.copy(autoTime = false, minutes = it)) }
            Snapshot.sendApplyNotifications()
            assertEquals(setOf("preview", "clock"), invalidations.toSet())
            // Even an earlier callback must not overwrite a newer time or weather choice.
            editor.setWeather(editor.weather.copy(wind = .61f))
            editor.setStyle(style.withArt(style.art.copy(landmarks = false)))
            assertEquals(99, editor.current.minutes)
            assertEquals(.61f, editor.current.wind, .001f)
            assertFalse(editor.current.art.landmarks)
        } finally {
            observer.stop()
        }
    }

    @Test fun seekingUpdatesThePreviewUntilTheClockCommits() {
        val editor = VistaEditor()
        editor.select(SceneKind.SAKURA)
        val clock = editor.clock
        for (minute in 0..1439 step 19) {
            editor.seek(minute)
            assertSame(clock, editor.clock)
            assertEquals(minute, editor.current.minutes)
            assertFalse(editor.current.autoTime)
        }
        val last = editor.current
        editor.finishSeek()
        assertEquals(last, editor.current)
        assertEquals(last.minutes, editor.clock.minutes)
        assertEquals(-1, editor.seeking)
    }
}
