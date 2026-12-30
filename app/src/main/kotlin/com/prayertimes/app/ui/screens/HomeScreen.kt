package com.prayertimes.app.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.WbTwilight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.prayertimes.app.ui.state.DayScheduleUi
import com.prayertimes.app.ui.state.MainUiState
import com.prayertimes.app.ui.state.PrayerRowUi
import com.prayertimes.app.ui.theme.PrayerAtmosphere
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.app.ui.theme.liquidGlass
import com.prayertimes.core.engine.PrayerTimeCalculator
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.model.PrayerWindowState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.cos
import kotlin.math.sin

private const val PAGER_CENTER = 365
private const val PAGER_COUNT = 731

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    state: MainUiState,
    onTogglePrayerNotification: (PrayerType, Boolean) -> Unit,
    onOpenQiblah: () -> Unit,
    onOpenSettings: () -> Unit,
    onDateAnchorRefresh: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = PAGER_CENTER, pageCount = { PAGER_COUNT })
    val lifecycleOwner = LocalLifecycleOwner.current
    var nowInstant by remember { mutableStateOf(Instant.now()) }
    var showDatePicker by remember { mutableStateOf(false) }

    // Battery rule: tick strictly while screen is visible (ON_START..ON_STOP)
    LaunchedEffect(lifecycleOwner, state.city.id) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val fresh = Instant.now()
                nowInstant = fresh
                val freshDate = PrayerTimeCalculator.currentDateInZone(fresh, state.city)
                if (freshDate != state.todayDate) {
                    onDateAnchorRefresh()
                }
                delay(1_000L)
            }
        }
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val palette = PrayerPalette.forTheme(isDark)

    val todayWindow: PrayerWindowState? = remember(state.schedulesByDate, state.city, nowInstant, state.todayDate) {
        val todaySched = state.schedulesByDate[state.todayDate.toString()] ?: return@remember null
        PrayerTimeCalculator.computeWindow(
            now = nowInstant,
            city = state.city,
            yesterday = state.schedulesByDate[state.todayDate.minusDays(1).toString()],
            today = todaySched,
            tomorrow = state.schedulesByDate[state.todayDate.plusDays(1).toString()],
        )
    }

    val selectedDate = state.todayDate.plusDays((pagerState.currentPage - PAGER_CENTER).toLong())

    if (showDatePicker) {
        val initialMillis = selectedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = pickerState.selectedDateMillis
                    if (millis != null) {
                        val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        val offset = ChronoUnit.DAYS.between(state.todayDate, picked).toInt()
                        val target = (PAGER_CENTER + offset).coerceIn(0, PAGER_COUNT - 1)
                        scope.launch { pagerState.animateScrollToPage(target) }
                    }
                    showDatePicker = false
                }) { Text("Go") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        // Native Android RenderEffect blurred aurora backdrop visible through frosted glass cards
        Box(
            modifier = Modifier
                .fillMaxSize()
                .blur(90.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(280.dp)
                    .align(Alignment.TopStart)
                    .padding(top = 10.dp)
                    .clip(CircleShape)
                    .background(palette.emerald.copy(alpha = if (isDark) 0.28f else 0.22f)),
            )
            Box(
                modifier = Modifier
                    .size(240.dp)
                    .align(Alignment.CenterEnd)
                    .clip(CircleShape)
                    .background(palette.gold.copy(alpha = if (isDark) 0.18f else 0.16f)),
            )
            Box(
                modifier = Modifier
                    .size(260.dp)
                    .align(Alignment.BottomStart)
                    .clip(CircleShape)
                    .background(palette.emeraldDeep.copy(alpha = if (isDark) 0.24f else 0.16f)),
            )
        }
        Scaffold(containerColor = Color.Transparent) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(modifier = Modifier.height(10.dp))
                EditorialHeaderBar(
                    cityName = state.city.displayName,
                    country = state.city.country,
                    palette = palette,
                    onOpenQiblah = onOpenQiblah,
                    onOpenSettings = onOpenSettings,
                )

                Spacer(modifier = Modifier.height(14.dp))

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val pageDate = state.todayDate.plusDays((page - PAGER_CENTER).toLong())
                    val dayUi = state.buildDayUi(pageDate, nowInstant)
                    val showHero = dayUi.isToday && todayWindow != null

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Unified Architectural Hero Card (Date stepper + Celestial Dial + Summary)
                        item(key = "hero_card") {
                            ArchitecturalHeroCard(
                                dayUi = dayUi,
                                window = if (showHero) todayWindow else null,
                                use24Hour = state.use24Hour,
                                palette = palette,
                                onPrevDay = {
                                    if (pagerState.currentPage > 0) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                                    }
                                },
                                onNextDay = {
                                    if (pagerState.currentPage < PAGER_COUNT - 1) {
                                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                                    }
                                },
                                onPickDate = { showDatePicker = true },
                                onJumpToday = {
                                    scope.launch { pagerState.animateScrollToPage(PAGER_CENTER) }
                                },
                            )
                        }

                        // Unified Prayer Timetable Card
                        item(key = "timetable") {
                            if (!dayUi.hasData) {
                                Surface(
                                    shape = RoundedCornerShape(26.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(26.dp),
                                        ),
                                ) {
                                    Text(
                                        text = "No schedule cached for ${dayUi.date}. Sync in Settings to fetch.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(24.dp),
                                    )
                                }
                            } else {
                                UnifiedTimetableCard(
                                    rows = dayUi.rows,
                                    palette = palette,
                                    onToggleNotification = onTogglePrayerNotification,
                                )
                            }
                        }

                        item(key = "bottom_pad") {
                            Spacer(modifier = Modifier.height(92.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorialHeaderBar(
    cityName: String,
    country: String,
    palette: PrayerAtmosphere,
    onOpenQiblah: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onOpenSettings)
                .padding(end = 12.dp, top = 2.dp, bottom = 2.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(palette.emerald),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = cityName,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                    ),
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = country.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(
                    letterSpacing = 1.4.sp,
                    fontWeight = FontWeight.SemiBold,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ArchitecturalHeroCard(
    dayUi: DayScheduleUi,
    window: PrayerWindowState?,
    use24Hour: Boolean,
    palette: PrayerAtmosphere,
    onPrevDay: () -> Unit,
    onNextDay: () -> Unit,
    onPickDate: () -> Unit,
    onJumpToday: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(cornerRadius = 28.dp)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Integrated Dual Date Stepper
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPrevDay, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.ChevronLeft,
                    contentDescription = "Previous day",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onPickDate)
                    .padding(vertical = 2.dp),
            ) {
                AnimatedContent(
                    targetState = dayUi,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "date_step",
                ) { target ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = target.gregorianTitle,
                            style = MaterialTheme.typography.titleSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${target.hijriEn}  ·  ${target.hijriAr}",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium,
                            ),
                            color = palette.gold,
                            maxLines = 1,
                        )
                    }
                }
                if (!dayUi.isToday) {
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = "Back to Today",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = palette.emerald,
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable(onClick = onJumpToday)
                            .background(palette.emerald.copy(alpha = 0.12f))
                            .border(1.dp, palette.borderGlow, RoundedCornerShape(100.dp))
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                    )
                }
            }
            IconButton(onClick = onNextDay, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Outlined.ChevronRight,
                    contentDescription = "Next day",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (window != null) {
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                modifier = Modifier.padding(horizontal = 8.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))
            CelestialProgressDial(
                window = window,
                use24Hour = use24Hour,
                palette = palette,
            )
        }
    }
}

@Composable
private fun CelestialProgressDial(
    window: PrayerWindowState,
    use24Hour: Boolean,
    palette: PrayerAtmosphere,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = window.progressFraction,
        animationSpec = tween(durationMillis = 550, easing = FastOutSlowInEasing),
        label = "linear_progress",
    )
    val countdownText = PrayerTimeCalculator.formatCountdown(window.remaining)
    val currentStartStr = PrayerTimeCalculator.formatInstant(
        window.currentPrayerStart,
        window.city.zoneId,
        use24Hour,
    )
    val nextTimeText = PrayerTimeCalculator.formatInstant(
        window.nextPrayerTime,
        window.city.zoneId,
        use24Hour,
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Eyebrow: glowing gold dot + "UP NEXT · ASR"
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(palette.gold),
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "${window.nextPrayer.displayName.uppercase()} IN",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 1.6.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = palette.gold,
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Unboxed hero countdown with soft ambient glow — calm, effortless to read
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = countdownText,
                style = MaterialTheme.typography.displayMedium.copy(
                    fontSize = 46.sp,
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum",
                    letterSpacing = 1.sp,
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Subtle, friendly status pill
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .background(palette.emerald.copy(alpha = 0.12f))
                .border(1.dp, palette.borderGlow, RoundedCornerShape(100.dp))
                .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
            Text(
                text = "${window.nextPrayer.displayName} at $nextTimeText  ·  ${window.currentPrayer.displayName} now",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                color = palette.emerald,
                maxLines = 1,
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Sleek linear timeline with glowing gold endpoint orb
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackH = 6.dp.toPx()
                val cy = size.height / 2f
                val progress = animatedProgress.coerceIn(0f, 1f)
                val fillW = (size.width * progress).coerceAtLeast(trackH)

                // Visible unfilled track
                drawRoundRect(
                    color = palette.dialTrack,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(size.width, trackH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f),
                )
                // Emerald-to-Gold gradient fill
                if (progress > 0f) {
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colors = listOf(palette.emeraldDeep, palette.emerald, palette.gold),
                            startX = 0f,
                            endX = fillW,
                        ),
                        topLeft = Offset(0f, cy - trackH / 2f),
                        size = Size(fillW, trackH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(trackH / 2f, trackH / 2f),
                    )
                }
                // Glowing tip orb
                val orbX = (size.width * progress).coerceIn(6.dp.toPx(), size.width - 6.dp.toPx())
                drawCircle(
                    color = palette.gold.copy(alpha = 0.32f),
                    radius = 7.dp.toPx(),
                    center = Offset(orbX, cy),
                )
                drawCircle(
                    color = palette.gold,
                    radius = 4.dp.toPx(),
                    center = Offset(orbX, cy),
                )
                drawCircle(
                    color = Color.White,
                    radius = 1.8.dp.toPx(),
                    center = Offset(orbX, cy),
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Crisp start & end timeline anchors
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${window.currentPrayer.displayName}  $currentStartStr",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "${window.nextPrayer.displayName}  $nextTimeText",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.SemiBold,
                ),
                color = palette.gold,
            )
        }
    }
}

@Composable
private fun UnifiedTimetableCard(
    rows: List<PrayerRowUi>,
    palette: PrayerAtmosphere,
    onToggleNotification: (PrayerType, Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(cornerRadius = 26.dp)
            .padding(vertical = 6.dp),
    ) {
        rows.forEachIndexed { index, row ->
            TimetableRow(
                row = row,
                palette = palette,
                onToggleNotification = { onToggleNotification(row.type, !row.notificationEnabled) },
            )
            if (index < rows.lastIndex) {
                val nextActive = rows[index + 1].isActive
                if (!row.isActive && !nextActive) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimetableRow(
    row: PrayerRowUi,
    palette: PrayerAtmosphere,
    onToggleNotification: () -> Unit,
) {
    val view = LocalView.current
    val containerModifier = if (row.isActive) {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.horizontalGradient(
                    colors = listOf(
                        palette.emerald.copy(alpha = 0.18f),
                        palette.emerald.copy(alpha = 0.06f),
                    ),
                ),
            )
            .border(1.dp, palette.borderGlow, RoundedCornerShape(18.dp))
            .padding(start = 10.dp, end = 6.dp, top = 11.dp, bottom = 11.dp)
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 12.dp)
    }

    Row(
        modifier = containerModifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (row.isActive) {
            Box(
                modifier = Modifier
                    .width(3.5.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.emerald),
            )
            Spacer(modifier = Modifier.width(10.dp))
        }

        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(
                    when {
                        row.isActive -> palette.emerald.copy(alpha = 0.22f)
                        row.isNext -> palette.gold.copy(alpha = 0.14f)
                        else -> MaterialTheme.colorScheme.surfaceContainer
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = prayerIcon(row.type),
                contentDescription = null,
                tint = when {
                    row.isActive -> palette.emerald
                    row.isNext -> palette.gold
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(modifier = Modifier.width(13.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.type.displayName,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = if (row.isActive || row.isNext) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (row.isActive) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "NOW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = palette.emerald,
                    )
                } else if (row.isNext) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "NEXT",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.7.sp,
                        ),
                        color = palette.gold,
                    )
                }
            }
            Text(
                text = row.type.arabicName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = row.timeText,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = if (row.isActive || row.isNext) FontWeight.Bold else FontWeight.SemiBold,
                fontFeatureSettings = "tnum",
            ),
            color = when {
                row.isActive -> palette.emerald
                row.isNext -> palette.gold
                else -> MaterialTheme.colorScheme.onSurface
            },
        )
        Spacer(modifier = Modifier.width(2.dp))
        IconButton(
            onClick = {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onToggleNotification()
            },
            modifier = Modifier.size(38.dp),
        ) {
            Icon(
                imageVector = if (row.notificationEnabled) {
                    Icons.Outlined.NotificationsActive
                } else {
                    Icons.Outlined.NotificationsOff
                },
                contentDescription = if (row.notificationEnabled) {
                    "Mute ${row.type.displayName}"
                } else {
                    "Unmute ${row.type.displayName}"
                },
                tint = if (row.notificationEnabled) {
                    if (row.isActive) palette.emerald else MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                },
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

private fun prayerIcon(type: PrayerType): ImageVector = when (type) {
    PrayerType.FAJR -> Icons.Outlined.WbTwilight
    PrayerType.SUNRISE -> Icons.Outlined.WbSunny
    PrayerType.DHUHR -> Icons.Outlined.LightMode
    PrayerType.ASR -> Icons.Outlined.WbSunny
    PrayerType.MAGHRIB -> Icons.Outlined.WbTwilight
    PrayerType.ISHA -> Icons.Outlined.Bedtime
}
