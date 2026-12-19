package com.kclab.kcplayer.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.data.model.AudioTrackInfo
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun AudioTrackDialog(
    availableTracks: List<AudioTrackInfo>,
    swAudioEnabled: Boolean = false,
    onToggleSwAudio: (Boolean) -> Unit = {},
    onAddExternalAudio: (Uri) -> Unit = {},
    onDismiss: () -> Unit,
    onSelectTrack: (Int) -> Unit
) = com.kclab.kcplayer.ui.theme.KCCinemaDarkTheme {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    val audioFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onAddExternalAudio(uri)
        }
    }

    val translucentSurface = kcColors.surface.copy(alpha = 0.86f)
    val translucentBorder = kcColors.border.copy(alpha = 0.60f)

    AdaptivePlayerSheet(
        visible = true,
        isLandscape = isLandscape,
        onDismiss = onDismiss,
        fixedPortraitHeightFraction = 0.50f,
        testTag = "audio_track_dialog",
        sheetColor = translucentSurface,
        borderColor = translucentBorder,
        contentColor = kcColors.text
    ) {
        KCSheetHeader(
            title = "Audio Tracks",
            onClose = onDismiss
        )

        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. SW Audio Decoder Support Toggle (for AC3 / EAC3 / DTS / unsupported HW audio tracks)
            Surface(
                shape = KCShapes.Card,
                color = kcColors.card,
                border = BorderStroke(1.dp, if (swAudioEnabled) kcColors.accent.copy(alpha = 0.45f) else kcColors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onToggleSwAudio(!swAudioEnabled)
                    }
                    .testTag("audio_track_sw_toggle")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "SW Audio Support",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = kcColors.text
                        )
                        Text(
                            text = "Use software decoder for AC3, DTS & unsupported tracks",
                            fontSize = 11.5.sp,
                            color = kcColors.muted
                        )
                    }
                    Switch(
                        checked = swAudioEnabled,
                        onCheckedChange = { enabled ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onToggleSwAudio(enabled)
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = kcColors.accent
                        )
                    )
                }
            }

            // 2. External Audio File Picker (Zero-Permission SAF Document Picker)
            Surface(
                shape = KCShapes.Card,
                color = kcColors.card,
                border = BorderStroke(1.dp, kcColors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        audioFilePicker.launch(arrayOf("audio/*"))
                    }
                    .testTag("audio_track_open_external_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.Audiotrack,
                        contentDescription = "Select External Audio",
                        tint = kcColors.accent,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select External Audio",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = kcColors.text
                        )
                        Text(
                            text = "Load a separate audio track from storage",
                            fontSize = 11.5.sp,
                            color = kcColors.muted
                        )
                    }
                    Icon(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = null,
                        tint = kcColors.muted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // 3. Embedded & Attached Audio Tracks List
            if (availableTracks.isEmpty()) {
                Surface(
                    shape = KCShapes.Card,
                    color = kcColors.card,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Default stereo audio track is playing.",
                        fontSize = 14.sp,
                        color = kcColors.muted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                KCGroupedColumn {
                    availableTracks.forEachIndexed { idx, track ->
                        val metaSubtitle = listOf(track.channels, track.codec)
                            .filter { it.isNotBlank() }
                            .joinToString(" • ")
                            .ifBlank { if (swAudioEnabled) "Software Audio" else "Embedded Track" }
                        KCRadioRow(
                            title = track.name,
                            subtitle = metaSubtitle,
                            selected = track.isSelected,
                            shape = KCShapes.groupedRowShape(idx, availableTracks.size),
                            onClick = { onSelectTrack(track.index) }
                        )
                    }
                }
            }
        }
    }
}
