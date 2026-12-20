package com.lunavista.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun AndroidColorControls(s: VistaSettings, sky: Int, update: (VistaSettings) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth().toggleable(s.shareDynamicColors, role = Role.Switch) {
            update(s.copy(shareDynamicColors = it))
        }.heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Swatch(sky)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Dynamic colors", style = MaterialTheme.typography.titleMedium)
            Text("Current sky  ${hex(sky)}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked = s.shareDynamicColors, onCheckedChange = null)
    }
    HorizontalDivider(Modifier.padding(vertical = 10.dp))
    if (s.shareDynamicColors) {
        val percent = "${s.colorThreshold}%"
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Minimum color change", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(percent, style = MaterialTheme.typography.labelLarge, color = colors.primary)
        }
        Slider(
            value = s.colorThreshold.toFloat(), valueRange = 0f..50f, steps = 49,
            colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
            onValueChange = { update(s.copy(colorThreshold = it.roundToInt())) },
            modifier = Modifier.semantics {
                contentDescription = "Minimum color change"
                stateDescription = percent
            }
        )
        Text(
            if (s.colorThreshold == 0) "Share every sky color change."
            else "Update when red, green or blue shifts by at least $percent of its range from the last shared color.",
            style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant
        )
        Row(Modifier.padding(top = 10.dp, bottom = 2.dp)) {
            Icon(Icons.Rounded.Info, null, Modifier.size(16.dp), tint = colors.primary)
            Spacer(Modifier.width(8.dp))
            Text(
                "Frequent changes can reload some launchers. Turn off Dynamic colors to use a fixed color.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    } else {
        FixedColor(s.staticColor, sky) { update(s.copy(staticColor = it)) }
    }
}

private fun hex(color: Int) = String.format(Locale.ROOT, "#%06X", color and 0xFFFFFF)
private val rgbDigits = Regex("[0-9a-fA-F]{6}")

private val presets = listOf(
    "Original violet" to VistaSettings.DEFAULT_COLOR,
    "Twilight blue" to 0xFF485CA8.toInt(),
    "Pine green" to 0xFF377563.toInt(),
    "Sunset amber" to 0xFFBC763C.toInt(),
    "Wild rose" to 0xFFAF536A.toInt()
)

@Composable
private fun Swatch(color: Int) {
    Box(Modifier.size(32.dp).background(Color(color), CircleShape).border(1.dp, Color.White.copy(alpha = .35f), CircleShape))
}

@Composable
private fun FixedColor(color: Int, sky: Int, choose: (Int) -> Unit) {
    var editing by rememberSaveable { mutableStateOf(false) }
    if (!editing) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { editing = true }.heightIn(min = 52.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Swatch(color)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Fixed color", style = MaterialTheme.typography.bodyLarge)
                Text(hex(color), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            Icon(Icons.Rounded.Edit, "Edit fixed color", tint = MaterialTheme.colorScheme.primary)
        }
        return
    }

    var input by rememberSaveable(color) { mutableStateOf(hex(color)) }
    val digits = input.trim().removePrefix("#")
    val selected = if (digits.matches(rgbDigits)) rgb(digits.toInt(16)) else null
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        for ((name, value) in presets) {
            val active = selected == value
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .selectable(active, role = Role.RadioButton, onClick = { input = hex(value) })
                    .semantics { contentDescription = name }
                    .padding(3.dp)
                    .then(if (active) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center
            ) { Swatch(value) }
        }
    }
    OutlinedTextField(
        value = input, onValueChange = { input = it }, label = { Text("Hex color") },
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
        singleLine = true, isError = selected == null,
        trailingIcon = { if (selected != null) Swatch(selected) }
    )
    if (selected == null) {
        Text(
            "Enter six hex digits, for example #604580.",
            Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
        )
    }
    TextButton(onClick = { input = hex(sky) }) { Text("Use current sky") }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { editing = false }) { Text("Cancel") }
        Button(
            enabled = selected != null,
            onClick = {
                selected?.let(choose)
                editing = false
            }
        ) { Text("Use color") }
    }
}
