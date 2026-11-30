package com.cohelper.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** One fixed high-contrast light scheme. No dynamic colour: the look must not change with the wallpaper. */
private val ElderColors = lightColorScheme(
    primary = Charcoal,
    onPrimary = Paper,
    primaryContainer = CharcoalTint,
    onPrimaryContainer = Ink,
    secondary = Butter,
    onSecondary = ButterInk,
    secondaryContainer = ButterTint,
    onSecondaryContainer = ButterInk,
    background = CanvasCream,
    onBackground = Ink,
    surface = Paper,
    onSurface = Ink,
    surfaceVariant = Mist,
    onSurfaceVariant = Slate,
    outline = Slate,
    outlineVariant = BrandLine,
    error = AlertRed,
    onError = Paper,
    errorContainer = AlertRedContainer,
    onErrorContainer = Ink,
)

private val BrandShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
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
    MaterialTheme(colorScheme = ElderColors, typography = ElderTypography, shapes = BrandShapes, content = content)
}
