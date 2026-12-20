package com.lunavista.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun VistaScreen(editor: VistaEditor, apply: () -> Unit, profiles: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val touchingControls = remember { mutableStateOf(false) }
    val fields = rememberSaveableStateHolder()
    BackHandler(expanded) { expanded = false }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(VistaColors.background)
            .then(if (expanded) Modifier else Modifier.safeDrawingPadding())
    ) {
        val wide = maxWidth >= 840.dp || (maxWidth >= 520.dp && maxWidth > maxHeight)
        val panelWidth = (maxWidth * .5f).coerceIn(310.dp, 480.dp)
        val previewHeight = minOf(maxWidth / 2.18f, maxHeight * .32f)
        val controls = @Composable {
            // Preserve unfinished color and seed edits when switching to the full-screen preview.
            fields.SaveableStateProvider("controls") {
                Column(
                    Modifier.fillMaxWidth()
                        .controlGestures(scroll, touchingControls)
                        .verticalScroll(scroll).padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(top = 16.dp, bottom = 28.dp)) {
                        ScenePicker(editor.scene, editor::select)
                        Spacer(Modifier.height(14.dp))
                        SceneControls(editor)
                        WeatherPanel(editor)
                        LandscapePanel(editor.layout, editor::setLayout)
                        SkyPanel(editor.calendar, editor::setCalendar)
                    }
                }
            }
        }
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f)) {
                if (!expanded && !wide) Header(apply, profiles)
                Preview(
                    editor, scroll, touchingControls, expanded, { expanded = !expanded },
                    if (expanded || wide) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(previewHeight)
                )
                if (!expanded && !wide) controls()
            }
            if (!expanded && wide) {
                Column(Modifier.width(panelWidth)) {
                    Header(apply, profiles)
                    controls()
                }
            }
        }
    }
}

@Composable
private fun Header(apply: () -> Unit, profiles: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val compact = LocalDensity.current.fontScale > 1.1f ||
            androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.width < 380 * LocalDensity.current.density
        Text(
            stringResource(R.string.app_name), Modifier.weight(1f),
            fontSize = 19.sp, fontWeight = FontWeight.Medium, letterSpacing = (-.4).sp, color = VistaColors.onSurface
        )
        if (compact) {
            IconButton(onClick = profiles) { Icon(Icons.Rounded.Bookmarks, "Profiles", tint = VistaColors.primary) }
        } else {
            TextButton(onClick = profiles) {
                Icon(Icons.Rounded.Bookmarks, null, Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Profiles")
            }
            Spacer(Modifier.width(4.dp))
        }
        Button(onClick = apply, contentPadding = PaddingValues(horizontal = 15.dp, vertical = 10.dp)) {
            Text("Set wallpaper")
        }
    }
}

@Composable
private fun Modifier.controlGestures(scroll: ScrollState, touching: MutableState<Boolean>): Modifier {
    val active = touching.value || scroll.isScrollInProgress
    return preferredFrameRate(if (active) FrameRateCategory.High else FrameRateCategory.Default)
        .pointerInput(touching) {
            // Observe before slop detection, without consuming slider or scroll input.
            try {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        touching.value = event.changes.any { it.pressed }
                    }
                }
            } finally {
                touching.value = false
            }
        }
}

@Composable
private fun Preview(editor: VistaEditor, scroll: ScrollState, touching: State<Boolean>,
                    expanded: Boolean, toggle: () -> Unit, modifier: Modifier) {
    // Reading the pixel offset here would recompose the preview on every scroll step.
    val moving = !expanded && scroll.isScrollInProgress
    val pressed = !expanded && touching.value
    Box(modifier) {
        AndroidView(
            factory = { context ->
                VistaPreview(context).apply {
                    setOnClickListener { toggle() }
                }
            },
            update = {
                it.scrolling = moving
                it.controlsPressed = pressed
                it.settings = editor.current
                val description = "${editor.scene.label} preview. Drag sideways to explore."
                if (it.contentDescription != description) it.contentDescription = description
            },
            modifier = Modifier.matchParentSize()
        )
        val scrim = Color(0x990D0C12)
        if (expanded) {
            Box(
                Modifier.fillMaxWidth().height(96.dp)
                    .background(Brush.verticalGradient(listOf(scrim, Color.Transparent)))
            )
        }
        IconButton(
            onClick = toggle,
            modifier = Modifier.align(Alignment.BottomEnd)
                .then(if (expanded) Modifier.safeDrawingPadding() else Modifier).padding(10.dp),
            colors = IconButtonDefaults.iconButtonColors(containerColor = scrim)
        ) {
            Icon(
                if (expanded) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                if (expanded) "Close preview" else "Full screen preview", tint = VistaColors.onSurface
            )
        }
    }
}
