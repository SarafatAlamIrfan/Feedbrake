package com.reelcounter.app.monitor

import android.content.Context
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.UsageTally
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.UsageAccess
import java.time.LocalDate
import java.time.ZoneId

object UsageReader {
    private const val LOOK_BACK_MS = 6 * 60 * 60_000L

    /** Recalculates a whole day from Android's own log, so nothing is lost if we were not running. */
    fun refresh(context: Context, date: LocalDate = LocalDate.now()) {
        val zone = ZoneId.systemDefault()
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = minOf(date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), System.currentTimeMillis())
        val store = FeedbrakeStore.get(context)
        val platforms = store.settings.value.platforms
        // Look back before midnight too, for an app that was already open when the day began.
        val marks = UsageAccess.marks(context, start - LOOK_BACK_MS, end)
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
}
