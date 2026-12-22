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
import com.example.data.prefs.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = BaselinePrimaryDark,
    onPrimary = OnBaselinePrimaryDark,
    primaryContainer = BaselinePrimaryContainerDark,
    onPrimaryContainer = OnBaselinePrimaryContainerDark,
    secondary = BaselineSecondaryDark,
    onSecondary = OnBaselineSecondaryDark,
    secondaryContainer = BaselineSecondaryContainerDark,
    onSecondaryContainer = OnBaselineSecondaryContainerDark,
    tertiary = BaselineTertiaryDark,
    onTertiary = OnBaselineTertiaryDark,
    tertiaryContainer = BaselineTertiaryContainerDark,
    onTertiaryContainer = OnBaselineTertiaryContainerDark,
    background = SlateBgDark,
    onBackground = SlateTextDark,
    surface = SlateSurfaceDark,
    onSurface = SlateTextDark,
    surfaceVariant = SlateSurfaceCardDark,
    onSurfaceVariant = SlateTextMutedDark,
    surfaceContainerLowest = SlateBgDark,
    surfaceContainerLow = SlateSurfaceLowDark,
    surfaceContainer = SlateSurfaceCardDark,
    surfaceContainerHigh = SlateSurfaceHighDark,
    outline = SlateOutlineDark,
    outlineVariant = SlateOutlineDark.copy(alpha = 0.55f),
)

private val LightColorScheme = lightColorScheme(
    primary = BaselinePrimaryLight,
    onPrimary = OnBaselinePrimaryLight,
    primaryContainer = BaselinePrimaryContainerLight,
    onPrimaryContainer = OnBaselinePrimaryContainerLight,
    secondary = BaselineSecondaryLight,
    onSecondary = OnBaselineSecondaryLight,
    secondaryContainer = BaselineSecondaryContainerLight,
    onSecondaryContainer = OnBaselineSecondaryContainerLight,
    tertiary = BaselineTertiaryLight,
    onTertiary = OnBaselineTertiaryLight,
    tertiaryContainer = BaselineTertiaryContainerLight,
    onTertiaryContainer = OnBaselineTertiaryContainerLight,
    background = AlabasterBg,
    onBackground = AlabasterText,
    surface = AlabasterSurface,
    onSurface = AlabasterText,
    surfaceVariant = AlabasterSurfaceLow,
    onSurfaceVariant = AlabasterTextMuted,
    surfaceContainerLowest = AlabasterSurface,
    surfaceContainerLow = AlabasterSurfaceLow,
    surfaceContainer = AlabasterSurfaceCard,
    surfaceContainerHigh = AlabasterSurfaceHigh,
    outline = AlabasterOutline,
    outlineVariant = AlabasterOutline.copy(alpha = 0.45f),
)

val SweepMaidShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun SweepMaidTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }

    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = SweepMaidShapes,
        content = content,
    )
}
