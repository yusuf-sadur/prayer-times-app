package com.prayertimes.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.prayertimes.app.data.local.ThemeMode

/**
 * OLED Black, Subtle Emerald & Warm Sand Liquid Glass palette.
 */
@Immutable
data class PrayerAtmosphere(
    val emerald: Color,       // primary serene emerald green
    val emeraldDeep: Color,   // deeper forest-emerald gradient anchor
    val gold: Color,          // warm champagne-sand highlight
    val softGlow: Color,
    val borderGlow: Color,
    val dialTrack: Color,
    val dialTicks: Color,
)

object PrayerPalette {
    val Dark = PrayerAtmosphere(
        emerald = Color(0xFF34D399),
        emeraldDeep = Color(0xFF0F7659),
        gold = Color(0xFFE6C280),
        softGlow = Color(0xFF34D399).copy(alpha = 0.14f),
        borderGlow = Color(0xFF34D399).copy(alpha = 0.38f),
        dialTrack = Color.White.copy(alpha = 0.12f),
        dialTicks = Color.White.copy(alpha = 0.22f),
    )

    val Light = PrayerAtmosphere(
        emerald = Color(0xFF0E7C5B),
        emeraldDeep = Color(0xFF095840),
        gold = Color(0xFFB07D2B),
        softGlow = Color(0xFF0E7C5B).copy(alpha = 0.10f),
        borderGlow = Color(0xFF0E7C5B).copy(alpha = 0.30f),
        dialTrack = Color(0xFF0F172A).copy(alpha = 0.10f),
        dialTicks = Color(0xFF0F172A).copy(alpha = 0.20f),
    )

    fun forTheme(isDark: Boolean): PrayerAtmosphere = if (isDark) Dark else Light
}

// Authentic Android frosted glass card modifier (translucent frost + specular rim border)
@Composable
fun Modifier.liquidGlass(
    cornerRadius: Dp = 26.dp,
    isDark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.25f,
): Modifier {
    val shape = RoundedCornerShape(cornerRadius)
    val fillBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1A2220).copy(alpha = 0.62f),
                Color(0xFF0B0F0E).copy(alpha = 0.50f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.78f),
                Color(0xFFF3F7F5).copy(alpha = 0.58f),
            ),
        )
    }
    val rimBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.26f),
                Color.White.copy(alpha = 0.08f),
                Color(0xFF34D399).copy(alpha = 0.14f),
            ),
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                Color(0xFF0E7C5B).copy(alpha = 0.14f),
            ),
        )
    }
    return this
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.dp, brush = rimBrush, shape = shape)
}

// True OLED Black + Subtle Emerald & Warm Sand (Dark Theme)
private val OledEmeraldDarkScheme = darkColorScheme(
    primary = Color(0xFF34D399),
    onPrimary = Color(0xFF021C14),
    primaryContainer = Color(0xFF0D2B22),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFE6C280),
    onSecondary = Color(0xFF1E1608),
    secondaryContainer = Color(0xFF282012),
    onSecondaryContainer = Color(0xFFF6E0B4),
    tertiary = Color(0xFF5EEAD4),
    onTertiary = Color(0xFF04221E),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F7F6),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFF5F7F6),
    surfaceVariant = Color(0xFF121615),
    onSurfaceVariant = Color(0xFF91A09A),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF0C100F),
    surfaceContainer = Color(0xFF141A18),
    surfaceContainerHigh = Color(0xFF1B2320),
    surfaceContainerHighest = Color(0xFF232D29),
    outline = Color(0xFF2A3631),
    outlineVariant = Color(0xFF1B2420),
)

// Crisp Alabaster Glass + Subtle Emerald & Sand (Light Theme)
private val AlabasterEmeraldLightScheme = lightColorScheme(
    primary = Color(0xFF0E7C5B),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD8F0E7),
    onPrimaryContainer = Color(0xFF053325),
    secondary = Color(0xFFB07D2B),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFF6EAD3),
    onSecondaryContainer = Color(0xFF3A2706),
    tertiary = Color(0xFF148A69),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFF2F5F4),
    onBackground = Color(0xFF0D1412),
    surface = Color(0xFFF2F5F4),
    onSurface = Color(0xFF0D1412),
    surfaceVariant = Color(0xFFE5EBE9),
    onSurfaceVariant = Color(0xFF52635D),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFEAEFEE),
    surfaceContainerHigh = Color(0xFFE1E8E6),
    surfaceContainerHighest = Color(0xFFD7E0DD),
    outline = Color(0xFFC1CCC8),
    outlineVariant = Color(0xFFDAE2DF),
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
    val scheme = if (isDark) OledEmeraldDarkScheme else AlabasterEmeraldLightScheme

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
            checkedThumbColor = Color(0xFF021C14),
            checkedTrackColor = Color(0xFF34D399),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color(0xFFD1DDD8),
            uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
            uncheckedBorderColor = Color.White.copy(alpha = 0.18f),
        )
    } else {
        SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = Color(0xFF0E7C5B),
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFD1D9D6),
            uncheckedBorderColor = Color.Transparent,
        )
    }
}
