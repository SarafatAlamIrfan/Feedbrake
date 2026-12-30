package com.reelcounter.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import androidx.core.app.ServiceCompat
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.ReturnWatch
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.ProblemLog
import com.reelcounter.app.data.UsageAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The counter in the notification shade. Being a foreground service, it also tells phones that
 * close background apps eagerly that Feedbrake is in use.
 */
class CounterService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var notifier: CounterNotifier
    private lateinit var store: FeedbrakeStore
    private var watch: Job? = null

    override fun onCreate() {
        super.onCreate()
        notifier = CounterNotifier(this)
        store = FeedbrakeStore.get(this)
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
                .collect { (count, limit) -> if (watch == null) notifier.updateCounter(count, limit) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TURN_OFF -> store.update { it.copy(power = false) }
            ACTION_POWER_ON -> powerOn()
            ACTION_PAUSE -> store.settings.value.pauseApp(intent.getStringExtra(EXTRA_PACKAGE).orEmpty())?.let(::waitForClose)
            ACTION_WAIT -> waitForReturn()
            ACTION_TURN_ON -> turnOn()
            // Sent when the accessibility service is connected again.
            else -> stopWaiting()
        }
        return START_NOT_STICKY
    }

    /** Feedbrake is off now. Turn it on, or offer to, once [app] has been closed. */
    private fun waitForClose(app: Platform) {
        watch?.cancel()
        notifier.showPaused(app.displayName, AutoPause.canSwitchOn(this))
        watch = scope.launch {
            val settings = store.settings.value
            val closed = ReturnWatch(
                pausedFor = settings.pauseApps.flatMap { it.packageNames }.toSet(),
                tracked = settings.platforms.flatMap { it.packageNames }.toSet(),
                graceMillis = GRACE_MS,
            )
            var front: String? = null
            do {
                delay(CHECK_MS)
                front = withContext(Dispatchers.Default) { UsageAccess.lastResumed(this@CounterService, CHECK_MS * 4) } ?: front
            } while (!closed.update(front, SystemClock.elapsedRealtime()))

            // Stay until Android has really connected the service: starting again from the
            // background might not be allowed.
            val back = AutoPause.switchOn(this@CounterService) && withTimeoutOrNull(CONNECT_MS) {
                while (!ReelAccessibilityService.isRunning) delay(250)
                true
            } == true
            watch = null
            if (back && settings.notification) {
                notifier.updateCounter(store.today.value.totalReels, store.settings.value.reelLimit)
            } else {
                if (!back) notifier.showOffReminder()
                stopSelf()
            }
        }
    }

    /** The phone disconnected Feedbrake. It often comes back alone, so only speak up if it doesn't. */
    private fun waitForReturn() {
        watch?.cancel()
        watch = scope.launch {
            val back = withTimeoutOrNull(RETURN_MS) {
                while (!ReelAccessibilityService.isRunning) delay(500)
                true
            } == true
            watch = null
            if (!back) {
                ProblemLog.add(this@CounterService, "still off after ${RETURN_MS / 1000} s, settings switch on: ${AutoPause.isSwitchedOn(this@CounterService)}")
                notifier.showOffReminder()
                stopSelf()
            }
        }
    }

    /** From the reminder, when Feedbrake is allowed to do this itself. */
    private fun turnOn() {
        AutoPause.switchOn(this)
        waitForReturn()
    }

    /** From the notification left by the power button. */
    private fun powerOn() {
        store.update { it.copy(power = true) }
        when {
            // The permission was lost in the meantime.
            !ReelAccessibilityService.isRunning -> turnOn()
            !store.settings.value.notification -> stopSelf()
        }
    }

    private fun stopWaiting() {
        if (watch == null) return
        watch?.cancel()
        watch = null
        notifier.updateCounter(store.today.value.totalReels, store.settings.value.reelLimit)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_TURN_OFF = "com.reelcounter.app.TURN_OFF"
        private const val ACTION_PAUSE = "com.reelcounter.app.PAUSE"
        const val ACTION_POWER_ON = "com.reelcounter.app.POWER_ON"
        const val ACTION_TURN_ON = "com.reelcounter.app.TURN_ON"
        private const val ACTION_WAIT = "com.reelcounter.app.WAIT"
        private const val EXTRA_PACKAGE = "package"
        private const val CHECK_MS = 1_500L
        private const val GRACE_MS = 15_000L
        private const val CONNECT_MS = 10_000L
        private const val RETURN_MS = 45_000L

        fun start(context: Context) {
            launch(context, Intent(context, CounterService::class.java))
        }

        /** False when nothing can watch for [app] closing, so the caller should leave a reminder. */
        fun pauseFor(context: Context, app: Platform): Boolean = UsageAccess.hasAccess(context) &&
            launch(context, Intent(context, CounterService::class.java).setAction(ACTION_PAUSE).putExtra(EXTRA_PACKAGE, app.id))

        /** Only possible while this service is already running, which it is when the counter is shown. */
        fun waitForReturn(context: Context) {
            val waiting = launch(context, Intent(context, CounterService::class.java).setAction(ACTION_WAIT))
            if (!waiting) CounterNotifier(context).showOffReminder()
        }

        private fun launch(context: Context, intent: Intent): Boolean {
            return try {
                context.startForegroundService(intent)
                true
            } catch (e: IllegalStateException) {
                // Android refuses this while the app is in the background. Opening the app retries.
                Log.w("Feedbrake", "Counter notification not started", e)
                false
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CounterService::class.java))
        }
    }
}
