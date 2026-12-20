package com.lunavista.app

import android.graphics.Canvas
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.SurfaceHolder
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executor

/**
 * Each live surface has a worker that owns its mutable drawing state.
 * Android owns the holder and the engine thread controls the worker's lifetime.
 */
internal class WallpaperRenderer(private val holder: SurfaceHolder) {
    private val thread = HandlerThread("Vista wallpaper").apply { start() }
    private val handler = Handler(thread.looper)
    private val executor = Executor { check(handler.post(it)) }
    private val scene by lazy(LazyThreadSafetyMode.NONE) { VistaScene() }
    private val surfaceAccess = Any()
    private val queue = LatestFrame<SceneFrame>(executor::execute) {
        draw(it, required = false)
    }
    @Volatile private var released = false
    @Volatile private var retryAt = 0L

    val retryDelayMs: Long
        get() {
            val deadline = retryAt
            if (deadline == 0L) return 0L
            return ((deadline - System.nanoTime() + 999_999L) / 1_000_000L).coerceAtLeast(0L)
        }

    private fun deferRetry() {
        // Avoid retrying every vsync while Android cannot accept another buffer.
        retryAt = System.nanoTime() + 250_000_000L
    }

    fun submit(frame: SceneFrame) {
        if (!released) queue.submit(frame)
    }

    fun pause() = queue.clear()

    // WallpaperService reports finishDrawing when onSurfaceRedrawNeeded
    // returns. Only that mandatory first/resize frame needs a synchronous post.
    fun redraw(frame: SceneFrame) {
        if (released) return
        pause()
        CompletableFuture.runAsync({ draw(frame, required = true) }, executor).join()
    }

    fun release() {
        if (released) return
        released = true
        queue.clear()
        // surfaceDestroyed must wait for active holder access. The worker must never
        // block on the engine while it holds this lock.
        synchronized(surfaceAccess) { thread.quitSafely() }
    }

    private fun draw(frame: SceneFrame, required: Boolean) {
        synchronized(surfaceAccess) {
            if (released || (!required && retryDelayMs > 0)) return
            val canvas = lock() ?: return deferRetry()
            try {
                val latest = if (required) frame else queue.newest(frame)
                latest.draw(scene, canvas)
            } finally {
                if (post(canvas)) retryAt = 0L else deferRetry()
            }
        }
    }

    private fun lock(): Canvas? = try {
        if (!holder.surface.isValid) null else try {
            holder.lockHardwareCanvas()
        } catch (_: UnsupportedOperationException) {
            holder.lockCanvas()
        }
    } catch (_: IllegalStateException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: Surface.OutOfResourcesException) {
        null
    }

    private fun post(canvas: Canvas): Boolean = try {
        holder.unlockCanvasAndPost(canvas)
        true
    } catch (_: IllegalStateException) {
        false
    } catch (_: IllegalArgumentException) {
        false
    }
}
