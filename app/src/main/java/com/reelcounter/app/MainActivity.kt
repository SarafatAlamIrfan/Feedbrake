package com.reelcounter.app

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.ProblemLog
import com.reelcounter.app.data.ThemeMode
import com.reelcounter.app.setup.SetupStep
import com.reelcounter.app.ui.AppActions
import com.reelcounter.app.ui.AppUi
import com.reelcounter.app.ui.Screen
import com.reelcounter.app.ui.TrackingStatus
import com.reelcounter.app.ui.theme.FeedbrakeTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private lateinit var store: FeedbrakeStore
    private var screen by mutableStateOf(Screen.TODAY)
    private var status by mutableStateOf(TrackingStatus.ON)
    private var steps by mutableStateOf<List<SetupStep>>(emptyList())

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = FeedbrakeStore.get(this)
        screen = savedInstanceState?.getString(STATE_SCREEN)?.let { name -> Screen.entries.firstOrNull { it.name == name } }
            ?: firstScreen(intent)
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()

        setContent {
            val settings by store.settings.collectAsState()
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                // Status bar icons must match the app's theme, not the phone's.
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(bars, bars)
            }
            LaunchedEffect(settings.hideFromRecents) {
                getSystemService(ActivityManager::class.java).appTasks.forEach { it.setExcludeFromRecents(settings.hideFromRecents) }
            }
            FeedbrakeTheme(dark) {
                AppUi(
                    store = store,
                    screen = screen,
                    status = status,
                    setupSteps = steps,
                    version = version,
                    actions = AppActions(::requestNotifications, ::turnOff, ::exportHistory) { shareReport(version) },
                    go = { screen = it },
                )
            }
        }

        lifecycleScope.launch(Dispatchers.Default) {
            // Lite can measure a newly chosen app straight away.
            store.settings.map { it.platforms }.distinctUntilChanged().drop(1).collect { Edition.onAppOpened(this@MainActivity) }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                withContext(Dispatchers.Default) { Edition.onAppOpened(this@MainActivity) }
                // Permissions can change behind our back (split screen, Quick Settings), so keep looking.
                var stalledFor = 0
                while (true) {
                    store.refreshDay()
                    stalledFor = if (Edition.isStalled(this@MainActivity)) stalledFor + 1 else 0
                    refreshStatus(stalledFor)
                    delay(1_000)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        screen = firstScreen(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_SCREEN, screen.name)
    }

    private fun firstScreen(intent: Intent): Screen = when {
        !store.settings.value.setupSeen -> Screen.DISCLOSURE
        intent.getBooleanExtra(EXTRA_OPEN_SETUP, false) -> Screen.SETUP
        else -> Screen.TODAY
    }

    private fun refreshStatus(stalledSeconds: Int) {
        val old = status
        status = when {
            // Android needs a few seconds to reconnect the service after an update or restart.
            stalledSeconds > 5 -> TrackingStatus.STALLED
            Edition.isTracking(this) -> TrackingStatus.ON
            else -> TrackingStatus.OFF
        }
        if (steps.isEmpty() || old != status) steps = Edition.setupSteps(this)
        if (old == TrackingStatus.OFF && status == TrackingStatus.ON) {
            lifecycleScope.launch(Dispatchers.Default) { Edition.onAppOpened(this@MainActivity) }
            if (!Edition.HAS_OVERLAYS || store.settings.value.notification) requestNotifications()
        }
    }

    private fun turnOff() {
        Edition.turnOff(this)
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun exportHistory() {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/csv")
            .putExtra(Intent.EXTRA_SUBJECT, "Feedbrake history")
            .putExtra(Intent.EXTRA_TEXT, store.exportCsv())
        startActivity(Intent.createChooser(send, "Export history"))
    }

    private fun shareReport(version: String) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "${Edition.APP_NAME} problem report")
            .putExtra(Intent.EXTRA_TEXT, ProblemLog.report(this, version, Edition.state(this)))
        startActivity(Intent.createChooser(send, "Share problem report"))
    }

    companion object {
        const val EXTRA_OPEN_SETUP = "open_setup"
        private const val STATE_SCREEN = "screen"
    }
}
