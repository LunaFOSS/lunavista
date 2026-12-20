package com.lunavista.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.os.Handler
import android.os.Looper
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.TextureView
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.graphics.createBitmap

/** Settings preview backed by a texture worker or a cached software bitmap. */
class VistaPreview(context: Context) : FrameLayout(context) {
    private val playback = VistaPlayback(context) { display }
    private val displayFrames = Choreographer.getInstance()
    private val swipe = VistaSwipe(ViewConfiguration.get(context).scaledTouchSlop.toFloat())
    private var textures: PreviewTextures? = null
    private val renderer get() = textures?.output
    private var visible = false
    private var immediate = false
    private var softwareFrame: Bitmap? = null
    // Stop ambient work on pointer down, before Compose identifies the gesture.
    // Explicit edits still render while a slider is held.
    internal var controlsPressed = false
        set(value) {
            if (field == value) return
            field = value
            if (value) cancelFrames() else requestFrame()
        }

    // Hold the last frame through the drag and fling so the preview doesn't compete for GPU time.
    internal var scrolling = false
        set(value) {
            if (field == value) return
            field = value
            playback.holdAnimation(value)
            if (value) cancelFrames() else requestFrame()
        }

    private var earliestTick = 0L
    private val redraw: Choreographer.FrameCallback = Choreographer.FrameCallback { nanos ->
        val explicit = immediate
        immediate = false
        if (!visible || scrolling || (controlsPressed && !explicit)) return@FrameCallback
        if (!explicit && nanos < earliestTick) {
            waitForTick()
            return@FrameCallback
        }
        val worker = renderer
        if (worker != null) {
            worker.submit(playback.frame(pan, nanos, scrubbing = controlsPressed))
        } else {
            invalidate()
            if (isHardwareAccelerated) return@FrameCallback // the surface callback restarts animation
        }
        scheduleNext(nanos)
    }

    private fun waitForTick() = displayFrames.postFrameCallback(redraw)

    private fun scheduleNext(nanos: Long) {
        if (controlsPressed) return
        earliestTick = playback.fastTickAfter(nanos)
        displayFrames.postFrameCallbackDelayed(redraw, playback.delayMs(nanos))
    }

    private fun requestFrame() {
        if (!visible || scrolling || immediate) return
        immediate = true
        displayFrames.removeFrameCallback(redraw)
        displayFrames.postFrameCallback(redraw)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (isHardwareAccelerated && textures == null) {
            val layers = PreviewTextures(context, ::drawNow)
            textures = layers
            addView(layers, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
    }

    // Resizes and explicit edits need a frame even while a press holds ambient animation.
    private fun drawNow() {
        val worker = renderer ?: return
        if (!visible) return
        softwareFrame = null
        immediate = false
        displayFrames.removeFrameCallback(redraw)
        val nanos = System.nanoTime()
        worker.submit(playback.frame(pan, nanos, scrubbing = controlsPressed))
        if (!scrolling) scheduleNext(nanos)
    }

    var settings: VistaSettings
        get() = playback.settings
        set(value) {
            if (playback.settings == value) return
            playback.settings = value
            // Submit directly from AndroidView to avoid adding a frame of slider latency.
            if (!scrolling && renderer != null) drawNow() else requestFrame()
        }

    private var pan = 0.5f
        set(value) {
            val next = value.coerceIn(0f, 1f)
            if (field == next) return
            field = next
            requestFrame()
        }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        visible = isVisible
        playback.setActive(isVisible)
        if (isVisible) requestFrame() else stopDrawing()
    }

    private fun cancelFrames() {
        immediate = false
        displayFrames.removeFrameCallback(redraw)
        renderer?.pause()
    }

    private fun stopDrawing() {
        visible = false
        cancelFrames()
        playback.setActive(false)
    }

    override fun onDetachedFromWindow() {
        stopDrawing()
        softwareFrame = null
        super.onDetachedFromWindow()
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        // Avoid drawing a second scene on the UI thread while a hardware surface resizes.
        if ((textures != null && canvas.isHardwareAccelerated) || width == 0 || height == 0) return
        val cached = softwareFrame
        val resized = cached == null || cached.width != width || cached.height != height
        val bitmap = if (resized) createBitmap(width, height)
            .also { softwareFrame = it } else checkNotNull(cached)
        if (resized || !scrolling) playback.draw(Canvas(bitmap), pan, scrubbing = controlsPressed)
        canvas.drawBitmap(bitmap, 0f, 0f, null)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        swipe.handle(event, maxOf(width.toFloat(), travelPixels(width, height)), pan) {
            parent?.requestDisallowInterceptTouchEvent(true)
            pan = it
        }
        if (event.actionMasked == MotionEvent.ACTION_UP && swipe.tap) performClick()
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

/**
 * Resizing a TextureView stretches queued buffers. Keep each view at its native size
 * and center-crop the last frame while the worker draws a replacement underneath.
 */
internal class PreviewTextures @JvmOverloads constructor(
    context: Context,
    // Android layout tools construct the view with just a Context.
    private val drawNow: () -> Unit = {}
) : FrameLayout(context) {
    // These are physical canvas coordinates, including in right-to-left layouts.
    init { layoutDirection = LAYOUT_DIRECTION_LTR }
    private val main = Handler(Looper.getMainLooper())
    private var worker: PreviewRenderer? = null
    private var current: Layer? = null
    private var previous: Layer? = null
    val output get() = current?.output

    private inner class Layer(val w: Int, val h: Int) :
        TextureView(this@PreviewTextures.context), TextureView.SurfaceTextureListener {
        var output: PreviewRenderer.Output? = null
        var ready = false

        init { surfaceTextureListener = this }

        fun matches(width: Int, height: Int) = w == width && h == height

        fun cover(width: Int, height: Int) {
            val scale = maxOf(width.toFloat() / w, height.toFloat() / h)
            scaleX = scale
            scaleY = scale
            translationX = (width - w) * .5f
            translationY = (height - h) * .5f
            visibility = VISIBLE
        }

        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
            val renderer = worker ?: PreviewRenderer().also { worker = it }
            output = renderer.Output(texture)
            if (current === this) drawNow()
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit

        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) {
            if (ready || current !== this) return
            ready = true
            val old = previous ?: return
            // TextureView calls this from draw(). Change the hierarchy afterward.
            main.post {
                if (current !== this || previous !== old) return@post
                if (old.w <= w && old.h <= h) {
                    // Keep a paused compact image for an instant return.
                    old.visibility = INVISIBLE
                } else {
                    previous = null
                    removeView(old)
                }
            }
        }

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            ready = false
            val owner = output ?: return true
            output = null
            owner.release()
            return false
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w > 0 && h > 0 && current?.matches(w, h) != true) {
            val active = current
            active?.output?.pause()
            val old = previous
            if (old != null && old.matches(w, h)) {
                // A rapid reversal can return to this layer before its replacement draws.
                active?.let { removeViewInLayout(it) }
                current = old
                previous = null
                old.cover(w, h)
                drawNow()
            } else {
                if (active != null && active.ready) {
                    old?.let { removeViewInLayout(it) }
                    previous = active
                } else if (active != null) {
                    removeViewInLayout(active)
                }
                previous?.cover(w, h)
                val next = Layer(w, h)
                current = next
                addViewInLayout(next, 0, LayoutParams(w, h, Gravity.TOP or Gravity.START), true)
                next.measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            }
        }
    }

    override fun onDetachedFromWindow() {
        previous?.let { removeViewInLayout(it) }
        previous = null
        worker?.release()
        worker = null
        super.onDetachedFromWindow()
    }
}
