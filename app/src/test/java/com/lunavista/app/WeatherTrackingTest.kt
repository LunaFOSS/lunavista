package com.lunavista.app

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.ArrayDeque

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WeatherTrackingTest {
    private val prefs = WeatherFeed.prefs(ApplicationProvider.getApplicationContext<Context>())
    private val main = shadowOf(Looper.getMainLooper())
    private val jobs = ArrayDeque<Runnable>()
    private var now = 1_800_000_000_000L
    private val requests = mutableListOf<WeatherSite>()
    private val client = WeatherClient({ jobs.add(it) }, { now }) {
        requests.add(it)
        """{"current":{"cloud_cover":65,"wind_speed_10m":7,"rain":0,"snowfall":0,"weather_code":2}}"""
    }
    private val home = requireNotNull(WeatherSite.rounded(10.247, -31.709, WeatherPrecision.NEIGHBORHOOD))
    private val away = requireNotNull(WeatherSite.rounded(-41.258, 174.774, home.precision))

    private fun finish() {
        main.idle()
        while (jobs.isNotEmpty()) jobs.remove().run()
        main.idle()
    }

    @Test fun fixedAreaRefreshDoesNotRequestDeviceLocation() {
        client.configure(prefs, home)
        finish()
        assertFalse(client.snapshot(prefs).following)
        var lookups = 0
        client.refresh(prefs, force = true) {
            lookups++
            WeatherLocation.Found(away)
        }
        finish()
        assertEquals(0, lookups)
        assertEquals(2, requests.size)
        for (site in requests) {
            assertEquals(home.latitude, site.latitude)
            assertEquals(home.longitude, site.longitude)
            assertEquals(home.precision, site.precision)
        }
    }

    @Test fun eachPrecisionSurvivesSavingAndReachesTheWeatherProvider() {
        for ((precision, degrees) in listOf(
            WeatherPrecision.REGION to "35",
            WeatherPrecision.TOWN to "35.2",
            WeatherPrecision.NEIGHBORHOOD to "35.24",
            WeatherPrecision.BLOCK to "35.239",
            WeatherPrecision.FULL to "35.23876124"
        )) {
            val site = requireNotNull(WeatherSite.rounded(35.23876124, -35.23876124, precision))
            client.configure(prefs, site)
            finish()
            for (value in listOf(client.snapshot(prefs).site!!, requests.last())) {
                assertEquals(precision, value.precision)
                assertEquals(degrees, value.latitude)
                assertEquals("-$degrees", value.longitude)
            }
            if (precision != WeatherPrecision.FULL) assertFalse(prefs.all.toString().contains("35.23876124"))
        }
    }

    @Test fun hourlyLookupIsSharedAndRefreshCanRequestAnotherFixImmediately() {
        client.configure(prefs, home, follow = true)
        finish()
        assertTrue(client.snapshot(prefs).following)
        val pending = CompletableDeferred<WeatherLocation>()
        val lookups = mutableListOf<WeatherPrecision>()
        val locate: suspend (WeatherPrecision) -> WeatherLocation = {
            lookups.add(it)
            pending.await()
        }
        now += 3_599_999L
        client.refresh(prefs, locate = locate)
        finish()
        assertTrue(lookups.isEmpty())
        now++
        repeat(3) { client.refresh(prefs, locate = locate) }
        finish()
        assertEquals(listOf(home.precision), lookups)
        assertEquals(1, requests.size)
        assertTrue(client.snapshot(prefs).refreshing)
        pending.complete(WeatherLocation.Found(away))
        finish()
        assertEquals(away.latitude, client.snapshot(prefs).site!!.latitude)
        client.refresh(prefs, force = true, locate = locate)
        finish()
        assertEquals(listOf(home.precision, home.precision), lookups)
        assertEquals(listOf(home.latitude, away.latitude, away.latitude), requests.map { it.latitude })
    }

    @Test fun locationFailureKeepsSavedAreaAndClearsWarningOnRecovery() {
        client.configure(prefs, home, follow = true)
        finish()
        for (problem in WeatherLocation.Problem.entries) {
            client.refresh(prefs, force = true) { problem }
            finish()
            assertEquals(problem, client.snapshot(prefs).locationProblem)
            assertNotNull(client.snapshot(prefs).reading)
            assertEquals(home.latitude, requests.last().latitude)
        }
        assertEquals(1 + WeatherLocation.Problem.entries.size, requests.size)
        client.refresh(prefs, force = true) { WeatherLocation.Found(away) }
        finish()
        assertNull(client.snapshot(prefs).locationProblem)
        assertEquals(away.latitude, requests.last().latitude)
    }

    @Test fun replacingOrClearingAnAreaRejectsLateFixesBeforeAnyTransmission() {
        val fixed = WeatherSite.rounded(0.0, 0.0)!!
        for (replacement in listOf(fixed, null)) {
            client.configure(prefs, home, follow = true)
            finish()
            val pending = CompletableDeferred<WeatherLocation>()
            client.refresh(prefs, force = true) { pending.await() }
            main.idle()
            assertTrue(client.snapshot(prefs).refreshing)
            client.configure(prefs, replacement)
            pending.complete(WeatherLocation.Found(away))
            finish()
            assertFalse(client.snapshot(prefs).following)
            assertEquals(replacement?.latitude, client.snapshot(prefs).site?.latitude)
        }
        assertEquals(listOf(home.latitude, fixed.latitude, home.latitude), requests.map { it.latitude })
        assertTrue(prefs.all.isEmpty())
    }

    @Test fun stoppingInFlightKeepsTheExistingAreaAndForecastWithoutAnotherLookup() {
        client.configure(prefs, home, follow = true)
        finish()
        val waiting = CompletableDeferred<WeatherLocation>()
        client.refresh(prefs, force = true) { waiting.await() }
        main.idle()
        client.stopFollowing(prefs)
        waiting.complete(WeatherLocation.Found(away))
        finish()
        val fixed = client.snapshot(prefs)
        assertFalse(fixed.refreshing)
        assertFalse(fixed.following)
        assertNotNull(fixed.reading)
        assertEquals(home.latitude, fixed.site!!.latitude)
        assertEquals(1, requests.size)
        now += 3_600_000
        client.refresh(prefs) { throw AssertionError("Unexpected location access") }
        finish()
        assertEquals(home.latitude, requests.last().latitude)
        assertEquals(2, requests.size)
    }

    @Test fun savedPrecisionAppliesToNewFixesAndOtherAreasLoseCachedConditions() {
        client.configure(prefs, home, follow = true)
        finish()
        client.refresh(prefs, force = true) {
            WeatherLocation.Found(WeatherSite.rounded(35.23876124, -35.23876124, WeatherPrecision.FULL)!!)
        }
        main.idle()
        assertNull(client.snapshot(prefs).reading)
        assertEquals("35.24", prefs.getString("latitude", null))
        assertFalse(prefs.all.toString().contains("35.23876124"))
        finish()
        assertEquals("-35.24", requests.last().longitude)
        assertNotNull(client.snapshot(prefs).reading)
    }
}
