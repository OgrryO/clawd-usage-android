package io.github.davidx3d.clawdusage.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** The app's own language setting, applied to the app and to the widgets it draws. */
object Lang {
    /** Language tags shipped with the app, with their own names. "" - follow the system. */
    val supported: List<Pair<String, String>> = listOf(
        "en" to "English", "de" to "Deutsch", "ru" to "Русский", "fr" to "Français",
        "es" to "Español", "pt-BR" to "Português (Brasil)", "pt-PT" to "Português (Portugal)", "it" to "Italiano",
        "nl" to "Nederlands", "pl" to "Polski", "uk" to "Українська", "cs" to "Čeština",
        "sk" to "Slovenčina", "sl" to "Slovenščina", "hr" to "Hrvatski", "sr" to "Српски",
        "bg" to "Български", "ro" to "Română", "hu" to "Magyar", "el" to "Ελληνικά",
        "tr" to "Türkçe", "sv" to "Svenska", "da" to "Dansk", "nb" to "Norsk bokmål",
        "fi" to "Suomi", "et" to "Eesti", "lv" to "Latviešu", "lt" to "Lietuvių",
        "ca" to "Català", "zh-CN" to "简体中文", "zh-TW" to "繁體中文", "ja" to "日本語",
        "ko" to "한국어",
    )

    fun locale(tag: String): Locale = Locale.forLanguageTag(tag)

    /** [base] with the chosen language; the system's when none is set. */
    fun ctx(base: Context): Context {
        val tag = Prefs(base).language
        if (tag.isEmpty()) return base
        val cfg = Configuration(base.resources.configuration)
        cfg.setLocale(locale(tag))
        return base.createConfigurationContext(cfg)
    }

    /** Clawd's state names for the developer caption: "mood.sleep" -> R.string.mood_sleep. */
    @SuppressLint("DiscouragedApi")
    fun label(ctx: Context, key: String): String {
        val id = ctx.resources.getIdentifier(key.replace('.', '_').replace('-', '_'), "string", ctx.packageName)
        return if (id != 0) ctx.getString(id) else key
    }
}
