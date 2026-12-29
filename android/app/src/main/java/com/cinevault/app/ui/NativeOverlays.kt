package com.cinevault.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cinevault.app.BuildConfig
import com.cinevault.app.data.AppUpdateInfo

private val CvBg = Color(0xFF0E0B1A)
private val CvSurface = Color(0xFF17122B)
private val CvGold = Color(0xFFFFB800)
private val CvOrange = Color(0xFFFF8C42)
private val CvPurple = Color(0xFFA855F7)
private val CvText = Color(0xFFFFFFFF)
private val CvDim = Color(0xFFA39BBF)
private val CvBorder = Color(0x1FFFFFFF)

@Composable
fun UpdateAvailableDialog(
    info: AppUpdateInfo,
    isDownloading: Boolean,
    downloadProgress: Float,
    errorMessage: String?,
    onDownloadAndInstall: () -> Unit,
    onOpenReleasePage: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(dismissOnBackPress = !isDownloading, dismissOnClickOutside = !isDownloading)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CvGold.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = CvBg
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Brush.linearGradient(listOf(CvGold, CvOrange))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            tint = Color(0xFF08060F),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Update Available",
                            color = CvText,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val sizeMb = if (info.apkSizeBytes > 0) {
                            " • %.1f MB".format(info.apkSizeBytes / 1048576f)
                        } else ""
                        Text(
                            text = "v${info.currentVersion} → v${info.latestVersion}$sizeMb",
                            color = CvGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (!isDownloading) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CvDim)
                        }
                    }
                }

                if (info.releaseNotes.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(CvSurface)
                            .border(1.dp, CvBorder, RoundedCornerShape(14.dp))
                            .verticalScroll(rememberScrollState())
                            .padding(12.dp)
                    ) {
                        Text(
                            text = info.releaseNotes,
                            color = CvDim,
                            fontSize = 12.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = errorMessage,
                        color = Color(0xFFFF7B7B),
                        fontSize = 12.sp
                    )
                }

                if (isDownloading) {
                    Spacer(Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp)),
                        color = CvGold,
                        trackColor = Color.White.copy(alpha = 0.1f)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Downloading update… ${(downloadProgress * 100).toInt()}%",
                        color = CvDim,
                        fontSize = 12.sp
                    )
                } else {
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = if (info.downloadUrl.isNotBlank()) onDownloadAndInstall else onOpenReleasePage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CvGold,
                            contentColor = Color(0xFF08060F)
                        )
                    ) {
                        Text(
                            text = if (info.downloadUrl.isNotBlank()) "Update Now" else "View Release",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 15.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TextButton(onClick = onOpenReleasePage) {
                            Text("GitHub Release", color = CvDim, fontSize = 12.sp)
                        }
                        TextButton(onClick = onDismiss) {
                            Text("Later", color = CvDim, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AndroidSettingsDialog(
    updateInfo: AppUpdateInfo?,
    isCheckingUpdate: Boolean,
    updateMessage: String?,
    notificationsEnabled: Boolean,
    dailyReminderEnabled: Boolean,
    refreshRateMode: String,
    deviceMaxHz: Int,
    onCheckUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onOpenReleasesPage: () -> Unit,
    onToggleNotifications: (Boolean) -> Unit,
    onToggleDailyReminder: (Boolean) -> Unit,
    onSelectRefreshRate: (String) -> Unit,
    onClearCache: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CvBorder, RoundedCornerShape(24.dp)),
            shape = RoundedCornerShape(24.dp),
            color = CvBg
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Android Settings",
                            color = CvText,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "CineVault v${BuildConfig.VERSION_NAME} • Native Shell",
                            color = CvDim,
                            fontSize = 12.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = CvDim)
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 1. App Updates (right at the top)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CvSurface)
                        .border(1.dp, CvGold.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.SystemUpdate, null, tint = CvGold, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("App Updates", color = CvText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Spacer(Modifier.weight(1f))
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = CvGold
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    val statusText = when {
                        updateInfo?.isUpdateAvailable == true -> "New version v${updateInfo.latestVersion} is available!"
                        !updateMessage.isNullOrBlank() -> updateMessage
                        else -> "Installed: v${BuildConfig.VERSION_NAME}"
                    }
                    Text(
                        text = statusText,
                        color = if (updateInfo?.isUpdateAvailable == true) CvGold else CvDim,
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = if (updateInfo?.isUpdateAvailable == true) onOpenUpdateDialog else onCheckUpdate,
                            enabled = !isCheckingUpdate,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CvGold,
                                contentColor = Color(0xFF08060F)
                            )
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (updateInfo?.isUpdateAvailable == true) "Update" else "Check Now",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenReleasesPage,
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, CvBorder)
                        ) {
                            Text("Releases", color = CvText, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 2. Refresh Rate
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CvSurface)
                        .border(1.dp, CvBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, null, tint = CvPurple, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Refresh Rate", color = CvText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Display max detected: ${deviceMaxHz}Hz",
                        color = CvDim,
                        fontSize = 11.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val modes = listOf("auto" to "Auto", "90" to "90 Hz", "60" to "60 Hz")
                        modes.forEach { (key, label) ->
                            val selected = refreshRateMode == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) CvGold else Color.White.copy(alpha = 0.06f))
                                    .clickable { onSelectRefreshRate(key) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) Color(0xFF08060F) else CvText,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // 3. Notifications & Daily Reminder
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(CvSurface)
                        .border(1.dp, CvBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Notifications, null, tint = CvGold, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Notifications", color = CvText, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    }
                    Spacer(Modifier.height(8.dp))
                    ToggleRow(
                        title = "App & Update Alerts",
                        subtitle = "Notify on new releases and badges",
                        checked = notificationsEnabled,
                        onCheckedChange = onToggleNotifications
                    )
                    Spacer(Modifier.height(6.dp))
                    ToggleRow(
                        title = "Daily 8:30 PM Reminder",
                        subtitle = "Evening movie night nudge",
                        checked = dailyReminderEnabled,
                        onCheckedChange = onToggleDailyReminder
                    )
                }

                Spacer(Modifier.height(12.dp))

                // 4. Clear Cache
                OutlinedButton(
                    onClick = onClearCache,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CvBorder)
                ) {
                    Icon(Icons.Rounded.DeleteSweep, null, tint = CvDim, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Clear Web Cache (Keep Login & Data)", color = CvText, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = CvText, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = CvDim, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF08060F),
                checkedTrackColor = CvGold,
                uncheckedThumbColor = CvDim,
                uncheckedTrackColor = Color.White.copy(alpha = 0.08f)
            )
        )
    }
}
