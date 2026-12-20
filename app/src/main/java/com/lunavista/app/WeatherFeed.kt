package com.lunavista.app

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val HOUR = 3_600_000L

object WeatherFeed {
    internal val client = WeatherClient(Executors.newSingleThreadExecutor())

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("live_weather", Context.MODE_PRIVATE)

    // Both the visible wallpaper and the editor use the same hourly check.
    // An in-flight request can finish after a short visit to the home screen.
    internal fun refresh(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        client.refresh(prefs(app), force) { precision ->
            locateWeather(app, precision, background = true)
        }
    }

    internal fun reading(context: Context): Conditions? {
        val prefs = prefs(context)
        if (!prefs.contains("latitude")) return null
        refresh(context)
        return client.snapshot(prefs).reading
    }
}

internal enum class WeatherPrecision(val label: String, val decimals: Int?) {
    REGION("Region · 1°", 0),
    TOWN("Town · 0.1°", 1),
    NEIGHBORHOOD("Neighborhood · 0.01°", 2),
    BLOCK("Block · 0.001°", 3),
    FULL("Full precision", null);

    val fine get() = decimals == null || decimals >= 2
}

// Device fixes and typed values use the same validation and rounding.
internal class WeatherSite private constructor(
    val latitude: String,
    val longitude: String,
    val precision: WeatherPrecision
) {
    companion object {
        fun parse(latitude: String, longitude: String, precision: WeatherPrecision = WeatherPrecision.TOWN): WeatherSite? {
            fun number(value: String) = value.trim().replace(',', '.').replace('−', '-').toDoubleOrNull()
            return rounded(number(latitude) ?: return null, number(longitude) ?: return null, precision)
        }

        fun rounded(latitude: Double, longitude: Double, precision: WeatherPrecision = WeatherPrecision.TOWN): WeatherSite? {
            if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
            fun degrees(value: Double) = precision.decimals?.let { String.format(Locale.US, "%.${it}f", value) }
                ?: value.toBigDecimal().stripTrailingZeros().toPlainString()
            return WeatherSite(degrees(latitude), degrees(longitude), precision)
        }
    }
}

internal class Conditions(data: JSONObject) {
    private fun JSONObject.measure(name: String) = getDouble(name).toFloat().also {
        require(it.isFinite() && it >= 0f)
    }

    val wind = data.measure("wind_speed_10m")
    val cover = data.measure("cloud_cover").also { require(it <= 100f) }
    val rain = data.measure("rain") + if (data.isNull("showers")) 0f else data.measure("showers")
    val snow = data.measure("snowfall")
    val fog = data.getInt("weather_code").let { it == 45 || it == 48 }

    // Map km/h, percent, mm of rain and cm of snowfall to visual intensity.
    fun applyTo(base: VistaSettings) = base.copy(
        wind = (wind / 55f).coerceAtMost(1f),
        clouds = cover / 100f,
        rain = sqrt(rain / 2f).coerceAtMost(1f),
        snow = sqrt(snow).coerceAtMost(1f),
        fog = if (fog) .85f else 0f
    )

    fun describe() = listOfNotNull(
        "Rain".takeIf { rain > 0 }, "Snow".takeIf { snow > 0 }, "Fog".takeIf { fog },
        "${cover.roundToInt()}% clouds", "${wind.roundToInt()} km/h wind"
    ).joinToString(" · ")
}

internal data class WeatherSnapshot(
    val site: WeatherSite?,
    val reading: Conditions?,
    val updated: Long,
    val refreshing: Boolean,
    val failed: Boolean,
    val following: Boolean,
    val locationProblem: WeatherLocation.Problem?
)

internal class WeatherClient(
    private val executor: Executor,
    private val clock: () -> Long = System::currentTimeMillis,
    private val fetch: (WeatherSite) -> String = ::fetchWeather
) {
    @Volatile private var pending: Any? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var lookup: Job? = null

    private fun site(p: SharedPreferences): WeatherSite? {
        val name = p.getString("precision", null) ?: return null
        val precision = WeatherPrecision.entries.find { it.name == name } ?: return null
        return WeatherSite.parse(
            p.getString("latitude", null) ?: return null,
            p.getString("longitude", null) ?: return null,
            precision
        )
    }

    @Synchronized
    fun configure(p: SharedPreferences, location: WeatherSite?, follow: Boolean = false) {
        pending = null
        lookup?.cancel()
        lookup = null
        p.edit {
            remove("data").remove("updated").remove("attempt").remove("failed").remove("locationProblem")
            putString("latitude", location?.latitude).putString("longitude", location?.longitude)
            putString("precision", location?.precision?.name)
            if (location != null && follow) putBoolean("follow", true) else remove("follow")
        }
        // Use exactly the previewed location for the initial weather request.
        refresh(p)
    }

    // Keep the saved area and its forecast, including any weather request
    // already in flight. Only a pending location fix needs to be discarded.
    @Synchronized
    fun stopFollowing(p: SharedPreferences) {
        lookup?.let {
            pending = null
            it.cancel()
            lookup = null
        }
        p.edit { remove("follow").remove("locationProblem") }
    }

    @Synchronized
    fun snapshot(p: SharedPreferences): WeatherSnapshot {
        val location = site(p)
        val updated = p.getLong("updated", 0L)
        val reading = if (location != null && clock() - updated in 0L until 6 * HOUR) {
            p.getString("data", null)?.let { runCatching { Conditions(JSONObject(it)) }.getOrNull() }
        } else null
        val problem = p.getString("locationProblem", null)
        return WeatherSnapshot(location, reading, updated, pending != null, p.getBoolean("failed", false),
            p.getBoolean("follow", false), WeatherLocation.Problem.entries.find { it.name == problem })
    }

    @Synchronized
    fun refresh(p: SharedPreferences, force: Boolean = false,
                locate: (suspend (WeatherPrecision) -> WeatherLocation)? = null) {
        if (pending != null) return
        val now = clock()
        if (!force && p.contains("attempt") && now - p.getLong("attempt", 0L) in 0L until HOUR) return
        val location = site(p) ?: return
        val token = Any()
        pending = token
        p.edit { putLong("attempt", now).remove("failed") }
        if (locate == null || !p.getBoolean("follow", false)) {
            request(p, location, token)
            return
        }
        // Share one token across the fix and forecast so a second consumer cannot request the stale area.
        lookup = scope.launch {
            val result = try {
                locate(location.precision)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                WeatherLocation.Problem.UNAVAILABLE
            }
            synchronized(this@WeatherClient) {
                if (pending !== token) return@synchronized
                lookup = null
                val fix = (result as? WeatherLocation.Found)?.site
                // The saved setting always controls what can be sent, even
                // if a location source returned extra digits.
                val next = if (fix == null || fix.precision == location.precision) fix ?: location
                    else WeatherSite.parse(fix.latitude, fix.longitude, location.precision) ?: location
                p.edit {
                    putString("locationProblem", (result as? WeatherLocation.Problem)?.name)
                    if (location.latitude != next.latitude || location.longitude != next.longitude) {
                        // Never associate a cached reading with a different place.
                        remove("data").remove("updated")
                        putString("latitude", next.latitude).putString("longitude", next.longitude)
                    }
                }
                request(p, next, token)
            }
        }
    }

    private fun request(p: SharedPreferences, location: WeatherSite, token: Any) {
        executor.execute {
            if (pending !== token) return@execute
            val data = try {
                val current = JSONObject(fetch(location)).getJSONObject("current")
                Conditions(current) // Validate before replacing the last good reading.
                current.toString()
            } catch (_: Exception) {
                null
            }
            synchronized(this) {
                // A disabled or changed site must never be repopulated by a delayed response.
                if (pending !== token) return@synchronized
                pending = null
                p.edit {
                    putBoolean("failed", data == null)
                    if (data != null) putString("data", data).putLong("updated", clock())
                }
            }
        }
    }
}

private fun fetchWeather(site: WeatherSite): String {
    val url = URL("https://api.open-meteo.com/v1/forecast?latitude=${site.latitude}" +
        "&longitude=${site.longitude}&current=cloud_cover,wind_speed_10m,rain,showers,snowfall,weather_code")
    val connection = url.openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        check(connection.responseCode == 200)
        return connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}
