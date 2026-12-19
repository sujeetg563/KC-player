package com.kclab.kcplayer.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun SaveNamedQueueDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val colors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    var queueName by remember { mutableStateOf("") }

    IosAlertSheet(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                AppIcons.Save,
                contentDescription = "Save Queue",
                tint = colors.text,
                modifier = Modifier.size(20.dp)
            )
        },
        title = {
            Text(
                "Save Named Queue",
                style = MaterialTheme.typography.titleLarge,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                color = colors.text
            )
        },
        text = {
            Column {
                Text(
                    "Enter a name for this playback queue to save it in your library for future playback.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted
                )
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(
                    value = queueName,
                    onValueChange = { queueName = it },
                    label = { Text("Queue Name") },
                    placeholder = { Text("e.g. Late Night Mix, Movies") },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("queue_name_input")
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (queueName.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSave(queueName.trim())
                    }
                },
                enabled = queueName.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_queue_button")
            ) {
                Text(
                    "SAVE QUEUE",
                    color = if (queueName.isNotBlank()) colors.accent else colors.muted,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = colors.muted, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
            }
        }
    )
}

@Composable
fun NetworkStreamDialog(
    onDismiss: () -> Unit,
    onPlayStream: (title: String, url: String) -> Unit
) {
    val colors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    var streamUrl by remember { mutableStateOf("") }
    var streamTitle by remember { mutableStateOf("") }

    val quickTestStreams = listOf(
        Triple("Big Buck Bunny (HLS 1080p)", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8", AppIcons.Wifi),
        Triple("Big Buck Bunny (MP4)", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4", AppIcons.FilmStrip),
        Triple("Sintel Trailer (MP4)", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4", AppIcons.Videocam),
        Triple("Jazz Radio Internet Stream", "https://icecast.walmradio.com:8443/jazz", AppIcons.MusicNote)
    )

    IosModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("network_stream_dialog")
    ) {
        KCSheetHeader(
            title = "Open Network Stream",
            onClose = onDismiss
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = streamUrl,
            onValueChange = { streamUrl = it },
            label = { Text("Stream URL (HTTP, HTTPS, HLS, DASH, MP4)") },
            placeholder = { Text("https://example.com/stream.m3u8") },
            singleLine = true,
            shape = KCShapes.TextField,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("stream_url_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = streamTitle,
            onValueChange = { streamTitle = it },
            label = { Text("Stream Title (Optional)") },
            placeholder = { Text("Live Broadcast") },
            singleLine = true,
            shape = KCShapes.TextField,
            modifier = Modifier.fillMaxWidth()
        )

        KCSectionLabel(title = "Quick test streams", topPadding = 16.dp)

        KCGroupedColumn {
            quickTestStreams.forEachIndexed { idx, (name, url, streamIcon) ->
                KCSettingRow(
                    icon = streamIcon,
                    title = name,
                    shape = KCShapes.groupedRowShape(idx, quickTestStreams.size),
                    showChevron = false,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        streamTitle = name
                        streamUrl = url
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = colors.muted)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (streamUrl.isNotBlank()) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPlayStream(streamTitle.ifBlank { "Network Stream" }, streamUrl.trim())
                    }
                },
                enabled = streamUrl.isNotBlank(),
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                ),
                modifier = Modifier.testTag("play_stream_button")
            ) {
                Text("Play", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
fun EqualizerDialog(
    selectedPreset: String,
    onDismiss: () -> Unit,
    onSelectPreset: (String) -> Unit
) {
    val colors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    val presets = listOf(
        "Flat (Studio Neutral)" to AppIcons.Equalizer,
        "Rock / Bass Boost" to AppIcons.VolumeUp,
        "Electronic / Synthwave" to AppIcons.AutoAwesome,
        "Vocal / Podcast Clarity" to AppIcons.Mic,
        "Cinema Surround 3D" to AppIcons.Headphones,
        "Acoustic / Classical" to AppIcons.MusicNote
    )

    IosModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("equalizer_dialog")
    ) {
        KCSheetHeader(
            title = "Audio Equalizer",
            onClose = onDismiss
        )

        Text(
            "Select an acoustic preset tailored for your headphones or speakers.",
            fontSize = 13.sp,
            color = colors.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        KCGroupedColumn {
            presets.forEachIndexed { idx, (preset, presetIcon) ->
                val isSelected = selectedPreset == preset
                KCRadioRow(
                    title = preset,
                    icon = presetIcon,
                    selected = isSelected,
                    shape = KCShapes.groupedRowShape(idx, presets.size),
                    onClick = { onSelectPreset(preset) }
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button(
                onClick = onDismiss,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.accent,
                    contentColor = colors.onAccent
                )
            ) {
                Text("Done", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
