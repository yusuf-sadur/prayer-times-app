package com.prayertimes.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import android.view.HapticFeedbackConstants
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.prayertimes.app.ui.components.UpdateAvailableDialog
import com.prayertimes.app.ui.screens.HomeScreen
import com.prayertimes.app.ui.screens.QiblahScreen
import com.prayertimes.app.ui.screens.SettingsScreen
import com.prayertimes.app.ui.state.MainViewModel
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.app.ui.theme.PrayerTimesTheme
import com.prayertimes.app.update.UpdateNotifier

private enum class PhoneDestination(
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
) {
    HOME("Home", Icons.Outlined.Home, Icons.Filled.Home),
    QIBLAH("Qiblah", Icons.Outlined.Explore, Icons.Filled.Explore),
    SETTINGS("Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        MainViewModel.Factory(applicationContext, (application as PrayerApp).container)
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { /* Permission state reflected live in Settings */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // Request POST_NOTIFICATIONS gracefully on first launch (Android 13+)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        handleLaunchIntent(intent, checkSilentlyIfNotFromNotification = savedInstanceState == null)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            var destination by rememberSaveable { mutableStateOf(PhoneDestination.HOME) }

            BackHandler(enabled = destination != PhoneDestination.HOME) {
                destination = PhoneDestination.HOME
            }

            PrayerTimesTheme(themeMode = state.themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedContent(
                        targetState = destination,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "root_nav",
                        modifier = Modifier.fillMaxSize(),
                    ) { screen ->
                        when (screen) {
                            PhoneDestination.SETTINGS -> SettingsScreen(
                                state = state,
                                onBack = { destination = PhoneDestination.HOME },
                                onSelectCity = viewModel::selectCity,
                                onAutoDetectLocation = viewModel::detectAndSelectLocation,
                                onThemeModeChange = viewModel::setThemeMode,
                                onUse24HourChange = viewModel::setUse24Hour,
                                onTogglePrayer = viewModel::togglePrayerNotification,
                                onSoundUriChange = viewModel::setNotificationSoundUri,
                                onVibrateChange = viewModel::setNotificationVibrate,
                                onMirrorToWatchChange = viewModel::setNotificationMirrorToWatch,
                                onReminderEnabledChange = viewModel::setReminderEnabled,
                                onReminderMinutesChange = viewModel::setReminderMinutes,
                                onSyncNow = viewModel::syncAndVerifyNow,
                                initialAvailableRelease = state.availableUpdate,
                                onUpdateDiscovered = viewModel::onUpdateDiscoveredInSettings,
                                onUpdateUpToDate = viewModel::onUpdateUpToDateInSettings,
                            )
                            PhoneDestination.QIBLAH -> QiblahScreen(
                                selectedCity = state.city,
                                onBack = { destination = PhoneDestination.HOME },
                            )
                            PhoneDestination.HOME -> HomeScreen(
                                state = state,
                                onTogglePrayerNotification = viewModel::togglePrayerNotification,
                                onOpenQiblah = { destination = PhoneDestination.QIBLAH },
                                onOpenSettings = { destination = PhoneDestination.SETTINGS },
                                onDateAnchorRefresh = viewModel::refreshDateAnchor,
                            )
                        }
                    }

                    FloatingPrayerBottomBar(
                        current = destination,
                        onSelect = { destination = it },
                        hasUpdateBadge = state.availableUpdate != null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp, vertical = 12.dp),
                    )

                    val updateRelease = state.availableUpdate
                    if (state.showUpdateDialog && updateRelease != null) {
                        UpdateAvailableDialog(
                            release = updateRelease,
                            onDismiss = viewModel::dismissUpdateDialog,
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLaunchIntent(intent, checkSilentlyIfNotFromNotification = false)
    }

    private fun handleLaunchIntent(intent: Intent?, checkSilentlyIfNotFromNotification: Boolean) {
        val fromUpdateNotif = intent?.getBooleanExtra(UpdateNotifier.EXTRA_OPEN_UPDATE_PROMPT, false) == true
        if (fromUpdateNotif) {
            intent?.removeExtra(UpdateNotifier.EXTRA_OPEN_UPDATE_PROMPT)
            UpdateNotifier.cancelNotification(this)
            viewModel.checkForAppUpdate(forceShowPopup = true)
        } else if (checkSilentlyIfNotFromNotification) {
            viewModel.checkForAppUpdate(forceShowPopup = false)
        }
    }
}

@Composable
private fun FloatingPrayerBottomBar(
    current: PhoneDestination,
    onSelect: (PhoneDestination) -> Unit,
    hasUpdateBadge: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val view = LocalView.current
    val palette = PrayerPalette.forTheme(isDark)
    val barBrush = if (isDark) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(Color(0xEB151D1B), Color(0xF5090D0C)),
        )
    } else {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(Color(0xF7FFFFFF), Color(0xF2EEF3F1)),
        )
    }
    val rimBrush = if (isDark) {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(Color.White.copy(alpha = 0.30f), Color(0xFF34D399).copy(alpha = 0.18f)),
        )
    } else {
        androidx.compose.ui.graphics.Brush.verticalGradient(
            colors = listOf(Color.White, Color(0xFF0E7C5B).copy(alpha = 0.16f)),
        )
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (isDark) 20.dp else 12.dp,
                shape = RoundedCornerShape(100.dp),
                ambientColor = palette.emerald.copy(alpha = 0.26f),
                spotColor = Color.Black.copy(alpha = if (isDark) 0.70f else 0.18f),
            )
            .clip(RoundedCornerShape(100.dp))
            .background(barBrush)
            .border(1.dp, rimBrush, RoundedCornerShape(100.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PhoneDestination.entries.forEach { dest ->
            val selected = current == dest
            val bgColor by animateColorAsState(
                targetValue = if (selected) palette.gold.copy(alpha = if (isDark) 0.18f else 0.14f) else Color.Transparent,
                animationSpec = tween(200),
                label = "nav_bg",
            )
            val contentColor by animateColorAsState(
                targetValue = if (selected) palette.gold else MaterialTheme.colorScheme.onSurfaceVariant,
                animationSpec = tween(200),
                label = "nav_fg",
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(100.dp))
                    .background(bgColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            if (!selected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                onSelect(dest)
                            }
                        },
                    )
                    .padding(vertical = 7.dp, horizontal = 8.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (selected) dest.selectedIcon else dest.icon,
                        contentDescription = dest.label,
                        tint = contentColor,
                        modifier = Modifier.size(21.dp),
                    )
                    if (hasUpdateBadge && dest == PhoneDestination.SETTINGS) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 3.dp, y = (-2).dp)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(palette.gold),
                        )
                    }
                }
                Text(
                    text = dest.label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.sp,
                        letterSpacing = 0.2.sp,
                    ),
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}
