package com.lunavista.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.IOException
import java.util.ArrayDeque
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherFeedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = WeatherFeed.prefs(context)
    private val site = requireNotNull(WeatherSite.parse("10.227", "-30,184"))
    private val next = requireNotNull(WeatherSite.parse("0", "0"))
    private val jobs = ArrayDeque<Runnable>()
    private var now = 1_800_000_000_000L
    private val mixed = """
        {"current":{"cloud_cover":65,"wind_speed_10m":27.5,"rain":0.3,
        "showers":0.2,"snowfall":0.25,"weather_code":45}}
    """.trimIndent()
    private var answer: (WeatherSite) -> String = { mixed }
    private val client = WeatherClient({ jobs.add(it) }, { now }) { answer(it) }

    @Test fun offByDefaultAndOnlyRoundedCoordinatesReachTheProvider() {
        val base = VistaSettings()
        assertNull(client.snapshot(prefs).site)
        assertNull(WeatherFeed.reading(context))
        client.refresh(prefs, force = true)
        assertTrue(jobs.isEmpty())
        prefs.edit().putString("latitude", "10.227").putString("longitude", "-30.184").apply()
        for (precision in listOf(null, "UNKNOWN")) {
            prefs.edit().putString("precision", precision).apply()
            client.refresh(prefs, force = true)
            assertTrue(jobs.isEmpty())
        }
        for (s in listOf("NaN", "", "90.01", "-91", "Infinity", "foo")) {
            assertNull(WeatherSite.parse(s, "0"))
        }
        assertNull(WeatherSite.parse("0", "-180.01"))
        assertNotNull(WeatherSite.parse("-90", "180"))
        answer = {
            assertEquals("10.2", it.latitude)
            assertEquals("-30.2", it.longitude)
            mixed
        }
        client.configure(prefs, site)
        assertEquals(site.latitude, client.snapshot(prefs).site?.latitude)
        assertFalse(prefs.all.toString().contains("10.227"))
        assertNull(client.snapshot(prefs).reading)
        client.refresh(prefs, force = true)
        assertEquals(1, jobs.size)
        jobs.remove().run()
        val updated = client.snapshot(prefs).reading!!.applyTo(base)
        assertEquals(base.copy(wind = .5f, clouds = .65f, rain = .5f, snow = .5f, fog = .85f), updated)
    }

    @Test fun failedRefreshRetainsGoodDataUntilItExpiresAndBacksOff() {
        client.configure(prefs, site)
        jobs.remove().run()
        now += 3_599_999
        client.refresh(prefs)
        assertTrue(jobs.isEmpty())
        now++
        answer = { throw IOException("offline") }
        client.refresh(prefs)
        jobs.remove().run()
        assertTrue(client.snapshot(prefs).failed)
        assertNotNull(client.snapshot(prefs).reading)
        client.refresh(prefs)
        assertTrue(jobs.isEmpty())
        answer = { """{"current":{"cloud_cover":-1}}""" }
        client.refresh(prefs, force = true)
        jobs.remove().run()
        assertNotNull(client.snapshot(prefs).reading)
        now += 5 * 3_600_000L
        assertNull(client.snapshot(prefs).reading)
    }

    @Test fun changedLocationAndOptOutRejectLateResults() {
        client.configure(prefs, site)
        answer = {
            client.configure(prefs, next)
            mixed
        }
        jobs.remove().run()
        assertEquals("0.0", client.snapshot(prefs).site!!.latitude)
        assertNull(client.snapshot(prefs).reading)
        answer = {
            client.configure(prefs, null)
            mixed
        }
        jobs.remove().run()
        assertNull(client.snapshot(prefs).site)
        assertTrue(prefs.all.isEmpty())
        assertTrue(jobs.isEmpty())
    }

    @Test fun disablingBeforeTheRequestStartsPreventsNetworkAccess() {
        answer = { throw AssertionError("Unexpected request") }
        client.configure(prefs, site)
        client.configure(prefs, null)
        jobs.remove().run()
        assertTrue(prefs.all.isEmpty())
    }
}
