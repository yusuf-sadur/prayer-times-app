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
import androidx.glance.Image
import androidx.glance.ImageProvider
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
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.prayertimes.app.MainActivity
import com.prayertimes.core.engine.PrayerTimeCalculator

/**
 * Minimal 2×2 square Countdown Focus widget highlighting the next prayer time,
 * native countdown, progress bar, and Hijri date.
 */
class MinimalCountdownWidget : GlanceAppWidget() {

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
                    FocusContent(context, snapshot)
                }
            }
        }
    }

    @Composable
    private fun FocusContent(context: Context, snapshot: WidgetSnapshot) {
        val window = snapshot.window
        val palette = WidgetTheme.palette(context, snapshot.themeMode)
        val nextTimeStr = PrayerTimeCalculator.formatInstant(
            window.nextPrayerTime,
            window.city.zoneId,
            snapshot.use24Hour,
        )

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.background)
                .cornerRadius(26.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = window.city.displayName.uppercase(),
                style = TextStyle(
                    color = palette.muted,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = window.nextPrayer.displayName,
                style = TextStyle(
                    color = palette.emerald,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Text(
                text = nextTimeStr,
                style = TextStyle(
                    color = palette.onSurface,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Box(
                modifier = GlanceModifier
                    .background(palette.activeSurface)
                    .cornerRadius(12.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                AndroidRemoteViews(
                    remoteViews = ChronometerCountdown.build(
                        context = context,
                        targetInstant = window.nextPrayerTime,
                        textColor = palette.emeraldColor.toArgb(),
                        textSizeSp = 15f,
                    ),
                )
            }
            Spacer(modifier = GlanceModifier.height(10.dp))
            val barBitmap = GradientProgressBar.render(
                progress = window.progressFraction,
                trackColor = palette.track.getColor(context).toArgb(),
            )
            Image(
                provider = ImageProvider(barBitmap),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = GlanceModifier.fillMaxWidth().height(5.dp).cornerRadius(3.dp),
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "${snapshot.hijri.day} ${snapshot.hijri.monthNameEn}",
                style = TextStyle(
                    color = palette.gold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                ),
                maxLines = 1,
            )
        }
    }
}

class MinimalCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MinimalCountdownWidget()
}
