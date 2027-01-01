package com.example.geoquiz.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Boda palette: deep green + amber on a warm off-white ground.
val BodaGreen = Color(0xFF0E5A3A)
val BodaAmber = Color(0xFFF4B400)

private val LightColors = lightColorScheme(
    primary = BodaGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEFE3),
    onPrimaryContainer = Color(0xFF0B4A30),
    secondary = BodaAmber,
    onSecondary = Color(0xFF1B1F1A),
    secondaryContainer = Color(0xFFFCEFC7),
    onSecondaryContainer = Color(0xFF4F3500),
    tertiary = Color(0xFF2B5FAF),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFE3E8F7),
    onTertiaryContainer = Color(0xFF2B3E7A),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFCE3D6),
    onErrorContainer = Color(0xFF8A3A12),
    background = Color(0xFFF7F6F2),
    onBackground = Color(0xFF1B1F1A),
    surface = Color.White,
    onSurface = Color(0xFF1B1F1A),
    surfaceVariant = Color(0xFFF2F1EC),
    onSurfaceVariant = Color(0xFF5B6159),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF2F1EC),
    outline = Color(0xFFCFCCC2),
    outlineVariant = Color(0xFFE4E2DA),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7FD3A6),
    onPrimary = Color(0xFF00391F),
    primaryContainer = Color(0xFF0E5A3A),
    onPrimaryContainer = Color(0xFFDCEFE3),
    secondary = BodaAmber,
    onSecondary = Color(0xFF1B1F1A),
    secondaryContainer = Color(0xFF5A4300),
    onSecondaryContainer = Color(0xFFFCEFC7),
    tertiary = Color(0xFFAFC6FF),
    onTertiary = Color(0xFF002D6E),
    tertiaryContainer = Color(0xFF26407A),
    onTertiaryContainer = Color(0xFFE3E8F7),
    errorContainer = Color(0xFF6B2A0B),
    onErrorContainer = Color(0xFFFCE3D6),
    background = Color(0xFF121512),
    onBackground = Color(0xFFE3E3DC),
    surface = Color(0xFF1B1F1A),
    onSurface = Color(0xFFE3E3DC),
    surfaceVariant = Color(0xFF2A2F29),
    onSurfaceVariant = Color(0xFFC1C7BE),
    surfaceContainer = Color(0xFF1B1F1A),
    surfaceContainerHigh = Color(0xFF2A2F29),
    outline = Color(0xFF8B9188),
    outlineVariant = Color(0xFF3A4038),
)

/** Colours for the drawn map placeholder, which Material roles don't cover. */
@Immutable
data class MapColors(val land: Color, val park: Color, val road: Color)

val LocalMapColors = staticCompositionLocalOf {
    MapColors(land = Color(0xFFE6EDE3), park = Color(0xFFD3E4D0), road = Color.White)
}

private val BaseTypography = Typography()

private val AppTypography = BaseTypography.copy(
    headlineMedium = BaseTypography.headlineMedium.copy(fontWeight = FontWeight.Bold, fontSize = 28.sp),
    headlineSmall = BaseTypography.headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLarge = BaseTypography.titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMedium = BaseTypography.titleMedium.copy(fontWeight = FontWeight.Bold),
    labelLarge = BaseTypography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun GeoQuizTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalMapColors provides if (darkTheme) {
                MapColors(land = Color(0xFF243024), park = Color(0xFF2C3B2B), road = Color(0xFF3E463D))
            } else {
                MapColors(land = Color(0xFFE6EDE3), park = Color(0xFFD3E4D0), road = Color.White)
            },
            content = content,
        )
    }
}
