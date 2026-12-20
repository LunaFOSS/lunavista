package com.lunavista.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private val SceneKind.thumbnail get() = when (this) {
    SceneKind.BEACH -> R.drawable.scene_beach
    SceneKind.LAKE -> R.drawable.scene_lake
    SceneKind.DESERT -> R.drawable.scene_desert
    SceneKind.FOREST -> R.drawable.scene_forest
    SceneKind.CITY -> R.drawable.scene_city
    SceneKind.GARDEN -> R.drawable.scene_garden
    SceneKind.MEADOW -> R.drawable.scene_meadow
    SceneKind.ARCTIC -> R.drawable.scene_arctic
    SceneKind.SAKURA -> R.drawable.scene_sakura
    SceneKind.SHRINE -> R.drawable.scene_shrine
    SceneKind.BAMBOO -> R.drawable.scene_bamboo
    SceneKind.COAST -> R.drawable.scene_coast
}

@Composable
internal fun ScenePicker(active: SceneKind, choose: (SceneKind) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val scenes = SceneKind.entries
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = if (maxWidth >= 260.dp * LocalDensity.current.fontScale) 4 else 2
        Column(Modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (start in scenes.indices step count) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (index in start until start + count) {
                        val scene = scenes.getOrNull(index)
                        if (scene == null) {
                            Spacer(Modifier.weight(1f))
                            continue
                        }
                        val selected = scene == active
                        val border = if (selected) colors.primary else Color.Transparent
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                .selectable(selected, role = Role.RadioButton) { choose(scene) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Image(
                                painterResource(scene.thumbnail), null,
                                Modifier.fillMaxWidth().aspectRatio(1.86f).border(2.dp, border, RoundedCornerShape(14.dp))
                                    .padding(4.dp).clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                scene.label, style = MaterialTheme.typography.labelMedium,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

private val looks = Look.entries.map {
    it.label to when (it) {
        Look.SIGNATURE -> Icons.Rounded.AutoAwesome
        Look.SOFT -> Icons.Rounded.BlurOn
        Look.GRAPHIC -> Icons.Rounded.Category
    }
}

@Composable
internal fun StylePanel(editor: VistaEditor) {
    val s = editor.style
    val update = editor::setStyle
    var expanded by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val look = s.look
    Group("${s.scene.label} style", badge = if (look == null) "Custom" else null) {
        Choices(looks, look?.ordinal ?: -1) { update(s.withLook(Look.entries[it])) }
        HorizontalDivider(Modifier.padding(top = 12.dp))
        if (s.scene == SceneKind.BAMBOO) {
            Setting(Icons.Rounded.AcUnit, "Winter landscape", s.winterBamboo,
                "Adjust falling snow separately in Weather.") {
                update(s.copy(winterBamboo = it))
            }
            HorizontalDivider()
        }
        key(s.scene) { DimmingControls(editor) }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }
                .semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Layers, null, tint = colors.primary)
            Text("Customize layers", Modifier.weight(1f).padding(horizontal = 12.dp),
                style = MaterialTheme.typography.titleSmall)
            Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            val art = s.art
            Layer("Trees", Icons.Rounded.Park, art.trees, TreeStyle.entries, TreeStyle::label) {
                update(s.withArt(art.copy(trees = it)))
            }
            Layer("Peaks", Icons.Rounded.Terrain, art.peaks, PeakStyle.entries, PeakStyle::label) {
                update(s.withArt(art.copy(peaks = it)))
            }
            Layer("Sky colors", Icons.Rounded.Palette, art.palette, SkyPalette.entries, SkyPalette::label) {
                update(s.withArt(art.copy(palette = it)))
            }
            Layer("Sun & moon", Icons.Rounded.WbTwilight, art.sky, SkyStyle.entries, SkyStyle::label) {
                update(s.withArt(art.copy(sky = it)))
            }
            Layer("Night stars", Icons.Rounded.NightsStay, art.stars, StarStyle.entries, StarStyle::label) {
                update(s.withArt(art.copy(stars = it)))
            }
            Layer("Cloud style", Icons.Rounded.Cloud, art.clouds, CloudStyle.entries, CloudStyle::label) {
                update(s.withArt(art.copy(clouds = it)))
            }
            if (s.scene.hasWater) {
                Layer("Water", Icons.Rounded.Water, art.water, WaterStyle.entries, WaterStyle::label) {
                    update(s.withArt(art.copy(water = it)))
                }
            }
            MultiLayer("Foreground", Icons.Rounded.Spa, art.details,
                remember(s.scene) { DetailStyle.entries.filter { it.available(s.scene) } },
                DetailStyle::label, "Clear details") {
                update(s.withArt(art.copy(details = it)))
            }
            s.scene.landmarkLabel?.let { landmark ->
                HorizontalDivider()
                Setting(Icons.Rounded.Cottage, landmark, art.landmarks) {
                    update(s.withArt(art.copy(landmarks = it)))
                }
            }
            MultiLayer("In motion", Icons.Rounded.Air, art.accents,
                remember(s.scene) { AccentStyle.entries.filter { it.available(s.scene) } },
                AccentStyle::label, "Clear all",
                hint = if (s.scene.hasWater) "Tōrō nagashi floats on water. Look for fireflies and shooting stars after dusk."
                    else "Lanterns glow at dusk. Fireflies and shooting stars appear after dusk.") {
                update(s.withArt(art.copy(accents = it)))
            }
        }
    }
}

@Composable
private fun DimmingControls(editor: VistaEditor) {
    val dim = editor.dimming
    Setting(Icons.Rounded.Brightness4, "Dim wallpaper", dim.enabled) {
        editor.setDimming(dim.copy(enabled = it))
    }
    if (!dim.enabled) return

    val label = "Dimming strength"
    val percent = "${dim.percent}%"
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(percent, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
    Slider(
        value = dim.percent.toFloat(), valueRange = 1f..Dimming.MAX_PERCENT.toFloat(),
        onValueChange = {
            val strength = it.roundToInt()
            val current = editor.dimming
            if (strength != current.percent) editor.setDimming(current.copy(percent = strength))
        },
        modifier = Modifier.semantics { contentDescription = label; stateDescription = percent }
    )
    Setting(Icons.Rounded.NightsStay, "Ease off at night", dim.easeAtNight) {
        editor.setDimming(dim.copy(easeAtNight = it))
    }
}

@Composable
private fun LayerSection(title: String, icon: ImageVector, summary: String, content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    var open by rememberSaveable { mutableStateOf(false) }
    HorizontalDivider()
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = colors.primary)
        Column(Modifier.padding(horizontal = 10.dp, vertical = 6.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!open) Text(summary, style = MaterialTheme.typography.bodySmall, color = colors.primary)
        }
        Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = colors.onSurfaceVariant)
    }
    if (open) content()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> MultiLayer(
    title: String, icon: ImageVector, selected: Set<T>, options: List<T>,
    label: (T) -> String, clearLabel: String, hint: String? = null, change: (Set<T>) -> Unit
) {
    val summary = if (selected.isEmpty()) "Off" else options.filter { it in selected }.joinToString(" + ", transform = label)
    LayerSection(title, icon, summary) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (effect in options) {
                val active = effect in selected
                FilterChip(
                    selected = active, onClick = { change(if (active) selected - effect else selected + effect) },
                    label = { Text(label(effect)) },
                    leadingIcon = if (active) {
                        { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                    } else null,
                    shape = CircleShape
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            if (hint != null) Text(hint, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { change(emptySet()) }, enabled = selected.isNotEmpty()) {
                Text(clearLabel)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Layer(
    title: String, icon: ImageVector, active: T, styles: List<T>, label: (T) -> String, choose: (T) -> Unit
) {
    LayerSection(title, icon, label(active)) {
        val colors = MaterialTheme.colorScheme
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup().padding(bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (option in styles) {
                val selected = option == active
                val name = label(option)
                Box(
                    Modifier.heightIn(min = 48.dp).clip(CircleShape)
                        .selectable(selected, role = Role.RadioButton) { choose(option) }
                        .semantics { contentDescription = "$title: $name" },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        name, Modifier.background(if (selected) colors.primary else colors.surfaceVariant, CircleShape)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        color = if (selected) colors.onPrimary else colors.onSurface,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}
