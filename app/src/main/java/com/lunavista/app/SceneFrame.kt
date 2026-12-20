package com.lunavista.app

import android.graphics.Canvas
import java.time.LocalDateTime

/** Both workers receive absolute animation times so dropping a frame preserves motion. */
internal data class SceneFrame(
    val settings: VistaSettings,
    val now: LocalDateTime,
    val elapsed: Double,
    val windSeconds: Double,
    val pan: Float,
    val scrubbing: Boolean = false,
    val panning: Boolean = false
) {
    fun draw(scene: VistaScene, canvas: Canvas) =
        scene.drawAt(canvas, settings, now, elapsed, windSeconds, pan, scrubbing = scrubbing, panning = panning)
}

/** One queued callback consumes the latest input, keeping swipe and slider events from piling up. */
internal class LatestFrame<T : Any>(
    private val post: (Runnable) -> Unit,
    private val render: (T) -> Unit
) {
    private var queued = false
    private var pending: T? = null
    private val run = Runnable {
        val next = synchronized(this) {
            queued = false
            pending.also { pending = null }
        }
        next?.let(render)
    }

    fun submit(value: T) {
        synchronized(this) {
            pending = value
            if (queued) return
            queued = true
        }
        post(run)
    }

    fun clear() = synchronized(this) { pending = null }

    // A buffer lock can take longer than a display interval. Pick up any
    // fresher input before drawing, leaving its scheduled callback reusable.
    fun newest(original: T): T = synchronized(this) {
        val newer = pending ?: return original
        pending = null
        newer
    }
}
