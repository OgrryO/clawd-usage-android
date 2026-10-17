package io.github.davidx3d.clawdusage.render

import android.graphics.Canvas
import android.graphics.Paint
import io.github.davidx3d.clawdusage.clawd.URect
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Draws in the original's units (WPF device-independent pixels) at [s] device pixels per
 * unit, from the origin ([ox], [oy]) in pixels. Rectangles snap to whole device pixels and
 * are drawn without anti-aliasing, so the pixel art stays crisp at any scale.
 */
class Px(val c: Canvas, val s: Float, val ox: Float, val oy: Float) {
    private val p = Paint().apply { isAntiAlias = false; style = Paint.Style.FILL }

    fun x(u: Float) = (ox + u * s).roundToInt()
    fun y(u: Float) = (oy + u * s).roundToInt()

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, alpha: Float = 1f) {
        if (w <= 0f || h <= 0f || alpha <= 0f) return
        val l = x(x); val t = y(y)
        val r = max(l + 1, x(x + w)); val b = max(t + 1, y(y + h))
        p.color = color
        p.alpha = (((color ushr 24) and 0xFF) * alpha.coerceIn(0f, 1f)).roundToInt()
        c.drawRect(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat(), p)
    }

    fun rects(list: List<URect>, dx: Float, dy: Float, color: Int, alpha: Float = 1f, scale: Float = 1f) {
        for (r in list) rect(dx + r.x * scale, dy + r.y * scale, r.w * scale, r.h * scale, color, alpha)
    }
}

fun argb(a: Int, r: Int, g: Int, b: Int) = (a shl 24) or (r shl 16) or (g shl 8) or b
fun cA(c: Int) = (c ushr 24) and 0xFF
fun cR(c: Int) = (c shr 16) and 0xFF
fun cG(c: Int) = (c shr 8) and 0xFF
fun cB(c: Int) = c and 0xFF

/** Mix-Color: linear blend, truncated to bytes like the original. */
fun mixColor(a: Int, b: Int, k0: Double): Int {
    val k = k0.coerceIn(0.0, 1.0)
    fun ch(x: Int, y: Int) = (x + (y - x) * k).toInt().coerceIn(0, 255)
    return argb(ch(cA(a), cA(b)), ch(cR(a), cR(b)), ch(cG(a), cG(b)), ch(cB(a), cB(b)))
}

/** Dim-Color: cloudiness - the color fades toward gray and darkens. */
fun dimColor(c: Int, g: Double): Int {
    val l = 0.3 * cR(c) + 0.59 * cG(c) + 0.11 * cB(c)
    val f = 1 - 0.3 * g
    fun ch(v: Int) = ((v + (l - v) * g) * f).toInt().coerceIn(0, 255)
    return argb(cA(c), ch(cR(c)), ch(cG(c)), ch(cB(c)))
}

fun withAlpha(c: Int, alpha: Float) = (c and 0x00FFFFFF) or (((cA(c) * alpha.coerceIn(0f, 1f)).roundToInt()) shl 24)
