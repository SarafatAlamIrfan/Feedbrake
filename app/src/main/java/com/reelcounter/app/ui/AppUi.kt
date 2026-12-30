package com.reelcounter.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.reelcounter.app.Edition
import com.reelcounter.app.core.CameraCutout
import com.reelcounter.app.core.StatsMath
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.setup.SetupStep
import com.reelcounter.app.ui.screens.WarningsScreen
import com.reelcounter.app.ui.screens.AddAppsScreen
import com.reelcounter.app.ui.screens.DisclosureScreen
import com.reelcounter.app.ui.screens.HistoryScreen
import com.reelcounter.app.ui.screens.PauseAppsScreen
import com.reelcounter.app.ui.screens.SettingsScreen
import com.reelcounter.app.ui.screens.SetupScreen
import com.reelcounter.app.ui.screens.TodayScreen
import com.reelcounter.app.ui.theme.Type

enum class TrackingStatus { ON, OFF, STALLED }

enum class Screen(val tab: String? = null, val icon: ImageVector? = null) {
    TODAY("Today", Icons.Filled.Home),
    HISTORY("History", Icons.Filled.DateRange),
    SETTINGS("Settings", Icons.Filled.Settings),
    DISCLOSURE,
    SETUP,
    WARNINGS,
    ADD_APPS,
    PAUSE_APPS,
}

class AppActions(
    val requestNotifications: () -> Unit,
    val turnOff: () -> Unit,
    val export: () -> Unit,
    val shareReport: () -> Unit,
)

@Composable
fun AppUi(
    store: FeedbrakeStore,
    screen: Screen,
    status: TrackingStatus,
    setupSteps: List<SetupStep>,
    version: String,
    actions: AppActions,
    go: (Screen) -> Unit,
) {
    val today by store.today.collectAsState()
    val settings by store.settings.collectAsState()
    // Permission help always starts with what the permission is for, until the user has agreed once.
    val openSetup = { go(if (settings.setupSeen) Screen.SETUP else Screen.DISCLOSURE) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (screen.tab != null) {
                NavigationBar {
                    Screen.entries.forEach { s ->
                        val tab = s.tab
                        val icon = s.icon
                        if (tab != null && icon != null) {
                            NavigationBarItem(
                                selected = s == screen,
                                onClick = { go(s) },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(tab, style = Type.small) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (screen) {
                Screen.TODAY, Screen.HISTORY -> {
                    // Read again whenever today's numbers change.
                    val month = remember(today) { store.history(30) }
                    if (screen == Screen.TODAY) {
                        val streak = StatsMath.streak(month, Edition.metric, settings.limit(Edition.metric))
                        val context = LocalContext.current
                        TodayScreen(
                            today, settings, streak, status,
                            onPower = { on ->
                                store.update { it.copy(power = on) }
                                if (on && status != TrackingStatus.ON && !Edition.switchOn(context)) openSetup()
                            },
                            onSetUp = openSetup,
                        )
                    } else {
                        HistoryScreen(month, settings)
                    }
                }
                Screen.SETTINGS -> {
                    val context = LocalContext.current
                    SettingsScreen(
                        settings = settings,
                        version = version,
                        hasCentredCamera = remember { CameraCutout.centred(context) != null },
                        onChange = store::update,
                        onNeedNotifications = actions.requestNotifications,
                        onOpenSetup = openSetup,
                        onOpenWarnings = { go(Screen.WARNINGS) },
                        onAddApps = { go(Screen.ADD_APPS) },
                        onPauseApps = { go(Screen.PAUSE_APPS) },
                        onTestVibration = { Edition.testVibration(context) },
                        onPreviewVibration = { Edition.previewVibration(context) },
                        onExport = actions.export,
                        onShareReport = actions.shareReport,
                        onClear = store::clearHistory,
                    )
                }
                Screen.DISCLOSURE -> DisclosureScreen(
                    onAccept = {
                        store.update { it.copy(setupSeen = true) }
                        go(Screen.SETUP)
                    },
                    onSkip = { go(Screen.TODAY) },
                )
                Screen.SETUP -> SetupScreen(
                    steps = setupSteps,
                    ticked = settings.stepsDone,
                    onTick = { id, done -> store.update { it.copy(stepsDone = if (done) it.stepsDone + id else it.stepsDone - id) } },
                    onDone = { go(Screen.TODAY) },
                )
                Screen.ADD_APPS -> AddAppsScreen(
                    settings = settings,
                    onAdd = { app -> store.update { it.withApp(app) } },
                    onRemove = { app -> store.update { it.withoutApp(app) } },
                    onBack = { go(Screen.SETTINGS) },
                )
                Screen.PAUSE_APPS -> PauseAppsScreen(
                    settings = settings,
                    onAdd = { app ->
                        store.update { it.withPauseApp(app) }
                        actions.requestNotifications()
                    },
                    onRemove = { app -> store.update { it.withoutPauseApp(app) } },
                    onBack = { go(Screen.SETTINGS) },
                )
                Screen.WARNINGS -> WarningsScreen(status != TrackingStatus.OFF, { go(Screen.PAUSE_APPS) }, actions.turnOff, onBack = { go(Screen.SETTINGS) })
            }
        }
    }

    when (screen) {
        Screen.TODAY -> Unit
        Screen.WARNINGS, Screen.ADD_APPS, Screen.PAUSE_APPS -> BackHandler { go(Screen.SETTINGS) }
        else -> BackHandler { go(Screen.TODAY) }
    }
}
