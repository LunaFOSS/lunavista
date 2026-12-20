package com.lunavista.app

import android.view.MotionEvent
import kotlin.math.abs

/** Direct panning for the preview and launchers that omit wallpaper offsets. */
internal class VistaSwipe(private val slop: Float) {
    private var x = 0f
    private var y = 0f
    private var origin = 0f
    private var dragging = false
    private var cancelled = false
    var tap = false
        private set

    fun handle(event: MotionEvent, width: Float, pan: Float, move: (Float) -> Unit) {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelled = false
                x = event.x
                y = event.y
                origin = pan
                dragging = false
                tap = true
            }
            MotionEvent.ACTION_MOVE, MotionEvent.ACTION_UP -> {
                if (cancelled) return
                val dx = x - event.x
                if (abs(dx) > slop || abs(y - event.y) > slop) tap = false
                if (abs(dx) > slop && abs(dx) > abs(y - event.y)) dragging = true
                if (dragging && width > 0) move((origin + dx / width).coerceIn(0f, 1f))
            }
            MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                cancelled = true
                dragging = false
                tap = false
            }
        }
    }
}
