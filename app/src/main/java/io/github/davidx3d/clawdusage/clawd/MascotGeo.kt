package io.github.davidx3d.clawdusage.clawd

import kotlin.math.max
import kotlin.math.min

/** A rectangle in mascot units (WPF device-independent pixels of the original). */
class URect(val x: Float, val y: Float, val w: Float, val h: Float)

class MascotGeo(val body: List<URect>, val eyes: List<URect>, val fx: List<URect>, val sand: List<URect>)

/** One frame of the mascot: everything Get-MascotGeo looks at plus the overlays. */
class MFrame {
    var feet = "both"; var look = 0; var eyes = "open"; var arms = "down"; var flip = false
    var lift = 0.0; var off = 0; var x = 0; var facing = ""; var poof = ""; var shadow = ""
    var soul = 0.0; var soulT = 0; var dig = 0; var spray = 0

    fun key() = "$eyes|$arms|$feet|$look|$flip|$off|$x|$facing|$poof|$shadow|$dig|$spray"
}

// Port of Get-MascotGeo (lib/mascot.ps1).
object MascotGeometry {
    private val cache = HashMap<String, MascotGeo>()

    fun get(f: MFrame): MascotGeo {
        val key = f.key()
        cache[key]?.let { return it }

        val w = 2 * CLAWD_COLS; val h = 4 * CLAWD_ROWS
        // 0 - empty, 1 - body, 2 - black (eyes and face).
        val g = Array(w) { IntArray(h) }
        // Glyphs into cells: mode 'eyes' - black background, 'lid' - black glyph on body color.
        fun paint(glyphs: String, col: Int, row: Int, mode: String) {
            for (i in glyphs.indices) {
                val c = glyphs[i]
                val fg = if (mode == "lid") 2 else 1
                val bg = when (mode) { "eyes" -> 2; "lid" -> 1; else -> 0 }
                for (sy in 0 until 4) for (sx in 0 until 2) {
                    val on = if (c == '▂') sy == 3 else {
                        val bit = (if (sy < 2) 1 else 4) * (if (sx != 0) 2 else 1)
                        ((ClawdQuad[c] ?: 0) and bit) != 0
                    }
                    val v = if (on) fg else bg
                    if (v != 0) g[2 * (col + i) + sx][4 * row + sy] = v
                }
            }
        }

        if (f.facing.isNotEmpty()) {
            val rows = ClawdFacing.getValue(f.facing)
            for (r in 0..2) {
                val fr = rows[r]
                paint(fr.glyphs.substring(0, fr.from), 0, r, "")
                paint(fr.glyphs.substring(fr.from, fr.to), fr.from, r, "eyes")
                paint(fr.glyphs.substring(fr.to), fr.to, r, "")
            }
        } else {
            val a = ClawdArms.getValue(f.arms)
            paint(a.r1L, 0, 0, "")
            paint("██████", 2, 0, "eyes")
            paint(a.r1R, 8, 0, "")
            paint(a.r2L, 0, 1, "")
            paint("█████", 2, 1, "eyes")
            paint(a.r2R, 7, 1, "")
            paint(ClawdFeet.getValue(f.feet), 0, 2, "")

            // Looking sideways with normal eyes - ready-made Claude Code poses,
            // for other expressions just shift the pupils.
            var eyes = f.eyes; var shift = 0
            if (eyes == "open" && f.look < 0) eyes = "left"
            else if (eyes == "open" && f.look > 0) eyes = "right"
            else if (eyes !in setOf("open", "left", "right", "wink")) shift = f.look
            val sh = EyeShapes.getValue(eyes).split(';')
            val ex = intArrayOf(4, 12)
            for (k in 0 until 2) {
                for (pt in sh[min(k, sh.size - 1)].split(' ')) {
                    val (dx, dy) = pt.split(',').map { it.toInt() }
                    val xx = ex[k] + dx + shift
                    if (xx in 0 until w && dy in 0 until h) g[xx][dy] = 2
                }
            }
            // Yawn: squeezed-shut eyes plus an open mouth.
            if (eyes == "yawn" || eyes == "gasp") for (x in 8..10) { g[x][4] = 2; g[x][5] = 2 }
        }

        val body = ArrayList<URect>(); val eyeG = ArrayList<URect>()
        val fx = ArrayList<URect>(); val sand = ArrayList<URect>()
        // Lowered by off rows and shifted by x cells; anything outside the frame is clipped.
        // What sank into the burrow is clipped at the ground - the edge of the empty lower half-row.
        val oy = 4 * f.off + f.dig; val ox = 2 * f.x
        val lim = if (f.dig > 0) h - 2 else h
        for (y in 0 until h) {
            // Flipped - lying on its back, legs up (the empty lower half-row does not count).
            var sy = y
            if (f.flip) { if (y >= h - 2) continue else sy = h - 3 - y }
            val yy = sy + oy
            if (yy < 0 || yy >= lim) continue
            var x = 0
            while (x < w) {
                val c = g[x][y]
                if (c == 0) { x++; continue }
                // Merge adjacent same-color pixels into one rectangle.
                val x0 = x
                while (x < w && g[x][y] == c) x++
                val l = max(0, x0 + ox); val rr = min(w, x + ox)
                if (rr <= l) continue
                val rect = URect(l * MASCOT_PX, yy * MASCOT_PY, (rr - l) * MASCOT_PX, MASCOT_PY)
                if (c == 2) eyeG += rect else body += rect
            }
        }
        // Dust "·" and "~" at the edges of the bottom row while crouched.
        if (f.poof.isNotEmpty() && f.off > 0) {
            for (cx in intArrayOf(0, w - 2)) {
                val pts = if (f.poof == "dot") listOf(floatArrayOf(0.6f, 9.4f, 0.8f, 0.9f))
                else listOf(floatArrayOf(0.0f, 9.6f, 0.7f, 0.6f), floatArrayOf(0.7f, 9.1f, 0.6f, 0.6f), floatArrayOf(1.3f, 9.6f, 0.7f, 0.6f))
                for (p in pts) fx += URect((cx + p[0]) * MASCOT_PX, p[1] * MASCOT_PY, p[2] * MASCOT_PX, p[3] * MASCOT_PY)
            }
        }
        // Shadow "▁" under the hopping coin.
        if (f.shadow.isNotEmpty()) {
            val (sc, sw) = if (f.shadow == "wide") 6 to 6 else 8 to 2
            fx += URect(sc * MASCOT_PX, (h - 0.5f) * MASCOT_PY, sw * MASCOT_PX, 0.5f * MASCOT_PY)
        }
        // Sand mound over the burrow: a strip along the ground and piles at the sides where dug.
        fun px(x: Float, y: Float, ww: Float, hh: Float) { sand += URect(x * MASCOT_PX, y * MASCOT_PY, ww * MASCOT_PX, hh * MASCOT_PY) }
        val dig = f.dig
        if (dig >= 1) px(-2f, (h - 3).toFloat(), (w + 4).toFloat(), 1f)
        if (dig >= 2) px(-1f, (h - 4).toFloat(), (w + 2).toFloat(), 1f)
        if (dig >= 3) { px(-1f, (h - 5).toFloat(), 2f, 1f); px((w - 1).toFloat(), (h - 5).toFloat(), 2f, 1f) }
        // Sand grains fly in an arc from under the legs to both sides.
        if (f.spray > 0) {
            val s = f.spray
            for (k in 0..1) {
                val d = s + 2 * k
                val sx = 1.5f + 0.9f * d; val syy = (h - 4) - 0.9f * d * (5 - d) / 2f
                px(-sx, syy, 0.8f, 0.8f)
                px(w - 0.8f + sx, syy, 0.8f, 0.8f)
            }
        }
        val geo = MascotGeo(body, eyeG, fx, sand)
        cache[key] = geo
        return geo
    }

    private val heartCache = HashMap<Int, List<URect>>()

    /** Heart geometry up to column [maxCol] (6 - whole heart, 3 - left half). */
    fun heart(maxCol: Int): List<URect> = heartCache.getOrPut(maxCol) {
        val l = ArrayList<URect>()
        for (y in HeartRows.indices) for (x in 0..maxCol) {
            if (HeartRows[y][x] != '#') continue
            l += URect(x * HEART_PX, y * HEART_PX, HEART_PX, HEART_PX)
        }
        l
    }

    /** Pixel art rows to merged rectangles, as New-PixelGeo in lib/sky.ps1. */
    fun pixels(rows: List<String>, px: Float, on: Char = '#'): List<URect> {
        val l = ArrayList<URect>()
        for (y in rows.indices) {
            var x = 0
            val row = rows[y]
            while (x < row.length) {
                if (row[x] != on) { x++; continue }
                val x0 = x
                while (x < row.length && row[x] == on) x++
                l += URect(x0 * px, y * px, (x - x0) * px, px)
            }
        }
        return l
    }
}
