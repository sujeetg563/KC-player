package com.kclab.kcplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.data.model.SubtitleConfig
import com.kclab.kcplayer.data.model.SubtitleTrackInfo
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun SubtitleSyncDialog(
    config: SubtitleConfig,
    availableTracks: List<SubtitleTrackInfo>,
    suggestedSubtitlePath: String? = null,
    currentSubtitleText: String = "",
    parsedCues: List<com.kclab.kcplayer.player.ParsedSubtitleCue> = emptyList(),
    onExportSubtitlesSrt: (() -> Unit)? = null,
    onSeekToCueTimestamp: ((Long) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSelectTrack: (Int) -> Unit,
    onUpdateDelay: (Long) -> Unit,
    onUpdateTextSize: (Float) -> Unit,
    onUpdateTextColor: (Long) -> Unit,
    onUpdateDynamicColor: ((Boolean) -> Unit)? = null,
    onUpdateBackgroundOpacity: ((Float) -> Unit)? = null,
    onUpdateOutlineStroke: ((Boolean) -> Unit)? = null,
    onUpdateVerticalOffsetDp: ((Float) -> Unit)? = null,
    onToggleDialogueSync: ((Boolean) -> Unit)? = null,
    onPrevDialogue: (() -> Unit)? = null,
    onNextDialogue: (() -> Unit)? = null,
    onSearchOnlineSubtitles: (() -> Unit)? = null,
    onToggleEnabled: (Boolean) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onLoadSuggestedSubtitle: ((String) -> Unit)? = null
) = com.kclab.kcplayer.ui.theme.KCCinemaDarkTheme {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    var delayMs by remember(config.delayMs) { mutableLongStateOf(config.delayMs) }
    var textSize by remember(config.textSizeSp) { mutableFloatStateOf(config.textSizeSp.coerceIn(12f, 36f)) }
    var isEnabled by remember(config.isEnabled) { mutableStateOf(config.isEnabled) }
    var bgOpacity by remember(config.backgroundOpacity) { mutableFloatStateOf(config.backgroundOpacity) }
    var outlineStroke by remember(config.outlineStrokeEnabled) { mutableStateOf(config.outlineStrokeEnabled) }
    var verticalOffsetDp by remember(config.verticalPositionOffsetDp) { mutableFloatStateOf(config.verticalPositionOffsetDp) }
    var useDynamicColor by remember(config.useDynamicTextColor) { mutableStateOf(config.useDynamicTextColor) }
    var dialogueSync by remember(config.dialogueSyncEnabled) { mutableStateOf(config.dialogueSyncEnabled) }
    var transcriptSearchQuery by remember { mutableStateOf("") }

    val colorOptions = listOf(
        "White" to 0xFFFFFFFF,
        "Yellow" to 0xFFFFEB3B,
        "Cyan" to 0xFF00E5FF,
        "Green" to 0xFF69F0AE,
        "Orange" to 0xFFFFAB40,
        "Pink" to 0xFFFF80AB
    )

    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val sheetContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier.fillMaxWidth()
        ) {
            KCSheetHeader(
                title = "Subtitle Controls",
                onClose = onDismiss
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Toggle Enable Row
            IosGroupedCard(containerColor = kcColors.card2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Show Subtitles",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.3).sp,
                        color = kcColors.text
                    )
                    IosSwitch(
                        checked = isEnabled,
                        onCheckedChange = {
                            isEnabled = it
                            onToggleEnabled(it)
                        }
                    )
                }
                IosInsetDivider(startIndent = 16.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "Dialogue Sync Pacing",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.2).sp,
                            color = kcColors.text
                        )
                        Text(
                            text = "Focuses normal speed on speech and glides faster across silent gaps",
                            fontSize = 11.5.sp,
                            color = kcColors.muted
                        )
                    }
                    IosSwitch(
                        checked = dialogueSync,
                        onCheckedChange = {
                            dialogueSync = it
                            onToggleDialogueSync?.invoke(it)
                        },
                        modifier = Modifier.testTag("subtitle_dialogue_sync_switch")
                    )
                }
                IosInsetDivider(startIndent = 16.dp)
            }

            if (parsedCues.isNotEmpty() && onExportSubtitlesSrt != null) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onExportSubtitlesSrt()
                    },
                    shape = KCShapes.Pill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_subtitles_srt_standalone_button")
                ) {
                    Text(
                        text = "Export Subtitles (.srt)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = kcColors.text
                    )
                }
            }

            // Available Tracks
            if (availableTracks.isNotEmpty()) {
                KCSectionLabel(title = "Subtitle tracks", topPadding = 16.dp)
                KCGroupedColumn {
                    availableTracks.forEachIndexed { idx, track ->
                        KCRadioRow(
                            title = track.name,
                            selected = track.isSelected,
                            shape = KCShapes.groupedRowShape(idx, availableTracks.size),
                            onClick = { onSelectTrack(track.index) }
                        )
                    }
                }
            }

            // Auto-detected sidecar subtitle
            if (!suggestedSubtitlePath.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = kcColors.card2,
                    shape = KCShapes.Card,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(KCShapes.Card)
                        .clickable { onLoadSuggestedSubtitle?.invoke(suggestedSubtitlePath) }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Subtitles, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Auto-detected sidecar subtitle. Tap to load.",
                            fontSize = 13.sp,
                            color = kcColors.text,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Subtitle Sync & Appearance Group
            IosGroupedCard(containerColor = kcColors.card2) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val delaySec = delayMs / 1000f
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Sync Offset",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.2).sp,
                            color = kcColors.text
                        )
                        Text(
                            text = "${if (delaySec > 0) "+$delaySec" else "$delaySec"}s",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = kcColors.text
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("-0.5s" to -500L, "-0.1s" to -100L, "+0.1s" to 100L, "+0.5s" to 500L).forEach { (label, delta) ->
                            Surface(
                                shape = KCShapes.Pill,
                                color = kcColors.bg.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KCShapes.Pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        delayMs += delta
                                        onUpdateDelay(delayMs)
                                    }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = kcColors.text,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                delayMs = 0L
                                onUpdateDelay(0L)
                            }
                        ) {
                            Text("Reset Sync (0.0s)", fontSize = 12.sp, color = kcColors.muted)
                        }
                    }

                    // Font Size (12sp - 36sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Font Size", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                        Text("${textSize.toInt()} sp", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                    }
                    EqualizerStyleSlider(
                        value = textSize.coerceIn(12f, 36f),
                        onValueChange = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val clamped = it.coerceIn(12f, 36f)
                            textSize = clamped
                            onUpdateTextSize(clamped)
                        },
                        valueRange = 12f..36f,
                        steps = 23,
                        accentColor = kcColors.accent,
                        inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                        modifier = Modifier.testTag("subtitle_size_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Background Box Opacity (0% - 100%)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Background Box Opacity", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                        Text("${(bgOpacity * 100).toInt()}%", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                    }
                    EqualizerStyleSlider(
                        value = bgOpacity,
                        onValueChange = {
                            bgOpacity = it
                            onUpdateBackgroundOpacity?.invoke(it)
                        },
                        valueRange = 0f..1f,
                        accentColor = kcColors.accent,
                        inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                        modifier = Modifier.testTag("subtitle_bg_opacity_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Vertical Position Offset Slider (-24dp .. +120dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Vertical Position Offset", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                        Text("${verticalOffsetDp.toInt()} dp", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                    }
                    EqualizerStyleSlider(
                        value = verticalOffsetDp.coerceIn(-24f, 120f),
                        onValueChange = {
                            val clamped = it.coerceIn(-24f, 120f)
                            verticalOffsetDp = clamped
                            onUpdateVerticalOffsetDp?.invoke(clamped)
                        },
                        valueRange = -24f..120f,
                        accentColor = kcColors.accent,
                        inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                        modifier = Modifier.testTag("subtitle_vertical_offset_slider")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    // Outline / Shadow Stroke Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Outline / Shadow Stroke", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                            Text("High-contrast drop shadow for bright scenes", fontSize = 12.sp, color = kcColors.muted)
                        }
                        IosSwitch(
                            checked = outlineStroke,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                outlineStroke = it
                                onUpdateOutlineStroke?.invoke(it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Dynamic / Custom Text Color
                    Text("Text Color", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (useDynamicColor) kcColors.accent else kcColors.bg.copy(alpha = 0.65f),
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    useDynamicColor = !useDynamicColor
                                    onUpdateDynamicColor?.invoke(useDynamicColor)
                                }
                                .testTag("subtitle_dynamic_color_chip")
                        ) {
                            Text(
                                text = "Dynamic",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (useDynamicColor) kcColors.onAccent else kcColors.text,
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                            )
                        }
                        colorOptions.forEach { (_, colorVal) ->
                            val isChosen = !useDynamicColor && config.textColorArgb == colorVal
                            Box(
                                modifier = Modifier
                                    .size(if (isChosen) 28.dp else 24.dp)
                                    .clip(CircleShape)
                                    .background(if (isChosen) kcColors.accent else Color.Transparent)
                                    .padding(if (isChosen) 2.5.dp else 0.dp)
                                    .clip(CircleShape)
                                    .background(Color(colorVal))
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        useDynamicColor = false
                                        onUpdateDynamicColor?.invoke(false)
                                        onUpdateTextColor(colorVal)
                                    }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPickSubtitleFile,
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = kcColors.accent,
                        contentColor = kcColors.onAccent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("load_subtitle_file_button")
                ) {
                    Icon(AppIcons.FileOpen, contentDescription = "Load file", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Local .srt / .vtt / .ass", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (onSearchOnlineSubtitles != null) {
                    OutlinedButton(
                        onClick = onSearchOnlineSubtitles,
                        shape = KCShapes.Pill,
                        modifier = Modifier.testTag("search_online_subtitles_button")
                    ) {
                        Icon(AppIcons.Search, contentDescription = "Online Search", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Online", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                    }
                }
            }
        }
    }

    val translucentSurface = kcColors.surface.copy(alpha = 0.86f)
    val translucentBorder = kcColors.border.copy(alpha = 0.60f)

    AdaptivePlayerSheet(
        visible = true,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.50f,
        testTag = "subtitle_sync_dialog",
        sheetColor = translucentSurface,
        borderColor = translucentBorder,
        contentColor = kcColors.text
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            sheetContent()
        }
    }
}
