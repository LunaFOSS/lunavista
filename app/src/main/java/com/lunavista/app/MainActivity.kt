package com.lunavista.app

import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val editor = VistaEditor()
    private val profiles by lazy { ProfileSession(this, editor) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            MaterialTheme(colorScheme = VistaColors) {
                CompositionLocalProvider(LocalContentColor provides VistaColors.onSurface) {
                    val state = rememberSaveableStateHolder()
                    var managing by rememberSaveable { mutableStateOf(false) }
                    val lifecycle = LocalLifecycleOwner.current.lifecycle
                    val scheduled = profiles.book.schedule.enabled
                    LaunchedEffect(scheduled, lifecycle) {
                        if (scheduled) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                            while (true) {
                                delay(millisToNextMinute())
                                profiles.refresh()
                            }
                        }
                    }
                    var source by remember { mutableStateOf<VistaSettings?>(null) }
                    if (managing) ProfileScreen(profiles) {
                        if (source != editor.current) state.removeState("wallpaper")
                        managing = false
                    }
                    else state.SaveableStateProvider("wallpaper") {
                        VistaScreen(editor, ::openPicker) {
                            source = editor.current
                            managing = true
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The system picker can open a separate instance of these settings.
        profiles.resume()
    }

    override fun onPause() {
        // The wallpaper observes preferences. Keep intermediate slider positions in the preview.
        profiles.checkpoint()
        super.onPause()
    }

    private fun openPicker() {
        profiles.checkpoint()
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(this, VistaWallpaper::class.java)
        )
        for (intent in listOf(direct, Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))) {
            try {
                startActivity(intent)
                return
            } catch (_: ActivityNotFoundException) {
                // Some system pickers only support the list of installed live wallpapers.
            } catch (_: SecurityException) {
                break
            }
        }
        Toast.makeText(this, "The system wallpaper picker is unavailable.", Toast.LENGTH_LONG).show()
    }
}
