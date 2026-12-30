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
                background = ColorProvider(Color(0xFF060908)),
                surface = ColorProvider(Color(0xFF0E1513)),
                activeSurface = ColorProvider(emerald.copy(alpha = 0.20f)),
                onSurface = ColorProvider(Color(0xFFF2F6F4)),
                muted = ColorProvider(Color(0xFF93A69F)),
                emerald = ColorProvider(emerald),
                gold = ColorProvider(Color(0xFFE5C17B)),
                track = ColorProvider(Color(0xFF2E403A)),
                emeraldColor = emerald,
            )
        } else {
            val emerald = Color(0xFF0F6E56)
            WidgetPalette(
                background = ColorProvider(Color(0xFFF5F3EE)),
                surface = ColorProvider(Color(0xFFFFFFFF)),
                activeSurface = ColorProvider(emerald.copy(alpha = 0.14f)),
                onSurface = ColorProvider(Color(0xFF101A17)),
                muted = ColorProvider(Color(0xFF556660)),
                emerald = ColorProvider(emerald),
                gold = ColorProvider(Color(0xFF9A6B16)),
                track = ColorProvider(Color(0xFFCBD6D1)),
                emeraldColor = emerald,
            )
        }
    }
}
