package com.lunavista.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.DayOfWeek
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProfileStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val morning = LocalDateTime.of(2026, 12, 19, 7, 0)
    private val grove = VistaSettings(scene = SceneKind.BAMBOO, winterBamboo = true, snow = .31f,
        autoScroll = true, tilt = true, shareDynamicColors = false, animationMode = AnimationMode.ECO)
    private val sea = VistaSettings(scene = SceneKind.COAST, autoTime = false, minutes = 924)
    private val rules = listOf(ScheduleRule(DayOfWeek.entries.toSet(), 420, "a"),
        ScheduleRule(DayOfWeek.entries.toSet(), 1200, "b"))
    private val plan = ProfileBook(listOf(VistaProfile("a", "Grove", grove), VistaProfile("b", "Shore", sea)),
        ProfileSchedule(enabled = true, rules = rules))

    @Test fun dimmingSurvivesProfileStorageAndApplyingAnUndimmedProfileClearsIt() {
        val light = VistaSettings(scene = SceneKind.SAKURA)
        val dark = light.withDimming(Dimming(true, 80, true)).copy(scene = SceneKind.BAMBOO)
        val profiles = ProfileBook(listOf(VistaProfile("day", "Day", light), VistaProfile("night", "Night", dark)))
        ProfileStore(context).save(settings = dark, replacement = profiles)
        val stored = ProfileStore(context).book()
        assertEquals(profiles, stored)
        assertEquals(dark, VistaSettings.load(context))
        ProfileStore(context).save(settings = stored.profiles.first().settings)
        assertEquals(light, VistaSettings.load(context))
        assertEquals(profiles, ProfileStore(context).book())
    }

    @Test fun independentWallpaperEnginesCatchUpOnceAndKeepManualChangesUntilNextSlot() {
        val engine = ProfileStore(context)
        val other = ProfileStore(context)
        assertNull(engine.advance(morning))
        assertEquals(sea, other.save(replacement = plan, now = morning.minusSeconds(1)))
        assertEquals(sea, VistaSettings.load(context))
        assertEquals(grove, engine.advance(morning))
        assertEquals(grove, VistaSettings.load(context))
        assertNull(other.advance(morning))
        val manual = grove.copy(scene = SceneKind.GARDEN)
        other.save(manual, now = morning.plusMinutes(55))
        assertNull(ProfileStore(context).advance(morning.plusHours(12)))
        assertEquals(manual, VistaSettings.load(context))
        assertEquals(sea, engine.advance(morning.plusDays(3).plusHours(13)))
        assertEquals(plan, ProfileStore(context).book())
        assertEquals(sea, VistaSettings.load(context))
        other.save(replacement = plan.copy(schedule = plan.schedule.copy(enabled = false)), now = morning)
        assertNull(engine.advance(morning.plusDays(4)))
        assertEquals(sea, VistaSettings.load(context))
    }

    @Test fun restoringCurrentAndScheduleTogetherKeepsTheRestoredWallpaperThroughRestart() {
        val restored = grove.copy(scene = SceneKind.LAKE, wind = .8f)
        val store = ProfileStore(context)
        val random = plan.copy(schedule = plan.schedule.copy(dailyRandom = true))
        store.save(restored, random, morning)
        assertNull(ProfileStore(context).advance(morning.plusMinutes(30)))
        assertEquals(restored, VistaSettings.load(context))
        val tomorrow = morning.plusDays(1)
        assertEquals(random.occurrence(tomorrow)?.profile?.settings, ProfileStore(context).advance(tomorrow))
        assertNull(store.advance(tomorrow))
    }

    @Test fun deletionPrunesFixedChangesButKeepsTheManualWallpaper() {
        val store = ProfileStore(context)
        val manual = grove.copy(scene = SceneKind.SAKURA)
        store.save(manual, plan, morning)
        assertNull(store.save(replacement = plan.withoutProfile("a"), now = morning))
        assertNull(store.advance(morning.plusMinutes(10)))
        assertEquals(manual, VistaSettings.load(context))
        assertEquals(sea, store.advance(morning.plusHours(13)))
    }

    @Test fun openEditorDoesNotOverwriteANewerScheduledChangeOnPause() {
        val now = LocalDateTime.now()
        val tomorrow = now.toLocalDate().plusDays(1).atTime(8, 0)
        val store = ProfileStore(context)
        store.save(replacement = plan, now = now)
        val editor = VistaEditor()
        val session = ProfileSession(context, editor)
        session.resume(now)
        editor.select(SceneKind.LAKE)
        store.advance(tomorrow)
        session.checkpoint(tomorrow)
        assertEquals(grove, editor.current)
        assertEquals(grove, VistaSettings.load(context))
    }

    @Test fun namesAndIdsSurviveEditsAndMergingDuplicatesPreservesScheduledTargets() {
        val renamed = plan.save("Blue hour", sea, "a")
        assertEquals("Blue hour", renamed.occurrence(morning)?.profile?.name)
        assertEquals(sea, renamed.occurrence(morning)?.profile?.settings)
        assertThrows(IllegalArgumentException::class.java) { plan.save("  gROVE  ", sea) }
        val combined = plan.addCopies(plan.profiles)
        assertEquals(listOf("Grove", "Shore", "Grove (2)", "Shore (2)"), combined.profiles.map { it.name })
        assertEquals(4, combined.profiles.map { it.id }.toSet().size)
        assertEquals(plan.occurrence(morning), combined.occurrence(morning))
        assertEquals(plan.schedule, combined.schedule)
    }

    @Test fun rejectsInvalidBytesAndOversizedFilesWithoutChangingExistingSettings() {
        ProfileStore(context).save(grove, plan, morning)
        val valid = VistaFiles.encode(VistaBackup(sea, plan)).encodeToByteArray()
        assertEquals(VistaBackup(sea, plan), readBackup(valid.inputStream()))
        assertThrows(IllegalArgumentException::class.java) {
            readBackup((valid + ByteArray(2 * 1024 * 1024) { 32 }).inputStream())
        }
        assertThrows(java.nio.charset.CharacterCodingException::class.java) {
            readBackup((valid + byteArrayOf(0xc2.toByte())).inputStream())
        }
        assertEquals(grove, VistaSettings.load(context))
        assertEquals(plan, ProfileStore(context).book())
    }
}
