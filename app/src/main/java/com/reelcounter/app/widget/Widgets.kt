package com.reelcounter.app.widget

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.reelcounter.app.Edition
import com.reelcounter.app.MainActivity
import com.reelcounter.app.core.DayStats
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.core.levelFor
import com.reelcounter.app.data.FeedbrakeStore
import com.reelcounter.app.ui.theme.Signal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

private val Surface = ColorProvider(day = Color(0xFFF5F7F7), night = Color(0xFF161A1C))
private val Ink = ColorProvider(day = Color(0xFF14181A), night = Color(0xFFECEFF0))
private val Soft = ColorProvider(day = Color(0xFF556064), night = Color(0xFFA3ADB0))
private val Track = ColorProvider(day = Color(0xFFD5DBDD), night = Color(0xFF2A3134))

/** Base for the three sizes: reads live data and opens the app when tapped. */
abstract class FeedbrakeWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val store = FeedbrakeStore.get(context)
        store.refreshDay()
        provideContent {
            val today by store.today.collectAsState()
            val settings by store.settings.collectAsState()
            Content(
                today,
                settings.limit(Edition.metric),
                GlanceModifier
                    .fillMaxSize()
                    .background(Surface)
                    .cornerRadius(20.dp)
                    .clickable(actionStartActivity(Intent(context, MainActivity::class.java))),
            )
        }
    }

    @Composable
    abstract fun Content(today: DayStats, limit: Int, frame: GlanceModifier)
}

private val unit = if (Edition.metric == Metric.REELS) "videos" else "min"

private fun signal(value: Int, limit: Int) = levelFor(value, limit).let {
    ColorProvider(day = Signal.of(it, dark = false), night = Signal.of(it, dark = true))
}

@Composable
private fun Big(value: Int, limit: Int, size: TextUnit) {
    Text("$value", style = TextStyle(color = signal(value, limit), fontSize = size, fontWeight = FontWeight.Bold), maxLines = 1)
}

@Composable
private fun Label(text: String) = Text(text, style = TextStyle(color = Soft, fontSize = 13.sp), maxLines = 1)

@Composable
private fun Progress(value: Int, limit: Int) {
    LinearProgressIndicator(
        progress = (value.toFloat() / limit).coerceIn(0f, 1f),
        modifier = GlanceModifier.fillMaxWidth().height(6.dp),
        color = signal(value, limit),
        backgroundColor = Track,
    )
}

class CompactWidget : FeedbrakeWidget() {
    @Composable
    override fun Content(today: DayStats, limit: Int, frame: GlanceModifier) {
        val value = today.value(Edition.metric)
        Row(
            frame.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Big(value, limit, 24.sp)
            Spacer(GlanceModifier.width(6.dp))
            Label("/ $limit $unit")
        }
    }
}

class SquareWidget : FeedbrakeWidget() {
    @Composable
    override fun Content(today: DayStats, limit: Int, frame: GlanceModifier) {
        val value = today.value(Edition.metric)
        Column(frame.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Big(value, limit, 44.sp)
            Label("of $limit $unit")
            Spacer(GlanceModifier.height(10.dp))
            Progress(value, limit)
        }
    }
}

class WideWidget : FeedbrakeWidget() {
    @Composable
    override fun Content(today: DayStats, limit: Int, frame: GlanceModifier) {
        val metric = Edition.metric
        val value = today.value(metric)
        Column(frame.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(GlanceModifier.defaultWeight()) {
                    Big(value, limit, 40.sp)
                    Label("of $limit $unit")
                }
                Column(horizontalAlignment = Alignment.End) {
                    (today.reels.keys + today.millis.keys).filter { today.value(metric, it) > 0 }
                        .sortedByDescending { today.value(metric, it) }
                        .take(3)
                        .forEach { p ->
                            val v = today.value(metric, p)
                            Text(
                                "${p.displayName}  ${if (metric == Metric.REELS) "$v" else formatMinutes(v)}",
                                style = TextStyle(color = Ink, fontSize = 13.sp),
                                maxLines = 1,
                            )
                        }
                }
            }
            Spacer(GlanceModifier.height(10.dp))
            Progress(value, limit)
        }
    }
}

// Receiver names are the ones 1.x used, so widgets already on home screens keep working.
class ReelWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SquareWidget()
}

class ReelCompactWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactWidget()
}

class ReelDetailedWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WideWidget()
}

/** Redraws the widgets shortly after the numbers or the limit change. */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(context: Context, store: FeedbrakeStore) {
        scope.launch {
            combine(store.today, store.settings) { day, s -> day.reels to (day.totalMinutes to s.limit(Edition.metric)) }
                .drop(1)
                .collectLatest {
                    // Wait for a pause in swiping: launchers slow down when widgets redraw constantly.
                    delay(1_500)
                    listOf(SquareWidget(), CompactWidget(), WideWidget()).forEach { widget ->
                        runCatching { widget.updateAll(context) }.onFailure { Log.w("Feedbrake", "Widget update failed", it) }
                    }
                }
        }
    }
}
