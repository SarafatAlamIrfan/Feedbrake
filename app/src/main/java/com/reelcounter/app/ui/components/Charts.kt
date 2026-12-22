package com.reelcounter.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.reelcounter.app.core.levelFor
import com.reelcounter.app.ui.theme.Signal

/**
 * Today as a strip of road markings: it fills downwards, the way the feed scrolls, towards the
 * stop line at the limit.
 */
@Composable
fun RoadGauge(value: Int, limit: Int, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(value.toFloat(), label = "gauge")
    val empty = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onBackground
    val colour = Signal.of(levelFor(value, limit))
    Canvas(modifier.clearAndSetSemantics { }) {
        val scale = maxOf(limit * 1.25f, animated)
        val marks = 40
        val gap = size.height / marks
        val thickness = gap * 0.45f
        val left = 10.dp.toPx()
        for (i in 0 until marks) {
            val filled = (i + 0.5f) / marks * scale <= animated
            drawRoundRect(
                color = if (filled) colour else empty,
                topLeft = Offset(left, i * gap + (gap - thickness) / 2),
                size = Size(size.width - left * 2, thickness),
                cornerRadius = CornerRadius(thickness / 2),
            )
        }
        val y = limit / scale * size.height
        drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 3.dp.toPx())
    }
}

/** One bar per day with a dashed line at the limit. [selected] is an index into [values]. */
@Composable
fun DayBars(values: List<Int>, limit: Int, selected: Int, description: String, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val base = MaterialTheme.colorScheme.outlineVariant
    val colours = values.map { Signal.of(levelFor(it, limit)) }
    Canvas(modifier.semantics { contentDescription = description }) {
        val top = maxOf(limit * 1.15f, (values.maxOrNull() ?: 0).toFloat())
        val slot = size.width / values.size
        val bar = minOf(slot * 0.62f, 36.dp.toPx())
        values.forEachIndexed { i, v ->
            val h = v / top * size.height
            drawRoundRect(
                color = colours[i].copy(alpha = if (i == selected) 1f else 0.5f),
                topLeft = Offset(i * slot + (slot - bar) / 2, size.height - h),
                size = Size(bar, h),
                cornerRadius = CornerRadius(minOf(4.dp.toPx(), bar / 3)),
            )
        }
        drawLine(base, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        val y = size.height - limit / top * size.height
        drawLine(
            line, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())),
        )
    }
}

@Composable
fun ShareBar(fraction: Float, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier.clearAndSetSemantics { }) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = r)
        if (fraction > 0) drawRoundRect(fill, size = Size((size.width * fraction).coerceAtLeast(size.height), size.height), cornerRadius = r)
    }
}
