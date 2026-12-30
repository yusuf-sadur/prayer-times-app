package com.prayertimes.wear.ui

import android.view.HapticFeedbackConstants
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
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

private val gregorianShort = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)

// Shared OLED Black, Subtle Emerald & Warm Sand Liquid Glass palette (matches phone)
internal val WearEmerald = Color(0xFF34D399)
internal val WearEmeraldDeep = Color(0xFF0F7659)
internal val WearGold = Color(0xFFE6C280)
internal val WearDialTrack = Color.White.copy(alpha = 0.14f)
internal val WearDialTicks = Color.White.copy(alpha = 0.22f)
internal val WearCardBg = Color(0xFF131917)
internal val WearCardBorder = Color(0xFF26332E)

internal fun wearGlassRimBrush(): Brush = Brush.verticalGradient(
    colors = listOf(
        Color.White.copy(alpha = 0.24f),
        Color.White.copy(alpha = 0.06f),
        WearEmerald.copy(alpha = 0.12f),
    ),
)

internal fun wearGlassFillBrush(): Brush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF1B2421).copy(alpha = 0.72f),
        Color(0xFF0B0F0E).copy(alpha = 0.62f),
    ),
)

@Composable
fun WearHomeScreen(
    state: WearCachedState?,
    onOpenQiblah: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    // initialCenterItemIndex = 0 + autoCentering = null prevents TimeText overlapping the date header
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val lifecycleOwner = LocalLifecycleOwner.current
    val view = LocalView.current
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
                    colors = listOf(WearEmerald.copy(alpha = 0.16f), Color.Black),
                    radius = 340f,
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
                    Text("Loading…", color = Color(0xFF91A09A), fontSize = 13.sp)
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
                val currentStartStr = PrayerTimeCalculator.formatInstant(
                    window.currentPrayerStart,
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
                                color = Color(0xFFF5F7F6),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(modifier = Modifier.height(1.dp))
                            Text(
                                text = "${hijri.day} ${hijri.monthNameEn} ${hijri.year}  ·  ${hijri.formattedAr()}",
                                color = WearGold,
                                fontSize = 9.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                            )
                        }
                    }

                    // Frosted Liquid Glass Hero Card with sleek Emerald-to-Gold linear timeline (matches phone)
                    item(key = "hero") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(wearGlassFillBrush())
                                .border(1.dp, wearGlassRimBrush(), RoundedCornerShape(22.dp))
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(WearGold),
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "${window.nextPrayer.displayName.uppercase()} IN",
                                    color = WearGold,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = countdown,
                                color = Color.White,
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(100.dp))
                                    .background(WearEmerald.copy(alpha = 0.14f))
                                    .border(1.dp, WearEmerald.copy(alpha = 0.36f), RoundedCornerShape(100.dp))
                                    .padding(horizontal = 9.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "${window.nextPrayer.displayName} $nextTimeStr · ${window.currentPrayer.displayName} now",
                                    color = WearEmerald,
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp),
                            ) {
                                val trackH = 4.5.dp.toPx()
                                val cy = size.height / 2f
                                val progress = window.progressFraction.coerceIn(0f, 1f)
                                val fillW = (size.width * progress).coerceAtLeast(trackH)
                                drawRoundRect(
                                    color = WearDialTrack,
                                    topLeft = Offset(0f, cy - trackH / 2f),
                                    size = Size(size.width, trackH),
                                    cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                                )
                                if (progress > 0f) {
                                    drawRoundRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(WearEmeraldDeep, WearEmerald, WearGold),
                                            startX = 0f,
                                            endX = fillW,
                                        ),
                                        topLeft = Offset(0f, cy - trackH / 2f),
                                        size = Size(fillW, trackH),
                                        cornerRadius = CornerRadius(trackH / 2f, trackH / 2f),
                                    )
                                }
                                val orbX = (size.width * progress).coerceIn(4.5.dp.toPx(), size.width - 4.5.dp.toPx())
                                drawCircle(color = WearGold.copy(alpha = 0.34f), radius = 5.dp.toPx(), center = Offset(orbX, cy))
                                drawCircle(color = WearGold, radius = 2.8.dp.toPx(), center = Offset(orbX, cy))
                                drawCircle(color = Color.White, radius = 1.2.dp.toPx(), center = Offset(orbX, cy))
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = currentStartStr,
                                    color = Color(0xFF91A09A),
                                    fontSize = 8.sp,
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = nextTimeStr,
                                    color = WearGold,
                                    fontSize = 8.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    // All 6 prayer times (full names including "Sunrise" & Arabic underneath)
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
                                            colors = listOf(WearEmerald.copy(alpha = 0.22f), Color(0xFF0E1412)),
                                        )
                                    } else {
                                        wearGlassFillBrush()
                                    },
                                )
                                .border(
                                    width = 1.dp,
                                    color = when {
                                        isActive -> WearEmerald.copy(alpha = 0.50f)
                                        isNext -> WearGold.copy(alpha = 0.38f)
                                        else -> Color.White.copy(alpha = 0.12f)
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
                                        else -> Color(0xFFF5F7F6)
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
                                        else -> Color(0xFF91A09A)
                                    },
                                    fontSize = 9.5.sp,
                                    maxLines = 1,
                                )
                            }
                            Text(
                                text = timeText,
                                color = if (isActive) Color.White else Color(0xFFC8D4CF),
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
                                .background(WearGold.copy(alpha = 0.16f))
                                .border(1.dp, WearGold.copy(alpha = 0.50f), RoundedCornerShape(100.dp))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    onOpenQiblah()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Qiblah",
                                color = WearGold,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }

                    item(key = "settings_btn") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(100.dp))
                                .background(wearGlassFillBrush())
                                .border(1.dp, wearGlassRimBrush(), RoundedCornerShape(100.dp))
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    onOpenSettings()
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Settings",
                                color = WearGold,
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
