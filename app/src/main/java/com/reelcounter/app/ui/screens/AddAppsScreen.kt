package com.reelcounter.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.Platform
import com.reelcounter.app.data.Settings
import com.reelcounter.app.setup.InstalledApp
import com.reelcounter.app.setup.InstalledApps
import com.reelcounter.app.ui.components.Line
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SectionTitle
import com.reelcounter.app.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun AddAppsScreen(settings: Settings, onAdd: (Platform) -> Unit, onRemove: (Platform) -> Unit, onBack: () -> Unit) {
    AppPicker("Add apps", settings.customApps, onAdd, onRemove, onBack) {
        Muted(
            if (Edition.metric == Metric.REELS) {
                "Videos are counted where one fills the screen and you swipe up for the next. Some apps may not work."
            } else {
                "Time in these apps counts towards your limit."
            },
            Modifier.padding(horizontal = ScreenPadding),
        )
    }
}

/** The apps Feedbrake turns itself off for, plus the optional steps that let it come back alone. */
@Composable
fun PauseAppsScreen(settings: Settings, onAdd: (Platform) -> Unit, onRemove: (Platform) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    // Permissions are given outside the app, so keep looking.
    val steps by produceState(Edition.pauseSteps(context)) {
        while (true) {
            delay(1_000)
            value = Edition.pauseSteps(context)
        }
    }
    AppPicker("Turn off for apps", settings.pauseApps, onAdd, onRemove, onBack, onOpen = { Edition.openPaused(context, it) }, onShortcut = { Edition.addPausedShortcut(context, it) }) {
        Muted(
            "Feedbrake turns off when you open an app you tick here. Many apps check before Feedbrake is gone and still show their warning. For those, add a shortcut to your home screen and use it instead of the normal icon: it turns Feedbrake off first.",
            Modifier.padding(horizontal = ScreenPadding),
        )
        if (settings.pauseApps.isNotEmpty() && steps.any { it.done != true }) {
            SectionTitle("Optional")
            steps.filter { it.done != true }.forEach { Step(it, primary = false) }
            Line()
        }
    }
}

@Composable
private fun AppPicker(
    title: String,
    chosen: List<Platform>,
    onAdd: (Platform) -> Unit,
    onRemove: (Platform) -> Unit,
    onBack: () -> Unit,
    onOpen: ((Platform) -> Unit)? = null,
    onShortcut: (Platform) -> Unit = {},
    intro: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val installed by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { InstalledApps.load(context) }
    }
    var query by rememberSaveable { mutableStateOf("") }
    // Already chosen apps first. Only sorted on opening, so rows don't jump while ticking.
    val ordered = remember(installed) { installed?.sortedByDescending { it.app in chosen } }
    val shown = ordered?.filter { it.app.displayName.contains(query.trim(), ignoreCase = true) }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle(title, onBack)
        LazyColumn(Modifier.weight(1f)) {
            item(key = "intro") { Column { intro() } }
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp),
                    label = { Text("Search apps") },
                    singleLine = true,
                )
            }
            if (shown.isNullOrEmpty()) {
                item(key = "empty") {
                    Muted(if (shown == null) "Loading your apps…" else "No app found with that name.", Modifier.padding(ScreenPadding))
                }
            }
            items(shown.orEmpty(), key = { "app:${it.app.id}" }) { item ->
                val added = item.app in chosen
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(added, role = Role.Checkbox) { on -> if (on) onAdd(item.app) else onRemove(item.app) }
                        .padding(horizontal = ScreenPadding, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(item.icon, contentDescription = null, Modifier.size(40.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(item.app.displayName, Modifier.weight(1f), style = Type.body)
                    Checkbox(added, onCheckedChange = null)
                }
                if (added && onOpen != null) {
                    Row(Modifier.padding(start = ScreenPadding + 44.dp)) {
                        TextButton(onClick = { onShortcut(item.app) }) { Text("Add shortcut", style = Type.label) }
                        TextButton(onClick = { onOpen(item.app) }) { Text("Open now", style = Type.label) }
                    }
                }
            }
        }
        DoneBar(onBack)
    }
}
