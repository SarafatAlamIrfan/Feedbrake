package com.reelcounter.app

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import com.reelcounter.app.core.Metric
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.service.CounterService
import com.reelcounter.app.service.Haptics
import com.reelcounter.app.service.ReelAccessibilityService
import com.reelcounter.app.setup.Maker
import com.reelcounter.app.setup.Phone
import com.reelcounter.app.setup.SetupStep

/** Full edition: counts every video using an accessibility service. */
object Edition {
    const val APP_NAME = "Feedbrake"
    const val HAS_OVERLAYS = true
    val metric = Metric.REELS

    const val PERMISSION_TITLE = "Feedbrake uses Android's accessibility permission"
    val disclosure = listOf(
        "What it's for" to "To notice when you swipe to the next video, show the counter, and take you out of the feed when you ask.",
        "What it sees" to "Only the apps you choose. Android sends Feedbrake nothing from any other app.",
        "What it keeps" to "How many videos and how long, per app and day. No text, no video titles, no accounts. It stays on this phone, and Feedbrake has no internet access.",
    )

    fun isTracking(context: Context): Boolean = ReelAccessibilityService.isRunning || isSwitchedOn(context)

    /** Switched on in Android settings, but the phone has closed the service. */
    fun isStalled(context: Context): Boolean = !ReelAccessibilityService.isRunning && isSwitchedOn(context)

    fun turnOff(context: Context) = ReelAccessibilityService.turnOff()

    fun onAppOpened(context: Context) {
        if (ReelAccessibilityService.isRunning && FeedbrakeStore.get(context).settings.value.notification) CounterService.start(context)
    }

    fun previewVibration(context: Context) = Haptics.tick(context)

    fun setupSteps(context: Context): List<SetupStep> = listOfNotNull(
        // First, because phones that close background apps also switch the permission straight back off.
        Phone.keepRunningStep(context, APP_NAME),
        SetupStep(
            title = "Turn on Feedbrake",
            why = "This is the only permission Feedbrake needs.",
            howTo = when (Phone.maker) {
                Maker.VIVO -> listOf(
                    "Tap the button. If you land on the main Settings page, go to Shortcuts & accessibility > Accessibility.",
                    "Find Feedbrake in the list and open it.",
                    "Turn on the top switch, the one named Feedbrake (not the shortcut), then tap Allow.",
                    "If the switch turns itself off again, finish the step above first, then try once more.",
                )
                Maker.SAMSUNG -> listOf(
                    "Tap the button, then Installed apps.",
                    "Choose Feedbrake and turn it on.",
                    "Tap Allow.",
                )
                Maker.XIAOMI -> listOf(
                    "Tap the button, then Downloaded apps.",
                    "Choose Feedbrake and turn on Use Feedbrake.",
                    "Wait for the countdown, tick the box, then tap OK.",
                )
                else -> listOf(
                    "Tap the button and look under Downloaded apps (or Installed services).",
                    "Choose Feedbrake and turn it on.",
                    "Tap Allow.",
                )
            },
            actionLabel = "Open accessibility settings",
            action = { Phone.open(it, accessibilityIntent(it)) },
            done = isTracking(context),
            note = "Using Android's Advanced Protection? It blocks this permission on newer versions. Use Feedbrake Lite instead.",
        ),
        Phone.restrictedSettingsStep(context, "accessibility", APP_NAME, sinceSdk = 33),
    )

    private fun component(context: Context) = ComponentName(context, ReelAccessibilityService::class.java)

    private fun accessibilityIntent(context: Context): Intent {
        // These extras highlight Feedbrake's row on phones that keep the standard settings app.
        val key = component(context).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    }

    private fun isSwitchedOn(context: Context): Boolean =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty()
            .split(':')
            .any { ComponentName.unflattenFromString(it) == component(context) }
}
