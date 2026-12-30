package com.prayertimes.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.prayertimes.app.MainActivity
import com.prayertimes.core.engine.PrayerTimeCalculator

/**
 * Compact 2×1 Next Prayer Pill widget showing the next prayer name, time,
 * and native live countdown timer with zero background battery drain.
 */
class NextPrayerPillWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = WidgetDataProvider.load(context)
        provideContent {
            val livePrefs by WidgetDataProvider.preferencesFlow(context).collectAsState(initial = null)
            val snapshot = if (initial != null && livePrefs != null) {
                initial.copy(
                    themeMode = livePrefs!!.themeMode,
                    use24Hour = livePrefs!!.use24Hour,
                )
            } else {
                initial
            }
            if (snapshot == null) {
                EmptyWidgetCard("Open Prayer Times")
            } else {
                androidx.compose.runtime.key(snapshot.themeMode, snapshot.use24Hour, snapshot.window.city.id) {
                    PillContent(context, snapshot)
                }
            }
        }
    }

    @Composable
    private fun PillContent(context: Context, snapshot: WidgetSnapshot) {
        val window = snapshot.window
        val palette = WidgetTheme.palette(context, snapshot.themeMode)
        val nextTimeStr = PrayerTimeCalculator.formatInstant(
            window.nextPrayerTime,
            window.city.zoneId,
            snapshot.use24Hour,
        )

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.background)
                .cornerRadius(24.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    text = window.nextPrayer.displayName,
                    style = TextStyle(
                        color = palette.emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = nextTimeStr,
                    style = TextStyle(
                        color = palette.onSurface,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
            }
            Spacer(modifier = GlanceModifier.width(8.dp))
            Box(
                modifier = GlanceModifier
                    .background(palette.activeSurface)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 9.dp, vertical = 5.dp),
                contentAlignment = Alignment.Center,
            ) {
                AndroidRemoteViews(
                    remoteViews = ChronometerCountdown.build(
                        context = context,
                        targetInstant = window.nextPrayerTime,
                        textColor = palette.emeraldColor.toArgb(),
                        textSizeSp = 13.5f,
                    ),
                )
            }
        }
    }
}

class NextPrayerPillWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = NextPrayerPillWidget()
}
