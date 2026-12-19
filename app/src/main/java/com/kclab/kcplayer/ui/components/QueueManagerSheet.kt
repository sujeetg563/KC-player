package com.kclab.kcplayer.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.kcResponsiveIconSize

@Composable
fun QueueManagerSheet(
    activeQueue: List<QueueItem>,
    currentPlayingItemId: String?,
    allVideos: List<MediaItem> = emptyList(),
    onDismiss: () -> Unit,
    onPlayItem: (QueueItem) -> Unit,
    onRemoveItem: (String) -> Unit,
    onMoveItem: (fromIndex: Int, toIndex: Int) -> Unit,
    onClearQueue: () -> Unit,
    onOpenSaveQueueDialog: () -> Unit
) {
    val kcColors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()

    IosModalBottomSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        applyBottomInsetPadding = false,
        modifier = Modifier.testTag("queue_manager_sheet")
    ) {
        val sheetInsets = LocalSheetWindowInsets.current
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            KCSheetHeader(
                title = "Playback Queue",
                onClose = onDismiss
            )

            Text(
                text = "${activeQueue.size} items queued",
                color = kcColors.muted,
                fontSize = 13.sp,
                fontWeight = FontWeight.Normal,
                modifier = Modifier.padding(start = KCSpacing.Xs, bottom = KCSpacing.Md)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KCSpacing.Md)
            ) {
                Button(
                    onClick = onOpenSaveQueueDialog,
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = kcColors.accent,
                        contentColor = kcColors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = KCSpacing.MinTouchTarget)
                        .testTag("save_queue_snapshot_button")
                ) {
                    Icon(
                        imageVector = AppIcons.Save,
                        contentDescription = "Save",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(KCSpacing.Sm))
                    Text("Save Queue", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onClearQueue,
                    enabled = activeQueue.isNotEmpty(),
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = kcColors.card,
                        contentColor = kcColors.text
                    ),
                    modifier = Modifier
                        .heightIn(min = KCSpacing.MinTouchTarget)
                        .testTag("clear_queue_button")
                ) {
                    Icon(
                        imageVector = AppIcons.ClearAll,
                        contentDescription = "Clear",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(KCSpacing.Xs))
                    Text("Clear", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(KCSpacing.Lg))

            if (activeQueue.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 112.dp)
                        .padding(bottom = KCSpacing.Xl + sheetInsets.bottom),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Queue is empty.\nTap any track or video to enqueue.",
                        color = kcColors.muted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                    contentPadding = PaddingValues(bottom = KCSpacing.Xl + sheetInsets.bottom),
                    verticalArrangement = Arrangement.spacedBy(KCSpacing.Sm)
                ) {
                    itemsIndexed(activeQueue, key = { _, item -> item.id }) { index, item ->
                        val isCurrent = item.id == currentPlayingItemId
                        val isVideo = item.mediaType == MediaType.VIDEO
                        val matchedMedia = remember(item.mediaId, allVideos) {
                            if (isVideo) allVideos.firstOrNull { it.id == item.mediaId } else null
                        }

                        Surface(
                            color = if (isCurrent) kcColors.accent.copy(alpha = 0.12f) else kcColors.card,
                            shape = RoundedCornerShape(12.dp),
                            border = if (isCurrent) BorderStroke(1.dp, kcColors.accent.copy(alpha = 0.45f)) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = KCSpacing.MinRowHeight)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onPlayItem(item) }
                                .testTag("queue_item_${item.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(
                                        start = if (isVideo) 8.dp else KCSpacing.Lg,
                                        end = KCSpacing.Xs,
                                        top = KCSpacing.Sm,
                                        bottom = KCSpacing.Sm
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isVideo) {
                                    val parsedUri = remember(item.uri) { Uri.parse(item.uri) }
                                    val parsedMediaId = remember(item.mediaId) { item.mediaId.substringAfterLast("_").toLongOrNull() ?: 0L }
                                    val progressPct = matchedMedia?.progressPercent ?: 0f
                                    Box(
                                        modifier = Modifier
                                            .width(104.dp)
                                            .height(60.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(kcColors.card2),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        VideoThumbnail(
                                            uri = parsedUri,
                                            mediaId = parsedMediaId,
                                            filePath = matchedMedia?.filePath ?: "",
                                            customThumbnailUri = item.artworkUri,
                                            lastModified = matchedMedia?.dateModified ?: 0L,
                                            fileSize = matchedMedia?.sizeBytes ?: 0L,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (item.durationMs > 0L) {
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = Color.Black.copy(alpha = 0.78f),
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(4.dp)
                                            ) {
                                                Text(
                                                    text = formatTime(item.durationMs),
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        if (progressPct > 0.05f && matchedMedia?.isWatched != true) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomCenter)
                                                    .fillMaxWidth()
                                                    .height(2.5.dp)
                                                    .background(Color.White.copy(alpha = 0.24f))
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth(progressPct.coerceIn(0f, 1f))
                                                        .fillMaxHeight()
                                                        .background(kcColors.accent)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Icon(
                                        imageVector = AppIcons.MusicNote,
                                        contentDescription = item.mediaType.name,
                                        tint = if (isCurrent) kcColors.accent else kcColors.text,
                                        modifier = Modifier.size(iconSize)
                                    )
                                }

                                Spacer(modifier = Modifier.width(if (isVideo) 10.dp else KCSpacing.Md))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        fontSize = 14.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isCurrent) kcColors.accent else kcColors.text
                                    )
                                    val sizeLabel = remember(matchedMedia?.sizeBytes) {
                                        val b = matchedMedia?.sizeBytes ?: 0L
                                        if (b > 0L) formatFileSize(b) else ""
                                    }
                                    val meta = remember(item.artistOrResolution, item.format, sizeLabel, isVideo, matchedMedia?.resolution) {
                                        if (isVideo) {
                                            val res = (matchedMedia?.resolution?.takeIf { it.isNotBlank() } ?: item.artistOrResolution)
                                                .takeIf { it.isNotBlank() && !it.equals("Video", ignoreCase = true) }
                                            val fmt = item.format.takeIf { it.isNotBlank() && !it.equals("VIDEO", ignoreCase = true) }
                                            listOfNotNull(res, sizeLabel.takeIf { it.isNotBlank() }, fmt)
                                                .joinToString(" • ")
                                                .ifBlank { item.format }
                                        } else {
                                            "${item.artistOrResolution} • ${item.format}"
                                        }
                                    }
                                    Text(
                                        text = meta,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = kcColors.muted
                                    )
                                }

                                IconButton(
                                    onClick = { onMoveItem(index, index - 1) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowUpward,
                                        contentDescription = "Move Up",
                                        tint = if (index > 0) kcColors.text else kcColors.muted.copy(alpha = 0.25f),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onMoveItem(index, index + 1) },
                                    enabled = index < activeQueue.size - 1,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowDownward,
                                        contentDescription = "Move Down",
                                        tint = if (index < activeQueue.size - 1) kcColors.text else kcColors.muted.copy(alpha = 0.25f),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }

                                IconButton(
                                    onClick = { onRemoveItem(item.id) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Delete,
                                        contentDescription = "Remove",
                                        tint = kcColors.muted,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

        }
    }
}
