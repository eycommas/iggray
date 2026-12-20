package com.igtimer.gray

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

object UsageCalc {
    const val INSTAGRAM = "com.instagram.android"

    // UsageEvents.Event sabitleri (API 29+)
    private const val ACTIVITY_RESUMED = 1
    private const val ACTIVITY_PAUSED = 2
    private const val SCREEN_NON_INTERACTIVE = 16
    private const val ACTIVITY_STOPPED = 23

    fun startOfToday(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /** Bugun (gece yarisindan beri) Instagram'in on planda kaldigi sure, milisaniye. */
    fun instagramMillisToday(ctx: Context, pkg: String = INSTAGRAM): Long {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(startOfToday(), now)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>() // activity sinifi -> acilis zamani
        var total = 0L

        fun closeAll(ts: Long) {
            for (start in open.values) total += (ts - start).coerceAtLeast(0)
            open.clear()
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                SCREEN_NON_INTERACTIVE -> closeAll(e.timeStamp)
                ACTIVITY_RESUMED -> if (e.packageName == pkg) {
                    open[e.className ?: ""] = e.timeStamp
                }
                ACTIVITY_PAUSED, ACTIVITY_STOPPED -> if (e.packageName == pkg) {
                    val start = open.remove(e.className ?: "")
                    if (start != null) total += (e.timeStamp - start).coerceAtLeast(0)
                }
            }
        }
        closeAll(now) // su an acik kalan oturum varsa
        return total
    }
}
