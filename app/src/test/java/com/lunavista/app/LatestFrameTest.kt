package com.lunavista.app

import java.util.ArrayDeque
import org.junit.Assert.*
import org.junit.Test

class LatestFrameTest {
    private val jobs = ArrayDeque<Runnable>()
    private val drawn = mutableListOf<Int>()

    @Test fun rapidUpdatesQueueOneCallbackAndDrawOnlyTheLatestSnapshot() {
        val frames = LatestFrame<Int>({ jobs.add(it) }) { drawn.add(it) }
        repeat(100) { frames.submit(it) }
        assertTrue(drawn.isEmpty())
        assertEquals(1, jobs.size)
        jobs.remove().run()
        assertEquals(listOf(99), drawn)
        assertTrue(jobs.isEmpty())
    }

    @Test fun clearDropsPendingWorkAndAllowsImmediateResumption() {
        val frames = LatestFrame<Int>({ jobs.add(it) }) { drawn.add(it) }
        frames.submit(1)
        frames.clear()
        while (jobs.isNotEmpty()) jobs.remove().run()
        assertTrue(drawn.isEmpty())

        frames.submit(2)
        frames.clear()
        frames.submit(3)
        frames.submit(4)
        assertEquals(1, jobs.size)
        while (jobs.isNotEmpty()) jobs.remove().run()
        assertEquals(listOf(4), drawn)
    }

    @Test fun updatesDuringRenderingCoalesceIntoOneLaterFrame() {
        lateinit var frames: LatestFrame<Int>
        frames = LatestFrame({ jobs.add(it) }) { value ->
            drawn.add(value)
            if (value == 1) {
                frames.submit(2)
                frames.submit(3)
            }
        }
        frames.submit(1)
        jobs.remove().run()
        assertEquals(listOf(1), drawn)
        assertEquals(1, jobs.size)
        jobs.remove().run()
        assertEquals(listOf(1, 3), drawn)
        assertTrue(jobs.isEmpty())
    }
}
