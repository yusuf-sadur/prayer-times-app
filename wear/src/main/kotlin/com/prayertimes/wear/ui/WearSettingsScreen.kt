package com.prayertimes.wear.ui

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalView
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.prayertimes.core.model.SupportedCities
import com.prayertimes.wear.data.WearCachedState

@Composable
fun WearSettingsScreen(
    state: WearCachedState,
    onSelectCity: (String) -> Unit,
    onToggle24Hour: (Boolean) -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleReminder: (Boolean) -> Unit,
    onReminderMinutesChange: (Int) -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit,
) {
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)
    val view = LocalView.current

    AppScaffold(
        timeText = { TimeText() },
        modifier = Modifier.background(Color.Black),
    ) {
        ScreenScaffold(scrollState = listState) {
            ScalingLazyColumn(
                state = listState,
                autoCentering = null,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentPadding = PaddingValues(
                    top = 36.dp,
                    bottom = 38.dp,
                    start = 12.dp,
                    end = 12.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                item(key = "title") {
                    Text(
                        text = "SETTINGS",
                        color = WearGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                    )
                }

                item(key = "loc_label") {
                    Text(
                        text = "Location",
                        color = Color(0xFFEAF2EF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 2.dp),
                    )
                }

                items(
                    items = rememberCityList(state.city),
                    key = { it.id },
                ) { city ->
                    val selected = city.id == state.city.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) WearEmerald.copy(alpha = 0.20f) else WearCardBg)
                            .border(
                                1.dp,
                                if (selected) WearEmerald.copy(alpha = 0.55f) else WearCardBorder,
                                RoundedCornerShape(16.dp),
                            )
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                onSelectCity(city.id)
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(if (selected) WearEmerald else Color.Transparent)
                                .border(1.5.dp, if (selected) WearEmerald else Color(0xFF5D7069), CircleShape),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = city.displayName,
                                color = if (selected) Color.White else Color(0xFFD6E2DD),
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                            Text(
                                text = city.zoneId,
                                color = Color(0xFF93A69F),
                                fontSize = 9.sp,
                            )
                        }
                    }
                }

                item(key = "format") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WearCardBg)
                            .border(1.dp, WearCardBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                onToggle24Hour(!state.use24Hour)
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "24-hour clock",
                            color = Color(0xFFEAF2EF),
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = if (state.use24Hour) "ON" else "OFF",
                            color = if (state.use24Hour) WearEmerald else Color(0xFF7B8E87),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                item(key = "notif_label") {
                    Text(
                        text = "Notifications",
                        color = Color(0xFFEAF2EF),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, top = 4.dp),
                    )
                }

                item(key = "notif_master") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WearCardBg)
                            .border(1.dp, WearCardBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                onToggleNotifications(!state.notificationsEnabled)
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Prayer alerts",
                                color = Color(0xFFEAF2EF),
                                fontSize = 12.sp,
                            )
                            Text(
                                text = "Works offline",
                                color = Color(0xFF93A69F),
                                fontSize = 9.sp,
                            )
                        }
                        Text(
                            text = if (state.notificationsEnabled) "ON" else "OFF",
                            color = if (state.notificationsEnabled) WearEmerald else Color(0xFF7B8E87),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                item(key = "notif_reminder") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(WearCardBg)
                            .border(1.dp, WearCardBorder, RoundedCornerShape(16.dp))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                onToggleReminder(!state.reminderEnabled)
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pre-prayer reminder",
                                color = Color(0xFFEAF2EF),
                                fontSize = 12.sp,
                            )
                            Text(
                                text = "${state.reminderMinutesBefore} min before",
                                color = Color(0xFF93A69F),
                                fontSize = 9.sp,
                            )
                        }
                        Text(
                            text = if (state.reminderEnabled && state.notificationsEnabled) "ON" else "OFF",
                            color = if (state.reminderEnabled && state.notificationsEnabled) WearEmerald else Color(0xFF7B8E87),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (state.reminderEnabled && state.notificationsEnabled) {
                    item(key = "notif_reminder_stepper") {
                        val presets = listOf(5, 10, 15, 20, 30, 45, 60)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(WearCardBg)
                                .border(1.dp, WearCardBorder, RoundedCornerShape(16.dp))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF13201C))
                                    .border(1.dp, WearCardBorder, CircleShape)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onReminderMinutesChange((state.reminderMinutesBefore - 1).coerceIn(1, 180))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        val next = presets.firstOrNull { it > state.reminderMinutesBefore } ?: presets.first()
                                        onReminderMinutesChange(next)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "${state.reminderMinutesBefore} min",
                                    color = WearEmerald,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Tap for presets",
                                    color = Color(0xFF7B8E87),
                                    fontSize = 8.sp,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF13201C))
                                    .border(1.dp, WearCardBorder, CircleShape)
                                    .clickable {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        onReminderMinutesChange((state.reminderMinutesBefore + 1).coerceIn(1, 180))
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("+", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                item(key = "sync") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(100.dp))
                            .background(Color(0xFF13201C))
                            .border(1.dp, WearCardBorder, RoundedCornerShape(100.dp))
                            .clickable(onClick = onSyncNow)
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Sync with Phone",
                            color = WearEmerald,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                item(key = "credit") {
                    Text(
                        text = "Crafted with care by\nYusuf Sadurdeen",
                        color = Color(0xFF91A09A),
                        fontSize = 8.5.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                    )
                }

                item(key = "back") {
                    Spacer(modifier = Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(100.dp))
                            .background(WearGold)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                onBack()
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Done",
                            color = Color(0xFF1E1608),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }
    }
}

private fun rememberCityList(current: com.prayertimes.core.model.CityConfig) =
    if (SupportedCities.officialSynced.any { it.id == current.id }) {
        SupportedCities.officialSynced
    } else {
        listOf(current) + SupportedCities.officialSynced
    }
