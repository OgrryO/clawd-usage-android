package io.github.davidx3d.clawdusage.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import io.github.davidx3d.clawdusage.clawd.CLAWD_BODY
import io.github.davidx3d.clawdusage.clawd.CLAWD_EYES
import io.github.davidx3d.clawdusage.clawd.CLAWD_FX
import io.github.davidx3d.clawdusage.clawd.CLAWD_SAND
import io.github.davidx3d.clawdusage.clawd.CLAWD_SOUL
import io.github.davidx3d.clawdusage.clawd.CLAWD_SWEAT
import io.github.davidx3d.clawdusage.clawd.ConfettiColors
import io.github.davidx3d.clawdusage.clawd.HEART_OFF
import io.github.davidx3d.clawdusage.clawd.HEART_ON
import io.github.davidx3d.clawdusage.clawd.HEART_PX
import io.github.davidx3d.clawdusage.clawd.MASCOT_H
import io.github.davidx3d.clawdusage.clawd.MASCOT_SINK
import io.github.davidx3d.clawdusage.clawd.MascotGeometry
import io.github.davidx3d.clawdusage.clawd.MascotOut
import io.github.davidx3d.clawdusage.sky.Sky
import kotlin.math.max
import kotlin.math.min

/** Which blocks of the desktop window a widget size shows. */
enum class CardSize(val minWidth: Float, val week: Boolean, val scoped: Boolean, val extras: Boolean) {
    SMALL(150f, true, false, false),
    MEDIUM(240f, true, true, false),
    LARGE(262f, true, true, true),
}

/**
 * The window of widget.xaml, laid out in its own units (Border 262 wide, padding 12,10,12,11,
 * Segoe UI sizes) and drawn at [s] device pixels per unit. Line heights are Segoe UI's 1.33.
 */
class Card(val size: CardSize, val widthPx: Int, val heightPx: Int, model: CardModel) {
    private val m = model
    var s = 1f; private set
    var wu = 0f; private set
    var hu = 0f; private set

    // Positions in units.
    val x0 = 13f
    var cw = 0f; private set
    private var yTitle = 11f
    var yRow = 0f; private set
    val rowH = 30f * LH
    private var yBar = 0f; private var yReset = 0f; private var yWeek = 0f; private var yWeekBar = 0f
    private var yScoped = 0f; private var yScopedBar = 0f; private var yAct = 0f; private var yStatus = 0f; private var yFoot = 0f
    private var statusLayout: StaticLayout? = null
    private var status2Layout: StaticLayout? = null
    var areaLeft = 0f; private set
    val areaH get() = rowH + 3f
    private var pctW = 0f
    private var signW = 0f

    // The blocks below the week: the size's own, plus whatever else fits the widget's height.
    private var showScoped = size.scoped && m.scopedLabel != null
    private var showAct = size.extras && m.showActivity
    private var showStatus = size.extras && m.showStatus
    private var showFoot = size.extras

    init { layout() }

    private fun contentHeight(statusLines: Int, status2Lines: Int): Float {
        var h = 11f + 9.5f * LH + 6f + rowH + 4f + 6f + 7f + 11f * LH
        if (size.week) h += 9f + 10f * LH + 4f + 4f
        if (showScoped) h += 7f + 10f * LH + 4f + 4f
        if (showAct) h += 10f + 10f * LH
        if (showStatus) h += 10f + statusLines * 10.5f * LH + status2Lines * 10f * LH
        if (showFoot) h += 7f + 9f * LH
        return h + 12f
    }

    /** Height of the window's content in units - what SizeToContent would give. */
    var contentHu = 0f; private set

    private fun fitExtras() {
        val sw = widthPx / size.minWidth
        fun fits() = contentHeight(1, if (m.statusText2.isNotEmpty()) 1 else 0) * sw <= heightPx
        val extras = listOf<Pair<() -> Boolean, (Boolean) -> Unit>>(
            { m.scopedLabel != null && !showScoped } to { v -> showScoped = v },
            { m.showActivity && !showAct } to { v -> showAct = v },
            { m.showStatus && !showStatus } to { v -> showStatus = v },
            { !showFoot } to { v -> showFoot = v },
        )
        for ((want, set) in extras) {
            if (!want()) continue
            set(true)
            if (!fits()) { set(false); break }
        }
    }

    private fun layout() {
        fitExtras()
        var lines = 1; var lines2 = if (m.statusText2.isNotEmpty()) 1 else 0
        for (pass in 0..1) {
            val hc = contentHeight(lines, lines2)
            contentHu = hc
            s = min(widthPx / size.minWidth, heightPx / hc)
            wu = widthPx / s; hu = heightPx / s
            cw = wu - 26f
            if (!showStatus) break
            statusLayout = wrap(m.statusText, 10.5f, (cw - 13f), 2, m.statusFg)
            status2Layout = if (m.statusText2.isNotEmpty()) wrap(m.statusText2, 10f, (cw - 13f), 1, Pal.DIM) else null
            val nl = statusLayout!!.lineCount; val nl2 = status2Layout?.lineCount ?: 0
            if (nl == lines && nl2 == lines2) break
            lines = nl; lines2 = nl2
        }
        yRow = yTitle + 9.5f * LH + 6f
        yBar = yRow + rowH + 4f
        yReset = yBar + 6f + 7f
        var y = yReset + 11f * LH
        if (size.week) { yWeek = y + 9f; yWeekBar = yWeek + 10f * LH + 4f; y = yWeekBar + 4f }
        if (showScoped) { yScoped = y + 7f; yScopedBar = yScoped + 10f * LH + 4f; y = yScopedBar + 4f }
        if (showAct) { yAct = y + 10f; y = yAct + 10f * LH }
        if (showStatus) { yStatus = y + 10f; y = yStatus + (statusLayout?.height ?: 0) / s + (status2Layout?.height ?: 0) / s }
        // The footer sits at the bottom when the widget is taller than the window.
        yFoot = max(y + 7f, hu - 12f - 9f * LH)

        pctW = text(30f, LIGHT).measureText(m.pctText) / s
        signW = text(14f, REGULAR).measureText("%") / s
        areaLeft = x0 + pctW + 2f + signW + 10f
    }

    private fun text(sizeU: Float, face: Typeface, color: Int = 0xFFFFFFFF.toInt()) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = face; textSize = sizeU * s; this.color = color
    }

    private fun wrap(t: String, sizeU: Float, widthU: Float, maxLines: Int, color: Int): StaticLayout {
        val p = text(sizeU, REGULAR, color)
        return StaticLayout.Builder.obtain(t, 0, t.length, p, max(1, (widthU * s).toInt()))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(sizeU * s * (LH - 1.17f), 1f)
            .setIncludePad(false)
            .setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
            .build()
    }

    /** Draws a one-line TextBlock whose box (height = size x 1.33) starts at [topU]. */
    private fun drawLine(c: Canvas, t: String, xU: Float, topU: Float, sizeU: Float, face: Typeface, color: Int,
                         right: Boolean = false, maxWU: Float = 0f) {
        val p = text(sizeU, face, color)
        var str = t
        if (maxWU > 0f) str = TextUtils.ellipsize(t, p, maxWU * s, TextUtils.TruncateAt.END).toString()
        val fm = p.fontMetrics
        val box = sizeU * LH * s
        val base = topU * s + (box - (fm.descent - fm.ascent)) / 2f - fm.ascent
        val x = if (right) xU * s - p.measureText(str) else xU * s
        c.drawText(str, x, base, p)
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun bar(c: Canvas, yU: Float, hU: Float, frac: Float, color: Int, pace: Float? = null) {
        val r = hU / 2f * s
        fill.color = Pal.TRACK
        c.drawRoundRect(RectF(x0 * s, yU * s, (x0 + cw) * s, (yU + hU) * s), r, r, fill)
        if (frac > 0f) {
            fill.color = color
            c.drawRoundRect(RectF(x0 * s, yU * s, (x0 + cw * frac) * s, (yU + hU) * s), r, r, fill)
        }
        // Even-pace tick: a thin line across the bar, no text.
        if (pace != null) {
            val w = 1.5f
            val x = (x0 + w / 2f + (cw - w) * pace) * s
            fill.color = Pal.PACE
            c.drawRect(x - w / 2f * s, (yU - 1.5f) * s, x + w / 2f * s, (yU + hU + 1.5f) * s, fill)
        }
    }

    /** Border 10 corner radius, #1A1A1E, 1-unit #33FFFFFF border. */
    fun drawBackground(c: Canvas) {
        val r = 10f * s
        fill.color = Pal.CARD
        c.drawRoundRect(RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat()), r, r, fill)
        val st = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = max(1f, s); color = Pal.BORDER }
        c.drawRoundRect(RectF(st.strokeWidth / 2, st.strokeWidth / 2, widthPx - st.strokeWidth / 2, heightPx - st.strokeWidth / 2), r, r, st)
    }

    /** Sky rectangle in pixels: across the whole row, 3 units below it. */
    fun skyRect() = RectF(x0 * s, yRow * s, (x0 + cw) * s, (yRow + rowH + 3f) * s)
    val skyWU get() = cw
    val skyHU get() = rowH + 3f
    fun drawSky(c: Canvas, sky: Sky) = sky.draw(c, x0 * s, yRow * s, s)

    /** Everything that does not move: texts, bars, status. */
    fun drawStatic(c: Canvas) {
        drawLine(c, m.title, x0, yTitle, 9.5f, SEMIBOLD, Pal.TITLE)

        // The big number, light, with a small "%" sitting 7 units above the row bottom.
        val pp = text(30f, LIGHT, m.pctColor)
        val fm = pp.fontMetrics
        val base = (yRow + rowH) * s - (rowH * s - (fm.descent - fm.ascent)) / 2f - fm.descent
        c.drawText(m.pctText, x0 * s, base, pp)
        drawLine(c, "%", x0 + pctW + 2f, yRow + rowH - 7f - 14f * LH, 14f, REGULAR, Pal.DIM)

        bar(c, yBar, 6f, m.sessionFrac, m.sessionColor, m.sessionPace)
        drawLine(c, m.resetLine, x0, yReset, 11f, REGULAR, Pal.TEXT, maxWU = cw)

        if (size.week) {
            val rw = text(10f, REGULAR).measureText(m.weekLine) / s
            drawLine(c, m.weekLabel, x0, yWeek + (10f - 9f) * LH / 2, 9f, SEMIBOLD, Pal.LABEL, maxWU = cw - rw - 6f)
            drawLine(c, m.weekLine, x0 + cw, yWeek, 10f, REGULAR, Pal.DIM, right = true)
            bar(c, yWeekBar, 4f, m.weekFrac, Pal.WEEK, m.weekPace)
        }
        if (showScoped) {
            val rw = text(10f, REGULAR).measureText(m.scopedLine) / s
            drawLine(c, m.scopedLabel!!, x0, yScoped + (10f - 9f) * LH / 2, 9f, SEMIBOLD, Pal.LABEL, maxWU = cw - rw - 6f)
            drawLine(c, m.scopedLine, x0 + cw, yScoped, 10f, REGULAR, Pal.DIM, right = true)
            bar(c, yScopedBar, 4f, m.scopedFrac, Pal.SCOPED, m.scopedPace)
        }
        if (showAct) {
            val lw = text(9f, SEMIBOLD).measureText(m.activityLabel) / s
            drawLine(c, m.activityLabel, x0, yAct + (10f - 9f) * LH / 2, 9f, SEMIBOLD, Pal.LABEL)
            drawLine(c, m.activityLine, x0 + cw, yAct, 10f, REGULAR, Pal.DIM, right = true, maxWU = cw - lw - 8f)
        }
        if (showStatus) {
            fill.color = m.statusDot
            c.drawCircle((x0 + 3.5f) * s, (yStatus + 4f + 3.5f) * s, 3.5f * s, fill)
            c.save(); c.translate((x0 + 13f) * s, yStatus * s)
            statusLayout?.draw(c)
            status2Layout?.let { c.translate(0f, (statusLayout?.height ?: 0).toFloat()); it.draw(c) }
            c.restore()
        }
        if (showFoot) {
            val sw = text(9f, REGULAR).measureText(m.stamp) / s
            if (m.showAccount) drawLine(c, m.accountText, x0, yFoot, 9f, REGULAR, m.accountColor, maxWU = cw - sw - 8f)
            drawLine(c, m.stamp, x0 + cw, yFoot, 9f, REGULAR, Pal.FOOT, right = true)
        }
    }

    // ---- hearts: three cells 7x6 at 1.4, 2.5 apart, right-aligned in the title row ----
    private val heartsW = 3 * 7 * HEART_PX + 2 * 2.5f
    fun heartsRect(pad: Float = 3f): RectF {
        val l = x0 + cw - heartsW; val t = yTitle + (9.5f * LH - 6 * HEART_PX) / 2
        return RectF((l - pad) * s, (t - pad) * s, (l + heartsW + pad) * s, (t + 6 * HEART_PX + pad) * s)
    }

    fun drawHearts(c: Canvas, o: MascotOut) {
        if (!o.heartsVisible) return
        val l = x0 + cw - heartsW; val t = yTitle + (9.5f * LH - 6 * HEART_PX) / 2
        val px = Px(c, s, 0f, 0f)
        val full = MascotGeometry.heart(6); val half = MascotGeometry.heart(3)
        for (i in 0 until 3) {
            val cx = l + i * (7 * HEART_PX + 2.5f)
            val k = o.heartsBeat
            // Scale around the cell center, as RenderTransformOrigin 0.5,0.5.
            val ox = cx + 3.5f * HEART_PX * (1 - k); val oy = t + 3f * HEART_PX * (1 - k)
            px.rects(full, ox, oy, HEART_OFF, 1f, k)
            val hh = o.heartsShow - 2 * i
            if (hh >= 2) px.rects(full, ox, oy, HEART_ON, 1f, k) else if (hh == 1) px.rects(half, ox, oy, HEART_ON, 1f, k)
        }
    }

    // ---- mascot: the MascotArea canvas, right of the number ----
    val mascotSpanU get() = max(0f, wu - 13f - areaLeft - 36f)

    /** The region the mascot and its effects may cover, in pixels. */
    fun mascotLayerRect() = RectF(max(1f, areaLeft - 16f) * s, 1f * s, (wu - 1f) * s, (yRow + areaH) * s)

    fun drawMascot(c: Canvas, o: MascotOut) {
        val a = areaH
        val ax = areaLeft; val ay = yRow
        c.save()
        c.clipRect(1f * s, 1f * s, (wu - 1f) * s, (yRow + a) * s)
        val px = Px(c, s, ax * s, ay * s)
        val geo = o.geo
        if (geo != null) {
            val mx = o.rx; val my = a - (o.lift - MASCOT_SINK) - MASCOT_H
            val mp = Px(c, s, Math.round((ax + mx) * s).toFloat(), Math.round((ay + my) * s).toFloat())
            drawDot(c, (ax + mx) * s, (ay + my) * s, o)
            if (o.sweatVisible) mp.rect(o.sweatLeft, o.sweatTop, 3f, 4.5f, CLAWD_SWEAT, o.sweatOpacity)
        }
        if (o.zVisible) {
            val p = text(o.zSize, SEMIBOLD, withAlpha(Pal.DIM, o.zOpacity))
            val fm = p.fontMetrics
            val boxH = o.zSize * LH * s
            val bottom = (ay + a - o.zBottom) * s
            c.drawText("z", (ax + o.zLeft) * s, bottom - boxH + (boxH - (fm.descent - fm.ascent)) / 2 - fm.ascent, p)
        }
        if (o.bubble.isNotEmpty()) {
            val p = text(11f, BOLD, o.bubbleColor)
            val fm = p.fontMetrics
            val boxH = 11f * LH * s
            val bottom = (ay + a - o.bubbleBottom) * s
            val tw = p.measureText(o.bubble)
            c.drawText(o.bubble, (ax + o.bubbleLeft + 6f) * s - tw / 2, bottom - boxH + (boxH - (fm.descent - fm.ascent)) / 2 - fm.ascent, p)
        }
        if (o.loveVisible) px.rects(MascotGeometry.heart(6), o.loveLeft, a - o.loveBottom - 6 * HEART_PX, HEART_ON, o.loveOpacity)
        if (o.soulVisible) px.rects(o.soulRects, o.soulLeft, a - o.soulLiftTop, CLAWD_SOUL, o.soulOpacity)
        if (o.tag.isNotEmpty()) drawLine(c, o.tag, ax, ay - 0f, 8f, REGULAR, Pal.LABEL)
        for (i in 0 until 12) if (o.confVisible[i]) {
            px.rect(o.confLeft[i], a - o.confBottom[i] - 2.5f, o.confWidth[i], 2.5f, ConfettiColors[i % ConfettiColors.size])
        }
        for (i in 0 until 3) if (o.dustVisible[i]) px.rect(o.dustLeft[i], a - o.dustBottom[i] - 2f, 2f, 2f, Pal.DIM, o.dustOpacity[i])
        c.restore()
    }

    // A compact six-lobed, glossy cloud character, inspired by the user's white Dot.
    private fun drawDot(c: Canvas, left: Float, top: Float, o: MascotOut) {
        val w = 34f * s; val h = 30f * s
        c.save(); c.translate(left, top - 2f*s)
        val shape = Path().apply {
            moveTo(w*.50f, h*.07f)
            cubicTo(w*.65f, -h*.03f, w*.77f,h*.04f,w*.82f,h*.18f)
            cubicTo(w*.99f,h*.17f,w*1.04f,h*.39f,w*.94f,h*.49f)
            cubicTo(w*1.07f,h*.64f,w*.95f,h*.84f,w*.79f,h*.84f)
            cubicTo(w*.73f,h*1.04f,w*.53f,h*1.07f,w*.44f,h*.94f)
            cubicTo(w*.24f,h*1.04f,w*.06f,h*.91f,w*.09f,h*.72f)
            cubicTo(-w*.03f,h*.58f,-w*.01f,h*.42f,w*.11f,h*.35f)
            cubicTo(w*.03f,h*.17f,w*.24f,h*.02f,w*.34f,h*.14f)
            cubicTo(w*.39f,h*.04f,w*.45f,h*.03f,w*.50f,h*.07f)
            close()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = RadialGradient(w*.30f,h*.25f,w*.81f,intArrayOf(0xFFFFFFFF.toInt(),0xFFE6E8F3.toInt(),0xFFB7BACB.toInt()),floatArrayOf(0f,.65f,1f),Shader.TileMode.CLAMP)
        c.drawPath(shape,p); p.shader=null; p.color=0xFF17171A.toInt()
        val eyeH=when(o.dotEyes) {
            "closed", "blink" -> h*.045f
            "focus" -> h*.13f
            "wide", "gasp" -> h*.30f
            "happy" -> h*.12f
            else -> h*.24f
        }
        val eyeY=h*.45f
        for (base in listOf(w*.37f,w*.62f)) {
            val x = base + o.dotLook.coerceIn(-1,1)*w*.035f
            if (o.dotEyes == "x") {
                p.strokeWidth = s*1.6f; p.strokeCap = Paint.Cap.ROUND
                c.drawLine(x-w*.045f,eyeY-h*.075f,x+w*.045f,eyeY+h*.075f,p)
                c.drawLine(x+w*.045f,eyeY-h*.075f,x-w*.045f,eyeY+h*.075f,p)
            } else c.drawOval(RectF(x-w*.055f,eyeY-eyeH/2,x+w*.055f,eyeY+eyeH/2),p)
        }
        c.restore()
    }

    /** Where Clawd is, in pixels - to tell a tap on him from a tap on the card. */
    fun mascotHit(o: MascotOut): RectF {
        val l = (areaLeft + o.rx) * s; val t = (yRow + areaH - (o.lift - MASCOT_SINK) - MASCOT_H) * s
        return RectF(l - 6 * s, t - 6 * s, l + 42 * s, t + MASCOT_H * s + 4 * s)
    }

    fun draw(c: Canvas, sky: Sky?, o: MascotOut?, background: Boolean = true) {
        if (background) drawBackground(c)
        if (sky != null) drawSky(c, sky)
        drawStatic(c)
        if (o != null) { drawHearts(c, o); drawMascot(c, o) }
    }

    companion object {
        const val LH = 1.33f
        val LIGHT: Typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        val REGULAR: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
        val SEMIBOLD: Typeface = Typeface.create(Typeface.create("sans-serif", Typeface.NORMAL), 600, false)
        val BOLD: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
}
