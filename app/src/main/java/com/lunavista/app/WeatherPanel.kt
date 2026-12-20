package com.lunavista.app

import android.content.SharedPreferences
import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import java.util.Date
import kotlin.math.roundToInt

private enum class Weather(val label: String, val icon: ImageVector, val clouds: Float) {
    CLEAR("Clear", Icons.Rounded.WbSunny, 0f),
    CLOUDS("Clouds", Icons.Rounded.Cloud, .82f),
    RAIN("Rain", Icons.Rounded.WaterDrop, .88f),
    SNOW("Snow", Icons.Rounded.AcUnit, .68f),
    FOG("Fog", Icons.Rounded.Waves, .48f);

    fun applyTo(s: VistaSettings) = s.copy(
        clouds = clouds,
        rain = if (this == RAIN) .65f else 0f,
        snow = if (this == SNOW) .58f else 0f,
        fog = if (this == FOG) .75f else 0f
    )
}

private val weatherChoices = Weather.entries.map { it.label to it.icon }

@Composable
private fun Intensity(label: String, icon: ImageVector, value: Float, change: (Float) -> Unit) {
    val percent = "${(100 * value).roundToInt()}%"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(19.dp), tint = VistaColors.primary)
        Text(label, Modifier.padding(start = 8.dp).weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(percent, style = MaterialTheme.typography.labelLarge, color = VistaColors.onSurfaceVariant)
    }
    Slider(
        value = value, onValueChange = change,
        modifier = Modifier.semantics { contentDescription = label; stateDescription = percent }
    )
}

@Composable
private fun rememberWeather(prefs: SharedPreferences): WeatherSnapshot {
    val context = LocalContext.current
    // An update can change several keys. Decode the forecast once when Compose
    // consumes the changes, outside the per-key notification callbacks.
    var revision by remember(prefs) { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> revision++ }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        WeatherFeed.refresh(context)
        revision++ // Include any change between first composition and registration.
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return remember(prefs, revision) { WeatherFeed.client.snapshot(prefs) }
}

@Composable
internal fun WeatherPanel(editor: VistaEditor) {
    val s = editor.weather
    val update = editor::setWeather
    var fineTune by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val prefs = remember(context) { WeatherFeed.prefs(context) }
    val state = rememberWeather(prefs)
    val live = state.site != null
    Group("Weather") {
        if (!live) {
            val weather = when {
                s.rain > 0 || s.snow > 0 || s.fog > 0 -> when (maxOf(s.rain, s.snow, s.fog)) {
                    s.snow -> Weather.SNOW
                    s.fog -> Weather.FOG
                    else -> Weather.RAIN
                }
                s.clouds > .45f -> Weather.CLOUDS
                else -> Weather.CLEAR
            }
            Choices(weatherChoices, weather.ordinal) { update(Weather.entries[it].applyTo(s)) }
            Spacer(Modifier.height(16.dp))
            Intensity("Wind", Icons.Rounded.Air, s.wind) { update(s.copy(wind = it)) }
        } else {
            LiveWeatherPanel(state, prefs)
        }
        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { fineTune = !fineTune }
                .semantics { stateDescription = if (fineTune) "Expanded" else "Collapsed" }
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Tune, null, Modifier.size(20.dp), tint = VistaColors.primary)
            Text(
                if (live) "Manual fallback" else "Fine-tune weather",
                Modifier.padding(horizontal = 8.dp).weight(1f), style = MaterialTheme.typography.labelLarge
            )
            Icon(if (fineTune) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null, tint = VistaColors.onSurfaceVariant)
        }
        if (fineTune) {
            if (live) {
                Intensity("Wind", Icons.Rounded.Air, s.wind) { update(s.copy(wind = it)) }
            }
            Intensity("Cloud cover", Icons.Rounded.Cloud, s.clouds) { update(s.copy(clouds = it)) }
            Intensity("Rain", Icons.Rounded.WaterDrop, s.rain) { update(s.copy(rain = it)) }
            Intensity("Snow", Icons.Rounded.AcUnit, s.snow) { update(s.copy(snow = it)) }
            Intensity("Fog", Icons.Rounded.Waves, s.fog) { update(s.copy(fog = it)) }
        }
        if (!live) {
            HorizontalDivider()
            LiveWeatherPanel(state, prefs)
        }
    }
}

@Composable
private fun LiveWeatherPanel(state: WeatherSnapshot, prefs: SharedPreferences) {
    val context = LocalContext.current
    val client = WeatherFeed.client
    var setup by rememberSaveable { mutableStateOf(false) }
    val site = state.site
    Column(Modifier.semantics { isTraversalGroup = true }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Live weather", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (!setup) TextButton(onClick = { setup = true }) { Text(if (site == null) "Set up" else "Edit location") }
        }
        if (setup) {
            WeatherSetup(site, state.following, onDismiss = { setup = false }) { point, follow ->
                client.configure(prefs, point, follow)
                setup = false
            }
        } else if (site != null) {
            val reading = state.reading
            val time = DateFormat.getTimeFormat(context).format(Date(state.updated))
            val status = when {
                state.refreshing -> "Updating…"
                reading == null -> "Weather unavailable. Using manual settings."
                state.failed -> "Refresh failed. Using weather from $time."
                else -> "Updated $time"
            }
            val mode = if (state.following) "Background updates" else "Fixed location"
            Text("$mode · ${site.precision.label}", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary)
            Text("${site.latitude}, ${site.longitude} · $status", style = MaterialTheme.typography.bodyMedium)
            if (state.following && state.locationProblem != null) {
                val reason = when (state.locationProblem) {
                    WeatherLocation.Problem.PERMISSION -> "Background access is off."
                    WeatherLocation.Problem.DISABLED -> "Device location is off."
                    else -> "Location unavailable."
                }
                Text("$reason Using the last saved area.", style = MaterialTheme.typography.bodyMedium)
            }
            if (reading != null) Text(reading.describe(), style = MaterialTheme.typography.bodyMedium)
            if (state.following) {
                TextButton(onClick = { client.stopFollowing(prefs) }) {
                    Text("Stop background location updates")
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { WeatherFeed.refresh(context, force = true) }, enabled = !state.refreshing) {
                    Text("Refresh")
                }
                TextButton(onClick = { client.configure(prefs, null) }) { Text("Turn off and clear") }
            }
            WeatherCredits()
        }
    }
}

@Composable
private fun WeatherCredits() {
    val handler = LocalUriHandler.current
    Row {
        TextButton(onClick = { runCatching { handler.openUri("https://open-meteo.com/") } }) {
            Text("Weather by Open-Meteo", style = MaterialTheme.typography.labelMedium)
        }
        TextButton(onClick = { runCatching { handler.openUri("https://creativecommons.org/licenses/by/4.0/") } }) {
            Text("CC BY 4.0", style = MaterialTheme.typography.labelMedium)
        }
    }
}
