package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RenderNode
import java.io.File

/** Gradle excludes profiling and asset generation from the regular test suite. */
internal interface RenderTool

/** One page of a three-page launcher, starting at rest and following the camera spring at 120 Hz. */
internal fun homeSwipePositions(width: Int, height: Int, frames: Int): FloatArray {
    val motion = PanMotion()
    return FloatArray(frames) { i ->
        motion.aim(pagePan(.5f + .5f * (i + 1) / frames, .5f, width, height))
        motion.advance(1_000_000_000L + i * 8_333_333L, 1000f / 120)
    }
}

internal inline fun RenderNode.recordFrame(width: Int, height: Int, draw: (Canvas) -> Unit) {
    val canvas = beginRecording(width, height)
    try {
        draw(canvas)
    } finally {
        endRecording()
    }
}

internal fun Bitmap.export(name: String) {
    val file = File("build/previews/$name.png")
    file.parentFile?.mkdirs()
    file.outputStream().buffered().use { check(compress(Bitmap.CompressFormat.PNG, 100, it)) }
}
