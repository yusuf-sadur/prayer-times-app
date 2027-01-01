package com.prayertimes.app.ui.screens

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.prayertimes.app.BuildConfig
import com.prayertimes.app.data.local.ThemeMode
import com.prayertimes.app.qiblah.QiblahLocationHelper
import com.prayertimes.app.ui.state.MainUiState
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.app.ui.theme.prayerSwitchColors
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.window.Dialog
import com.prayertimes.app.update.AppUpdateChecker
import com.prayertimes.app.update.ReleaseInfo
import com.prayertimes.app.update.UpdateCheckResult
import com.prayertimes.app.update.UpdateNotifier
import kotlinx.coroutines.launch
import com.prayertimes.core.model.CityConfig
import com.prayertimes.core.model.PrayerType
import com.prayertimes.core.update.UpdateVersionPolicy

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: MainUiState,
    onBack: () -> Unit,
    onSelectCity: (String) -> Unit,
    onAutoDetectLocation: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onUse24HourChange: (Boolean) -> Unit,
    onTogglePrayer: (PrayerType, Boolean) -> Unit,
    onSoundUriChange: (String?) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onReminderEnabledChange: (Boolean) -> Unit,
    onReminderMinutesChange: (Int) -> Unit,
    onSyncNow: () -> Unit,
    initialAvailableRelease: ReleaseInfo? = null,
    onUpdateDiscovered: (ReleaseInfo) -> Unit = {},
    onUpdateUpToDate: () -> Unit = {},
    onMirrorToWatchChange: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var permCheckNonce by remember { mutableIntStateOf(0) }
    var showReminderDialog by remember { mutableStateOf(false) }
    var showLocationPicker by remember { mutableStateOf(false) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    var updateStatus by remember {
        mutableStateOf(
            initialAvailableRelease?.let { "Update v${it.versionName} is available!" },
        )
    }
    var availableRelease by remember { mutableStateOf(initialAvailableRelease) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var isUpdateDownloaded by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var awaitingInstallPermission by remember { mutableStateOf(false) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(initialAvailableRelease) {
        if (initialAvailableRelease != null && availableRelease == null) {
            availableRelease = initialAvailableRelease
            updateStatus = "Update v${initialAvailableRelease.versionName} is available!"
        }
    }

    LaunchedEffect(availableRelease?.versionName) {
        val pending = availableRelease
        if (pending == null) {
            isUpdateDownloaded = false
            return@LaunchedEffect
        }
        val cached = AppUpdateChecker.findDownloadedApk(context, pending) != null
        isUpdateDownloaded = cached
        if (cached && !isDownloadingUpdate && !isCheckingUpdate) {
            updateStatus = "v${pending.versionName} downloaded — ready to install"
        }
    }

    // Re-check cached APK on resume (e.g. after canceling system installer) & auto-resume after permission grant
    DisposableEffect(lifecycleOwner, awaitingInstallPermission, availableRelease) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && availableRelease != null && !isDownloadingUpdate) {
                val pending = availableRelease!!
                val resumeAfterPermission = awaitingInstallPermission && AppUpdateChecker.canInstallPackages(context)
                if (resumeAfterPermission) {
                    awaitingInstallPermission = false
                }
                scope.launch {
                    val cached = AppUpdateChecker.findDownloadedApk(context, pending) != null
                    isUpdateDownloaded = cached
                    if (resumeAfterPermission) {
                        if (cached) {
                            UpdateNotifier.cancelNotification(context)
                            val result = AppUpdateChecker.installDownloadedApk(context, pending)
                            updateStatus = result.fold(
                                onSuccess = { "v${pending.versionName} downloaded — ready to install" },
                                onFailure = {
                                    isUpdateDownloaded = false
                                    it.message ?: "Could not launch installer"
                                },
                            )
                        } else {
                            isDownloadingUpdate = true
                            downloadProgress = 0
                            updateStatus = "Downloading v${pending.versionName}…"
                            UpdateNotifier.cancelNotification(context)
                            val result = AppUpdateChecker.downloadAndInstall(
                                context = context,
                                release = pending,
                                onProgress = { pct ->
                                    downloadProgress = pct
                                    updateStatus = "Downloading v${pending.versionName}… $pct%"
                                },
                            )
                            result.fold(
                                onSuccess = {
                                    isUpdateDownloaded = true
                                    updateStatus = "v${pending.versionName} downloaded — ready to install"
                                },
                                onFailure = {
                                    isUpdateDownloaded = AppUpdateChecker.findDownloadedApk(context, pending) != null
                                    updateStatus = "Download failed: ${it.message}"
                                },
                            )
                            isDownloadingUpdate = false
                        }
                    } else if (cached && !isCheckingUpdate) {
                        updateStatus = "v${pending.versionName} downloaded — ready to install"
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        if (grants.values.any { it }) {
            onAutoDetectLocation()
        }
    }

    if (showLocationPicker) {
        LocationPickerScreen(
            selectedCity = state.city,
            isDetecting = state.isDetectingLocation,
            detectStatusMessage = state.detectStatusMessage,
            onSelectCity = onSelectCity,
            onAutoDetectLocation = onAutoDetectLocation,
            onBack = { showLocationPicker = false },
        )
        return
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { permCheckNonce++ }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            onSoundUriChange(uri?.toString())
        }
    }

    val notifGranted = remember(permCheckNonce) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }
    val exactAlarmGranted = remember(permCheckNonce) {
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }
    val batteryUnrestricted = remember(permCheckNonce) {
        context.getSystemService(PowerManager::class.java)
            .isIgnoringBatteryOptimizations(context.packageName)
    }

    val soundLabel = remember(state.preferences.notifications.soundUri) {
        val raw = state.preferences.notifications.soundUri
        if (raw.isNullOrBlank()) {
            "System default"
        } else {
            runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(raw))?.getTitle(context)
            }.getOrNull() ?: "Custom sound"
        }
    }

    val reminderMinutes = state.preferences.notifications.clampedReminderMinutes()
    if (showReminderDialog) {
        ReminderMinutesDialog(
            currentMinutes = reminderMinutes,
            onDismiss = { showReminderDialog = false },
            onConfirm = { picked ->
                onReminderMinutesChange(picked)
                showReminderDialog = false
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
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
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                SectionLabel("Location")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(22.dp),
                        ),
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showLocationPicker = true }
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${state.city.displayName}, ${state.city.country}",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = "${state.city.zoneId} · ${state.city.calculationMethod}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.ChevronRight,
                                contentDescription = "Select location",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showLocationPicker = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Select location")
                            }
                            Button(
                                onClick = {
                                    if (QiblahLocationHelper.hasLocationPermission(context)) {
                                        onAutoDetectLocation()
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                            ),
                                        )
                                    }
                                },
                                enabled = !state.isDetectingLocation,
                                modifier = Modifier.weight(1f),
                            ) {
                                if (state.isDetectingLocation) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                    )
                                } else {
                                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Auto-detect")
                                }
                            }
                        }
                        state.detectStatusMessage?.let { msg ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            item {
                val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
                val palette = PrayerPalette.forTheme(isDark)
                SectionLabel("Appearance")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                ) {
                    Column(modifier = Modifier.padding(vertical = 14.dp, horizontal = 16.dp)) {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        // Modern icon-tile theme selector matching the Warm Sand & OLED Frosted Glass aesthetic
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                val selected = state.themeMode == mode
                                val modeIcon = when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Outlined.BrightnessAuto
                                    ThemeMode.DARK -> Icons.Outlined.DarkMode
                                    ThemeMode.LIGHT -> Icons.Outlined.LightMode
                                }
                                val glassFill = if (selected) {
                                    Brush.verticalGradient(
                                        listOf(
                                            palette.gold.copy(alpha = if (isDark) 0.24f else 0.18f),
                                            palette.gold.copy(alpha = if (isDark) 0.10f else 0.08f),
                                        ),
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        listOf(
                                            if (isDark) Color.White.copy(alpha = 0.09f) else Color.White.copy(alpha = 0.90f),
                                            if (isDark) Color.White.copy(alpha = 0.03f) else Color(0xFFF0F4F2).copy(alpha = 0.72f),
                                        ),
                                    )
                                }
                                val glassRim = if (selected) {
                                    Brush.verticalGradient(
                                        listOf(
                                            palette.gold.copy(alpha = 0.85f),
                                            palette.gold.copy(alpha = 0.35f),
                                        ),
                                    )
                                } else {
                                    Brush.verticalGradient(
                                        listOf(
                                            if (isDark) Color.White.copy(alpha = 0.22f) else Color.White,
                                            if (isDark) Color.White.copy(alpha = 0.05f) else Color(0xFF0E7C5B).copy(alpha = 0.12f),
                                        ),
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(glassFill)
                                        .border(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            brush = glassRim,
                                            shape = RoundedCornerShape(18.dp),
                                        )
                                        .clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onThemeModeChange(mode)
                                        }
                                        .padding(vertical = 13.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = mode.label,
                                        tint = if (selected) palette.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (selected) palette.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                            modifier = Modifier.padding(vertical = 14.dp),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "24-hour clock",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (state.use24Hour) "Example: 17:45" else "Example: 5:45 PM",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.use24Hour,
                                onCheckedChange = {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onUse24HourChange(it)
                                },
                                colors = prayerSwitchColors(),
                            )
                        }
                    }
                }
            }

            item {
                SectionLabel("Notifications")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                ) {
                    Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        PrayerType.entries.forEach { type ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(type.displayName, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        type.arabicName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.preferences.notifications.isEnabled(type),
                                    onCheckedChange = {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        onTogglePrayer(type, it)
                                    },
                                    colors = prayerSwitchColors(),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Pre-prayer reminder", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "$reminderMinutes min before · default sound",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.preferences.notifications.reminderEnabled,
                                onCheckedChange = {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onReminderEnabledChange(it)
                                },
                                colors = prayerSwitchColors(),
                            )
                        }
                        if (state.preferences.notifications.reminderEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showReminderDialog = true }
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Reminder lead time",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "$reminderMinutes min",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            modifier = Modifier.padding(vertical = 6.dp),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Prayer alert sound")
                                        state.preferences.notifications.soundUri?.let {
                                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it))
                                        }
                                    }
                                    ringtoneLauncher.launch(intent)
                                }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Prayer alert sound", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    soundLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Vibrate",
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Switch(
                                checked = state.preferences.notifications.vibrate,
                                onCheckedChange = {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onVibrateChange(it)
                                },
                                colors = prayerSwitchColors(),
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mirror alerts to watch", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = if (state.preferences.notifications.mirrorToWatch) {
                                        "Also sends phone alerts to paired watches"
                                    } else {
                                        "Phone only — prevents duplicate alerts with the watch app"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = state.preferences.notifications.mirrorToWatch,
                                onCheckedChange = {
                                    view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                    onMirrorToWatchChange(it)
                                },
                                colors = prayerSwitchColors(),
                            )
                        }
                    }
                }
            }

            item {
                SectionLabel("Reliability & Permissions")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        PermissionRow(
                            title = "Notifications",
                            subtitle = "Required to alert you at prayer times.",
                            granted = notifGranted,
                            actionLabel = "Allow",
                            onAction = {
                                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            },
                        )
                        PermissionRow(
                            title = "Exact Alarms",
                            subtitle = "Uses AlarmManager.setExactAndAllowWhileIdle() for zero-polling alerts.",
                            granted = exactAlarmGranted,
                            actionLabel = "Enable",
                            onAction = {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                                permCheckNonce++
                            },
                        )
                        PermissionRow(
                            title = "Unrestricted Battery",
                            subtitle = "Optional: prevents aggressive Doze deferral of exact prayer notifications.",
                            granted = batteryUnrestricted,
                            actionLabel = "Allow",
                            onAction = {
                                val intent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                                permCheckNonce++
                            },
                        )
                    }
                }
            }

            item {
                SectionLabel("Updates")
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val pending = availableRelease
                        val sizeText = pending?.let { UpdateVersionPolicy.formatFileSize(it.apkSizeBytes) }
                        val headerSubtitle = updateStatus ?: if (pending != null) {
                            if (isUpdateDownloaded) "v${pending.versionName} downloaded — ready to install"
                            else "Update v${pending.versionName} is available!"
                        } else {
                            "Check GitHub Releases for the latest version."
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Prayer Companion v${BuildConfig.VERSION_NAME}",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                )
                                Text(
                                    text = headerSubtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (pending != null && isUpdateDownloaded && !isDownloadingUpdate && !isCheckingUpdate) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }

                        if (pending != null) {
                            if (pending.notes.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = if (sizeText != null) {
                                            "WHAT'S NEW IN v${pending.versionName} · $sizeText"
                                        } else {
                                            "WHAT'S NEW IN v${pending.versionName}"
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp,
                                        ),
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                    Text(
                                        text = pending.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }

                            if (isDownloadingUpdate) {
                                LinearProgressIndicator(
                                    progress = { downloadProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(100.dp)),
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                                )
                            }

                            Button(
                                onClick = {
                                    if (!isDownloadingUpdate && !isCheckingUpdate) {
                                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                                        if (!AppUpdateChecker.canInstallPackages(context)) {
                                            awaitingInstallPermission = true
                                            updateStatus = "Allow installs from Prayer Companion — update will resume automatically."
                                            AppUpdateChecker.openInstallPermissionSettings(context)
                                        } else {
                                            scope.launch {
                                                UpdateNotifier.cancelNotification(context)
                                                if (AppUpdateChecker.findDownloadedApk(context, pending) != null) {
                                                    isUpdateDownloaded = true
                                                    val result = AppUpdateChecker.installDownloadedApk(context, pending)
                                                    updateStatus = result.fold(
                                                        onSuccess = { "v${pending.versionName} downloaded — ready to install" },
                                                        onFailure = {
                                                            isUpdateDownloaded = false
                                                            it.message ?: "Could not launch installer"
                                                        },
                                                    )
                                                } else {
                                                    isUpdateDownloaded = false
                                                    isDownloadingUpdate = true
                                                    downloadProgress = 0
                                                    updateStatus = "Downloading v${pending.versionName}…"
                                                    val result = AppUpdateChecker.downloadAndInstall(
                                                        context = context,
                                                        release = pending,
                                                        onProgress = { pct ->
                                                            downloadProgress = pct
                                                            updateStatus = "Downloading v${pending.versionName}… $pct%"
                                                        },
                                                    )
                                                    result.fold(
                                                        onSuccess = {
                                                            isUpdateDownloaded = true
                                                            updateStatus = "v${pending.versionName} downloaded — ready to install"
                                                        },
                                                        onFailure = {
                                                            isUpdateDownloaded = AppUpdateChecker.findDownloadedApk(context, pending) != null
                                                            updateStatus = "Download failed: ${it.message}"
                                                        },
                                                    )
                                                    isDownloadingUpdate = false
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = !isDownloadingUpdate && !isCheckingUpdate,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                when {
                                    isDownloadingUpdate -> {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Downloading $downloadProgress%…")
                                    }
                                    isUpdateDownloaded -> {
                                        Icon(
                                            imageVector = Icons.Outlined.SystemUpdate,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Install v${pending.versionName}")
                                    }
                                    else -> {
                                        Text(
                                            if (sizeText != null) "Download & Install v${pending.versionName} ($sizeText)"
                                            else "Download & Install v${pending.versionName}",
                                        )
                                    }
                                }
                            }
                        }

                        // Always keep Check for updates available so users can refresh even after downloading
                        OutlinedButton(
                            onClick = {
                                if (!isCheckingUpdate && !isDownloadingUpdate) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                    scope.launch {
                                        isCheckingUpdate = true
                                        updateStatus = "Checking for updates…"
                                        when (val res = AppUpdateChecker.checkForUpdate()) {
                                            is UpdateCheckResult.UpToDate -> {
                                                availableRelease = null
                                                isUpdateDownloaded = false
                                                updateStatus = "You're on the latest version."
                                                onUpdateUpToDate()
                                            }
                                            is UpdateCheckResult.UpdateAvailable -> {
                                                availableRelease = res.release
                                                val alreadyDownloaded = AppUpdateChecker.findDownloadedApk(context, res.release) != null
                                                isUpdateDownloaded = alreadyDownloaded
                                                updateStatus = if (alreadyDownloaded) {
                                                    "v${res.release.versionName} is latest — ready to install"
                                                } else {
                                                    "Update v${res.release.versionName} is available!"
                                                }
                                                onUpdateDiscovered(res.release)
                                            }
                                            is UpdateCheckResult.Error -> {
                                                // Keep any already-available/downloaded release intact so offline install still works
                                                updateStatus = res.message
                                            }
                                        }
                                        isCheckingUpdate = false
                                    }
                                }
                            },
                            enabled = !isCheckingUpdate && !isDownloadingUpdate,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (isCheckingUpdate) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Checking…")
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Check for updates")
                            }
                        }
                    }
                }
            }

            item {
                val githubUrl = "https://github.com/${BuildConfig.GITHUB_REPO}"
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp, bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "Crafted with care by Yusuf Sadurdeen",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(githubUrl)),
                                    )
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "github.com/${BuildConfig.GITHUB_REPO}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Medium,
                                textDecoration = TextDecoration.Underline,
                            ),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = "Open GitHub repository",
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(94.dp)) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 6.dp, bottom = 6.dp),
    )
}

@Composable
private fun PermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!granted) {
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(onClick = onAction, modifier = Modifier.clip(RoundedCornerShape(100.dp))) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun ReminderMinutesDialog(
    currentMinutes: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit,
) {
    val view = LocalView.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val palette = PrayerPalette.forTheme(isDark)
    val presets = listOf(5, 10, 15, 20, 30, 45, 60)
    var inputText by remember(currentMinutes) { mutableStateOf(currentMinutes.toString()) }
    val parsed = inputText.trim().toIntOrNull()
    val isValid = parsed != null && parsed in 1..180

    val cardFill = if (isDark) {
        Brush.verticalGradient(listOf(Color(0xF017201E), Color(0xF50B0F0E)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFCFFFFFF), Color(0xF5F1F5F3)))
    }
    val cardRim = Brush.verticalGradient(
        listOf(
            if (isDark) Color.White.copy(alpha = 0.28f) else Color.White,
            palette.gold.copy(alpha = 0.28f),
        ),
    )

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(cardFill)
                .border(1.dp, cardRim, RoundedCornerShape(28.dp))
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "REMINDER LEAD TIME",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                ),
                color = palette.gold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Minutes before each enabled prayer",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(16.dp))

            // Hero readout + tactile − / + stepper buttons
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val next = ((parsed ?: currentMinutes) - 1).coerceIn(1, 180)
                            inputText = next.toString()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("−", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${parsed ?: "--"}",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = palette.gold,
                    )
                    Text(
                        text = "minutes",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            val next = ((parsed ?: currentMinutes) + 1).coerceIn(1, 180)
                            inputText = next.toString()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Clean rounded preset pills with haptic feedback
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                presets.forEach { preset ->
                    val selected = parsed == preset
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .background(
                                if (selected) palette.gold.copy(alpha = if (isDark) 0.22f else 0.18f)
                                else MaterialTheme.colorScheme.surfaceContainer,
                            )
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) palette.gold.copy(alpha = 0.80f)
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = RoundedCornerShape(100.dp),
                            )
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                inputText = preset.toString()
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "${preset}m",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                fontFeatureSettings = "tnum",
                            ),
                            color = if (selected) palette.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { raw ->
                    if (raw.length <= 3 && raw.all { it.isDigit() }) {
                        inputText = raw
                    }
                },
                label = { Text("Custom minutes (1–180)") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                isError = inputText.isNotEmpty() && !isValid,
                supportingText = if (inputText.isNotEmpty() && !isValid) {
                    { Text("Enter a number between 1 and 180") }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Cancel")
                }
                Button(
                    enabled = isValid,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        if (parsed != null) onConfirm(parsed)
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Save")
                }
            }
        }
    }
}
