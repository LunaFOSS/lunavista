package com.lunavista.app

import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VistaSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = VistaSettings.prefs(context)
    private val store = ProfileStore(context)

    @Test fun dimmingStartsOffAndStaysWithEachSceneAcrossPresetsAndRestarts() {
        prefs.edit { putString("scene", "GARDEN") }
        val original = VistaSettings.load(context)
        assertEquals(Dimming(false, 25, false), original.dimming)
        for (kind in SceneKind.entries) assertSame(original.dimming, original.copy(scene = kind).dimming)

        val garden = Dimming(true, 58, true)
        val forest = Dimming(false, 33, true)
        val first = original.withDimming(garden)
        assertEquals(original.art, first.art)
        for (look in Look.entries) {
            val changed = first.withLook(look)
            assertEquals(look, changed.look)
            assertEquals(garden, changed.dimming)
        }
        val edited = first.withArt(first.art.copy(landmarks = false))
        assertEquals(garden, edited.dimming)
        val saved = edited.copy(scene = SceneKind.FOREST).withDimming(forest).copy(scene = SceneKind.LAKE)
        store.save(saved)
        val restored = VistaSettings.load(context)
        assertEquals(saved, restored)
        assertSame(original.dimming, restored.dimming)
        assertEquals(forest, restored.copy(scene = SceneKind.FOREST).dimming)
        assertEquals(garden, restored.copy(scene = SceneKind.GARDEN).dimming)

        val reset = restored.copy(scene = SceneKind.GARDEN).withDimming(Dimming())
        store.save(reset)
        assertFalse(prefs.all.keys.any { it.startsWith("dimming.GARDEN.") })
        val reloaded = VistaSettings.load(context)
        assertSame(original.dimming, reloaded.dimming)
        assertEquals(edited.art, reloaded.art)
        assertEquals(forest, reloaded.copy(scene = SceneKind.FOREST).dimming)
    }

    @Test fun missingLayersInheritThePresetAndClearedLayersStayEmpty() {
        prefs.edit { putString("art.BEACH.trees", "NONE") }
        val loaded = VistaSettings.load(context)
        val base = Look.SIGNATURE.art(SceneKind.BEACH)
        assertEquals(base.copy(trees = TreeStyle.NONE), loaded.art)
        val cleared = loaded.withArt(loaded.art.copy(accents = emptySet(), details = emptySet()))
        store.save(cleared)
        assertEquals(cleared, VistaSettings.load(context))
        store.save(cleared.withLook(Look.SIGNATURE))
        assertEquals(base, VistaSettings.load(context).art)
    }

    @Test fun sceneEditsStayIndependentWhenTogglingLandmarksAndRestoringPresets() {
        val garden = VistaSettings(scene = SceneKind.GARDEN)
        val accents = setOf(AccentStyle.BIRDS, AccentStyle.PETALS, AccentStyle.METEORS)
        val custom = garden.art.copy(accents = accents, landmarks = false)
        val arctic = garden.withArt(custom).copy(scene = SceneKind.ARCTIC)
        assertTrue(arctic.art.landmarks)
        val cabinHidden = arctic.art.copy(landmarks = false)
        store.save(arctic.withArt(cabinHidden))
        assertEquals(setOf("BIRDS", "PETALS", "METEORS"), prefs.getStringSet("art.GARDEN.accents", null))

        val saved = VistaSettings.load(context)
        assertEquals(SceneKind.ARCTIC, saved.scene)
        assertEquals(cabinHidden, saved.art)
        val back = saved.copy(scene = SceneKind.GARDEN)
        assertEquals(custom, back.art)
        assertNull(back.look)
        store.save(back.withArt(back.art.copy(landmarks = true)))
        val shown = VistaSettings.load(context)
        assertEquals(custom.copy(landmarks = true), shown.art)

        store.save(shown.withLook(Look.SIGNATURE))
        val restored = VistaSettings.load(context)
        assertEquals(garden.art, restored.art)
        assertEquals(Look.SIGNATURE, restored.look)
        assertFalse(prefs.contains("art.GARDEN.accents"))
        assertFalse(prefs.contains("art.GARDEN.landmarks"))
        assertEquals(cabinHidden, restored.copy(scene = SceneKind.ARCTIC).art)
    }

    @Test fun lanternAvailabilityAndSavedSelectionsAgreeForEveryScene() {
        val water = setOf(SceneKind.BEACH, SceneKind.LAKE, SceneKind.CITY,
            SceneKind.GARDEN, SceneKind.SHRINE, SceneKind.COAST)
        assertEquals(water, SceneKind.entries.filter { AccentStyle.TORO_NAGASHI.available(it) }.toSet())
        assertTrue(SceneKind.entries.all { AccentStyle.SKY_LANTERNS.available(it) })
        prefs.edit {
            for (kind in SceneKind.entries) {
                putStringSet("art.${kind.name}.accents", setOf("SKY_LANTERNS", "TORO_NAGASHI", "BIRDS"))
            }
        }
        val loaded = VistaSettings.load(context)
        for (kind in SceneKind.entries) {
            val shared = setOf(AccentStyle.SKY_LANTERNS, AccentStyle.BIRDS)
            val expected = if (kind in water) shared + AccentStyle.TORO_NAGASHI else shared
            assertEquals(kind.name, expected, loaded.copy(scene = kind).art.accents)
        }
    }

    @Test fun unknownValuesAndUnavailableAccentsDoNotDiscardValidSelections() {
        prefs.edit {
            putString("scene", "UNKNOWN")
            putString("animationMode", "UNKNOWN")
            putString("art.BEACH.trees", "UNKNOWN")
            putStringSet("art.BEACH.accents", setOf("BALLOON", "UNKNOWN", "SAILBOAT"))
            putStringSet("art.DESERT.accents", setOf("SAILBOAT", "BIRDS", "UNKNOWN"))
        }
        val loaded = VistaSettings.load(context)
        assertEquals(SceneKind.BEACH, loaded.scene)
        assertEquals(AnimationMode.ADAPTIVE, loaded.animationMode)
        assertEquals(TreeStyle.PALM, loaded.art.trees)
        assertEquals(setOf(AccentStyle.BALLOON, AccentStyle.SAILBOAT), loaded.art.accents)
        assertEquals(setOf(AccentStyle.BIRDS), loaded.copy(scene = SceneKind.DESERT).art.accents)
        store.save(loaded)
        assertEquals(setOf("BIRDS"), prefs.getStringSet("art.DESERT.accents", null))
    }
}
