package com.reelcounter.app.service

import android.app.Notification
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

    fun counter(count: Int, limit: Int): Notification = base(COUNTER)
        .setContentTitle("$count of $limit videos today")
        .setProgress(limit, count.coerceAtMost(limit), false)
        .setOngoing(true)
        .setOnlyAlertOnce(true)
        .addAction(
            0, "Turn off",
            PendingIntent.getService(
                context, 2,
                Intent(context, CounterService::class.java).setAction(CounterService.ACTION_TURN_OFF),
                PendingIntent.FLAG_IMMUTABLE,
            ),
        )
        .build()

    fun updateCounter(count: Int, limit: Int) = manager.notify(COUNTER_ID, counter(count, limit))

    /** Left behind after turning tracking off, so turning it on again is one tap away. */
    fun showOffReminder() = manager.notify(
        OFF_ID,
        base(COUNTER)
            .setContentTitle("Feedbrake is off")
            .setContentText("Tap to turn it on again")
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 3,
                    Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_SETUP, true),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build(),
    )

    fun clearOffReminder() = manager.cancel(OFF_ID)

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

    companion object {
        const val COUNTER_ID = 1
        private const val COUNTER = "live_counter"
        private const val LIMIT = "limit_reached"
        private const val LIMIT_ID = 2
        private const val OFF_ID = 3
    }
}
