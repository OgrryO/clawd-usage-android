package io.github.davidx3d.clawdusage.data

import android.content.Context
import org.json.JSONObject
import java.net.URI

/** Reads a redacted quota snapshot; never accepts ChatGPT credentials. */
object DotUsageApi {
    class Result(val usage: Usage?, val account: Account?, val error: String?)
    fun validUrl(s: String): Boolean = try {
        val u = URI(s)
        u.scheme == "https" && !u.host.isNullOrBlank() && u.userInfo == null &&
            u.path == "/usage" && u.query == null && u.fragment == null
    } catch (_: Exception) { false }

    suspend fun fetch(ctx: Context, prefs: Prefs, withAccount: Boolean): Result {
        if (prefs.authMode == "demo") {
            val now = System.currentTimeMillis()
            return Result(Usage(Limit(37, now + 2*3600_000L), Limit(64, now + 3*86400_000L), emptyList(), now),
                Account(true, "DEMO", null), null)
        }
        if (prefs.authMode != "relay" || !validUrl(prefs.relayUrl) || prefs.relayKey.isBlank())
            return Result(null, null, "signin")
        return try {
            val r = Http.get(prefs.relayUrl, mapOf("Authorization" to "Bearer ${prefs.relayKey}"))
            if (r.code == 401 || r.code == 403) return Result(null, Account(false, null, null), "auth")
            if (r.code != 200) return Result(null, null, "net")
            val j = JSONObject(r.body)
            val u = parse(j)
            if (u.session == null && u.week == null && u.scoped.isEmpty()) Result(null, null, "no_data")
            else Result(u, Account(true, j.optString("plan").ifBlank { "ChatGPT / Codex" }, null), null)
        } catch (_: Exception) { Result(null, null, "parse") }
    }

    /** Window lengths, not position or time remaining, identify 5h and weekly limits. */
    fun parse(j: JSONObject): Usage {
        val ts = j.getLong("at_ms")
        require(ts > 0 && ts <= System.currentTimeMillis() + 300_000L)
        val windows = j.getJSONArray("windows")
        var session: Limit? = null
        var week: Limit? = null
        val scoped = mutableListOf<ScopedLimit>()
        for (i in 0 until windows.length()) {
            val w = windows.getJSONObject(i)
            val pct = w.optInt("used_percent", -1)
            if (pct !in 0..100) continue
            val end = w.optLong("resets_at", 0).takeIf { it > 0 && it < 10_000_000_000L }?.times(1000)
            val duration = w.optInt("duration_minutes", -1)
            val name = w.optString("name")
            val l = Limit(pct, end)
            if (name == "codex") {
                if (duration == 300 && session == null) session = l
                if (duration == 10080 && week == null) week = l
            } else if (name.isNotBlank() && duration == 10080) scoped.add(ScopedLimit(name, l))
        }
        return Usage(session, week, scoped, ts)
    }
}
