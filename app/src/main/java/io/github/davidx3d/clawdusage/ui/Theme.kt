package io.github.davidx3d.clawdusage.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Clawd's terracotta as the seed when the wallpaper gives no colors.
private val Dark = darkColorScheme(
    primary = Color(0xFFE5E7EB), onPrimary = Color(0xFF202124),
    primaryContainer = Color(0xFF393B40), onPrimaryContainer = Color(0xFFF3F4F6),
    secondary = Color(0xFFB9BBC4), secondaryContainer = Color(0xFF303238),
    tertiary = Color(0xFFD4D5DA), tertiaryContainer = Color(0xFF3A3B40),
    surface = Color(0xFF17181B), surfaceContainer = Color(0xFF222328),
    surfaceContainerHigh = Color(0xFF2C2E34), surfaceContainerHighest = Color(0xFF393B41),
)
private val Light = Dark
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ClawdTheme(wallpaperColors: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = when {
        wallpaperColors && dark -> dynamicDarkColorScheme(ctx)
        wallpaperColors -> dynamicLightColorScheme(ctx)
        dark -> Dark
        else -> Light
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        content = content,
    )
}
