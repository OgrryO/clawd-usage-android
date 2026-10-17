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
private val Light = lightColorScheme(
    primary = Color(0xFF9A4527), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF), onPrimaryContainer = Color(0xFF3A0B00),
    secondary = Color(0xFF77574C), secondaryContainer = Color(0xFFFFDBCF),
    tertiary = Color(0xFF6B5E2F), tertiaryContainer = Color(0xFFF4E2A7),
    surface = Color(0xFFFFF8F6), surfaceContainer = Color(0xFFFCEAE4),
    surfaceContainerHigh = Color(0xFFF6E4DE), surfaceContainerHighest = Color(0xFFF1DFD9),
)
private val Dark = darkColorScheme(
    primary = Color(0xFFFFB59C), onPrimary = Color(0xFF5D1900),
    primaryContainer = Color(0xFF7C2E12), onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFFE7BDB0), secondaryContainer = Color(0xFF5D4036),
    tertiary = Color(0xFFD7C68D), tertiaryContainer = Color(0xFF524619),
    surface = Color(0xFF1A1110), surfaceContainer = Color(0xFF271D1B),
    surfaceContainerHigh = Color(0xFF322825), surfaceContainerHighest = Color(0xFF3D3230),
)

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
