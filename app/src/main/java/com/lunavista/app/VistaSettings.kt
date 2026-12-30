package com.lunavista.app

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDateTime

data class Dimming(
    val enabled: Boolean = false,
    val percent: Int = 25,
    val easeAtNight: Boolean = false,
) {
    init { require(percent in 1..MAX_PERCENT) }

    companion object {
        const val MAX_PERCENT = 80
        internal val DEFAULT = Dimming()
    }
}

data class VistaSettings(
    val autoTime: Boolean = true,
    val minutes: Int = 720,
    val shareDynamicColors: Boolean = true,
    val colorThreshold: Int = 12,
    val staticColor: Int = DEFAULT_COLOR,
    val wind: Float = .24f,
    val clouds: Float = .28f,
    val rain: Float = 0f,
    val snow: Float = 0f,
    val fog: Float = 0f,
    val occasion: Occasion = Occasion.AUTO,
    val specialDays: SpecialDays = SpecialDays.DEFAULT,
    val seed: Int = DEFAULT_SEED,
    val scene: SceneKind = SceneKind.BEACH,
    private val edits: Map<SceneKind, Art> = emptyMap(),
    val distantTrees: Boolean = true,
    val nearbyTrees: Boolean = true,
    val tilt: Boolean = false,
    val autoScroll: Boolean = false,
    val animationMode: AnimationMode = AnimationMode.ADAPTIVE,
    val winterBamboo: Boolean = false,
    private val dimmingByScene: Map<SceneKind, Dimming> = emptyMap(),
) {
    // Resolve the scene once per settings snapshot. Drawing loops consult
    // these for every plant, particle layer and reflection.
    val art: Art = edits[scene] ?: Look.SIGNATURE.art(scene)
    val dimming: Dimming = dimmingByScene[scene] ?: Dimming.DEFAULT
    val look: Look? get() {
        if (scene == SceneKind.FOREST && (!distantTrees || !nearbyTrees)) return null
        return Look.entries.firstOrNull { art == it.art(scene) }
    }

    fun withArt(value: Art): VistaSettings = when (value) {
        art -> this
        Look.SIGNATURE.art(scene) -> copy(edits = edits - scene)
        else -> copy(edits = edits + (scene to value))
    }

    // Remember the amount and night preference even while switched off.
    fun withDimming(value: Dimming): VistaSettings = when (value) {
        dimming -> this
        Dimming.DEFAULT -> copy(dimmingByScene = dimmingByScene - scene)
        else -> copy(dimmingByScene = dimmingByScene + (scene to value))
    }

    fun withLook(look: Look): VistaSettings {
        val next = withArt(look.art(scene))
        return if (scene == SceneKind.FOREST) next.copy(distantTrees = true, nearbyTrees = true) else next
    }

    fun lightMinute(now: LocalDateTime): Float = if (autoTime) {
        now.hour * 60f + now.minute + now.second / 60f
    } else minutes.toFloat()

    fun event(now: LocalDateTime): Occasion =
        if (occasion == Occasion.AUTO) specialDays.effectOn(now.toLocalDate()) else occasion

    internal fun writeTo(editor: SharedPreferences.Editor) = with(editor) {
        putBoolean("autoTime", autoTime)
        putInt("minutes", minutes.coerceIn(0, 1439))
        putBoolean("shareDynamicColors", shareDynamicColors)
        putInt("colorThreshold", colorThreshold.coerceIn(0, 50))
        putInt("staticColor", rgb(staticColor))
        putFloat("wind", wind.coerceIn(0f, 1f))
        putFloat("clouds", clouds.coerceIn(0f, 1f))
        putFloat("rain", rain.coerceIn(0f, 1f))
        putFloat("snow", snow.coerceIn(0f, 1f))
        putFloat("fog", fog.coerceIn(0f, 1f))
        putString("occasion", occasion.name)
        putString("specialDays", VistaFiles.calendarJson(specialDays)?.toString())
        putInt("seed", seed)
        putString("scene", scene.name)
        putBoolean("distantTrees", distantTrees)
        putBoolean("nearbyTrees", nearbyTrees)
        putBoolean("winterBamboo", winterBamboo)
        for (kind in SceneKind.entries) {
            val key = "art.${kind.name}."
            val a = edits[kind]
            putString(key + "trees", a?.trees?.name)
            putString(key + "peaks", a?.peaks?.name)
            putString(key + "stars", a?.stars?.name)
            putString(key + "clouds", a?.clouds?.name)
            putString(key + "sky", a?.sky?.name)
            putString(key + "water", a?.water?.name)
            putStringSet(key + "details", a?.details?.mapTo(mutableSetOf()) { it.name })
            putStringSet(key + "accents", a?.accents?.mapTo(mutableSetOf()) { it.name })
            if (a != null) putBoolean(key + "landmarks", a.landmarks) else remove(key + "landmarks")
            putString(key + "palette", a?.palette?.name)

            val prefix = "dimming.${kind.name}."
            val dim = dimmingByScene[kind]
            if (dim == null) {
                remove(prefix + "enabled")
                remove(prefix + "percent")
                remove(prefix + "easeAtNight")
            } else {
                putBoolean(prefix + "enabled", dim.enabled)
                putInt(prefix + "percent", dim.percent)
                putBoolean(prefix + "easeAtNight", dim.easeAtNight)
            }
        }
        putBoolean("tilt", tilt)
        putBoolean("autoScroll", autoScroll)
        putString("animationMode", animationMode.name)
        Unit
    }

    companion object {
        const val DEFAULT_SEED = 2145196134
        const val DEFAULT_COLOR = 0xff604580.toInt()
        fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences("landscape", Context.MODE_PRIVATE)

        fun load(context: Context): VistaSettings = with(prefs(context)) {
            val defaults = VistaSettings()
            fun <T : Enum<T>> option(key: String, default: T): T {
                val stored = getString(key, null) ?: return default
                return default.declaringJavaClass.enumConstants?.firstOrNull { it.name == stored } ?: default
            }
            val dimming = buildMap {
                for (kind in SceneKind.entries) {
                    val prefix = "dimming.${kind.name}."
                    val percent = getInt(prefix + "percent", 0)
                    if (percent !in 1..Dimming.MAX_PERCENT) continue
                    val dim = Dimming(getBoolean(prefix + "enabled", false), percent,
                        getBoolean(prefix + "easeAtNight", false))
                    if (dim != Dimming.DEFAULT) put(kind, dim)
                }
            }
            val saved = buildMap {
                for (kind in SceneKind.entries) {
                    val key = "art.${kind.name}."
                    val base = Look.SIGNATURE.art(kind)
                    // Missing sets inherit the preset. Empty sets mean the user cleared that layer.
                    val accents = getStringSet(key + "accents", null)?.let { names ->
                        AccentStyle.entries.filterTo(mutableSetOf()) { it.available(kind) && it.name in names }
                    } ?: base.accents
                    val details = getStringSet(key + "details", null)?.let { names ->
                        DetailStyle.entries.filterTo(mutableSetOf()) { it.available(kind) && it.name in names }
                    } ?: base.details
                    val art = Art(option(key + "trees", base.trees), option(key + "peaks", base.peaks),
                        option(key + "stars", base.stars), option(key + "clouds", base.clouds),
                        option(key + "sky", base.sky), option(key + "water", base.water),
                        details, accents, option(key + "palette", base.palette),
                        getBoolean(key + "landmarks", base.landmarks))
                    if (art != base) put(kind, art)
                }
            }
            fun amount(name: String, fallback: Float) = getFloat(name, fallback).coerceIn(0f, 1f)
            VistaSettings(
                autoTime = getBoolean("autoTime", defaults.autoTime),
                minutes = getInt("minutes", defaults.minutes).coerceIn(0, 1439),
                shareDynamicColors = getBoolean("shareDynamicColors", defaults.shareDynamicColors),
                colorThreshold = getInt("colorThreshold", defaults.colorThreshold).coerceIn(0, 50),
                staticColor = rgb(getInt("staticColor", defaults.staticColor)),
                wind = amount("wind", defaults.wind),
                clouds = amount("clouds", defaults.clouds),
                rain = amount("rain", defaults.rain),
                snow = amount("snow", defaults.snow),
                fog = amount("fog", defaults.fog),
                occasion = option("occasion", defaults.occasion),
                specialDays = VistaFiles.loadCalendar(getString("specialDays", null)),
                seed = getInt("seed", defaults.seed),
                scene = option("scene", defaults.scene),
                edits = saved,
                distantTrees = getBoolean("distantTrees", defaults.distantTrees),
                nearbyTrees = getBoolean("nearbyTrees", defaults.nearbyTrees),
                tilt = getBoolean("tilt", defaults.tilt),
                autoScroll = getBoolean("autoScroll", defaults.autoScroll),
                animationMode = option("animationMode", defaults.animationMode),
                winterBamboo = getBoolean("winterBamboo", defaults.winterBamboo),
                dimmingByScene = dimming,
            )
        }
    }
}
