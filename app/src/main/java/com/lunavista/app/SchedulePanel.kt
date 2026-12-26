package com.lunavista.app

import android.app.TimePickerDialog
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val week = DayOfWeek.values().toList()
private val weekdays = week.take(5)
private val weekend = week.takeLast(2)

private fun Set<DayOfWeek>.summary() = when {
    size == week.size -> "Every day"
    size == weekdays.size && containsAll(weekdays) -> "Weekdays"
    size == weekend.size && containsAll(weekend) -> "Weekends"
    else -> week.filter { it in this }.joinToString { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
}

@Composable
internal fun SchedulePanel(book: ProfileBook, back: () -> Unit, update: (ProfileSchedule) -> Unit) {
    val schedule = book.schedule
    val rules = schedule.rules
    val profiles = book.profiles
    val colors = MaterialTheme.colorScheme
    val use24h = DateFormat.is24HourFormat(LocalContext.current)
    val format = remember(use24h) { clockFormat(use24h) }
    var editing by rememberSaveable { mutableStateOf<Int?>(null) }
    var deleting by rememberSaveable { mutableStateOf<Int?>(null) }

    val section = when {
        profiles.isEmpty() -> null
        schedule.dailyRandom -> "Daily change"
        else -> "Weekly changes"
    }
    ProfilePage(title = "Schedule", back = back, section = section, controls = {
        ScheduleControls(book, update, addChange = { editing = rules.size })
    }) {
        if (profiles.isEmpty()) return@ProfilePage
        item {
            if (schedule.dailyRandom) {
                Group(cache = true) {
                    ChangeTime(schedule.dailyMinute, format, use24h) { update(schedule.copy(dailyMinute = it)) }
                    Text(
                        if (profiles.size == 1) "Save another profile for variety."
                        else "Each profile appears once per shuffle.",
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
                    )
                }
            } else {
                WeeklyChanges(book, format, edit = { editing = it }, delete = { deleting = it })
            }
        }
    }

    editing?.let { index ->
        if (index !in 0..rules.size) return@let
        ChangeEditor(profiles, rules, index, format, use24h, cancel = { editing = null }) { rule ->
            val next = rules.toMutableList()
            if (index == rules.size) next.add(rule) else next[index] = rule
            editing = null
            update(schedule.copy(rules = next, dailyRandom = false))
        }
    }
    deleting?.let { index ->
        val rule = rules.getOrNull(index) ?: return@let
        val stop = schedule.enabled && rules.size == 1
        val cancel = { deleting = null }
        AlertDialog(
            onDismissRequest = cancel,
            title = { Text("Delete change?") },
            text = {
                val info = "${rule.days.summary()} at ${format.time(rule.minute)}."
                Text(if (stop) "$info Deleting the last change will turn off the schedule." else info)
            },
            dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    update(schedule.copy(rules = rules.filterIndexed { i, _ -> i != index },
                        enabled = schedule.enabled && !stop))
                }) { Text("Delete", color = colors.error) }
            }
        )
    }
}

@Composable
private fun ScheduleControls(book: ProfileBook, update: (ProfileSchedule) -> Unit, addChange: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val schedule = book.schedule
    val rules = schedule.rules
    val profiles = book.profiles
    val ready = profiles.isNotEmpty() && (schedule.dailyRandom || rules.isNotEmpty())
    Group {
        val hint = when {
            profiles.isEmpty() -> "Save a profile to schedule changes."
            !ready -> "Add a weekly change or choose Daily shuffle."
            !schedule.enabled -> "Turning this on applies the scheduled profile now."
            else -> {
                val now = rememberMinute()
                val slot = remember(book, now) { book.occurrence(now) }
                slot?.let { "Scheduled now · ${it.profile.name}" } ?: "Following local time"
            }
        }
        val canToggle = ready || schedule.enabled
        Row(
            Modifier.fillMaxWidth().toggleable(schedule.enabled, enabled = canToggle, role = Role.Switch) {
                update(schedule.copy(enabled = it))
            }.heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = colors.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Use schedule", style = MaterialTheme.typography.titleMedium)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Switch(checked = schedule.enabled, onCheckedChange = null, enabled = canToggle)
        }
        if (profiles.isNotEmpty()) {
            ScheduleModes(schedule.dailyRandom) { daily ->
                // Opening an empty weekly plan must not interrupt a running shuffle.
                if (!daily && schedule.enabled && rules.isEmpty()) addChange()
                else if (schedule.dailyRandom != daily) update(schedule.copy(dailyRandom = daily))
            }
            Text("Times are local. Manual edits last until the next scheduled change.",
                style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun WeeklyChanges(book: ProfileBook, format: DateTimeFormatter, edit: (Int) -> Unit, delete: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val rules = book.schedule.rules
    val profiles = book.profiles
    Group(cache = true) {
        val chronological = remember(rules) { rules.indices.sortedBy { rules[it].minute } }
        for (index in chronological) {
            val rule = rules[index]
            val name = profiles.find { it.id == rule.profileId }?.name ?: "Random profile"
            val time = format.time(rule.minute)
            val days = rule.days.summary()
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clickable(role = Role.Button) { edit(index) }
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(time, style = MaterialTheme.typography.titleLarge, color = colors.primary)
                        Text(name, style = MaterialTheme.typography.titleSmall)
                        Text(days, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.Edit, "Edit change for $name, $days at $time",
                        Modifier.size(19.dp), tint = colors.primary)
                }
                IconButton(onClick = { delete(index) }) {
                    Icon(Icons.Rounded.DeleteOutline, "Delete change for $name, $days at $time",
                        tint = colors.onSurfaceVariant)
                }
            }
            HorizontalDivider()
        }
        if (rules.size < SCHEDULE_LIMIT) {
            FilledTonalButton(onClick = { edit(rules.size) },
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Icon(Icons.Rounded.Add, null, Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Add change")
            }
        } else {
            Text("You have $SCHEDULE_LIMIT changes. Delete one to add another.", Modifier.padding(top = 10.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleModes(daily: Boolean, choose: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = if (maxWidth < 234.dp * LocalDensity.current.fontScale) 1 else 2,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (shuffle in listOf(false, true)) {
                val selected = daily == shuffle
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .selectable(selected, role = Role.RadioButton) { choose(shuffle) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (shuffle) "Daily shuffle" else "Weekly", style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun ChangeTime(minute: Int, format: DateTimeFormatter, use24h: Boolean, choose: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = true }.heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = colors.primary)
        Text(format.time(minute), Modifier.weight(1f).padding(horizontal = 10.dp),
            style = MaterialTheme.typography.titleLarge)
        Icon(Icons.Rounded.Edit, "Change time", tint = colors.primary, modifier = Modifier.size(20.dp))
    }
    if (open) {
        val context = LocalContext.current
        val onTime by rememberUpdatedState(choose)
        DisposableEffect(context, use24h) {
            val dialog = TimePickerDialog(context, { _, hour, mins -> onTime(hour * 60 + mins) },
                minute / 60, minute % 60, use24h)
            dialog.setOnDismissListener { open = false }
            dialog.show()
            onDispose {
                dialog.setOnDismissListener(null)
                dialog.dismiss()
            }
        }
    }
}

@Composable
private fun ChangeEditor(
    profiles: List<VistaProfile>, rules: List<ScheduleRule>, index: Int,
    format: DateTimeFormatter, use24h: Boolean, cancel: () -> Unit, save: (ScheduleRule) -> Unit
) {
    val original = rules.getOrNull(index)
    var minute by rememberSaveable {
        // Start at 8 AM, preferring an hour that's open on all seven days.
        val hour = (0..23).map { (it + 8) % 24 * 60 }.firstOrNull { m -> rules.none { it.minute == m } }
        mutableIntStateOf(original?.minute ?: hour ?: 480)
    }
    var days by rememberSaveable { mutableStateOf(original?.days?.toList() ?: week) }
    var profileId by rememberSaveable { mutableStateOf(original?.profileId) }
    val conflicts = rules.filterIndexed { i, rule -> i != index && rule.minute == minute }
    val overlap = days.filterTo(mutableSetOf()) { day -> conflicts.any { day in it.days } }
    val error = when {
        days.isEmpty() -> "Choose at least one day."
        overlap.isNotEmpty() -> "${overlap.summary()} already scheduled at ${format.time(minute)}. Pick another time or day."
        profileId != null && profiles.none { it.id == profileId } -> "Choose a saved profile."
        else -> null
    }
    AlertDialog(
        onDismissRequest = cancel,
        title = { Text(if (original == null) "Add change" else "Edit change") },
        text = {
            Column {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    ChangeTime(minute, format, use24h) { minute = it }
                    HorizontalDivider()
                    Text("Repeat on", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.labelLarge)
                    RepeatDays(days) { days = it }
                    HorizontalDivider()
                    Text("Profile", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.labelLarge)
                    Column(Modifier.fillMaxWidth().selectableGroup()) {
                        ProfileChoice("Random profile", null, profileId == null) { profileId = null }
                        for (profile in profiles) {
                            ProfileChoice(profile.name, profile.settings.description, profile.id == profileId) {
                                profileId = profile.id
                            }
                        }
                    }
                }
                if (error != null) Text(error, Modifier.padding(top = 8.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(enabled = error == null, onClick = {
                save(ScheduleRule(days.toSet(), minute, profileId))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatDays(days: List<DayOfWeek>, change: (List<DayOfWeek>) -> Unit) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val slot = 54.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val count = when {
            maxWidth >= slot * 7 -> 7
            maxWidth >= slot * 4 -> 4
            maxWidth >= slot * 3 -> 3
            else -> 2
        }
        FlowRow(
            Modifier.fillMaxWidth(), maxItemsInEachRow = count,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            for (day in week) {
                val selected = day in days
                val locale = androidx.compose.ui.platform.LocalLocale.current.platformLocale
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (selected) colors.primary else colors.surfaceVariant)
                        .toggleable(selected, role = Role.Checkbox) { on ->
                            change(if (on) days + day else days - day)
                        }
                        .semantics { contentDescription = day.getDisplayName(TextStyle.FULL, locale) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(day.getDisplayName(TextStyle.SHORT, locale), style = MaterialTheme.typography.labelLarge,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                }
            }
        }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { change(week) }) { Text("All") }
        TextButton(onClick = { change(weekdays) }) { Text("Weekdays") }
        TextButton(onClick = { change(weekend) }) { Text("Weekends") }
    }
}

@Composable
private fun ProfileChoice(name: String, scene: String?, selected: Boolean, choose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = choose)
            .heightIn(min = 52.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (scene != null) Text(scene, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (scene == null) Icon(Icons.Rounded.Shuffle, null, tint = MaterialTheme.colorScheme.primary)
    }
}
