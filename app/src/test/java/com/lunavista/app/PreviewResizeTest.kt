package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.os.Looper
import android.view.Surface
import android.view.TextureView
import android.view.View
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PreviewResizeTest {
    private var refreshes = 0
    private val views = PreviewTextures(RuntimeEnvironment.getApplication()) { refreshes++ }

    private fun resize(w: Int, h: Int): TextureView {
        views.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
        views.layout(0, 0, w, h)
        assertTrue(views.childCount in 1..2)
        val next = views.getChildAt(0) as TextureView
        assertEquals(w, next.width)
        assertEquals(h, next.height)
        assertEquals(1f, next.scaleX, 0f)
        assertEquals(1f, next.scaleY, 0f)
        assertEquals(0f, next.translationX, 0f)
        assertEquals(0f, next.translationY, 0f)
        assertEquals(View.VISIBLE, next.visibility)
        return next
    }

    // Drive the compositor callback manually. Robolectric has no window producer.
    private fun updated(view: TextureView) {
        val texture = SurfaceTexture(false)
        try {
            view.surfaceTextureListener!!.onSurfaceTextureUpdated(texture)
        } finally {
            texture.release()
        }
    }

    private fun assertCovers(view: TextureView, w: Int, h: Int) {
        assertEquals(w, view.width)
        assertEquals(h, view.height)
        assertEquals(View.VISIBLE, view.visibility)
        assertEquals(view.scaleX, view.scaleY, 0f)
        assertTrue(w * view.scaleX >= views.width - .01f)
        assertTrue(h * view.scaleY >= views.height - .01f)
        assertEquals(views.width * .5f, view.translationX + w * .5f, .01f)
        assertEquals(views.height * .5f, view.translationY + h * .5f, .01f)
    }

    @Test fun phoneAndWidePanelsKeepTheirNativeDimensionsAndResumeImmediately() {
        for ((w, h, fullW, fullH) in listOf(
            listOf(1280, 587, 1280, 2856), listOf(1304, 1184, 2856, 1280)
        )) {
            val panel = resize(w, h)
            updated(panel)
            shadowOf(Looper.getMainLooper()).idle()
            val full = resize(fullW, fullH)
            assertCovers(panel, w, h)
            assertSame(panel, views.getChildAt(1))
            updated(full)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(View.INVISIBLE, panel.visibility)
            val before = refreshes
            assertSame(panel, resize(w, h))
            assertEquals(before + 1, refreshes)
            assertEquals(1, views.childCount)
            assertNull(full.parent)
        }
    }

    @Test fun rapidReversalsAndUnrelatedResizesIgnoreOldFrameNotifications() {
        val panel = resize(1080, 495)
        updated(panel)
        val abandoned = resize(1080, 2280)
        assertSame(panel, resize(1080, 495))
        updated(abandoned)
        val full = resize(1080, 2340)
        updated(full)
        // Reverse before the posted removal runs.
        assertSame(panel, resize(1080, 495))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.VISIBLE, panel.visibility)
        val pending = resize(1080, 2340)
        val rotated = resize(964, 1024)
        updated(pending)
        shadowOf(Looper.getMainLooper()).idle()
        assertCovers(panel, 1080, 495)
        updated(rotated)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, views.childCount)
        assertNull(panel.parent)
        assertSame(rotated, views.getChildAt(0))
    }

    private class Target(texture: SurfaceTexture, w: Int, h: Int) : Surface(texture) {
        val locked = CountDownLatch(1)
        val proceed = CountDownLatch(1)
        val posted = CountDownLatch(1)
        val released = CountDownLatch(1)
        val image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        var drawingThread: Thread? = null

        override fun isValid() = released.count > 0
        override fun lockHardwareCanvas(): Canvas {
            drawingThread = Thread.currentThread()
            locked.countDown()
            proceed.await(5, TimeUnit.SECONDS)
            return Canvas(image)
        }
        override fun unlockCanvasAndPost(canvas: Canvas) = posted.countDown()
        override fun release() {
            super.release()
            released.countDown()
        }
    }

    @Test fun anOldLockCannotConsumeTheNewViewportOrItsLatestSettings() {
        val renderer = PreviewRenderer()
        val first = SurfaceTexture(false)
        val second = SurfaceTexture(false)
        val small = Target(first, 280, 128)
        val large = Target(second, 180, 396)
        val compact = renderer.Output(first, small)
        val expanded = renderer.Output(second, large)
        val frame = SceneFrame(VistaSettings(), LocalDateTime.of(2026, 1, 14, 12, 0), 4.0, .96, .5f)
        val latest = frame.copy(settings = VistaSettings(scene = SceneKind.BAMBOO, winterBamboo = true), pan = .8f)
        try {
            compact.submit(frame)
            assertTrue(small.locked.await(5, TimeUnit.SECONDS))
            compact.release()
            expanded.submit(frame)
            expanded.submit(latest)
            small.proceed.countDown()
            large.proceed.countDown()
            assertTrue(large.posted.await(5, TimeUnit.SECONDS))
            assertEquals(0L, small.posted.count)
            assertEquals(0L, small.released.count)
            assertSame(small.drawingThread, large.drawingThread)
            assertNotSame(Thread.currentThread(), large.drawingThread)
            val expected = Bitmap.createBitmap(180, 396, Bitmap.Config.ARGB_8888)
            latest.draw(VistaScene(), Canvas(expected))
            assertTrue(expected.sameAs(large.image))
        } finally {
            small.proceed.countDown()
            large.proceed.countDown()
            expanded.release()
            renderer.release()
        }
        assertTrue(large.released.await(5, TimeUnit.SECONDS))
    }
}
