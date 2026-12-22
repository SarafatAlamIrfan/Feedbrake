package com.reelcounter.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.core.Level
import com.reelcounter.app.setup.SetupStep
import com.reelcounter.app.ui.components.Line
import com.reelcounter.app.ui.components.Muted
import com.reelcounter.app.ui.components.PrimaryButton
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SecondaryButton
import com.reelcounter.app.ui.theme.Signal
import com.reelcounter.app.ui.theme.Type

/** Shown before any permission is requested: what it is for, what it sees, what is kept. */
@Composable
fun DisclosureScreen(onAccept: () -> Unit, onSkip: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding, vertical = 32.dp)) {
        Text(Edition.PERMISSION_TITLE, style = Type.title)
        Spacer(Modifier.height(24.dp))
        Edition.disclosure.forEach { (heading, text) ->
            Text(heading, style = Type.section)
            Spacer(Modifier.height(4.dp))
            Text(text, style = Type.body)
            Spacer(Modifier.height(20.dp))
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Agree and set up", onAccept, Modifier.fillMaxWidth())
        TextButton(onSkip, Modifier.fillMaxWidth()) { Text("Not now", style = Type.label) }
    }
}

@Composable
fun SetupScreen(steps: List<SetupStep>, ticked: Set<String>, onTick: (String, Boolean) -> Unit, onDone: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            ScreenTitle("Permissions", onBack = onDone)
            val next = steps.firstOrNull { !it.isDone(ticked) }
            steps.forEachIndexed { i, step ->
                if (i > 0) Line()
                Step(step, primary = step == next, ticked, onTick)
            }
        }
        DoneBar(onDone)
    }
}

/** Always visible, so nobody is left wondering how to finish. */
@Composable
fun DoneBar(onDone: () -> Unit) {
    PrimaryButton("Done", onDone, Modifier.fillMaxWidth().padding(horizontal = ScreenPadding, vertical = 12.dp))
}

private fun SetupStep.isDone(ticked: Set<String>) = done ?: (id in ticked)

@Composable
fun Step(step: SetupStep, primary: Boolean, ticked: Set<String> = emptySet(), onTick: (String, Boolean) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val done = step.isDone(ticked)
    Column(Modifier.padding(horizontal = ScreenPadding, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.title, Modifier.weight(1f), style = Type.section)
                if (done) Icon(Icons.Filled.CheckCircle, contentDescription = "Done", tint = Signal.of(Level.CALM))
            }
            Muted(step.why)
        }
        if (!done) {
            step.howTo.forEachIndexed { i, line ->
                Row {
                    Text("${i + 1}", Modifier.width(24.dp), style = Type.number)
                    Text(line, Modifier.weight(1f), style = Type.body)
                }
            }
            step.note?.let { Muted(it) }
            if (primary) {
                PrimaryButton(step.actionLabel, { step.action(context) })
            } else {
                SecondaryButton(step.actionLabel, { step.action(context) })
            }
        }
        // The app can't check these, so the user says when they are finished.
        if (step.done == null) {
            TextButton({ onTick(step.id, !done) }) { Text(if (done) "Show steps again" else "I've done this", style = Type.label) }
        }
    }
}
