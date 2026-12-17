package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemeMode(val key: String, val label: String) {
    DARK("dark", "Violeta"),
    LIGHT("light", "Lavanda"),
    SYSTEM("system", "Sistema");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: DARK
    }
}

private val BedrockDarkColorScheme = darkColorScheme(
    primary = VioletPrimary,
    onPrimary = VioletOnPrimary,
    primaryContainer = VioletPrimaryContainer,
    onPrimaryContainer = VioletOnPrimaryContainer,
    secondary = OrchidSecondary,
    onSecondary = OrchidOnSecondary,
    secondaryContainer = OrchidSecondaryContainer,
    onSecondaryContainer = OrchidOnSecondaryContainer,
    tertiary = EnderCyanTertiary,
    onTertiary = EnderCyanOnTertiary,
    tertiaryContainer = EnderCyanTertiaryContainer,
    onTertiaryContainer = EnderCyanOnTertiaryContainer,
    background = VioletBg,
    onBackground = DarkOnSurface,
    surface = VioletSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = VioletSurfaceHigh,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = VioletBg,
    surfaceContainerLow = VioletSurface,
    surfaceContainer = VioletSurfaceHigh,
    surfaceContainerHigh = VioletSurfaceHighest,
    surfaceContainerHighest = VioletSurfaceHighest,
    outline = VioletOutline,
    outlineVariant = VioletOutlineVariant,
    error = ErrorRed,
    onError = OnErrorRed,
    errorContainer = ErrorContainerDark,
    onErrorContainer = OnErrorContainerDark
)

private val BedrockLightColorScheme = lightColorScheme(
    primary = VioletLightPrimary,
    onPrimary = VioletLightOnPrimary,
    primaryContainer = VioletLightContainer,
    onPrimaryContainer = VioletLightOnContainer,
    secondary = OrchidLightSecondary,
    onSecondary = OrchidLightOnSecondary,
    secondaryContainer = OrchidLightContainer,
    onSecondaryContainer = OrchidLightOnContainer,
    tertiary = IndigoLightTertiary,
    onTertiary = IndigoLightOnTertiary,
    tertiaryContainer = IndigoLightContainer,
    onTertiaryContainer = IndigoLightOnContainer,
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurfaceHigh,
    surfaceContainerHigh = LightSurfaceHighest,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant
)

val BedrockShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BedrockHubTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) BedrockDarkColorScheme else BedrockLightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDarkTheme
                controller.isAppearanceLightNavigationBars = !useDarkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BedrockTypography,
        shapes = BedrockShapes,
        content = content
    )
}
