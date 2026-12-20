package com.lunavista.app

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.util.TreeMap
import kotlin.random.Random

internal data class ProfileSchedule(
    val enabled: Boolean = false,
    val dailyRandom: Boolean = false,
    val dailyMinute: Int = 0,
    val rules: List<ScheduleRule> = emptyList(),
    val seed: Int = 0,
)

internal data class ScheduleRule(
    val days: Set<DayOfWeek>,
    val minute: Int,
    val profileId: String?, // null picks from all saved profiles
)

internal data class ProfileOccurrence(val at: LocalDateTime, val profile: VistaProfile)

private const val DAY = 24 * 60

internal fun ProfileSchedule.validate(profiles: List<VistaProfile>) {
    checkedSlots(profiles)
}

// Validate weekly rules during daily shuffle too, so switching back cannot revive invalid slots.
private fun ProfileSchedule.checkedSlots(profiles: List<VistaProfile>): TreeMap<Int, String?> {
    val ids = profiles.mapTo(mutableSetOf()) { it.id }
    require(ids.size == profiles.size && ids.none { it.isBlank() }) { "Invalid profile IDs" }
    require(dailyMinute in 0 until DAY) { "Invalid daily time" }
    require(profiles.isNotEmpty() || (!enabled && rules.isEmpty())) { "Save a profile first" }
    require(!enabled || dailyRandom || rules.isNotEmpty()) { "Add at least one scheduled change" }
    val slots = TreeMap<Int, String?>()
    for (rule in rules) {
        require(rule.days.isNotEmpty()) { "Choose at least one day" }
        require(rule.minute in 0 until DAY) { "Invalid scheduled time" }
        require(rule.profileId == null || rule.profileId in ids) { "Missing scheduled profile" }
        for (day in rule.days) {
            val key = (day.value - 1) * DAY + rule.minute
            require(key !in slots) { "Two changes share a day and time" }
            slots[key] = rule.profileId
        }
    }
    if (dailyRandom) {
        slots.clear()
        slots[dailyMinute] = null
    }
    return slots
}

/** Most recent change in local wall time, including changes missed while asleep. */
internal fun ProfileBook.occurrence(now: LocalDateTime): ProfileOccurrence? {
    if (!schedule.enabled || profiles.isEmpty()) return null
    val slots = try {
        schedule.checkedSlots(profiles)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val period = if (schedule.dailyRandom) DAY else DAY * 7
    val minute = ((now.dayOfWeek.value - 1) * DAY + now.hour * 60 + now.minute) % period
    val slot = slots.floorEntry(minute) ?: slots.lastEntry() ?: return null
    val age = Math.floorMod(minute - slot.key, period)
    val at = try {
        now.withSecond(0).withNano(0).minusMinutes(age.toLong())
    } catch (_: DateTimeException) {
        return null // The previous slot falls before LocalDateTime.MIN.
    }
    val profile = if (slot.value != null) {
        profiles.first { it.id == slot.value }
    } else {
        // Shift the Thursday epoch by three days to start each week on Monday.
        val day = at.toLocalDate().toEpochDay()
        val cycle = if (schedule.dailyRandom) day else Math.floorDiv(day + 3L, 7L)
        randomProfile(slots, slot.key, cycle)
    }
    return ProfileOccurrence(at, profile)
}

private fun ProfileBook.randomProfile(slots: TreeMap<Int, String?>, key: Int, cycle: Long): VistaProfile {
    if (profiles.size == 1) return profiles.first()
    val pool = profiles.sortedBy { it.id }
    val index = slots.keys.indexOf(key)
    val ordinal = cycle * slots.size + index
    fun shuffle(number: Long) = pool.shuffled(Random(schedule.seed.toLong() xor (number * 1_000_003L)))

    // A shuffled round visits every profile once. Swap the first two choices
    // on a boundary repeat, keeping the previous round's last choice intact.
    if (slots.values.all { it == null }) {
        val count = pool.size.toLong()
        val position = Math.floorMod(ordinal, count).toInt()
        if (pool.size == 2) return shuffle(0)[position]
        val round = Math.floorDiv(ordinal, count)
        val order = shuffle(round)
        if (position < 2 && order.first().id == shuffle(round - 1).last().id) {
            return order[1 - position]
        }
        return order[position]
    }

    // Anchor each run of random changes to the preceding fixed assignment,
    // even if it was last week. Avoid the next fixed choice when possible.
    val ids = slots.values.toList()
    var steps = 1
    while (ids[Math.floorMod(index - steps, ids.size)] == null) steps++
    val previous = ids[Math.floorMod(index - steps, ids.size)]
    val order = shuffle(ordinal - steps)
    val position = (order.indexOfFirst { it.id == previous } + steps) % order.size
    val next = ids[(index + 1) % ids.size]
    return if (order.size > 2 && order[position].id == next) order[(position + 1) % order.size]
        else order[position]
}

internal fun ProfileBook.withoutProfile(id: String): ProfileBook {
    val remaining = profiles.filterNot { it.id == id }
    val rules = if (remaining.isEmpty()) emptyList() else schedule.rules.filterNot { it.profileId == id }
    val enabled = schedule.enabled && remaining.isNotEmpty() && (schedule.dailyRandom || rules.isNotEmpty())
    return copy(profiles = remaining, schedule = schedule.copy(enabled = enabled, rules = rules))
}
