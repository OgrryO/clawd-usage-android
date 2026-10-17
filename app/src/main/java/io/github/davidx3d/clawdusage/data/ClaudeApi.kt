package io.github.davidx3d.clawdusage.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import kotlin.math.roundToInt

/**
 * Limits straight from Anthropic, no server in between. The desktop widget runs
 * `claude -p /usage`; on the phone the same numbers come from the endpoint behind
 * claude.ai's own usage page (signed in in the app), or from the OAuth usage
 * endpoint Claude Code uses (with a token from `claude setup-token`).
 */
object ClaudeApi {
    class Result(val usage: Usage?, val account: Account?, val error: String?)

    suspend fun fetch(ctx: Context, prefs: Prefs, withAccount: Boolean): Result = when (prefs.authMode) {
        "web" -> fetchWeb(ctx, prefs, withAccount)
        "token" -> fetchToken(prefs, withAccount)
        else -> Result(null, null, "signin")
    }

    private suspend fun fetchWeb(ctx: Context, prefs: Prefs, withAccount: Boolean): Result {
        var org = prefs.orgId
        var account: Account? = null
        if (org.isEmpty() || withAccount) {
            val r = Http.claudeWeb(ctx, "/api/organizations")
            if (r.code == 401 || r.code == 403) return Result(null, Account(false, null, null), "auth")
            if (r.code !in 200..299 || !Http.looksJson(r.body)) return Result(null, null, "net")
            val orgs = try { JSONArray(r.body) } catch (_: Exception) { return Result(null, null, "parse") }
            val chosen = pickOrg(orgs) ?: return Result(null, null, "noorg")
            org = chosen.optString("uuid")
            prefs.orgId = org
            var email: String? = null
            try {
                val a = Http.claudeWeb(ctx, "/api/account")
                if (a.code in 200..299 && Http.looksJson(a.body)) {
                    val j = JSONObject(a.body)
                    email = j.optString("email_address").ifEmpty { j.optString("email") }.ifEmpty { null }
                }
            } catch (_: Exception) {}
            account = Account(true, planName(chosen), email)
        }
        val u = Http.claudeWeb(ctx, "/api/organizations/$org/usage")
        if (u.code == 401 || u.code == 403) return Result(null, Account(false, null, null), "auth")
        if (u.code == 404) prefs.orgId = ""
        if (u.code !in 200..299 || !Http.looksJson(u.body)) return Result(null, account, "net")
        return Result(parseUsage(JSONObject(u.body)), account, null)
    }

    private suspend fun fetchToken(prefs: Prefs, withAccount: Boolean): Result {
        val h = mapOf(
            "Authorization" to "Bearer ${prefs.token.trim()}",
            "anthropic-beta" to "oauth-2025-04-20",
        )
        var account: Account? = null
        if (withAccount) {
            try {
                val p = Http.get("https://api.anthropic.com/api/oauth/profile", h)
                if (p.code in 200..299 && Http.looksJson(p.body)) {
                    val j = JSONObject(p.body)
                    val acc = j.optJSONObject("account")
                    val org = j.optJSONObject("organization")
                    account = Account(
                        true, org?.let { planName(it) },
                        acc?.optString("email")?.ifEmpty { acc.optString("email_address") }?.ifEmpty { null },
                    )
                }
            } catch (_: Exception) {}
        }
        val u = try { Http.get("https://api.anthropic.com/api/oauth/usage", h) } catch (_: Exception) { return Result(null, account, "net") }
        if (u.code == 401 || u.code == 403) return Result(null, Account(false, null, null), "auth")
        if (u.code !in 200..299 || !Http.looksJson(u.body)) return Result(null, account, "net")
        return Result(parseUsage(JSONObject(u.body)), account, null)
    }

    private fun pickOrg(orgs: JSONArray): JSONObject? {
        var first: JSONObject? = null
        for (i in 0 until orgs.length()) {
            val o = orgs.optJSONObject(i) ?: continue
            if (first == null) first = o
            val caps = o.optJSONArray("capabilities")?.toString() ?: ""
            if (caps.contains("claude_max") || caps.contains("claude_pro") || caps.contains("chat")) return o
        }
        return first
    }

    /** "default_claude_max_20x" -> "Max 20x"; capabilities ["claude_pro"] -> "Pro". */
    fun planName(org: JSONObject): String? {
        val tier = org.optString("rate_limit_tier")
        Regex("claude_max_(\\d+x)").find(tier)?.let { return "Max ${it.groupValues[1]}" }
        val caps = (org.optJSONArray("capabilities")?.toString() ?: "") + " " + org.optString("organization_type")
        return when {
            caps.contains("claude_max") -> "Max"
            caps.contains("claude_pro") -> "Pro"
            caps.contains("team") -> "Team"
            caps.contains("enterprise") -> "Enterprise"
            else -> null
        }
    }

    private fun parseTime(s: String?): Long? {
        if (s.isNullOrEmpty() || s == "null") return null
        return try { OffsetDateTime.parse(s).toInstant().toEpochMilli() } catch (_: Exception) { null }
    }

    private fun pctOf(o: JSONObject): Int? {
        for (k in listOf("percent", "utilization")) {
            if (o.has(k) && !o.isNull(k)) return o.optDouble(k).roundToInt().coerceIn(0, 100)
        }
        return null
    }

    private val Names = mapOf("fable" to "Fable", "opus" to "Opus", "sonnet" to "Sonnet", "haiku" to "Haiku", "cowork" to "Cowork")

    /**
     * Both shapes of the answer: the newer `limits` array (kind session / weekly_all /
     * weekly_scoped with scope.model.display_name) and the flat five_hour / seven_day /
     * seven_day_<model> keys. With no usage the window has not started and there is no
     * reset time - that is 0%, not "no data".
     */
    fun parseUsage(j: JSONObject, now: Long = System.currentTimeMillis()): Usage {
        var session: Limit? = null; var week: Limit? = null
        val scoped = ArrayList<ScopedLimit>()
        val limits = j.optJSONArray("limits")
        if (limits != null && limits.length() > 0) {
            for (i in 0 until limits.length()) {
                val o = limits.optJSONObject(i) ?: continue
                val p = pctOf(o) ?: continue
                val l = Limit(p, parseTime(o.optString("resets_at")))
                when (o.optString("kind")) {
                    "session" -> if (session == null) session = l
                    "weekly_all" -> if (week == null) week = l
                    "weekly_scoped" -> {
                        val sc = o.optJSONObject("scope")
                        val name = sc?.optJSONObject("model")?.optString("display_name")?.ifEmpty { null }
                            ?: sc?.optString("name")?.ifEmpty { null } ?: "Model"
                        scoped += ScopedLimit(name, l)
                    }
                }
            }
        }
        fun flat(k: String): Limit? {
            val o = j.optJSONObject(k) ?: return null
            val p = pctOf(o) ?: return null
            return Limit(p, parseTime(o.optString("resets_at")))
        }
        if (session == null) session = flat("five_hour")
        if (week == null) week = flat("seven_day")
        if (scoped.isEmpty()) {
            for (k in j.keys()) {
                if (!k.startsWith("seven_day_") || k == "seven_day_oauth_apps") continue
                val l = flat(k) ?: continue
                val id = k.removePrefix("seven_day_")
                scoped += ScopedLimit(Names[id] ?: id.replaceFirstChar { it.uppercase() }, l)
            }
        }
        // Fable first, as in the desktop widget; then the rest by usage.
        scoped.sortWith(compareBy<ScopedLimit> { if (it.name.equals("Fable", true)) 0 else 1 }.thenByDescending { it.limit.pct })
        return Usage(session, week, scoped, now)
    }
}
