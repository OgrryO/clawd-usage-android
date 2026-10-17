package io.github.davidx3d.clawdusage.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.davidx3d.clawdusage.data.Prefs
import io.github.davidx3d.clawdusage.render.CardSize

/** The three home-screen widgets share everything but the size. */
abstract class ClawdWidget(private val size: CardSize) : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        RefreshWorker.schedule(ctx)
        val r = goAsync()
        var left = ids.size
        if (left == 0) { r.finish(); return }
        for (id in ids) WidgetRender.update(ctx, id, size, events = false) { if (--left == 0) r.finish() }
        // A new widget: fetch fresh numbers right away.
        RefreshWorker.now(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: Bundle) {
        val r = goAsync()
        WidgetRender.update(ctx, id, size, events = false) { r.finish() }
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val p = Prefs(ctx)
        for (id in ids) p.setBrain(id, null)
    }

    override fun onEnabled(ctx: Context) = RefreshWorker.schedule(ctx)

    override fun onDisabled(ctx: Context) {
        if (WidgetRender.allIds(ctx).isEmpty()) RefreshWorker.cancel(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == WidgetRender.ACTION_TAP) {
            val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
            if (id < 0) return
            val r = goAsync()
            // Tapping Clawd - a random Claude Code animation and a heart, as a click on the desktop.
            WidgetRender.update(ctx, id, size, events = false, hook = { b ->
                b.idleSince = System.currentTimeMillis()
                b.click()
            }) { r.finish() }
            return
        }
        super.onReceive(ctx, intent)
    }
}

class SmallWidget : ClawdWidget(CardSize.SMALL)
class MediumWidget : ClawdWidget(CardSize.MEDIUM)
class LargeWidget : ClawdWidget(CardSize.LARGE)
