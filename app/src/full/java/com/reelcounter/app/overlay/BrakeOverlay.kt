package com.reelcounter.app.overlay

import android.accessibilityservice.AccessibilityService
import android.view.WindowManager.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.ui.components.PrimaryButton
import com.reelcounter.app.ui.theme.FeedbrakeTheme
import com.reelcounter.app.ui.theme.Signal
import com.reelcounter.app.ui.theme.Type
import kotlinx.coroutines.delay

/** Full-screen stop shown when the daily limit is reached. Leaving is instant, continuing takes a wait. */
class BrakeOverlay(
    private val service: AccessibilityService,
    private val store: FeedbrakeStore,
    private val onLeave: () -> Unit,
) {
    private var window: OverlayWindow? = null

    fun show(platform: Platform) {
        if (window != null) return
        val day = store.today.value
        val w = OverlayWindow(service) {
            FeedbrakeTheme(dark = true) {
                Brake(
                    count = day.totalReels,
                    minutes = day.totalMinutes,
                    limit = store.settings.value.reelLimit,
                    app = platform.displayName,
                    onLeave = {
                        hide()
                        onLeave()
                    },
                    onContinue = {
                        store.allowUntil(store.today.value.totalReels + EXTRA_REELS)
                        hide()
                    },
                )
            }
        }
        if (w.show(OverlayWindow.params(MATCH_PARENT, MATCH_PARENT))) window = w
    }

    fun hide() {
        window?.close()
        window = null
    }

    companion object {
        const val EXTRA_REELS = 5
    }
}

private const val WAIT_SECONDS = 10

@Composable
private fun Brake(count: Int, minutes: Int, limit: Int, app: String, onLeave: () -> Unit, onContinue: () -> Unit) {
    var wait by remember { mutableIntStateOf(WAIT_SECONDS) }
    LaunchedEffect(Unit) {
        while (wait > 0) {
            delay(1_000)
            wait--
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Signal.overlay)
            // Swallow touches so swipes don't reach the feed behind.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 96.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("$count", style = Type.hero, color = Signal.over)
        Text("videos today", style = Type.title, color = Signal.onOverlay)
        Spacer(Modifier.height(12.dp))
        Text(
            if (minutes > 0) "You set your limit at $limit. That's ${formatMinutes(minutes)} so far." else "You set your limit at $limit.",
            style = Type.body,
            color = Signal.onOverlayMuted,
        )
        Spacer(Modifier.height(40.dp))
        PrimaryButton("Leave $app", onLeave, Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        TextButton(onClick = onContinue, enabled = wait == 0, modifier = Modifier.fillMaxWidth()) {
            Text(
                if (wait > 0) "${BrakeOverlay.EXTRA_REELS} more in $wait s" else "${BrakeOverlay.EXTRA_REELS} more",
                style = Type.label,
                color = Signal.onOverlayMuted,
            )
        }
    }
}
