package com.reelcounter.app.monitor

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.UsageMark
import com.reelcounter.app.core.UsageTally
import com.reelcounter.app.data.FeedbrakeStore
import java.time.LocalDate
import java.time.ZoneId

object UsageReader {
    private const val LOOK_BACK_MS = 6 * 60 * 60_000L

    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Recalculates a whole day from Android's own log, so nothing is lost if we were not running. */
    fun refresh(context: Context, date: LocalDate = LocalDate.now()) {
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        val store = FeedbrakeStore.get(context)
        val platforms = store.settings.value.platforms
        // Look back before midnight too, for an app that was already open when the day began.
        val marks = marks(context, start - LOOK_BACK_MS, end)
        // Android only keeps a few days of detail. Never replace a saved day with nothing.
        if (marks.isEmpty()) return
        val byPackage = UsageTally.millisByPackage(marks, start, end, platforms.flatMap { it.packageNames }.toSet())
        val byPlatform = HashMap<Platform, Long>()
        for ((pkg, ms) in byPackage) store.settings.value.trackedApp(pkg)?.let { byPlatform.merge(it, ms, Long::plus) }
        store.setTime(date, platforms, byPlatform)
    }

    /** Fills in recent days the first time access is granted, and yesterday's last minutes after that. */
    fun backfill(context: Context) {
        val today = LocalDate.now()
        val firstTime = FeedbrakeStore.get(context).history(7).all { it.isEmpty }
        for (daysAgo in (if (firstTime) 6L else 1L) downTo 0L) refresh(context, today.minusDays(daysAgo))
    }

    /** The app in front right now, looking back [windowMs]. Null when nothing changed in that time. */
    fun lastResumed(context: Context, windowMs: Long): String? {
        val now = System.currentTimeMillis()
        return marks(context, now - windowMs, now).lastOrNull { it.resumed }?.pkg
    }

    private fun marks(context: Context, start: Long, end: Long): List<UsageMark> {
        val events = context.getSystemService(UsageStatsManager::class.java).queryEvents(start, end) ?: return emptyList()
        val out = ArrayList<UsageMark>()
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> out += UsageMark(e.packageName, e.className, e.timeStamp, true)
                UsageEvents.Event.ACTIVITY_PAUSED -> out += UsageMark(e.packageName, e.className, e.timeStamp, false)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> out += UsageMark(null, null, e.timeStamp, false)
            }
        }
        return out
    }
}
