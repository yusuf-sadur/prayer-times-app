package com.prayertimes.wear.tile

import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.ProgressIndicatorColors
import androidx.wear.protolayout.material.layouts.EdgeContentLayout
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import com.prayertimes.core.engine.QiblahCalculator
import com.prayertimes.wear.data.WearLocalStore
import com.prayertimes.wear.qiblah.WearQiblahLocationHelper
import com.prayertimes.wear.ui.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlin.math.roundToInt

/**
 * Lightweight, zero-battery-drain Qiblah Tile (widget).
 * Never streams compass sensors in the background — shows the static true-north
 * Qiblah bearing for the cached GPS / selected city location and opens the live
 * Qiblah compass screen on tap.
 */
class QiblahTileService : TileService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest,
    ): ListenableFuture<TileBuilders.Tile> = serviceScope.future {
        val state = WearLocalStore(applicationContext).current()
        val loc = WearQiblahLocationHelper.initialOrCached(applicationContext, state.city)
        val info = QiblahCalculator.calculate(loc.latitude, loc.longitude)

        val layout = buildLayout(
            locationLabel = loc.sourceLabel,
            bearingText = "${info.roundedBearingDeg}°",
            cardinal = info.cardinal,
            distanceKm = info.distanceKm.roundToInt(),
            deviceParams = requestParams.deviceConfiguration,
        )

        val timeline = TimelineBuilders.Timeline.Builder()
            .addTimelineEntry(
                TimelineBuilders.TimelineEntry.Builder()
                    .setLayout(layout)
                    .build(),
            )
            .build()

        TileBuilders.Tile.Builder()
            .setResourcesVersion(RESOURCES_VERSION)
            .setFreshnessIntervalMillis(6L * 60L * 60L * 1000L) // static; refreshes lazily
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

    private fun buildLayout(
        locationLabel: String,
        bearingText: String,
        cardinal: String,
        distanceKm: Int,
        deviceParams: DeviceParametersBuilders.DeviceParameters,
    ): LayoutElementBuilders.Layout {
        val emeraldHex = 0xFF34D399.toInt()
        val goldHex = 0xFFE5C17B.toInt()
        val trackHex = 0xFF2E403A.toInt()

        val launchCompass = ModifiersBuilders.Clickable.Builder()
            .setId("open_qiblah_compass")
            .setOnClick(
                ActionBuilders.LaunchAction.Builder()
                    .setAndroidActivity(
                        ActionBuilders.AndroidActivity.Builder()
                            .setPackageName(packageName)
                            .setClassName(WearMainActivity::class.java.name)
                            .addKeyToExtraMapping(
                                WearMainActivity.EXTRA_OPEN_QIBLAH,
                                ActionBuilders.booleanExtra(true),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()

        val bezelRing = CircularProgressIndicator.Builder()
            .setProgress(1f)
            .setStartAngle(-170f)
            .setEndAngle(170f)
            .setStrokeWidth(dp(4f))
            .setCircularProgressIndicatorColors(
                ProgressIndicatorColors(argb(trackHex), argb(trackHex)),
            )
            .build()

        val openPill = LayoutElementBuilders.Box.Builder()
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(argb(0x2634D399.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(100f)).build())
                            .build(),
                    )
                    .setBorder(
                        ModifiersBuilders.Border.Builder()
                            .setWidth(dp(1f))
                            .setColor(argb(0x6634D399.toInt()))
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(dp(14f))
                            .setEnd(dp(14f))
                            .setTop(dp(5f))
                            .setBottom(dp(5f))
                            .build(),
                    )
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("Open Compass")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(11f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(emeraldHex))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .build()

        val column = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(launchCompass).build())
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("QIBLAH · ${locationLabel.uppercase()}")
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
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(6f)).build())
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText(bearingText)
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(34f))
                            .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD)
                            .setColor(argb(0xFFFFFFFF.toInt()))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .addContent(
                LayoutElementBuilders.Text.Builder()
                    .setText("$cardinal  ·  $distanceKm km")
                    .setFontStyle(
                        LayoutElementBuilders.FontStyle.Builder()
                            .setSize(sp(11.5f))
                            .setColor(argb(0xFF93A69F.toInt()))
                            .build(),
                    )
                    .setMaxLines(1)
                    .build(),
            )
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(12f)).build())
            .addContent(openPill)
            .build()

        val root = EdgeContentLayout.Builder(deviceParams)
            .setEdgeContent(bezelRing)
            .setContent(column)
            .build()

        return LayoutElementBuilders.Layout.Builder().setRoot(root).build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val RESOURCES_VERSION = "1"
    }
}
