package com.reelcounter.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.reelcounter.app.MainActivity
import com.reelcounter.app.data.FeedbrakeStore

/** Quick Settings tile: the same power button as in the app. */
class TrackingTileService : TileService() {
    private val store get() = FeedbrakeStore.get(this)

    override fun onStartListening() = render(ReelAccessibilityService.isRunning && store.settings.value.power)

    override fun onClick() {
        if (ReelAccessibilityService.isRunning) {
            store.update { it.copy(power = !it.power) }
            render(store.settings.value.power)
        } else {
            store.update { it.copy(power = true) }
            if (!AutoPause.switchOn(this)) openSetup()
        }
    }

    private fun render(on: Boolean) {
        val tile = qsTile ?: return
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = if (on) "Counting" else "Off"
        tile.updateTile()
    }

    /** Android does not let an app switch its own accessibility service on, so guide the user there. */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openSetup() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_SETUP, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
