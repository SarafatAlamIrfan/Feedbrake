package com.reelcounter.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import com.reelcounter.app.data.FeedbrakeStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * The counter in the notification shade. Being a foreground service, it also tells phones that
 * close background apps eagerly that Feedbrake is in use.
 */
class CounterService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifier: CounterNotifier

    override fun onCreate() {
        super.onCreate()
        notifier = CounterNotifier(this)
        val store = FeedbrakeStore.get(this)
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        try {
            ServiceCompat.startForeground(
                this, CounterNotifier.COUNTER_ID, notifier.counter(store.today.value.totalReels, store.settings.value.reelLimit), type,
            )
        } catch (e: IllegalStateException) {
            Log.w("Feedbrake", "Counter notification not allowed right now", e)
            stopSelf()
            return
        }
        scope.launch {
            combine(store.today, store.settings) { day, settings -> day.totalReels to settings.reelLimit }
                .collect { (count, limit) -> notifier.updateCounter(count, limit) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_TURN_OFF) ReelAccessibilityService.turnOff()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_TURN_OFF = "com.reelcounter.app.TURN_OFF"

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, CounterService::class.java))
            } catch (e: IllegalStateException) {
                // Android refuses this while the app is in the background. Opening the app retries.
                Log.w("Feedbrake", "Counter notification not started", e)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CounterService::class.java))
        }
    }
}
