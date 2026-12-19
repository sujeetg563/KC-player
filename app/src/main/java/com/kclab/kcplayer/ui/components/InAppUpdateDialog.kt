package com.kclab.kcplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.AppUpdateInfo
import com.kclab.kcplayer.BuildConfig
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.updater.InAppUpdateTransferState
import java.util.Locale

@Composable
fun InAppUpdateDialog(
    updateInfo: AppUpdateInfo,
    transferState: InAppUpdateTransferState,
    onStartDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstallNow: () -> Unit,
    onOpenInstallPermission: () -> Unit,
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val isDownloading = transferState is InAppUpdateTransferState.Downloading
    val isVerifying = transferState is InAppUpdateTransferState.Verifying

    IosAlertSheet(
        onDismissRequest = {
            if (!isDownloading && !isVerifying) {
                onDismiss()
            }
        },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Update Available",
                        color = kcColors.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp,
                        letterSpacing = (-0.3).sp
                    )
                    Surface(
                        shape = KCShapes.Pill,
                        color = kcColors.kcBrandBlue.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} → v${updateInfo.latestVersionName}",
                            color = kcColors.kcBrandBlue,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }
                val metaParts = buildList {
                    if (updateInfo.apkSizeBytes > 0L) add(formatUpdateBytes(updateInfo.apkSizeBytes))
                    if (updateInfo.matchedAbi.isNotBlank()) add(updateInfo.matchedAbi)
                    if (updateInfo.expectedSha256.isNotBlank()) add("SHA-256 Verified")
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        text = metaParts.joinToString(" • "),
                        color = kcColors.muted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (updateInfo.releaseNotes.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .background(kcColors.card2)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "What's New",
                            color = kcColors.text,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = updateInfo.releaseNotes,
                            color = kcColors.muted,
                            fontSize = 13.sp,
                            lineHeight = 18.sp
                        )
                    }
                }

                when (transferState) {
                    is InAppUpdateTransferState.Idle -> {
                        Text(
                            text = "Downloads and installs directly inside KC Player without leaving the app.",
                            color = kcColors.muted,
                            fontSize = 12.5.sp
                        )
                    }

                    is InAppUpdateTransferState.Downloading -> {
                        val pct = if (transferState.progress >= 0f) {
                            (transferState.progress * 100f).toInt().coerceIn(0, 100)
                        } else -1
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .background(kcColors.card2)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (pct >= 0) "Downloading update… $pct%" else "Downloading update…",
                                    color = kcColors.text,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                if (transferState.speedBytesPerSec > 0L) {
                                    Text(
                                        text = "${formatUpdateBytes(transferState.speedBytesPerSec)}/s",
                                        color = kcColors.kcBrandBlue,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            if (transferState.progress >= 0f) {
                                LinearProgressIndicator(
                                    progress = { transferState.progress.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(KCShapes.Pill),
                                    color = kcColors.kcBrandBlue,
                                    trackColor = kcColors.border
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(KCShapes.Pill),
                                    color = kcColors.kcBrandBlue,
                                    trackColor = kcColors.border
                                )
                            }
                            val sizeSummary = if (transferState.totalBytes > 0L) {
                                "${formatUpdateBytes(transferState.bytesDownloaded)} / ${formatUpdateBytes(transferState.totalBytes)}"
                            } else {
                                formatUpdateBytes(transferState.bytesDownloaded)
                            }
                            Text(
                                text = sizeSummary,
                                color = kcColors.muted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    is InAppUpdateTransferState.Verifying -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .background(kcColors.card2)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = kcColors.kcBrandBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Verifying APK signature & integrity…",
                                color = kcColors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is InAppUpdateTransferState.NeedsInstallPermission -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .background(kcColors.kcBrandBlue.copy(alpha = 0.10f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "One-time Permission Required",
                                color = kcColors.text,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Update downloaded! Enable \"Allow from this source\" for KC Player, then come back to install immediately.",
                                color = kcColors.muted,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    is InAppUpdateTransferState.ReadyToInstall -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .background(kcColors.kcBrandBlue.copy(alpha = 0.12f))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.CheckCircle,
                                contentDescription = "Update ready",
                                tint = kcColors.kcBrandBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (transferState.sha256Verified) {
                                    "APK verified (SHA-256 OK). Ready to install!"
                                } else {
                                    "APK downloaded and verified. Tap Install Now to update."
                                },
                                color = kcColors.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is InAppUpdateTransferState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .background(kcColors.iosRed.copy(alpha = 0.12f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = "Update Interrupted",
                                color = kcColors.iosRed,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = transferState.message,
                                color = kcColors.text,
                                fontSize = 12.5.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when (transferState) {
                is InAppUpdateTransferState.Idle,
                is InAppUpdateTransferState.Error -> {
                    Button(
                        onClick = onStartDownload,
                        modifier = Modifier.testTag("update_download_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = kcColors.kcBrandBlue,
                            contentColor = kcColors.onAccent
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Text(
                            text = if (transferState is InAppUpdateTransferState.Error) "Retry Update" else "Update Now",
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                is InAppUpdateTransferState.Downloading -> {
                    Button(
                        onClick = onCancelDownload,
                        modifier = Modifier.testTag("update_cancel_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = kcColors.card2,
                            contentColor = kcColors.text
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Text("Cancel", fontWeight = FontWeight.Bold)
                    }
                }

                is InAppUpdateTransferState.Verifying -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        shape = KCShapes.Pill
                    ) {
                        Text("Verifying…", fontWeight = FontWeight.Bold)
                    }
                }

                is InAppUpdateTransferState.NeedsInstallPermission -> {
                    Button(
                        onClick = onOpenInstallPermission,
                        modifier = Modifier.testTag("update_allow_permission_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = kcColors.kcBrandBlue,
                            contentColor = kcColors.onAccent
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Text("Allow & Install", fontWeight = FontWeight.ExtraBold)
                    }
                }

                is InAppUpdateTransferState.ReadyToInstall -> {
                    Button(
                        onClick = onInstallNow,
                        modifier = Modifier.testTag("update_install_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = kcColors.kcBrandBlue,
                            contentColor = kcColors.onAccent
                        ),
                        shape = KCShapes.Pill
                    ) {
                        Text("Install Now", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        },
        dismissButton = {
            if (!isDownloading && !isVerifying) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("update_later_button")
                ) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Text("Later", color = kcColors.muted)
                }
            }
        }
    )
}

private fun formatUpdateBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.US, "%.2f GB", gb)
}
