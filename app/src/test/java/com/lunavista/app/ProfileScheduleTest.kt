package com.lunavista.app

import java.time.DayOfWeek.*
import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class ProfileScheduleTest {
    private val monday = LocalDateTime.of(2026, 12, 21, 0, 0)
    private val garden = VistaProfile("a", "Garden", VistaSettings(scene = SceneKind.GARDEN))
    private val lake = VistaProfile("b", "Lake", VistaSettings(scene = SceneKind.LAKE))
    private val shrine = VistaProfile("c", "Shrine", VistaSettings(scene = SceneKind.SHRINE))
    private val profiles = listOf(garden, lake, shrine)
    private val morning = ScheduleRule(setOf(MONDAY, FRIDAY), 420, garden.id)
    private val evening = ScheduleRule(setOf(MONDAY), 1140, lake.id)
    private val weekly = ProfileSchedule(enabled = true, rules = listOf(evening, morning))
    private val daily = ProfileSchedule(enabled = true, dailyRandom = true, dailyMinute = 390, seed = 57)

    @Test fun latestWeeklyChangeIncludesLastWeekAndTheExactMinute() {
        val book = ProfileBook(profiles, weekly)
        val friday = monday.minusDays(3).plusHours(7)
        val start = monday.plusHours(7)
        val end = monday.plusHours(19)
        assertEquals(ProfileOccurrence(friday, garden), book.occurrence(start.minusNanos(1)))
        assertEquals(ProfileOccurrence(start, garden), book.occurrence(start))
        assertEquals(ProfileOccurrence(start, garden), book.occurrence(end.minusNanos(1)))
        assertEquals(ProfileOccurrence(end, lake), book.occurrence(end.plusSeconds(52)))
        assertEquals(ProfileOccurrence(end, lake), book.occurrence(monday.plusDays(4)))
        val once = ProfileBook(profiles, weekly.copy(rules = listOf(evening)))
        assertEquals(ProfileOccurrence(end.minusWeeks(1), lake), once.occurrence(monday))
    }

    @Test fun dailyShuffleUsesTheLocalChangeTimeAndRetainsTheWeeklyPlan() {
        val book = ProfileBook(profiles, daily.copy(rules = weekly.rules))
        val leapDay = LocalDateTime.of(2028, 2, 29, 6, 30)
        val active = requireNotNull(book.occurrence(leapDay))
        assertEquals(leapDay, active.at)
        assertEquals(active, book.occurrence(leapDay.plusDays(1).minusNanos(1)))
        assertEquals(leapDay.minusDays(1), book.occurrence(leapDay.minusNanos(1))?.at)
        assertNotEquals(active.profile, book.occurrence(leapDay.plusDays(1))?.profile)
        val restored = book.copy(schedule = book.schedule.copy(dailyRandom = false))
        assertEquals(ProfileOccurrence(monday.plusHours(19), lake), restored.occurrence(monday.plusDays(1)))
    }

    @Test fun dailyShuffleIsStableAcrossRestartsAndFairAcrossRoundBoundaries() {
        val epoch = LocalDateTime.of(1970, 1, 1, 6, 30)
        for (size in 1..profiles.size) {
            val saved = profiles.take(size)
            val book = ProfileBook(saved, daily)
            val reloaded = ProfileBook(saved.reversed(), daily.copy())
            val choices = (-60L until 60L).map { day ->
                val at = epoch.plusDays(day)
                val active = requireNotNull(book.occurrence(at))
                assertEquals(active, reloaded.occurrence(at.plusHours(20)))
                active.profile
            }
            for (round in choices.chunked(size)) assertEquals(saved.toSet(), round.toSet())
            if (size > 1) assertTrue(choices.zipWithNext().all { (a, b) -> a != b })
        }
    }

    @Test fun weeklyShuffleCountsActualChangesIncludingSundayToMonday() {
        val morningPick = ScheduleRule(setOf(SUNDAY, MONDAY), 0, null)
        val latePick = ScheduleRule(setOf(SUNDAY), 1439, null)
        val book = ProfileBook(profiles, weekly.copy(rules = listOf(latePick, morningPick)))
        val changes = (0L..10L).flatMap { week ->
            val start = monday.plusWeeks(week)
            listOf(start, start.plusDays(6), start.plusWeeks(1).minusMinutes(1))
        }
        val picks = changes.map { at ->
            val pick = requireNotNull(book.occurrence(at))
            assertEquals(at, pick.at)
            assertEquals(pick, book.occurrence(at.plusSeconds(59)))
            pick.profile
        }
        assertTrue(picks.zipWithNext().all { (a, b) -> a != b })
    }

    @Test fun mixedRulesAvoidFixedNeighborsAcrossTheWeekBoundary() {
        val sunday = ScheduleRule(setOf(SUNDAY), 1000, garden.id)
        val pick = ScheduleRule(setOf(MONDAY), 0, null)
        val plan = weekly.copy(rules = listOf(evening, pick, sunday))
        for (seed in 0..12) {
            val book = ProfileBook(profiles, plan.copy(seed = seed))
            assertEquals(garden, book.occurrence(monday.minusSeconds(1))?.profile)
            assertEquals(ProfileOccurrence(monday, shrine), book.occurrence(monday))
            assertEquals(lake, book.occurrence(monday.plusHours(19))?.profile)
        }
    }

    @Test fun invalidPlansAreRejectedAndNeverApplied() {
        val invalid = listOf(
            weekly.copy(rules = emptyList()),
            daily.copy(dailyMinute = -1),
            daily.copy(dailyMinute = 1440),
            weekly.copy(rules = listOf(morning.copy(days = emptySet()))),
            weekly.copy(rules = listOf(morning.copy(minute = -1))),
            weekly.copy(rules = listOf(morning.copy(minute = 1440))),
            weekly.copy(rules = listOf(morning.copy(profileId = "missing"))),
            daily.copy(rules = listOf(morning.copy(profileId = "missing"))),
            weekly.copy(rules = listOf(morning.copy(profileId = null), morning.copy(days = setOf(FRIDAY)))),
        )
        for (schedule in invalid) {
            assertThrows(IllegalArgumentException::class.java) { schedule.validate(profiles) }
            assertNull(ProfileBook(profiles, schedule).occurrence(monday))
        }
        assertThrows(IllegalArgumentException::class.java) { daily.validate(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { daily.validate(listOf(lake, lake)) }
        assertNull(ProfileBook(emptyList(), daily).occurrence(monday))
        assertNull(ProfileBook(profiles, daily).occurrence(LocalDateTime.MIN))
        ProfileSchedule().validate(emptyList())
        weekly.copy(rules = listOf(morning, morning.copy(days = setOf(SATURDAY)))).validate(profiles)
        assertNull(ProfileBook(profiles, weekly.copy(enabled = false)).occurrence(monday))
    }

    @Test fun deletionKeepsViableAssignmentsAndDisablesAnEmptyPlan() {
        val book = ProfileBook(profiles, weekly)
        val removed = book.withoutProfile(garden.id)
        assertEquals(listOf(lake, shrine), removed.profiles)
        assertEquals(weekly.copy(rules = listOf(evening)), removed.schedule)
        val empty = removed.withoutProfile(lake.id)
        assertFalse(empty.schedule.enabled)
        assertNull(empty.occurrence(monday))
        empty.schedule.validate(empty.profiles)

        val pick = morning.copy(profileId = null)
        for (plan in listOf(daily, weekly.copy(rules = listOf(pick, evening)))) {
            val single = ProfileBook(profiles, plan).withoutProfile(lake.id).withoutProfile(shrine.id)
            assertEquals(garden, single.occurrence(monday)?.profile)
            val deleted = single.withoutProfile(garden.id)
            assertFalse(deleted.schedule.enabled)
            assertTrue(deleted.schedule.rules.isEmpty())
            deleted.schedule.validate(deleted.profiles)
        }
    }
}
