package io.github.davidx3d.clawdusage.data

import android.content.Context
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One refresh: limits, account, service status, location and weather - Update-Widget's probes. */
object Refresher {
    private val mutex = Mutex()

    suspend fun refresh(ctx: Context): Snapshot = mutex.withLock {
        val prefs = Prefs(ctx)
        var snap = prefs.snapshot
        val now = System.currentTimeMillis()
        coroutineScope {
            val withAccount = snap.account == null || now - prefs.accountAt > 10 * 60000L
            val usageJob = async { if (prefs.authMode.isNotEmpty()) DotUsageApi.fetch(ctx, prefs, withAccount) else null }
            val statusJob = async { if (prefs.showStatus) StatusProbe.fetch() else null }
            val placeJob = async { if (prefs.showSky) PlaceProbe.fetch(ctx, prefs, snap.place) else snap.place }

            val r = usageJob.await()
            if (r != null) {
                if (r.account != null) { snap = snap.copy(account = r.account); prefs.accountAt = now }
                if (r.usage != null) {
                    val s = r.usage.session?.pct
                    // Keep six hours of samples: enough to tell "working" from "idle".
                    val samples = (snap.samples + listOfNotNull(s?.let { Sample(now, it) })).filter { now - it.t < 6 * 3600_000L }.takeLast(60)
                    snap = snap.copy(usage = r.usage, usageError = null, samples = samples)
                } else snap = snap.copy(usageError = r.error)
                snap = snap.copy(usageTry = now)
            }
            statusJob.await()?.let { snap = snap.copy(status = it) }
            val place = placeJob.await()
            if (place != null) {
                val moved = snap.place == null || kotlin.math.abs(snap.place!!.lat - place.lat) > 0.05 || kotlin.math.abs(snap.place!!.lon - place.lon) > 0.05
                snap = snap.copy(place = place)
                val old = snap.weather
                if (moved || old == null || now - old.at > 14 * 60000L) WeatherProbe.fetch(place)?.let { snap = snap.copy(weather = it) }
            }
        }
        prefs.snapshot = snap
        snap
    }
}
