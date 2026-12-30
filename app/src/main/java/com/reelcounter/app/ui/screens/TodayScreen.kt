package com.reelcounter.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.core.DayStats
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.data.Settings
import com.reelcounter.app.ui.TrackingStatus
import com.reelcounter.app.ui.components.Line
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.PowerButton
import com.reelcounter.app.ui.components.PrimaryButton
import com.reelcounter.app.ui.components.RoadGauge
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SectionTitle
import com.reelcounter.app.ui.components.ShareBar
import com.reelcounter.app.ui.theme.Type
import kotlin.math.roundToInt

@Composable
fun TodayScreen(today: DayStats, settings: Settings, streak: Int, status: TrackingStatus, onPower: (Boolean) -> Unit, onSetUp: () -> Unit) {
    val metric = Edition.metric
    val value = today.value(metric)
    val limit = settings.limit(metric)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        if (Edition.HAS_POWER_BUTTON) {
            // Shows what is really happening: without the Android permission it is off, whatever was chosen.
            val on = settings.power && status == TrackingStatus.ON
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenTitle("Today") }
                PowerButton(on, Modifier.padding(end = ScreenPadding, top = 8.dp)) { onPower(!on) }
            }
            if (!settings.power) Muted("Feedbrake is off. Nothing is being counted.", Modifier.padding(horizontal = ScreenPadding))
        } else {
            ScreenTitle("Today")
        }
        if (settings.power && status != TrackingStatus.ON) TrackingNotice(status, onSetUp)

        Row(Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoadGauge(value, limit, Modifier.width(76.dp).height(280.dp))
            Spacer(Modifier.width(24.dp))
            Column {
                Text("$value", style = Type.hero)
                Text(if (metric == Metric.REELS) "videos" else "minutes", style = Type.title)
                Spacer(Modifier.height(16.dp))
                Text(remaining(value, limit, metric), style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        Spacer(Modifier.height(12.dp))
        if (metric == Metric.REELS) {
            Fact("Time watching", formatMinutes(today.totalMinutes))
            Fact("Distance scrolled", scrolledDistance(today.totalReels))
        }
        Fact("Days in a row within your limit", "$streak")

        SectionTitle("By app")
        val rows = (settings.platforms + today.reels.keys + today.millis.keys)
            .filter { it in settings.platforms || today.value(metric, it) > 0 }
            .sortedByDescending { today.value(metric, it) }
        if (rows.isEmpty()) Muted("No apps chosen. Pick some in Settings.", Modifier.padding(horizontal = ScreenPadding))
        rows.forEach { p ->
            val v = today.value(metric, p)
            Column(Modifier.padding(horizontal = ScreenPadding, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(p.displayName, style = Type.body)
                    Text(if (metric == Metric.REELS) "$v" else formatMinutes(v), style = Type.number)
                }
                ShareBar(if (value == 0) 0f else v.toFloat() / value, Modifier.fillMaxWidth().height(6.dp))
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

private fun remaining(value: Int, limit: Int, metric: Metric): String {
    fun amount(n: Int) = if (metric == Metric.REELS) "$n" else formatMinutes(n)
    return when {
        value < limit -> "${amount(limit - value)} left before your limit of ${amount(limit)}"
        value == limit -> "You're at your limit of ${amount(limit)}"
        else -> "${amount(value - limit)} over your limit of ${amount(limit)}"
    }
}

/** Every video is one screen height of thumb travel. */
@Composable
private fun scrolledDistance(videos: Int): String {
    val m = LocalContext.current.resources.displayMetrics
    val metres = videos * (m.heightPixels / m.ydpi) * 0.0254f
    return if (metres < 10) "${(metres * 10).roundToInt() / 10f} m" else "${metres.roundToInt()} m"
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = Type.number)
    }
    Line()
}

@Composable
private fun TrackingNotice(status: TrackingStatus, onSetUp: () -> Unit) {
    Column(
        Modifier
            .padding(horizontal = ScreenPadding, vertical = 8.dp)
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (status == TrackingStatus.STALLED) "Tracking was stopped by your phone" else "Tracking is off", style = Type.section)
            Muted(
                if (status == TrackingStatus.STALLED) {
                    "It's switched on in settings but not running. Turn it off and on again, then follow \"Let it run in the background\"."
                } else {
                    "Nothing is being counted right now."
                },
            )
        }
        PrimaryButton(if (status == TrackingStatus.STALLED) "Fix it" else "Turn on tracking", onSetUp)
    }
}
