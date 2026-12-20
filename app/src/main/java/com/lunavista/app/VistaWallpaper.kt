package com.lunavista.app

import android.app.WallpaperColors
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.Display
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.WindowManager
import androidx.core.content.edit
import java.time.LocalDateTime

class VistaWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = VistaEngine()

    private inner class VistaEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val displayFrames = Choreographer.getInstance()
        private val motion = PanMotion()
        private var framePending = false
        private var delayedFrame = false
        private var earliestTick = 0L
        private val frame = Choreographer.FrameCallback { nanos ->
            framePending = false
            if (!running) return@FrameCallback
            if (nanos < earliestTick) requestFrame(tick = earliestTick) else drawFrame(nanos)
        }
        private val playback = VistaPlayback(this@VistaWallpaper) {
            if (Build.VERSION.SDK_INT >= 30) displayContext?.display else defaultDisplay(this@VistaWallpaper)
        }
        private val prefs = VistaSettings.prefs(this@VistaWallpaper)
        private val profiles = ProfileStore(this@VistaWallpaper)
        private val checkSchedule = object : Runnable {
            override fun run() {
                handler.removeCallbacks(this)
                if (!running || !profiles.book().schedule.enabled) return
                profiles.advance()?.let { applySettings(it) }
                handler.postDelayed(this, millisToNextMinute())
            }
        }
        private var reloadPending = false
        private val reloadSettings = Runnable {
            reloadPending = false
            checkSchedule.run()
            applySettings(VistaSettings.load(this@VistaWallpaper))
        }

        private fun applySettings(next: VistaSettings) {
            if (playback.settings == next) return
            if (playback.settings.autoScroll != next.autoScroll) {
                manualPan = nativePan
                setTouchEventsEnabled(next.autoScroll)
            }
            playback.settings = next
            moveCamera(if (next.autoScroll) manualPan else nativePan)
            if (running) {
                requestFrame()
                scheduleColors()
            }
        }
        private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            // apply() dispatches once per key, even for a single editor transaction.
            if (!reloadPending) {
                reloadPending = true
                handler.post(reloadSettings)
            }
        }
        // Use a density-scaled touch threshold because ViewConfiguration needs a UI context.
        private val swipe = VistaSwipe(8f * resources.displayMetrics.density)
        private var manualPan = 0.5f
        private var nativePan = 0.5f
        private var pageOffset = .5f
        private var pageStep = 1f
        private var surfaceWidth = 0
        private var surfaceHeight = 0
        private var renderer: WallpaperRenderer? = null
        private var visible = false

        private val running get() = visible && renderer != null
        private var preview = true
        private val colorPrefs = getSharedPreferences("published_sky", MODE_PRIVATE)
        private var published: AndroidPalette.Sample? = null
        private var colors: WallpaperColors? = null

        // Frequent theme updates can reload the launcher. Let Recents transitions,
        // swipes and settings changes settle before publishing another color.
        private val sampleSky = object : Runnable {
            override fun run() {
                if (!running || preview) return
                if (motion.moving) {
                    scheduleColors()
                    return
                }
                if (refreshColors()) notifyColorsChanged()
                if (playback.settings.autoTime && playback.settings.shareDynamicColors) {
                    handler.postDelayed(this, millisToNextMinute())
                }
            }
        }

        private fun scheduleColors() {
            handler.removeCallbacks(sampleSky)
            if (running && !preview) handler.postDelayed(sampleSky, 3000L)
        }

        // Returning home can trigger a framework query before the next scheduled sample.
        // Reuse the held color so the query cannot bypass the delay.
        override fun onComputeColors(): WallpaperColors {
            if (colors == null) refreshColors()
            return checkNotNull(colors)
        }

        private fun refreshColors(): Boolean {
            val previous = published
            val next = AndroidPalette.choose(playback.settings, LocalDateTime.now(), previous)
            val changed = previous?.color != next.color
            if (changed || colors == null) {
                colors = WallpaperColors(Color.valueOf(next.color), null, null)
            }
            if (next != previous) {
                published = next
                if (!preview) colorPrefs.edit {
                    putInt("color", next.color)
                    putBoolean("dynamic", next.dynamic)
                }
            }
            return changed
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            preview = isPreview
            profiles.advance()?.let { applySettings(it) }
            if (!preview && colorPrefs.contains("color")) {
                published = AndroidPalette.Sample(
                    colorPrefs.getInt("color", VistaSettings.DEFAULT_COLOR),
                    colorPrefs.getBoolean("dynamic", false)
                )
            }
            prefs.registerOnSharedPreferenceChangeListener(listener)
            setTouchEventsEnabled(playback.settings.autoScroll)
        }

        override fun onVisibilityChanged(visible: Boolean) {
            this.visible = visible
            updatePlayback()
        }

        override fun onSurfaceCreated(holder: SurfaceHolder) {
            renderer?.release()
            renderer = WallpaperRenderer(holder)
            updatePlayback()
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            // An offset can arrive before the first layout. Keep it through surface
            // creation and reproject it after a rotation, without panning across the resize.
            if (width == surfaceWidth && height == surfaceHeight) return
            renderer?.pause()
            surfaceWidth = width
            surfaceHeight = height
            updateNativePan(resized = true)
            requestFrame()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder) {
            // Android can request a one-off first frame before the engine becomes visible.
            if (!running && profiles.book().schedule.enabled) {
                applySettings(profiles.advance() ?: VistaSettings.load(this@VistaWallpaper))
            }
            cancelFrame()
            drawFrame(System.nanoTime(), required = true)
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) = releaseSurface()

        private fun releaseSurface() {
            val worker = renderer
            renderer = null
            surfaceWidth = 0
            surfaceHeight = 0
            updatePlayback()
            worker?.release()
        }

        override fun onDestroy() {
            prefs.unregisterOnSharedPreferenceChangeListener(listener)
            handler.removeCallbacks(reloadSettings)
            releaseSurface()
            super.onDestroy()
        }

        private fun updatePlayback() {
            cancelFrame()
            renderer?.pause()
            checkSchedule.run()
            playback.setActive(running)
            scheduleColors()
            if (running) requestFrame() else motion.snap(motion.target)
        }

        private fun cancelFrame() {
            if (framePending) displayFrames.removeFrameCallback(frame)
            framePending = false
        }

        // A burst of launcher offsets should promote a delayed frame only once.
        private fun requestFrame(delay: Long = 0, tick: Long = 0L) {
            if (!running) return
            if (framePending) {
                if (delay > 0) return
                if (!delayedFrame) {
                    earliestTick = 0L // Reuse the pending callback at the next vsync.
                    return
                }
                cancelFrame()
            }
            earliestTick = tick
            delayedFrame = delay > 0
            framePending = true
            if (delayedFrame) displayFrames.postFrameCallbackDelayed(frame, delay)
            else displayFrames.postFrameCallback(frame)
        }

        private fun moveCamera(position: Float) {
            if (!running) {
                motion.snap(position)
            } else if (position != motion.target) {
                motion.aim(position)
                requestFrame()
            }
        }

        private fun drawFrame(nanos: Long, required: Boolean = false) {
            val worker = renderer ?: return
            val retry = worker.retryDelayMs
            if (!required && retry > 0L) return requestFrame(retry)
            // Keep the input filter and animation clock on display time, even
            // when a busy surface makes the renderer skip intermediate frames.
            val panning = motion.moving
            val pan = motion.advance(nanos, playback.pacing.periodMs)
            val snapshot = playback.frame(pan, nanos, panning = panning)
            if (required) worker.redraw(snapshot) else worker.submit(snapshot)
            if (motion.moving) requestFrame()
            else requestFrame(playback.delayMs(nanos), playback.fastTickAfter(nanos))
        }

        override fun onOffsetsChanged(
            xOffset: Float, yOffset: Float, xOffsetStep: Float, yOffsetStep: Float,
            xPixelOffset: Int, yPixelOffset: Int,
        ) {
            if (!xOffset.isFinite() || preview) return
            pageOffset = xOffset
            pageStep = xOffsetStep
            updateNativePan(resized = false)
        }

        private fun updateNativePan(resized: Boolean) {
            if (surfaceWidth <= 0 || surfaceHeight <= 0) return
            nativePan = pagePan(pageOffset, pageStep, surfaceWidth, surfaceHeight)
            if (playback.settings.autoScroll) return
            if (resized) motion.snap(nativePan) else moveCamera(nativePan)
        }

        override fun onTouchEvent(event: MotionEvent) {
            if (playback.settings.autoScroll && surfaceWidth > 0 && surfaceHeight > 0) {
                val distance = maxOf(surfaceWidth.toFloat(), travelPixels(surfaceWidth, surfaceHeight))
                swipe.handle(event, distance, manualPan) {
                    manualPan = it
                    moveCamera(it)
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun defaultDisplay(context: Context): Display? =
    context.getSystemService(WindowManager::class.java)?.defaultDisplay
