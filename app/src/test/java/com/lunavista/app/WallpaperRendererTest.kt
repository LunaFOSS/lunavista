package com.lunavista.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.SurfaceTexture
import android.view.Surface
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSurfaceView

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WallpaperRendererTest {
    private val frame = SceneFrame(VistaSettings(scene = SceneKind.FOREST, snow = .6f),
        LocalDateTime.of(2026, 1, 13, 9, 20), 4.0, .96, .5f)

    // Use a real native bitmap as the buffer with a controllable lock and post.
    private class Holder : ShadowSurfaceView.FakeSurfaceHolder(), AutoCloseable {
        private val texture = SurfaceTexture(false)
        // Native graphics has no display-backed producer in Robolectric.
        private val target = object : Surface(texture) {
            private var valid = true
            override fun isValid() = valid
            override fun release() {
                valid = false
                super.release()
            }
        }
        val bitmap = Bitmap.createBitmap(180, 396, Bitmap.Config.ARGB_8888)
        val started = CountDownLatch(1)
        val posted = CountDownLatch(1)
        var beforeLock: () -> Unit = {}
        var beforePost: () -> Unit = {}
        var locks = 0
        var posts = 0
        var drawingThread: Thread? = null

        override fun getSurface() = target
        override fun lockHardwareCanvas(): Canvas {
            drawingThread = Thread.currentThread()
            locks++
            started.countDown()
            beforeLock()
            return Canvas(bitmap)
        }

        override fun unlockCanvasAndPost(canvas: Canvas) {
            beforePost()
            posts++
            posted.countDown()
        }

        override fun close() {
            target.release()
            texture.release()
        }
    }

    @Test fun inputDuringBufferAcquisitionReplacesTheFrameBeforeDrawing() {
        Holder().use { holder ->
            val buffer = CountDownLatch(1)
            holder.beforeLock = { buffer.await(5, TimeUnit.SECONDS) }
            val worker = WallpaperRenderer(holder)
            val latest = frame.copy(pan = .8f, elapsed = 6.5)
            try {
                worker.submit(frame)
                assertTrue(holder.started.await(5, TimeUnit.SECONDS))
                assertNotSame(Thread.currentThread(), holder.drawingThread)
                repeat(50) { worker.submit(frame.copy(pan = it / 100f)) }
                worker.submit(latest)
                buffer.countDown()
                assertTrue(holder.posted.await(5, TimeUnit.SECONDS))
            } finally {
                buffer.countDown()
                worker.release()
            }
            assertEquals(1, holder.locks)
            assertEquals(1, holder.posts)
            val expected = Bitmap.createBitmap(180, 396, Bitmap.Config.ARGB_8888)
            latest.draw(VistaScene(), Canvas(expected))
            assertTrue(expected.sameAs(holder.bitmap))
        }
    }

    @Test fun surfaceReleaseDrainsInFlightAccessAndDiscardsPendingWork() {
        Holder().use { holder ->
            val posting = CountDownLatch(1)
            val finish = CountDownLatch(1)
            holder.beforePost = {
                posting.countDown()
                finish.await(5, TimeUnit.SECONDS)
            }
            val worker = WallpaperRenderer(holder)
            try {
                worker.submit(frame)
                assertTrue(posting.await(5, TimeUnit.SECONDS))
                worker.submit(frame.copy(pan = .7f))
                worker.pause()
                finish.countDown()
                worker.release()
                assertEquals(1, holder.posts)
                assertTrue(holder.surface.isValid)
                worker.submit(frame)
                worker.redraw(frame)
                assertEquals(1, holder.locks)
            } finally {
                finish.countDown()
                worker.release()
            }
        }
    }

    @Test fun mandatoryRedrawBypassesBackoffAfterAnUnavailableBuffer() {
        Holder().use { holder ->
            val worker = WallpaperRenderer(holder)
            try {
                holder.beforeLock = { throw IllegalStateException("resizing") }
                worker.redraw(frame)
                assertEquals(0, holder.posts)
                assertTrue(worker.retryDelayMs in 1L..250L)
                holder.beforeLock = {}
                holder.beforePost = { throw IllegalStateException("surface detached") }
                worker.redraw(frame)
                assertEquals(0, holder.posts)
                assertTrue(worker.retryDelayMs in 1L..250L)
                holder.beforePost = {}
                worker.redraw(frame)
                assertEquals(1, holder.posts)
                assertEquals(0L, worker.retryDelayMs)
            } finally {
                worker.release()
            }
        }
    }

    @Test fun enginePostsBeforeVisibilityAndRecreatesTheWorkerForAReusedHolder() {
        val service = Robolectric.buildService(VistaWallpaper::class.java).create()
        val engine = service.get().onCreateEngine()
        Holder().use { holder ->
            try {
                engine.onSurfaceCreated(holder)
                engine.onSurfaceChanged(holder, 0, 180, 396)
                engine.onSurfaceRedrawNeeded(holder)
                assertEquals(1, holder.posts)
                val old = holder.drawingThread
                assertNotSame(Thread.currentThread(), old)
                engine.onSurfaceDestroyed(holder)
                engine.onSurfaceRedrawNeeded(holder)
                assertEquals(1, holder.posts)
                engine.onSurfaceCreated(holder)
                engine.onSurfaceChanged(holder, 0, 180, 396)
                engine.onSurfaceRedrawNeeded(holder)
                assertEquals(2, holder.posts)
                assertNotSame(old, holder.drawingThread)
                engine.onSurfaceDestroyed(holder)
            } finally {
                engine.onDestroy()
                service.destroy()
            }
        }
    }
}
