package com.reelcounter.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.reelcounter.app.ui.theme.Type

val ScreenPadding = 20.dp
private val ButtonShape = RoundedCornerShape(12.dp)
private val ButtonPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp)

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(onClick, modifier, shape = ButtonShape, contentPadding = ButtonPadding) { Text(text, style = Type.label) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick, modifier, shape = ButtonShape, contentPadding = ButtonPadding) { Text(text, style = Type.label) }
}

/** Filled while Feedbrake is on, an outline while it is off. The word says the same without relying on looks. */
@Composable
fun PowerButton(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val fill = if (on) MaterialTheme.colorScheme.primary else Color.Transparent
    val ink = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, if (on) fill else MaterialTheme.colorScheme.outline, CircleShape)
            .toggleable(on, role = Role.Switch) { onClick() }
            .semantics { contentDescription = "Feedbrake power" }
            .heightIn(min = 52.dp)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Canvas(Modifier.size(22.dp)) {
            val line = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round)
            val inset = line.width / 2
            drawArc(ink, -50f, 280f, false, Offset(inset, inset), Size(size.width - line.width, size.height - line.width), style = line)
            drawLine(ink, Offset(center.x, inset), Offset(center.x, center.y), line.width, StrokeCap.Round)
        }
        Text(if (on) "On" else "Off", style = Type.label, color = ink)
    }
}

@Composable
fun ScreenTitle(text: String, onBack: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = if (onBack == null) ScreenPadding else 8.dp, end = ScreenPadding, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Spacer(Modifier.width(4.dp))
        }
        Text(text, Modifier.semantics { heading() }, style = Type.title)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        Modifier.padding(start = ScreenPadding, end = ScreenPadding, top = 32.dp, bottom = 8.dp).semantics { heading() },
        style = Type.section,
    )
}

@Composable
fun Line() = HorizontalDivider(Modifier.padding(horizontal = ScreenPadding), color = MaterialTheme.colorScheme.outlineVariant)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = Type.small, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RowScope.Labels(title: String, detail: String?) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = Type.body)
        if (detail != null) Muted(detail)
    }
}

private val RowPadding = Modifier.padding(horizontal = ScreenPadding, vertical = 12.dp)

@Composable
fun SwitchRow(title: String, detail: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).then(RowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Labels(title, detail)
        Spacer(Modifier.width(16.dp))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
fun ChoiceRow(title: String, detail: String?, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onSelect).heightIn(min = 56.dp).then(RowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected, onClick = null)
        Spacer(Modifier.width(16.dp))
        Labels(title, detail)
    }
}

@Composable
fun LinkRow(title: String, detail: String?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).then(RowPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Labels(title, detail)
        Spacer(Modifier.width(12.dp))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Large -/+ control. [step] is also the smallest value. */
@Composable
fun Stepper(value: Int, label: String, step: Int, max: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().then(RowPadding), verticalAlignment = Alignment.CenterVertically) {
        StepButton("−", "Lower the limit", value > step) { onChange((value - step).coerceAtLeast(step)) }
        Text(label, Modifier.weight(1f), style = Type.title, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepButton("+", "Raise the limit", value < max) { onChange((value + step).coerceAtMost(max)) }
    }
}

@Composable
private fun StepButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .clip(ButtonShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled, onClickLabel = description, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = Type.title,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
        )
    }
}
