package com.prayertimes.app.ui.screens

import android.Manifest
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.luminance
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
import com.prayertimes.app.qiblah.CompassReading
import com.prayertimes.app.qiblah.QiblahCompassController
import com.prayertimes.app.qiblah.QiblahLocationHelper
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.core.engine.QiblahCalculator
import com.prayertimes.core.model.CityConfig
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QiblahScreen(
    selectedCity: CityConfig,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val palette = PrayerPalette.forTheme(isDark)

    var location by remember(selectedCity.id) {
        mutableStateOf(QiblahLocationHelper.initialFallback(context, selectedCity))
    }
    var hasPermission by remember {
        mutableStateOf(QiblahLocationHelper.hasLocationPermission(context))
    }
    var isRefreshing by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(CompassReading()) }
    var wasAligned by remember { mutableStateOf(false) }
    var lastHapticMs by remember { mutableLongStateOf(0L) }

    val compassController = remember(context) {
        QiblahCompassController(context) { nextReading ->
            reading = nextReading
        }
    }

    val refreshLocation: () -> Unit = {
        if (!isRefreshing) {
            scope.launch {
                isRefreshing = true
                val resolved = QiblahLocationHelper.fetchOneShotOrFallback(context, selectedCity)
                location = resolved
                compassController.updateLocation(
                    resolved.latitude,
                    resolved.longitude,
                    resolved.altitudeMeters,
                )
                isRefreshing = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        val granted = grants.values.any { it }
        hasPermission = granted
        if (granted) refreshLocation()
    }

    // Request permission gracefully only when entering Qiblah; perform one-shot lookup if allowed
    LaunchedEffect(selectedCity.id) {
        compassController.updateLocation(
            location.latitude,
            location.longitude,
            location.altitudeMeters,
        )
        if (QiblahLocationHelper.hasLocationPermission(context)) {
            hasPermission = true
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

    // Zero battery drain: register sensor strictly on ON_RESUME, unregister immediately on ON_PAUSE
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

    // Crisp one-shot haptic tick upon entering ±3° alignment with 1.2s cooldown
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Qiblah") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (QiblahLocationHelper.hasLocationPermission(context)) {
                                refreshLocation()
                            } else {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_COARSE_LOCATION,
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                    ),
                                )
                            }
                        },
                        enabled = !isRefreshing,
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(Icons.Outlined.MyLocation, contentDescription = "Refresh GPS")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(6.dp))

            // Active location source chip
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(100.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Icon(
                    imageVector = if (location.isLiveGps) Icons.Outlined.MyLocation else Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = if (location.isLiveGps) palette.emerald else palette.gold,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = location.sourceLabel,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "· ${qiblah.distanceKm.roundToInt()} km",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (!hasPermission) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Using ${selectedCity.displayName}. Allow location for exact Qiblah anywhere you travel.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = {
                            permissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_COARSE_LOCATION,
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                ),
                            )
                        }) {
                            Text("Allow")
                        }
                    }
                }
            }

            if (reading.hasSensor && (reading.needsCalibration || reading.magneticInterference || reading.isTilted)) {
                Spacer(modifier = Modifier.height(10.dp))
                val warningText = when {
                    reading.magneticInterference ->
                        "Magnetic interference (${reading.magneticStrengthUt.roundToInt()} μT). Move away from magnets, laptops, or metal."
                    reading.needsCalibration ->
                        "Move your phone in a figure-8 to calibrate the compass."
                    else ->
                        "Hold your phone flat for the most accurate heading."
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.gold.copy(alpha = 0.14f))
                        .border(1.dp, palette.gold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = palette.gold,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = warningText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            if (!reading.hasSensor) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(Icons.Outlined.Explore, contentDescription = null, tint = palette.gold, modifier = Modifier.size(40.dp))
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "No rotation sensor available on this device. Face ${qiblah.roundedBearingDeg}° ${qiblah.cardinal} from true north.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                // Full-screen Qiblah Compass Dial
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(300.dp),
                ) {
                    val onSurfaceArgb = MaterialTheme.colorScheme.onSurface.toArgb()
                    val mutedArgb = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
                    val emeraldArgb = palette.emerald.toArgb()
                    val goldArgb = palette.gold.toArgb()

                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension / 2f - 14.dp.toPx()

                        // Fixed outer ring (glows Emerald when aligned!)
                        drawCircle(
                            color = if (isAligned) palette.emerald else palette.dialTrack,
                            radius = radius,
                            center = center,
                            style = Stroke(width = if (isAligned) 4.dp.toPx() else 2.5.dp.toPx()),
                        )
                        if (isAligned) {
                            drawCircle(
                                color = palette.emerald.copy(alpha = 0.14f),
                                radius = radius,
                                center = center,
                            )
                        }

                        // Fixed top alignment notch (where the top of the phone points)
                        val notchPath = Path().apply {
                            moveTo(center.x, center.y - radius - 10.dp.toPx())
                            lineTo(center.x - 7.dp.toPx(), center.y - radius + 2.dp.toPx())
                            lineTo(center.x + 7.dp.toPx(), center.y - radius + 2.dp.toPx())
                            close()
                        }
                        drawPath(
                            path = notchPath,
                            color = if (isAligned) palette.emerald else palette.gold,
                        )

                        // Rotating compass rose (rotates by -trueHeadingDeg so North tracks real North)
                        rotate(degrees = -reading.trueHeadingDeg, pivot = center) {
                            for (deg in 0 until 360 step 5) {
                                val rad = Math.toRadians((deg - 90).toDouble())
                                val isMajor = deg % 30 == 0
                                val isCardinal = deg % 90 == 0
                                val outer = radius - 4.dp.toPx()
                                val inner = outer - when {
                                    isCardinal -> 14.dp.toPx()
                                    isMajor -> 10.dp.toPx()
                                    else -> 5.dp.toPx()
                                }
                                drawLine(
                                    color = when {
                                        deg == 0 -> palette.emerald
                                        isCardinal -> palette.gold
                                        isMajor -> palette.dialTicks
                                        else -> palette.dialTrack
                                    },
                                    start = Offset(
                                        center.x + (inner * cos(rad)).toFloat(),
                                        center.y + (inner * sin(rad)).toFloat(),
                                    ),
                                    end = Offset(
                                        center.x + (outer * cos(rad)).toFloat(),
                                        center.y + (outer * sin(rad)).toFloat(),
                                    ),
                                    strokeWidth = if (isCardinal) 2.5.dp.toPx() else if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                            }

                            // N / E / S / W labels
                            val labelRadius = radius - 30.dp.toPx()
                            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                textAlign = android.graphics.Paint.Align.CENTER
                                textSize = 14.sp.toPx()
                                typeface = android.graphics.Typeface.create(
                                    android.graphics.Typeface.DEFAULT,
                                    android.graphics.Typeface.BOLD,
                                )
                            }
                            listOf("N" to 0, "E" to 90, "S" to 180, "W" to 270).forEach { (label, deg) ->
                                val rad = Math.toRadians((deg - 90).toDouble())
                                paint.color = if (deg == 0) emeraldArgb else mutedArgb
                                val lx = center.x + (labelRadius * cos(rad)).toFloat()
                                val ly = center.y + (labelRadius * sin(rad)).toFloat() + 5.dp.toPx()
                                drawContext.canvas.nativeCanvas.drawText(label, lx, ly, paint)
                            }

                            // Prominent Qiblah Arrow & Kaaba Diamond Marker at qiblah.bearingDeg
                            rotate(degrees = qiblah.bearingDeg.toFloat(), pivot = center) {
                                val arrowColor = if (isAligned) palette.emerald else palette.gold
                                val shaftTop = center.y - radius + 44.dp.toPx()
                                val shaftBottom = center.y + 34.dp.toPx()
                                drawLine(
                                    color = arrowColor,
                                    start = Offset(center.x, shaftBottom),
                                    end = Offset(center.x, shaftTop),
                                    strokeWidth = 4.dp.toPx(),
                                    cap = StrokeCap.Round,
                                )
                                val arrowHead = Path().apply {
                                    moveTo(center.x, center.y - radius + 28.dp.toPx())
                                    lineTo(center.x - 10.dp.toPx(), shaftTop + 12.dp.toPx())
                                    lineTo(center.x, shaftTop + 4.dp.toPx())
                                    lineTo(center.x + 10.dp.toPx(), shaftTop + 12.dp.toPx())
                                    close()
                                }
                                drawPath(arrowHead, color = arrowColor)

                                // Kaaba marker badge near the rim
                                val markerY = center.y - radius + 12.dp.toPx()
                                val kaabaPath = Path().apply {
                                    moveTo(center.x, markerY - 8.dp.toPx())
                                    lineTo(center.x + 8.dp.toPx(), markerY)
                                    lineTo(center.x, markerY + 8.dp.toPx())
                                    lineTo(center.x - 8.dp.toPx(), markerY)
                                    close()
                                }
                                drawPath(kaabaPath, color = if (isAligned) Color(emeraldArgb) else Color(goldArgb))
                            }
                        }

                        // Center hub
                        drawCircle(
                            color = Color(onSurfaceArgb).copy(alpha = 0.14f),
                            radius = 12.dp.toPx(),
                            center = center,
                        )
                        drawCircle(
                            color = if (isAligned) palette.emerald else palette.gold,
                            radius = 5.dp.toPx(),
                            center = center,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Alignment status pill
                val guidanceText = when {
                    qiblah.isAtKaaba -> "You are at the Holy Kaaba"
                    isAligned -> "Aligned with Qiblah!"
                    signedDiff > 0 -> "Turn right ${signedDiff.roundToInt()}°"
                    else -> "Turn left ${abs(signedDiff).roundToInt()}°"
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .background(
                            if (isAligned) palette.emerald.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                        .border(
                            1.dp,
                            if (isAligned) palette.emerald else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(100.dp),
                        )
                        .padding(horizontal = 18.dp, vertical = 9.dp),
                ) {
                    Text(
                        text = guidanceText,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = if (isAligned) palette.emerald else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Readouts footer card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                    .padding(vertical = 14.dp, horizontal = 18.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricColumn(
                    label = "QIBLAH",
                    value = "${qiblah.roundedBearingDeg}° ${qiblah.cardinal}",
                    valueColor = palette.gold,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                MetricColumn(
                    label = "HEADING",
                    value = "${reading.trueHeadingDeg.roundToInt() % 360}°",
                    valueColor = if (isAligned) palette.emerald else MaterialTheme.colorScheme.onSurface,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(30.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                MetricColumn(
                    label = "DISTANCE",
                    value = "${qiblah.distanceKm.roundToInt()} km",
                    valueColor = MaterialTheme.colorScheme.onSurface,
                )
            }

            Spacer(modifier = Modifier.height(94.dp))
        }
    }
}

@Composable
private fun MetricColumn(
    label: String,
    value: String,
    valueColor: Color,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                letterSpacing = 1.sp,
                fontWeight = FontWeight.SemiBold,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum",
            ),
            color = valueColor,
        )
    }
}
