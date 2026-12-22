package com.reelcounter.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.reelcounter.app.MainActivity
import com.reelcounter.app.R

/** Optional notifications. Android drops them silently if the user has not allowed notifications. */
class CounterNotifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    init {
        manager.createNotificationChannel(
            NotificationChannel(COUNTER, "Live counter", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
        )
        manager.createNotificationChannel(
            NotificationChannel(LIMIT, "Limit reached", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    fun showCounter(count: Int, limit: Int) = manager.notify(
        COUNTER_ID,
        base(COUNTER)
            .setContentTitle("$count of $limit videos today")
            .setProgress(limit, count.coerceAtMost(limit), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build(),
    )

    fun clearCounter() = manager.cancel(COUNTER_ID)

    fun limitReached(count: Int) = manager.notify(
        LIMIT_ID,
        base(LIMIT)
            .setContentTitle("That's $count videos today")
            .setContentText("You've reached the limit you set.")
            .setAutoCancel(true)
            .build(),
    )

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_feedbrake)
        .setContentIntent(
            PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    private companion object {
        const val COUNTER = "live_counter"
        const val LIMIT = "limit_reached"
        const val COUNTER_ID = 1
        const val LIMIT_ID = 2
    }
}
