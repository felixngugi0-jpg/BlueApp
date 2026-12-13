package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BlueAppDarkColorScheme = darkColorScheme(
    primary = ElectricBlue,
    onPrimary = TextPrimary,
    primaryContainer = ElectricBlueDeep,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricCyan,
    onSecondary = VoidBlack,
    secondaryContainer = NavySurfaceElevated,
    onSecondaryContainer = ElectricBlueMuted,
    tertiary = SecureGreen,
    onTertiary = VoidBlack,
    tertiaryContainer = SecureGreenContainer,
    onTertiaryContainer = SecureGreenBright,
    error = AlertRed,
    onError = TextPrimary,
    errorContainer = AlertRedContainer,
    onErrorContainer = AlertRedBright,
    background = VoidBlack,
    onBackground = TextPrimary,
    surface = DeepNavy,
    onSurface = TextPrimary,
    surfaceVariant = NavySurface,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = VoidBlack,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavySurfaceElevated,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle
)

val BlueAppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BlueAppTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BlueAppDarkColorScheme,
        typography = BlueAppTypography,
        shapes = BlueAppShapes,
        content = content
    )
}
