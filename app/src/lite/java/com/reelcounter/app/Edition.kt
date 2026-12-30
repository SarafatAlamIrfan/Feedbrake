package com.reelcounter.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform
import com.reelcounter.app.data.UsageAccess
import com.reelcounter.app.monitor.MonitorService
import com.reelcounter.app.monitor.UsageReader
import com.reelcounter.app.setup.Maker
import com.reelcounter.app.setup.Phone
import com.reelcounter.app.setup.SetupStep

/** Lite edition: measures time per app. Contains no accessibility service and draws over nothing. */
object Edition {
    const val APP_NAME = "Feedbrake Lite"
    const val HAS_OVERLAYS = false

    /** Lite reads the time from Android's own log afterwards, so there is nothing running to switch off. */
    const val HAS_POWER_BUTTON = false
    val metric = Metric.MINUTES

    const val PERMISSION_TITLE = "Feedbrake Lite uses Android's usage access"
    val disclosure = listOf(
        "What it's for" to "To add up how long you spend in the apps you choose, and tell you when you reach your limit.",
        "What it sees" to "Which app is open and when, never what's on the screen. It cannot count single videos, so time covers the whole app.",
        "What it keeps" to "Minutes per app and day. It stays on this phone, and Feedbrake Lite has no internet access.",
    )

    fun isTracking(context: Context): Boolean = UsageAccess.hasAccess(context)

    /** Lite reads Android's own log, so nothing is missed while it is closed. */
    fun isStalled(context: Context): Boolean = false

    fun switchOn(context: Context): Boolean = false

    fun turnOff(context: Context) {
        MonitorService.stop(context)
        Phone.open(context, usageIntent(context), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun onAppOpened(context: Context) {
        if (!isTracking(context)) return
        UsageReader.backfill(context)
        MonitorService.start(context)
    }

    fun previewVibration(context: Context) = Unit

    fun testVibration(context: Context) = Unit

    // Lite has no accessibility service, so there is nothing to turn off for other apps.
    fun openPaused(context: Context, app: Platform) = Unit

    fun addPausedShortcut(context: Context, app: Platform) = Unit

    fun state(context: Context): List<String> = listOf("Usage access: ${UsageAccess.hasAccess(context)}")

    fun pauseSteps(context: Context): List<SetupStep> = emptyList()

    fun setupSteps(context: Context): List<SetupStep> = listOfNotNull(
        SetupStep(
            id = "usage",
            title = "Allow usage access",
            why = "This is the only special permission Feedbrake Lite needs.",
            howTo = if (Phone.maker == Maker.VIVO) {
                listOf(
                    "Tap the button. If you see a list, choose Feedbrake Lite.",
                    "Turn on Permit usage access.",
                    "If you land on the main Settings page, search there for \"usage access\".",
                )
            } else {
                listOf("Tap the button. If you see a list, choose Feedbrake Lite.", "Turn on Permit usage access.")
            },
            actionLabel = "Open usage access",
            action = { Phone.open(it, usageIntent(it), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
            done = isTracking(context),
        ),
        Phone.restrictedSettingsStep(context, "usage access", APP_NAME, sinceSdk = 35),
        Phone.keepRunningStep(context, APP_NAME),
    )

    private fun usageIntent(context: Context) =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", context.packageName, null))
}
