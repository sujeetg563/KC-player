package com.kclab.kcplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.VideoChapterItem
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 3a. Compact Add Chapter Dialog (Opened by Tapping Left Seekbar Timestamp).
 * Pre-filled with current playback timestamp; saves immediately without interrupting playback.
 */
@Composable
fun GoToTimestampDialog(
    currentPositionMs: Long,
    durationMs: Long,
    accentColor: Color,
    onSeekToPosition: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    var timeInput by remember { mutableStateOf(formatTime(currentPositionMs)) }
    var errorHint by remember { mutableStateOf<String?>(null) }

    fun parseTimestampToMs(raw: String): Long? {
        val cleaned = raw.trim()
        if (cleaned.isEmpty()) return null
        val parts = cleaned.split(":").map { it.trim() }
        return when (parts.size) {
            1 -> parts[0].toLongOrNull()?.let { it * 1000L }
            2 -> {
                val m = parts[0].toLongOrNull() ?: return null
                val s = parts[1].toLongOrNull() ?: return null
                (m * 60L + s) * 1000L
            }
            3 -> {
                val h = parts[0].toLongOrNull() ?: return null
                val m = parts[1].toLongOrNull() ?: return null
                val s = parts[2].toLongOrNull() ?: return null
                (h * 3600L + m * 60L + s) * 1000L
            }
            else -> null
        }
    }

    IosAlertSheet(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Go to Timestamp",
                    color = sheetColors.textPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Surface(
                    shape = KCShapes.Pill,
                    color = accentColor.copy(alpha = 0.22f)
                ) {
                    Text(
                        text = "${formatTime(currentPositionMs)} / ${formatTime(durationMs)}",
                        color = accentColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = timeInput,
                    onValueChange = {
                        timeInput = it
                        errorHint = null
                    },
                    placeholder = { Text("MM:SS or HH:MM:SS (e.g. 04:30)", fontSize = 13.sp) },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("go_to_timestamp_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("-30s" to -30_000L, "-10s" to -10_000L, "+10s" to 10_000L, "+30s" to 30_000L).forEach { (label, delta) ->
                        Surface(
                            shape = KCShapes.Pill,
                            color = sheetColors.surfaceElevated,
                            border = BorderStroke(1.dp, sheetColors.divider),
                            modifier = Modifier
                                .weight(1f)
                                .clip(KCShapes.Pill)
                                .clickable {
                                    val base = parseTimestampToMs(timeInput) ?: currentPositionMs
                                    val maxDur = durationMs.coerceAtLeast(1L)
                                    val updated = (base + delta).coerceIn(0L, maxDur)
                                    timeInput = formatTime(updated)
                                    errorHint = null
                                }
                        ) {
                            Text(
                                text = label,
                                color = sheetColors.textPrimary,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }
                }
                errorHint?.let { msg ->
                    Text(
                        text = msg,
                        color = Color(0xFFFF6B6B),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val targetMs = parseTimestampToMs(timeInput)
                    if (targetMs != null) {
                        val clamped = if (durationMs > 0L) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
                        onSeekToPosition(clamped)
                        onDismiss()
                    } else {
                        errorHint = "Enter valid time (MM:SS or HH:MM:SS)"
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = KCShapes.Pill,
                modifier = Modifier.testTag("go_to_timestamp_confirm")
            ) {
                Text("Go", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = sheetColors.textSecondary, maxLines = 1)
            }
        }
    )
}

@Composable
fun QuickAddChapterDialog(
    currentPositionMs: Long,
    nextChapterNumber: Int,
    accentColor: Color,
    onSaveBulkChaptersText: ((String) -> Unit)? = null,
    onSaveChapter: (title: String, positionMs: Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    var manualChaptersText by remember {
        mutableStateOf("${formatTime(currentPositionMs)} Part $nextChapterNumber")
    }

    IosAlertSheet(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Add Chapters",
                    color = sheetColors.textPrimary,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp
                )
                Surface(
                    shape = KCShapes.Pill,
                    color = Color(0xFF30D158).copy(alpha = 0.2f)
                ) {
                    Text(
                        text = formatTime(currentPositionMs),
                        color = Color(0xFF30D158),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Add Chapter Manually (Timestamps & Titles):",
                    color = sheetColors.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = manualChaptersText,
                    onValueChange = { manualChaptersText = it },
                    placeholder = { Text("20:30 Introduction , 35:10 Main Topic", fontSize = 12.5.sp) },
                    minLines = 2,
                    maxLines = 4,
                    shape = KCShapes.TextField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_chapter_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = manualChaptersText.trim()
                    if (clean.isNotBlank()) {
                        if (onSaveBulkChaptersText != null && clean.contains(":")) {
                            onSaveBulkChaptersText(clean)
                        } else {
                            onSaveChapter(clean, currentPositionMs)
                        }
                    } else {
                        onSaveChapter("Part $nextChapterNumber", currentPositionMs)
                    }
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                shape = KCShapes.Pill,
                modifier = Modifier.testTag("quick_add_chapter_save")
            ) {
                Text("Save", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = sheetColors.textSecondary, maxLines = 1)
            }
        }
    )
}

/**
 * 3b. Chapters List Sheet (Opened by Tapping Right Seekbar Duration Timestamp).
 * Opens from the right side on landscape devices and from the bottom on portrait devices.
 */
@Composable
fun ChaptersListBottomSheet(
    visible: Boolean,
    isLandscape: Boolean = false,
    videoTitle: String,
    currentPositionMs: Long,
    chapters: List<VideoChapterItem>,
    loopingChapterId: String?,
    accentColor: Color,
    onSeekToChapter: (Long) -> Unit,
    onAddCurrentChapter: () -> Unit,
    onEditChapter: (chapterId: String, newTitle: String) -> Unit,
    onDeleteChapter: (chapterId: String) -> Unit,
    onToggleChapterLoop: (chapterId: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    var editingChapter by remember { mutableStateOf<VideoChapterItem?>(null) }
    var editTitleInput by remember { mutableStateOf("") }
    val translucentSurface = sheetColors.surface.copy(alpha = 0.86f)
    val translucentCard = sheetColors.surfaceElevated.copy(alpha = 0.72f)

    AdaptivePlayerSheet(
        visible = visible,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.50f,
        testTag = "chapters_list_bottom_sheet",
        sheetColor = translucentSurface,
        borderColor = sheetColors.divider.copy(alpha = 0.60f),
        contentColor = sheetColors.textPrimary
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Chapters (${chapters.size})",
                    color = sheetColors.textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
                Text(
                    text = videoTitle,
                    color = sheetColors.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = KCShapes.Pill,
                color = accentColor,
                modifier = Modifier
                    .clip(KCShapes.Pill)
                    .clickable(onClick = onAddCurrentChapter)
                    .testTag("chapters_sheet_add_btn")
            ) {
                Text(
                    text = "+ Add Chapter",
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (chapters.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = KCShapes.Card,
                    color = translucentCard,
                    border = BorderStroke(1.dp, sheetColors.divider.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                ) {
                    Text(
                        text = "No chapters yet. Tap + Add Chapter above to add chapters manually.",
                        color = sheetColors.textSecondary,
                        fontSize = 12.5.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chapters.forEachIndexed { idx, chapter ->
                    val isLoopingThis = loopingChapterId == chapter.id
                    val isActive = currentPositionMs >= chapter.positionMs &&
                        (idx == chapters.lastIndex || currentPositionMs < chapters[idx + 1].positionMs)
                    Surface(
                        shape = KCShapes.Card,
                        color = if (isActive) accentColor.copy(alpha = 0.22f) else translucentCard,
                        border = if (isLoopingThis) BorderStroke(1.dp, Color(0xFF30D158)) else BorderStroke(1.dp, sheetColors.divider.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable { onSeekToChapter(chapter.positionMs) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(26.dp)
                                        .clip(KCShapes.Pill)
                                        .background(Color(0xFF30D158))
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = chapter.title,
                                        color = sheetColors.textPrimary,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subtitleMeta = buildString {
                                        append(formatTime(chapter.positionMs))
                                        if (chapter.isEmbedded) append(" • Embedded")
                                        if (isLoopingThis) append(" • Looping")
                                    }
                                    Text(
                                        text = subtitleMeta,
                                        color = if (isLoopingThis) Color(0xFF30D158) else sheetColors.textSecondary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { onToggleChapterLoop(chapter.id) },
                                    modifier = Modifier
                                        .size(38.dp)
                                        .testTag("chapter_loop_toggle_$idx")
                                ) {
                                    Icon(
                                        imageVector = AppIcons.RepeatOne,
                                        contentDescription = "Loop Chapter",
                                        tint = if (isLoopingThis) Color(0xFF30D158) else sheetColors.textSecondary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                if (!chapter.isEmbedded) {
                                    IconButton(
                                        onClick = {
                                            editingChapter = chapter
                                            editTitleInput = chapter.title
                                        },
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("chapter_edit_btn_$idx")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Edit,
                                            contentDescription = "Edit Chapter",
                                            tint = sheetColors.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteChapter(chapter.id) },
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("chapter_delete_btn_$idx")
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Delete,
                                            contentDescription = "Delete Chapter",
                                            tint = Color(0xFFFF6B6B),
                                            modifier = Modifier.size(18.dp)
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

    editingChapter?.let { target ->
        IosAlertSheet(
            onDismissRequest = { editingChapter = null },
            title = {
                Text("Edit Chapter", color = sheetColors.textPrimary, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp)
            },
            text = {
                OutlinedTextField(
                    value = editTitleInput,
                    onValueChange = { editTitleInput = it },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditChapter(target.id, editTitleInput)
                        editingChapter = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = KCShapes.Pill
                ) {
                    Text("Save", color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingChapter = null }) {
                    Text("Cancel", color = sheetColors.textSecondary, maxLines = 1)
                }
            }
        )
    }
}

/**
 * 4. Long-Press Custom Width & Height Resize Control (using + and - buttons for Width and Height, no square area).
 * Hides all player HUD controls/shortcuts while active so live Width & Height scaling stays crystal clear.
 */
@Composable
fun InteractiveCornerResizeOverlay(
    visible: Boolean,
    playbackState: PlaybackState,
    accentColor: Color,
    onScaleChanged: (scaleX: Float, scaleY: Float, zoom: Float) -> Unit,
    onSelectAspectRatio: (AspectRatioMode) -> Unit,
    onReset: () -> Unit,
    onDone: () -> Unit
) {
    if (!visible) return
    val sheetColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val enhancer = playbackState.videoEnhancer
    val haptic = LocalHapticFeedback.current
    var liveScaleX by remember(enhancer.scaleXFactor) { mutableFloatStateOf(enhancer.scaleXFactor) }
    var liveScaleY by remember(enhancer.scaleYFactor) { mutableFloatStateOf(enhancer.scaleYFactor) }
    var liveZoom by remember(enhancer.zoomScale) { mutableFloatStateOf(enhancer.zoomScale) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(onTap = { onDone() })
            }
            .testTag("interactive_corner_resize_overlay"),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            shape = KCShapes.Card,
            color = Color.Black.copy(alpha = 0.62f),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
            shadowElevation = 8.dp,
            modifier = Modifier
                .padding(end = 16.dp)
                .width(256.dp)
                .clip(KCShapes.Card)
                .pointerInput(Unit) {
                    detectTapGestures(onTap = { /* consume tap inside card */ })
                }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Custom Video Size",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // Width (-) and (+) Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Width",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(52.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    liveScaleX = (liveScaleX - 0.05f).coerceIn(0.50f, 2.50f)
                                    onScaleChanged(liveScaleX, liveScaleY, liveZoom)
                                }
                                .testTag("resize_width_minus_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("−", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Text(
                            text = "${(liveScaleX * 100).roundToInt()}%",
                            color = accentColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(50.dp)
                        )
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, accentColor),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    liveScaleX = (liveScaleX + 0.05f).coerceIn(0.50f, 2.50f)
                                    onScaleChanged(liveScaleX, liveScaleY, liveZoom)
                                }
                                .testTag("resize_width_plus_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                // Height (-) and (+) Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Height",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.width(52.dp)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    liveScaleY = (liveScaleY - 0.05f).coerceIn(0.50f, 2.50f)
                                    onScaleChanged(liveScaleX, liveScaleY, liveZoom)
                                }
                                .testTag("resize_height_minus_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("−", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                        Text(
                            text = "${(liveScaleY * 100).roundToInt()}%",
                            color = accentColor,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(50.dp)
                        )
                        Surface(
                            shape = CircleShape,
                            color = accentColor.copy(alpha = 0.28f),
                            border = BorderStroke(1.dp, accentColor),
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    liveScaleY = (liveScaleY + 0.05f).coerceIn(0.50f, 2.50f)
                                    onScaleChanged(liveScaleX, liveScaleY, liveZoom)
                                }
                                .testTag("resize_height_plus_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                }

                // Reset & Done Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = Color(0x40FF453A),
                        modifier = Modifier
                            .weight(1f)
                            .clip(KCShapes.Pill)
                            .clickable {
                                liveScaleX = 1f; liveScaleY = 1f; liveZoom = 1f
                                onReset()
                            }
                            .testTag("resize_reset_button")
                    ) {
                        Text(
                            text = "Reset",
                            color = Color(0xFFFF6B6B),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }

                    Surface(
                        shape = KCShapes.Pill,
                        color = accentColor,
                        modifier = Modifier
                            .weight(1f)
                            .clip(KCShapes.Pill)
                            .clickable(onClick = onDone)
                            .testTag("resize_done_button")
                    ) {
                        Text(
                            text = "Done",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 5. Bottom Slide-to-Unlock Touch Lock Mode Overlay.
 * When locked, tapping reveals ONLY:
 * - Video Title at the top
 * - Non-interactive read-only progress bar with split left/right timestamps at the bottom
 * - Pill-shaped horizontal drag slider `[ 🔒 ] SLIDE TO UNLOCK` centered below the seekbar (auto-hides after 3s).
 */
@Composable
fun BottomSlideToUnlockOverlay(
    visible: Boolean,
    title: String,
    positionMs: Long,
    durationMs: Long,
    accentColor: Color,
    isLandscape: Boolean,
    onUnlock: () -> Unit,
    onInteraction: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val thumbSizeDp = 44.dp
    val thumbSizePx = with(density) { thumbSizeDp.toPx() }
    val trackPaddingPx = with(density) { 4.dp.toPx() }

    var trackWidthPx by remember { mutableFloatStateOf(600f) }
    val dragOffset = remember { Animatable(0f) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(220)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .testTag("touch_lock_overlay")
        ) {
            // Top Video Title ONLY
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Bottom Read-Only Progress Bar with Split Left/Right Timestamps + `[ 🔒 ] SLIDE TO UNLOCK` Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                        )
                    )
                    .navigationBarsPadding()
                    .padding(
                        horizontal = if (isLandscape) 32.dp else 20.dp,
                        vertical = if (isLandscape) 12.dp else 18.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Non-interactive read-only progress bar with split timestamps
                val safeDur = durationMs.coerceAtLeast(1L)
                val progress = (positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = formatTime(positionMs),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Canvas(
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                    ) {
                        val h = 3.5.dp.toPx()
                        val y = (size.height - h) / 2f
                        val r = h / 2f
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(0f, y),
                            size = Size(size.width, h),
                            cornerRadius = CornerRadius(r, r)
                        )
                        drawRoundRect(
                            color = accentColor,
                            topLeft = Offset(0f, y),
                            size = Size(size.width * progress, h),
                            cornerRadius = CornerRadius(r, r)
                        )
                    }
                    Text(
                        text = formatTime(durationMs),
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                // Pill-Shaped Horizontal Drag Slider `[ 🔒 ] SLIDE TO UNLOCK`
                val maxDragPx = (trackWidthPx - thumbSizePx - trackPaddingPx * 2f).coerceAtLeast(1f)
                val slideProgress = (dragOffset.value / maxDragPx).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .width(268.dp)
                        .height(52.dp)
                        .clip(KCShapes.Pill)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.22f), KCShapes.Pill)
                        .onSizeChanged { trackWidthPx = it.width.toFloat().coerceAtLeast(100f) }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    onInteraction()
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    onInteraction()
                                    val next = (dragOffset.value + dragAmount).coerceIn(0f, maxDragPx)
                                    scope.launch { dragOffset.snapTo(next) }
                                },
                                onDragEnd = {
                                    if (dragOffset.value >= maxDragPx * 0.78f) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        scope.launch {
                                            dragOffset.snapTo(0f)
                                            onUnlock()
                                        }
                                    } else {
                                        scope.launch {
                                            dragOffset.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dragOffset.animateTo(0f, tween(220, easing = FastOutSlowInEasing))
                                    }
                                }
                            )
                        }
                        .testTag("slide_to_unlock_bar"),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Text(
                        text = "SLIDE TO UNLOCK",
                        color = Color.White.copy(alpha = (0.85f * (1f - slideProgress * 1.15f)).coerceIn(0.08f, 0.85f)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.4.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 32.dp)
                    )

                    Surface(
                        shape = CircleShape,
                        color = accentColor,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .offset { IntOffset(dragOffset.value.roundToInt(), 0) }
                            .size(thumbSizeDp)
                            .testTag("unlock_screen_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = IosIcons.Lock,
                                contentDescription = "Slide to Unlock",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
