package com.lunavista.app

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

@Composable
internal fun WeatherSetup(
    site: WeatherSite?,
    following: Boolean,
    onDismiss: () -> Unit,
    onSave: (WeatherSite, Boolean) -> Unit
) {
    val context = LocalContext.current
    var precision by rememberSaveable { mutableStateOf(site?.precision ?: WeatherPrecision.TOWN) }
    var follow by rememberSaveable { mutableStateOf(following) }
    // Keep unconfirmed coordinates in memory only, including across permission prompts.
    var latitude by remember { mutableStateOf(site?.latitude.orEmpty()) }
    var longitude by remember { mutableStateOf(site?.longitude.orEmpty()) }
    var fromDevice by remember { mutableStateOf(following) }
    var sourcePrecision by remember { mutableStateOf(site?.precision) }
    val needsFix = sourcePrecision?.let { precision > it } == true
    val point = WeatherSite.parse(latitude, longitude, precision)
    var locating by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<WeatherLocation.Problem?>(null) }
    var recentAgeMillis by remember { mutableStateOf<Long?>(null) }
    var hasLocation by remember { mutableStateOf(context.canLocateWeather()) }
    var allowed by remember { mutableStateOf(context.canLocateWeather(background = true)) }
    var precise by remember { mutableStateOf(context.hasPreciseLocation()) }
    fun checkAccess() {
        hasLocation = context.canLocateWeather()
        allowed = context.canLocateWeather(background = true)
        precise = context.hasPreciseLocation()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { checkAccess() }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        checkAccess()
        if (context.canLocateWeather()) locating = true
        else problem = WeatherLocation.Problem.PERMISSION
    }
    fun find() {
        problem = null
        checkAccess()
        // Android 9–11 require precise permission for GPS.
        val fine = precision.fine || Build.VERSION.SDK_INT < 31
        when {
            precise || (!fine && hasLocation) -> locating = true
            fine -> permission.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
            else -> permission.launch(arrayOf(ACCESS_COARSE_LOCATION))
        }
    }
    fun stopLookup() {
        locating = false
        problem = null
    }
    fun manual() {
        stopLookup()
        fromDevice = false
        sourcePrecision = null
        recentAgeMillis = null
    }
    if (locating) {
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { stopLookup() }
        LaunchedEffect(context, precision) {
            val fix = locateWeather(context, precision)
            // A typed value takes priority over a fix arriving in the same frame.
            if (locating) {
                locating = false
                when (fix) {
                    is WeatherLocation.Found -> {
                        latitude = fix.site.latitude
                        longitude = fix.site.longitude
                        sourcePrecision = fix.site.precision
                        recentAgeMillis = fix.recentAgeMillis
                        fromDevice = true
                    }
                    is WeatherLocation.Problem -> problem = fix
                }
            }
        }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PrecisionPicker(precision) {
            stopLookup()
            precision = it
        }
        Setting(Icons.Rounded.LocationOn, "Update location in background", follow,
            if (follow) "Checks hourly while the wallpaper or editor is visible."
            else "Keep this area until you change it.") { enabled ->
            follow = enabled
            if (!enabled) stopLookup()
            else if (!locating && (!fromDevice || needsFix)) find()
        }
        val needsBackgroundAccess = follow && !allowed && hasLocation
        if (needsBackgroundAccess && !locating) {
            BackgroundAccess { checkAccess() }
        }
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            if (locating) stopLookup() else find()
        }) {
            if (locating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            else Icon(Icons.Rounded.MyLocation, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (locating) "Finding location… Tap to stop" else "Use current location")
        }
        if (hasLocation && !precise && problem == WeatherLocation.Problem.UNAVAILABLE) {
            Text("Approximate location unavailable. Retry or allow precise location in app settings. Rounding stays the same.",
                style = MaterialTheme.typography.bodyMedium)
            if (!needsBackgroundAccess) AppSettingsButton()
        } else problem?.let { LocationHelp(it, follow) }
        if (precision.fine && !precise && fromDevice && !locating && hasLocation && problem == null) {
            Text("Android provided an approximate location. Allow precise location for a finer fix.",
                style = MaterialTheme.typography.bodySmall)
            if (!needsBackgroundAccess) AppSettingsButton()
        }
        if (!follow) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(latitude, { manual(); latitude = it }, modifier = Modifier.weight(1f),
                    label = { Text("Latitude") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
                OutlinedTextField(longitude, { manual(); longitude = it }, modifier = Modifier.weight(1f),
                    label = { Text("Longitude") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii))
            }
            if (point == null) Text("Latitude −90 to 90 · Longitude −180 to 180",
                style = MaterialTheme.typography.bodySmall)
        }
        val ready = point != null && !locating && (!follow || (fromDevice && allowed)) && !needsFix
        if (needsFix && !locating) {
            Text(if (follow) "Use current location again for a finer fix."
                 else "Use current location again or enter more precise coordinates.",
                style = MaterialTheme.typography.bodyMedium)
        } else if (point != null && (!follow || fromDevice) && !locating) {
            val area = if (problem == null) "Weather area" else "Previous area"
            Text("$area  ${point.latitude}, ${point.longitude}", style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary)
            recentAgeMillis?.let { age ->
                val elapsed = if (age < 60_000) "less than a minute" else "${age / 60_000} min"
                Text("Android’s approximate location was $elapsed old at lookup.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val sharing = when {
            precision == WeatherPrecision.FULL -> " Full coordinates can reveal your exact location."
            hasLocation && precise && !precision.fine -> " Rounding still applies with precise Android access."
            else -> ""
        }
        Text("Luna Vista saves the weather area and sends its coordinates to Open-Meteo.$sharing",
            style = MaterialTheme.typography.bodyMedium)
        Text(if (follow) "If location is unavailable, weather uses the last saved area."
             else "Weather updates hourly while in use. After six hours without an update, manual weather takes over.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = onDismiss) { Text("Cancel") }
            Button(enabled = ready, onClick = {
                if (follow && !context.canLocateWeather(background = true)) checkAccess()
                else point?.let { onSave(it, follow) }
            }) { Text("Use live weather") }
        }
    }
}

@Composable
private fun PrecisionPicker(precision: WeatherPrecision, select: (WeatherPrecision) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Coordinate rounding", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Box(Modifier.widthIn(max = 192.dp)) {
            TextButton(onClick = { open = true }) {
                Text(precision.label, Modifier.weight(1f, fill = false))
                Icon(Icons.Rounded.ExpandMore, null, Modifier.size(20.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                for (option in WeatherPrecision.entries) {
                    DropdownMenuItem(text = { Text(option.label) }, onClick = {
                        open = false
                        select(option)
                    })
                }
            }
        }
    }
}

@Composable
private fun BackgroundAccess(onResult: () -> Unit) {
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    if (Build.VERSION.SDK_INT >= 30) {
        val label = context.packageManager.backgroundPermissionOptionLabel.takeUnless { it.isNullOrBlank() }
            ?: "Allow all the time"
        Text("To follow your location with the editor closed, open Permissions → Location and select “$label”. You can turn this switch off to keep a fixed area.",
            style = MaterialTheme.typography.bodyMedium)
        AppSettingsButton()
    } else if (Build.VERSION.SDK_INT == 29) {
        Text("Allow background location to follow your area with the editor closed, or turn the switch off.",
            style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = { permission.launch(ACCESS_BACKGROUND_LOCATION) }) {
            Text("Allow background location")
        }
    }
}

@Composable
private fun AppSettingsButton() {
    val context = LocalContext.current
    TextButton(onClick = {
        runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            "package:${context.packageName}".toUri())) }
    }) { Text("App settings") }
}

@Composable
private fun LocationHelp(problem: WeatherLocation.Problem, follow: Boolean) {
    val context = LocalContext.current
    val alternative = if (follow) "turn off background updates" else "enter coordinates below"
    val message = when (problem) {
        WeatherLocation.Problem.PERMISSION -> "Allow location in app settings or $alternative."
        WeatherLocation.Problem.DISABLED -> "Turn on device location or $alternative."
        WeatherLocation.Problem.UNAVAILABLE -> "Couldn't find your location. Try again outdoors or $alternative."
    }
    Text(message, style = MaterialTheme.typography.bodyMedium)
    if (problem == WeatherLocation.Problem.PERMISSION) AppSettingsButton()
    if (problem == WeatherLocation.Problem.DISABLED) {
        TextButton(onClick = {
            runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        }) { Text("Location settings") }
    }
}
