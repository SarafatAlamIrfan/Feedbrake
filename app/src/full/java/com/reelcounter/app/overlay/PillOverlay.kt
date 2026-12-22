package com.reelcounter.app.overlay

import android.accessibilityservice.AccessibilityService
import android.view.WindowManager.LayoutParams.WRAP_CONTENT
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.reelcounter.app.core.CameraCutout
import com.reelcounter.app.core.Platform
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.core.levelFor
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.data.PillPosition
import com.reelcounter.app.ui.theme.FeedbrakeTheme
import com.reelcounter.app.ui.theme.Signal
import com.reelcounter.app.ui.theme.Type

/** The small live counter shown at the top of the screen while watching short videos. */
class PillOverlay(
    private val service: AccessibilityService,
    private val store: FeedbrakeStore,
    private val onLeave: () -> Unit,
) {
    private var window: OverlayWindow? = null
    private var platform: Platform? = null
    private var shownPosition: PillPosition? = null

    /** Set when the user hides the pill; it stays hidden until they come back to the feed. */
    private var dismissed = false

    fun show(platform: Platform) {
        if (dismissed) return
        val position = store.settings.value.pillPosition
        if (window != null && this.platform == platform && shownPosition == position) return
        close()
        this.platform = platform
        shownPosition = position
        // The gap keeps the text clear of the camera when the pill wraps around it.
        val cutout = if (position == PillPosition.AROUND_CAMERA) CameraCutout.centred(service) else null
        val w = OverlayWindow(service) {
            FeedbrakeTheme(dark = true) {
                Pill(platform, store, cutout?.width() ?: 0, onLeave) {
                    dismissed = true
                    close()
                }
            }
        }
        if (w.show(params(position))) window = w
    }

    /** End of a watching session. */
    fun hide() {
        close()
        dismissed = false
    }

    fun reposition() {
        val p = platform ?: return
        if (window == null) return
        close()
        show(p)
    }

    private fun close() {
        window?.close()
        window = null
    }

    private fun params(position: PillPosition) = OverlayWindow.params(WRAP_CONTENT, WRAP_CONTENT).apply {
        val gap = (6 * service.resources.displayMetrics.density).toInt()
        val cutout = CameraCutout.centred(service)
        y = if (position == PillPosition.AROUND_CAMERA && cutout != null) {
            val pillHeight = PILL_HEIGHT_DP * service.resources.displayMetrics.density
            (cutout.centerY() - pillHeight / 2).toInt().coerceAtLeast(0)
        } else {
            maxOf(CameraCutout.statusBarHeight(service), cutout?.bottom ?: 0) + gap
        }
    }
}

private const val PILL_HEIGHT_DP = 34

@Composable
private fun Pill(platform: Platform, store: FeedbrakeStore, cameraWidthPx: Int, onLeave: () -> Unit, onHide: () -> Unit) {
    val today by store.today.collectAsState()
    val settings by store.settings.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    val count = today.totalReels
    val limit = settings.reelLimit
    val colour = Signal.of(levelFor(count, limit))
    val camera = with(LocalDensity.current) { cameraWidthPx.toDp() }

    Column(
        Modifier
            .clip(RoundedCornerShape(if (expanded) 22.dp else 17.dp))
            .background(Signal.overlay)
            .clickable(onClickLabel = if (expanded) "Collapse" else "Show details") { expanded = !expanded }
            .then(if (expanded) Modifier.width(272.dp) else Modifier),
    ) {
        Row(
            Modifier
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier)
                .heightIn(min = PILL_HEIGHT_DP.dp)
                .padding(horizontal = 14.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$count of $limit videos today" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (expanded) Arrangement.SpaceBetween else Arrangement.Start,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(colour))
                Spacer(Modifier.width(8.dp))
                Text("$count", style = Type.pill, color = Signal.onOverlay)
            }
            Spacer(Modifier.width(if (camera > 0.dp) camera + 20.dp else 5.dp))
            Text("/ $limit", style = Type.pill, color = Signal.onOverlayMuted)
        }
        if (expanded) {
            Text(
                "${platform.displayName} · ${formatMinutes(today.totalMinutes)} on short videos today",
                Modifier.padding(horizontal = 14.dp),
                style = Type.small,
                color = Signal.onOverlayMuted,
            )
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = onHide) { Text("Hide for now", style = Type.label, color = Signal.onOverlayMuted) }
                TextButton(onClick = onLeave) { Text("Leave feed", style = Type.label, color = Signal.onOverlay) }
            }
        }
    }
}
