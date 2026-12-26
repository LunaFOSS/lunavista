package com.lunavista.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

private val Ink = Color(0xFFF6F2EE)
internal val VistaColors = darkColorScheme(
    primary = Color(0xFFCEB7FF), onPrimary = Color(0xFF301D50),
    primaryContainer = Color(0xFF493564), onPrimaryContainer = Color(0xFFEBDCFF),
    background = Color(0xFF121116), onBackground = Ink,
    surface = Color(0xFF23222B), onSurface = Ink,
    surfaceVariant = Color(0xFF484450), onSurfaceVariant = Color(0xFFC4BECD),
    outlineVariant = Color(0xFF3A3742)
)

@Composable
internal fun Group(
    title: String? = null,
    badge: String? = null,
    cache: Boolean = title != null,
    content: @Composable ColumnScope.() -> Unit
) {
    if (title != null) {
        Row(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 22.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = VistaColors.onSurface)
            if (badge != null) {
                Text(
                    badge, Modifier.background(VistaColors.primaryContainer, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = VistaColors.onPrimaryContainer
                )
            }
        }
    }
    // Cache static cards for scrolling. Skip the frequently repainted clock
    // and tall expanded cards that would need oversized offscreen buffers.
    Column(
        Modifier.fillMaxWidth().graphicsLayer {
            compositingStrategy = if (cache && size.height <= 4096f)
                CompositingStrategy.Offscreen else CompositingStrategy.Auto
        }
            .background(VistaColors.surface, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        content = content
    )
}

@Composable
internal fun Choices(
    options: List<Pair<String, ImageVector>>, selected: Int, columns: Int = options.size, choose: (Int) -> Unit
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val minWidth = (if (columns == 4) 62.dp else 50.dp) * LocalDensity.current.fontScale
        val count = when {
            maxWidth >= minWidth * columns -> columns
            columns == 5 && maxWidth >= minWidth * 3 -> 3
            else -> 2
        }
        val itemWidth = maxWidth / count
        Column(
            Modifier.selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (start in options.indices step count) {
                Row {
                    for (index in start until minOf(start + count, options.size)) {
                        val (label, icon) = options[index]
                        Choice(label, icon, index == selected, Modifier.width(itemWidth)) { choose(index) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Choice(label: String, icon: ImageVector, active: Boolean, modifier: Modifier, choose: () -> Unit) {
    val backdrop by animateColorAsState(
        if (active) VistaColors.primaryContainer else Color.Transparent, label = "Option background"
    )
    val tint = if (active) VistaColors.onPrimaryContainer else VistaColors.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(backdrop)
            .selectable(active, role = Role.RadioButton, onClick = choose).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = tint)
        Text(label, style = MaterialTheme.typography.labelMedium, color = tint)
    }
}

@Composable
internal fun Setting(icon: ImageVector, title: String, checked: Boolean, detail: String? = null, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change)
            .heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = VistaColors.primary)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall, color = VistaColors.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}
