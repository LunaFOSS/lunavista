package com.lunavista.app

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal fun clockFormat(use24h: Boolean): DateTimeFormatter =
    DateTimeFormatter.ofPattern(if (use24h) "HH:mm" else "h:mm a")

internal fun DateTimeFormatter.time(minute: Int): String = format(LocalTime.ofSecondOfDay(minute * 60L))

/** Tick only while visible. A fixed time needs no periodic wakeups. */
@Composable
internal fun rememberMinute(enabled: Boolean = true): LocalDateTime {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(remember { LocalDateTime.now() }, lifecycle, enabled) {
        if (enabled) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = LocalDateTime.now()
                delay(millisToNextMinute())
            }
        }
    }
    return now
}

private val DaylightBrush = Brush.horizontalGradient(
    0f to Color(0xFF574995), .18f to Color(0xFF9083C4), .26f to Color(0xFFFFBB88),
    .36f to Color(0xFF96CDF2), .5f to Color(0xFF70B7DE), .66f to Color(0xFFA7DCF8),
    .75f to Color(0xFFFBA184), .84f to Color(0xFFA17ABC), 1f to Color(0xFF574995)
)

@Composable
internal fun SceneControls(editor: VistaEditor) {
    val s = editor.clock
    val update = editor::setClock
    val now = rememberMinute(s.autoTime)
    TimePanel(editor, s, now)
    StylePanel(editor)
    Group("Android colors") {
        AndroidColorControls(s, AndroidPalette.skyColor(s, now), update)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePanel(editor: VistaEditor, s: VistaSettings, now: LocalDateTime) {
    val seeking = editor.seeking
    val minute = if (seeking >= 0) seeking else s.lightMinute(now).toInt()
    val automatic = seeking < 0 && s.autoTime
    val context = LocalContext.current
    val use24h = remember(context) { DateFormat.is24HourFormat(context) }
    val format = remember(use24h) { clockFormat(use24h) }
    val time = format.time(minute)
    Group {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Time of day", style = MaterialTheme.typography.labelLarge, color = VistaColors.onSurfaceVariant)
                Text(time, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-.8).sp, fontWeight = FontWeight.Medium)
            }
            Row(
                Modifier.toggleable(automatic, role = Role.Switch) {
                    editor.setClock(s.copy(autoTime = it, minutes = minute))
                }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Device time", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(10.dp))
                Switch(checked = automatic, onCheckedChange = null)
            }
        }
        Slider(
            value = minute.toFloat(), valueRange = 0f..1439f,
            onValueChange = { editor.seek(it.roundToInt()) },
            onValueChangeFinished = editor::finishSeek,
            modifier = Modifier.semantics { contentDescription = "Time of day"; stateDescription = time },
            thumb = {
                Box(Modifier.size(24.dp).background(VistaColors.surface, CircleShape).border(4.dp, VistaColors.onSurface, CircleShape))
            },
            track = { Box(Modifier.fillMaxWidth().height(12.dp).background(DaylightBrush, CircleShape)) }
        )
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            val hours = remember(use24h) {
                if (use24h) listOf("00", "06", "12", "18", "24")
                else listOf("12 AM", "6 AM", "12 PM", "6 PM", "12 AM")
            }
            for (hour in hours) Text(hour, style = MaterialTheme.typography.labelSmall, color = VistaColors.onSurfaceVariant)
        }
    }
}
