package io.github.davidx3d.clawdusage.render

import android.content.Context
import io.github.davidx3d.clawdusage.R
import io.github.davidx3d.clawdusage.data.Prefs
import io.github.davidx3d.clawdusage.data.Snapshot
import io.github.davidx3d.clawdusage.data.activity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

// Palette from lib/format.ps1.
object Pal {
    const val OK = 0xFF4ADE80.toInt()
    const val WARN = 0xFFFBBF24.toInt()
    const val CRIT = 0xFFF87171.toInt()
    const val DEAD = 0xFF6B7280.toInt()
    const val CARD = 0xFF1A1A1E.toInt()
    const val BORDER = 0x33FFFFFF
    const val TITLE = 0xFF8B8B94.toInt()
    const val LABEL = 0xFF6B7280.toInt()
    const val TEXT = 0xFFD4D4D8.toInt()
    const val DIM = 0xFF8B8B94.toInt()
    const val FOOT = 0xFF52525B.toInt()
    const val TRACK = 0x26FFFFFF
    const val WEEK = 0xFF60A5FA.toInt()
    const val SCOPED = 0xFFA78BFA.toInt()
    const val SEP = 0x1AFFFFFF
    const val PACE = 0xE6FFFFFF.toInt()
}

/** Everything the card shows, as text and colors - Update-Widget of lib/update.ps1. */
class CardModel(
    val title: String,
    val pctText: String, val pctColor: Int, val sessionFrac: Float, val sessionColor: Int,
    val resetLine: String,
    val weekLabel: String, val weekLine: String, val weekFrac: Float,
    val scopedLabel: String?, val scopedLine: String, val scopedFrac: Float,
    val activityLabel: String, val activityLine: String,
    val statusDot: Int, val statusText: String, val statusFg: Int, val statusText2: String,
    val accountText: String, val accountColor: Int, val stamp: String,
    val showActivity: Boolean, val showStatus: Boolean, val showAccount: Boolean,
    val pct: Int?, val sessionReset: Long?,
    // Even pace: the share of each window that has already passed (0..1), null when unknown.
    val sessionPace: Float? = null, val weekPace: Float? = null, val scopedPace: Float? = null,
) {
    companion object {
        const val SESSION_WINDOW = 5 * 3600_000L
        const val WEEK_WINDOW = 7 * 86400_000L

        /** Where the bar would be now if the limit were spent evenly over its window. */
        fun pace(l: io.github.davidx3d.clawdusage.data.Limit?, window: Long, now: Long): Float? {
            val left = (l?.resetsAt ?: return null) - now
            if (left <= 0 || left > window) return null
            return (1f - left.toFloat() / window).coerceIn(0f, 1f)
        }

        /** Milliseconds of working time between [from] and [to], in the phone's time zone. */
        fun workMs(from: Long, to: Long, startH: Int, endH: Int, days: Int): Long {
            if (to <= from || endH <= startH) return 0
            var total = 0L
            val day = Calendar.getInstance().apply { timeInMillis = from; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            var guard = 0
            while (day.timeInMillis < to && guard++ < 400) {
                if (days and (1 shl (day.get(Calendar.DAY_OF_WEEK) - 1)) != 0) {
                    val a = (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, startH) }.timeInMillis
                    val b = (day.clone() as Calendar).apply { if (endH >= 24) add(Calendar.DAY_OF_MONTH, 1) else set(Calendar.HOUR_OF_DAY, endH) }.timeInMillis
                    total += max(0L, min(b, to) - max(a, from))
                }
                day.add(Calendar.DAY_OF_MONTH, 1)
            }
            return total
        }

        /** Like [pace], but only working hours on working days count; the tick stands still outside them. */
        fun workPace(l: io.github.davidx3d.clawdusage.data.Limit?, window: Long, now: Long, prefs: Prefs): Float? {
            val linear = pace(l, window, now) ?: return null
            return runCatching {
                val end = l!!.resetsAt!!; val start = end - window
                val sH = prefs.workStartHour.coerceIn(0, 23); val eH = prefs.workEndHour.coerceIn(1, 24); val d = prefs.workDays
                val all = workMs(start, end, sH, eH, d)
                if (all <= 0) linear else (workMs(start, now, sH, eH, d).toFloat() / all).coerceIn(0f, 1f)
            }.getOrDefault(linear)
        }

        fun level(pct: Int, prefs: Prefs) = when {
            pct >= prefs.critPercent -> Pal.CRIT
            pct >= prefs.warnPercent -> Pal.WARN
            else -> Pal.OK
        }

        // Format-Span: "2d 10h", "4h 24m", "12m".
        fun span(ctx: Context, end: Long, now: Long): String? {
            val sec = (end - now) / 1000
            if (sec <= 0) return null
            val totalH = sec / 3600.0
            val d = sec / 86400; val h = (sec % 86400) / 3600; val m = (sec % 3600) / 60
            return when {
                totalH >= 24 -> ctx.getString(R.string.span_d, d.toInt(), h.toInt())
                totalH >= 1 -> ctx.getString(R.string.span_h, (sec / 3600).toInt(), m.toInt())
                else -> ctx.getString(R.string.span_m, m.toInt())
            }
        }

        // Format-ResetClock: "03:20" today, "tmrw 01:00" tomorrow, "Sun 01:49" further off.
        fun clock(ctx: Context, at: Long, now: Long): String {
            val loc = ctx.resources.configuration.locales[0]
            val hm = SimpleDateFormat("HH:mm", loc).format(Date(at))
            val a = Calendar.getInstance().apply { timeInMillis = at; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val b = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
            val days = ((a.timeInMillis - b.timeInMillis) / 86400000.0).let { Math.round(it) }
            return when {
                days <= 0 -> hm
                days == 1L -> ctx.getString(R.string.clock_tmrw, hm)
                else -> SimpleDateFormat("EEE ", loc).format(Date(at)) + hm
            }
        }

        private fun ago(ctx: Context, t: Long, now: Long): String {
            val m = max(0, (now - t) / 60000)
            return if (m >= 60) ctx.getString(R.string.span_h, (m / 60).toInt(), (m % 60).toInt()) else ctx.getString(R.string.span_m, m.toInt())
        }

        fun build(ctx: Context, snap: Snapshot, prefs: Prefs, now: Long = System.currentTimeMillis()): CardModel {
            val u = snap.usage
            val s = u?.session
            val signedIn = prefs.authMode.isNotEmpty()

            // --- current session (5-hour window) ---
            val pctText: String; val pctColor: Int; val frac: Float; val barColor: Int; val reset: String
            if (s == null) {
                pctText = "--"; pctColor = Pal.DEAD; frac = 0f; barColor = Pal.DEAD
                reset = when {
                    !signedIn -> ctx.getString(R.string.acc_out)
                    snap.usageTry == 0L -> ctx.getString(R.string.loading)
                    else -> ctx.getString(R.string.no_data)
                }
            } else {
                val lv = level(s.pct, prefs)
                pctText = "${s.pct}"; pctColor = lv; barColor = lv
                frac = min(100, s.pct) / 100f
                val sp = s.resetsAt?.let { span(ctx, it, now) }
                reset = when {
                    sp != null && prefs.resetClock -> ctx.getString(R.string.reset_at, clock(ctx, s.resetsAt, now))
                    sp != null -> ctx.getString(R.string.reset_in, sp)
                    s.resetsAt != null -> ctx.getString(R.string.reset_closed)
                    else -> ""
                }
            }

            fun limitLine(l: io.github.davidx3d.clawdusage.data.Limit): String {
                var line = "${l.pct}%"
                l.resetsAt?.let { r ->
                    val sp = span(ctx, r, now)
                    if (sp != null) line += "  ·  " + if (prefs.resetClock) clock(ctx, r, now) else sp
                }
                return line
            }

            // --- week ---
            val w = u?.week
            val weekLine = if (w == null) ctx.getString(R.string.no_data) else limitLine(w)
            val weekFrac = if (w == null) 0f else min(100, w.pct) / 100f

            // --- model-scoped week (Fable): hidden if not reported ---
            val sc = u?.scoped?.firstOrNull()
            val scopedLabel = sc?.let { ctx.getString(R.string.ui_scoped_week, it.name.uppercase(ctx.resources.configuration.locales[0])) }

            // --- activity: what the phone can tell from the limits ---
            val act = snap.activity(now)
            val actLine = when (act.state) {
                "work" -> ctx.getString(R.string.act_work, act.risePct, ctx.getString(R.string.span_m, act.riseMinutes.toInt()))
                "idle" -> act.lastUse?.let { ctx.getString(R.string.act_idle, ago(ctx, it, now)) } ?: ctx.getString(R.string.act_idle_plain)
                else -> ctx.getString(R.string.act_none)
            }

            // --- service status ---
            val st = snap.status
            val stale = st == null || now - st.at > 3 * 15 * 60000L + 30000
            val dot: Int; val text: String; val fg: Int; var extra = ""
            if (st == null || stale) {
                dot = Pal.DEAD; fg = Pal.DIM
                text = if (st != null) ctx.getString(R.string.st_offline) else ctx.getString(R.string.st_loading)
            } else if (st.indicator == "none" && st.broken.isEmpty() && st.incidents.isEmpty()) {
                dot = Pal.OK; fg = Pal.DIM; text = ctx.getString(R.string.st_ok)
            } else {
                dot = if (st.indicator == "major" || st.indicator == "critical") Pal.CRIT else Pal.WARN
                fg = Pal.TEXT
                text = when {
                    st.incidents.isNotEmpty() -> st.incidents.joinToString("  ·  ")
                    st.indicator == "maintenance" -> ctx.getString(R.string.st_maint)
                    else -> ctx.getString(R.string.st_issues)
                }
                extra = st.broken.joinToString("  ·  ") { "${it.name}: ${compState(ctx, it.state)}" }
            }

            // --- account and the time of the last answer ---
            val acc = snap.account
            val (accText, accColor) = when {
                !signedIn -> ctx.getString(R.string.acc_out) to Pal.CRIT
                acc != null && !acc.loggedIn -> ctx.getString(R.string.acc_expired) to Pal.CRIT
                acc != null -> listOfNotNull(acc.plan, acc.email).joinToString("  ·  ") to Pal.FOOT
                else -> "" to Pal.FOOT
            }
            var stamp = ""
            if (u != null) {
                stamp = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(u.at))
                if (now - u.at > 3 * prefs.refreshMinutes * 60000L + 30000) stamp = ctx.getString(R.string.stale) + " · " + stamp
            }

            return CardModel(
                ctx.getString(R.string.ui_title),
                pctText, pctColor, frac, barColor, reset,
                ctx.getString(R.string.ui_week), weekLine, weekFrac,
                scopedLabel, sc?.let { limitLine(it.limit) } ?: "", sc?.let { min(100, it.limit.pct) / 100f } ?: 0f,
                ctx.getString(R.string.ui_activity), actLine,
                dot, text, fg, extra,
                accText, accColor, stamp,
                prefs.showActivity, prefs.showStatus, prefs.showAccount,
                s?.pct, s?.resetsAt,
                pace(s, SESSION_WINDOW, now), workPace(w, WEEK_WINDOW, now, prefs), workPace(sc?.limit, WEEK_WINDOW, now, prefs),
            )
        }

        private fun compState(ctx: Context, s: String) = when (s) {
            "degraded_performance" -> ctx.getString(R.string.comp_degraded)
            "partial_outage" -> ctx.getString(R.string.comp_partial)
            "major_outage" -> ctx.getString(R.string.comp_major)
            "under_maintenance" -> ctx.getString(R.string.comp_maint)
            else -> s
        }
    }
}
