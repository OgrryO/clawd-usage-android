package io.github.davidx3d.clawdusage.sky

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import io.github.davidx3d.clawdusage.clawd.MascotGeometry
import io.github.davidx3d.clawdusage.clawd.URect
import io.github.davidx3d.clawdusage.render.Px
import io.github.davidx3d.clawdusage.render.dimColor
import io.github.davidx3d.clawdusage.render.mixColor
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Port of lib/sky.ps1: the backdrop behind the mascot. Sky color follows the real sunrise
// and sunset, the sun and moon (in its real phase) travel an arc, stars twinkle at night,
// and the weather adds clouds, drizzle, rain, showers, snow, fog and thunderstorms.

private class Pal(val top: Int, val bottom: Int, val light: Double)

private val SkyPal = mapOf(
    "night" to Pal(0x00304A8C, 0x1A304A8C, 0.0),
    "dawn" to Pal(0x00404E8A, 0x33E08A66, 0.5),
    "day" to Pal(0x004A8CCB, 0x2E6FA8D8.toInt(), 1.0),
    "dusk" to Pal(0x00383070, 0x33D86A50, 0.5),
)
val SkyPhases = listOf("dawn", "day", "dusk", "night")

private const val SUN_HIGH = 0xFFFDE68A.toInt()
private const val SUN_LOW = 0xFFFB923C.toInt()
private const val SNOW_DAY = 0x80DDE4EC.toInt()
private const val SNOW_NIGHT = 0x50A1A8B5
private const val CLOUD_DAY = 0xFFB4B4BC.toInt()
private const val CLOUD_NIGHT = 0xFF5E5E68.toInt()
private const val CLOUD_RAIN = 0xFF52525B.toInt()

private val CloudShapes = listOf(
    listOf("....###.....", "..#######...", ".##########.", "############"),
    listOf("..###...", ".######.", "########"),
    listOf("...##.##..", ".########.", "##########"),
)
private val SunArt = listOf("..###..", ".#####.", "#######", "#######", "#######", ".#####.", "..###..")
private const val MOON_PX = 1.3f

class Sky(seed: Long = System.nanoTime()) {
    private val rnd = Random(seed)

    /** Developer mode: forced phase ("dawn"/"day"/"dusk"/"night") and WMO code. */
    var force: String? = null
    var forceWx: Int? = null

    var w = 0f; var h = 0f
    var tick = 0
    private var key = ""
    private var light = 0.0
    var kind: WeatherKind = weatherKind(0); private set
    private var starOp = 0.0
    private var clouds = 0; private var rain = 0; private var snow = 0
    private var flash = 0
    private var moonKey = ""

    private class Star(val fx: Double, val fy: Double)
    private class Cloud(val rects: List<URect>, val w: Float, var x: Double, var fy: Double, val v: Double, var fade: Double)
    private class Fog(var x: Double, val fy: Double)
    private class Drop(var x: Double = 0.0, var y: Double = -99.0, var v: Double = 0.0)
    private class Flake(var x: Double = 0.0, var y: Double = -99.0, var v: Double = 0.0, var ph: Double = 0.0)

    private val stars = List(20) { Star(rnd.nextDouble(), rnd.nextDouble() * 0.6) }
    private val cloudList = List(9) { i ->
        val rows = CloudShapes[i % CloudShapes.size]
        Cloud(MascotGeometry.pixels(rows, 2f), rows[0].length * 2f, -1.0, 0.05 + 0.3 * rnd.nextDouble(), 0.7 + 0.6 * rnd.nextDouble(), 0.0)
    }
    private val fog = List(3) { i -> Fog(rnd.nextDouble(), 0.42 + 0.2 * i) }
    private val drops = List(40) { Drop() }
    private val flakes = List(34) { Flake() }
    private val sunRects = MascotGeometry.pixels(SunArt, 1.4f)
    private var moonLit: List<URect> = emptyList()
    private var moonDark: List<URect> = emptyList()

    // What gets drawn, recomputed by step().
    private var topColor = SkyPal.getValue("night").top
    private var bottomColor = SkyPal.getValue("night").bottom
    private var groundColor = SNOW_NIGHT; private var groundVisible = false
    private var cloudColor = CLOUD_DAY
    private var sunVis = 0.0; private var sunColor = SUN_HIGH
    private var sunOn = false; private var sunX = 0f; private var sunY = 0f; private var glowX = 0f; private var glowY = 0f
    private var moonOn = false; private var moonX = 0f; private var moonY = 0f
    private var flashOp = 0f

    /** Inputs for one step: sun times, weather (null - none or stale), latitude for the moon. */
    class Input(val sun: SunTimes, val weather: Weather?, val lat: Double?)

    // Moon phase from the mean synodic month since the new moon of January 6, 2000.
    // A pixel is lit if it is on the bright side of the terminator u = cos(θ)·√(1-v²).
    private fun setMoonPhase(lat: Double, now: Long) {
        val p = 29.530588853
        val ref = 947182440000L   // 2000-01-06T18:14:00Z
        val age = (((now - ref) / 86400000.0 % p) + p) % p
        val k0 = "${(age * 2).roundToInt()}|${lat < 0}"
        if (k0 == moonKey) return
        moonKey = k0
        val th = 2 * PI * age / p
        val k = cos(th)
        val n = 7; val r = n / 2.0
        val lit = ArrayList<String>(); val dark = ArrayList<String>()
        for (y in 0 until n) {
            val a = StringBuilder(); val b = StringBuilder()
            for (x in 0 until n) {
                var u = (x + 0.5 - r) / r; val v = (y + 0.5 - r) / r
                if (lat < 0) u = -u   // in the southern hemisphere the waxing moon is on the left
                val inside = (u * u + v * v) <= 1.05
                val t = k * sqrt(max(0.0, 1 - v * v))
                val on = inside && (if (th < PI) u > t else u < -t)
                a.append(if (on) '#' else '.')
                b.append(if (inside && !on) '#' else '.')
            }
            lit += a.toString(); dark += b.toString()
        }
        moonLit = MascotGeometry.pixels(lit, MOON_PX)
        moonDark = MascotGeometry.pixels(dark, MOON_PX)
    }

    // Position of a celestial body on the arc: p 0..1 from horizon to horizon.
    private fun onArc(p: Double, half: Float): Pair<Float, Float>? {
        if (p < -0.06 || p > 1.06) return null
        val alt = sin(PI * p)
        return Pair((7 + p * (w - 14) - half).toFloat(), (h + 3 - alt * (h - 12) - half).toFloat())
    }

    /**
     * Step-Sky. [period] > 0 makes rain, snow, stars and lightning repeat every [period]
     * ticks and keeps the clouds still - the home-screen widget plays the sky as a loop.
     */
    fun step(width: Float, height: Float, input: Input, now: Long = System.currentTimeMillis(), period: Int = 0) {
        tick++
        // NaN slips past "<= 0" and later fails roundToInt() on the cloud and rain counts.
        if (!(width > 0f && height > 0f) || width.isInfinite() || height.isInfinite()) return
        if (width != w || height != h) {
            w = width; h = height; key = ""
            for (c in cloudList) if (c.x < 0) c.x = rnd.nextDouble() * w
        }

        val sr = input.sun.sr; val ss = input.sun.ss
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        var t = cal.get(Calendar.HOUR_OF_DAY) * 60.0 + cal.get(Calendar.MINUTE) + cal.get(Calendar.SECOND) / 60.0
        when (force) {
            "dawn" -> t = sr - 10
            "day" -> t = (sr + ss) / 2
            "dusk" -> t = ss + 10
            "night" -> t = 0.0
        }
        val wx = input.weather
        val code = forceWx ?: wx?.code ?: 0
        val wind = if (forceWx != null) 12.0 else wx?.wind ?: 8.0

        // Recompute colors once a minute or when the weather changes.
        val k0 = "${t.toInt()}|$code|$w|$h"
        if (k0 != key) {
            key = k0
            val kd = weatherKind(code)
            kind = kd
            val stops = listOf(
                (sr - 80) to "night", (sr - 10) to "dawn", (sr + 70) to "day",
                (ss - 70) to "day", (ss + 10) to "dusk", (ss + 80) to "night",
            )
            var a = SkyPal.getValue("night"); var b = SkyPal.getValue("night"); var k = 0.0
            for (i in 0 until stops.size - 1) {
                if (t >= stops[i].first && t < stops[i + 1].first) {
                    a = SkyPal.getValue(stops[i].second); b = SkyPal.getValue(stops[i + 1].second)
                    k = (t - stops[i].first) / (stops[i + 1].first - stops[i].first)
                    break
                }
            }
            light = a.light + (b.light - a.light) * k
            val g = kd.cover * 0.9
            topColor = dimColor(mixColor(a.top, b.top, k), g)
            bottomColor = dimColor(mixColor(a.bottom, b.bottom, k), g)

            // Snow has settled - a thin white strip underfoot.
            groundVisible = kd.snow > 0
            groundColor = mixColor(SNOW_NIGHT, SNOW_DAY, light)
            var cc = mixColor(CLOUD_NIGHT, CLOUD_DAY, light)
            if (kd.rain > 0 || kd.storm) cc = mixColor(cc, CLOUD_RAIN, 0.55)
            cloudColor = cc

            // Sun: by day along the arc from sunrise to sunset, orange near the horizon.
            sunVis = max(0.0, 1 - kd.cover * 1.15)
            val p = (t - sr) / (ss - sr)
            val sunPos = onArc(p, 4.9f)
            sunOn = sunPos != null && sunVis > 0
            if (sunOn) {
                sunX = sunPos!!.first; sunY = sunPos.second
                val gp = onArc(p, 10f)!!
                glowX = gp.first; glowY = gp.second
                sunColor = mixColor(SUN_LOW, SUN_HIGH, sin(PI * p) * 1.6)
            }
            // Moon: at night, from sunset to the next sunrise.
            setMoonPhase(input.lat ?: 50.0, now)
            val q = ((t - ss + 1440) % 1440) / (sr + 1440 - ss)
            val moonPos = onArc(q, 4.55f)
            moonOn = moonPos != null && sunVis > 0
            if (moonOn) { moonX = moonPos!!.first; moonY = moonPos.second }

            starOp = (1 - light * 2) * max(0.0, 1 - kd.cover * 1.4)
            // Weather counts are tuned for a ~140px strip; a wider sky gets more.
            val dens = max(1.0, w / 140.0)
            clouds = min(cloudList.size, (kd.cover * 5 * dens).roundToInt())
            rain = min(drops.size, (kd.rain * dens).roundToInt())
            snow = min(flakes.size, (kd.snow * dens).roundToInt())
        }

        // Clouds drift with the wind, extra ones fade out, needed ones fade in.
        val drift = 0.04 + wind / 350.0
        for ((i, c) in cloudList.withIndex()) {
            val want = if (i < clouds) 1.0 else 0.0
            if (period > 0) { c.fade = want; continue }
            c.fade += max(-0.03, min(0.03, want - c.fade))
            if (c.fade <= 0) continue
            c.x += drift * c.v
            if (c.x > w) { c.x = -c.w.toDouble(); c.fy = 0.05 + 0.3 * rnd.nextDouble() }
        }
        // Fog - translucent bands, crawling slowly.
        if (period == 0) for (fg in fog) fg.x = (fg.x + 0.0015) % 1.6

        // Rain slants with the wind.
        val slant = min(1.2, wind / 25.0)
        for ((i, d) in drops.withIndex()) {
            if (i >= rain) { d.y = -99.0; continue }
            if (period > 0) continue
            if (d.y < -50 || d.y > h) {
                d.x = rnd.nextDouble() * (w + 10) - 10
                d.y = if (d.y < -50) rnd.nextDouble() * h else -4.0
                d.v = 3.5 + 1.5 * rnd.nextDouble()
            }
            d.y += d.v; d.x += slant
        }
        // Snow falls slowly and sways.
        for ((i, f) in flakes.withIndex()) {
            if (i >= snow) { f.y = -99.0; continue }
            if (period > 0) continue
            if (f.y < -50 || f.y > h) {
                f.x = rnd.nextDouble() * w
                f.y = if (f.y < -50) rnd.nextDouble() * h else -2.0
                f.v = 0.3 + 0.35 * rnd.nextDouble()
                f.ph = rnd.nextDouble() * 6.28
            }
            f.y += f.v
        }

        // Thunderstorm: now and then the sky flashes, sometimes twice in a row.
        if (period > 0) {
            val ft = tick % period
            flash = if (kind.storm && ft in 1..7) 8 - ft else 0
        } else if (kind.storm && flash <= 0 && rnd.nextInt(140) == 0) flash = 7
        if (flash > 0) {
            flashOp = doubleArrayOf(0.0, 0.18, 0.05, 0.0, 0.25, 0.1, 0.04)[flash - 1].toFloat()
            if (period == 0) flash--
        } else flashOp = 0f
        lastSlant = slant
        lastPeriod = period
    }

    private var lastSlant = 0.0
    private var lastPeriod = 0
    // Per-drop and per-flake phases for the looping mode.
    private val dropPhase = DoubleArray(40) { rnd.nextDouble() }
    private val dropX = DoubleArray(40) { rnd.nextDouble() }
    private val dropLaps = IntArray(40) { 4 + rnd.nextInt(3) }
    private val flakePhase = DoubleArray(34) { rnd.nextDouble() }
    private val flakeX = DoubleArray(34) { rnd.nextDouble() }
    private val flakePh = DoubleArray(34) { rnd.nextDouble() * 6.28 }

    private val gradPaint = Paint()
    private val layerPaint = Paint()
    private val maskPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN) }
    private val glowPaint = Paint().apply { isAntiAlias = true }
    private val fogPaint = Paint()

    /** Draws the sky into the rectangle at [left],[top] (px), [s] px per unit, size w x h units. */
    fun draw(c: Canvas, left: Float, top: Float, s: Float) {
        if (w <= 0 || h <= 0) return
        val pw = w * s; val ph = h * s
        c.save()
        c.clipRect(left, top, left + pw, top + ph)
        c.saveLayer(left, top, left + pw, top + ph, null)
        gradPaint.shader = LinearGradient(0f, top, 0f, top + ph, topColor, bottomColor, Shader.TileMode.CLAMP)
        c.drawRect(left, top, left + pw, top + ph, gradPaint)

        // SkyFx: everything in front of the gradient at 70% opacity.
        layerPaint.alpha = (0.7f * 255).roundToInt()
        c.saveLayer(left, top, left + pw, top + ph, layerPaint)
        val px = Px(c, s, left, top)

        // Stars twinkle.
        if (starOp > 0) for ((i, st) in stars.withIndex()) {
            val op = starOp * (0.55 + 0.45 * sin(tick / 7.0 + i * 1.7))
            px.rect((st.fx * (w - 2)).roundToInt().toFloat(), (2 + st.fy * h).roundToInt().toFloat(), 1.2f, 1.2f, 0xFFF8FAFC.toInt(), op.toFloat())
        }
        if (moonOn) {
            px.rects(moonDark, moonX, moonY, 0x2EE5E7EB, sunVis.toFloat())
            px.rects(moonLit, moonX, moonY, 0xFFF1F5F9.toInt(), sunVis.toFloat())
        }
        if (sunOn) {
            val gcx = left + (glowX + 10) * s; val gcy = top + (glowY + 10) * s
            glowPaint.shader = RadialGradient(gcx, gcy, 10 * s, 0x40FDE68A, 0x00FDE68A, Shader.TileMode.CLAMP)
            glowPaint.alpha = (sunVis * 255).roundToInt()
            c.drawCircle(gcx, gcy, 10 * s, glowPaint)
            px.rects(sunRects, sunX, sunY, sunColor, sunVis.toFloat())
        }
        for (cl in cloudList) {
            if (cl.fade <= 0) continue
            px.rects(cl.rects, cl.x.roundToInt().toFloat(), (cl.fy * h).roundToInt().toFloat(), cloudColor, (0.65 * cl.fade).toFloat())
        }
        if (kind.fog) for (fg in fog) {
            val fx = left + ((fg.x - 0.6) * w).toFloat() * s
            val fw = w * 0.6f * s
            val op = 0.14 + 0.05 * sin(tick / 20.0 + fg.fy * 10)
            fogPaint.shader = LinearGradient(fx, 0f, fx + fw, 0f, intArrayOf(0x00E5E7EB, 0xFFE5E7EB.toInt(), 0x00E5E7EB), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
            fogPaint.alpha = (op * 255).roundToInt()
            c.drawRect(fx, top + (fg.fy * h).toFloat() * s, fx + fw, top + (fg.fy * h + 3).toFloat() * s, fogPaint)
        }
        val period = lastPeriod
        for (i in 0 until rain) {
            if (period > 0) {
                // Looping: each drop falls a whole number of times per loop.
                val span = h + 8.0
                val prog = (dropPhase[i] + tick.toDouble() * dropLaps[i] / period) % 1.0
                val y = prog * span - 4
                val x = dropX[i] * (w + 10) - 10 + lastSlant * prog * span / 4.2
                px.rect(x.toFloat(), y.toFloat(), 1f, 3.5f, 0x8093C5FD.toInt())
            } else {
                val d = drops[i]
                px.rect(d.x.toFloat(), d.y.toFloat(), 1f, 3.5f, 0x8093C5FD.toInt())
            }
        }
        for (i in 0 until snow) {
            if (period > 0) {
                val span = h + 2.0
                val prog = (flakePhase[i] + tick.toDouble() / period) % 1.0
                val y = prog * span - 2
                val x = flakeX[i] * w + 1.5 * sin(tick * 2 * PI / period + flakePh[i]) + lastSlant * y / 4
                px.rect(x.toFloat(), y.toFloat(), 1.6f, 1.6f, 0xC0E4E4E7.toInt())
            } else {
                val f = flakes[i]
                px.rect((f.x + 1.5 * sin(tick / 9.0 + f.ph) + lastSlant * f.y / 4).toFloat(), f.y.toFloat(), 1.6f, 1.6f, 0xC0E4E4E7.toInt())
            }
        }
        if (groundVisible) px.rect(0f, h - 1.5f, w, 1.5f, groundColor)
        if (flashOp > 0) px.rect(0f, 0f, w, h, 0xFFF8FAFC.toInt(), flashOp)
        c.restore()

        // Opacity mask: the sky fades into the left and right edges.
        maskPaint.shader = LinearGradient(left, 0f, left + pw, 0f,
            intArrayOf(0x00000000, 0xFF000000.toInt(), 0xFF000000.toInt(), 0x00000000), floatArrayOf(0f, 0.1f, 0.9f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(left, top, left + pw, top + ph, maskPaint)
        c.restore()
        c.restore()
    }

    /** True when the sky moves by itself (precipitation, stars, lightning) and needs a loop. */
    val animated: Boolean get() = rain > 0 || snow > 0 || starOp > 0.02 || kind.storm

    val isNightSky: Boolean get() = starOp > 0.02

    fun twinkleTick(t: Int) { tick = t }
}
