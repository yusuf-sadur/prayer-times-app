package com.prayertimes.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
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
import com.prayertimes.core.model.PrayerType

/**
 * Sleek 4×1 horizontal strip showing all 6 prayer times side-by-side
 * with the current active prayer highlighted in Emerald Jade.
 */
class AllInOneStripWidget : GlanceAppWidget() {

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
                    StripContent(context, snapshot)
                }
            }
        }
    }

    @Composable
    private fun StripContent(context: Context, snapshot: WidgetSnapshot) {
        val window = snapshot.window
        val palette = WidgetTheme.palette(context, snapshot.themeMode)

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(palette.background)
                .cornerRadius(22.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(horizontal = 8.dp, vertical = 8.dp),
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
                        .background(if (isActive) palette.activeSurface else palette.background)
                        .cornerRadius(12.dp)
                        .padding(horizontal = 2.dp, vertical = 6.dp),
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
                            fontSize = 9.sp,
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
                            fontSize = 12.sp,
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

class AllInOneStripWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = AllInOneStripWidget()
}
