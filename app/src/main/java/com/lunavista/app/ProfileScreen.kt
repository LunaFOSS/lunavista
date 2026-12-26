package com.lunavista.app

import android.graphics.Canvas
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

private enum class ProfileAction { NEW, RENAME, UPDATE, DELETE }

internal val VistaSettings.description: String get() {
    val landscape = if (scene == SceneKind.BAMBOO && winterBamboo) "Winter bamboo" else scene.label
    return "$landscape · ${look?.label ?: "Custom"}"
}

@Composable
internal fun ProfileScreen(session: ProfileSession, close: () -> Unit) {
    var schedule by rememberSaveable { mutableStateOf(false) }
    val back = { if (schedule) schedule = false else close() }
    BackHandler { back() }
    val book = session.book
    val listState = rememberLazyListState()
    // Keep document picker callbacks registered even when their row is off screen.
    val transferButtons = settingsTransfer(session)
    if (schedule) {
        SchedulePanel(book, back) { session.apply(replacement = book.copy(schedule = it), applySchedule = true) }
        return
    }

    val context = LocalContext.current
    val current = session.editor.current
    var source by remember { mutableStateOf(current) }
    var action by rememberSaveable { mutableStateOf<ProfileAction?>(null) }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    ProfilePage(
        title = "Profiles",
        back = back,
        listState = listState,
        section = "Saved profiles",
        hint = if (book.profiles.isEmpty()) null else "Edits stay separate until you update the profile.",
        controls = { compact ->
            ProfileControls(current, book, compact, save = {
                source = current
                target = null
                action = ProfileAction.NEW
            }, openSchedule = { schedule = true }, transferButtons = transferButtons)
        }
    ) {
        if (book.profiles.isEmpty()) item { EmptyProfiles() }
        items(book.profiles, key = { it.id }) { profile ->
            ProfileRow(profile, current == profile.settings, use = {
                session.apply(profile.settings)
                Toast.makeText(context, "Applied ${profile.name}", Toast.LENGTH_SHORT).show()
                close()
            }) { source = current; target = profile.id; action = it }
        }
    }
    val selected = book.profiles.firstOrNull { it.id == target }
    action?.let { mode ->
        if (mode == ProfileAction.NEW || selected != null) {
            ProfileDialog(mode, book, selected, source, dismiss = { action = null }) {
                session.apply(replacement = it)
                action = null
            }
        }
    }
}

@Composable
internal fun ProfilePage(
    title: String,
    back: () -> Unit,
    section: String?,
    hint: String? = null,
    listState: LazyListState = rememberLazyListState(),
    controls: @Composable (compact: Boolean) -> Unit,
    content: LazyListScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(
        Modifier.fillMaxSize().background(colors.background).safeDrawingPadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Keep room for the thumbnail and actions as the text column grows with font size.
        val fontScale = LocalDensity.current.fontScale
        val minPane = 180.dp + 120.dp * fontScale
        val wide = section != null && maxWidth > maxHeight && maxWidth >= minPane * 2
        val compact = maxHeight < 360.dp * fontScale
        Column(Modifier.widthIn(max = if (wide) 1120.dp else 560.dp).fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                    Text(title, style = MaterialTheme.typography.titleLarge)
                }
                if (wide) {
                    SectionHeading(section, hint, Modifier.weight(1f).padding(start = 14.dp, end = 10.dp))
                }
            }
            Row(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (wide) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 8.dp)) {
                        controls(compact)
                    }
                }
                LazyColumn(Modifier.weight(1f), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (!wide) {
                        item {
                            controls(false)
                            if (section != null) {
                                SectionHeading(section, hint, Modifier.padding(
                                    start = 6.dp, top = 22.dp, bottom = if (hint != null) 14.dp else 10.dp
                                ))
                            }
                        }
                    }
                    content()
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(title: String, hint: String?, modifier: Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (hint != null) Text(hint, Modifier.padding(top = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun EmptyProfiles() {
    val colors = MaterialTheme.colorScheme
    Group {
        Column(Modifier.fillMaxWidth().padding(vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.Bookmarks, null, Modifier.size(32.dp), tint = colors.primary)
            Text("No saved profiles yet.", Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ProfileControls(
    current: VistaSettings,
    book: ProfileBook,
    compact: Boolean,
    save: () -> Unit,
    openSchedule: () -> Unit,
    transferButtons: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val canSave = book.profiles.size < PROFILE_LIMIT
    val actions: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = openSchedule)
                .heightIn(min = 48.dp).padding(vertical = if (compact) 2.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Schedule, null, tint = colors.primary)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Schedule")
                val status = when {
                    !book.schedule.enabled -> "Off"
                    book.schedule.dailyRandom -> "On · Daily shuffle"
                    else -> "On · Weekly"
                }
                Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
        }
        HorizontalDivider(if (compact) Modifier else Modifier.padding(top = 6.dp, bottom = 4.dp))
        transferButtons()
    }
    Group {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Snapshot(current)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                Text("Current wallpaper", style = MaterialTheme.typography.titleMedium)
                Text(current.description, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
        Button(onClick = save, enabled = canSave, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Rounded.Add, null, Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (canSave) "Save as profile" else "Profile limit reached")
        }
        if (compact) {
            Spacer(Modifier.height(4.dp))
            actions()
        }
    }
    if (!compact) {
        Spacer(Modifier.height(12.dp))
        Group { actions() }
    }
}

// Render thumbnails one at a time to limit contention with the wallpaper while scrolling.
private val thumbnailDispatcher = Dispatchers.Default.limitedParallelism(1)

@Composable
private fun Snapshot(settings: VistaSettings) {
    val image by produceState<ImageBitmap?>(null, settings) {
        value = withContext(thumbnailDispatcher) {
            val bitmap = createBitmap(192, 152)
            VistaScene().draw(Canvas(bitmap), settings, LocalDateTime.now(), 4f, .5f)
            bitmap.asImageBitmap()
        }
    }
    val modifier = Modifier.size(76.dp, 60.dp).clip(RoundedCornerShape(14.dp))
    image?.let { Image(it, null, modifier) }
        ?: Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
}

@Composable
private fun ProfileRow(profile: VistaProfile, current: Boolean, use: () -> Unit, select: (ProfileAction) -> Unit) {
    val colors = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp).clip(RoundedCornerShape(20.dp))
        .background(colors.surface).clickable(role = Role.Button, onClickLabel = "Apply profile", onClick = use)
        .padding(start = 12.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Snapshot(profile.settings)
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(profile.name, style = MaterialTheme.typography.titleSmall)
            Text(profile.settings.description, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (current) Icon(Icons.Rounded.CheckCircle, "Matches current wallpaper", tint = colors.primary,
            modifier = Modifier.size(20.dp))
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Options for ${profile.name}") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Update from current") }, enabled = !current,
                    onClick = { menu = false; select(ProfileAction.UPDATE) })
                DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; select(ProfileAction.RENAME) })
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; select(ProfileAction.DELETE) })
            }
        }
    }
}

@Composable
private fun ProfileDialog(mode: ProfileAction, book: ProfileBook, profile: VistaProfile?, current: VistaSettings,
                          dismiss: () -> Unit, confirm: (ProfileBook) -> Unit) {
    val title = when (mode) {
        ProfileAction.NEW -> "Save profile"
        ProfileAction.RENAME -> "Rename profile"
        ProfileAction.UPDATE -> "Update profile?"
        ProfileAction.DELETE -> "Delete profile?"
    }
    val editing = mode == ProfileAction.NEW || mode == ProfileAction.RENAME
    var name by rememberSaveable { mutableStateOf(profile?.name.orEmpty()) }
    val duplicate = book.profiles.any { it.id != profile?.id && it.name.lowercase() == name.trim().lowercase() }
    AlertDialog(onDismissRequest = dismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.padding(horizontal = 24.dp).widthIn(max = 440.dp).fillMaxWidth(), title = { Text(title) }, text = {
        when (mode) {
            ProfileAction.UPDATE -> Text("Replace the settings in “${profile?.name}” with your current wallpaper? Scheduled changes will use the new version.")
            ProfileAction.DELETE -> {
                val after = book.withoutProfile(requireNotNull(profile).id)
                val note = when {
                    after.profiles.isEmpty() -> " This clears the schedule."
                    after.schedule.rules != book.schedule.rules -> " This also removes scheduled changes that use it."
                    else -> ""
                }
                Text("Delete “${profile.name}”?$note")
            }
            else -> OutlinedTextField(value = name, onValueChange = { value ->
                name = value.filterNot { it.isISOControl() }.take(NAME_LIMIT)
            }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Profile name") },
                isError = duplicate, supportingText = if (duplicate) {{ Text("Choose a different name.") }} else null)
        }
    }, confirmButton = {
        TextButton(enabled = !editing || (!duplicate && name.isNotBlank()), onClick = {
            confirm(when (mode) {
                ProfileAction.NEW -> book.save(name, current)
                ProfileAction.RENAME -> book.save(name, requireNotNull(profile).settings, profile.id)
                ProfileAction.UPDATE -> book.save(requireNotNull(profile).name, current, profile.id)
                ProfileAction.DELETE -> book.withoutProfile(requireNotNull(profile).id)
            })
        }) { Text(when (mode) {
            ProfileAction.DELETE -> "Delete"
            ProfileAction.UPDATE -> "Update"
            else -> "Save"
        }) }
    }, dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
