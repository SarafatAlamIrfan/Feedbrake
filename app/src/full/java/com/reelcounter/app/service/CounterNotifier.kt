package com.reelcounter.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.reelcounter.app.Edition
import com.reelcounter.app.MainActivity
import com.reelcounter.app.R
import com.reelcounter.app.core.Platform
import com.reelcounter.app.data.FeedbrakeStore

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
        manager.createNotificationChannel(
            NotificationChannel(OFF, "Feedbrake is off", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(null, null) },
        )
        manager.createNotificationChannel(
            NotificationChannel(REOPEN, "Open an app again", NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) },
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

    /** Shown whenever Feedbrake is off, however that happened. Disappears once it is on again. */
    fun showOffReminder(forApp: String? = null) {
        // Switched off with the power button on purpose, so don't ask for it back.
        if (!FeedbrakeStore.get(context).settings.value.power) return
        val direct = AutoPause.canSwitchOn(context)
        val tap = if (direct) {
            PendingIntent.getForegroundService(
                context, 3,
                Intent(context, CounterService::class.java).setAction(CounterService.ACTION_TURN_ON),
                PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(
                context, 4,
                Edition.accessibilityIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        manager.notify(
            OFF_ID,
            base(OFF)
                .setContentTitle(if (forApp == null) "Feedbrake is off" else "Feedbrake is off for $forApp")
                .setContentText(if (direct) "Tap to turn it on again" else "Tap to open the switch and turn it on again")
                .setContentIntent(tap)
                .addAction(0, "Turn on", tap)
                .setOnlyAlertOnce(true)
                .build(),
        )
    }

    /** After the power button, wherever it was pressed: the quickest way back. Can be swiped away. */
    fun showPoweredOff() = manager.notify(
        OFF_ID,
        base(OFF)
            .setContentTitle("Feedbrake is off")
            .setContentText("Nothing is being counted")
            .addAction(
                0, "Turn on",
                PendingIntent.getForegroundService(
                    context, 6,
                    Intent(context, CounterService::class.java).setAction(CounterService.ACTION_POWER_ON),
                    PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .setOnlyAlertOnce(true)
            .build(),
    )

    /** For a chosen app that looked for accessibility services before Feedbrake was gone. */
    fun showReopen(app: Platform) = manager.notify(
        REOPEN_ID,
        base(REOPEN)
            .setContentTitle("Feedbrake is off now")
            .setContentText("If ${app.displayName} showed a warning, tap to open it again")
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 5, OpenPausedActivity.intent(context, app),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .setAutoCancel(true)
            .setTimeoutAfter(30_000)
            .build(),
    )

    fun showCouldNotTurnOff() = manager.notify(
        OFF_ID,
        base(OFF)
            .setContentTitle("Feedbrake couldn't turn itself off")
            .setContentText("Tap to turn it off in accessibility settings")
            .setAutoCancel(true)
            .setContentIntent(
                PendingIntent.getActivity(
                    context, 4,
                    Edition.accessibilityIntent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build(),
    )

    /** Replaces the counter while Feedbrake is off for another app. */
    fun showPaused(app: String, comesBack: Boolean) = manager.notify(
        COUNTER_ID,
        base(COUNTER)
            .setContentTitle("Feedbrake is off for $app")
            .setContentText(if (comesBack) "Turns on again after you close it" else "You'll get a reminder after you close it")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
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
        private const val REOPEN_ID = 4
        private const val OFF = "turned_off"
        private const val REOPEN = "reopen"
    }
}
