package com.cohelper.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One fixed high-contrast light scheme. No dynamic colour: the look must not change with the wallpaper. */
private val ElderColors = lightColorScheme(
    primary = Navy,
    onPrimary = Paper,
    primaryContainer = NavyContainer,
    onPrimaryContainer = Ink,
    secondary = Slate,
    onSecondary = Paper,
    secondaryContainer = Mist,
    onSecondaryContainer = Ink,
    background = Paper,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Slate,
    outline = Slate,
    error = AlertRed,
    onError = Paper,
    errorContainer = AlertRedContainer,
    onErrorContainer = Ink,
)

/** Sizes from plan > Global Constraints > Elder UI. */
object ElderDimens {
    val MinButtonHeight = 64.dp
    val MinPrimaryText = 24.sp
    val ScreenPadding = 20.dp
    val Gap = 16.dp
}

@Composable
fun CoHelperTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = ElderColors, typography = ElderTypography, content = content)
}
