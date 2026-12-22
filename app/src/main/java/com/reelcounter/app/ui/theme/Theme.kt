package com.reelcounter.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.reelcounter.app.core.Level

/**
 * Asphalt greys with the colours of a traffic light. Colour only ever means "how close to the
 * limit"; everything else, buttons included, is plain ink.
 */
private val Dark = darkColorScheme(
    primary = Color(0xFFECEFF0),
    onPrimary = Color(0xFF14181A),
    background = Color(0xFF101314),
    onBackground = Color(0xFFECEFF0),
    surface = Color(0xFF101314),
    onSurface = Color(0xFFECEFF0),
    surfaceVariant = Color(0xFF1B2022),
    onSurfaceVariant = Color(0xFFA3ADB0),
    surfaceContainer = Color(0xFF161A1C),
    secondaryContainer = Color(0xFF2A3134),
    onSecondaryContainer = Color(0xFFECEFF0),
    outline = Color(0xFF4A5458),
    outlineVariant = Color(0xFF2A3134),
    error = Color(0xFFFF6B57),
)

private val Light = lightColorScheme(
    primary = Color(0xFF14181A),
    onPrimary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F7F7),
    onBackground = Color(0xFF14181A),
    surface = Color(0xFFF5F7F7),
    onSurface = Color(0xFF14181A),
    surfaceVariant = Color(0xFFE7EBEC),
    onSurfaceVariant = Color(0xFF556064),
    surfaceContainer = Color(0xFFECF0F0),
    secondaryContainer = Color(0xFFD9DFE1),
    onSecondaryContainer = Color(0xFF14181A),
    outline = Color(0xFF8A9599),
    outlineVariant = Color(0xFFD5DBDD),
    error = Color(0xFFC4301C),
)

@Composable
fun FeedbrakeTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (dark) Dark else Light, content = content)
}

object Signal {
    val calm = Color(0xFF35A67A)
    val close = Color(0xFFE59A1F)
    val over = Color(0xFFFF5A44)

    /** Overlays sit on top of video, so they are dark in both themes. */
    val overlay = Color(0xFF101314)
    val onOverlay = Color(0xFFFFFFFF)
    val onOverlayMuted = Color(0xFFB4BDC0)

    /** The bright signal colours are too faint on a light background, so that gets darker ones. */
    fun of(level: Level, dark: Boolean): Color = when (level) {
        Level.CALM -> if (dark) calm else Color(0xFF1F7A57)
        Level.CLOSE -> if (dark) close else Color(0xFF946000)
        Level.OVER -> if (dark) over else Color(0xFFC4301C)
    }

    @Composable
    fun of(level: Level): Color = of(level, dark = MaterialTheme.colorScheme.background.luminance() < 0.5f)
}

object Type {
    private const val TABULAR = "tnum"
    val hero = TextStyle(fontSize = 88.sp, lineHeight = 88.sp, fontWeight = FontWeight.Medium, letterSpacing = (-4).sp, fontFeatureSettings = TABULAR)
    val title = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp)
    val section = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 16.sp, lineHeight = 23.sp)
    val label = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium)
    val number = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = TABULAR)
    val small = TextStyle(fontSize = 14.sp, lineHeight = 19.sp)
    val pill = TextStyle(fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = TABULAR)
}
