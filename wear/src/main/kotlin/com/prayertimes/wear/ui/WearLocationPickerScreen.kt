package com.prayertimes.wear.ui

import android.view.HapticFeedbackConstants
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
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
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.SupportedCities

/**
 * Clean 2-step Wear OS location picker (Country -> City) covering all 130+ worldwide cities.
 */
@Composable
fun WearLocationPickerScreen(
    selectedCity: CityConfig,
    onSelectCity: (String) -> Unit,
    onBack: () -> Unit,
) {
    val view = LocalView.current
    var chosenCountry by remember { mutableStateOf<String?>(null) }
    val countries = remember {
        val pinned = listOf("Sri Lanka", "Belarus")
        val others = SupportedCities.all
            .map { it.country }
            .distinct()
            .filterNot { it in pinned }
            .sorted()
        pinned + others
    }
    val listState = rememberScalingLazyListState(initialCenterItemIndex = 0)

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
                contentPadding = PaddingValues(top = 36.dp, bottom = 38.dp, start = 12.dp, end = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (chosenCountry == null) {
                    item(key = "hdr") {
                        Text(
                            text = "COUNTRY",
                            color = WearGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    items(items = countries, key = { it }) { country ->
                        val isCurrent = selectedCity.country == country
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (isCurrent) {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(WearGold.copy(alpha = 0.20f), WearGold.copy(alpha = 0.12f)),
                                        )
                                    } else wearGlassFillBrush(),
                                )
                                .border(
                                    1.dp,
                                    if (isCurrent) WearGold.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    chosenCountry = country
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = country,
                                color = if (isCurrent) WearGold else Color(0xFFF5F7F6),
                                fontSize = 12.sp,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            Text("›", color = Color(0xFF91A09A), fontSize = 14.sp)
                        }
                    }
                    item(key = "back_btn") {
                        Spacer(modifier = Modifier.height(4.dp))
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
                            Text("Back", color = Color(0xFF1E1608), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    val cities = SupportedCities.all.filter { it.country == chosenCountry }
                    item(key = "city_hdr") {
                        Text(
                            text = chosenCountry!!.uppercase(),
                            color = WearGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    items(items = cities, key = { it.id }) { city ->
                        val selected = city.id == selectedCity.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    if (selected) {
                                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                                            listOf(WearEmerald.copy(alpha = 0.22f), WearEmerald.copy(alpha = 0.12f)),
                                        )
                                    } else wearGlassFillBrush(),
                                )
                                .border(
                                    1.dp,
                                    if (selected) WearEmerald.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
                                    RoundedCornerShape(16.dp),
                                )
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSelectCity(city.id)
                                    onBack()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) WearEmerald else Color.Transparent)
                                    .border(1.5.dp, if (selected) WearEmerald else Color(0xFF5D7069), CircleShape),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = city.displayName,
                                    color = if (selected) Color.White else Color(0xFFEAF2EF),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                                Text(
                                    text = city.zoneId,
                                    color = Color(0xFF91A09A),
                                    fontSize = 9.sp,
                                )
                            }
                        }
                    }
                    item(key = "back_countries") {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(100.dp))
                                .background(WearGold)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    chosenCountry = null
                                }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Countries", color = Color(0xFF1E1608), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
