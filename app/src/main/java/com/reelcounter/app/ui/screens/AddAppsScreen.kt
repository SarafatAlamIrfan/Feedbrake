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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AddAppsScreen(settings: Settings, onAdd: (Platform) -> Unit, onRemove: (Platform) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val installed by produceState<List<InstalledApp>?>(null) {
        value = withContext(Dispatchers.IO) { InstalledApps.load(context) }
    }
    var query by rememberSaveable { mutableStateOf("") }

    Column(Modifier.fillMaxSize()) {
        ScreenTitle("Add apps", onBack)
        Muted(
            if (Edition.metric == Metric.REELS) {
                "Videos are counted where one fills the screen and you swipe up for the next. Some apps may not work."
            } else {
                "Time in these apps counts towards your limit."
            },
            Modifier.padding(horizontal = ScreenPadding),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp),
            label = { Text("Search apps") },
            singleLine = true,
        )
        val all = installed
        val shown = all?.filter { it.app.displayName.contains(query.trim(), ignoreCase = true) }
        when {
            shown == null -> Muted("Loading your apps…", Modifier.padding(ScreenPadding))
            shown.isEmpty() -> Muted("No app found with that name.", Modifier.padding(ScreenPadding))
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(shown, key = { it.app.id }) { item ->
                    val added = item.app in settings.customApps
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
                }
            }
        }
    }
}
