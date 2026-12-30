package com.prayertimes.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.prayertimes.app.data.local.ThemeMode

/**
 * Signature Emerald Jade & Champagne Gold palette tokens for the celestial dial
 * and prayer highlights (consistent across dark and light modes).
 */
@Immutable
data class PrayerAtmosphere(
    val emerald: Color,
    val emeraldDeep: Color,
    val gold: Color,
    val softGlow: Color,
    val borderGlow: Color,
    val dialTrack: Color,
    val dialTicks: Color,
)

object PrayerPalette {
    val Dark = PrayerAtmosphere(
        emerald = Color(0xFF34D399),
        emeraldDeep = Color(0xFF10B981),
        gold = Color(0xFFE5C17B),
        softGlow = Color(0xFF34D399).copy(alpha = 0.14f),
        borderGlow = Color(0xFF34D399).copy(alpha = 0.42f),
        // Clearly visible unfilled dial track against #0E1513 card surface
        dialTrack = Color(0xFF2E403A),
        dialTicks = Color(0xFF3E554D),
    )

    val Light = PrayerAtmosphere(
        emerald = Color(0xFF0F6E56),
        emeraldDeep = Color(0xFF0A5441),
        gold = Color(0xFF9A6B16),
        softGlow = Color(0xFF0F6E56).copy(alpha = 0.10f),
        borderGlow = Color(0xFF0F6E56).copy(alpha = 0.32f),
        // Clearly visible unfilled dial track against #FFFFFF card surface
        dialTrack = Color(0xFFCBD6D1),
        dialTicks = Color(0xFFB3C2BC),
    )

    fun forTheme(isDark: Boolean): PrayerAtmosphere = if (isDark) Dark else Light
}

// Obsidian Emerald Night (Dark Theme)
private val EmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF032219),
    primaryContainer = Color(0xFF0E3B2D),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFE5C17B),
    onSecondary = Color(0xFF2A1F06),
    secondaryContainer = Color(0xFF33270E),
    onSecondaryContainer = Color(0xFFF8E2B2),
    tertiary = Color(0xFF6EE7B7),
    onTertiary = Color(0xFF052B1E),
    background = Color(0xFF060908),
    onBackground = Color(0xFFF2F6F4),
    surface = Color(0xFF060908),
    onSurface = Color(0xFFF2F6F4),
    surfaceVariant = Color(0xFF141E1B),
    onSurfaceVariant = Color(0xFF93A69F),
    surfaceContainerLowest = Color(0xFF040605),
    surfaceContainerLow = Color(0xFF0E1513),
    surfaceContainer = Color(0xFF141E1B),
    surfaceContainerHigh = Color(0xFF1A2623),
    surfaceContainerHighest = Color(0xFF22312D),
    outline = Color(0xFF2C3D38),
    outlineVariant = Color(0xFF1D2B27),
)

// Warm Alabaster & Emerald (Light Theme)
private val EmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF0F6E56),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6F1E6),
    onPrimaryContainer = Color(0xFF063529),
    secondary = Color(0xFF9A6B16),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6E8CA),
    onSecondaryContainer = Color(0xFF3B2804),
    tertiary = Color(0xFF158066),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF5F3EE),
    onBackground = Color(0xFF101A17),
    surface = Color(0xFFF5F3EE),
    onSurface = Color(0xFF101A17),
    surfaceVariant = Color(0xFFEAE6DD),
    onSurfaceVariant = Color(0xFF556660),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEFECE5),
    surfaceContainerHigh = Color(0xFFE6E2D9),
    surfaceContainerHighest = Color(0xFFDDD8CD),
    outline = Color(0xFFC8D1CD),
    outlineVariant = Color(0xFFE1DDD3),
)

@Composable
fun PrayerTimesTheme(
    themeMode: ThemeMode,
    content: @Composable () -> Unit,
) {
    val isDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val scheme = if (isDark) EmeraldDarkScheme else EmeraldLightScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        content = content,
    )
}

@Composable
fun prayerSwitchColors(): SwitchColors {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    return if (isDark) {
        SwitchDefaults.colors(
            checkedThumbColor = Color(0xFF041F17),
            checkedTrackColor = Color(0xFF34D399),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color(0xFFD1DDD8),
            uncheckedTrackColor = Color(0xFF1E2A26),
            uncheckedBorderColor = Color(0xFF31443E),
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = Color(0xFF0F6E56),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFD8D5CC),
            uncheckedBorderColor = Color.Transparent,
        )
    }
}
