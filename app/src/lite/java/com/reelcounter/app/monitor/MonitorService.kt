package com.reelcounter.app.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.reelcounter.app.MainActivity
import com.reelcounter.app.R
import com.reelcounter.app.core.BrakePolicy
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.data.AtLimit
import com.reelcounter.app.data.FeedbrakeStore

/** Keeps today's time current while the screen is on and says when the limit is reached. */
class MonitorService : Service() {
    private lateinit var store: FeedbrakeStore
    private lateinit var thread: HandlerThread
    private lateinit var worker: Handler
    private var front: String? = null

    private val check = object : Runnable {
        override fun run() {
            if (!UsageReader.hasAccess(this@MonitorService)) {
                stopSelf()
                return
            }
            val before = front
            // Looks back a little further than the interval so no switch is missed.
            front = UsageReader.lastResumed(this@MonitorService, CHECK_MS * 2) ?: front
            val tracked = store.settings.value.platforms
            if (listOfNotNull(before, front).any { Platform.fromPackage(it) in tracked }) {
                UsageReader.refresh(this@MonitorService)
                alertIfNeeded()
            }
            store.refreshDay()
            getSystemService(NotificationManager::class.java).notify(STATUS_ID, status())
            worker.postDelayed(this, CHECK_MS)
        }
    }

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            worker.removeCallbacks(check)
            if (intent.action == Intent.ACTION_SCREEN_ON) worker.post(check)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = FeedbrakeStore.get(this)
        getSystemService(NotificationManager::class.java).createNotificationChannels(
            listOf(
                NotificationChannel(STATUS, "Today's time", NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) },
                NotificationChannel(LIMIT, "Limit reached", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
        thread = HandlerThread("feedbrake-monitor").apply { start() }
        worker = Handler(thread.looper)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, STATUS_ID, status(), type)
        // Screen on/off are only delivered to receivers registered in code.
        registerReceiver(
            screen,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        worker.removeCallbacks(check)
        worker.post(check)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(screen)
        thread.quitSafely()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun alertIfNeeded() {
        val settings = store.settings.value
        val minutes = store.today.value.totalMinutes
        if (settings.atLimit == AtLimit.NOTHING) return
        if (!BrakePolicy.shouldBrake(minutes, settings.minuteLimit, store.allowedUntil)) return
        store.allowUntil(minutes + REMIND_EVERY_MIN)
        getSystemService(NotificationManager::class.java).notify(
            LIMIT_ID,
            base(LIMIT)
                .setContentTitle("${formatMinutes(minutes)} today")
                .setContentText("Your limit is ${formatMinutes(settings.minuteLimit)}. Time to close the app?")
                .setAutoCancel(true)
                .build(),
        )
    }

    private fun status(): Notification {
        val minutes = store.today.value.totalMinutes
        val limit = store.settings.value.minuteLimit
        return base(STATUS)
            .setContentTitle("${formatMinutes(minutes)} of ${formatMinutes(limit)} today")
            .setProgress(limit, minutes.coerceAtMost(limit), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun base(channel: String) = NotificationCompat.Builder(this, channel)
        .setSmallIcon(R.drawable.ic_stat_feedbrake)
        .setContentIntent(
            PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
        )

    companion object {
        private const val CHECK_MS = 20_000L
        private const val REMIND_EVERY_MIN = 10
        private const val STATUS = "today"
        private const val LIMIT = "limit_reached"
        private const val STATUS_ID = 1
        private const val LIMIT_ID = 2

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, MonitorService::class.java))
            } catch (e: IllegalStateException) {
                // Android refuses while the app is in the background; opening the app starts it again.
                Log.w("Feedbrake", "Monitor not started", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, MonitorService::class.java))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val expected = intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (expected && UsageReader.hasAccess(context)) MonitorService.start(context)
    }
}
