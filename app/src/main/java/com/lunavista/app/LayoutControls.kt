package com.lunavista.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.random.Random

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
    }
}

@Composable
internal fun LandscapePanel(s: VistaSettings, update: (VistaSettings) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    Group("Layout & motion") {
        if (editing) {
            var input by rememberSaveable(s.seed) { mutableStateOf(s.seed.toString()) }
            val seed = input.toIntOrNull()?.takeIf { it >= 0 }
            Text("Reuse this seed with the same scene and style to recreate the layout.",
                style = MaterialTheme.typography.bodyMedium)
            OutlinedTextField(
                input, { input = it.filter(Char::isDigit).take(10) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                label = { Text("Seed") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = seed == null,
                supportingText = { if (seed == null) Text("Enter a number from 0 to 2147483647.") }
            )
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { editing = false }) { Text("Cancel") }
                Button(enabled = seed != null, onClick = {
                    seed?.let { update(s.copy(seed = it)) }
                    editing = false
                }) { Text("Use layout") }
            }
        } else {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(role = Role.Button) { editing = true }.padding(vertical = 6.dp)) {
                    Text("Scene layout", style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Seed ${s.seed}", style = MaterialTheme.typography.bodySmall, color = VistaColors.primary)
                        Icon(Icons.Rounded.Edit, "Edit seed", Modifier.padding(start = 5.dp).size(14.dp), tint = VistaColors.primary)
                    }
                }
                FilledTonalButton(onClick = { update(s.copy(seed = Random.nextInt(Int.MAX_VALUE))) }) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Shuffle")
                }
            }
        }
        if (!editing && s.seed != VistaSettings.DEFAULT_SEED) {
            TextButton(onClick = { update(s.copy(seed = VistaSettings.DEFAULT_SEED)) }) {
                Text("Restore original layout")
            }
        }
        HorizontalDivider()
        if (s.scene == SceneKind.FOREST) {
            Setting(Icons.Rounded.Forest, "Distant trees", s.distantTrees) { update(s.copy(distantTrees = it)) }
            Setting(Icons.Rounded.Park, "Nearby trees", s.nearbyTrees) { update(s.copy(nearbyTrees = it)) }
            if (s.art.trees == TreeStyle.NONE) {
                Text(
                    "Choose a tree style in Customize layers to see these trees.",
                    style = MaterialTheme.typography.bodySmall, color = VistaColors.onSurfaceVariant
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
        }
        Setting(Icons.Rounded.ScreenRotation, "Tilt parallax", s.tilt) {
            update(s.copy(tilt = it))
        }
        Setting(Icons.Rounded.Swipe, "Swipe to pan", s.autoScroll, "For launchers without wallpaper scrolling.") {
            update(s.copy(autoScroll = it))
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        FrameRatePicker(s.animationMode) { update(s.copy(animationMode = it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FrameRatePicker(selected: AnimationMode, choose: (AnimationMode) -> Unit) {
    Text("Frame rate", style = MaterialTheme.typography.titleMedium)
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val stack = maxWidth < 240.dp * LocalDensity.current.fontScale
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup(),
            maxItemsInEachRow = if (stack) 1 else AnimationMode.entries.size,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (mode in AnimationMode.entries) {
                val active = mode == selected
                Box(
                    Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                        .background(if (active) VistaColors.primary else VistaColors.surfaceVariant)
                        .selectable(active, role = Role.RadioButton) { choose(mode) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(mode.label, style = MaterialTheme.typography.labelLarge,
                        color = if (active) VistaColors.onPrimary else VistaColors.onSurface)
                }
            }
        }
    }
    val detail = when (selected) {
        AnimationMode.ADAPTIVE -> "30 fps, up to 60 for snow, rain, petals and fireworks."
        AnimationMode.SMOOTH -> "Up to 60 fps. Uses more power."
        AnimationMode.ECO -> "Up to 20 fps."
    }
    Text(detail, style = MaterialTheme.typography.bodySmall, color = VistaColors.onSurfaceVariant)
    Text("Battery Saver targets 10 fps. Swipes follow the display’s refresh rate.",
        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = VistaColors.onSurfaceVariant)
}

@Composable
internal fun SkyPanel(s: VistaSettings, update: (VistaSettings) -> Unit) {
    var calendar by rememberSaveable { mutableStateOf(false) }
    Group("Special days") {
        Choices(skyChoices, s.occasion.ordinal, columns = 4) { update(s.copy(occasion = Occasion.entries[it])) }
        HorizontalDivider(Modifier.padding(top = 12.dp))
        val caption = when (s.occasion) {
            Occasion.AUTO -> "Auto follows the calendar. Pick an effect to keep it on."
            Occasion.NONE -> null
            else -> "Always on. Auto shows this effect on ${s.occasion.dates}."
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (caption == null) Spacer(Modifier.weight(1f))
            else Text(caption, Modifier.weight(1f).padding(vertical = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = VistaColors.onSurfaceVariant)
            TextButton(onClick = { calendar = !calendar }) {
                Text("Dates")
                Icon(if (calendar) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
            }
        }
        if (calendar) {
            for (effect in Occasion.entries.filter { it.dates.isNotEmpty() }) {
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Text(effect.label, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text(effect.dates, style = MaterialTheme.typography.bodyMedium, color = VistaColors.onSurfaceVariant)
                }
            }
        }
    }
}
