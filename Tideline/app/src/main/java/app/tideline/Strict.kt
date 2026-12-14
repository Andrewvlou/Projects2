package app.tideline

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.text.format.DateFormat
import java.util.Date

/** Android glue for [StrictLock]. */
object Strict {
    private fun bootCount(ctx: Context): Int =
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.BOOT_COUNT, -1)

    fun remainingMs(ctx: Context, prefs: Prefs = Prefs(ctx)): Long =
        prefs.strictLock.remainingMs(System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount(ctx))

    fun isActive(ctx: Context, prefs: Prefs = Prefs(ctx)) = remainingMs(ctx, prefs) > 0

    fun start(ctx: Context, prefs: Prefs, durationMs: Long) {
        prefs.strictLock = StrictLock.extend(
            prefs.strictLock, durationMs, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount(ctx),
        )
        prefs.enabled = true
    }

    /** "18:30" today, or "Tue 18:30" if the lock ends on another day. */
    fun endLabel(ctx: Context, prefs: Prefs = Prefs(ctx)): String {
        val end = Date(System.currentTimeMillis() + remainingMs(ctx, prefs))
        val time = DateFormat.getTimeFormat(ctx).format(end)
        val sameDay = DateFormat.format("yyyyMMdd", end) == DateFormat.format("yyyyMMdd", Date())
        return if (sameDay) time else DateFormat.format("EEE", end).toString() + " " + time
    }
}
