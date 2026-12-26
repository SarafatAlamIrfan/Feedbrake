package com.reelcounter.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.data.AtLimit
import com.reelcounter.app.data.PillPosition
import com.reelcounter.app.data.Settings
import com.reelcounter.app.data.ThemeMode
import com.reelcounter.app.ui.components.ChoiceRow
import com.reelcounter.app.ui.components.LinkRow
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SectionTitle
import com.reelcounter.app.ui.components.Stepper
import com.reelcounter.app.ui.components.SwitchRow

@Composable
fun SettingsScreen(
    settings: Settings,
    version: String,
    hasCentredCamera: Boolean,
    onChange: ((Settings) -> Settings) -> Unit,
    onNeedNotifications: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenWarnings: () -> Unit,
    onAddApps: () -> Unit,
    onPauseApps: () -> Unit,
    onPreviewVibration: () -> Unit,
    onTestVibration: () -> Unit,
    onExport: () -> Unit,
    onShareReport: () -> Unit,
    onClear: () -> Unit,
) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Settings")

        SectionTitle("Daily limit")
        if (Edition.metric == Metric.REELS) {
            Stepper(settings.reelLimit, "${settings.reelLimit} videos", step = 5, max = 300) { v -> onChange { it.copy(reelLimit = v) } }
            Muted("A video counts once you have watched it for 3 seconds.", Modifier.padding(horizontal = ScreenPadding))
        } else {
            Stepper(settings.minuteLimit, formatMinutes(settings.minuteLimit), step = 5, max = 300) { v -> onChange { it.copy(minuteLimit = v) } }
        }

        SectionTitle("When you reach it")
        Column(Modifier.selectableGroup()) {
            if (Edition.HAS_OVERLAYS) {
                ChoiceRow("Stop me", "A full-screen pause. Leaving is instant, 5 more videos takes a 10 second wait.", settings.atLimit == AtLimit.BRAKE) {
                    onChange { it.copy(atLimit = AtLimit.BRAKE) }
                }
            }
            val notifySelected = settings.atLimit == AtLimit.NOTIFY || (!Edition.HAS_OVERLAYS && settings.atLimit == AtLimit.BRAKE)
            ChoiceRow("Notify me", "A notification you can ignore.", notifySelected) {
                onChange { it.copy(atLimit = AtLimit.NOTIFY) }
                onNeedNotifications()
            }
            ChoiceRow("Do nothing", "Just keep counting.", settings.atLimit == AtLimit.NOTHING) {
                onChange { it.copy(atLimit = AtLimit.NOTHING) }
            }
        }

        SectionTitle("Apps to track")
        settings.apps.forEach { p ->
            SwitchRow(
                title = p.displayName,
                detail = when {
                    Edition.metric == Metric.MINUTES -> null
                    p.experimental -> "${p.feedName}. Experimental, may miss some videos."
                    else -> p.feedName
                },
                checked = p in settings.platforms,
            ) { on -> onChange { it.copy(platforms = if (on) it.platforms + p else it.platforms - p) } }
        }

        LinkRow("Add another app", "Choose from the apps on this phone", onAddApps)

        if (Edition.HAS_OVERLAYS) LiveCounterSettings(settings, hasCentredCamera, onChange, onNeedNotifications, onPreviewVibration)
        if (Edition.HAS_OVERLAYS && settings.haptics) LinkRow("Test vibration", "Buzzes now, and again in 5 seconds so you can try it in another app", onTestVibration)

        SectionTitle("Appearance")
        Column(Modifier.selectableGroup()) {
            ThemeMode.entries.forEach { mode ->
                ChoiceRow(mode.label, null, settings.theme == mode) { onChange { it.copy(theme = mode) } }
            }
        }

        SectionTitle("Running in the background")
        SwitchRow(
            "Hide from recent apps",
            "So Clear all has no ${Edition.APP_NAME} card to close. Leave off if you locked the card instead.",
            settings.hideFromRecents,
        ) { on -> onChange { it.copy(hideFromRecents = on) } }

        SectionTitle("Help")
        LinkRow("Permissions", "Step by step for your phone", onOpenSetup)
        if (Edition.HAS_OVERLAYS) {
            val n = settings.pauseApps.size
            LinkRow("Turn off for certain apps", if (n == 0) "For apps that refuse to open while Feedbrake is on" else "$n chosen", onPauseApps)
        }
        LinkRow("Another app shows a warning", "Why it happens and what to do", onOpenWarnings)

        LinkRow("Share a problem report", "What went wrong and when. Leaves out the names of apps you added.", onShareReport)

        SectionTitle("Your data")
        LinkRow("Export", "Share your history as a CSV table", onExport)
        LinkRow("Delete history", "Removes all counts from this phone", onClick = { confirmClear = true })

        Muted("${Edition.APP_NAME} $version", Modifier.padding(ScreenPadding))
        Spacer(Modifier.height(24.dp))
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Delete all history?") },
            text = { Text("Every day's counts and times will be removed. This can't be undone. Your settings stay.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; onClear() }) {
                    Text("Delete history", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Keep it") } },
        )
    }
}

@Composable
private fun LiveCounterSettings(
    settings: Settings,
    hasCentredCamera: Boolean,
    onChange: ((Settings) -> Settings) -> Unit,
    onNeedNotifications: () -> Unit,
    onPreviewVibration: () -> Unit,
) {
    SectionTitle("Live counter")
    SwitchRow("Pill on screen", "Small counter at the top while you watch. Tap it for details.", settings.pill) { on ->
        onChange { it.copy(pill = on) }
    }
    SwitchRow("Notification", "Always in the notification shade. Also helps keep Feedbrake running.", settings.notification) { on ->
        onChange { it.copy(notification = on) }
        if (on) onNeedNotifications()
    }
    if (settings.pill && hasCentredCamera) {
        SwitchRow(
            "Wrap around the camera",
            "Leave off if your phone already shows its own island there, as OriginOS does.",
            settings.pillPosition == PillPosition.AROUND_CAMERA,
        ) { on -> onChange { it.copy(pillPosition = if (on) PillPosition.AROUND_CAMERA else PillPosition.BELOW_STATUS_BAR) } }
    }
    SwitchRow("Vibrate on each video", null, settings.haptics) { on ->
        onChange { it.copy(haptics = on) }
        if (on) onPreviewVibration()
    }
}
