package com.picsort.demo.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class Palette(
    val canvas: Color, val paper: Color, val ink: Color, val muted: Color,
    val line: Color, val green: Color, val onGreen: Color, val wash: Color,
    val red: Color, val redInk: Color, val redWash: Color, val mat: Color,
)
private val Light = Palette(
    Color(0xFFF7F7F4), Color.White, Color(0xFF222222), Color(0xFF626262),
    Color(0xFFDEDEDB), Color(0xFF426958), Color.White, Color(0xFFDDE7DE),
    Color(0xFFFF5C5C), Color(0xFFAD3033), Color(0xFFFBEAE7), Color(0xFFE6E7E2),
)
private val Dark = Palette(
    Color(0xFF141414), Color(0xFF222222), Color(0xFFF5F5F5), Color(0xFFB6B6B6),
    Color(0xFF383838), Color(0xFF95BBA9), Color(0xFF172820), Color(0xFF2C3C34),
    Color(0xFFFF7171), Color(0xFFFF9292), Color(0xFF40282A), Color(0xFF282B29),
)
private val LocalPalette = staticCompositionLocalOf { Light }
val tokens @Composable get() = LocalPalette.current

@Composable
fun PicSortTheme(dark: Boolean, content: @Composable () -> Unit) {
    val p = if (dark) Dark else Light
    val base = if (dark) darkColorScheme() else lightColorScheme()
    CompositionLocalProvider(LocalPalette provides p) {
        MaterialTheme(colorScheme = base.copy(
            primary = p.green, onPrimary = p.onGreen, primaryContainer = p.wash,
            onPrimaryContainer = p.ink, secondary = p.green, onSecondary = p.onGreen,
            secondaryContainer = p.line, onSecondaryContainer = p.ink, background = p.canvas, onBackground = p.ink,
            surface = p.paper, onSurface = p.ink, onSurfaceVariant = p.muted,
            surfaceVariant = p.wash, surfaceContainerHigh = p.paper,
            outline = p.muted, outlineVariant = p.line, error = p.redInk,
        ), content = content)
    }
}
