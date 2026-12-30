package com.lunavista.app

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.structuralEqualityPolicy

/**
 * Each panel observes a slice of the draft so a slider drag only invalidates affected controls.
 * Merge writes into the latest draft even if a callback was composed before the drag.
 */
@Stable
internal class VistaEditor {
    private var draft by mutableStateOf(VistaSettings())
    // Keep time scrubbing separate from draft so other derived values need no recalculation.
    // A save or edit during the drag still reads the latest minute through current.
    var seeking by mutableIntStateOf(-1)
        private set
    var editedAt = 0L
        private set
    var current: VistaSettings
        get() = if (seeking < 0) draft else draft.copy(autoTime = false, minutes = seeking)
        set(value) {
            editedAt = System.currentTimeMillis()
            draft = value
            seeking = -1
        }

    fun seek(minute: Int) {
        editedAt = System.currentTimeMillis()
        seeking = minute.coerceIn(0, 1439)
    }
    fun finishSeek() {
        if (seeking < 0) return
        draft = draft.copy(autoTime = false, minutes = seeking)
        seeking = -1
    }

    val scene by derivedStateOf { draft.scene }
    val dimming by derivedStateOf(structuralEqualityPolicy()) { draft.dimming }

    fun setDimming(value: Dimming) {
        current = current.withDimming(value)
    }

    private val defaults = VistaSettings()
    private fun slice(read: VistaSettings.() -> VistaSettings) =
        derivedStateOf(structuralEqualityPolicy()) { draft.read() }

    val clock by slice {
        val base = defaults.copy(autoTime = autoTime, minutes = minutes,
            shareDynamicColors = shareDynamicColors, colorThreshold = colorThreshold, staticColor = staticColor)
        if (art.palette == base.art.palette) base else base.withArt(base.art.copy(palette = art.palette))
    }

    val style by slice {
        defaults.copy(scene = scene, nearbyTrees = nearbyTrees, distantTrees = distantTrees,
            winterBamboo = winterBamboo).withArt(art)
    }

    val weather by slice { defaults.copy(clouds = clouds, wind = wind, rain = rain, snow = snow, fog = fog) }

    val layout by slice {
        defaults.copy(scene = scene, seed = seed, tilt = tilt, autoScroll = autoScroll, animationMode = animationMode,
            nearbyTrees = nearbyTrees, distantTrees = distantTrees).withArt(art)
    }

    val calendar by slice { defaults.copy(occasion = occasion, specialDays = specialDays) }

    fun select(scene: SceneKind) { current = current.copy(scene = scene) }

    fun setClock(s: VistaSettings) {
        current = current.copy(autoTime = s.autoTime, minutes = s.minutes, shareDynamicColors = s.shareDynamicColors,
            colorThreshold = s.colorThreshold, staticColor = s.staticColor)
    }

    fun setStyle(s: VistaSettings) {
        current = current.withArt(s.art).copy(nearbyTrees = s.nearbyTrees, distantTrees = s.distantTrees,
            winterBamboo = s.winterBamboo)
    }

    fun setWeather(s: VistaSettings) {
        current = current.copy(clouds = s.clouds, wind = s.wind, rain = s.rain, snow = s.snow, fog = s.fog)
    }

    fun setLayout(s: VistaSettings) {
        current = current.copy(seed = s.seed, tilt = s.tilt, autoScroll = s.autoScroll, animationMode = s.animationMode,
            distantTrees = s.distantTrees, nearbyTrees = s.nearbyTrees)
    }

    fun setCalendar(s: VistaSettings) { current = current.copy(occasion = s.occasion, specialDays = s.specialDays) }
}
