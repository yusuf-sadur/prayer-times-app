package com.prayertimes.wear.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.ProgressIndicatorColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.protolayout.material.layouts.EdgeContentLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.prayertimes.core.engine.HijriCalendarConverter
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.PrayerWindowState
import com.prayertimes.wear.data.WearCachedState
import com.prayertimes.wear.data.WearLocalStore
import com.prayertimes.wear.ui.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import java.time.Instant

class PrayerTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> = serviceScope.future {
        val store = WearLocalStore(applicationContext)
        val cached = store.current()
        val now = Instant.now()
        val entries = buildTimelineEntries(cached, now, requestParams.deviceConfiguration)

        val timeline = TimelineBuilders.Timeline.Builder().apply {
            entries.forEach { addTimelineEntry(it) }
        }.build()

        TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(60L * 60L * 1000L)
            .setTileTimeline(timeline)
            .build()
    }

    override fun onTileResourcesRequest(
        requestParams: RequestBuilders.ResourcesRequest,
    ): ListenableFuture<ResourceBuilders.Resources> = serviceScope.future {
        ResourceBuilders.Resources.Builder()
            .setVersion(RESOURCES_VERSION)
            .build()
    }

    private fun buildTimelineEntries(
        state: WearCachedState,
        now: Instant,
        deviceParams: DeviceParametersBuilders.DeviceParameters,
    ): List<TimelineBuilders.TimelineEntry> {
        val entries = mutableListOf<TimelineBuilders.TimelineEntry>()
        var cursor = now

        repeat(6) {
            val window = state.computeWindow(cursor) ?: return@repeat
            val end = window.nextPrayerTime
            val layout = buildTileLayout(state, window, deviceParams)
            val interval = TimelineBuilders.TimeInterval.Builder()
                .setStartMillis(cursor.toEpochMilli())
                .setEndMillis(end.toEpochMilli())
                .build()

            entries.add(
                TimelineBuilders.TimelineEntry.Builder()
                    .setValidity(interval)
                    .setLayout(layout)
                    .build(),
            )
            cursor = end.plusSeconds(1)
        }

        if (entries.isEmpty()) {
            entries.add(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(emptyLayout(deviceParams))
                    .build(),
            )
        }
        return entries
    }

    private fun buildTileLayout(
        state: WearCachedState,
        window: PrayerWindowState,
        deviceParams: DeviceParametersBuilders.DeviceParameters,
    ): LayoutElementBuilders.Layout {
        val emeraldHex = 0xFF34D399.toInt()
        val goldHex = 0xFFE6C280.toInt()
        val emeraldTintHex = 0x2234D399.toInt()
        val emeraldBorderHex = 0x5534D399.toInt()
        val trackHex = 0xFF1F2B27.toInt()

        val today = PrayerTimeCalculator.currentDateInZone(window.currentPrayerStart, state.city)
        val hijri = HijriCalendarConverter.fromGregorian(today)

        val nextTimeStr = PrayerTimeCalculator.formatInstant(
            window.nextPrayerTime,
            state.city.zoneId,
            state.use24Hour,
        )
        val compactRemaining = PrayerTimeCalculator.formatCompactCountdown(window.remaining)

        val allTypes = PrayerType.entries
        val nextIdx = allTypes.indexOf(window.nextPrayer)
        val upcomingPair = listOf(
            allTypes[(nextIdx + 1) % allTypes.size],
            allTypes[(nextIdx + 2) % allTypes.size],
        )

        val launchApp = ModifiersBuilders.Clickable.Builder()
            .setId("open_prayer_app")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(WearMainActivity::class.java.name)
                            .build(),
                    )
                    .build(),
            )
            .build()

        // Full-circumference edge progress pill with clearly visible unfilled #2E403A track
        val edgeProgressArc = CircularProgressIndicator.Builder()
            .setProgress(window.progressFraction)
            .setStartAngle(-170f)
            .setEndAngle(170f)
            .setStrokeWidth(dp(6f))
            .setCircularProgressIndicatorColors(
                ProgressIndicatorColors(argb(emeraldHex), argb(trackHex)),
            )
            .build()

        val countdownPill = LayoutElementBuilders.Box.Builder()
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(emeraldTintHex))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(100f)).build())
                            .build(),
                    )
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1f))
                            .setColor(argb(emeraldBorderHex))
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(12f))
                            .setEnd(dp(12f))
                            .setTop(dp(4f))
                            .setBottom(dp(4f))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("● ${window.nextPrayer.displayName.uppercase()} IN $compactRemaining")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(11.5f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(emeraldHex))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .build()

        val upcomingRow = LayoutElementBuilders.Row.Builder()
            .setWidth(dp(148f))
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .addContent(
                upcomingMiniCard(
                    label = upcomingPair[0].displayName,
                    time = PrayerTimeCalculator.formatTime(
                        window.todaySchedule.timeStringFor(upcomingPair[0]),
                        state.use24Hour,
                    ).replace(" AM", "").replace(" PM", ""),
                ),
            )
            .addContent(LayoutElementBuilders.Spacer.Builder().setWidth(dp(6f)).build())
            .addContent(
                upcomingMiniCard(
                    label = upcomingPair[1].displayName,
                    time = PrayerTimeCalculator.formatTime(
                        window.todaySchedule.timeStringFor(upcomingPair[1]),
                        state.use24Hour,
                    ).replace(" AM", "").replace(" PM", ""),
                ),
            )
            .build()

        val contentColumn = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(launchApp).build())
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("${state.city.displayName.uppercase()} · ${hijri.day} ${hijri.monthNameEn.uppercase()}")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(9.5f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(goldHex))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(5f)).build())
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(window.nextPrayer.displayName)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(16f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(emeraldHex))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(nextTimeStr)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(30f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(0xFFFFFFFF.toInt()))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(5f)).build())
            .addContent(countdownPill)
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(9f)).build())
            .addContent(upcomingRow)
            .build()

        val root = EdgeContentLayout.Builder(deviceParams)
            .setEdgeContent(edgeProgressArc)
            .setContent(contentColumn)
            .build()

        return LayoutElementBuilders.Layout.Builder()
            .setRoot(root)
            .build()
    }

    private fun upcomingMiniCard(label: String, time: String): LayoutElementBuilders.LayoutElement {
        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0xFF0E1513.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(12f)).build())
                            .build(),
                    )
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1f))
                            .setColor(argb(0xFF1F2F2A.toInt()))
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(6f))
                            .setEnd(dp(6f))
                            .setTop(dp(5f))
                            .setBottom(dp(5f))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Column.Builder()
                    .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(label)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(9.5f))
                                    .setColor(argb(0xFF93A69F.toInt()))
                                    .build(),
                            )
                            .setMaxLines(1)
                            .build(),
                    )
                    .addContent(
                        LayoutElementBuilders.Text.Builder()
                            .setText(time)
                            .setFontStyle(
                                LayoutElementBuilders.FontStyle.Builder()
                                    .setSize(sp(12f))
                                    .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                                    .setColor(argb(0xFFF2F6F4.toInt()))
                                    .build(),
                            )
                            .setMaxLines(1)
                            .build(),
                    )
                    .build(),
            )
            .build()
    }

    private fun emptyLayout(
        deviceParams: DeviceParametersBuilders.DeviceParameters,
    ): LayoutElementBuilders.Layout {
        val root = EdgeContentLayout.Builder(deviceParams)
            .setContent(
                Text.Builder(this, "Prayer Times")
                    .setTypography(Typography.TYPOGRAPHY_TITLE3)
                    .setColor(argb(0xFFFFFFFF.toInt()))
                    .build(),
            )
            .build()
        return LayoutElementBuilders.Layout.Builder().setRoot(root).build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESOURCES_VERSION = "4"
    }
}
