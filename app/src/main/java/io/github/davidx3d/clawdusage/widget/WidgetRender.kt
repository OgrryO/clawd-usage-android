package io.github.davidx3d.clawdusage.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.Log
import android.util.TypedValue
import android.widget.RemoteViews
import io.github.davidx3d.clawdusage.R
import io.github.davidx3d.clawdusage.clawd.ClawdSeqs
import io.github.davidx3d.clawdusage.clawd.Clawd
import io.github.davidx3d.clawdusage.clawd.MASCOT_TICK_MS
import io.github.davidx3d.clawdusage.clawd.MascotOut
import io.github.davidx3d.clawdusage.data.Lang
import io.github.davidx3d.clawdusage.data.Prefs
import io.github.davidx3d.clawdusage.data.Snapshot
import io.github.davidx3d.clawdusage.data.activity
import io.github.davidx3d.clawdusage.render.Card
import io.github.davidx3d.clawdusage.render.CardModel
import io.github.davidx3d.clawdusage.render.CardSize
import io.github.davidx3d.clawdusage.sky.Sky
import io.github.davidx3d.clawdusage.sky.SunTimes
import io.github.davidx3d.clawdusage.sky.sunCalc
import io.github.davidx3d.clawdusage.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Builds and pushes the home-screen widgets. */
object WidgetRender {
    private const val TAG = "ClawdWidget"
    const val ACTION_TAP = "io.github.davidx3d.clawdusage.TAP"

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val jobs = HashMap<Int, Job>()
    private val lock = Mutex()

    val providers: List<Pair<Class<*>, CardSize>> = listOf(
        SmallWidget::class.java to CardSize.SMALL,
        MediumWidget::class.java to CardSize.MEDIUM,
        LargeWidget::class.java to CardSize.LARGE,
    )

    fun allIds(ctx: Context): List<Pair<Int, CardSize>> {
        val mgr = AppWidgetManager.getInstance(ctx)
        return providers.flatMap { (cls, size) -> mgr.getAppWidgetIds(ComponentName(ctx, cls)).map { it to size } }
    }

    /** Redraws every widget; [events] - let Clawd react to what changed (finished, reset...). */
    fun updateAll(ctx: Context, events: Boolean, onDone: (() -> Unit)? = null) {
        val ids = allIds(ctx)
        if (ids.isEmpty()) { onDone?.invoke(); return }
        var left = ids.size
        for ((id, size) in ids) update(ctx, id, size, events) { if (--left == 0) onDone?.invoke() }
    }

    /** (Re)draws one widget; [hook] runs on Clawd's brain before drawing (a tap...). */
    fun update(ctx: Context, id: Int, size: CardSize, events: Boolean, hook: ((Clawd) -> Unit)? = null, onDone: (() -> Unit)? = null) {
        synchronized(jobs) { jobs.remove(id)?.cancel() }
        val job = scope.launch {
            try { render(ctx.applicationContext, id, size, events, hook) }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { Log.e(TAG, "render $id", e) }
            finally { onDone?.invoke() }
        }
        synchronized(jobs) { jobs[id] = job }
    }

    private fun sizePx(ctx: Context, mgr: AppWidgetManager, id: Int, size: CardSize): Pair<Int, Int> {
        val o = mgr.getAppWidgetOptions(id)
        val d = ctx.resources.displayMetrics.density
        // Portrait: the narrow width and the tall height.
        var wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        var hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        if (wDp <= 0 || hDp <= 0) {
            wDp = when (size) { CardSize.SMALL -> 170; CardSize.MEDIUM -> 340; CardSize.LARGE -> 340 }
            hDp = when (size) { CardSize.SMALL -> 170; CardSize.MEDIUM -> 180; CardSize.LARGE -> 340 }
        }
        return (wDp * d).roundToInt() to (hDp * d).roundToInt()
    }

    fun skyInput(snap: Snapshot): Sky.Input {
        val now = System.currentTimeMillis()
        val wx = snap.weather?.takeIf { now - it.at < 3 * 3600_000L }
        val sun = snap.weather?.let { w -> if (w.sunrise != null && w.sunset != null) SunTimes(w.sunrise, w.sunset) else null }
            ?: snap.place?.let { sunCalc(it.lat, it.lon) } ?: SunTimes(420.0, 1140.0)
        return Sky.Input(sun, wx, snap.place?.lat)
    }

    /** Feeds what the limits say into Clawd: working, idle, asleep, finished, reset. */
    fun feedMood(brain: Clawd, snap: Snapshot, prefs: Prefs) {
        val act = snap.activity()
        val s = snap.usage?.session
        brain.setMood(if (act.state == "work") 1 else 0, 0, if (act.state == "sleep") 0 else 1, s?.pct, s?.resetsAt, prefs.critPercent)
        act.lastUse?.let { if (it > brain.idleSince) brain.idleSince = it }
    }

    private suspend fun render(ctx: Context, id: Int, size: CardSize, events: Boolean, hook: ((Clawd) -> Unit)?) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val prefs = Prefs(ctx)
        val lctx = Lang.ctx(ctx)
        val snap = prefs.snapshot
        val (wPx, hPx) = sizePx(ctx, mgr, id, size)
        val dm = ctx.resources.displayMetrics
        val card = Card(size, wPx, hPx, CardModel.build(lctx, snap, prefs))
        val span = card.mascotSpanU.toDouble()
        val animate = prefs.animateWidgets
        val showMascot = prefs.showMascot

        val brain: Clawd
        val pendingIntro: Boolean
        lock.withLock {
            brain = Clawd(labels = { Lang.label(lctx, it) })
            brain.dozeMinutes = 30.0
            val saved = prefs.brain(id)
            if (saved != null) brain.loadJson(saved, span) else if (animate && showMascot) brain.startEntrance()
            if (events || saved == null) feedMood(brain, snap, prefs)
            hook?.invoke(brain)
            pendingIntro = brain.act != null
        }

        val sky = if (prefs.showSky && showMascot) Sky() else null
        val skyIn = skyInput(snap)

        // Layer 1: texts and bars, drawn once.
        val static = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
        static.density = dm.densityDpi
        card.drawStatic(Canvas(static))

        val budget = widgetBudget(dm.widthPixels, dm.heightPixels) - static.allocationByteCount
        val mascotLayer = card.mascotLayerRect()

        fun draw(o: MascotOut): (Canvas) -> Unit = { c -> card.drawMascot(c, o) }

        // Intro: a one-shot animation (tap, entrance, finished, reset, burrowing...) plays once.
        var intro: FrameLoop? = null
        var introMs = MASCOT_TICK_MS
        if (showMascot && animate) {
            val il = FrameLoop(mascotLayer, dm.densityDpi)
            var any = pendingIntro
            val firstAct = brain.act
            var n = 0
            do {
                val o = brain.step(span)
                if (n == 0 && !any && brain.act != null) any = true
                il.add(draw = draw(o))
                n++
            } while (any && (brain.act != null || brain.loveT >= 0 || brain.confT >= 0) && n < 160 && il.bytes < budget / 3)
            if (any) {
                val name = firstAct ?: brain.act
                introMs = if (name != null && ClawdSeqs.containsKey(name)) 60L else MASCOT_TICK_MS
                intro = il
            } else il.recycleScratch()
        }

        // The loop: what he keeps doing until the next update.
        val loop = FrameLoop(mascotLayer, dm.densityDpi)
        if (showMascot) {
            buildLoop(brain, span, loop, animate, budget / 3) { o -> draw(o) }
        }
        loop.recycleScratch()

        // Hearts: beat when health is low.
        val heartsLoop = FrameLoop(card.heartsRect(), dm.densityDpi)
        if (showMascot) {
            val o = brain.out
            if (animate && o.halves != null && o.halves in 1..2) {
                for (p in 0 until 12) {
                    o.heartsBeat = if (p == 0) 1.3f else if (p == 1) 1.15f else 1f
                    heartsLoop.add { c -> card.drawHearts(c, o) }
                }
            } else heartsLoop.add { c -> card.drawHearts(c, o) }
        }
        heartsLoop.recycleScratch()

        // Sky: one frame, or a short seamless loop when it rains, snows, twinkles or flashes.
        var skyLoop: FrameLoop? = null
        var skyMs = MASCOT_TICK_MS
        if (sky != null) {
            val rect = card.skyRect()
            val sl = FrameLoop(rect, dm.densityDpi)
            sky.step(card.skyWU, card.skyHU, skyIn, period = 44)
            if (animate && sky.animated) {
                val left = budget - loop.bytes - (intro?.bytes ?: 0) - heartsLoop.bytes
                val per = max(1L, (sl.w * sl.h * 4).toLong())
                val fit = max(1L, left / per).toInt()
                // Frames every k ticks, k dividing the 44-tick period.
                val k = listOf(1, 2, 4, 11, 22, 44).first { 44 / it <= fit }
                skyMs = MASCOT_TICK_MS * k
                for (t in 0 until 44 step k) {
                    sky.twinkleTick(t)
                    sl.add(crop = false) { c -> card.drawSky(c, sky) }
                }
            } else sl.add(crop = false) { c -> card.drawSky(c, sky) }
            sl.recycleScratch()
            skyLoop = sl
        }

        lock.withLock { prefs.setBrain(id, brain.toJson(span)) }

        val loopMs = MASCOT_TICK_MS
        if (intro != null) {
            push(ctx, mgr, id, size, wPx, hPx, static, skyLoop, skyMs, heartsLoop, intro, introMs)
            delay(intro.frames.size * introMs)
        }
        push(ctx, mgr, id, size, wPx, hPx, static, skyLoop, skyMs, heartsLoop, loop, loopMs)
    }

    /**
     * Fills [loop] with a stretch of Clawd's life that ends where it started, so the
     * launcher can repeat it: a run there and back, a stroll that walks home, a nap
     * as long as one "z".
     */
    private fun buildLoop(brain: Clawd, span: Double, loop: FrameLoop, animate: Boolean, budget: Long, draw: (MascotOut) -> (Canvas) -> Unit) {
        if (!animate) { loop.add(draw = draw(brain.step(span))); return }
        brain.randomActs = false
        val first = brain.step(span)
        val mood = brain.cur
        val speedTier = io.github.davidx3d.clawdusage.clawd.HealthTiers.getValue(brain.halves() ?: 5).speed
        when (mood) {
            "work" -> {
                // Start at the left edge and run there and back.
                val speed = 1.6 * speedTier
                val eff = if (speed <= 0) 0.0 else min(span, speed * 70)
                brain.x = 0.0; brain.dir = 1; brain.target = null
                var flips = 0; var lastDir = 1; var n = 0
                while (n < 170 && loop.bytes < budget) {
                    val o = brain.step(eff)
                    loop.add(draw = draw(o))
                    n++
                    if (brain.dir != lastDir) { flips++; lastDir = brain.dir }
                    if (flips >= 2 && brain.x <= 0.0) break
                }
            }
            "idle" -> {
                val home = brain.x
                val len = 120
                val speed = 0.6 * speedTier
                for (t in 0 until len) {
                    if (loop.bytes >= budget) break
                    val left = len - t
                    if (brain.homeX == null && speed > 0 && abs(brain.x - home) / speed >= left - 4) {
                        brain.homeX = home; brain.target = home
                    }
                    loop.add(draw = draw(if (t == 0) first else brain.step(span)))
                }
                brain.homeX = null
            }
            else -> {
                val len = when (mood) { "sleep" -> 30; "doze" -> 210; "dead" -> 50; "wait" -> 40; else -> 60 }
                for (t in 0 until len) {
                    if (loop.bytes >= budget) break
                    loop.add(draw = draw(if (t == 0) first else brain.step(span)))
                }
            }
        }
        brain.randomActs = true
    }

    private fun flipper(ctx: Context, rv: RemoteViews, id: Int, loop: FrameLoop?, interval: Long) {
        rv.removeAllViews(id)
        if (loop == null || loop.frames.isEmpty()) return
        val px = TypedValue.COMPLEX_UNIT_PX
        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, loop.layer.left, px)
        rv.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, loop.layer.top, px)
        rv.setViewLayoutWidth(id, loop.w.toFloat(), px)
        rv.setViewLayoutHeight(id, loop.h.toFloat(), px)
        for (f in loop.frames) {
            val child = RemoteViews(ctx.packageName, R.layout.widget_frame)
            child.setImageViewBitmap(R.id.frame, loop.bitmaps[f.bitmap])
            child.setViewPadding(R.id.frame, f.left, f.top, 0, 0)
            rv.addView(id, child)
        }
        rv.setInt(id, "setFlipInterval", interval.toInt())
    }

    private fun push(
        ctx: Context, mgr: AppWidgetManager, id: Int, size: CardSize, wPx: Int, hPx: Int, static: Bitmap,
        sky: FrameLoop?, skyMs: Long, hearts: FrameLoop?, mascot: FrameLoop?, mascotMs: Long,
    ) {
        val rv = RemoteViews(ctx.packageName, R.layout.widget_card)
        val px = TypedValue.COMPLEX_UNIT_PX
        rv.setViewLayoutWidth(R.id.card, wPx.toFloat(), px)
        rv.setViewLayoutHeight(R.id.card, hPx.toFloat(), px)
        rv.setImageViewBitmap(R.id.static_layer, static)
        flipper(ctx, rv, R.id.sky_flipper, sky, skyMs)
        flipper(ctx, rv, R.id.hearts_flipper, hearts, MASCOT_TICK_MS)
        flipper(ctx, rv, R.id.mascot_flipper, mascot, mascotMs)

        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        rv.setOnClickPendingIntent(R.id.card, open)
        val cls = providers.first { it.second == size }.first
        val tap = PendingIntent.getBroadcast(ctx, id, Intent(ctx, cls).setAction(ACTION_TAP).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        rv.setOnClickPendingIntent(R.id.mascot_flipper, tap)
        try {
            mgr.updateAppWidget(id, rv)
        } catch (e: IllegalArgumentException) {
            // Too much bitmap memory for this launcher: fall back to still frames.
            Log.w(TAG, "widget $id too heavy, sending still frames", e)
            val still = RemoteViews(ctx.packageName, R.layout.widget_card)
            still.setViewLayoutWidth(R.id.card, wPx.toFloat(), px)
            still.setViewLayoutHeight(R.id.card, hPx.toFloat(), px)
            still.setImageViewBitmap(R.id.static_layer, static)
            flipper(ctx, still, R.id.sky_flipper, sky?.firstOnly(), skyMs)
            flipper(ctx, still, R.id.hearts_flipper, hearts?.firstOnly(), MASCOT_TICK_MS)
            flipper(ctx, still, R.id.mascot_flipper, mascot?.firstOnly(), mascotMs)
            still.setOnClickPendingIntent(R.id.card, open)
            still.setOnClickPendingIntent(R.id.mascot_flipper, tap)
            mgr.updateAppWidget(id, still)
        }
    }

    private fun FrameLoop.firstOnly(): FrameLoop {
        if (frames.size > 1) { val f = frames[0]; frames.clear(); frames += f }
        return this
    }
}
