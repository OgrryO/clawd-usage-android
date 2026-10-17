package io.github.davidx3d.clawdusage.sky

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

// Port of lib/weather.ps1. WMO weather codes. rain/snow - how many drops or flakes
// at medium intensity; three codes in a group - light, moderate and heavy.
class WeatherKindDef(
    val codes: IntArray, val id: String, val cover: Double,
    val fog: Boolean = false, val rain: Int = 0, val snow: Int = 0, val storm: Boolean = false,
)

val WeatherKinds = listOf(
    WeatherKindDef(intArrayOf(0), "clear", 0.0),
    WeatherKindDef(intArrayOf(1), "mostlyClear", 0.2),
    WeatherKindDef(intArrayOf(2), "partly", 0.5),
    WeatherKindDef(intArrayOf(3), "overcast", 0.85),
    WeatherKindDef(intArrayOf(45, 48), "fog", 0.7, fog = true),
    WeatherKindDef(intArrayOf(51, 53, 55), "drizzle", 0.8, rain = 6),
    WeatherKindDef(intArrayOf(56, 57), "iceDrizzle", 0.8, rain = 6),
    WeatherKindDef(intArrayOf(61, 63, 65), "rain", 0.9, rain = 12),
    WeatherKindDef(intArrayOf(66, 67), "iceRain", 0.9, rain = 12),
    WeatherKindDef(intArrayOf(71, 73, 75), "snow", 0.85, snow = 10),
    WeatherKindDef(intArrayOf(77), "grains", 0.85, snow = 8),
    WeatherKindDef(intArrayOf(80, 81, 82), "showers", 0.85, rain = 16),
    WeatherKindDef(intArrayOf(85, 86), "snowShowers", 0.9, snow = 14),
    WeatherKindDef(intArrayOf(95, 96, 99), "storm", 1.0, rain = 16, storm = true),
)

class WeatherKind(val id: String, val cover: Double, val fog: Boolean, val storm: Boolean, val rain: Int, val snow: Int)

fun weatherKind(code: Int): WeatherKind {
    for (k in WeatherKinds) {
        val i = k.codes.indexOf(code)
        if (i < 0) continue
        val mul = if (k.codes.size == 3) doubleArrayOf(0.6, 1.0, 1.35)[i] else 1.0
        return WeatherKind(k.id, k.cover, k.fog, k.storm, (k.rain * mul).roundToInt(), (k.snow * mul).roundToInt())
    }
    return WeatherKind("code", 0.5, false, false, 0, 0)
}

/** Weather sample: temperature in °C, wind in km/h, sunrise/sunset as minutes from local midnight. */
data class Weather(
    val code: Int, val temp: Double, val wind: Double,
    val sunrise: Double?, val sunset: Double?, val at: Long,
)

// met.no describes weather with a word: "lightrainshowers_day" -> WMO code.
fun metNoCode(symbol: String): Int {
    val sym = symbol.replace(Regex("_(day|night|polartwilight)$"), "")
    val lvl = if (sym.startsWith("light")) 0 else if (sym.startsWith("heavy")) 2 else 1
    val shw = sym.contains("showers")
    return when {
        sym.contains("thunder") -> 95
        sym.contains("snow") -> if (shw) intArrayOf(85, 85, 86)[lvl] else intArrayOf(71, 73, 75)[lvl]
        sym.contains("sleet") -> if (lvl == 2) 67 else 66
        sym.contains("rain") -> if (shw) intArrayOf(80, 81, 82)[lvl] else intArrayOf(61, 63, 65)[lvl]
        sym.startsWith("fog") -> 45
        sym.startsWith("cloudy") -> 3
        sym.startsWith("partlycloudy") -> 2
        sym.startsWith("fair") -> 1
        sym.startsWith("clearsky") -> 0
        else -> 3
    }
}

class SunTimes(val sr: Double, val ss: Double)

// Sunrise and sunset from coordinates (NOAA formulas), local time, minutes from midnight.
fun sunCalc(lat: Double, lon: Double, now: Long = System.currentTimeMillis()): SunTimes {
    val cal = Calendar.getInstance().apply { timeInMillis = now }
    val gm = 2 * PI / 365 * (cal.get(Calendar.DAY_OF_YEAR) - 0.5)
    val eq = 229.18 * (0.000075 + 0.001868 * cos(gm) - 0.032077 * sin(gm) -
        0.014615 * cos(2 * gm) - 0.040849 * sin(2 * gm))
    val dec = 0.006918 - 0.399912 * cos(gm) + 0.070257 * sin(gm) -
        0.006758 * cos(2 * gm) + 0.000907 * sin(2 * gm) -
        0.002697 * cos(3 * gm) + 0.00148 * sin(3 * gm)
    val la = lat * PI / 180
    var c = cos(90.833 * PI / 180) / (cos(la) * cos(dec)) - tan(la) * tan(dec)
    // Polar day or night - the sun never sets or never rises.
    c = max(-0.999, min(0.999, c))
    val ha = acos(c) * 180 / PI
    val tz = TimeZone.getDefault().getOffset(now) / 60000.0
    return SunTimes(
        ((720 - 4 * (lon + ha) - eq + tz) % 1440 + 1440) % 1440,
        ((720 - 4 * (lon - ha) - eq + tz) % 1440 + 1440) % 1440,
    )
}
