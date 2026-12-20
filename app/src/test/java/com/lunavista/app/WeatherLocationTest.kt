package com.lunavista.app

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.app.Application
import android.location.Location
import android.location.LocationManager
import android.location.LocationManager.FUSED_PROVIDER
import android.location.LocationManager.GPS_PROVIDER
import android.location.LocationManager.NETWORK_PROVIDER
import android.location.LocationManager.PASSIVE_PROVIDER
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 29, 35])
class WeatherLocationTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = shadowOf(requireNotNull(context.getSystemService(LocationManager::class.java)))
    private val main = shadowOf(Looper.getMainLooper())

    private fun start(precision: WeatherPrecision = WeatherPrecision.TOWN, background: Boolean = false) =
        CoroutineScope(Dispatchers.Main.immediate).async { locateWeather(context, precision, background) }

    private fun assertNoRequests() {
        for (provider in context.getSystemService(LocationManager::class.java)!!.allProviders) {
            assertTrue(provider, manager.getLocationRequests(provider).isEmpty())
        }
    }

    private fun fix() = Location(NETWORK_PROVIDER).apply {
        latitude = 51.5074
        longitude = -0.1278
        accuracy = 1500f
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        time = System.currentTimeMillis()
    }

    private fun approximateProviders() {
        shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION)
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION)
        manager.setLocationEnabled(true)
        for (provider in listOf(FUSED_PROVIDER, NETWORK_PROVIDER, GPS_PROVIDER, PASSIVE_PROVIDER)) {
            manager.setProviderEnabled(provider, true)
        }
        main.idleFor(11, TimeUnit.MINUTES)
    }

    private fun cache(source: String, ageMillis: Long, lat: Double) {
        manager.simulateLocation(fix().apply {
            provider = source
            latitude = lat
            elapsedRealtimeNanos -= TimeUnit.MILLISECONDS.toNanos(ageMillis)
        })
    }

    @Test @Config(sdk = [35])
    fun approximateUsesNewestValidFixAcrossProviders() {
        approximateProviders()
        cache(FUSED_PROVIDER, 300_000, 10.0)
        cache(GPS_PROVIDER, 120_000, 35.2387)
        cache(NETWORK_PROVIDER, 60_000, 91.0)
        cache(PASSIVE_PROVIDER, -1_000, 20.0)
        val lookup = start()
        main.idle()
        assertTrue(lookup.isCompleted)
        val result = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("35.2", result.site.latitude)
        assertEquals(120_000L, result.recentAgeMillis ?: -1L)
        assertNoRequests()
        assertTrue(WeatherFeed.prefs(context).all.isEmpty())
    }

    @Test @Config(sdk = [35])
    fun passiveFixExpiresAtTenMinutesAndFusedCanAnswerWhenNetworkIsSilent() {
        approximateProviders()
        cache(PASSIVE_PROVIDER, 599_999, 10.0)
        val recent = start()
        main.idle()
        assertTrue(recent.isCompleted)
        val cached = runBlocking { recent.await() } as WeatherLocation.Found
        assertEquals(599_999L, cached.recentAgeMillis ?: -1L)
        assertNoRequests()

        main.idleFor(1, TimeUnit.MILLISECONDS)
        val lookup = start()
        assertFalse(lookup.isCompleted)
        assertTrue(manager.getLocationRequests(NETWORK_PROVIDER).isNotEmpty())
        assertTrue(manager.getLocationRequests(FUSED_PROVIDER).isNotEmpty())
        manager.simulateLocation(fix().apply { provider = FUSED_PROVIDER })
        main.idle()
        assertTrue(lookup.isCompleted)
        val fresh = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("51.5", fresh.site.latitude)
        assertNull(fresh.recentAgeMillis)
        assertNoRequests()
    }

    @Test @Config(sdk = [35])
    fun approximateRequiresAMonotonicTimestampButAcceptsZeroAge() {
        approximateProviders()
        manager.simulateLocation(fix().apply { elapsedRealtimeNanos = 0L })
        val lookup = start()
        assertFalse(lookup.isCompleted)
        manager.simulateLocation(fix())
        main.idle()
        assertTrue(lookup.isCompleted)
        val next = start()
        main.idle()
        assertTrue(next.isCompleted)
        val cached = runBlocking { next.await() } as WeatherLocation.Found
        assertEquals(0L, cached.recentAgeMillis ?: -1L)
        assertNoRequests()
    }

    @Test @Config(sdk = [35])
    fun passiveEstimateArrivingDuringTheRequestIsAvailableAtTimeout() {
        approximateProviders()
        val lookup = start()
        assertFalse(lookup.isCompleted)
        cache(PASSIVE_PROVIDER, 60_000, 35.23)
        main.idleFor(31, TimeUnit.SECONDS)
        assertTrue(lookup.isCompleted)
        val result = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("35.2", result.site.latitude)
        assertTrue(result.recentAgeMillis!! in 60_000L..91_000L)
        assertNoRequests()
    }

    @Test @Config(sdk = [35])
    fun recentEstimateStillRequiresBackgroundGrantAndDeviceLocation() {
        approximateProviders()
        cache(NETWORK_PROVIDER, 120_000, 51.51)
        shadowOf(context).denyPermissions(ACCESS_BACKGROUND_LOCATION)
        val denied = start(background = true)
        assertTrue(denied.isCompleted)
        assertEquals(WeatherLocation.Problem.PERMISSION, runBlocking { denied.await() })
        shadowOf(context).grantPermissions(ACCESS_BACKGROUND_LOCATION)
        val allowed = start(background = true)
        assertTrue(allowed.isCompleted)
        assertEquals("51.5", (runBlocking { allowed.await() } as WeatherLocation.Found).site.latitude)
        manager.setLocationEnabled(false)
        val disabled = start(background = true)
        assertTrue(disabled.isCompleted)
        assertEquals(WeatherLocation.Problem.DISABLED, runBlocking { disabled.await() })
        assertNoRequests()
    }

    @Test @Config(sdk = [35])
    fun preciseResultIsDiscardedWhenAccessChangesToApproximateMidLookup() {
        approximateProviders()
        shadowOf(context).grantPermissions(ACCESS_FINE_LOCATION)
        val lookup = start(WeatherPrecision.FULL)
        shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION)
        manager.simulateLocation(fix().apply { provider = GPS_PROVIDER; accuracy = 5f })
        main.idle()
        assertTrue(lookup.isCompleted)
        assertEquals(WeatherLocation.Problem.UNAVAILABLE, runBlocking { lookup.await() })
        assertNoRequests()
    }

    @Test @Config(sdk = [35])
    fun preciseTownLookupDoesNotReuseAnOldApproximateFix() {
        approximateProviders()
        cache(NETWORK_PROVIDER, 120_000, 10.0)
        shadowOf(context).grantPermissions(ACCESS_FINE_LOCATION)
        val lookup = start()
        main.idle()
        assertFalse(lookup.isCompleted)
        manager.simulateLocation(fix().apply { provider = GPS_PROVIDER })
        main.idle()
        assertTrue(lookup.isCompleted)
        val fresh = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("51.5", fresh.site.latitude)
        assertNull(fresh.recentAgeMillis)
        assertNoRequests()
    }

    @Test fun noAccessDoesNotRegisterRequests() {
        shadowOf(context).denyPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        val lookup = start()
        assertTrue(lookup.isCompleted)
        assertEquals(WeatherLocation.Problem.PERMISSION, runBlocking { lookup.await() })
        assertNoRequests()
    }

    @Test fun approximateLocationAloneWorksAndReleasesAllProviders() {
        shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION)
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(NETWORK_PROVIDER, true)
        manager.setProviderEnabled(GPS_PROVIDER, true)
        val lookup = start()
        manager.simulateLocation(fix())
        main.idle()
        assertTrue(lookup.isCompleted)
        val result = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("51.5", result.site.latitude)
        assertEquals("-0.1", result.site.longitude)
        assertNoRequests()
        assertTrue(WeatherFeed.prefs(context).all.isEmpty())
    }

    @Test fun silentProvidersTimeOutAndDetach() {
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(NETWORK_PROVIDER, true)
        manager.setProviderEnabled(GPS_PROVIDER, true)
        val lookup = start()
        assertFalse(lookup.isCompleted)
        main.idleFor(31, TimeUnit.SECONDS)
        assertTrue(lookup.isCompleted)
        assertEquals(WeatherLocation.Problem.UNAVAILABLE, runBlocking { lookup.await() })
        assertNoRequests()
    }

    @Test fun permissionIsCheckedBeforeBackgroundAccessAndAgainOnDelivery() {
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(NETWORK_PROVIDER, true)
        if (Build.VERSION.SDK_INT >= 29) {
            shadowOf(context).denyPermissions(ACCESS_BACKGROUND_LOCATION)
            val denied = start(background = true)
            assertTrue(denied.isCompleted)
            assertEquals(WeatherLocation.Problem.PERMISSION, runBlocking { denied.await() })
            assertNoRequests()
            shadowOf(context).grantPermissions(ACCESS_BACKGROUND_LOCATION)
        }
        val active = start(background = true)
        assertFalse(active.isCompleted)
        if (Build.VERSION.SDK_INT >= 29) shadowOf(context).denyPermissions(ACCESS_BACKGROUND_LOCATION)
        else shadowOf(context).denyPermissions(ACCESS_FINE_LOCATION, ACCESS_COARSE_LOCATION)
        manager.simulateLocation(fix())
        main.idle()
        assertTrue(active.isCompleted)
        assertEquals(WeatherLocation.Problem.PERMISSION, runBlocking { active.await() })
        assertNoRequests()
    }

    @Test fun finerGridWaitsForSatelliteFixWhenNetworkAccuracyIsPoor() {
        shadowOf(context).grantPermissions(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        manager.setLocationEnabled(true)
        manager.setProviderEnabled(NETWORK_PROVIDER, true)
        manager.setProviderEnabled(GPS_PROVIDER, true)
        val lookup = start(WeatherPrecision.BLOCK)
        manager.simulateLocation(fix())
        main.idle()
        assertFalse(lookup.isCompleted)
        manager.simulateLocation(fix().apply {
            provider = GPS_PROVIDER
            latitude = 51.51132
            accuracy = 6f
        })
        main.idle()
        assertTrue(lookup.isCompleted)
        val result = runBlocking { lookup.await() } as WeatherLocation.Found
        assertEquals("51.511", result.site.latitude)
        assertEquals("-0.128", result.site.longitude)
        assertNoRequests()
    }
}
