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

private val FiveGDarkColorScheme = darkColorScheme(
    primary = SignalCyanDark,
    onPrimary = OnSignalCyanDark,
    primaryContainer = SignalCyanContainerDark,
    onPrimaryContainer = OnSignalCyanContainerDark,
    secondary = NrEmeraldDark,
    onSecondary = OnNrEmeraldDark,
    secondaryContainer = NrEmeraldContainerDark,
    onSecondaryContainer = OnNrEmeraldContainerDark,
    tertiary = AmberSignalDark,
    onTertiary = OnAmberSignalDark,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = OnAmberContainerDark,
    background = ObsidianCanvas,
    onBackground = DarkOnSurface,
    surface = ObsidianSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = DarkError,
    onError = DarkOnError
)

private val FiveGLightColorScheme = lightColorScheme(
    primary = SignalCyanLight,
    onPrimary = OnSignalCyanLight,
    primaryContainer = SignalCyanContainerLight,
    onPrimaryContainer = OnSignalCyanContainerLight,
    secondary = NrEmeraldLight,
    onSecondary = OnNrEmeraldLight,
    secondaryContainer = NrEmeraldContainerLight,
    onSecondaryContainer = OnNrEmeraldContainerLight,
    tertiary = AmberSignalLight,
    onTertiary = OnAmberSignalLight,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = OnAmberContainerLight,
    background = BlueprintCanvas,
    onBackground = LightOnSurface,
    surface = BlueprintSurface,
    onSurface = LightOnSurface,
    surfaceVariant = BlueprintSurfaceContainer,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = BlueprintSurface,
    surfaceContainerLow = BlueprintSurfaceLow,
    surfaceContainer = BlueprintSurfaceContainer,
    surfaceContainerHigh = BlueprintSurfaceHigh,
    outline = BlueprintOutline,
    outlineVariant = BlueprintOutlineVariant,
    error = LightError,
    onError = LightOnError
)

val FiveGShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MyApplicationTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) FiveGDarkColorScheme else FiveGLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !darkTheme
                    isAppearanceLightNavigationBars = !darkTheme
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = FiveGShapes,
        content = content
    )
}
