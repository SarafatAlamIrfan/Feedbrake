package com.reelcounter.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.reelcounter.app.Edition
import com.reelcounter.app.ui.components.PrimaryButton
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SecondaryButton
import com.reelcounter.app.ui.components.SectionTitle
import com.reelcounter.app.ui.theme.Type

@Composable
fun WarningsScreen(tracking: Boolean, onChooseApps: () -> Unit, onTurnOff: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Warnings from other apps", onBack)
        if (Edition.HAS_OVERLAYS) {
            Paragraph("Some apps refuse to open while any accessibility service they don't know is switched on. They can't tell which ones are harmless.")
            SectionTitle("What you can do")
            Paragraph("The warning only appears while Feedbrake is on. Choose the apps that show it, and Feedbrake turns itself off whenever you open one.")
            Column(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)) { PrimaryButton("Choose apps", onChooseApps) }
            Paragraph("You can also turn it off yourself.")
            if (tracking) {
                Column(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)) { SecondaryButton("Turn off tracking now", onTurnOff) }
            }
            Paragraph("Or use Turn off in Feedbrake's notification, or add the Feedbrake tile to your Quick Settings. A notification then takes you back to turn it on.")
            SectionTitle("To never see it")
            Paragraph("Use Feedbrake Lite instead. It has no accessibility service, so there is nothing for these apps to find. It measures time, not single videos.")
        } else {
            Paragraph("Feedbrake Lite has no accessibility service and can't draw over other apps, which is what these warnings are usually about.")
            Paragraph("If you still see one, check that Feedbrake (the full version) isn't installed too. Some apps also warn about anything installed from a file.")
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Paragraph(text: String) = Text(text, Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp), style = Type.body)
