package com.kclab.kcplayer.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.PlaybackRepeatMode
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.data.model.VideoColorRange
import com.kclab.kcplayer.data.model.VideoColorSpace
import com.kclab.kcplayer.data.model.VideoEnhancerPreset
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.components.IosIcons
import com.kclab.kcplayer.ui.components.VideoThumbnail
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun VideoChaptersDialog(
    context: Context,
    viewModel: KCPlayerViewModel,
    videoId: String,
    videoTitle: String,
    currentPositionMs: Long,
    durationMs: Long,
    chapters: List<com.kclab.kcplayer.VideoChapterItem>,
    onSeekToChapter: (Long) -> Unit,
    onAddChapter: (String, Long) -> Unit,
    onRemoveChapter: (String) -> Unit,
    onAutoSplitChapters: () -> Unit,
    onDismiss: () -> Unit
) {
    var chapterTitleInput by remember { mutableStateOf("") }
    var bulkChaptersText by remember { mutableStateOf("") }
    var chapterFeedbackText by remember { mutableStateOf<String?>(null) }
    val blueAccent = Color.White
    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = AppIcons.BookmarkAdd,
                        contentDescription = null,
                        tint = Color.White
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Video Chapters",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = videoTitle,
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = KCShapes.Card,
                    color = com.kclab.kcplayer.ui.theme.KCDarkSurface
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Add Chapter at ${formatTime(currentPositionMs)}",
                            color = blueAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = chapterTitleInput,
                            onValueChange = { chapterTitleInput = it },
                            placeholder = { Text("Chapter title (e.g. Intro, Scene 2)", fontSize = 11.5.sp) },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_chapter_title_input")
                        )
                        Button(
                            onClick = {
                                val title = chapterTitleInput.trim().ifBlank { "Chapter ${chapters.size + 1}" }
                                onAddChapter(title, currentPositionMs)
                                chapterTitleInput = ""
                                chapterFeedbackText = "Saved \"$title\" at ${formatTime(currentPositionMs)}"
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = KCShapes.Pill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add & Save Permanently", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Surface(
                    shape = KCShapes.Card,
                    color = com.kclab.kcplayer.ui.theme.KCDarkSurface
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Smart Timestamp Text Parser",
                            color = blueAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Paste timestamps & titles (e.g. 00:00 Intro, 05:30 Highlights, 12:45 Ending)",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 11.sp
                        )
                        androidx.compose.material3.OutlinedTextField(
                            value = bulkChaptersText,
                            onValueChange = { bulkChaptersText = it },
                            placeholder = {
                                Text(
                                    "00:00 Intro, 05:30 Highlights, 12:45 Ending",
                                    fontSize = 11.sp
                                )
                            },
                            minLines = 2,
                            maxLines = 4,
                            shape = KCShapes.TextField,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("player_chapter_bulk_input")
                        )
                        Button(
                            onClick = {
                                if (videoId.isNotBlank() && bulkChaptersText.isNotBlank()) {
                                    val count = viewModel.parseAndAddChaptersFromText(videoId, bulkChaptersText)
                                    if (count > 0) {
                                        chapterFeedbackText = "Detected & saved $count chapters"
                                        bulkChaptersText = ""
                                    } else {
                                        chapterFeedbackText = "No valid timestamps found"
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                            shape = KCShapes.Pill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Detect & Save Chapters", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (chapterFeedbackText != null) {
                            Text(
                                text = chapterFeedbackText.orEmpty(),
                                color = blueAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (chapters.isEmpty()) {
                    Text(
                        text = "No chapters added yet. Add one at the current position or paste timestamps above.",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                } else {
                    chapters.forEachIndexed { idx, ch ->
                        Surface(
                            shape = KCShapes.Card,
                            color = com.kclab.kcplayer.ui.theme.KCDarkSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable { onSeekToChapter(ch.positionMs) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${idx + 1}. ${ch.title}",
                                        color = com.kclab.kcplayer.ui.theme.KCDarkText,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        text = "Jump to ${formatTime(ch.positionMs)}",
                                        color = com.kclab.kcplayer.ui.theme.KCDarkMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveChapter(ch.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Delete,
                                        contentDescription = "Delete Chapter",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
                shape = KCShapes.Pill
            ) {
                Text("Close", color = Color.Black, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun VideoPlayerTopBar(
    title: String,
    isLandscape: Boolean,
    showTitle: Boolean = true,
    isEnhancerActive: Boolean = false,
    accentColor: Color = com.kclab.kcplayer.ui.theme.BrandOrange,
    onOpenEnhancer: () -> Unit = {},
    onOpenVideoQueue: () -> Unit,
    onOpenQuickSettings: () -> Unit,
    onBack: () -> Unit
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 0.dp else 2.dp, vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onBack()
            },
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .testTag("video_back_button")
        ) {
            Icon(
                imageVector = AppIcons.Back,
                contentDescription = "Back",
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        if (showTitle) {
            Text(
                text = title,
                fontSize = if (isLandscape) 15.5.sp else 16.sp,
                lineHeight = 20.sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.25).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .testTag("video_title_text")
            )
        } else {
            Spacer(modifier = Modifier.weight(1f))
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(0.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onOpenEnhancer()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("video_enhancer_button")
            ) {
                Icon(
                    imageVector = AppIcons.PlayerEnhancer,
                    contentDescription = "Video Enhancer",
                    tint = if (isEnhancerActive) accentColor else Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onOpenVideoQueue()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("topbar_queue_button")
            ) {
                Icon(
                    imageVector = IosIcons.Queue,
                    contentDescription = "Playlist Queue",
                    tint = Color.White,
                    modifier = Modifier.size(23.dp)
                )
            }

            IconButton(
                onClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onOpenQuickSettings()
                },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .testTag("video_more_button")
            ) {
                Icon(
                    imageVector = AppIcons.MoreVert,
                    contentDescription = "Quick Settings",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
internal fun LockedOverlayBadge(onUnlock: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onUnlock()
            }
            .testTag("unlock_screen_button")
    ) {
        Icon(
            imageVector = IosIcons.LockFill,
            contentDescription = "Unlock Screen",
            tint = Color.White,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
internal fun VideoPlayerUtilityRow(
    playbackState: PlaybackState,
    accentBlue: Color,
    isLandscape: Boolean,
    onSubtitleClick: () -> Unit,
    onAudioTrackClick: () -> Unit,
    onBackgroundAudioClick: () -> Unit,
    onSpeedClick: () -> Unit,
    onPipClick: () -> Unit,
    onLoopClick: () -> Unit,
    onEqualizerClick: () -> Unit,
    onSyncClick: () -> Unit
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val subActive = playbackState.subtitleConfig.isEnabled
    val speedActive = kotlin.math.abs(playbackState.playbackSpeed - 1.0f) > 0.04f
    val loopActive = playbackState.repeatMode != PlaybackRepeatMode.OFF
    val syncActive = playbackState.subtitleConfig.delayMs != 0L
    val loopIcon = if (playbackState.repeatMode == PlaybackRepeatMode.ONE) {
        AppIcons.RepeatOne
    } else {
        AppIcons.Repeat
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(
                horizontal = if (isLandscape) 20.dp else 14.dp,
                vertical = if (isLandscape) 4.dp else 6.dp
            )
            .testTag("video_utility_row"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        VideoShortcutIconButton(
            icon = IosIcons.Subtitles,
            contentDescription = "Subtitles",
            isActive = subActive,
            accentBlue = accentBlue,
            testTag = "subtitle_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onSubtitleClick()
            }
        )

        VideoShortcutIconButton(
            icon = IosIcons.AudioTrack,
            contentDescription = "Audio Track",
            isActive = false,
            accentBlue = accentBlue,
            testTag = "audio_tracks_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onAudioTrackClick()
            }
        )

        VideoShortcutIconButton(
            icon = IosIcons.Headphones,
            contentDescription = "Background Audio",
            isActive = false,
            accentBlue = accentBlue,
            testTag = "video_background_play_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onBackgroundAudioClick()
            }
        )

        VideoShortcutIconButton(
            icon = IosIcons.Speed,
            contentDescription = "Playback Speed",
            isActive = speedActive,
            accentBlue = accentBlue,
            testTag = "speed_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onSpeedClick()
            }
        )

        VideoShortcutIconButton(
            icon = IosIcons.Pip,
            contentDescription = "Picture in Picture",
            isActive = false,
            accentBlue = accentBlue,
            testTag = "pip_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onPipClick()
            }
        )

        VideoShortcutIconButton(
            icon = loopIcon,
            contentDescription = "Loop Repeat",
            isActive = loopActive,
            accentBlue = accentBlue,
            testTag = "video_repeat_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onLoopClick()
            }
        )

        VideoShortcutIconButton(
            icon = IosIcons.Equalizer,
            contentDescription = "Equalizer",
            isActive = playbackState.equalizerEnabled,
            accentBlue = accentBlue,
            testTag = "eq_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onEqualizerClick()
            }
        )

        VideoShortcutIconButton(
            icon = AppIcons.Timer,
            contentDescription = "Subtitle Timing Sync",
            isActive = syncActive,
            accentBlue = accentBlue,
            testTag = "subtitle_sync_button",
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onSyncClick()
            }
        )
    }
}

@Composable
internal fun VideoShortcutIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean,
    accentBlue: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) accentBlue else Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun VideoPlayerSeekSection(
    playbackState: PlaybackState,
    accentColor: Color,
    isLandscape: Boolean = false,
    isDraggingSlider: Boolean,
    sliderDragFraction: Float,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit
) {
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val showHours = playbackState.durationMs >= 3_600_000L
    val currentFraction = if (isDraggingSlider) {
        sliderDragFraction.coerceIn(0f, 1f)
    } else {
        (playbackState.positionMs.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }
    val displayedPositionMs = if (isDraggingSlider) {
        (sliderDragFraction.toDouble().coerceIn(0.0, 1.0) * duration.toDouble()).toLong().coerceIn(0L, duration)
    } else {
        playbackState.positionMs.coerceAtLeast(0L)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTime(displayedPositionMs, forceHours = showHours),
                color = Color.White,
                fontSize = if (isLandscape) 12.sp else 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = " / ${formatTime(playbackState.durationMs, forceHours = showHours)}",
                color = Color.White.copy(alpha = 0.68f),
                fontSize = if (isLandscape) 12.sp else 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Spacer(modifier = Modifier.height(2.dp))

        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
            value = currentFraction,
            onValueChange = onSliderChange,
            onValueChangeFinished = onSliderChangeFinished,
            valueRange = 0f..1f,
            accentColor = accentColor,
            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
            compact = true,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isLandscape) 22.dp else 26.dp)
                .testTag("video_progress_slider")
        )
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun VideoPlayerTransportRow(
    playbackState: PlaybackState,
    accentBlue: Color,
    isLandscape: Boolean,
    rotationModeIndex: Int = 0,
    onPlayPause: () -> Unit,
    onLockScreen: () -> Unit = {},
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onToggleRotation: () -> Unit,
    onResizeVideo: () -> Unit,
    onLongPressResizeVideo: () -> Unit = {}
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val aspectLabel = when (playbackState.aspectRatioMode) {
        AspectRatioMode.FIT -> "Fit"
        AspectRatioMode.FILL -> "Fill"
        AspectRatioMode.STRETCH -> "Stretch"
        AspectRatioMode.SIXTEEN_NINE -> "16:9"
        AspectRatioMode.FOUR_THREE -> "4:3"
        AspectRatioMode.ORIGINAL -> "Orig"
    }
    val secondaryBtnSize = 48.dp
    val playBtnSize = if (isLandscape) 50.dp else 52.dp
    val iconSize = 23.dp
    val skipIconSize = 26.dp
    val playIconSize = if (isLandscape) 31.dp else 34.dp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = if (isLandscape) 24.dp else 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val isRotationLocked = rotationModeIndex != 0
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(secondaryBtnSize)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    onToggleRotation()
                }
                .testTag("rotate_screen_button")
        ) {
            Icon(
                imageVector = AppIcons.PlayerRotate,
                contentDescription = "Rotate Orientation",
                tint = if (isRotationLocked) accentBlue else Color.White,
                modifier = Modifier.size(iconSize)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onPrevious()
            },
            modifier = Modifier
                .size(secondaryBtnSize)
                .clip(CircleShape)
                .testTag("video_prev_button")
        ) {
            Icon(
                imageVector = IosIcons.BackwardSkip,
                contentDescription = "Previous Video",
                tint = Color.White,
                modifier = Modifier.size(skipIconSize)
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(playBtnSize)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onPlayPause()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onLockScreen()
                    }
                )
                .testTag("video_play_pause_button")
        ) {
            Icon(
                imageVector = if (playbackState.isPlaying) IosIcons.Pause else IosIcons.Play,
                contentDescription = if (playbackState.isPlaying) "Pause" else "Play",
                tint = if (playbackState.isPlaying) accentBlue else Color.White,
                modifier = Modifier.size(playIconSize)
            )
        }

        IconButton(
            onClick = {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onNext()
            },
            modifier = Modifier
                .size(secondaryBtnSize)
                .clip(CircleShape)
                .testTag("video_next_button")
        ) {
            Icon(
                imageVector = IosIcons.ForwardSkip,
                contentDescription = "Next Video",
                tint = Color.White,
                modifier = Modifier.size(skipIconSize)
            )
        }

        val isResized = playbackState.aspectRatioMode != AspectRatioMode.FIT ||
            kotlin.math.abs(playbackState.videoEnhancer.scaleXFactor - 1f) > 0.03f ||
            kotlin.math.abs(playbackState.videoEnhancer.scaleYFactor - 1f) > 0.03f ||
            kotlin.math.abs(playbackState.videoEnhancer.zoomScale - 1f) > 0.03f
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(secondaryBtnSize)
                .clip(CircleShape)
                .combinedClickable(
                    onClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        onResizeVideo()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        onLongPressResizeVideo()
                    }
                )
                .testTag("aspect_ratio_button")
        ) {
            Icon(
                imageVector = if (isResized) AppIcons.AspectRatioFill else AppIcons.AspectRatio,
                contentDescription = "Resize Video: $aspectLabel",
                tint = if (isResized) accentBlue else Color.White,
                modifier = Modifier.size(iconSize)
            )
        }
    }
}

@Composable
internal fun VideoEnhancerBottomSheet(
    visible: Boolean,
    isLandscape: Boolean,
    playbackState: PlaybackState,
    viewModel: KCPlayerViewModel,
    onDismiss: () -> Unit
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val enhancer = playbackState.videoEnhancer
    val brandPurple = kcColors.accent
    val redAccent = Color(0xFFFF6B6B)
    var enhancerTab by remember { androidx.compose.runtime.mutableIntStateOf(0) }

    com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
        visible = visible,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.50f,
        sheetColor = kcColors.surface.copy(alpha = 0.86f),
        borderColor = kcColors.border.copy(alpha = 0.60f),
        testTag = "video_enhancer_bottom_sheet"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = AppIcons.AutoAwesome,
                        contentDescription = null,
                        tint = brandPurple,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Video Enhancer",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.5.sp,
                            color = kcColors.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (enhancer.isEnabled || enhancer.hdrEnabled) "Active • ${enhancer.preset.displayName}" else "Standard Mode",
                            fontSize = 11.sp,
                            color = brandPurple,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            viewModel.applyVideoEnhancerPreset(VideoEnhancerPreset.STANDARD)
                            viewModel.updateVideoEnhancer(
                                playbackState.videoEnhancer.copy(
                                    isEnabled = false,
                                    preset = VideoEnhancerPreset.STANDARD,
                                    brightness = 0f,
                                    contrast = 1f,
                                    saturation = 1f,
                                    sharpness = 0f,
                                    warmth = 0f,
                                    zoomScale = 1f,
                                    denoiseLevel = 0f,
                                    hdrEnabled = false,
                                    dolbyVisionEnabled = false,
                                    deinterlaceEnabled = false,
                                    debandEnabled = false,
                                    isMirrored = false
                                )
                            )
                        }
                    ) {
                        Text("Reset", color = redAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    com.kclab.kcplayer.ui.components.IosSwitch(
                        checked = enhancer.isEnabled,
                        onCheckedChange = { viewModel.setVideoEnhancerEnabled(it) },
                        activeTrackColor = brandPurple,
                        activeThumbColor = Color.White
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VideoEnhancerPreset.entries.forEach { preset ->
                    val selected = enhancer.preset == preset
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (selected) brandPurple else kcColors.card2,
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable { viewModel.applyVideoEnhancerPreset(preset) }
                    ) {
                        Text(
                            text = preset.displayName,
                            color = if (selected) Color.White else kcColors.text,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Pill)
                    .background(kcColors.card2)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Picture & Color", "HDR & Filters").forEachIndexed { idx, tabLabel ->
                    val isSelected = enhancerTab == idx
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (isSelected) brandPurple else Color.Transparent,
                        modifier = Modifier
                            .weight(1f)
                            .clip(KCShapes.Pill)
                            .clickable { enhancerTab = idx }
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = tabLabel,
                                color = if (isSelected) Color.White else kcColors.muted,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (enhancerTab == 0) {
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                VerticalEnhancerSeekBar(
                                    label = "Bright",
                                    valueText = "${(enhancer.brightness * 100).roundToInt()}%",
                                    value = enhancer.brightness,
                                    valueRange = -0.5f..0.5f,
                                    accentColor = brandPurple,
                                    onValueChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(isEnabled = true, brightness = it))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalEnhancerSeekBar(
                                    label = "Contrast",
                                    valueText = "${(enhancer.contrast * 100).roundToInt()}%",
                                    value = enhancer.contrast,
                                    valueRange = 0.5f..1.8f,
                                    accentColor = brandPurple,
                                    onValueChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(isEnabled = true, contrast = it))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalEnhancerSeekBar(
                                    label = "Vibrance",
                                    valueText = "${(enhancer.saturation * 100).roundToInt()}%",
                                    value = enhancer.saturation,
                                    valueRange = 0.0f..2.0f,
                                    accentColor = brandPurple,
                                    onValueChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(isEnabled = true, saturation = it))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                VerticalEnhancerSeekBar(
                                    label = "Sharp",
                                    valueText = "${(enhancer.sharpness * 100).roundToInt()}%",
                                    value = enhancer.sharpness,
                                    valueRange = 0.0f..1.0f,
                                    accentColor = brandPurple,
                                    onValueChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(isEnabled = true, sharpness = it))
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            EnhancerSliderItem(
                                label = "Color Temp",
                                valueText = "${(enhancer.warmth * 100).roundToInt()}%",
                                value = enhancer.warmth,
                                valueRange = -0.5f..0.5f,
                                accentColor = brandPurple,
                                onValueChange = {
                                    viewModel.updateVideoEnhancer(
                                        enhancer.copy(isEnabled = true, warmth = it)
                                    )
                                }
                            )
                            EnhancerSliderItem(
                                label = "Denoise",
                                valueText = "${(enhancer.denoiseLevel * 100).roundToInt()}%",
                                value = enhancer.denoiseLevel,
                                valueRange = 0.0f..1.0f,
                                accentColor = brandPurple,
                                onValueChange = {
                                    viewModel.updateVideoEnhancer(enhancer.copy(denoiseLevel = it))
                                }
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "HDR & VIDEO PROCESSING",
                                color = kcColors.muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("HDR10 / HLG Tone Mapping", color = kcColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                com.kclab.kcplayer.ui.components.IosSwitch(
                                    checked = enhancer.hdrEnabled,
                                    onCheckedChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(hdrEnabled = it))
                                    },
                                    activeTrackColor = brandPurple,
                                    activeThumbColor = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Dolby Vision Pipeline", color = kcColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                com.kclab.kcplayer.ui.components.IosSwitch(
                                    checked = enhancer.dolbyVisionEnabled,
                                    onCheckedChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(dolbyVisionEnabled = it))
                                    },
                                    activeTrackColor = brandPurple,
                                    activeThumbColor = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Deinterlacing", color = kcColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                com.kclab.kcplayer.ui.components.IosSwitch(
                                    checked = enhancer.deinterlaceEnabled,
                                    onCheckedChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(deinterlaceEnabled = it))
                                    },
                                    activeTrackColor = brandPurple,
                                    activeThumbColor = Color.White
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Debanding Filter", color = kcColors.text, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                com.kclab.kcplayer.ui.components.IosSwitch(
                                    checked = enhancer.debandEnabled,
                                    onCheckedChange = {
                                        viewModel.updateVideoEnhancer(enhancer.copy(debandEnabled = it))
                                    },
                                    activeTrackColor = brandPurple,
                                    activeThumbColor = Color.White
                                )
                            }

                            Text("Color Range", color = kcColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VideoColorRange.entries.forEach { range ->
                                    val selected = enhancer.colorRange == range
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (selected) brandPurple else kcColors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable {
                                                viewModel.updateVideoEnhancer(enhancer.copy(colorRange = range))
                                            }
                                    ) {
                                        Text(
                                            range.displayName,
                                            color = if (selected) Color.White else kcColors.text,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }

                            Text("Color Space", color = kcColors.muted, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VideoColorSpace.entries.forEach { cs ->
                                    val selected = enhancer.colorSpace == cs
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (selected) brandPurple else kcColors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable {
                                                viewModel.updateVideoEnhancer(enhancer.copy(colorSpace = cs))
                                            }
                                    ) {
                                        Text(
                                            cs.displayName,
                                            color = if (selected) Color.White else kcColors.text,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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
}

@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun VerticalEnhancerSeekBar(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = valueText,
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(120.dp)
                .clip(KCShapes.Pill)
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        val norm = (1f - (offset.y / size.height.coerceAtLeast(1).toFloat())).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + norm * span)
                    }
                }
                .pointerInput(valueRange) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val norm = (1f - (change.position.y / size.height.coerceAtLeast(1).toFloat())).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + norm * span)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 6.dp.toPx()
                val centerX = size.width / 2f
                val padY = 8.dp.toPx()
                val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
                val fillY = size.height - padY - (usableH * fraction)

                drawLine(
                    color = kcColors.text.copy(alpha = 0.20f),
                    start = androidx.compose.ui.geometry.Offset(centerX, padY),
                    end = androidx.compose.ui.geometry.Offset(centerX, size.height - padY),
                    strokeWidth = trackW,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawLine(
                    color = accentColor,
                    start = androidx.compose.ui.geometry.Offset(centerX, fillY),
                    end = androidx.compose.ui.geometry.Offset(centerX, size.height - padY),
                    strokeWidth = trackW,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
                drawCircle(
                    color = accentColor,
                    radius = 7.dp.toPx(),
                    center = androidx.compose.ui.geometry.Offset(centerX, fillY)
                )
            }
        }
        Text(
            text = label,
            color = kcColors.text.copy(alpha = 0.90f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@kotlin.OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun EnhancerSliderItem(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color = com.kclab.kcplayer.ui.theme.BrandOrange,
    onValueChange: (Float) -> Unit
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = kcColors.text.copy(alpha = 0.90f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(text = valueText, color = accentColor, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            accentColor = accentColor,
            inactiveTrackColor = kcColors.text.copy(alpha = 0.22f)
        )
    }
}

@Composable
internal fun QuickSettingsTileButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    isActive: Boolean = false,
    isDestructive: Boolean = false,
    accentBlue: Color,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val redIos = Color(0xFFFF453A)
    val tileBg = when {
        isDestructive -> Color(0x2EFF453A)
        isActive -> accentBlue.copy(alpha = 0.85f)
        else -> kcColors.card2.copy(alpha = if (kcColors.isLight) 0.62f else 0.52f)
    }
    val iconTint = when {
        isDestructive -> redIos
        isActive -> Color.White
        else -> kcColors.text
    }
    val labelTint = if (isDestructive) redIos else kcColors.text

    Column(
        modifier = modifier
            .clip(CircleShape)
            .clickable {
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(vertical = 2.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = tileBg,
            border = BorderStroke(
                1.dp,
                if (isActive) accentBlue else kcColors.border.copy(alpha = 0.55f)
            ),
            modifier = Modifier.size(52.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Text(
            text = title,
            color = labelTint,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
    }
}

@Composable
internal fun VideoPlayerQuickSettingsSheet(
    visible: Boolean,
    isLandscape: Boolean,
    context: Context,
    uiState: com.kclab.kcplayer.UiState,
    playbackState: PlaybackState,
    viewModel: KCPlayerViewModel,
    scope: CoroutineScope,
    lastNonZeroVolume: Float,
    accentBlue: Color,
    isVrMode: Boolean = false,
    onToggleVr: () -> Unit = {},
    onOpenEnhancer: () -> Unit,
    onToggleMirror: () -> Unit,
    isPanZoomMode: Boolean = false,
    isZoomOnlyMode: Boolean = false,
    onTogglePanZoomMode: () -> Unit = {},
    onToggleZoomOnlyMode: () -> Unit = {},
    showTitleInLandscape: Boolean = true,
    onSetShowTitleInLandscape: (Boolean) -> Unit = {},
    onShowCenterStatus: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val isMuted = playbackState.volume <= 0.01f
    val enhancer = playbackState.videoEnhancer
    val isMirrored = enhancer.isMirrored
    val activePurple = accentBlue

    val currentStreamUri = playbackState.currentItem?.uri.orEmpty().lowercase()
    val isCurrentStreamOnline = currentStreamUri.startsWith("http://") ||
        currentStreamUri.startsWith("https://") ||
        currentStreamUri.startsWith("rtsp://")

    val translucentSheetBg = kcColors.surface.copy(alpha = 0.86f)
    val translucentBorder = kcColors.border.copy(alpha = 0.60f)

    com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
        visible = visible,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.50f,
        testTag = "video_quick_settings_sheet",
        sheetColor = translucentSheetBg,
        borderColor = translucentBorder,
        contentColor = kcColors.text
    ) {
        Text(
            text = "Quick Settings",
            color = kcColors.text,
            fontWeight = FontWeight.Bold,
            fontSize = 17.5.sp,
            letterSpacing = (-0.2).sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isCurrentStreamOnline) {
                Surface(
                    shape = KCShapes.Card,
                    color = activePurple.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, activePurple.copy(alpha = 0.60f)),
                    modifier = Modifier.fillMaxWidth()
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = AppIcons.CloudDownload,
                                contentDescription = null,
                                tint = activePurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = "Download This Video",
                                    color = kcColors.text,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Save current stream to local storage",
                                    color = kcColors.muted,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = activePurple,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    onDismiss()
                                    viewModel.downloadCurrentStreamFromVideoPlayer()
                                    onShowCenterStatus("Downloading Video")
                                }
                                .testTag("quick_settings_download_stream_button")
                        ) {
                            Text(
                                text = "Download",
                                color = Color.White,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickSettingsTileButton(
                        icon = AppIcons.VrView,
                        title = if (isVrMode) "Exit VR" else "VR View",
                        isActive = isVrMode,
                        accentBlue = activePurple,
                        testTag = "vr_view_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onToggleVr()
                        }
                    )

                    QuickSettingsTileButton(
                        icon = if (isMuted) AppIcons.VolumeOff else AppIcons.VolumeUp,
                        title = if (isMuted) "Muted" else "Mute",
                        isActive = isMuted,
                        accentBlue = activePurple,
                        testTag = "mute_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (isMuted) {
                                val restored = lastNonZeroVolume.coerceIn(0.4f, 1.0f)
                                viewModel.setVolume(restored)
                                onShowCenterStatus("Unmuted")
                            } else {
                                viewModel.setVolume(0.0f)
                                onShowCenterStatus("Muted")
                            }
                        }
                    )

                    QuickSettingsTileButton(
                        icon = AppIcons.FlipVertical,
                        title = "Mirror View",
                        isActive = isMirrored,
                        accentBlue = activePurple,
                        testTag = "mirror_view_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onToggleMirror()
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickSettingsTileButton(
                        icon = AppIcons.Cast,
                        title = "Cast",
                        accentBlue = activePurple,
                        testTag = "cast_video_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            runCatching {
                                context.startActivity(
                                    Intent(android.provider.Settings.ACTION_CAST_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                )
                            }.onFailure {
                                onShowCenterStatus("Cast settings unavailable")
                            }
                        }
                    )

                    QuickSettingsTileButton(
                        icon = AppIcons.Share,
                        title = "Share",
                        accentBlue = activePurple,
                        testTag = "share_video_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            playbackState.currentItem?.let { item ->
                                val matchedVideo = viewModel.allVideos.value.find { it.id == item.mediaId }
                                com.kclab.kcplayer.util.SystemPermissionHelper.shareMediaFile(
                                    context = context,
                                    rawUri = item.uri,
                                    filePath = matchedVideo?.filePath.orEmpty(),
                                    title = item.title,
                                    mimeType = matchedVideo?.mimeType?.ifBlank { "video/*" } ?: "video/*",
                                    mediaId = item.mediaId
                                )
                            }
                        }
                    )

                    QuickSettingsTileButton(
                        icon = AppIcons.Info,
                        title = "Info",
                        accentBlue = activePurple,
                        testTag = "media_info_button",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            playbackState.currentItem?.let { item ->
                                val mediaItem = viewModel.allVideos.value.find { it.id == item.mediaId }
                                    ?: MediaItem(
                                        id = item.mediaId,
                                        title = item.title,
                                        filePath = item.uri,
                                        uri = item.uri,
                                        mediaType = MediaType.VIDEO,
                                        durationMs = playbackState.durationMs,
                                        resolution = item.artistOrResolution
                                    )
                                viewModel.setVideoInfoDialogVisible(mediaItem)
                            }
                        }
                    )
                }
            }

            var selectedSettingsTab by remember { mutableStateOf(0) }
            val settingsTabs = listOf("Playback", "Display", "Engine")

            Surface(
                shape = KCShapes.Pill,
                color = kcColors.card2.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, kcColors.border.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    settingsTabs.forEachIndexed { tabIdx, tabTitle ->
                        val isTabSelected = selectedSettingsTab == tabIdx
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (isTabSelected) activePurple else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 36.dp)
                                .clip(KCShapes.Pill)
                                .clickable { selectedSettingsTab = tabIdx }
                                .testTag("quick_settings_tab_${tabTitle.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = tabTitle,
                                    color = if (isTabSelected) Color.White else kcColors.text.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            when (selectedSettingsTab) {
                0 -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Zoom & Pan Mode",
                                color = kcColors.text.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isPanZoomMode) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable { onTogglePanZoomMode() }
                                        .testTag("quick_settings_toggle_pan_zoom")
                                ) {
                                    Text(
                                        text = if (isPanZoomMode) "Pan & Zoom: On" else "Pan & Zoom",
                                        color = if (isPanZoomMode) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (isZoomOnlyMode) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable { onToggleZoomOnlyMode() }
                                        .testTag("quick_settings_toggle_zoom_only")
                                ) {
                                    Text(
                                        text = if (isZoomOnlyMode) "Zoom: On" else "Zoom",
                                        color = if (isZoomOnlyMode) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (enhancer.isEnabled) activePurple.copy(alpha = 0.20f) else kcColors.card2,
                                border = if (enhancer.isEnabled) BorderStroke(1.dp, activePurple.copy(alpha = 0.65f)) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable {
                                        onDismiss()
                                        onOpenEnhancer()
                                    }
                                    .testTag("quick_settings_enhancer_button")
                            ) {
                                Text(
                                    text = if (enhancer.isEnabled) "Enhancer: ${enhancer.preset.displayName}" else "Video Enhancer",
                                    color = if (enhancer.isEnabled) activePurple else kcColors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = kcColors.card2,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .clickable {
                                        viewModel.playbackManager.resetVideoZoomAndPan()
                                        viewModel.playbackManager.setAspectRatio(AspectRatioMode.FIT)
                                        onShowCenterStatus("Reset Aspect & Zoom")
                                    }
                                    .testTag("quick_settings_reset_aspect_button")
                            ) {
                                Text(
                                    text = "Reset Aspect (${playbackState.aspectRatioMode.displayName})",
                                    color = kcColors.text,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp)
                                )
                            }
                        }
                    }
                }

                1 -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val bothShown = uiState.osdShowBattery && uiState.osdShowClock
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Battery & Clock",
                                    color = kcColors.text.copy(alpha = 0.85f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = when {
                                        uiState.osdShowBattery && uiState.osdShowClock -> "Battery & Clock Shown"
                                        uiState.osdShowBattery -> "Battery Only"
                                        uiState.osdShowClock -> "Clock Only"
                                        else -> "Hidden"
                                    },
                                    color = activePurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (bothShown) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            viewModel.setOsdShowBattery(true)
                                            viewModel.setOsdShowClock(true)
                                            onShowCenterStatus("Battery & Clock Shown")
                                        }
                                        .testTag("quick_settings_show_battery_clock")
                                ) {
                                    Text(
                                        text = "Show All",
                                        color = if (bothShown) Color.White else kcColors.text,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.osdShowBattery) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            val next = !uiState.osdShowBattery
                                            viewModel.setOsdShowBattery(next)
                                            onShowCenterStatus(if (next) "Battery Shown" else "Battery Hidden")
                                        }
                                        .testTag("quick_settings_toggle_battery")
                                ) {
                                    Text(
                                        text = if (uiState.osdShowBattery) "Battery: On" else "Battery: Off",
                                        color = if (uiState.osdShowBattery) Color.White else kcColors.text,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.osdShowClock) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            val next = !uiState.osdShowClock
                                            viewModel.setOsdShowClock(next)
                                            onShowCenterStatus(if (next) "Clock Shown" else "Clock Hidden")
                                        }
                                        .testTag("quick_settings_toggle_clock")
                                ) {
                                    Text(
                                        text = if (uiState.osdShowClock) "Clock: On" else "Clock: Off",
                                        color = if (uiState.osdShowClock) Color.White else kcColors.text,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                    )
                                }
                                val bothHidden = !uiState.osdShowBattery && !uiState.osdShowClock
                                Surface(
                                    shape = CircleShape,
                                    color = if (bothHidden) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            viewModel.setOsdShowBattery(false)
                                            viewModel.setOsdShowClock(false)
                                            onShowCenterStatus("Battery & Clock Hidden")
                                        }
                                        .testTag("quick_settings_hide_battery_clock")
                                ) {
                                    Text(
                                        text = "Hide All",
                                        color = if (bothHidden) Color.White else kcColors.text,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Status Bar (Landscape)",
                                color = kcColors.text.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.showStatusBarInVideoPlayer) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            viewModel.setShowStatusBarInVideoPlayer(true)
                                            onShowCenterStatus("Landscape Status Bar Shown")
                                        }
                                        .testTag("quick_settings_status_bar_show")
                                ) {
                                    Text(
                                        text = "Show",
                                        color = if (uiState.showStatusBarInVideoPlayer) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (!uiState.showStatusBarInVideoPlayer) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            viewModel.setShowStatusBarInVideoPlayer(false)
                                            onShowCenterStatus("Landscape Status Bar Hidden")
                                        }
                                        .testTag("quick_settings_status_bar_hide")
                                ) {
                                    Text(
                                        text = "Hide",
                                        color = if (!uiState.showStatusBarInVideoPlayer) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Title in Landscape",
                                color = kcColors.text.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (showTitleInLandscape) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            onSetShowTitleInLandscape(true)
                                            onShowCenterStatus("Landscape Title Shown")
                                        }
                                        .testTag("quick_settings_landscape_title_show")
                                ) {
                                    Text(
                                        text = "Show",
                                        color = if (showTitleInLandscape) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (!showTitleInLandscape) activePurple else kcColors.card2,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .clickable {
                                            onSetShowTitleInLandscape(false)
                                            onShowCenterStatus("Landscape Title Hidden")
                                        }
                                        .testTag("quick_settings_landscape_title_hide")
                                ) {
                                    Text(
                                        text = "Hide",
                                        color = if (!showTitleInLandscape) Color.White else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                        maxLines = 1,
                                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Decoder Corner Badge",
                                color = kcColors.text.copy(alpha = 0.85f),
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Switch(
                                checked = uiState.osdShowDecoderBadge,
                                onCheckedChange = {
                                    viewModel.setOsdShowDecoderBadge(it)
                                    onShowCenterStatus(if (it) "Decoder Badge Shown" else "Decoder Badge Hidden")
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = activePurple
                                ),
                                modifier = Modifier.testTag("quick_settings_decoder_badge_switch")
                            )
                        }
                    }
                }

                else -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Playback Engine",
                                    color = kcColors.text.copy(alpha = 0.85f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Active: ${playbackState.engineMode.shortLabel} (${playbackState.activeEngine.label})",
                                    color = activePurple,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    PlaybackEngineMode.AUTO,
                                    PlaybackEngineMode.HW,
                                    PlaybackEngineMode.SW
                                ).forEach { mode ->
                                    val isSelected = playbackState.engineMode == mode ||
                                        (mode == PlaybackEngineMode.SW && playbackState.engineMode == PlaybackEngineMode.SW_PRO)
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isSelected) activePurple else kcColors.card2,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .clickable {
                                                viewModel.setEngineMode(mode)
                                                onShowCenterStatus("Engine: ${mode.shortLabel}")
                                            }
                                            .testTag("engine_switch_${mode.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = mode.shortLabel,
                                            color = if (isSelected) Color.White else kcColors.text,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val isAccelerated = playbackState.accelerateSmoothVideo || uiState.accelerateSmoothVideo
                        Surface(
                            shape = KCShapes.Card,
                            color = if (isAccelerated) activePurple.copy(alpha = 0.16f) else kcColors.card2.copy(alpha = 0.72f),
                            border = BorderStroke(
                                1.dp,
                                if (isAccelerated) activePurple.copy(alpha = 0.65f) else kcColors.border.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable {
                                    val next = !isAccelerated
                                    viewModel.setAccelerateSmoothVideo(next)
                                    onShowCenterStatus(
                                        if (next) "Accelerate On • Smooth 4K Mode"
                                        else "Accelerate Off • Full Original Quality"
                                    )
                                }
                                .testTag("quick_settings_accelerate_4k_button")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = AppIcons.Speed,
                                    contentDescription = "Accelerate 4K Smooth Playback",
                                    tint = if (isAccelerated) activePurple else kcColors.text.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Accelerate (Smooth 4K)",
                                        color = kcColors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Slightly reduces quality so 4K videos play smoothly on non-4K devices",
                                        color = kcColors.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (isAccelerated) activePurple else kcColors.card,
                                    modifier = Modifier.clip(CircleShape)
                                ) {
                                    Text(
                                        text = if (isAccelerated) "ON" else "OFF",
                                        color = if (isAccelerated) Color.White else kcColors.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2.copy(alpha = 0.72f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Software Audio Mode",
                                        color = kcColors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "Fixes silent EAC3 / DTS / multi-channel audio",
                                        color = kcColors.muted,
                                        fontSize = 10.5.sp
                                    )
                                }
                                Switch(
                                    checked = playbackState.swAudioEnabled,
                                    onCheckedChange = {
                                        viewModel.playbackManager.setSoftwareAudioEnabled(it)
                                        onShowCenterStatus(if (it) "Software Audio On" else "Software Audio Off")
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = activePurple
                                    ),
                                    modifier = Modifier.testTag("quick_settings_sw_audio_switch")
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun VideoPlayerQueueOverlay(
    visible: Boolean,
    isLandscape: Boolean,
    queueItems: List<QueueItem>,
    queueSourceLabel: String,
    allVideos: List<MediaItem>,
    currentMediaId: String,
    onSelectQueueItem: (QueueItem) -> Unit,
    onDismiss: () -> Unit
) {
    val kcColors = com.kclab.kcplayer.ui.theme.KCTheme.colors
    val activeIdx = remember(queueItems, currentMediaId) {
        queueItems.indexOfFirst { it.mediaId == currentMediaId }.coerceAtLeast(0)
    }

    com.kclab.kcplayer.ui.components.AdaptivePlayerSheet(
        visible = visible,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.56f,
        sheetColor = kcColors.surface.copy(alpha = 0.90f),
        borderColor = kcColors.border.copy(alpha = 0.60f),
        testTag = if (isLandscape) "landscape_queue_right_sheet" else "portrait_queue_bottom_sheet",
        applyBottomInsetPadding = false
    ) {
        val sheetInsets = com.kclab.kcplayer.ui.components.LocalSheetWindowInsets.current
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = activeIdx)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = IosIcons.Queue,
                contentDescription = null,
                tint = kcColors.accent,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "${queueSourceLabel.ifBlank { "All Videos" }} (${queueItems.size})",
                color = kcColors.text,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        androidx.compose.material3.HorizontalDivider(color = kcColors.border)
        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(bottom = 20.dp + sheetInsets.bottom),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(
                items = queueItems,
                key = { idx, item -> "${item.id}_$idx" },
                contentType = { _, _ -> "queue_video_item" }
            ) { _, item ->
                val isPlayingNow = item.mediaId == currentMediaId
                val matchedMedia = remember(item.mediaId, allVideos) {
                    allVideos.firstOrNull { it.id == item.mediaId }
                }
                val parsedUri = remember(item.uri) { Uri.parse(item.uri) }
                val parsedMediaId = remember(item.mediaId) { item.mediaId.substringAfterLast("_").toLongOrNull() ?: 0L }
                val extBadge = remember(matchedMedia?.fileName, matchedMedia?.filePath, item.format) {
                    val src = matchedMedia?.fileName?.ifBlank { matchedMedia.filePath } ?: ""
                    src.substringAfterLast('.', "").uppercase().take(4).takeIf { it.isNotBlank() && it.length <= 4 }
                        ?: item.format.takeIf { it.isNotBlank() && !it.equals("VIDEO", ignoreCase = true) }
                }
                val sizeLabel = remember(matchedMedia?.sizeBytes) {
                    val bytes = matchedMedia?.sizeBytes ?: 0L
                    if (bytes > 0L) com.kclab.kcplayer.ui.components.formatFileSize(bytes) else ""
                }
                val resolutionText = remember(matchedMedia?.resolution, item.artistOrResolution) {
                    (matchedMedia?.resolution?.takeIf { it.isNotBlank() } ?: item.artistOrResolution)
                        .takeIf { it.isNotBlank() && !it.equals("Video", ignoreCase = true) }
                        .orEmpty()
                }
                val metaLine = remember(resolutionText, sizeLabel, extBadge) {
                    listOfNotNull(
                        resolutionText.takeIf { it.isNotBlank() },
                        sizeLabel.takeIf { it.isNotBlank() },
                        extBadge?.takeIf { it.isNotBlank() }
                    ).joinToString(" • ")
                }
                val progressPct = matchedMedia?.progressPercent ?: 0f

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isPlayingNow) kcColors.accent.copy(alpha = 0.14f) else Color.Transparent,
                    border = if (isPlayingNow) BorderStroke(1.dp, kcColors.accent.copy(alpha = 0.45f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectQueueItem(item) }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(124.dp)
                                .height(72.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(kcColors.card),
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
                                    shape = RoundedCornerShape(5.dp),
                                    color = Color.Black.copy(alpha = 0.78f),
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = formatTime(item.durationMs),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }

                            if (progressPct > 0.05f && matchedMedia?.isWatched != true) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(3.dp)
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

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = item.title,
                                color = if (isPlayingNow) kcColors.accent else kcColors.text,
                                fontSize = 14.5.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = (-0.2).sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (isPlayingNow) {
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = kcColors.accent.copy(alpha = 0.20f)
                                    ) {
                                        Text(
                                            text = "Playing",
                                            color = kcColors.accent,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (metaLine.isNotBlank()) {
                                    Text(
                                        text = metaLine,
                                        color = kcColors.muted,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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

@Composable
internal fun ManualVideoResizeDialog(
    playbackState: PlaybackState,
    viewModel: KCPlayerViewModel,
    onDismiss: () -> Unit
) {
    val enhancer = playbackState.videoEnhancer
    val blueAccent = Color.White

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Manual Video Size & Scale", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                TextButton(
                    onClick = {
                        viewModel.playbackManager.setCustomVideoScale(1.0f, 1.0f, 1.0f)
                        viewModel.playbackManager.setAspectRatio(AspectRatioMode.FIT)
                    }
                ) {
                    Text("Reset", color = blueAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                EnhancerSliderItem(
                    label = "Width Scale (Horizontal)",
                    valueText = "${(enhancer.scaleXFactor * 100).roundToInt()}%",
                    value = enhancer.scaleXFactor,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { x ->
                        viewModel.playbackManager.setCustomVideoScale(x, enhancer.scaleYFactor, enhancer.zoomScale)
                    }
                )
                EnhancerSliderItem(
                    label = "Height Scale (Vertical)",
                    valueText = "${(enhancer.scaleYFactor * 100).roundToInt()}%",
                    value = enhancer.scaleYFactor,
                    valueRange = 0.5f..2.0f,
                    onValueChange = { y ->
                        viewModel.playbackManager.setCustomVideoScale(enhancer.scaleXFactor, y, enhancer.zoomScale)
                    }
                )
                EnhancerSliderItem(
                    label = "Overall Zoom",
                    valueText = "${(enhancer.zoomScale * 100).roundToInt()}%",
                    value = enhancer.zoomScale,
                    valueRange = 0.5f..3.0f,
                    onValueChange = { z ->
                        viewModel.playbackManager.setCustomVideoScale(enhancer.scaleXFactor, enhancer.scaleYFactor, z)
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text("Done", color = Color.Black, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun CustomizeVideoShortcutsDialog(
    shortcutOrder: List<String>,
    onMoveShortcut: (Int, Int) -> Unit,
    onResetDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val labelMap = mapOf(
        "SUBTITLE" to "Subtitles",
        "AUDIO" to "Audio Track",
        "SPEED" to "Playback Speed",
        "ROTATE" to "Rotate 90°",
        "FRAME_STEP" to "Frame Step (-1/+1)",
        "PIP" to "Picture in Picture",
        "ENHANCER" to "Video Enhancer",
        "CHAPTERS" to "Video Chapters",
        "EQ" to "Equalizer & DSP",
        "LOOP_AB" to "A-B Repeat Loop",
        "SLEEP" to "Sleep Timer",
        "BG_AUDIO" to "Background Music",
        "MIRROR" to "Flip Vertically",
        "REPEAT" to "Repeat Mode"
    )
    val blueAccent = Color.White

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Customize Shortcut Order", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                TextButton(onClick = onResetDefault) {
                    Text("Reset", color = blueAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Move any shortcut up or down. First 5 appear immediately; remaining appear on swipe.",
                    color = Color(0xFF8E8E93),
                    fontSize = 12.sp
                )
                shortcutOrder.forEachIndexed { idx, key ->
                    Surface(
                        shape = KCShapes.Card,
                        color = Color(0xFF1C1C22),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. ${labelMap[key] ?: key}",
                                color = if (idx < 5) Color.White else Color(0xFF8E8E93),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = { if (idx > 0) onMoveShortcut(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowUpward,
                                        contentDescription = "Move Up",
                                        tint = if (idx > 0) Color.White else Color.White.copy(alpha = 0.25f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { if (idx < shortcutOrder.lastIndex) onMoveShortcut(idx, idx + 1) },
                                    enabled = idx < shortcutOrder.lastIndex,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.ArrowDownward,
                                        contentDescription = "Move Down",
                                        tint = if (idx < shortcutOrder.lastIndex) Color.White else Color.White.copy(alpha = 0.25f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
            ) {
                Text("Done", color = Color.Black, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

private fun findActiveVideoRenderView(root: View?): View? {
    if (root == null) return null
    if (root is TextureView && root.isAvailable && root.width > 0 && root.height > 0) return root
    if (root is SurfaceView && root.holder.surface.isValid && root.width > 0 && root.height > 0) return root
    if (root is ViewGroup) {
        for (i in 0 until root.childCount) {
            val found = findActiveVideoRenderView(root.getChildAt(i))
            if (found != null) return found
        }
    }
    return null
}

private fun saveScreenshotBitmap(context: Context, bmp: Bitmap) {
    val filename = "KC_Capture_${System.currentTimeMillis()}.jpg"
    try {
        val captureDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
            context,
            com.kclab.kcplayer.util.KCStorageFeature.SCREEN_CAPTURE
        )
        val outFile = java.io.File(captureDir, filename)
        if (captureDir.canWrite()) {
            java.io.FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            android.media.MediaScannerConnection.scanFile(
                context,
                arrayOf(outFile.absolutePath),
                arrayOf("image/jpeg"),
                null
            )
            return
        }
    } catch (_: Exception) {}

    try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KC Player/Screen Capture")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            } else {
                val picDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
                    context,
                    com.kclab.kcplayer.util.KCStorageFeature.SCREEN_CAPTURE
                )
                val outFile = java.io.File(picDir, filename)
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, outFile.absolutePath)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri != null) {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, values, null, null)
            }
        }
    } catch (_: Exception) {}
}

internal fun captureVideoScreenshot(
    context: Context,
    activity: Activity?,
    playbackState: PlaybackState,
    scope: CoroutineScope
) {
    fun fallbackWithRetriever() {
        scope.launch(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                val item = playbackState.currentItem ?: return@launch
                val uri = Uri.parse(item.uri)
                if (uri.scheme == "content") {
                    retriever.setDataSource(context, uri)
                } else {
                    retriever.setDataSource(uri.path ?: item.uri)
                }
                val timeUs = playbackState.positionMs.coerceAtLeast(0L) * 1000L
                val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
                if (frame != null) {
                    saveScreenshotBitmap(context, frame)
                    runCatching { frame.recycle() }
                }
            } catch (_: Exception) {
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    val renderView = findActiveVideoRenderView(activity?.window?.decorView)
    if (renderView is TextureView && renderView.isAvailable) {
        val snap = runCatching { renderView.getBitmap(renderView.width.coerceAtLeast(1), renderView.height.coerceAtLeast(1)) }.getOrNull()
        if (snap != null) {
            scope.launch(Dispatchers.IO) {
                saveScreenshotBitmap(context, snap)
                runCatching { snap.recycle() }
            }
            return
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && renderView is SurfaceView && renderView.holder.surface.isValid) {
        val w = renderView.width.coerceAtLeast(1)
        val h = renderView.height.coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(
                renderView,
                bmp,
                { result ->
                    if (result == PixelCopy.SUCCESS) {
                        scope.launch(Dispatchers.IO) {
                            saveScreenshotBitmap(context, bmp)
                            runCatching { bmp.recycle() }
                        }
                    } else {
                        runCatching { bmp.recycle() }
                        fallbackWithRetriever()
                    }
                },
                Handler(Looper.getMainLooper())
            )
            return
        } catch (_: Exception) {
            runCatching { bmp.recycle() }
        }
    }
    fallbackWithRetriever()
}

@Composable
internal fun OnlineSubtitleSearchDialog(
    uiState: com.kclab.kcplayer.UiState,
    viewModel: KCPlayerViewModel,
    onDismiss: () -> Unit
) {
    var query by remember(uiState.onlineSubtitleQuery) { mutableStateOf(uiState.onlineSubtitleQuery) }
    var selectedLang by remember(uiState.onlineSubtitleLanguage) { mutableStateOf(uiState.onlineSubtitleLanguage) }
    val languages = listOf(
        "en" to "English",
        "hi" to "Hindi",
        "es" to "Spanish",
        "fr" to "French",
        "ja" to "Japanese",
        "ko" to "Korean",
        "ar" to "Arabic"
    )
    val blueAccent = com.kclab.kcplayer.ui.theme.KCDarkMuted

    com.kclab.kcplayer.ui.components.IosAlertSheet(
        onDismissRequest = onDismiss,
        scrollable = false,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(AppIcons.CloudDownload, contentDescription = null, tint = com.kclab.kcplayer.ui.theme.KCDarkText)
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Download Online Subtitles", color = com.kclab.kcplayer.ui.theme.KCDarkText, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                    Text("Powered by OpenSubtitles & Multi-Provider", color = blueAccent, fontSize = 12.sp)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Movie or video title...", fontSize = 12.sp) },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("online_subtitle_search_input")
                    )
                    Button(
                        onClick = { viewModel.searchOnlineSubtitles(query, selectedLang) },
                        shape = KCShapes.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = com.kclab.kcplayer.ui.theme.KCBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("online_subtitle_search_button")
                    ) {
                        Icon(AppIcons.Search, contentDescription = "Search", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    languages.forEach { (code, name) ->
                        val isSelected = selectedLang == code
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (isSelected) com.kclab.kcplayer.ui.theme.KCBlue else com.kclab.kcplayer.ui.theme.KCDarkSurface,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable {
                                    selectedLang = code
                                    viewModel.searchOnlineSubtitles(query, code)
                                }
                        ) {
                            Text(
                                text = name,
                                color = if (isSelected) Color.White else com.kclab.kcplayer.ui.theme.KCDarkText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (uiState.onlineSubtitleStatusMessage != null) {
                    Text(
                        text = uiState.onlineSubtitleStatusMessage,
                        color = com.kclab.kcplayer.ui.theme.IosGreenDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                if (uiState.isSearchingOnlineSubtitles) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = com.kclab.kcplayer.ui.theme.KCBlue, modifier = Modifier.size(32.dp))
                    }
                } else {
                    uiState.onlineSubtitleResults.forEach { item ->
                        Surface(
                            shape = KCShapes.Card,
                            color = com.kclab.kcplayer.ui.theme.KCDarkSurface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = com.kclab.kcplayer.ui.theme.KCDarkText,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.provider} • ${item.language} • ${item.format} • ★ ${item.rating} (${item.downloadCount} DL)",
                                        color = com.kclab.kcplayer.ui.theme.KCDarkMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.downloadAndApplyOnlineSubtitle(item) },
                                    shape = KCShapes.Pill,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = com.kclab.kcplayer.ui.theme.KCBlue,
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.heightIn(min = 36.dp)
                                ) {
                                    Text("Apply", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
internal fun SubtitleTimingOverlay(
    delayMs: Long,
    textSizeSp: Float = 18f,
    textColorArgb: Long = 0xFFFFFFFFL,
    useDynamicTextColor: Boolean = false,
    backgroundOpacity: Float = 0.67f,
    dialogueSyncEnabled: Boolean = false,
    accentColor: Color = com.kclab.kcplayer.ui.theme.BrandOrange,
    isLandscape: Boolean = false,
    onUpdateDelayMs: (Long) -> Unit = {},
    onUpdateTextSizeSp: (Float) -> Unit = {},
    onAdjustByMs: (Long) -> Unit,
    onUpdateTextColorArgb: (Long) -> Unit = {},
    onToggleDynamicTextColor: (Boolean) -> Unit = {},
    onUpdateBackgroundOpacity: (Float) -> Unit = {},
    onToggleDialogueSync: (Boolean) -> Unit = {},
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val formattedOffset = when {
        delayMs > 0L -> "+${String.format(java.util.Locale.US, "%.1f", delayMs / 1000f)}s (${delayMs}ms)"
        delayMs < 0L -> "${String.format(java.util.Locale.US, "%.1f", delayMs / 1000f)}s (${delayMs}ms)"
        else -> "0.0s (0ms)"
    }
    val colorSwatches = remember {
        listOf(
            "White" to 0xFFFFFFFFL,
            "Yellow" to 0xFFFFEB3BL,
            "Cyan" to 0xFF38BDF8L,
            "Mint" to 0xFF4ADE80L,
            "Coral" to 0xFFFB7185L
        )
    }

    Surface(
        shape = KCShapes.Card,
        color = com.kclab.kcplayer.ui.theme.KCDarkSheet.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, com.kclab.kcplayer.ui.theme.KCDarkBorder),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 520.dp)
            .clip(KCShapes.Card)
            .testTag("subtitle_timing_overlay")
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = if (isLandscape) 250.dp else 440.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Subtitles,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Subtitle Sync & Styling",
                        color = com.kclab.kcplayer.ui.theme.KCDarkText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = com.kclab.kcplayer.ui.theme.KCDarkSurface
                    ) {
                        Text(
                            text = formattedOffset,
                            color = com.kclab.kcplayer.ui.theme.KCDarkText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("subtitle_delay_value_text")
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("close_subtitle_timing_overlay")
                    ) {
                        Icon(
                            imageVector = AppIcons.Close,
                            contentDescription = "Close Subtitle Timing Overlay",
                            tint = com.kclab.kcplayer.ui.theme.KCDarkText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                value = delayMs.toFloat().coerceIn(-5000f, 5000f),
                onValueChange = { raw ->
                    val stepped = (kotlin.math.round(raw / 100f).toLong() * 100L).coerceIn(-5000L, 5000L)
                    onUpdateDelayMs(stepped)
                },
                valueRange = -5000f..5000f,
                accentColor = accentColor,
                inactiveTrackColor = com.kclab.kcplayer.ui.theme.KCDarkSwitchOff,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_delay_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = { onAdjustByMs(-500L) },
                    colors = ButtonDefaults.buttonColors(containerColor = com.kclab.kcplayer.ui.theme.KCDarkSurface),
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("subtitle_delay_minus_500ms")
                ) {
                    Text("-0.5s", color = com.kclab.kcplayer.ui.theme.KCDarkText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onAdjustByMs(-100L) },
                    colors = ButtonDefaults.buttonColors(containerColor = com.kclab.kcplayer.ui.theme.KCDarkSurface),
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("subtitle_delay_minus_100ms")
                ) {
                    Text("-0.1s", color = com.kclab.kcplayer.ui.theme.KCDarkText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                TextButton(
                    onClick = onReset,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .testTag("subtitle_delay_reset_button")
                ) {
                    Text("0s", color = com.kclab.kcplayer.ui.theme.KCDarkMuted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onAdjustByMs(100L) },
                    colors = ButtonDefaults.buttonColors(containerColor = com.kclab.kcplayer.ui.theme.KCDarkSurface),
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp)
                        .testTag("subtitle_delay_plus_100ms")
                ) {
                    Text("+0.1s", color = com.kclab.kcplayer.ui.theme.KCDarkText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = { onAdjustByMs(500L) },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = KCShapes.Pill,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(38.dp)
                        .testTag("subtitle_delay_plus_500ms")
                ) {
                    Text("+0.5s", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Font Size (or Pinch Subtitle)",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${textSizeSp.roundToInt()} sp",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                value = textSizeSp.coerceIn(12f, 40f),
                onValueChange = { onUpdateTextSizeSp(it.coerceIn(12f, 40f)) },
                valueRange = 12f..40f,
                accentColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_size_slider")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Text Color",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = if (useDynamicTextColor) accentColor else Color.White.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable { onToggleDynamicTextColor(!useDynamicTextColor) }
                            .testTag("subtitle_dynamic_color_chip")
                    ) {
                        Text(
                            text = "Dynamic",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    colorSwatches.forEach { (name, argb) ->
                        val isSelected = !useDynamicTextColor && textColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) accentColor else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .clickable { onUpdateTextColorArgb(argb) }
                                .testTag("subtitle_color_swatch_$name")
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Background Opacity",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${(backgroundOpacity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                value = backgroundOpacity.coerceIn(0f, 1f),
                onValueChange = { onUpdateBackgroundOpacity(it.coerceIn(0f, 1f)) },
                valueRange = 0f..1f,
                accentColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subtitle_bg_opacity_slider")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
                    .background(Color.White.copy(alpha = 0.06f))
                    .clickable { onToggleDialogueSync(!dialogueSyncEnabled) }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("subtitle_dialogue_sync_toggle"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dialogue Sync Pacing",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Focus on spoken lines • Swipe subtitle to jump dialogue • Hold to translate",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 10.5.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = dialogueSyncEnabled,
                    onCheckedChange = onToggleDialogueSync,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = accentColor
                    )
                )
            }
        }
    }
}
