package io.github.davidx3d.clawdusage.ui

import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.TextView
import java.io.File

/**
 * Keeps the last crash's stack trace in a private file and shows it on the next start,
 * with a button to copy it. Nothing leaves the phone.
 */
object CrashLog {
    private var installed = false

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "last_crash.txt")

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, e ->
            runCatching {
                file(app).writeText("Thread: ${thread.name}\n" + android.util.Log.getStackTraceString(e).take(12000))
            }
            previous?.uncaughtException(thread, e)
        }
    }

    fun showIfAny(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) return
        val text = runCatching { f.readText() }.getOrDefault("")
        f.delete()
        if (text.isBlank()) return
        val view = TextView(ctx).apply {
            this.text = text
            setTextIsSelectable(true)
            textSize = 11f
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        AlertDialog.Builder(ctx)
            .setTitle("Last crash")
            .setView(android.widget.ScrollView(ctx).apply { addView(view) })
            .setPositiveButton("Copy") { _, _ ->
                (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
                    .setPrimaryClip(ClipData.newPlainText("crash", text))
            }
            .setNegativeButton("Close", null)
            .show()
    }
}
