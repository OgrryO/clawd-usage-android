package io.github.davidx3d.clawdusage.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import io.github.davidx3d.clawdusage.clawd.Clawd
import io.github.davidx3d.clawdusage.clawd.MASCOT_W
import io.github.davidx3d.clawdusage.data.Lang
import io.github.davidx3d.clawdusage.data.Prefs
import io.github.davidx3d.clawdusage.data.Snapshot
import io.github.davidx3d.clawdusage.render.Card
import io.github.davidx3d.clawdusage.render.CardModel
import io.github.davidx3d.clawdusage.render.CardSize
import io.github.davidx3d.clawdusage.sky.Sky
import io.github.davidx3d.clawdusage.widget.WidgetRender
import kotlin.math.roundToInt

/**
 * The desktop window, alive: the same card the widgets show, with Clawd and the sky
 * running on their real timer (60/90 ms) and reacting to touch like to the mouse.
 */
@SuppressLint("ViewConstructor")
class LiveCardView(context: Context) : View(context) {
    private val lctx = Lang.ctx(context)
    private val prefs = Prefs(context)
    private var snap: Snapshot = prefs.snapshot
    private var model: CardModel = CardModel.build(lctx, snap, prefs)
    private var card: Card? = null
    private var running = false
    private var touching = false
    private var fingerX = -1f

    val brain: Clawd = shared ?: Clawd(labels = { Lang.label(lctx, it) }).also { shared = it; it.startEntrance(); it.dozeMinutes = 10.0 }
    val sky: Sky = sharedSky ?: Sky().also { sharedSky = it }

    fun setSnapshot(s: Snapshot) {
        snap = s
        model = CardModel.build(lctx, s, prefs)
        WidgetRender.feedMood(brain, s, prefs)
        card = null
        requestLayout(); invalidate()
    }

    /** Settings or developer overrides changed. */
    fun reload() {
        brain.labels = { Lang.label(lctx, it) }
        model = CardModel.build(lctx, snap, prefs)
        brain.force = prefs.devMood.ifEmpty { null }
        if (prefs.devMood.isEmpty() && brain.demo < 0) brain.forceCrit = false
        brain.forceHearts = prefs.devHearts.takeIf { it >= 0 }
        sky.force = prefs.devPhase.ifEmpty { null }
        sky.forceWx = prefs.devWeather.takeIf { it >= 0 }
        card = null
        requestLayout(); invalidate()
    }

    init { reload(); WidgetRender.feedMood(brain, snap, prefs) }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val probe = Card(CardSize.LARGE, w, 100000, model)
        setMeasuredDimension(w, (probe.contentHu * probe.s).roundToInt())
    }

    private fun card(): Card {
        val c = card
        if (c != null && c.widthPx == width && c.heightPx == height) return c
        return Card(CardSize.LARGE, width, height, model).also { card = it }
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            // Not laid out yet: wait for a real size instead of stepping Clawd on a 0x0 card.
            if (width <= 0 || height <= 0) { postDelayed(this, brain.tickMs); return }
            val c = card()
            val look: Int? = if (touching && fingerX >= 0) {
                val cx = (c.areaLeft + brain.x.toFloat() + MASCOT_W / 2) * c.s
                if (fingerX > cx + 10 * c.s) 1 else if (fingerX < cx - 10 * c.s) -1 else 0
            } else null
            brain.step(c.mascotSpanU.toDouble(), look, touching)
            if (prefs.showSky) sky.step(c.skyWU, c.skyHU, WidgetRender.skyInput(snap))
            invalidate()
            postDelayed(this, brain.tickMs)
        }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); running = true; post(tick) }
    override fun onDetachedFromWindow() { running = false; removeCallbacks(tick); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) {
        super.onWindowVisibilityChanged(v)
        // Animation runs only while visible - no CPU spent in the background.
        val run = v == VISIBLE && isAttachedToWindow
        if (run && !running) { running = true; post(tick) } else if (!run) { running = false; removeCallbacks(tick) }
    }

    override fun onDraw(canvas: Canvas) {
        if (width <= 0 || height <= 0) return
        val c = card()
        c.draw(canvas, if (prefs.showSky && prefs.showMascot) sky else null, if (prefs.showMascot) brain.out else null)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { touching = true; fingerX = e.x; parent?.requestDisallowInterceptTouchEvent(false) }
            MotionEvent.ACTION_MOVE -> fingerX = e.x
            MotionEvent.ACTION_UP -> {
                val c = card()
                if (c.mascotHit(brain.out).contains(e.x, e.y)) { brain.click(); performClick() }
                touching = false
            }
            MotionEvent.ACTION_CANCEL -> touching = false
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }

    companion object {
        // One Clawd for the app's lifetime: he keeps his place across screens and rotations.
        private var shared: Clawd? = null
        private var sharedSky: Sky? = null

        /** The preview's Clawd, for the playground buttons. */
        fun sharedBrain(): Clawd? = shared
    }
}
