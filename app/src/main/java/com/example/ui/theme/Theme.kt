package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ChalkForest,
    onPrimary = Color.White,
    primaryContainer = ChalkMintSoft,
    onPrimaryContainer = ChalkForestDeep,
    secondary = ChalkAmber,
    onSecondary = Color.White,
    secondaryContainer = ChalkAmberContainer,
    onSecondaryContainer = Color(0xFF4A2E00),
    tertiary = ChalkTerracotta,
    onTertiary = Color.White,
    tertiaryContainer = ChalkTerracottaSoft,
    onTertiaryContainer = Color(0xFF5A1D0E),
    background = ChalkPaper,
    onBackground = ChalkInk,
    surface = ChalkCardWhite,
    onSurface = ChalkInk,
    surfaceVariant = ChalkSageContainer,
    onSurfaceVariant = ChalkInkMuted,
    surfaceContainerLowest = ChalkCardWhite,
    surfaceContainerLow = ChalkSurfaceLow,
    surfaceContainer = ChalkSageContainer,
    surfaceContainerHigh = ChalkSurfaceHigh,
    surfaceContainerHighest = ChalkOutlineSoft,
    outline = ChalkOutline,
    outlineVariant = ChalkOutlineSoft,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkMintPrimary,
    onPrimary = Color(0xFF0A2418),
    primaryContainer = DarkMintContainer,
    onPrimaryContainer = ChalkMintSoft,
    secondary = DarkMarigold,
    onSecondary = Color(0xFF3E2C00),
    secondaryContainer = DarkMarigoldContainer,
    onSecondaryContainer = ChalkMarigold,
    tertiary = DarkTerracotta,
    onTertiary = Color(0xFF45160A),
    tertiaryContainer = DarkTerracottaContainer,
    onTertiaryContainer = Color(0xFFFFDBCF),
    background = DarkBoardBg,
    onBackground = DarkBoardInk,
    surface = DarkBoardSurface,
    onSurface = DarkBoardInk,
    surfaceVariant = DarkBoardContainer,
    onSurfaceVariant = DarkBoardMuted,
    surfaceContainerLowest = Color(0xFF0A140F),
    surfaceContainerLow = DarkBoardSurface,
    surfaceContainer = DarkBoardContainer,
    surfaceContainerHigh = DarkBoardContainerHigh,
    surfaceContainerHighest = Color(0xFF305142),
    outline = DarkBoardOutline,
    outlineVariant = Color(0xFF253D32),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun TrucBangTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    // Intentionally preserve our cohesive Chalkboard Studio palette instead of overriding with wallpaper dynamicColor
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
