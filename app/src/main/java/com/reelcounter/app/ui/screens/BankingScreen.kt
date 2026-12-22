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
import com.reelcounter.app.ui.components.ScreenPadding
import com.reelcounter.app.ui.components.ScreenTitle
import com.reelcounter.app.ui.components.SecondaryButton
import com.reelcounter.app.ui.components.SectionTitle
import com.reelcounter.app.ui.theme.Type

@Composable
fun BankingScreen(tracking: Boolean, onTurnOff: () -> Unit, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("Banking app warnings", onBack)
        if (Edition.HAS_OVERLAYS) {
            Paragraph(
                "Many banking apps warn about any app that has accessibility access or wasn't installed from an app store. " +
                    "Malware abuses the same access, and your bank can't tell which apps are harmless.",
            )
            SectionTitle("What you can do")
            Paragraph("Turn Feedbrake off before you open your bank, then on again afterwards. For a one-tap switch, edit your Quick Settings and add the Feedbrake tile.")
            if (tracking) {
                Column(Modifier.padding(horizontal = ScreenPadding, vertical = 8.dp)) { SecondaryButton("Turn off tracking now", onTurnOff) }
            }
            Paragraph("Or use Feedbrake Lite. It has no accessibility access at all and measures time instead of single videos.")
            SectionTitle("Good to know")
            Paragraph("Feedbrake never receives anything from your banking app. Some banks also warn about every app installed from a file; only an app-store install changes that.")
        } else {
            Paragraph("Feedbrake Lite has no accessibility access and can't draw over other apps, which are the two things banking apps warn about most.")
            Paragraph("If your bank still shows a warning, it may be about apps installed from a file. Check that Feedbrake (the full version) isn't installed as well.")
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun Paragraph(text: String) = Text(text, Modifier.padding(horizontal = ScreenPadding, vertical = 6.dp), style = Type.body)
