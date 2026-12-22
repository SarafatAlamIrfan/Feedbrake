package com.reelcounter.app.service

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.lifecycleScope
import com.reelcounter.app.core.Platform
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.ProblemLog
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Turns Feedbrake off, waits until Android confirms it, then opens a chosen app. Used by the Open
 * button, the home screen shortcut and the notification. Shows nothing itself.
 */
class OpenPausedActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
        val app = FeedbrakeStore.get(this).settings.value.pauseApp(pkg)
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (app == null || launch == null) {
            Toast.makeText(this, "This app is no longer chosen in Feedbrake", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        lifecycleScope.launch {
            ReelAccessibilityService.pauseFor(app)
            val start = SystemClock.elapsedRealtime()
            while (AutoPause.isActive(this@OpenPausedActivity) && SystemClock.elapsedRealtime() - start < WAIT_MS) delay(100)
            val gone = !AutoPause.isActive(this@OpenPausedActivity)
            ProblemLog.add(this@OpenPausedActivity, "opening a chosen app, Feedbrake gone: $gone after ${SystemClock.elapsedRealtime() - start} ms")
            if (!gone) Toast.makeText(this@OpenPausedActivity, "Feedbrake couldn't turn itself off", Toast.LENGTH_LONG).show()
            // Start fresh: an app left open earlier would still be showing its old warning.
            startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            finish()
        }
    }

    companion object {
        private const val EXTRA_PACKAGE = "package"
        private const val WAIT_MS = 3_000L

        fun intent(context: Context, app: Platform): Intent = Intent(context, OpenPausedActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .putExtra(EXTRA_PACKAGE, app.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

        /** Asks the launcher to add an icon that opens [app] this way. */
        fun addShortcut(context: Context, app: Platform) {
            val manager = context.getSystemService(ShortcutManager::class.java)
            if (!manager.isRequestPinShortcutSupported) {
                Toast.makeText(context, "Your home screen doesn't support shortcuts", Toast.LENGTH_LONG).show()
                return
            }
            val icon = context.packageManager.getApplicationIcon(app.id).toBitmap(192, 192)
            manager.requestPinShortcut(
                ShortcutInfo.Builder(context, "open:${app.id}")
                    .setShortLabel(app.displayName)
                    .setLongLabel("${app.displayName}, Feedbrake off")
                    .setIcon(Icon.createWithBitmap(icon))
                    .setIntent(intent(context, app))
                    .build(),
                null,
            )
        }
    }
}
