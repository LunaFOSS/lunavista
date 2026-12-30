package com.lunavista.app

import android.app.WallpaperManager
import android.content.ComponentName
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.core.view.allViews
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
class ControlsTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun dimmingStaysWithTheSceneAcrossLooksAndCanBeSwitchedOffWithoutLosingTheAmount() {
        fun scene(name: String) = ui.onNodeWithText(name).performScrollTo().performClick()
        val switch = ui.onNodeWithText("Dim wallpaper")
        val level = ui.onNodeWithContentDescription("Dimming strength")
        val night = ui.onNodeWithText("Ease off at night")
        scene("Sakura")
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(720f) }
        switch.performScrollTo().assertIsOff()
        level.assertDoesNotExist()
        switch.performClick().assertIsOn()
        night.performScrollTo().assertIsOff()
        level.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(37f) }
        night.performScrollTo().performClick().assertIsOn()
        scene("Soft")
        ui.onNodeWithText("Soft").assertIsSelected()
        ui.runOnIdle {
            val preview = ui.activity.window.decorView.allViews.filterIsInstance<VistaPreview>().single()
            assertEquals(Dimming(true, 37, true), preview.settings.dimming)
            assertEquals(720, preview.settings.minutes)
        }
        scene("Garden")
        switch.performScrollTo().assertIsOff()
        scene("Sakura")
        switch.performScrollTo().assertIsOn().performClick()
        level.assertDoesNotExist()
        switch.performClick()
        night.performScrollTo().assertIsOn()
        ui.onNodeWithText("37%").assertExists()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertEquals(Dimming(true, 37, true), saved.dimming)
            assertEquals(Dimming(), saved.copy(scene = SceneKind.GARDEN).dimming)
        }
    }

    @Test fun winterLandscapeIsOnlyShownForBambooAndStaysOnAcrossStyleChanges() {
        val winter = ui.onNodeWithText("Winter landscape")
        winter.assertDoesNotExist()
        ui.onNodeWithText("Bamboo").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(540f) }
        winter.performScrollTo().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithText("Signature").assertIsSelected()
        ui.runOnIdle {
            val preview = ui.activity.window.decorView.allViews.filterIsInstance<VistaPreview>().single()
            assertTrue(preview.settings.winterBamboo)
            assertEquals(0f, preview.settings.snow, 0f)
        }
        ui.onNodeWithText("Soft").performScrollTo().performClick().assertIsSelected()
        winter.assertIsOn()
        ui.onNodeWithText("Customize layers").performScrollTo().performClick()
        ui.onNodeWithText("Stone lanterns").performScrollTo().performClick().assertIsOff()
        winter.performScrollTo().assertIsOn()
        ui.onNodeWithText("Forest").performScrollTo().performClick()
        winter.assertDoesNotExist()
        ui.onNodeWithText("Graphic").performScrollTo().performClick()
        ui.onNodeWithText("Bamboo").performScrollTo().performClick()
        winter.performScrollTo().assertIsOn().performClick().assertIsOff().performClick().assertIsOn()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertTrue(saved.winterBamboo)
            assertEquals(Look.SOFT.art(SceneKind.BAMBOO).copy(landmarks = false), saved.art)
            assertEquals(0f, saved.snow, 0f)
        }
    }

    @Test fun waterAndSkyLanternsCanBeToggledSeparatelyAlongsideOtherMotion() {
        ui.onNodeWithText("Shrine").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1140f) }
        ui.onNodeWithText("Customize layers").performScrollTo().performClick()
        ui.onNodeWithText("In motion").performScrollTo().performClick()
        ui.onNodeWithText("Clear all").performScrollTo().performClick()
        ui.onNodeWithText("Fireflies").performScrollTo().performClick()
        val water = ui.onNodeWithText("Tōrō nagashi")
        val sky = ui.onNodeWithText("Sky lanterns")
        water.performScrollTo().performClick().assertIsSelected()
        sky.performScrollTo().performClick().assertIsSelected()
        water.performScrollTo().performClick().assertIsNotSelected()
        sky.assertIsSelected()
        water.performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Fireflies").assertIsSelected()
        ui.onNodeWithText("Clear all").performScrollTo()
        water.assertIsDisplayed()
        sky.assertIsDisplayed()

        ui.onNodeWithText("Garden").performScrollTo().performClick()
        ui.onNodeWithText("Clear all").performScrollTo().performClick()
        water.performScrollTo().performClick().assertIsSelected()
        sky.performScrollTo().performClick().assertIsSelected()
        sky.performClick().assertIsNotSelected()
        water.assertIsSelected()

        ui.onNodeWithText("Forest").performScrollTo().performClick()
        water.assertDoesNotExist()
        ui.onNodeWithText("Clear all").performScrollTo().performClick()
        sky.performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Shrine").performScrollTo().performClick()
        water.assertIsSelected()
        sky.assertIsSelected()
        ui.onNodeWithText("Fireflies").assertIsSelected()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertEquals(SceneKind.SHRINE, saved.scene)
            assertEquals(setOf(AccentStyle.TORO_NAGASHI, AccentStyle.SKY_LANTERNS, AccentStyle.FIREFLIES),
                saved.art.accents)
            assertEquals(setOf(AccentStyle.TORO_NAGASHI), saved.copy(scene = SceneKind.GARDEN).art.accents)
            assertEquals(setOf(AccentStyle.SKY_LANTERNS), saved.copy(scene = SceneKind.FOREST).art.accents)
        }
    }

    @Test fun aSceneCanKeepMultipleMotionEffectsAndHideItsBuildings() {
        ui.onNodeWithText("Garden").performClick().assertIsSelected()
        ui.onNodeWithContentDescription("Time of day").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1140f) }
        ui.onNodeWithText("Customize layers").performScrollTo().performClick()
        ui.onNodeWithText("Foreground").performScrollTo().performClick()
        ui.onNodeWithText("Rocks").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Wildflowers").assertIsSelected()
        ui.onNodeWithText("Foreground").performScrollTo().performClick()
        ui.onNodeWithText("Pagoda and bridge").performScrollTo().assertIsOn().performClick().assertIsOff()
        ui.onNodeWithText("In motion").performScrollTo().performClick()
        ui.onNodeWithText("Clear all").performScrollTo().performClick()
        ui.onNodeWithText("Birds").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Fireflies").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Petals").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Birds").assertIsSelected()
        ui.onNodeWithText("Pagoda and bridge").performScrollTo().performClick().assertIsOn()
        ui.onNodeWithContentDescription("Full screen preview").performClick()
        ui.onNodeWithContentDescription("Close preview").performClick()
        ui.onNodeWithText("Fireflies").assertIsSelected()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertEquals(SceneKind.GARDEN, saved.scene)
            assertEquals(1140, saved.minutes)
            assertTrue(saved.art.landmarks)
            assertEquals(setOf(DetailStyle.MEADOW, DetailStyle.ROCK), saved.art.details)
            assertEquals(setOf(AccentStyle.BIRDS, AccentStyle.FIREFLIES, AccentStyle.PETALS), saved.art.accents)
        }
    }

    @Test fun frameRateTapsUpdateThePreviewAndPersistAcrossScenes() {
        ui.onNodeWithText("Forest").performClick()
        ui.onNodeWithText("Snow").performScrollTo().performClick()
        ui.onNodeWithText("Adaptive").performScrollTo().assertIsSelected()
        val preview = ui.runOnIdle {
            ui.activity.window.decorView.allViews.filterIsInstance<VistaPreview>().single()
        }
        for (mode in listOf(AnimationMode.ECO, AnimationMode.SMOOTH)) {
            ui.onNodeWithText(mode.label).performScrollTo().performTouchInput { click() }.assertIsSelected()
            ui.runOnIdle {
                assertEquals(mode, preview.settings.animationMode)
                assertTrue(preview.settings.snow > 0f)
            }
        }
        ui.onNodeWithText("Sakura").performScrollTo().performClick()
        ui.onNodeWithText("Smooth").assertIsSelected()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertEquals(SceneKind.SAKURA, saved.scene)
            assertEquals(AnimationMode.SMOOTH, saved.animationMode)
        }
    }

    @Test fun layoutCanBeRestoredOnAnotherDeviceByNumber() {
        ui.onNodeWithText("Scene layout").performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("47")
        ui.onNodeWithText("Use layout").performScrollTo().performClick()
        ui.onNodeWithText("Seed 47").assertExists()
        ui.onNodeWithText("Restore original layout").performScrollTo().performClick()
        ui.onNodeWithText("Seed ${VistaSettings.DEFAULT_SEED}").assertExists()
    }

    @Test fun customLayersStayWithTheirSceneAndForestGraphicRestoresBothTreeLayers() {
        ui.onNodeWithText("Device time").performClick()
        ui.onNodeWithContentDescription("Time of day").performSemanticsAction(SemanticsActions.SetProgress) { it(450f) }
        ui.onNodeWithText("Lake").performClick().assertIsSelected()
        ui.onNodeWithText("Signature").assertIsSelected()
        ui.onNodeWithText("Customize layers").performScrollTo().performClick()
        ui.onNodeWithText("Trees").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Trees: Spruce").assertIsSelected()
        ui.onNodeWithContentDescription("Trees: Broadleaf").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Signature").assertIsNotSelected()
        ui.onNodeWithText("Custom").assertExists()

        ui.onNodeWithText("Forest").onParent().performScrollTo()
        ui.onNodeWithText("Forest").performClick().assertIsSelected()
        ui.onNodeWithText("Water").assertDoesNotExist()
        ui.onNodeWithText("Distant trees").performScrollTo().performClick().assertIsOff()
        ui.onNodeWithText("Nearby trees").performScrollTo().performClick().assertIsOff()
        ui.onNodeWithText("Forest style").performScrollTo()
        ui.onNodeWithText("Classic").assertDoesNotExist()
        ui.onNodeWithText("Graphic").performClick().assertIsSelected()
        ui.onNodeWithContentDescription("Trees: Triangles").assertIsSelected()
        ui.onNodeWithText("Distant trees").assertIsOn()
        ui.onNodeWithText("Nearby trees").assertIsOn()

        ui.onNodeWithText("Lake").onParent().performScrollTo()
        ui.onNodeWithText("Lake").performClick()
        ui.onNodeWithContentDescription("Trees: Broadleaf").assertIsSelected()
        ui.onNodeWithText("Custom").assertExists()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val saved = VistaSettings.load(ui.activity)
            assertEquals(SceneKind.LAKE, saved.scene)
            assertNull(saved.look)
            assertEquals(TreeStyle.BROADLEAF, saved.art.trees)
            assertEquals(PeakStyle.ALPINE, saved.art.peaks)
            assertEquals(Look.GRAPHIC, saved.copy(scene = SceneKind.FOREST).look)
            assertEquals(Look.SIGNATURE, saved.copy(scene = SceneKind.BEACH).look)
        }
    }

    @Test fun verticalScrollingHoldsThePreviewUntilTheListSettles() {
        ui.onNodeWithText("Sakura").performClick()
        val preview = ui.runOnIdle {
            ui.activity.window.decorView.allViews.filterIsInstance<VistaPreview>().single()
        }
        ui.mainClock.autoAdvance = false
        try {
            ui.onRoot().performTouchInput {
                down(percentOffset(.15f, .86f))
                moveTo(percentOffset(.15f, .74f), delayMillis = 32)
                moveTo(percentOffset(.15f, .60f), delayMillis = 32)
            }
            ui.mainClock.advanceTimeBy(64L)
            ui.runOnIdle { assertTrue("hold during a drag", preview.scrolling) }
            ui.onRoot().performTouchInput {
                for (step in 1..8) {
                    moveTo(percentOffset(.15f, .60f - .03f * step), delayMillis = 12)
                }
                up()
            }
            ui.mainClock.advanceTimeBy(64L)
            ui.runOnIdle { assertTrue("hold during a fling", preview.scrolling) }
        } finally {
            ui.mainClock.autoAdvance = true
        }
        ui.runOnIdle {
            assertFalse(preview.scrolling)
            assertEquals(SceneKind.SAKURA, preview.settings.scene)
        }
        ui.onNodeWithText("Device time").performScrollTo()
        ui.onNodeWithContentDescription("Time of day").performSemanticsAction(SemanticsActions.SetProgress) { it(745f) }
        ui.runOnIdle {
            assertFalse(preview.scrolling)
            assertEquals(745, preview.settings.minutes)
        }
    }

    @Test fun draggingSakuraClockUpdatesAnActivePreviewAndSavesTheFinalMinute() {
        ui.onNodeWithText("Sakura").performClick()
        val slider = ui.onNodeWithContentDescription("Time of day").performScrollTo()
        val preview = ui.runOnIdle {
            ui.activity.window.decorView.allViews.filterIsInstance<VistaPreview>().single()
        }
        slider.performTouchInput { down(percentOffset(.15f, .5f)) }
        ui.runOnIdle { assertTrue(preview.controlsPressed) }
        slider.performTouchInput {
            moveTo(percentOffset(.36f, .5f), delayMillis = 30)
            moveTo(percentOffset(.5f, .5f), delayMillis = 30)
        }
        val halfway = ui.runOnIdle {
            assertTrue(preview.controlsPressed)
            assertFalse(preview.scrolling)
            assertFalse(preview.settings.autoTime)
            preview.settings.minutes
        }
        assertTrue("midpoint was $halfway", halfway in 590..850)
        slider.performTouchInput {
            moveTo(percentOffset(.86f, .5f), delayMillis = 50)
            up()
        }
        val end = ui.runOnIdle {
            assertFalse(preview.controlsPressed)
            assertTrue(preview.settings.minutes > halfway + 300)
            preview.settings.minutes
        }
        ui.onNodeWithText("Device time").assertIsOff()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle { assertEquals(end, VistaSettings.load(ui.activity).minutes) }
    }

    @Test fun classicForestCanBeAssembledFromTheLayerControls() {
        ui.onNodeWithText("Forest").performClick()
        ui.onNodeWithText("Customize layers").performScrollTo().performClick()
        for ((category, value) in listOf("Trees" to "Triangles", "Peaks" to "Angular",
            "Sky colors" to "Original", "Sun & moon" to "Off", "Night stars" to "Pinpoints",
            "Cloud style" to "Feathered")) {
            ui.onNodeWithText(category).performScrollTo().performClick()
            ui.onNodeWithContentDescription("$category: $value").performScrollTo().performClick().assertIsSelected()
            ui.onNodeWithText(category).performScrollTo().performClick()
        }
        ui.onNodeWithText("Foreground").performScrollTo().performClick()
        ui.onNodeWithText("Clear details").performScrollTo().performClick()
        ui.onNodeWithText("In motion").performScrollTo().performClick()
        ui.onNodeWithText("Clear all").performScrollTo().performClick()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val state = VistaSettings.load(ui.activity)
            assertNull(state.look)
            assertEquals(Art(TreeStyle.CLASSIC, PeakStyle.CLASSIC, StarStyle.CLASSIC, CloudStyle.CLASSIC,
                SkyStyle.NONE, WaterStyle.SILK, emptySet(), palette = SkyPalette.CLASSIC), state.art)
        }
    }

    @Test fun manualWeatherEditsSurviveTheFullScreenPreview() {
        ui.onNodeWithText("Fine-tune weather").performScrollTo().performClick()
        val cloudCover = ui.onNodeWithContentDescription("Cloud cover")
        cloudCover.performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(.37f) }
        ui.onNodeWithContentDescription("Full screen preview").performClick()
        ui.onNodeWithContentDescription("Close preview").performClick()
        cloudCover.assertExists()
        ui.onNodeWithText("37%").assertExists()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            assertEquals(.37f, VistaSettings.load(ui.activity).clouds, .001f)
            assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty())
        }
    }

    @Test fun weatherSetupDoesNotOptInWithoutConfirmation() {
        ui.onNodeWithText("Set up").performScrollTo().performClick()
        ui.onNodeWithText("Use live weather").assertIsNotEnabled()
        ui.onNodeWithText("Cancel").performScrollTo().performClick()
        assertTrue(WeatherFeed.prefs(ui.activity).all.isEmpty())
    }

    @Test fun androidColorPreferencesPersistAndValidateInput() {
        ui.onNodeWithText("Dynamic colors").performScrollTo().assertIsOn()
        ui.onNodeWithText("12%").assertExists()
        ui.onNodeWithContentDescription("Minimum color change").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(21f) }
        ui.onNodeWithText("21%").assertExists()
        ui.onNodeWithText("Dynamic colors").performClick()
        ui.onNodeWithText("Fixed color").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Original violet").assertIsSelected()
        ui.onNodeWithText("Use current sky").performScrollTo().performClick()
        ui.onNodeWithText("Use color").assertIsEnabled()
        ui.onNode(hasSetTextAction()).performScrollTo().performTextReplacement("#-01234")
        ui.onNodeWithText("Use color").assertIsNotEnabled()
        ui.onNode(hasSetTextAction()).performTextReplacement("#372a7c")
        ui.onNodeWithText("Use color").performScrollTo().performClick()
        ui.onNodeWithText("#372A7C").assertExists()
        ui.onNodeWithText("Dynamic colors").performScrollTo().performClick()
        ui.onNodeWithText("21%").assertExists()
        ui.onNodeWithText("Dynamic colors").performClick()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val s = VistaSettings.load(ui.activity)
            assertFalse(s.shareDynamicColors)
            assertEquals(21, s.colorThreshold)
            assertEquals(0xFF372A7C.toInt(), s.staticColor)
        }
    }

    @Test fun previewSettingsAndPicker() {
        ui.onNodeWithText("Beach").assertIsDisplayed().assertIsSelected()
        ui.onNodeWithText("Signature").assertIsSelected()
        ui.onNodeWithText("Time of day").assertIsDisplayed()
        ui.onNodeWithText("Device time").assertIsOn().performClick()
        ui.onNodeWithContentDescription("Time of day").performSemanticsAction(SemanticsActions.SetProgress) { it(1060f) }
        ui.onNodeWithContentDescription("Full screen preview").performClick()
        ui.onNodeWithContentDescription("Close preview").performClick()
        ui.onNodeWithText("Device time").performClick().assertIsOn()
        // At least one position must differ from the system clock, including at 18:30.
        ui.onNodeWithContentDescription("Time of day").performSemanticsAction(SemanticsActions.SetProgress) { it(1100f) }
        ui.onNodeWithContentDescription("Time of day").performSemanticsAction(SemanticsActions.SetProgress) { it(1110f) }
        ui.onNodeWithText("Device time").assertIsOff()
        ui.onNodeWithText("Snow").performScrollTo().performClick()
        ui.onNodeWithText("Fine-tune weather").performScrollTo().performClick()
        ui.onNodeWithContentDescription("Snow").performScrollTo().performSemanticsAction(SemanticsActions.SetProgress) { it(.7f) }
        ui.onNodeWithText("Dates").performScrollTo()
        ui.onNodeWithText("Star").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("More effects").performScrollTo().performClick()
        ui.onNodeWithText("Hanukkiah").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Aurora").performScrollTo().performClick().assertIsSelected()
        ui.onNodeWithText("Dates").performScrollTo().performClick()
        ui.onNode(hasText("Clear") and hasAnyAncestor(isDialog())).performClick()
        ui.waitUntil(5_000) {
            ui.onAllNodes(isToggleable() and hasAnyAncestor(isDialog())).fetchSemanticsNodes().isNotEmpty()
        }
        ui.onNode(hasScrollToKeyAction()).performScrollToKey(SpecialDay.HANUKKAH.name)
        ui.onNodeWithText("First day of Hanukkah").performClick().assertIsOn()
        val hanukkah = ui.onNodeWithContentDescription("Effect for First day of Hanukkah")
        hanukkah.assertTextEquals("Hanukkiah").performClick()
        ui.onNode(hasText("Lights") and hasAnyAncestor(isPopup())).performScrollTo().performClick()
        hanukkah.assertTextEquals("Lights")
        ui.onNode(hasScrollToKeyAction()).performScrollToIndex(0)
        ui.onNodeWithText("Reset effects for selected dates").performClick()
        ui.onNode(hasScrollToKeyAction()).performScrollToKey(SpecialDay.EID_AL_FITR.name)
        ui.onNodeWithText("Eid al-Fitr").assertIsOff().performClick().assertIsOn()
        ui.onNodeWithContentDescription("Effect for Eid al-Fitr").performClick()
        ui.onNode(hasText("Kite") and hasAnyAncestor(isPopup())).performClick()
        ui.onNode(hasText("Done") and hasAnyAncestor(isDialog())).performClick()
        ui.onNodeWithText("Set wallpaper").performClick()
        ui.runOnIdle {
            val state = VistaSettings.load(ui.activity)
            assertFalse(state.autoTime)
            assertEquals(1110, state.minutes)
            assertEquals(Occasion.AURORA, state.occasion)
            assertEquals(mapOf(SpecialDay.HANUKKAH to Occasion.HANUKKIAH,
                SpecialDay.EID_AL_FITR to Occasion.KITE), state.specialDays.celebrations)
            assertEquals(.7f, state.snow, .01f)
            val intent = shadowOf(ui.activity).nextStartedActivity
            assertEquals(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER, intent.action)
            assertEquals(ComponentName(ui.activity, VistaWallpaper::class.java),
                intent.getParcelableExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName::class.java))
        }
    }
}
