package com.prayertimes.wear.ui

import android.Manifest
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.material3.Text
import com.prayertimes.core.engine.QiblahCalculator
import com.prayertimes.core.model.CityConfig
import com.prayertimes.wear.qiblah.WearCompassReading
import com.prayertimes.wear.qiblah.WearQiblahCompassController
import com.prayertimes.wear.qiblah.WearQiblahLocationHelper
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WearQiblahScreen(
    selectedCity: CityConfig,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var location by remember(selectedCity.id) {
        mutableStateOf(WearQiblahLocationHelper.initialOrCached(context, selectedCity))
    }
    var reading by remember { mutableStateOf(WearCompassReading()) }
    var wasAligned by remember { mutableStateOf(false) }
    var lastHapticMs by remember { mutableLongStateOf(0L) }

    val compassController = remember(context) {
        WearQiblahCompassController(context) { next ->
            reading = next
        }
    }

    val refreshLocation: () -> Unit = {
        scope.launch {
            val resolved = WearQiblahLocationHelper.fetchOneShotOrFallback(context, selectedCity)
            location = resolved
            compassController.updateLocation(
                resolved.latitude,
                resolved.longitude,
                resolved.altitudeMeters,
            )
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) refreshLocation()
    }

    LaunchedEffect(selectedCity.id) {
        compassController.updateLocation(
            location.latitude,
            location.longitude,
            location.altitudeMeters,
        )
        if (WearQiblahLocationHelper.hasLocationPermission(context)) {
            refreshLocation()
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ),
            )
        }
    }

    // Zero battery drain: register sensor strictly on ON_RESUME, unregister on ON_PAUSE
    DisposableEffect(lifecycleOwner, compassController) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> compassController.start()
                Lifecycle.Event.ON_PAUSE -> compassController.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            compassController.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            compassController.stop()
        }
    }

    val qiblah = remember(location.latitude, location.longitude) {
        QiblahCalculator.calculate(location.latitude, location.longitude)
    }
    val signedDiff = remember(reading.trueHeadingDeg, qiblah.bearingDeg) {
        QiblahCalculator.signedAngleDiff(reading.trueHeadingDeg.toDouble(), qiblah.bearingDeg)
    }
    val isAligned = !qiblah.isAtKaaba && reading.hasSensor && abs(signedDiff) <= 3.0

    LaunchedEffect(isAligned) {
        if (isAligned && !wasAligned) {
            val nowMs = SystemClock.elapsedRealtime()
            if (nowMs - lastHapticMs > 1_200L) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                lastHapticMs = nowMs
            }
        }
        wasAligned = isAligned
    }

    val emeraldArgb = WearEmerald.toArgb()
    val mutedArgb = Color(0xFF93A69F).toArgb()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center,
    ) {
        if (reading.hasSensor) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f - 10.dp.toPx()

                // Outer lock ring — glows Emerald when aligned within ±3°
                drawCircle(
                    color = if (isAligned) WearEmerald else WearDialTrack,
                    radius = radius,
                    center = center,
                    style = Stroke(width = if (isAligned) 4.dp.toPx() else 2.dp.toPx()),
                )
                if (isAligned) {
                    drawCircle(
                        color = WearEmerald.copy(alpha = 0.14f),
                        radius = radius,
                        center = center,
                    )
                }

                // Fixed top alignment pointer
                val notch = Path().apply {
                    moveTo(center.x, center.y - radius - 6.dp.toPx())
                    lineTo(center.x - 5.dp.toPx(), center.y - radius + 3.dp.toPx())
                    lineTo(center.x + 5.dp.toPx(), center.y - radius + 3.dp.toPx())
                    close()
                }
                drawPath(notch, color = if (isAligned) WearEmerald else WearGold)

                // Rotating dial
                rotate(degrees = -reading.trueHeadingDeg, pivot = center) {
                    for (deg in 0 until 360 step 10) {
                        val rad = Math.toRadians((deg - 90).toDouble())
                        val isCardinal = deg % 90 == 0
                        val outer = radius - 3.dp.toPx()
                        val inner = outer - if (isCardinal) 10.dp.toPx() else 5.dp.toPx()
                        drawLine(
                            color = when {
                                deg == 0 -> WearEmerald
                                isCardinal -> WearGold
                                else -> WearDialTicks
                            },
                            start = Offset(
                                center.x + (inner * cos(rad)).toFloat(),
                                center.y + (inner * sin(rad)).toFloat(),
                            ),
                            end = Offset(
                                center.x + (outer * cos(rad)).toFloat(),
                                center.y + (outer * sin(rad)).toFloat(),
                            ),
                            strokeWidth = if (isCardinal) 2.2.dp.toPx() else 1.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }

                    val labelR = radius - 22.dp.toPx()
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        textAlign = android.graphics.Paint.Align.CENTER
                        textSize = 10.sp.toPx()
                        typeface = android.graphics.Typeface.create(
                            android.graphics.Typeface.DEFAULT,
                            android.graphics.Typeface.BOLD,
                        )
                    }
                    listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (lbl, deg) ->
                        val rad = Math.toRadians((deg - 90).toDouble())
                        paint.color = if (deg == 0) emeraldArgb else mutedArgb
                        drawContext.canvas.nativeCanvas.drawText(
                            lbl,
                            center.x + (labelR * cos(rad)).toFloat(),
                            center.y + (labelR * sin(rad)).toFloat() + 3.5.dp.toPx(),
                            paint,
                        )
                    }

                    // Qiblah arrow + Kaaba marker
                    rotate(degrees = qiblah.bearingDeg.toFloat(), pivot = center) {
                        val color = if (isAligned) WearEmerald else WearGold
                        val tipY = center.y - radius + 24.dp.toPx()
                        drawLine(
                            color = color,
                            start = Offset(center.x, center.y + 18.dp.toPx()),
                            end = Offset(center.x, tipY + 10.dp.toPx()),
                            strokeWidth = 3.5.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                        val head = Path().apply {
                            moveTo(center.x, tipY)
                            lineTo(center.x - 7.dp.toPx(), tipY + 11.dp.toPx())
                            lineTo(center.x, tipY + 6.dp.toPx())
                            lineTo(center.x + 7.dp.toPx(), tipY + 11.dp.toPx())
                            close()
                        }
                        drawPath(head, color = color)

                        val my = center.y - radius + 11.dp.toPx()
                        val diamond = Path().apply {
                            moveTo(center.x, my - 5.dp.toPx())
                            lineTo(center.x + 5.dp.toPx(), my)
                            lineTo(center.x, my + 5.dp.toPx())
                            lineTo(center.x - 5.dp.toPx(), my)
                            close()
                        }
                        drawPath(diamond, color = color)
                    }
                }
            }
        }

        // Center info overlay
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 32.dp),
        ) {
            Text(
                text = if (isAligned) "ALIGNED" else "QIBLAH",
                color = if (isAligned) WearEmerald else WearGold,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
            )
            Text(
                text = "${qiblah.roundedBearingDeg}° ${qiblah.cardinal}",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "${location.sourceLabel} · ${qiblah.distanceKm.roundToInt()} km",
                color = Color(0xFF93A69F),
                fontSize = 9.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
            if (reading.hasSensor && (reading.magneticInterference || reading.needsCalibration || reading.isTilted)) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = when {
                        reading.magneticInterference -> "Magnet nearby"
                        reading.needsCalibration -> "Move in figure-8"
                        else -> "Hold watch flat"
                    },
                    color = WearGold,
                    fontSize = 8.5.sp,
                )
            }
            if (!reading.hasSensor) {
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "No compass sensor",
                    color = Color(0xFF93A69F),
                    fontSize = 9.sp,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(Color(0xFF13201C))
                    .border(1.dp, WearCardBorder, RoundedCornerShape(100.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Back",
                    color = Color(0xFFEAF2EF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
