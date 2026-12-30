package com.prayertimes.app.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prayertimes.app.qiblah.QiblahLocationHelper
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.ScheduleSourceType
import com.prayertimes.core.model.SupportedCities

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocationPickerScreen(
    selectedCity: CityConfig,
    isDetecting: Boolean,
    detectStatusMessage: String?,
    onSelectCity: (String) -> Unit,
    onAutoDetectLocation: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val palette = PrayerPalette.forTheme(isDark)
    var query by remember { mutableStateOf("") }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) onAutoDetectLocation()
    }

    val groupedCities = remember(query) {
        val q = query.trim()
        val matches = if (q.isEmpty()) {
            SupportedCities.all
        } else {
            SupportedCities.all.filter {
                it.displayName.contains(q, ignoreCase = true) ||
                    it.country.contains(q, ignoreCase = true) ||
                    it.countryCode.contains(q, ignoreCase = true) ||
                    it.zoneId.contains(q, ignoreCase = true)
            }
        }
        val official = matches.filter {
            it.sourceType == ScheduleSourceType.ACJU_PDF || it.sourceType == ScheduleSourceType.ISLAM_BY_HTML
        }
        val byCountry = matches
            .filterNot { it in official }
            .groupBy { it.country }
            .toSortedMap()
        official to byCountry
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Select Location") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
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
        ) {
            // Auto-detect button
            Button(
                onClick = {
                    if (QiblahLocationHelper.hasLocationPermission(context)) {
                        onAutoDetectLocation()
                    } else {
                        locationPermLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                Manifest.permission.ACCESS_FINE_LOCATION,
                            ),
                        )
                    }
                },
                enabled = !isDetecting,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (isDetecting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Detecting location…")
                } else {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Auto-detect my location")
                }
            }

            detectStatusMessage?.let { msg ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.emerald,
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Search bar
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search city, state, country or timezone…") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(10.dp))

            val (officialList, countryMap) = groupedCities
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (selectedCity.id == SupportedCities.AUTO_CITY_ID && query.isBlank()) {
                    item(key = "hdr_auto") {
                        PickerHeader("CURRENT GPS LOCATION")
                    }
                    item(key = "auto_city") {
                        PickerCityRow(
                            city = selectedCity,
                            selected = true,
                            badge = "GPS",
                            emerald = palette.emerald,
                            gold = palette.gold,
                            onClick = { onBack() },
                        )
                    }
                }

                if (officialList.isNotEmpty()) {
                    item(key = "hdr_official") {
                        PickerHeader("OFFICIAL SYNCED SOURCES")
                    }
                    items(items = officialList, key = { "off_${it.id}" }) { city ->
                        PickerCityRow(
                            city = city,
                            selected = city.id == selectedCity.id,
                            badge = "OFFICIAL",
                            emerald = palette.emerald,
                            gold = palette.gold,
                            onClick = {
                                onSelectCity(city.id)
                                onBack()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    }
                }

                countryMap.forEach { (country, cities) ->
                    item(key = "hdr_$country") {
                        PickerHeader(country.uppercase())
                    }
                    items(items = cities, key = { it.id }) { city ->
                        PickerCityRow(
                            city = city,
                            selected = city.id == selectedCity.id,
                            badge = null,
                            emerald = palette.emerald,
                            gold = palette.gold,
                            onClick = {
                                onSelectCity(city.id)
                                onBack()
                            },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    }
                }

                if (officialList.isEmpty() && countryMap.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            text = "No matching city found. Tap Auto-detect above to calculate accurate prayer times anywhere in the world.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp, horizontal = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp,
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 14.dp, bottom = 6.dp, start = 4.dp),
    )
}

@Composable
private fun PickerCityRow(
    city: CityConfig,
    selected: Boolean,
    badge: String?,
    emerald: androidx.compose.ui.graphics.Color,
    gold: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (selected) Icons.Outlined.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) emerald else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = city.displayName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (badge != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background((if (badge == "OFFICIAL") emerald else gold).copy(alpha = 0.16f))
                            .border(
                                1.dp,
                                (if (badge == "OFFICIAL") emerald else gold).copy(alpha = 0.5f),
                                RoundedCornerShape(100.dp),
                            )
                            .padding(horizontal = 7.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = badge,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp,
                            ),
                            color = if (badge == "OFFICIAL") emerald else gold,
                        )
                    }
                }
            }
            Text(
                text = "${city.zoneId} · ${city.calculationMethod}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
