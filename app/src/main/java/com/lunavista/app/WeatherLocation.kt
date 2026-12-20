package com.lunavista.app

import android.Manifest.permission.ACCESS_BACKGROUND_LOCATION
import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal sealed interface WeatherLocation {
    data class Found(val site: WeatherSite, val recentAgeMillis: Long? = null) : WeatherLocation
    enum class Problem : WeatherLocation { PERMISSION, DISABLED, UNAVAILABLE }
}

internal fun Context.hasPreciseLocation() = checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED

internal fun Context.canLocateWeather(background: Boolean = false): Boolean {
    if (!hasPreciseLocation() && checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) return false
    return !background || Build.VERSION.SDK_INT < 29 || checkSelfPermission(ACCESS_BACKGROUND_LOCATION) == PERMISSION_GRANTED
}

// Android can space approximate fixes ten minutes apart, well beyond a
// getCurrentLocation request. Read only what Android exposes under the current
// grant, independently of the weather area saved by an earlier lookup.
private const val APPROXIMATE_WINDOW_MS = 10 * 60_000L

private fun Location.recentAgeMillis(): Long? {
    val time = elapsedRealtimeNanos
    if (time <= 0L) return null
    val nanos = SystemClock.elapsedRealtimeNanos() - time
    if (nanos < 0L) return null
    return (nanos / 1_000_000L).takeIf { it < APPROXIMATE_WINDOW_MS }
}

@SuppressLint("MissingPermission") // Called after the grant check. Individual providers can deny access.
private fun LocationManager.recentArea(
    providers: List<String>,
    precision: WeatherPrecision
): WeatherLocation.Found? {
    var newest = 0L
    var area: WeatherLocation.Found? = null
    for (provider in providers + LocationManager.PASSIVE_PROVIDER) {
        val fix = try {
            if (provider == LocationManager.PASSIVE_PROVIDER && !isProviderEnabled(provider)) continue
            getLastKnownLocation(provider) ?: continue
        } catch (_: SecurityException) {
            continue
        } catch (_: IllegalArgumentException) {
            continue
        }
        if (fix.elapsedRealtimeNanos <= newest) continue
        val age = fix.recentAgeMillis() ?: continue
        val rounded = WeatherSite.rounded(fix.latitude, fix.longitude, precision) ?: continue
        newest = fix.elapsedRealtimeNanos
        area = WeatherLocation.Found(rounded, age)
    }
    return area
}

// Round the fix before it can reach the editor, storage or the network.
@SuppressLint("MissingPermission") // Checked here, and revocation during the request is handled below.
internal suspend fun locateWeather(
    context: Context,
    precision: WeatherPrecision = WeatherPrecision.TOWN,
    background: Boolean = false
): WeatherLocation = withContext(Dispatchers.Main.immediate) {
    if (!context.canLocateWeather(background)) return@withContext WeatherLocation.Problem.PERMISSION
    val manager = context.getSystemService(LocationManager::class.java)
        ?: return@withContext WeatherLocation.Problem.UNAVAILABLE
    try {
        if (!manager.isLocationEnabled) return@withContext WeatherLocation.Problem.DISABLED
        val precise = context.hasPreciseLocation()
        val providers = buildList {
            val network = manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            if (network) add(LocationManager.NETWORK_PROVIDER)
            // An enabled network provider may never return an approximate fix.
            if ((!precise || !network) && Build.VERSION.SDK_INT >= 31 &&
                manager.isProviderEnabled(LocationManager.FUSED_PROVIDER)) {
                add(LocationManager.FUSED_PROVIDER)
            }
            if ((precise || Build.VERSION.SDK_INT >= 31) && manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                add(LocationManager.GPS_PROVIDER)
            }
        }
        fun checked(result: WeatherLocation): WeatherLocation = when {
            !context.canLocateWeather(background) -> WeatherLocation.Problem.PERMISSION
            precise != context.hasPreciseLocation() -> WeatherLocation.Problem.UNAVAILABLE
            !manager.isLocationEnabled -> WeatherLocation.Problem.DISABLED
            else -> result
        }
        if (!precise) manager.recentArea(providers, precision)?.let { return@withContext checked(it) }
        if (providers.isEmpty()) return@withContext WeatherLocation.Problem.UNAVAILABLE
        // A quick cell fix is enough for town weather. With fine permission
        // and a smaller grid, give GPS time to improve a coarse first result.
        val targetMeters = if (!precise) Float.MAX_VALUE else when (precision) {
            WeatherPrecision.NEIGHBORHOOD -> 1_000f
            WeatherPrecision.BLOCK -> 100f
            WeatherPrecision.FULL -> 10f
            else -> Float.MAX_VALUE
        }
        var best: WeatherSite? = null
        var accuracy = Float.MAX_VALUE
        withTimeoutOrNull(30_000L) {
            suspendCancellableCoroutine<Unit> { result ->
                val signals = providers.map { CancellationSignal() }
                result.invokeOnCancellation { signals.forEach { it.cancel() } }
                var remaining = providers.size
                fun complete(fix: Location?) {
                    if (!result.isActive) return
                    remaining--
                    if (fix != null && (precise || fix.recentAgeMillis() != null)) {
                        val meters = if (fix.hasAccuracy()) fix.accuracy else Float.MAX_VALUE
                        if (best == null || meters < accuracy) {
                            WeatherSite.rounded(fix.latitude, fix.longitude, precision)?.let {
                                best = it
                                accuracy = meters
                            }
                        }
                    }
                    if (remaining > 0 && (best == null || accuracy > targetMeters)) return
                    result.resume(Unit)
                    signals.forEach { it.cancel() }
                }
                providers.forEachIndexed { i, provider ->
                    if (!result.isActive) return@forEachIndexed
                    try {
                        LocationManagerCompat.getCurrentLocation(
                            manager, provider, signals[i], context.mainExecutor
                        ) { fix ->
                            complete(fix)
                        }
                    } catch (_: IllegalArgumentException) {
                        complete(null) // Provider disappeared while starting the request.
                    } catch (_: SecurityException) {
                        complete(null) // Another provider may still accept approximate access.
                    }
                }
            }
        }
        // Another app may have supplied a passive fix while we were waiting.
        val fresh = best?.let { WeatherLocation.Found(it) }
        val recent = if (fresh == null && !precise && context.canLocateWeather(background))
            manager.recentArea(providers, precision) else null
        checked(fresh ?: recent ?: WeatherLocation.Problem.UNAVAILABLE)
    } catch (_: SecurityException) {
        WeatherLocation.Problem.PERMISSION
    }
}
