package com.lunavista.app

import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface

/** One worker and one scene per preview, including during geometry changes. */
internal class PreviewRenderer {
    private val thread = HandlerThread("Vista preview").apply { start() }
    private val handler = Handler(thread.looper)
    private val scene by lazy(LazyThreadSafetyMode.NONE) { VistaScene() }

    // Bind each queue to one immutable surface. An in-flight lock may complete
    // after a resize, but cannot consume the replacement surface's first frame.
    inner class Output(private val texture: SurfaceTexture, private val surface: Surface = Surface(texture)) {
        private val queue = LatestFrame<SceneFrame>({ handler.post(it) }, render = ::render)

        private fun render(frame: SceneFrame) { draw(surface, queue, frame) }
        fun submit(frame: SceneFrame) = queue.submit(frame)
        fun pause() = queue.clear()

        // SurfaceTextureListener returns false. Release in order after any
        // outstanding draw, without joining the worker on the UI thread.
        fun release() {
            pause()
            handler.post {
                surface.release()
                texture.release()
            }
        }
    }

    // ViewGroup detaches its children first. Drain their pending releases.
    fun release() { thread.quitSafely() }

    private fun draw(surface: Surface, queue: LatestFrame<SceneFrame>, frame: SceneFrame) {
        if (!surface.isValid) return
        val canvas: Canvas = try {
            try {
                surface.lockHardwareCanvas()
            } catch (_: UnsupportedOperationException) {
                surface.lockCanvas(null)
            }
        } catch (_: IllegalArgumentException) {
            return
        } catch (_: IllegalStateException) {
            return
        } catch (_: Surface.OutOfResourcesException) {
            return
        }
        try {
            queue.newest(frame).draw(scene, canvas)
        } finally {
            try {
                surface.unlockCanvasAndPost(canvas)
            } catch (_: IllegalArgumentException) {
                // A resized surface may reject its last old-size buffer.
            } catch (_: IllegalStateException) {
                // The window has already detached.
            }
        }
    }
}
