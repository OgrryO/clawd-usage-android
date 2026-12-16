package io.github.davidx3d.clawdusage.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONObject

/** The app's settings - the Android counterpart of config.json. */
class Prefs(context: Context) {
    private val sp: SharedPreferences = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state: SharedPreferences = context.applicationContext.getSharedPreferences("state", Context.MODE_PRIVATE)

    /** "web" - signed in to claude.ai in the app, "token" - OAuth token, "" - not signed in. */
    var authMode: String
        get() = sp.getString("authMode", "") ?: ""
        set(v) = sp.edit { putString("authMode", v) }
    var orgId: String
        get() = sp.getString("orgId", "") ?: ""
        set(v) = sp.edit { putString("orgId", v) }
    var token: String
        get() = sp.getString("token", "") ?: ""
        set(v) = sp.edit { putString("token", v) }

    /** "" - follow the system, otherwise a language tag ("de", "pt-BR"...). */
    var language: String
        get() = sp.getString("language", "") ?: ""
        set(v) = sp.edit { putString("language", v) }

    /** "ip", "gps" or "manual" - where the sky's weather, sunrise and sunset come from. */
    var locationMode: String
        get() = sp.getString("locationMode", "ip") ?: "ip"
        set(v) = sp.edit { putString("locationMode", v) }
    var manualLat: String
        get() = sp.getString("manualLat", "") ?: ""
        set(v) = sp.edit { putString("manualLat", v) }
    var manualLon: String
        get() = sp.getString("manualLon", "") ?: ""
        set(v) = sp.edit { putString("manualLon", v) }

    var warnPercent: Int
        get() = sp.getInt("warnPercent", 60)
        set(v) = sp.edit { putInt("warnPercent", v) }
    var critPercent: Int
        get() = sp.getInt("critPercent", 85)
        set(v) = sp.edit { putInt("critPercent", v) }

    var showSky: Boolean
        get() = sp.getBoolean("showSky", true)
        set(v) = sp.edit { putBoolean("showSky", v) }
    var showMascot: Boolean
        get() = sp.getBoolean("showMascot", true)
        set(v) = sp.edit { putBoolean("showMascot", v) }
    var showStatus: Boolean
        get() = sp.getBoolean("showStatus", true)
        set(v) = sp.edit { putBoolean("showStatus", v) }
    var showActivity: Boolean
        get() = sp.getBoolean("showActivity", true)
        set(v) = sp.edit { putBoolean("showActivity", v) }
    var showAccount: Boolean
        get() = sp.getBoolean("showAccount", true)
        set(v) = sp.edit { putBoolean("showAccount", v) }
    /** Animate Clawd and the sky on the home screen (costs a little battery). */
    var animateWidgets: Boolean
        get() = sp.getBoolean("animateWidgets", true)
        set(v) = sp.edit { putBoolean("animateWidgets", v) }
    /** Reset times as clock times ("resets 03:20") instead of a countdown. */
    var resetClock: Boolean
        get() = sp.getBoolean("resetClock", false)
        set(v) = sp.edit { putBoolean("resetClock", v) }
    /** Material You colors from the wallpaper; off - Clawd's terracotta. */
    var wallpaperColors: Boolean
        get() = sp.getBoolean("wallpaperColors", true)
        set(v) = sp.edit { putBoolean("wallpaperColors", v) }
    /** Working hours for the weekly even-pace tick: only this time counts toward the week. */
    var workStartHour: Int
        get() = sp.getInt("workStartHour", 8)
        set(v) = sp.edit { putInt("workStartHour", v) }
    var workEndHour: Int
        get() = sp.getInt("workEndHour", 20)
        set(v) = sp.edit { putInt("workEndHour", v) }
    /** Working days as bits by Calendar.DAY_OF_WEEK - 1 (bit 0 Sunday). Default Monday to Friday. */
    var workDays: Int
        get() = sp.getInt("workDays", 0b0111110)
        set(v) = sp.edit { putInt("workDays", v) }
    var refreshMinutes: Int
        get() = sp.getInt("refreshMinutes", 15)
        set(v) = sp.edit { putInt("refreshMinutes", v) }

    // Developer mode (the right-click menu on Clawd in the original).
    var devMood: String
        get() = sp.getString("devMood", "") ?: ""
        set(v) = sp.edit { putString("devMood", v) }
    var devPhase: String
        get() = sp.getString("devPhase", "") ?: ""
        set(v) = sp.edit { putString("devPhase", v) }
    var devWeather: Int
        get() = sp.getInt("devWeather", -1)
        set(v) = sp.edit { putInt("devWeather", v) }
    var devHearts: Int
        get() = sp.getInt("devHearts", -1)
        set(v) = sp.edit { putInt("devHearts", v) }

    var snapshot: Snapshot
        get() = try {
            state.getString("snapshot", null)?.let { Snapshot.fromJson(JSONObject(it)) } ?: Snapshot()
        } catch (_: Exception) { Snapshot() }
        set(v) = state.edit { putString("snapshot", v.toJson().toString()) }

    var clawdState: JSONObject?
        get() = state.getString("clawd", null)?.let { try { JSONObject(it) } catch (_: Exception) { null } }
        set(v) = state.edit { putString("clawd", v?.toString()) }

    fun brain(id: Int): JSONObject? = state.getString("clawd_$id", null)?.let { try { JSONObject(it) } catch (_: Exception) { null } }
    fun setBrain(id: Int, j: JSONObject?) = state.edit { if (j == null) remove("clawd_$id") else putString("clawd_$id", j.toString()) }

    var accountAt: Long
        get() = state.getLong("accountAt", 0)
        set(v) = state.edit { putLong("accountAt", v) }

    fun signOut() {
        sp.edit { putString("authMode", ""); putString("orgId", ""); putString("token", "") }
        snapshot = snapshot.copy(usage = null, account = null, usageError = null, samples = emptyList())
    }

    fun registerListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = sp.registerOnSharedPreferenceChangeListener(l)
    fun unregisterListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = sp.unregisterOnSharedPreferenceChangeListener(l)
}
