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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.prayertimes.app.MainActivity
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerType

class FullDailyCardWidget : GlanceAppWidget() {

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
                EmptyWidgetCard("Open Prayer Times to initialize")
            } else {
                androidx.compose.runtime.key(snapshot.themeMode, snapshot.use24Hour, snapshot.window.city.id) {
                    CardContent(context, snapshot)
                }
            }
        }
    }

    @Composable
    private fun CardContent(context: Context, snapshot: WidgetSnapshot) {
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
                .cornerRadius(24.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 13.dp, vertical = 12.dp),
        ) {
            // Dual Date & City Header
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = "${window.city.displayName.uppercase()}  ·  ${snapshot.gregorianLabel}",
                        style = TextStyle(
                            color = palette.muted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(1.dp))
                    Text(
                        text = "${snapshot.hijri.formattedEn()}  ·  ${snapshot.hijri.formattedAr()}",
                        style = TextStyle(
                            color = palette.gold,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 1,
                    )
                }
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Next Prayer + Live Native Countdown Hero
            Column(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .cornerRadius(16.dp)
                    .padding(horizontal = 11.dp, vertical = 9.dp),
            ) {
                Row(
                    modifier = GlanceModifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = GlanceModifier.defaultWeight()) {
                        Text(
                            text = "NEXT · ${window.currentPrayer.displayName.uppercase()} NOW",
                            style = TextStyle(
                                color = palette.muted,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        Text(
                            text = "${window.nextPrayer.displayName}  $nextTimeStr",
                            style = TextStyle(
                                color = palette.onSurface,
                                fontSize = 16.sp,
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
                            .padding(horizontal = 10.dp, vertical = 5.dp),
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
                }
                Spacer(modifier = GlanceModifier.height(7.dp))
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
            }

            Spacer(modifier = GlanceModifier.height(8.dp))

            // Single horizontal row showing ALL 6 prayer times (including full "Sunrise")
            Row(
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .background(palette.surface)
                    .cornerRadius(14.dp)
                    .padding(horizontal = 4.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PrayerType.entries.forEach { prayer ->
                    val isActive = prayer == window.currentPrayer
                    val isNext = prayer == window.nextPrayer
                    val compactTime = PrayerTimeCalculator.formatTime(
                        window.todaySchedule.timeStringFor(prayer),
                        snapshot.use24Hour,
                    ).replace(" AM", "").replace(" PM", "")

                    Column(
                        modifier = GlanceModifier
                            .defaultWeight()
                            .background(if (isActive) palette.activeSurface else palette.surface)
                            .cornerRadius(10.dp)
                            .padding(horizontal = 1.dp, vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = prayer.displayName,
                            style = TextStyle(
                                color = when {
                                    isActive -> palette.emerald
                                    isNext -> palette.gold
                                    else -> palette.muted
                                },
                                fontSize = 8.5.sp,
                                fontWeight = if (isActive || isNext) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                        )
                        Spacer(modifier = GlanceModifier.height(2.dp))
                        Text(
                            text = compactTime,
                            style = TextStyle(
                                color = palette.onSurface,
                                fontSize = 11.5.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                textAlign = TextAlign.Center,
                            ),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

class FullDailyCardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FullDailyCardWidget()
}

@Composable
internal fun EmptyWidgetCard(message: String) {
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity<MainActivity>())
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = message, style = TextStyle(fontSize = 13.sp))
    }
}
