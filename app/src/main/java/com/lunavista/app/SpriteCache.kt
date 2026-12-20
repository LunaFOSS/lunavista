package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Shader
import android.graphics.Paint
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave
import java.util.IdentityHashMap
import kotlin.math.ceil

/** A piece of artwork in its own coordinates. Its position in the panorama,
 * scale, reflection, and wind transforms belong to the caller. */
internal class Sprite(left: Float, top: Float, right: Float, bottom: Float, val maxPixels: Int = 524288,
                      val permanent: Boolean = false) {
    val bounds = RectF(left, top, right, bottom)
}

/** Each renderer shares one pixel budget across all scene layers and their reflections. */
internal class SpriteCache(private val pixelLimit: Int = 4 * 1024 * 1024) {
    internal class Entry(val bitmap: Bitmap, val canvas: Canvas, var revision: Int = -1) {
        var texture: Paint? = null
    }
    private val entries = IdentityHashMap<Sprite, Entry>()
    private val unavailable = IdentityHashMap<Sprite, Float>()
    private val filtered = Paint(Paint.FILTER_BITMAP_FLAG)
    private var revision = 0
    private var gradual = false
    private var refreshed = 0
    var scene: SceneKind? = null
        private set
    private var trees: TreeStyle? = null
    private var peaks: PeakStyle? = null
    private var width = 0f
    private var scrubbing = false
    private var panning = false
    var accelerated = false
        private set
    var scale = 1f
        private set
    var pixels = 0
        private set

    fun begin(s: VistaSettings, scale: Float, width: Float, scrubbing: Boolean, accelerated: Boolean,
              panning: Boolean = false) {
        refreshed = 0
        this.accelerated = accelerated
        this.scrubbing = scrubbing
        this.panning = panning
        if (this.scale == scale && this.width == width && scene == s.scene &&
            trees == s.art.trees && peaks == s.art.peaks) return
        // Posted frames may still reference these bitmaps. Let Android reclaim them safely.
        entries.clear()
        unavailable.clear()
        pixels = 0
        scene = s.scene
        trees = s.art.trees
        this.scale = scale
        this.width = width
        peaks = s.art.peaks
    }

    fun relight(gradual: Boolean = false) {
        revision++
        this.gradual = gradual
    }

    // A single automatic ten-second light step barely changes the palette.
    // Spread uploads across idle frames, keeping the graphics queue free for
    // swipes. Only defer one step. New art, edits and clock jumps stay immediate.
    private fun shouldRefresh(entry: Entry, permanent: Boolean): Boolean {
        if (entry.revision == revision || permanent && entry.revision >= 0) return false
        if (gradual && accelerated && entry.revision >= 0 && entry.revision == revision - 1 &&
            (panning || refreshed >= 384 * 1024)) {
            return false
        }
        refreshed += entry.bitmap.width * entry.bitmap.height
        return true
    }

    private fun allocate(sprite: Sprite, density: Float): Entry? {
        // Free space only shrinks until the next reset. Skip repeat requests
        // at a density that has already exceeded the budget.
        if (unavailable[sprite] == density) return null
        val bounds = sprite.bounds
        val w = ceil(bounds.width() * density).toInt()
        val h = ceil(bounds.height() * density).toInt()
        // Leave space for the small moving effects, which are drawn last.
        // One butterfly or snow sheet may replace hundreds of commands.
        val reserve = if (accelerated && pixelLimit >= 4 * 1024 * 1024 && w * h > 96 * 1024) 96 * 1024 else 0
        if (w !in 1..2048 || h !in 1..2048 || w * h > minOf(sprite.maxPixels, pixelLimit - pixels - reserve)) {
            unavailable[sprite] = density
            return null
        }
        val bitmap = createBitmap(w, h)
        val target = Canvas(bitmap).apply {
            scale(w / bounds.width(), h / bounds.height())
            translate(-bounds.left, -bounds.top)
        }
        pixels += w * h
        return Entry(bitmap, target).also { entries[sprite] = it }
    }

    // Density is a constant for each sprite and viewport. Changing the camera
    // or varying the size of an individual instance never resizes its bitmap.
    inline fun draw(c: Canvas, sprite: Sprite, density: Float, gpuOnly: Boolean = false,
                    drawArt: (Canvas) -> Unit) {
        if (gpuOnly && !accelerated) {
            drawArt(c)
            return
        }
        val entry = raster(sprite, density, drawArt)
        if (entry != null) c.drawBitmap(entry.bitmap, null, sprite.bounds, filtered)
        else drawArt(c)
    }

    inline fun raster(sprite: Sprite, density: Float, drawArt: (Canvas) -> Unit): Entry? {
        // Compact previews reuse small assets many times even during a slider edit.
        // Don't rebuild the larger portrait textures for a single slider sample.
        // Monochrome masks are lit by vertex colors at draw time, even while scrubbing.
        val transient = !sprite.permanent && scrubbing && scale > 1f
        val entry = entries[sprite] ?: if (transient) null else allocate(sprite, density)
        if (entry == null || (transient && entry.revision != revision)) return null
        if (shouldRefresh(entry, sprite.permanent)) {
            // New ARGB bitmaps are already transparent.
            if (entry.revision >= 0) entry.bitmap.eraseColor(0)
            entry.canvas.withSave { drawArt(entry.canvas) }
            entry.texture = null
            entry.revision = revision
        }
        return entry
    }

    fun texture(entry: Entry): Paint = entry.texture ?: Paint(Paint.FILTER_BITMAP_FLAG).apply {
        shader = BitmapShader(entry.bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        entry.texture = this
    }
}
