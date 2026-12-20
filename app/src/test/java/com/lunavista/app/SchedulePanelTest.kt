package com.lunavista.app

import android.app.TimePickerDialog
import android.content.DialogInterface
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SchedulePanelTest {
    @get:Rule val ui = createAndroidComposeRule<ComponentActivity>()
    private var book by mutableStateOf(ProfileBook(
        profiles = listOf(
            VistaProfile("am", "Daybreak", VistaSettings(scene = SceneKind.SAKURA)),
            VistaProfile("pm", "Afterglow", VistaSettings(scene = SceneKind.COAST))
        ),
        schedule = ProfileSchedule(seed = 47)
    ))

    private fun show() {
        ui.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).padding(16.dp)) {
                        SchedulePanel(book) { next ->
                            book = book.copy(schedule = next).also { it.validate() }
                        }
                    }
                }
            }
        }
    }

    private fun chooseTime(hour: Int, minute: Int) {
        ui.onNodeWithContentDescription("Change time").performScrollTo().performClick()
        ui.runOnIdle {
            val dialog = ShadowDialog.getLatestDialog() as TimePickerDialog
            dialog.updateTime(hour, minute)
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        }
        ui.waitForIdle()
    }

    @Test fun schedulingIsUnavailableUntilAProfileIsSaved() {
        book = ProfileBook()
        show()
        ui.onNodeWithText("Use schedule").assertIsOff().assertIsNotEnabled()
        ui.onNodeWithText("Add change").assertDoesNotExist()
        ui.onNodeWithText("Daily shuffle").assertDoesNotExist()
    }

    @Test fun weeklyChangesSupportRandomAndFixedProfilesWithoutConflictingTimes() {
        show()
        ui.onNodeWithText("Use schedule").assertIsNotEnabled()
        ui.onNodeWithText("Add change").performScrollTo().performClick()
        ui.onNodeWithText("Weekdays").performScrollTo().performClick()
        ui.onNodeWithText("Daybreak").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithText("Use schedule").performScrollTo().performClick().assertIsOn()
        val first = ui.runOnIdle { book.schedule.rules.single() }
        assertEquals("am", first.profileId)
        assertEquals(DayOfWeek.values().take(5).toSet(), first.days)

        ui.onNodeWithText("Add change").performScrollTo().performClick()
        chooseTime(first.minute / 60, first.minute % 60)
        ui.onNodeWithText("Save").assertIsNotEnabled()
        ui.onNodeWithText("already scheduled", substring = true).assertExists()
        ui.onNodeWithText("Weekends").performScrollTo().performClick()
        ui.onNodeWithText("Random profile").assertIsSelected()
        ui.onNodeWithText("Save").assertIsEnabled().performClick()
        ui.runOnIdle {
            assertEquals(ScheduleRule(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), first.minute, null),
                book.schedule.rules.last())
        }

        ui.onNodeWithContentDescription("Edit change for Random profile", substring = true)
            .performScrollTo().performClick()
        ui.onNodeWithContentDescription("Saturday").performScrollTo().performClick().assertIsOff()
        ui.onNodeWithContentDescription("Sunday").performScrollTo().performClick().assertIsOff()
        ui.onNodeWithText("Save").assertIsNotEnabled()
        ui.onNodeWithContentDescription("Sunday").performClick()
        ui.onNodeWithText("Afterglow").performScrollTo().performClick()
        ui.onNodeWithText("Save").performClick()
        ui.runOnIdle {
            assertEquals(listOf(first, ScheduleRule(setOf(DayOfWeek.SUNDAY), first.minute, "pm")),
                book.schedule.rules)
        }
        for (name in listOf("Afterglow", "Daybreak")) {
            ui.onNodeWithContentDescription("Delete change for $name", substring = true)
                .performScrollTo().performClick()
            ui.onNodeWithText("Delete").performClick()
        }
        ui.onNodeWithText("Use schedule").assertIsOff().assertIsNotEnabled()
        ui.runOnIdle { assertTrue(book.schedule.rules.isEmpty()) }
    }

    @Test
    @Config(qualifiers = "en-rUS-w780dp-h380dp-land-xhdpi")
    fun dailyShuffleKeepsItsTimeAndDoesNotReplaceWeeklyRules() {
        show()
        ui.onNodeWithText("Daily shuffle").performScrollTo().performClick().assertIsSelected()
        chooseTime(17, 45)
        ui.onNodeWithText("Use schedule").performScrollTo().performClick().assertIsOn()
        val daily = ProfileSchedule(enabled = true, dailyRandom = true, dailyMinute = 1065, seed = 47)
        ui.runOnIdle { assertEquals(daily, book.schedule) }
        ui.onNodeWithText("Weekly").performScrollTo().performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.runOnIdle { assertEquals(daily, book.schedule) }
        ui.onNodeWithText("Weekly").performScrollTo().performClick()
        ui.onNodeWithText("Save").performClick()
        ui.onNodeWithText("Weekly").assertIsSelected()
        val weekly = ui.runOnIdle { book.schedule }
        assertTrue(weekly.enabled)
        assertEquals(1, weekly.rules.size)
        ui.onNodeWithText("Daily shuffle").performScrollTo().performClick()
        ui.runOnIdle { assertEquals(daily.copy(rules = weekly.rules), book.schedule) }
        ui.onNodeWithText("Weekly").performScrollTo().performClick()
        ui.onNodeWithText("Use schedule").performScrollTo().performClick().assertIsOff()
        ui.runOnIdle { assertEquals(weekly.copy(enabled = false), book.schedule) }
    }
}
