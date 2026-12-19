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
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun GestureSensitivityDialog(
    volumeSensitivity: Float,
    brightnessSensitivity: Float,
    seekSensitivity: Float,
    onVolumeSensitivityChanged: (Float) -> Unit,
    onBrightnessSensitivityChanged: (Float) -> Unit,
    onSeekSensitivityChanged: (Float) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current

    IosModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("gesture_sensitivity_dialog")
    ) {
        KCSheetHeader(
            title = "Gesture Sensitivity",
            onClose = onDismiss
        )

        Text(
            text = "Tune the responsiveness of swipe gestures on the video and audio player screens.",
            fontSize = 13.sp,
            color = kcColors.muted,
            modifier = Modifier.padding(horizontal = 4.dp)
        )

        Spacer(modifier = Modifier.height(14.dp))

        // iOS Segmented Preset Pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Precise" to 0.6f,
                "Standard" to 1.0f,
                "Fast" to 1.5f,
                "Ultra" to 2.0f
            ).forEach { (name, factor) ->
                val isSelected = kotlin.math.abs(volumeSensitivity - factor) < 0.05f &&
                    kotlin.math.abs(brightnessSensitivity - factor) < 0.05f

                Surface(
                    shape = KCShapes.Pill,
                    color = if (isSelected) kcColors.accent else kcColors.card2,
                    modifier = Modifier
                        .weight(1f)
                        .clip(KCShapes.Pill)
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onVolumeSensitivityChanged(factor)
                            onBrightnessSensitivityChanged(factor)
                            onSeekSensitivityChanged(factor)
                        }
                ) {
                    Text(
                        text = name,
                        fontSize = 12.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Bold,
                        color = if (isSelected) kcColors.onAccent else kcColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        IosGroupedCard(containerColor = kcColors.card2) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Volume Sensitivity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.VolumeUp, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Volume Swipe", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = kcColors.text)
                    }
                    Text("${String.format("%.2f", volumeSensitivity)}x", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                }
                EqualizerStyleSlider(
                    value = volumeSensitivity,
                    onValueChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onVolumeSensitivityChanged(it)
                    },
                    valueRange = 0.25f..2.50f,
                    steps = 17,
                    accentColor = kcColors.accent,
                    inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("volume_sensitivity_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Brightness Sensitivity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.BrightnessMedium, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Brightness Swipe", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = kcColors.text)
                    }
                    Text("${String.format("%.2f", brightnessSensitivity)}x", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                }
                EqualizerStyleSlider(
                    value = brightnessSensitivity,
                    onValueChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBrightnessSensitivityChanged(it)
                    },
                    valueRange = 0.25f..2.50f,
                    steps = 17,
                    accentColor = kcColors.accent,
                    inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("brightness_sensitivity_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Seek Sensitivity
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(AppIcons.FastForward, contentDescription = null, tint = kcColors.text, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Horizontal Seek", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp, color = kcColors.text)
                    }
                    Text("${String.format("%.2f", seekSensitivity)}x", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = kcColors.text)
                }
                EqualizerStyleSlider(
                    value = seekSensitivity,
                    onValueChange = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSeekSensitivityChanged(it)
                    },
                    valueRange = 0.50f..2.50f,
                    steps = 15,
                    accentColor = kcColors.accent,
                    inactiveTrackColor = kcColors.muted.copy(alpha = 0.24f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("seek_sensitivity_slider")
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onResetDefaults()
                },
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = kcColors.card2,
                    contentColor = kcColors.text
                ),
                modifier = Modifier.testTag("reset_gesture_sensitivity_button")
            ) {
                Icon(AppIcons.Restore, contentDescription = "Reset", modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Reset Defaults", fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = onDismiss,
                shape = KCShapes.Pill,
                colors = ButtonDefaults.buttonColors(
                    containerColor = kcColors.accent,
                    contentColor = kcColors.onAccent
                ),
                modifier = Modifier.testTag("confirm_gesture_sensitivity_button")
            ) {
                Text("Done", fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}
