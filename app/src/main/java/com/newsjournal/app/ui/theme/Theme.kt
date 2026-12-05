package com.newsjournal.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Palette ispirata agli screenshot: carta calda, testo grafite, accento ruggine.
val Rust = Color(0xFFB4532A)
val RustDark = Color(0xFFE07A4F)
val Bolt = Color(0xFFE0452B)

private val LightColors = lightColorScheme(
    primary = Rust,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFF3DDD2),
    onPrimaryContainer = Color(0xFF5A220A),
    secondary = Color(0xFF6F6A63),
    background = Color(0xFFEFEDE8),
    onBackground = Color(0xFF2A2927),
    surface = Color(0xFFEFEDE8),
    onSurface = Color(0xFF2A2927),
    surfaceVariant = Color(0xFFE5E2DB),
    onSurfaceVariant = Color(0xFF85817A),
    surfaceContainerLowest = Color(0xFFFAF9F6),
    surfaceContainerLow = Color(0xFFF6F5F1),
    surfaceContainer = Color(0xFFE9E6E0),
    surfaceContainerHigh = Color(0xFFE2DFD8),
    outline = Color(0xFFCFCBC3),
    outlineVariant = Color(0xFFDDD9D1),
    error = Color(0xFFC0392B),
)

private val DarkColors = darkColorScheme(
    primary = RustDark,
    onPrimary = Color(0xFF3A1505),
    primaryContainer = Color(0xFF5A2A14),
    onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Color(0xFFB1ACA4),
    background = Color(0xFF1C1B19),
    onBackground = Color(0xFFE9E6E0),
    surface = Color(0xFF1C1B19),
    onSurface = Color(0xFFE9E6E0),
    surfaceVariant = Color(0xFF2A2926),
    onSurfaceVariant = Color(0xFF9C978F),
    surfaceContainerLowest = Color(0xFF242320),
    surfaceContainerLow = Color(0xFF282724),
    surfaceContainer = Color(0xFF22211F),
    surfaceContainerHigh = Color(0xFF2E2D2A),
    outline = Color(0xFF45433F),
    outlineVariant = Color(0xFF3A3835),
)

private val AppTypography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.Bold, fontSize = 34.sp, letterSpacing = (-0.5).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 33.sp, letterSpacing = (-0.4).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.Bold),
        titleMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 22.sp),
        bodyLarge = bodyLarge.copy(fontSize = 17.sp, lineHeight = 26.sp),
        bodyMedium = bodyMedium.copy(fontSize = 15.sp, lineHeight = 21.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun NewsJournalTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = AppTypography,
        content = content,
    )
}
