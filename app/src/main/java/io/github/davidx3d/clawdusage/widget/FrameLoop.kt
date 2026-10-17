package io.github.davidx3d.clawdusage.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** One frame: a (shared) bitmap and where it goes inside the layer, in pixels. */
class Frame(val bitmap: Int, val left: Int, val top: Int)

/**
 * Renders frames of one layer of the card, crops each to what was drawn and shares
 * identical ones - a home-screen widget cannot run a timer, so the animation goes to
 * the launcher as a ViewFlipper of ready frames, and memory is what limits it.
 */
class FrameLoop(val layer: RectF, private val density: Int) {
    val w = max(1, layer.width().roundToInt())
    val h = max(1, layer.height().roundToInt())
    private val scratch = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(scratch)
    private val px = IntArray(w * h)

    val bitmaps = ArrayList<Bitmap>()
    val frames = ArrayList<Frame>()
    private val seen = HashMap<Int, MutableList<Int>>()
    var bytes = 0L; private set

    /** Draws a frame with [draw] in card pixel coordinates and adds it to the loop. */
    fun add(crop: Boolean = true, draw: (Canvas) -> Unit) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        canvas.save()
        canvas.translate(-layer.left, -layer.top)
        draw(canvas)
        canvas.restore()
        scratch.getPixels(px, 0, w, 0, 0, w, h)
        var l = 0; var t = 0; var r = w; var b = h
        if (crop) {
            l = w; t = h; r = -1; b = -1
            for (y in 0 until h) {
                val row = y * w
                for (x in 0 until w) if (px[row + x] != 0) {
                    if (x < l) l = x; if (x > r) r = x
                    if (y < t) t = y; if (y > b) b = y
                }
            }
            if (r < 0) { l = 0; t = 0; r = 0; b = 0 } else { r++; b++ }
            r = max(r, l + 1); b = max(b, t + 1)
        }
        val cw = r - l; val ch = b - t
        val cut = IntArray(cw * ch)
        for (y in 0 until ch) System.arraycopy(px, (t + y) * w + l, cut, y * cw, cw)
        val hash = 31 * (31 * cut.contentHashCode() + cw) + ch
        val same = seen[hash]?.firstOrNull { i ->
            val bm = bitmaps[i]
            bm.width == cw && bm.height == ch && IntArray(cw * ch).also { bm.getPixels(it, 0, cw, 0, 0, cw, ch) }.contentEquals(cut)
        }
        val idx = same ?: run {
            val bm = Bitmap.createBitmap(cut, cw, ch, Bitmap.Config.ARGB_8888)
            bm.density = density
            bitmaps += bm
            bytes += bm.allocationByteCount
            seen.getOrPut(hash) { ArrayList() } += bitmaps.size - 1
            bitmaps.size - 1
        }
        frames += Frame(idx, l, t)
    }

    fun recycleScratch() = scratch.recycle()
}

/** How much bitmap memory one widget update may carry (RemoteViews allows 1.5 x the screen). */
fun widgetBudget(widthPx: Int, heightPx: Int): Long = (min(1.5 * widthPx * heightPx * 4, 24e6) * 0.7).toLong()
