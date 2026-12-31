package com.prayertimes.app.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.prayertimes.app.BuildConfig
import com.prayertimes.app.ui.theme.PrayerPalette
import com.prayertimes.app.update.AppUpdateChecker
import com.prayertimes.app.update.ReleaseInfo
import com.prayertimes.app.update.UpdateNotifier
import com.prayertimes.core.update.UpdateVersionPolicy
import kotlinx.coroutines.launch

@Composable
fun UpdateAvailableDialog(
    release: ReleaseInfo,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.25f
    val palette = PrayerPalette.forTheme(isDark)

    var isDownloading by remember(release.versionName) { mutableStateOf(false) }
    var isDownloaded by remember(release.versionName) { mutableStateOf(false) }
    var downloadProgress by remember(release.versionName) { mutableIntStateOf(0) }
    var statusMessage by remember(release.versionName) { mutableStateOf<String?>(null) }
    var isError by remember(release.versionName) { mutableStateOf(false) }
    var awaitingInstallPermission by remember(release.versionName) { mutableStateOf(false) }

    LaunchedEffect(release.versionName) {
        val cached = AppUpdateChecker.findDownloadedApk(context, release) != null
        isDownloaded = cached
        if (cached) {
            isError = false
            statusMessage = "Downloaded — ready to install"
        }
    }

    fun startDownload() {
        if (isDownloading) return
        UpdateNotifier.cancelNotification(context)
        scope.launch {
            isDownloading = true
            isError = false
            downloadProgress = 0
            statusMessage = "Downloading v${release.versionName}…"
            val result = AppUpdateChecker.downloadAndInstall(
                context = context,
                release = release,
                onProgress = { pct ->
                    downloadProgress = pct
                    statusMessage = "Downloading v${release.versionName}… $pct%"
                },
            )
            result.fold(
                onSuccess = {
                    isDownloaded = true
                    isError = false
                    statusMessage = "Downloaded — ready to install"
                },
                onFailure = {
                    isDownloaded = AppUpdateChecker.findDownloadedApk(context, release) != null
                    isError = true
                    statusMessage = "Download failed: ${it.message}"
                },
            )
            isDownloading = false
        }
    }

    fun launchOrDownload() {
        if (isDownloading) return
        if (!AppUpdateChecker.canInstallPackages(context)) {
            awaitingInstallPermission = true
            isError = false
            statusMessage = "Allow installs from Prayer Companion — update will resume automatically."
            AppUpdateChecker.openInstallPermissionSettings(context)
            return
        }
        scope.launch {
            if (AppUpdateChecker.findDownloadedApk(context, release) != null) {
                isDownloaded = true
                isError = false
                UpdateNotifier.cancelNotification(context)
                val result = AppUpdateChecker.installDownloadedApk(context, release)
                result.fold(
                    onSuccess = {
                        isError = false
                        statusMessage = "Downloaded — ready to install"
                    },
                    onFailure = {
                        isDownloaded = false
                        isError = true
                        statusMessage = it.message ?: "Could not launch installer"
                    },
                )
            } else {
                isDownloaded = false
                startDownload()
            }
        }
    }

    // Re-check cached APK on resume (e.g. after canceling system installer) & auto-resume after permission grant
    DisposableEffect(lifecycleOwner, awaitingInstallPermission, release) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !isDownloading) {
                val resumeAfterPermission = awaitingInstallPermission && AppUpdateChecker.canInstallPackages(context)
                if (resumeAfterPermission) {
                    awaitingInstallPermission = false
                }
                scope.launch {
                    val cached = AppUpdateChecker.findDownloadedApk(context, release) != null
                    isDownloaded = cached
                    if (cached && !isError && !resumeAfterPermission) {
                        statusMessage = "Downloaded — ready to install"
                    }
                    if (resumeAfterPermission) {
                        if (cached) {
                            UpdateNotifier.cancelNotification(context)
                            val result = AppUpdateChecker.installDownloadedApk(context, release)
                            result.fold(
                                onSuccess = {
                                    isError = false
                                    statusMessage = "Downloaded — ready to install"
                                },
                                onFailure = {
                                    isDownloaded = false
                                    isError = true
                                    statusMessage = it.message ?: "Could not launch installer"
                                },
                            )
                        } else {
                            startDownload()
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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

    val sizeText = UpdateVersionPolicy.formatFileSize(release.apkSizeBytes)
    val subtitle = buildString {
        append("v${BuildConfig.VERSION_NAME} → v${release.versionName}")
        if (sizeText != null) {
            append(" · $sizeText")
        }
    }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(cardFill)
                .border(1.dp, cardRim, RoundedCornerShape(28.dp))
                .padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(palette.emerald.copy(alpha = if (isDark) 0.16f else 0.12f))
                    .border(1.dp, palette.emerald.copy(alpha = 0.40f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = palette.emerald,
                    modifier = Modifier.size(26.dp),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "UPDATE AVAILABLE",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                ),
                color = palette.gold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Prayer Companion v${release.versionName}",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (release.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "WHAT'S NEW",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                        color = palette.gold,
                    )
                    Text(
                        text = release.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            if (isDownloading) {
                Spacer(modifier = Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { downloadProgress / 100f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(100.dp)),
                    color = palette.emerald,
                    trackColor = palette.emerald.copy(alpha = 0.16f),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Downloading v${release.versionName}… $downloadProgress%",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            } else if (statusMessage != null) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = statusMessage.orEmpty(),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (isDownloaded && !isError) FontWeight.Medium else FontWeight.Normal,
                    ),
                    color = when {
                        isError -> MaterialTheme.colorScheme.error
                        isDownloaded -> palette.emerald
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    textAlign = TextAlign.Center,
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    enabled = !isDownloading,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Later")
                }
                Button(
                    enabled = !isDownloading,
                    onClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        launchOrDownload()
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    when {
                        isDownloading -> {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("$downloadProgress%")
                        }
                        isError -> Text("Retry")
                        isDownloaded -> Text("Install Now")
                        else -> Text("Update Now")
                    }
                }
            }
        }
    }
}
