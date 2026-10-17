package io.github.davidx3d.clawdusage.data

import io.github.davidx3d.clawdusage.sky.Weather
import org.json.JSONArray
import org.json.JSONObject

/** One limit: percent used and when the window resets (null - the window has not started). */
data class Limit(val pct: Int, val resetsAt: Long?)

/** A model-scoped weekly limit, e.g. "Fable". */
data class ScopedLimit(val name: String, val limit: Limit)

data class Usage(val session: Limit?, val week: Limit?, val scoped: List<ScopedLimit>, val at: Long)

data class Account(val loggedIn: Boolean, val plan: String?, val email: String?)

data class Broken(val name: String, val state: String)
data class Status(val indicator: String, val incidents: List<String>, val broken: List<Broken>, val at: Long)

data class Place(val lat: Double, val lon: Double, val city: String?, val source: String)

/** A usage sample, to tell from the phone whether something is spending the limits right now. */
data class Sample(val t: Long, val session: Int)

/** Everything the widgets show; persisted between worker runs. */
data class Snapshot(
    val usage: Usage? = null,
    val usageTry: Long = 0,
    val usageError: String? = null,
    val account: Account? = null,
    val status: Status? = null,
    val weather: Weather? = null,
    val place: Place? = null,
    val samples: List<Sample> = emptyList(),
) {
    fun toJson(): JSONObject = JSONObject().apply {
        usage?.let { u ->
            put("usage", JSONObject().apply {
                u.session?.let { put("session", limitJson(it)) }
                u.week?.let { put("week", limitJson(it)) }
                put("scoped", JSONArray().apply { u.scoped.forEach { s -> put(JSONObject().put("name", s.name).put("limit", limitJson(s.limit))) } })
                put("at", u.at)
            })
        }
        put("usageTry", usageTry)
        usageError?.let { put("usageError", it) }
        account?.let { a -> put("account", JSONObject().put("loggedIn", a.loggedIn).put("plan", a.plan).put("email", a.email)) }
        status?.let { s ->
            put("status", JSONObject().apply {
                put("indicator", s.indicator)
                put("incidents", JSONArray(s.incidents))
                put("broken", JSONArray().apply { s.broken.forEach { put(JSONObject().put("name", it.name).put("state", it.state)) } })
                put("at", s.at)
            })
        }
        weather?.let { w ->
            put("weather", JSONObject().put("code", w.code).put("temp", w.temp).put("wind", w.wind)
                .put("sunrise", w.sunrise ?: JSONObject.NULL).put("sunset", w.sunset ?: JSONObject.NULL).put("at", w.at))
        }
        place?.let { p -> put("place", JSONObject().put("lat", p.lat).put("lon", p.lon).put("city", p.city ?: JSONObject.NULL).put("source", p.source)) }
        put("samples", JSONArray().apply { samples.forEach { put(JSONArray().put(it.t).put(it.session)) } })
    }

    companion object {
        private fun limitJson(l: Limit) = JSONObject().put("pct", l.pct).put("resetsAt", l.resetsAt ?: JSONObject.NULL)
        private fun limit(j: JSONObject?) = j?.let { Limit(it.getInt("pct"), if (it.isNull("resetsAt")) null else it.getLong("resetsAt")) }
        private fun JSONObject.str(k: String) = if (isNull(k)) null else optString(k)

        fun fromJson(j: JSONObject): Snapshot = Snapshot(
            usage = j.optJSONObject("usage")?.let { u ->
                val sc = u.optJSONArray("scoped") ?: JSONArray()
                Usage(
                    limit(u.optJSONObject("session")), limit(u.optJSONObject("week")),
                    (0 until sc.length()).map { i -> sc.getJSONObject(i).let { ScopedLimit(it.getString("name"), limit(it.getJSONObject("limit"))!!) } },
                    u.optLong("at"),
                )
            },
            usageTry = j.optLong("usageTry"),
            usageError = j.str("usageError"),
            account = j.optJSONObject("account")?.let { Account(it.optBoolean("loggedIn"), it.str("plan"), it.str("email")) },
            status = j.optJSONObject("status")?.let { s ->
                val inc = s.optJSONArray("incidents") ?: JSONArray()
                val br = s.optJSONArray("broken") ?: JSONArray()
                Status(
                    s.optString("indicator"),
                    (0 until inc.length()).map { inc.getString(it) },
                    (0 until br.length()).map { i -> br.getJSONObject(i).let { Broken(it.getString("name"), it.getString("state")) } },
                    s.optLong("at"),
                )
            },
            weather = j.optJSONObject("weather")?.let { w ->
                Weather(w.getInt("code"), w.getDouble("temp"), w.getDouble("wind"),
                    if (w.isNull("sunrise")) null else w.getDouble("sunrise"),
                    if (w.isNull("sunset")) null else w.getDouble("sunset"), w.getLong("at"))
            },
            place = j.optJSONObject("place")?.let { Place(it.getDouble("lat"), it.getDouble("lon"), it.str("city"), it.optString("source")) },
            samples = j.optJSONArray("samples")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { s -> Sample(s.getLong(0), s.getInt(1)) } } } ?: emptyList(),
        )
    }
}

/** What the phone can tell about Claude activity from the limits alone. */
data class Activity(
    /** "work" - usage is going up right now, "idle" - the 5-hour window is open, "sleep" - nothing for 5 hours. */
    val state: String,
    val lastUse: Long?,
    val risePct: Int,
    val riseMinutes: Long,
)

fun Snapshot.activity(now: Long = System.currentTimeMillis()): Activity {
    val s = usage?.session
    val open = s != null && (s.resetsAt?.let { it > now } ?: false)
    var lastUse: Long? = null
    for (i in samples.indices.reversed()) {
        if (i > 0 && samples[i].session > samples[i - 1].session) { lastUse = samples[i].t; break }
        // The window reset in between: the first sample of the new window counts as use.
        if (i > 0 && samples[i].session < samples[i - 1].session && samples[i].session > 0) { lastUse = samples[i].t; break }
    }
    val n = samples.size
    if (n >= 2) {
        val a = samples[n - 2]; val b = samples[n - 1]
        if (b.session > a.session && now - b.t < 35 * 60000L && b.t - a.t < 40 * 60000L) {
            return Activity("work", lastUse, b.session - a.session, (b.t - a.t) / 60000)
        }
    }
    return Activity(if (open) "idle" else "sleep", lastUse, 0, 0)
}
