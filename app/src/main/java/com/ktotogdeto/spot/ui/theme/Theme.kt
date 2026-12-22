package com.ktotogdeto.spot.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

private val DarkColorScheme = darkColorScheme(
    primary = SpotPrimaryDark,
    onPrimary = SpotOnPrimaryDark,
    primaryContainer = SpotPrimaryContainerDark,
    onPrimaryContainer = SpotOnPrimaryContainerDark,
    secondary = SpotSecondaryDark,
    onSecondary = SpotOnSecondaryDark,
    background = SpotBackgroundDark,
    onBackground = SpotOnBackgroundDark,
    surface = SpotSurfaceDark,
    onSurface = SpotOnSurfaceDark,
    surfaceVariant = SpotSurfaceVariantDark,
    onSurfaceVariant = SpotOnSurfaceVariantDark,
    outline = SpotOutlineDark
)

private val LightColorScheme = lightColorScheme(
    primary = SpotPrimaryLight,
    onPrimary = SpotOnPrimaryLight,
    primaryContainer = SpotPrimaryContainerLight,
    onPrimaryContainer = SpotOnPrimaryContainerLight,
    secondary = SpotSecondaryLight,
    onSecondary = SpotOnSecondaryLight,
    background = SpotBackgroundLight,
    onBackground = SpotOnBackgroundLight,
    surface = SpotSurfaceLight,
    onSurface = SpotOnSurfaceLight,
    surfaceVariant = SpotSurfaceVariantLight,
    onSurfaceVariant = SpotOnSurfaceVariantLight,
    outline = SpotOutlineLight
)

@Composable
fun SpotTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
