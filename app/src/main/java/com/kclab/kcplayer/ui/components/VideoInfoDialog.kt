package com.kclab.kcplayer.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VideoInfoDialog(
    video: MediaItem,
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val dateFormatted = rememberDate(video.dateAdded)
    val sizeMb = rememberFileSize(video.sizeBytes)

    val rows = buildList {
        add("File Name" to video.fileName.ifBlank { video.title })
        add("Folder" to video.folderName)
        if (video.filePath.isNotBlank()) add("Path" to video.filePath)
        add("Resolution" to video.resolution.ifBlank { "Unknown" })
        add("Duration" to formatTime(video.durationMs))
        add("File Size" to sizeMb)
        add("Format" to video.format)
        add("MIME Type" to video.mimeType)
        add("Date Added" to dateFormatted)
        if (video.lastPositionMs > 0) add("Last Watched" to formatTime(video.lastPositionMs))
    }

    IosModalBottomSheet(
        onDismissRequest = onDismiss,
        scrollable = true,
        modifier = Modifier.testTag("video_info_dialog")
    ) {
        KCSheetHeader(
            title = "Media Information",
            onClose = onDismiss
        )

        Spacer(modifier = Modifier.height(12.dp))

        KCGroupedColumn {
            rows.forEachIndexed { idx, (label, value) ->
                InfoRow(
                    label = label,
                    value = value,
                    shape = KCShapes.groupedRowShape(idx, rows.size)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = onDismiss,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = kcColors.accent,
                    contentColor = kcColors.onAccent
                )
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    shape: androidx.compose.ui.graphics.Shape = KCShapes.GroupMiddle
) {
    val kcColors = KCTheme.colors
    androidx.compose.material3.Surface(
        shape = shape,
        color = kcColors.card,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = kcColors.muted,
                modifier = Modifier.width(108.dp)
            )
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = kcColors.text,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
fun rememberFileSize(bytes: Long): String = androidx.compose.runtime.remember(bytes) {
    formatFileSize(bytes)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0) return "Unknown"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024) {
        String.format(Locale.getDefault(), "%.2f GB", mb / 1024.0)
    } else {
        String.format(Locale.getDefault(), "%.1f MB", mb)
    }
}

@Composable
fun rememberDate(timeMs: Long): String = androidx.compose.runtime.remember(timeMs) {
    try {
        val sdf = SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault())
        sdf.format(Date(timeMs))
    } catch (_: Exception) {
        "Unknown"
    }
}
