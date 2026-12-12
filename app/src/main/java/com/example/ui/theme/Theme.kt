package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val BerryDarkColorScheme = darkColorScheme(
    primary = BerryPrimaryDark,
    onPrimary = BerryOnPrimaryDark,
    primaryContainer = BerryPrimaryContainerDark,
    onPrimaryContainer = BerryOnPrimaryContainerDark,
    secondary = BerrySecondaryDark,
    onSecondary = BerryOnSecondaryDark,
    secondaryContainer = BerrySecondaryContainerDark,
    onSecondaryContainer = BerryOnSecondaryContainerDark,
    tertiary = BerryTertiaryDark,
    onTertiary = BerryOnTertiaryDark,
    tertiaryContainer = BerryTertiaryContainerDark,
    onTertiaryContainer = BerryOnTertiaryContainerDark,
    background = BerryBackgroundDark,
    onBackground = BerryOnSurfaceDark,
    surface = BerrySurfaceDark,
    onSurface = BerryOnSurfaceDark,
    surfaceVariant = BerrySurfaceVariantDark,
    onSurfaceVariant = BerryOnSurfaceVariantDark,
    outline = BerryOutlineDark
)

private val BerryLightColorScheme = lightColorScheme(
    primary = BerryPrimary,
    onPrimary = BerryOnPrimary,
    primaryContainer = BerryPrimaryContainer,
    onPrimaryContainer = BerryOnPrimaryContainer,
    secondary = BerrySecondary,
    onSecondary = BerryOnSecondary,
    secondaryContainer = BerrySecondaryContainer,
    onSecondaryContainer = BerryOnSecondaryContainer,
    tertiary = BerryTertiary,
    onTertiary = BerryOnTertiary,
    tertiaryContainer = BerryTertiaryContainer,
    onTertiaryContainer = BerryOnTertiaryContainer,
    background = BerryBackgroundLight,
    onBackground = BerryOnSurfaceLight,
    surface = BerrySurfaceLight,
    onSurface = BerryOnSurfaceLight,
    surfaceVariant = BerrySurfaceVariantLight,
    onSurfaceVariant = BerryOnSurfaceVariantLight,
    outline = BerryOutlineLight
)

val BeriChatShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun BeriChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> BerryDarkColorScheme
        else -> BerryLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BeriChatTypography,
        shapes = BeriChatShapes,
        content = content
    )
}
