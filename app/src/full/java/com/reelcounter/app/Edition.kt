package com.reelcounter.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.UsageAccess
import com.reelcounter.app.service.AutoPause
import com.reelcounter.app.service.CounterService
import com.reelcounter.app.service.Haptics
import com.reelcounter.app.service.OpenPausedActivity
import com.reelcounter.app.service.ReelAccessibilityService
import com.reelcounter.app.setup.Maker
import com.reelcounter.app.setup.Phone
import com.reelcounter.app.setup.SetupStep

/** Full edition: counts every video using an accessibility service. */
object Edition {
    const val APP_NAME = "Feedbrake"
    const val HAS_OVERLAYS = true
    const val HAS_POWER_BUTTON = true
    val metric = Metric.REELS

    const val PERMISSION_TITLE = "Feedbrake uses Android's accessibility permission"
    val disclosure = listOf(
        "What it's for" to "To notice when you swipe to the next video, show the counter, and take you out of the feed when you ask.",
        "What it sees" to "Only the apps you choose. If you ask it to turn off for certain apps, it also notices when one of those opens, and nothing else about them.",
        "What it keeps" to "How many videos and how long, per app and day. No text, no video titles, no accounts. It stays on this phone, and Feedbrake has no internet access.",
    )

    fun isTracking(context: Context): Boolean = ReelAccessibilityService.isRunning || AutoPause.isSwitchedOn(context)

    /** Switched on in Android settings, but the phone has closed the service. */
    fun isStalled(context: Context): Boolean = !ReelAccessibilityService.isRunning && AutoPause.isSwitchedOn(context)

    /** Gets the Android permission back without the user, if they allowed that from a computer. */
    fun switchOn(context: Context): Boolean = AutoPause.switchOn(context)

    fun turnOff(context: Context) = ReelAccessibilityService.turnOff()

    fun onAppOpened(context: Context) {
        val settings = FeedbrakeStore.get(context).settings.value
        if (ReelAccessibilityService.isRunning && settings.power && settings.notification) CounterService.start(context)
    }

    fun previewVibration(context: Context) = Haptics.tick(context)

    fun testVibration(context: Context) = Haptics.test(context)

    /** Opens [app] after Feedbrake has gone, for apps that check the moment they start. */
    fun openPaused(context: Context, app: Platform) = context.startActivity(OpenPausedActivity.intent(context, app))

    fun addPausedShortcut(context: Context, app: Platform) = OpenPausedActivity.addShortcut(context, app)

    fun state(context: Context): List<String> = listOf(
        "Power button: ${if (FeedbrakeStore.get(context).settings.value.power) "on" else "off"}",
        "Connected: ${ReelAccessibilityService.isRunning}",
        "Listed as active by Android: ${AutoPause.isActive(context)}",
        "Switch in settings: ${AutoPause.isSwitchedOn(context)}",
        "Usage access: ${UsageAccess.hasAccess(context)}",
        "Can turn itself on: ${AutoPause.canSwitchOn(context)}",
    )

    /** Optional extras that let Feedbrake come back after it turned itself off. */
    fun pauseSteps(context: Context): List<SetupStep> = listOf(
        SetupStep(
            id = "usage",
            title = "Notice when the app is closed",
            why = "Usage access tells Feedbrake which app is open. Without it, the reminder shows straight away.",
            howTo = listOf("Tap the button. If you see a list, choose Feedbrake.", "Turn on Permit usage access."),
            actionLabel = "Open usage access",
            action = {
                Phone.open(
                    it,
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", it.packageName, null)),
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
                )
            },
            done = UsageAccess.hasAccess(context),
        ),
        SetupStep(
            id = "grant",
            title = "Turn on again by itself",
            why = "Android only allows this if you permit it once from a computer. Without it, you get a reminder to tap.",
            howTo = listOf(
                "On the phone, turn on USB debugging in Developer options and connect it to a computer that has adb.",
                "On the computer, run: ${grantCommand(context)}",
            ),
            actionLabel = "Copy command",
            action = {
                it.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("Feedbrake", grantCommand(it)))
            },
            done = AutoPause.canSwitchOn(context),
            note = "This lets Feedbrake change protected system settings. It only uses it for its own accessibility switch. Uninstalling removes it.",
        ),
    )

    private fun grantCommand(context: Context) =
        "adb shell pm grant ${context.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun setupSteps(context: Context): List<SetupStep> = listOfNotNull(
        // First, because phones that close background apps also switch the permission straight back off.
        Phone.keepRunningStep(context, APP_NAME),
        SetupStep(
            id = "accessibility",
            title = "Turn on Feedbrake",
            why = "This is the only permission Feedbrake needs to count.",
            howTo = when (Phone.maker) {
                Maker.VIVO -> listOf(
                    "Tap the button. If you land on the main Settings page, go to Shortcuts & accessibility > Accessibility.",
                    "Find Feedbrake in the list and open it.",
                    "Turn on the top switch, the one named Feedbrake (not the shortcut), then tap Allow.",
                    "Go back to the home screen and open a short video. If the counter works, you're done, even if the switch looks off.",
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
            note = if (Phone.maker == Maker.VIVO) {
                "OriginOS can show the switch as off a few seconds later, while Settings is open. Feedbrake comes back when you leave Settings."
            } else "Using Android's Advanced Protection? It blocks this permission on newer versions. Use Feedbrake Lite instead.",
        ),
        Phone.restrictedSettingsStep(context, "accessibility", APP_NAME, sinceSdk = 33),
    )

    fun accessibilityIntent(context: Context): Intent {
        // These extras highlight Feedbrake's row on phones that keep the standard settings app.
        val key = AutoPause.component(context).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    }
}
