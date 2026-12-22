package com.reelcounter.app.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.reelcounter.app.core.UsageMark

/** Android's log of which app was in front. Needs the user's "usage access" permission. */
object UsageAccess {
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

    /** The app in front right now, looking back [windowMs]. Null when nothing changed in that time. */
    fun lastResumed(context: Context, windowMs: Long): String? {
        val now = System.currentTimeMillis()
        return marks(context, now - windowMs, now).lastOrNull { it.resumed }?.pkg
    }

    fun marks(context: Context, start: Long, end: Long): List<UsageMark> {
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
