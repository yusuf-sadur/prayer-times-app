package com.prayertimes.wear.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.prayertimes.core.engine.HijriCalendarConverter
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerType
import com.prayertimes.wear.data.WearCachedState
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val gregorianShort = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

// Shared Emerald Jade & Champagne Gold palette
internal val WearEmerald = Color(0xFF34D399)
internal val WearEmeraldDeep = Color(0xFF10B981)
internal val WearGold = Color(0xFFE5C17B)
internal val WearDialTrack = Color(0xFF2E403A)
internal val WearDialTicks = Color(0xFF3E554D)
internal val WearCardBg = Color(0xFF0E1513)
internal val WearCardBorder = Color(0xFF1F2F2A)

@Composable
fun WearHomeScreen(
    state: WearCachedState?,
    onOpenQiblah: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // initialCenterItemIndex = 0 + autoCentering = null prevents TimeText overlapping the date header
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember { mutableStateOf(Instant.now()) }

    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = Instant.now()
                delay(1_000L)
            }
        }
    }

    val window = remember(state, now) { state?.computeWindow(now) }

    AppScaffold(
        timeText = { TimeText() },
        modifier = Modifier
            .background(Color.Black)
            .background(
                Brush.radialGradient(
                    colors = listOf(WearEmerald.copy(alpha = 0.13f), Color.Black),
                    radius = 360f,
                ),
            ),
    ) {
        ScreenScaffold(scrollState = listState) {
            if (state == null || window == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Loading…", color = Color(0xFF93A69F), fontSize = 13.sp)
                }
            } else {
                val today = PrayerTimeCalculator.currentDateInZone(now, state.city)
                val hijri = HijriCalendarConverter.fromGregorian(today)
                val countdown = PrayerTimeCalculator.formatCountdown(window.remaining)
                val nextTimeStr = PrayerTimeCalculator.formatInstant(
                    window.nextPrayerTime,
                    state.city.zoneId,
                    state.use24Hour,
                )

                ScalingLazyColumn(
                    state = listState,
                    autoCentering = null,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = 34.dp,
                        bottom = 38.dp,
                        start = 12.dp,
                        end = 12.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Display-only city & dual date header (sits cleanly below watch clock)
                    item(key = "header") {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${state.city.displayName.uppercase()}  ·  ${today.format(gregorianShort)}",
                                color = Color(0xFFEAF2EF),
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "${hijri.day} ${hijri.monthNameEn} ${hijri.year}  ·  ${hijri.formattedAr()}",
                                color = WearGold,
                                fontSize = 9.5.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }

                    // High-visibility celestial dial with visible unfilled track & tick marks
                    item(key = "hero") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(136.dp),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val stroke = 7.dp.toPx()
                                    val inset = stroke + 4.dp.toPx()
                                    val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                                    val topLeft = Offset(inset, inset)
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    val r = arcSize.width / 2f
                                    val startAngle = 140f
                                    val totalSweep = 260f
                                    val progress = window.progressFraction.coerceIn(0f, 1f)
                                    val activeSweep = totalSweep * progress

                                    // Subtle watchmaker bezel ticks
                                    val tickCount = 24
                                    for (i in 0..tickCount) {
                                        val frac = i.toFloat() / tickCount
                                        val rad = Math.toRadians((startAngle + totalSweep * frac).toDouble())
                                        drawLine(
                                            color = if (frac <= progress) WearEmerald.copy(alpha = 0.7f) else WearDialTicks,
                                            start = Offset(
                                                center.x + ((r + stroke * 0.65f) * cos(rad)).toFloat(),
                                                center.y + ((r + stroke * 0.65f) * sin(rad)).toFloat(),
                                            ),
                                            end = Offset(
                                                center.x + ((r + stroke * 0.95f) * cos(rad)).toFloat(),
                                                center.y + ((r + stroke * 0.95f) * sin(rad)).toFloat(),
                                            ),
                                            strokeWidth = if (i % 6 == 0) 1.6.dp.toPx() else 1.dp.toPx(),
                                            cap = StrokeCap.Round,
                                        )
                                    }

                                    // Clearly visible unfilled dial track
                                    drawArc(
                                        color = WearDialTrack,
                                        startAngle = startAngle,
                                        sweepAngle = totalSweep,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                                    )
                                    if (activeSweep > 0.5f) {
                                        drawArc(
                                            color = WearEmerald.copy(alpha = 0.22f),
                                            startAngle = startAngle,
                                            sweepAngle = activeSweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = stroke * 1.8f, cap = StrokeCap.Round),
                                        )
                                        drawArc(
                                            brush = Brush.sweepGradient(
                                                colors = listOf(WearEmeraldDeep, WearEmerald, WearGold, WearEmeraldDeep),
                                                center = center,
                                            ),
                                            startAngle = startAngle,
                                            sweepAngle = activeSweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                                        )
                                    }

                                    val tipRad = Math.toRadians((startAngle + activeSweep).toDouble())
                                    val cx = center.x + (r * cos(tipRad)).toFloat()
                                    val cy = center.y + (r * sin(tipRad)).toFloat()
                                    drawCircle(
                                        color = WearGold.copy(alpha = 0.35f),
                                        radius = 6.dp.toPx(),
                                        center = Offset(cx, cy),
                                    )
                                    drawCircle(
                                        color = WearGold,
                                        radius = 3.2.dp.toPx(),
                                        center = Offset(cx, cy),
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = 1.6.dp.toPx(),
                                        center = Offset(cx, cy),
                                    )
                                }

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = window.currentPrayer.displayName.uppercase(),
                                        color = WearEmerald,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.9.sp,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = countdown,
                                        color = Color.White,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "${window.nextPrayer.displayName} · $nextTimeStr",
                                        color = WearGold,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    // All 6 prayer times (full names including "Sunrise")
                    items(
                        items = PrayerType.entries,
                        key = { it.name },
                    ) { prayer ->
                        val isActive = prayer == window.currentPrayer
                        val isNext = prayer == window.nextPrayer
                        val timeText = PrayerTimeCalculator.formatTime(
                            window.todaySchedule.timeStringFor(prayer),
                            state.use24Hour,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isActive) {
                                        Brush.horizontalGradient(
                                            colors = listOf(WearEmerald.copy(alpha = 0.22f), WearCardBg),
                                        )
                                    } else {
                                        Brush.horizontalGradient(
                                            colors = listOf(WearCardBg, WearCardBg),
                                        )
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = when {
                                        isActive -> WearEmerald.copy(alpha = 0.50f)
                                        isNext -> WearGold.copy(alpha = 0.35f)
                                        else -> WearCardBorder
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (isActive) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(WearEmerald),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prayer.displayName,
                                    color = when {
                                        isActive -> WearEmerald
                                        isNext -> WearGold
                                        else -> Color(0xFFEAF2EF)
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (isActive || isNext) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                )
                                Text(
                                    text = prayer.arabicName,
                                    color = when {
                                        isActive -> WearEmerald.copy(alpha = 0.80f)
                                        isNext -> WearGold.copy(alpha = 0.78f)
                                        else -> Color(0xFF93A69F)
                                    },
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = timeText,
                                color = if (isActive) Color.White else Color(0xFFC5D2CD),
                                fontSize = 12.sp,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                            )
                        }
                    }

                    item(key = "qiblah_btn") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(100.dp))
                                .background(Color(0xFF1A170D))
                                .border(1.dp, WearGold.copy(alpha = 0.40f), RoundedCornerShape(100.dp))
                                .clickable(onClick = onOpenQiblah)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Qiblah",
                                color = WearGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    item(key = "settings_btn") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(100.dp))
                                .background(Color(0xFF13201C))
                                .border(1.dp, WearCardBorder, RoundedCornerShape(100.dp))
                                .clickable(onClick = onOpenSettings)
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Settings",
                                color = WearEmerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}
