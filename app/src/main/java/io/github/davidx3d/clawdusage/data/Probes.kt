package io.github.davidx3d.clawdusage.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import io.github.davidx3d.clawdusage.sky.Weather
import io.github.davidx3d.clawdusage.sky.metNoCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.coroutines.resume

object StatusProbe {
    // The official Statuspage status page: summary.json returns the overall indicator,
    // component states (claude.ai, API, Claude Code...) and active incidents.
    const val URL = "https://status.claude.com"

    suspend fun fetch(): Status? = try {
        val r = Http.get("$URL/api/v2/summary.json")
        if (r.code !in 200..299) null else {
            val j = JSONObject(r.body)
            val broken = ArrayList<Broken>()
            val comps = j.optJSONArray("components")
            if (comps != null) for (i in 0 until comps.length()) {
                val c = comps.getJSONObject(i)
                if (c.optBoolean("group") || c.optString("status") == "operational") continue
                // "Claude API (api.anthropic.com)" -> "Claude API"
                broken += Broken(c.optString("name").replace(Regex("\\s*\\(.*\\)\\s*$"), ""), c.optString("status"))
            }
            val inc = j.optJSONArray("incidents")
            Status(
                j.optJSONObject("status")?.optString("indicator") ?: "none",
                if (inc == null) emptyList() else (0 until inc.length()).map { inc.getJSONObject(it).optString("name") },
                broken, System.currentTimeMillis(),
            )
        }
    } catch (_: Exception) { null }
}

object WeatherProbe {
    /** Open-Meteo first; where it is blocked, met.no - both need no key. */
    suspend fun fetch(p: Place): Weather? = openMeteo(p) ?: metNo(p)

    private suspend fun openMeteo(p: Place): Weather? = try {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}" +
            "&current=weather_code,temperature_2m,wind_speed_10m&daily=sunrise,sunset&timezone=auto&forecast_days=1"
        val r = Http.get(url)
        val j = JSONObject(r.body)
        val cur = j.getJSONObject("current")
        // Local time (timezone=auto); drop the date, only the hour is needed.
        fun mins(s: String?): Double? = try {
            LocalDateTime.parse(s).let { it.hour * 60.0 + it.minute }
        } catch (_: Exception) { null }
        val daily = j.optJSONObject("daily")
        // Open-Meteo answers in the place's time zone; the sky runs on the phone's clock.
        val tzShift = (java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 1000 - j.optInt("utc_offset_seconds", 0)) / 60.0
        Weather(
            cur.getInt("weather_code"), cur.getDouble("temperature_2m"), cur.getDouble("wind_speed_10m"),
            mins(daily?.optJSONArray("sunrise")?.optString(0))?.let { (it + tzShift + 1440) % 1440 },
            mins(daily?.optJSONArray("sunset")?.optString(0))?.let { (it + tzShift + 1440) % 1440 },
            System.currentTimeMillis(),
        )
    } catch (_: Exception) { null }

    private suspend fun metNo(p: Place): Weather? = try {
        val url = String.format(Locale.ROOT, "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f", p.lat, p.lon)
        val r = Http.get(url, mapOf("User-Agent" to "clawd-usage-android github.com/david-x3d/clawd-usage-android"))
        val d = JSONObject(r.body).getJSONObject("properties").getJSONArray("timeseries").getJSONObject(0).getJSONObject("data")
        val sym = d.optJSONObject("next_1_hours")?.optJSONObject("summary")?.optString("symbol_code") ?: ""
        val det = d.getJSONObject("instant").getJSONObject("details")
        Weather(metNoCode(sym), det.getDouble("air_temperature"), 3.6 * det.getDouble("wind_speed"), null, null, System.currentTimeMillis())
    } catch (_: Exception) { null }
}

object PlaceProbe {
    /** The location for the sky, by the chosen mode; null - unknown (the sky still follows the clock). */
    suspend fun fetch(ctx: Context, prefs: Prefs, old: Place?): Place? = when (prefs.locationMode) {
        "manual" -> {
            val lat = prefs.manualLat.replace(',', '.').toDoubleOrNull()
            val lon = prefs.manualLon.replace(',', '.').toDoubleOrNull()
            if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) Place(lat, lon, null, "manual") else null
        }
        "gps" -> gps(ctx) ?: old?.takeIf { it.source == "gps" } ?: ip(ctx)
        else -> if (old != null && old.source == "ip") old else ip(ctx)
    }

    fun hasLocationPermission(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    private suspend fun gps(ctx: Context): Place? {
        if (!hasLocationPermission(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val providers = lm.getProviders(true)
        var best: Location? = null
        for (p in providers) {
            val l = try { lm.getLastKnownLocation(p) } catch (_: Exception) { null } ?: continue
            if (best == null || l.time > best.time) best = l
        }
        // Older than an hour - ask for a fresh fix (network is enough for the weather).
        if (best == null || System.currentTimeMillis() - best.time > 3600_000) {
            val provider = when {
                providers.contains(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
                Build.VERSION.SDK_INT >= 31 && providers.contains(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
                providers.contains(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
                else -> null
            }
            if (provider != null) {
                val fresh = withTimeoutOrNull(20000) {
                    suspendCancellableCoroutine<Location?> { cont ->
                        try {
                            lm.getCurrentLocation(provider, null, Executors.newSingleThreadExecutor()) { cont.resume(it) }
                        } catch (_: Exception) { cont.resume(null) }
                    }
                }
                if (fresh != null) best = fresh
            }
        }
        val l = best ?: return null
        return Place(l.latitude, l.longitude, cityOf(ctx, l.latitude, l.longitude), "gps")
    }

    @Suppress("DEPRECATION")
    private suspend fun cityOf(ctx: Context, lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        try {
            if (!Geocoder.isPresent()) null
            else Geocoder(ctx, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea }
        } catch (_: Exception) { null }
    }

    // Location by IP via ipwho.is, as in the desktop widget; ipapi.co and ipinfo.io where it is blocked.
    private suspend fun ip(ctx: Context): Place? {
        val lang = Locale.getDefault().language
        try {
            val j = JSONObject(Http.get("https://ipwho.is/?lang=$lang").body)
            if (j.optBoolean("success", true) && j.has("latitude")) return Place(j.getDouble("latitude"), j.getDouble("longitude"), j.optString("city").ifEmpty { null }, "ip")
        } catch (_: Exception) {}
        try {
            val j = JSONObject(Http.get("https://ipapi.co/json/").body)
            if (j.has("latitude")) return Place(j.getDouble("latitude"), j.getDouble("longitude"), j.optString("city").ifEmpty { null }, "ip")
        } catch (_: Exception) {}
        try {
            val j = JSONObject(Http.get("https://ipinfo.io/json").body)
            val loc = j.optString("loc").split(',')
            if (loc.size == 2) return Place(loc[0].toDouble(), loc[1].toDouble(), j.optString("city").ifEmpty { null }, "ip")
        } catch (_: Exception) {}
        return null
    }
}
