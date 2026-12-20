package com.lunavista.app

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.PowerManager
import android.view.Display
import android.view.Surface
import java.time.LocalDateTime

/** Resolves time, weather and tilt on the UI thread for one wallpaper or preview. */
internal class VistaPlayback(private val context: Context, private val display: () -> Display?) :
    SensorEventListener {
    // Allocate a UI-thread scene only for software previews. Each worker owns a separate scene.
    private val scene by lazy(LazyThreadSafetyMode.NONE) { VistaScene() }
    private val clock = AnimationClock()
    val pacing = FramePacing()
    private var targetFps = 30
    private var nextRateCheck = 0L
    private var savingPower = false
    private var held = false
    private var wallSecond = -1L
    private var wallTime = LocalDateTime.now()

    fun holdAnimation(hold: Boolean) {
        if (held == hold) return
        held = hold
        clock.suspendTime()
    }

    fun fastTickAfter(frameNanos: Long) = pacing.fastTickAfter(frameNanos, targetFps)

    fun delayMs(frameNanos: Long) = if (targetFps >= 60) 0L
        else pacing.delayMs(frameNanos, System.nanoTime(), targetFps)

    private val power = context.getSystemService(PowerManager::class.java)
    private var sensors: SensorManager? = null
    private val weather = WeatherFeed.prefs(context)
    private val weatherListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        dirty = true
    }
    private var active = false
    private var tilt = 0f
    private var dirty = true
    private var minute = 0L
    var settings = VistaSettings.load(context)
        set(value) {
            if (field == value) return
            val updateTilt = field.tilt != value.tilt
            field = value
            resolved = reading?.applyTo(value) ?: value
            if (updateTilt && active) configureSensor()
        }
    private var reading: Conditions? = null
    private var resolved = settings

    fun setActive(value: Boolean) {
        if (active == value) return
        active = value
        clock.suspendTime()
        nextRateCheck = 0L
        if (active) {
            weather.registerOnSharedPreferenceChangeListener(weatherListener)
            dirty = true
        } else {
            weather.unregisterOnSharedPreferenceChangeListener(weatherListener)
        }
        configureSensor()
    }

    private fun updateConditions(now: Long) {
        if (active && (dirty || minute != now)) {
            dirty = false
            minute = now
            reading = WeatherFeed.reading(context)
            resolved = reading?.applyTo(settings) ?: settings
        }
    }

    private fun update(frameNanos: Long): VistaSettings {
        val second = System.currentTimeMillis() / 1000L
        if (second != wallSecond) {
            wallSecond = second
            wallTime = LocalDateTime.now()
        }
        // Poll refresh rate and Battery Saver once per second during playback.
        if (frameNanos >= nextRateCheck) {
            pacing.setDisplayRate(display()?.refreshRate)
            savingPower = power?.isPowerSaveMode == true
            nextRateCheck = frameNanos + 1_000_000_000L
        }
        updateConditions(second / 60L)
        val conditions = if (active) resolved else settings
        targetFps = conditions.ambientFps(wallTime, savingPower)
        if (active && !held) clock.advance(frameNanos, conditions.wind)
        return conditions
    }

    fun frame(pan: Float, frameNanos: Long, scrubbing: Boolean = false,
              panning: Boolean = false): SceneFrame {
        val conditions = update(frameNanos)
        return SceneFrame(conditions, wallTime, clock.seconds, clock.windSeconds,
            (pan + tilt).coerceIn(0f, 1f), scrubbing, panning)
    }

    fun draw(canvas: Canvas, pan: Float, scrubbing: Boolean) {
        frame(pan, System.nanoTime(), scrubbing).draw(scene, canvas)
    }

    private fun configureSensor() {
        tilt = 0f
        sensors?.unregisterListener(this)
        sensors = null
        if (!active || !settings.tilt) return
        try {
            val manager = context.getSystemService(SensorManager::class.java) ?: return
            val gravity = manager.getDefaultSensor(Sensor.TYPE_GRAVITY)
                ?: manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            if (manager.registerListener(this, gravity, SensorManager.SENSOR_DELAY_UI)) {
                sensors = manager
            }
        } catch (_: SecurityException) {
            // Sensor access is optional and can be disabled for this app.
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (!active || !settings.tilt) return
        val horizontal = when (display()?.rotation) {
            Surface.ROTATION_90 -> -event.values[1]
            Surface.ROTATION_180 -> -event.values[0]
            Surface.ROTATION_270 -> event.values[1]
            else -> event.values[0]
        }
        if (!horizontal.isFinite()) return
        val target = (horizontal / SensorManager.GRAVITY_EARTH).coerceIn(-0.5f, 0.5f) * 0.16f
        tilt += (target - tilt) * 0.2f
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
