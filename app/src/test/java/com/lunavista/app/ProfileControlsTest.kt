package com.lunavista.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import java.io.ByteArrayOutputStream
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ProfileControlsTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) = ui.onNodeWithText(text).performClick()
    private fun save(name: String) {
        tap("Save as profile")
        ui.onNode(hasSetTextAction()).performTextReplacement(name)
        tap("Save")
    }

    @Test
    @Config(qualifiers = "en-rUS-w891dp-h411dp-land-xhdpi")
    fun landscapeKeepsProfileActionsBesideTheScrollingLibrary() {
        val profiles = SceneKind.entries.map {
            VistaProfile(it.name, "Saved ${it.label}", VistaSettings(scene = it))
        }
        ui.runOnIdle { ProfileStore(ui.activity).save(replacement = ProfileBook(profiles)) }
        ui.activityRule.scenario.recreate()
        tap("Profiles")

        val save = ui.onNodeWithText("Save as profile").assertIsDisplayed()
        val first = ui.onNodeWithText(profiles.first().name).assertIsDisplayed()
        assertTrue(save.getUnclippedBoundsInRoot().right <= first.getUnclippedBoundsInRoot().left)

        val last = profiles.last()
        ui.onNode(hasScrollToKeyAction()).performScrollToKey(last.id)
        save.assertIsDisplayed()
        ui.onNodeWithText("Schedule").assertIsDisplayed()
        ui.onNodeWithText(last.name).assertIsDisplayed().performClick()
        ui.runOnIdle { assertEquals(last.settings, VistaSettings.load(ui.activity)) }
    }

    @Test fun saveApplyRenameUpdateDeleteAndSchedule() {
        ui.onNodeWithText("Bamboo").performScrollTo().performClick()
        ui.onNodeWithText("Winter landscape").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(360f) }
        tap("Profiles")
        save("First snow")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Shrine").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1120f) }
        tap("Profiles")
        save("Evening at the shrine")
        ui.onNodeWithContentDescription("Options for First snow").performClick()
        tap("Rename")
        ui.onNode(hasSetTextAction()).performTextReplacement("Bamboo at dawn")
        tap("Save")
        ui.onNodeWithText("Bamboo at dawn").assertIsDisplayed()
        tap("Schedule")
        tap("Add change")
        tap("Bamboo at dawn")
        tap("Save")
        tap("Add change")
        ui.onNodeWithText("Random profile").assertIsSelected()
        tap("Weekdays")
        tap("Save")
        tap("Use schedule")
        ui.onNodeWithText("Use schedule").assertIsOn()
        tap("Daily shuffle")
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("On · Daily shuffle").assertIsDisplayed()
        tap("Bamboo at dawn")
        ui.onNodeWithText("Winter landscape").performScrollTo().assertIsOn()
        ui.runOnIdle {
            val settings = VistaSettings.load(ui.activity)
            assertEquals(SceneKind.BAMBOO, settings.scene)
            assertEquals(360, settings.minutes)
            assertTrue(settings.winterBamboo)
            val library = ProfileStore(ui.activity).book()
            assertTrue(library.schedule.enabled && library.schedule.dailyRandom)
            assertEquals(library.profiles.first().id, library.schedule.rules.first().profileId)
        }
        tap("Profiles")
        ui.onNodeWithContentDescription("Options for Evening at the shrine").performClick()
        tap("Update from current")
        tap("Update")
        ui.runOnIdle { assertEquals(1, ProfileStore(ui.activity).book().profiles.map { it.settings }.distinct().size) }
        ui.onNodeWithContentDescription("Options for Bamboo at dawn").performClick()
        tap("Delete")
        tap("Delete")
        ui.runOnIdle {
            val library = ProfileStore(ui.activity).book()
            assertEquals(1, library.profiles.size)
            assertTrue(library.schedule.enabled)
            assertNull(library.schedule.rules.single().profileId)
        }
    }

    @Test fun documentPickerExportAndReviewThenImportCopies() {
        val uri = Uri.parse("content://test/settings.json")
        val bytes = ByteArrayOutputStream()
        tap("Profiles")
        save("Blue water")
        tap("Export settings")
        tap("Export")
        ui.runOnIdle {
            val activity = shadowOf(ui.activity)
            val intent = activity.nextStartedActivityForResult.intent
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
            assertEquals("application/json", intent.type)
            assertTrue(intent.getStringExtra(Intent.EXTRA_TITLE)!!.startsWith("LunaVista-settings-"))
            shadowOf(ui.activity.contentResolver).registerOutputStream(uri, bytes)
            activity.receiveResult(intent, Activity.RESULT_OK, Intent().setData(uri))
        }
        ui.waitUntil(8000) { bytes.size() > 0 }
        val backup = readBackup(bytes.toByteArray().inputStream())
        assertEquals(SceneKind.BEACH, backup.settings!!.scene)
        assertEquals("Blue water", backup.book!!.profiles.single().name)
        ui.onNodeWithContentDescription("Back").performClick()
        ui.onNodeWithText("Garden").performScrollTo().performClick()
        tap("Profiles")
        tap("Import settings")
        ui.runOnIdle {
            val activity = shadowOf(ui.activity)
            val intent = activity.nextStartedActivityForResult.intent
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
            shadowOf(ui.activity.contentResolver).registerInputStream(uri, bytes.toByteArray().inputStream())
            activity.receiveResult(intent, Activity.RESULT_OK, Intent().setData(uri))
        }
        ui.waitUntil(8000) { ui.onAllNodesWithText("Review import").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Replace profiles and schedule").assertIsOff()
        ui.runOnIdle { assertEquals(1, ProfileStore(ui.activity).book().profiles.size) }
        tap("Import")
        ui.onNodeWithText("Blue water (2)").assertIsDisplayed()
        ui.runOnIdle { assertEquals(SceneKind.BEACH, VistaSettings.load(ui.activity).scene) }
    }
}
