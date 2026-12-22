package com.reelcounter.app.ui.screens

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.core.DayStats
import com.reelcounter.app.core.Metric
import com.reelcounter.app.core.StatsMath
import com.reelcounter.app.core.formatMinutes
import com.reelcounter.app.data.Settings
import com.reelcounter.app.ui.components.DayBars
import com.reelcounter.app.ui.components.Line
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** [month] holds the last 30 days in date order, ending today. */
@Composable
fun HistoryScreen(month: List<DayStats>, settings: Settings) {
    val metric = Edition.metric
    val limit = settings.limit(metric)
    var range by rememberSaveable { mutableIntStateOf(7) }
    val days = month.takeLast(range)
    var selected by remember(range) { mutableIntStateOf(range - 1) }
    val day = days[selected.coerceIn(days.indices)]
    val summary = StatsMath.summary(days, metric, limit)

    fun show(v: Int) = if (metric == Metric.REELS) "$v" else formatMinutes(v)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("History")
        Row(Modifier.padding(horizontal = ScreenPadding), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30).forEach { n ->
                FilterChip(selected = range == n, onClick = { range = n }, label = { Text("$n days", style = Type.label) })
            }
        }
        if (summary.days == 0) {
            Muted("Your days will show up here once tracking has counted something.", Modifier.padding(ScreenPadding))
            return@Column
        }

        Column(Modifier.padding(horizontal = ScreenPadding, vertical = 16.dp)) {
            Text(dayName(day.date), style = Type.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (metric == Metric.REELS) "${day.totalReels} videos" else formatMinutes(day.totalMinutes), style = Type.title)
            if (metric == Metric.REELS && day.totalMinutes > 0) Muted(formatMinutes(day.totalMinutes))
        }
        DayBars(
            values = days.map { it.value(metric) },
            limit = limit,
            selected = selected,
            description = "Bar chart of the last $range days. Average ${show(summary.average)}, limit ${show(limit)}.",
            modifier = Modifier
                .padding(horizontal = ScreenPadding)
                .fillMaxWidth()
                .height(180.dp)
                .pointerInput(range) {
                    detectTapGestures { selected = (it.x / size.width * range).toInt().coerceIn(0, range - 1) }
                },
        )
        Row(Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp).fillMaxWidth()) {
            if (range == 7) {
                days.forEach {
                    Text(
                        it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                        Modifier.weight(1f),
                        style = Type.small,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            } else {
                Muted(days.first().date.format(DateTimeFormatter.ofPattern("d MMM")), Modifier.weight(1f))
                Muted("Today")
            }
        }
        Muted("Dashed line: your limit of ${show(limit)}. Tap a day for details.", Modifier.padding(horizontal = ScreenPadding, vertical = 4.dp))

        Spacer(Modifier.height(16.dp))
        Stat("Daily average", show(summary.average))
        Stat("Days within your limit", "${summary.daysWithin} of ${summary.days}")
        summary.best?.let { Stat("Lightest day", "${show(it.value(metric))}, ${dayName(it.date)}") }
        Spacer(Modifier.height(32.dp))
    }
}

private fun dayName(date: LocalDate): String = when (date) {
    LocalDate.now() -> "Today"
    LocalDate.now().minusDays(1) -> "Yesterday"
    else -> date.format(DateTimeFormatter.ofPattern("EEE d MMM"))
}

@Composable
private fun Stat(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), style = Type.body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = Type.number)
    }
    Line()
}
