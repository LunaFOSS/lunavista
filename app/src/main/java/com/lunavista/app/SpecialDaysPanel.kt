package com.lunavista.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.time.LocalDate
import java.time.Month
import java.time.MonthDay
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val skyChoices = Occasion.entries.map { effect ->
    effect.label to when (effect) {
        Occasion.AUTO -> Icons.Rounded.CalendarMonth
        Occasion.NONE -> Icons.Rounded.Block
        Occasion.STAR -> Icons.Rounded.AutoAwesome
        Occasion.RAINBOW -> Icons.Rounded.Looks
        Occasion.FIREWORKS -> Icons.Rounded.Celebration
        Occasion.HEARTS -> Icons.Rounded.Favorite
        Occasion.BATS -> Icons.Rounded.Nightlight
        Occasion.AURORA -> Icons.Rounded.Waves
        Occasion.LANTERNS -> Icons.Rounded.Light
        Occasion.KITE -> Icons.Rounded.Diamond
        Occasion.LIGHTS -> Icons.Rounded.Lightbulb
        Occasion.BLOSSOM -> Icons.Rounded.LocalFlorist
        Occasion.HANUKKIAH -> HolidayIcons.hanukkiah
        Occasion.KINARA -> HolidayIcons.kinara
        Occasion.FANOUS -> HolidayIcons.fanous
        Occasion.STAR_LIGHTS -> Icons.Rounded.Stars
        Occasion.EARTH -> Icons.Rounded.Public
        Occasion.KOINOBORI -> HolidayIcons.koinobori
        Occasion.TWIN_STARS -> Icons.Rounded.AutoAwesome
        Occasion.DOVE -> HolidayIcons.dove
        Occasion.MARIGOLDS -> Icons.Rounded.FilterVintage
        Occasion.MOON_RABBIT -> Icons.Rounded.CrueltyFree
        Occasion.APPLE -> HolidayIcons.apple
        Occasion.MATZAH -> Icons.Rounded.Grain
    }
}

private val basicChoices = skyChoices.take(Occasion.HANUKKIAH.ordinal)

private val monthAndDay = DateTimeFormatter.ofPattern("MMMM d", Locale.US)
private val fullDate = DateTimeFormatter.ofPattern("MMMM d, uuuu", Locale.US)

@Composable
internal fun SkyPanel(s: VistaSettings, update: (VistaSettings) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val days = s.specialDays
    val extraSelected = s.occasion.ordinal >= basicChoices.size
    var expanded by rememberSaveable { mutableStateOf(extraSelected) }
    val count = days.celebrations.size + days.personal.size
    Group("Special days") {
        Choices(if (expanded) skyChoices else basicChoices, s.occasion.ordinal, columns = 4) {
            update(s.copy(occasion = Occasion.entries[it]))
        }
        TextButton(onClick = { expanded = !expanded }, modifier = Modifier.fillMaxWidth()) {
            Text(when {
                expanded -> "Fewer effects"
                extraSelected -> s.occasion.label
                else -> "More effects"
            })
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        HorizontalDivider(Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val caption = when (s.occasion) {
                Occasion.AUTO -> when (count) {
                    0 -> "No dates selected."
                    1 -> "1 date selected."
                    else -> "$count dates selected."
                }
                Occasion.NONE -> "Special days are off."
                else -> "Always on. Choose Auto to follow your dates."
            }
            Text(caption, Modifier.weight(1f).padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = VistaColors.onSurfaceVariant)
            TextButton(onClick = { open = true }) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Dates")
            }
        }
    }
    if (open) CalendarDialog(days, dismiss = { open = false }) {
        update(s.copy(specialDays = it))
    }
}

@Composable
private fun CalendarDialog(days: SpecialDays, dismiss: () -> Unit, update: (SpecialDays) -> Unit) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val today = rememberMinute().toLocalDate()
    val upcoming by produceState(initialValue = emptyList<Pair<SpecialDay, LocalDate>>(), today) {
        value = withContext(Dispatchers.Default) {
            SpecialDay.entries.map { it to it.nextDate(today) }.sortedBy { it.second }
        }
    }
    val overlapNotes = remember(upcoming, days) {
        val first = mutableMapOf<LocalDate, SpecialDay>()
        buildMap {
            for ((day, date) in upcoming) {
                if (day !in days.celebrations) continue
                val other = first.putIfAbsent(date, day)
                when {
                    MonthDay.from(date) in days.personal -> put(day, "Your date takes priority")
                    other != null -> put(day, "${other.label} takes priority")
                }
            }
        }
    }
    val personal = remember(days.personal) { days.personal.keys.sorted() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.padding(16.dp).widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 680.dp),
            shape = RoundedCornerShape(24.dp), color = VistaColors.surface) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Auto calendar", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = dismiss) { Text("Done") }
                }
                HorizontalDivider()
                LazyColumn(Modifier.weight(1f, fill = false)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Your dates", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { adding = true }) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                                Text("Add date")
                            }
                        }
                        Hint("Your dates repeat yearly and take priority.")
                    }
                    items(personal, key = { it.toString() }) { date ->
                        val name = date.format(monthAndDay)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(name, Modifier.weight(1f))
                            EffectPicker(name, days.personal.getValue(date)) {
                                update(days.copy(personal = days.personal + (date to it)))
                            }
                            IconButton(onClick = { update(days.copy(personal = days.personal - date)) }) {
                                Icon(Icons.Rounded.DeleteOutline, "Remove $name")
                            }
                        }
                    }
                    item {
                        HorizontalDivider(Modifier.padding(vertical = 12.dp))
                        Text("Celebrations", style = MaterialTheme.typography.titleMedium)
                        Hint("If dates overlap, the first checked celebration applies. Lunar dates may vary locally.")
                        Row {
                            TextButton(onClick = {
                                update(days.copy(celebrations = SpecialDay.entries.associateWith {
                                    days.celebrations[it] ?: it.effect
                                }))
                            }) { Text("All") }
                            TextButton(onClick = { update(days.copy(celebrations = emptyMap())) }) { Text("Clear") }
                            TextButton(onClick = { update(days.copy(celebrations = SpecialDay.defaults)) }) {
                                Text("Defaults")
                            }
                        }
                        if (days.celebrations.any { (day, effect) -> effect != day.effect }) {
                            TextButton(onClick = {
                                update(days.copy(celebrations = days.celebrations.keys.associateWith { it.effect }))
                            }) { Text("Reset effects for selected dates") }
                        }
                    }
                    items(upcoming, key = { it.first.name }) { (day, date) ->
                        val selected = days.celebrations[day]
                        val effect = selected ?: day.effect
                        fun set(value: Occasion?) {
                            val next = if (value == null) days.celebrations - day else days.celebrations + (day to value)
                            update(days.copy(celebrations = next))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).toggleable(selected != null, role = Role.Checkbox) {
                                    set(if (it) effect else null)
                                }.heightIn(min = 56.dp).padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = selected != null, onCheckedChange = null)
                                Column(Modifier.padding(start = 10.dp)) {
                                    Text(day.label, style = MaterialTheme.typography.bodyMedium)
                                    Hint(date.format(fullDate))
                                    overlapNotes[day]?.let { Hint(it) }
                                }
                            }
                            EffectPicker(day.label, effect, enabled = selected != null, suggested = day.effect) { set(it) }
                        }
                    }
                }
            }
        }
    }
    if (adding) AddDate(days, dismiss = { adding = false }) { date, effect ->
        update(days.copy(personal = days.personal + (date to effect)))
        adding = false
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = VistaColors.onSurfaceVariant)
}

@Composable
private fun EffectPicker(label: String, effect: Occasion, enabled: Boolean = true,
                         suggested: Occasion? = null, choose: (Occasion) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.semantics {
            contentDescription = "Effect for $label"
        }) {
            Text(effect.label)
            Icon(Icons.Rounded.ArrowDropDown, null, Modifier.size(18.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val options = remember(suggested) {
                Occasion.entries.filter { it.isEffect }.sortedByDescending { it == suggested }
            }
            for (item in options) {
                DropdownMenuItem(
                    text = { Text(if (item == suggested) "${item.label} (default)" else item.label) },
                    leadingIcon = { Icon(skyChoices[item.ordinal].second, null) },
                    trailingIcon = { if (effect == item) Icon(Icons.Rounded.Check, null) },
                    onClick = { choose(item); open = false }
                )
                if (item == suggested) HorizontalDivider()
            }
        }
    }
}

@Composable
private fun AddDate(days: SpecialDays, dismiss: () -> Unit, add: (MonthDay, Occasion) -> Unit) {
    val today = remember { MonthDay.now() }
    var month by rememberSaveable { mutableIntStateOf(today.monthValue) }
    var day by rememberSaveable { mutableIntStateOf(today.dayOfMonth) }
    var effect by rememberSaveable { mutableStateOf(Occasion.STAR) }
    val date = MonthDay.of(month, day)
    val duplicate = date in days.personal
    AlertDialog(onDismissRequest = dismiss, title = { Text("Add date") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row {
                DateField("Month", month, 12, Modifier.weight(1f), ::monthName) {
                    month = it
                    day = minOf(day, Month.of(it).maxLength())
                }
                DateField("Day", day, date.month.maxLength(), Modifier.widthIn(min = 72.dp), { it.toString() }) { day = it }
            }
            if (duplicate) Text("This date is already on your calendar.", color = VistaColors.error)
            if (month == 2 && day == 29) Hint("Only appears in leap years.")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Effect", Modifier.weight(1f))
                EffectPicker("new date", effect) { effect = it }
            }
        }
    }, confirmButton = {
        TextButton(enabled = !duplicate, onClick = { add(date, effect) }) { Text("Add") }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

private fun monthName(month: Int) = Month.of(month).getDisplayName(TextStyle.FULL, Locale.US)

@Composable
private fun DateField(label: String, value: Int, limit: Int, modifier: Modifier,
                      name: (Int) -> String, pick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        TextButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = label }) {
            Text(name(value))
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (i in 1..limit) DropdownMenuItem(text = { Text(name(i)) }, onClick = { pick(i); open = false })
        }
    }
}
