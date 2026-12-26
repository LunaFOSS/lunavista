package com.lunavista.app

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

internal fun readBackup(input: InputStream): VistaBackup {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = input.read(buffer)
        if (n == -1) break
        require(bytes.size() + n <= 2 * 1024 * 1024) { "Choose a settings file smaller than 2 MiB." }
        bytes.write(buffer, 0, n)
    }
    return VistaFiles.decode(bytes.toByteArray().decodeToString(throwOnInvalidSequence = true))
}

internal fun writeBackup(resolver: ContentResolver, uri: Uri, backup: VistaBackup) {
    val bytes = VistaFiles.encode(backup).encodeToByteArray()
    requireNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
}

// Importing copies must leave existing schedule targets and IDs intact.
internal fun ProfileBook.addCopies(items: List<VistaProfile>): ProfileBook {
    require(items.size + profiles.size <= PROFILE_LIMIT)
    val names = profiles.mapTo(mutableSetOf()) { it.name.lowercase() }
    val copies = items.map { item ->
        var name = item.name
        var number = 2
        while (!names.add(name.lowercase())) {
            val suffix = " ($number)"
            name = item.name.take(NAME_LIMIT - suffix.length).trimEnd() + suffix
            number++
        }
        VistaProfile(java.util.UUID.randomUUID().toString(), name, item.settings)
    }
    return copy(profiles = profiles + copies).also { it.validate() }
}

private val ProfileBook.summary: String get() {
    val plan = when {
        !schedule.enabled -> "Schedule off"
        schedule.dailyRandom -> "Daily shuffle on"
        else -> "Weekly schedule on"
    }
    return "${profiles.size} ${if (profiles.size == 1) "profile" else "profiles"} · $plan"
}

@Composable
private fun Option(title: String, info: String, checked: Boolean, update: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = update)
        .padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked, null)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(info, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun ImportReview(data: VistaBackup, current: VistaSettings, book: ProfileBook,
                          cancel: () -> Unit, apply: (VistaSettings?, ProfileBook?, Boolean) -> Unit) {
    val incoming = data.book
    var wallpaper by rememberSaveable { mutableStateOf(data.settings != null) }
    var profiles by rememberSaveable { mutableStateOf(incoming != null) }
    var replace by rememberSaveable { mutableStateOf(book.profiles.isEmpty()) }
    val full = profiles && !replace && book.profiles.size + (incoming?.profiles?.size ?: 0) > PROFILE_LIMIT
    val copying = profiles && !replace && incoming?.profiles?.isNotEmpty() == true
    AlertDialog(onDismissRequest = cancel, title = { Text("Review import") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            data.settings?.let {
                Option("Current wallpaper", "${current.description} → ${it.description}", wallpaper) { wallpaper = it }
                Text("Includes all scene styles, time, manual weather, motion and Android colors.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (incoming != null) {
                Option("Saved profiles", incoming.summary, profiles) { profiles = it }
                if (profiles) {
                    Text(incoming.profiles.joinToString(limit = 5) { it.name },
                        style = MaterialTheme.typography.bodySmall)
                    if (book.profiles.isNotEmpty()) {
                        HorizontalDivider(Modifier.padding(top = 12.dp))
                        Option("Replace profiles and schedule",
                            if (replace) "This removes your existing profiles and schedule."
                            else "Add copies and keep your schedule.", replace) { replace = it }
                    }
                    if (full) Text("Adding copies would exceed $PROFILE_LIMIT profiles.",
                        color = MaterialTheme.colorScheme.error)
                    if (replace && incoming.schedule.enabled) Text(
                        if (wallpaper) "The imported schedule takes over at its next change."
                        else "The imported schedule applies immediately.")
                }
            }
        }
    }, confirmButton = {
        TextButton(enabled = !full && (wallpaper || copying || (profiles && replace)), onClick = {
            val library = when {
                !profiles || incoming == null -> null
                replace -> incoming
                else -> book.addCopies(incoming.profiles)
            }
            apply(data.settings.takeIf { wallpaper }, library, profiles && replace)
        }) { Text("Import") }
    }, dismissButton = { TextButton(onClick = cancel) { Text("Cancel") } })
}

@Composable
internal fun settingsTransfer(session: ProfileSession): @Composable () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var export by rememberSaveable { mutableStateOf(false) }
    var wallpaper by rememberSaveable { mutableStateOf(true) }
    var profiles by rememberSaveable { mutableStateOf(true) }
    var incoming by remember { mutableStateOf<VistaBackup?>(null) }
    var outgoing by remember { mutableStateOf<VistaBackup?>(null) }
    fun snapshot() = VistaBackup(session.editor.current.takeIf { wallpaper }, session.book.takeIf { profiles })
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun notice(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val selected = outgoing
        outgoing = null
        if (uri != null) scope.launch {
            busy = true
            try {
                val data = selected ?: snapshot()
                withContext(Dispatchers.IO) { writeBackup(context.contentResolver, uri, data) }
                notice("Settings exported")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Couldn’t save the file. Check the destination and try again."
            } finally {
                busy = false
            }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                incoming = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { readBackup(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = "Choose a valid Luna Vista JSON file up to 2 MiB. Your settings haven’t changed."
            } finally {
                busy = false
            }
        }
    }
    if (export) AlertDialog(onDismissRequest = { export = false }, title = { Text("Export settings") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Option("Current wallpaper", session.editor.current.description, wallpaper) { wallpaper = it }
            if (session.book.profiles.isNotEmpty()) {
                Option("Profiles and schedule", session.book.summary, profiles) { profiles = it }
            }
            Text("Anyone with the file can read it. Live weather locations are excluded.",
                style = MaterialTheme.typography.bodySmall)
        }
    }, confirmButton = {
        TextButton(enabled = wallpaper || profiles, onClick = {
            // The scheduler may switch profiles while the file picker is open.
            outgoing = snapshot()
            export = false
            try { create.launch("LunaVista-settings-${LocalDate.now()}.json") }
            catch (_: ActivityNotFoundException) { error = "The file picker is unavailable." }
        }) { Text("Export") }
    }, dismissButton = { TextButton(onClick = { export = false }) { Text("Cancel") } })
    incoming?.let { data ->
        ImportReview(data, session.editor.current, session.book, cancel = { incoming = null }) { settings, book, replace ->
            session.apply(settings, book, applySchedule = replace)
            incoming = null
            notice("Settings imported")
        }
    }
    error?.let {
        AlertDialog(onDismissRequest = { error = null }, text = { Text(it) },
            confirmButton = { TextButton(onClick = { error = null }) { Text("OK") } })
    }
    return {
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        val padding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(enabled = !busy, modifier = Modifier.weight(1f), contentPadding = padding, onClick = {
                wallpaper = true
                profiles = session.book.profiles.isNotEmpty()
                export = true
            }) {
                Icon(Icons.Rounded.FileUpload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Export settings")
            }
            TextButton(enabled = !busy, modifier = Modifier.weight(1f), contentPadding = padding, onClick = {
                try { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
                catch (_: ActivityNotFoundException) { error = "The file picker is unavailable." }
            }) {
                Icon(Icons.Rounded.FileDownload, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import settings")
            }
        }
    }
}
