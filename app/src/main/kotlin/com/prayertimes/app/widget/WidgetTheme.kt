package com.prayertimes.app.widget

import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.graphics.Color
import androidx.glance.unit.ColorProvider
import com.prayertimes.app.data.local.ThemeMode

data class WidgetPalette(
    val background: ColorProvider,
    val surface: ColorProvider,
    val activeSurface: ColorProvider,
    val onSurface: ColorProvider,
    val muted: ColorProvider,
    val emerald: ColorProvider,
    val gold: ColorProvider,
    val track: ColorProvider,
    val emeraldColor: Color,
)

object WidgetTheme {

    fun isDark(context: Context, mode: ThemeMode): Boolean = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> {
            val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            mask == Configuration.UI_MODE_NIGHT_YES
        }
    }

    fun palette(context: Context, mode: ThemeMode): WidgetPalette {
        val dark = isDark(context, mode)
        return if (dark) {
            val emerald = Color(0xFF34D399)
            WidgetPalette(
                background = ColorProvider(Color(0xFF000000)),
                surface = ColorProvider(Color(0xFF0D1211)),
                activeSurface = ColorProvider(emerald.copy(alpha = 0.18f)),
                onSurface = ColorProvider(Color(0xFFF5F7F6)),
                muted = ColorProvider(Color(0xFF91A09A)),
                emerald = ColorProvider(emerald),
                gold = ColorProvider(Color(0xFFE6C280)),
                track = ColorProvider(Color(0xFF232F2B)),
                emeraldColor = emerald,
            )
        } else {
            val emerald = Color(0xFF0E7C5B)
            WidgetPalette(
                background = ColorProvider(Color(0xFFF2F5F4)),
                surface = ColorProvider(Color(0xFFFFFFFF)),
                activeSurface = ColorProvider(emerald.copy(alpha = 0.13f)),
                onSurface = ColorProvider(Color(0xFF0D1412)),
                muted = ColorProvider(Color(0xFF52635D)),
                emerald = ColorProvider(emerald),
                gold = ColorProvider(Color(0xFFB07D2B)),
                track = ColorProvider(Color(0xFFD5DFDC)),
                emeraldColor = emerald,
            )
        }
    }
}
