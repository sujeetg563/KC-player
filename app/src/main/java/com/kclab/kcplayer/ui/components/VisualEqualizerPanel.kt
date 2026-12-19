package com.kclab.kcplayer.ui.components

import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.data.model.HeadphoneChannelEffect
import com.kclab.kcplayer.data.model.VoiceChangerPreset
import com.kclab.kcplayer.player.PlaybackState
import kotlin.math.roundToInt

private val eqFrequencies = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
private val eqPresets = com.kclab.kcplayer.player.EqualizerPresetCatalog.presetNames

@Composable
fun VisualEqualizerAndDspPanel(
    playbackState: PlaybackState,
    viewModel: KCPlayerViewModel,
    accentColor: Color,
    cardBg: Color,
    cardAltBg: Color,
    borderColor: Color,
    textColor: Color,
    mutedColor: Color,
    onOpenSystemEq: () -> Unit,
    showEqualizerCard: Boolean = true,
    showFullDspControls: Boolean = true,
    showAudioTracks: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bands = remember(playbackState.bandLevels) {
        (0..4).map { idx -> (playbackState.bandLevels[idx] ?: 0).coerceIn(-1500, 1500) }
    }
    val eqEnabled = playbackState.equalizerEnabled
    val activePreset = playbackState.equalizerPreset
    val onAccent = remember(accentColor) {
        if (accentColor.luminance() > 0.55f) Color.Black else Color.White
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Master Equalizer Card: Bezier Curve + Presets + 5 Vertical Faders
        if (showEqualizerCard) {
        Surface(
            shape = KCShapes.Card,
            color = cardBg,
            modifier = Modifier
                .fillMaxWidth()
                .clip(KCShapes.Card)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (eqEnabled) "Active • $activePreset" else "Bypassed (Off)",
                        color = if (eqEnabled) accentColor else mutedColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = cardAltBg,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = AppIcons.Equalizer,
                                    contentDescription = "Visual Equalizer",
                                    tint = textColor.copy(alpha = 0.85f),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        TextButton(
                            onClick = {
                                viewModel.playbackManager.setEqualizerPreset("Flat")
                                viewModel.setEqualizerPreset("Flat")
                            }
                        ) {
                            Icon(
                                imageVector = AppIcons.RestartAlt,
                                contentDescription = "Reset Equalizer",
                                tint = mutedColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Flat", color = mutedColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }

                        IosSwitch(
                            checked = eqEnabled,
                            onCheckedChange = { viewModel.playbackManager.setEqualizerEnabled(it) },
                            activeTrackColor = accentColor,
                            activeThumbColor = onAccent,
                            modifier = Modifier.testTag("eq_master_switch")
                        )
                    }
                }

                // Live Bezier Frequency Response Curve (dimmed when Equalizer is Off)
                Surface(
                    shape = KCShapes.Card,
                    color = cardAltBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(116.dp)
                        .clip(KCShapes.Card)
                        .alpha(if (eqEnabled) 1f else 0.36f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .width(36.dp)
                                .fillMaxHeight()
                                .padding(end = 6.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = "+15",
                                color = mutedColor.copy(alpha = 0.78f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Text(
                                text = "0 dB",
                                color = mutedColor.copy(alpha = 0.85f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                            Text(
                                text = "-15",
                                color = mutedColor.copy(alpha = 0.78f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .padding(horizontal = 6.dp)
                                .testTag("eq_bezier_curve_canvas")
                        ) {
                            val w = size.width
                            val h = size.height
                            val midY = h / 2f

                            // Grid lines (+15dB, 0dB, -15dB)
                            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                            drawLine(
                                color = mutedColor.copy(alpha = 0.25f),
                                start = Offset(0f, 0f),
                                end = Offset(w, 0f),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect
                            )
                            drawLine(
                                color = mutedColor.copy(alpha = 0.42f),
                                start = Offset(0f, midY),
                                end = Offset(w, midY),
                                strokeWidth = 1.2.dp.toPx(),
                                pathEffect = dashEffect
                            )
                            drawLine(
                                color = mutedColor.copy(alpha = 0.25f),
                                start = Offset(0f, h),
                                end = Offset(w, h),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dashEffect
                            )

                            val stepX = w / (bands.size - 1).coerceAtLeast(1)
                            val points = bands.mapIndexed { idx, levelMb ->
                                val norm = (levelMb.toFloat() / 1500f).coerceIn(-1f, 1f)
                                val x = idx * stepX
                                val y = midY - (norm * (h * 0.44f))
                                Offset(x, y)
                            }

                            if (points.size >= 2) {
                                val curvePath = Path().apply {
                                    moveTo(points.first().x, points.first().y)
                                    for (i in 0 until points.lastIndex) {
                                        val p0 = points[i]
                                        val p1 = points[i + 1]
                                        val ctrlX = (p0.x + p1.x) / 2f
                                        cubicTo(ctrlX, p0.y, ctrlX, p1.y, p1.x, p1.y)
                                    }
                                }

                                val fillPath = Path().apply {
                                    addPath(curvePath)
                                    lineTo(points.last().x, h)
                                    lineTo(points.first().x, h)
                                    close()
                                }

                                val activeColor = if (eqEnabled) accentColor else mutedColor
                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            activeColor.copy(alpha = 0.36f),
                                            activeColor.copy(alpha = 0.04f)
                                        )
                                    )
                                )
                                drawPath(
                                    path = curvePath,
                                    color = activeColor,
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                )

                                points.forEach { pt ->
                                    drawCircle(
                                        color = activeColor.copy(alpha = 0.30f),
                                        radius = 8.dp.toPx(),
                                        center = pt
                                    )
                                    drawCircle(
                                        color = Color.White,
                                        radius = 4.2.dp.toPx(),
                                        center = pt
                                    )
                                    drawCircle(
                                        color = activeColor,
                                        radius = 2.6.dp.toPx(),
                                        center = pt
                                    )
                                }
                            }
                        }
                    }
                }

                // Preset Chips Strip (dimmed when Equalizer is Off)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (eqEnabled) 1f else 0.40f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    eqPresets.forEach { preset ->
                        val selected = eqEnabled && (
                            activePreset.equals(preset, ignoreCase = true) ||
                                (preset == "Flat" && activePreset.startsWith("Flat", ignoreCase = true))
                            )
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (selected) accentColor else cardAltBg,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable {
                                    if (preset != "Custom") {
                                        viewModel.playbackManager.setEqualizerPreset(preset)
                                        viewModel.setEqualizerPreset(preset)
                                    }
                                }
                                .testTag("eq_preset_${preset.lowercase().replace(" ", "_")}")
                        ) {
                            Text(
                                text = preset,
                                color = if (selected) onAccent else textColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }

                // 5 Vertical Band Sliders (-15 dB .. +15 dB)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (eqEnabled) 1f else 0.45f)
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    bands.forEachIndexed { bandIdx, levelMb ->
                        val db = levelMb / 100f
                        val dbLabel = when {
                            levelMb > 0 -> "+${String.format("%.1f", db)}"
                            levelMb < 0 -> String.format("%.1f", db)
                            else -> "0.0"
                        }
                        VerticalEqBandFader(
                            freqLabel = eqFrequencies[bandIdx],
                            dbLabel = "${dbLabel}dB",
                            levelMb = levelMb,
                            enabled = eqEnabled,
                            accentColor = accentColor,
                            trackBgColor = cardAltBg,
                            textColor = textColor,
                            mutedColor = mutedColor,
                            onLevelChanged = { nextMb ->
                                viewModel.playbackManager.setEqualizerBandLevel(bandIdx, nextMb)
                                viewModel.setEqualizerPreset("Custom")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("eq_band_slider_$bandIdx")
                        )
                    }
                }
            }
        }
        }

        // Studio Effects & Voice DSP Card (3D Surround, Slow+Reverb, Voice Changer, Headphone L/R, Karaoke)
        if (showFullDspControls) {
            Surface(
                shape = KCShapes.Card,
                color = cardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
                    .testTag("music_studio_dsp_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Studio Effects & Voice DSP",
                                color = textColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp
                            )
                        }
                        TextButton(
                            onClick = { viewModel.playbackManager.resetAllMusicDspEffects() },
                            modifier = Modifier.testTag("dsp_reset_fx_button")
                        ) {
                            Text("Reset FX", color = mutedColor, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // 1. 3D Surround
                    DspSwitchRow(
                        title = "3D Surround Sound",
                        subtitle = "Spatial Haas acoustics & wide concert soundstage",
                        checked = playbackState.surround3DEnabled,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setSurround3D(it) }
                    )
                    if (playbackState.surround3DEnabled) {
                        DspSliderControl(
                            label = "3D Depth",
                            valueText = "${(playbackState.surround3DStrength * 100).roundToInt()}%",
                            value = playbackState.surround3DStrength,
                            valueRange = 0.1f..1f,
                            accentColor = accentColor,
                            textColor = textColor,
                            mutedColor = mutedColor,
                            onValueChange = { viewModel.playbackManager.setSurround3D(true, it) }
                        )
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.3f))

                    // 2. Slow + Reverb
                    DspSwitchRow(
                        title = "Slow + Reverb",
                        subtitle = "Dreamy 0.86× tempo with smooth hall reverb tail",
                        checked = playbackState.slowReverbEnabled,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setSlowReverb(it) }
                    )
                    if (playbackState.slowReverbEnabled) {
                        DspSliderControl(
                            label = "Reverb Mix",
                            valueText = "${(playbackState.reverbWetMix * 100).roundToInt()}%",
                            value = playbackState.reverbWetMix,
                            valueRange = 0.1f..0.85f,
                            accentColor = accentColor,
                            textColor = textColor,
                            mutedColor = mutedColor,
                            onValueChange = { viewModel.playbackManager.setSlowReverb(true, it) }
                        )
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.3f))

                    // 3. Voice Changer (Pitch / Formant Presets)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Voice Changer",
                                color = textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = playbackState.voiceChangerPreset.displayName,
                                color = if (playbackState.voiceChangerPreset != VoiceChangerPreset.NORMAL) accentColor else mutedColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            VoiceChangerPreset.values().forEach { preset ->
                                val selected = playbackState.voiceChangerPreset == preset
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (selected) accentColor else cardAltBg,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .clickable { viewModel.playbackManager.setVoiceChangerPreset(preset) }
                                        .testTag("voice_changer_${preset.name.lowercase()}")
                                ) {
                                    Text(
                                        text = preset.displayName,
                                        color = if (selected) onAccent else textColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.3f))

                    // 4. Headphone L/R Channel Effects
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Headphone L/R Effects",
                                color = textColor,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = playbackState.headphoneChannelEffect.displayName,
                                color = if (playbackState.headphoneChannelEffect != HeadphoneChannelEffect.NORMAL) accentColor else mutedColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            HeadphoneChannelEffect.values().forEach { effect ->
                                val selected = playbackState.headphoneChannelEffect == effect
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (selected) accentColor else cardAltBg,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .clickable { viewModel.playbackManager.setHeadphoneChannelEffect(effect) }
                                        .testTag("headphone_fx_${effect.name.lowercase()}")
                                ) {
                                    Text(
                                        text = effect.displayName,
                                        color = if (selected) onAccent else textColor,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.3f))

                    // 5. Karaoke (Vocal Suppression)
                    DspSwitchRow(
                        title = "Karaoke (Vocal Suppression)",
                        subtitle = "Suppress center vocals while keeping bass punchy",
                        checked = playbackState.karaokeEnabled,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setKaraokeMode(it) }
                    )
                    if (playbackState.karaokeEnabled) {
                        DspSliderControl(
                            label = "Vocal Reduction",
                            valueText = "${(playbackState.karaokeStrength * 100).roundToInt()}%",
                            value = playbackState.karaokeStrength,
                            valueRange = 0.2f..1f,
                            accentColor = accentColor,
                            textColor = textColor,
                            mutedColor = mutedColor,
                            onValueChange = { viewModel.playbackManager.setKaraokeMode(true, it) }
                        )
                    }
                }
            }
        }

        // Complete Audio DSP Controls (Always accessible both in Settings & in-player DSP sheet)
        if (showFullDspControls) {
            Surface(
                shape = KCShapes.Card,
                color = cardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Tune,
                            contentDescription = null,
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Audio DSP & Acoustic Engine",
                            color = textColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp
                        )
                    }

                    // Bass Boost (0..1000)
                    DspSliderControl(
                        label = "Bass Boost",
                        valueText = "${(playbackState.bassBoostStrength / 10)}%",
                        value = playbackState.bassBoostStrength.toFloat(),
                        valueRange = 0f..1000f,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onValueChange = { viewModel.playbackManager.setBassBoost(it.roundToInt()) }
                    )

                    // Volume Boost (1.0x..2.0x)
                    DspSliderControl(
                        label = "Volume Boost (Pre-Amp)",
                        valueText = "${(playbackState.volumeBoost * 100).roundToInt()}%",
                        value = playbackState.volumeBoost,
                        valueRange = 1.0f..2.0f,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onValueChange = { viewModel.playbackManager.setVolumeBoost(it) }
                    )

                    // Stereo Widening (0%..100%)
                    DspSliderControl(
                        label = "Stereo Widening",
                        valueText = "${(playbackState.stereoWidening * 100).roundToInt()}%",
                        value = playbackState.stereoWidening,
                        valueRange = 0f..1f,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onValueChange = { viewModel.playbackManager.setStereoWidening(it) }
                    )

                    // Audio Balance (-100% L .. 0 Center .. +100% R)
                    val balPct = (playbackState.channelBalance * 100).roundToInt()
                    val balText = when {
                        balPct < -2 -> "L ${-balPct}%"
                        balPct > 2 -> "R $balPct%"
                        else -> "Center"
                    }
                    DspSliderControl(
                        label = "Audio Balance (L / R)",
                        valueText = balText,
                        value = playbackState.channelBalance,
                        valueRange = -1f..1f,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onValueChange = {
                            val snapped = if (kotlin.math.abs(it) < 0.04f) 0f else it
                            viewModel.playbackManager.setChannelBalance(snapped)
                        }
                    )

                    // Audio Sync Offset (-5.0s .. +5.0s / -5000ms .. +5000ms) + quick ±100ms steppers
                    val syncMs = playbackState.audioSyncOffsetMs
                    val syncSecText = String.format(
                        java.util.Locale.US,
                        "%+.2fs (%+d ms)",
                        syncMs / 1000f,
                        syncMs
                    )
                    DspSliderControl(
                        label = "Audio Sync Offset",
                        valueText = if (syncMs == 0) "0.00s (In Sync)" else syncSecText,
                        value = syncMs.toFloat(),
                        valueRange = -5000f..5000f,
                        accentColor = accentColor,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onValueChange = {
                            val stepped = (kotlin.math.round(it / 50f) * 50f).roundToInt()
                            viewModel.playbackManager.setAudioSyncOffsetMs(stepped)
                        }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = { viewModel.playbackManager.setAudioSyncOffsetMs(syncMs - 100) },
                            color = cardAltBg,
                            shape = KCShapes.Pill,
                            modifier = Modifier.weight(1f).height(38.dp).clip(KCShapes.Pill)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("-100ms", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = { viewModel.playbackManager.setAudioSyncOffsetMs(0) },
                            color = cardAltBg,
                            shape = KCShapes.Pill,
                            modifier = Modifier.weight(1f).height(38.dp).clip(KCShapes.Pill)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("Sync 0.0s", color = accentColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        Surface(
                            onClick = { viewModel.playbackManager.setAudioSyncOffsetMs(syncMs + 100) },
                            color = cardAltBg,
                            shape = KCShapes.Pill,
                            modifier = Modifier.weight(1f).height(38.dp).clip(KCShapes.Pill)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("+100ms", color = textColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = borderColor.copy(alpha = 0.35f))

                    DspSwitchRow(
                        title = "Mono / Stereo Downmix",
                        subtitle = "Combine left & right channels into balanced mono",
                        checked = playbackState.downmixToMono,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setDownmixToMono(it) }
                    )

                    DspSwitchRow(
                        title = "Loudness Normalization",
                        subtitle = "Level volume peaks dynamically across tracks",
                        checked = playbackState.loudnessNormalizationEnabled,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setLoudnessNormalization(it) }
                    )

                    DspSwitchRow(
                        title = "Audio Passthrough / Offload",
                        subtitle = "Bypass software mixing for HDMI / DAC receivers",
                        checked = playbackState.audioPassthroughEnabled,
                        accentColor = accentColor,
                        onAccentColor = onAccent,
                        trackOffColor = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onCheckedChange = { viewModel.playbackManager.setAudioPassthrough(it) }
                    )

                    HorizontalDivider(color = borderColor.copy(alpha = 0.35f))

                    // Dual Bluetooth Audio Split & Multi-Device Output Routing
                    DualBluetoothAudioSplitSection(
                        channelBalance = playbackState.channelBalance,
                        accentColor = accentColor,
                        onAccent = onAccent,
                        cardAltBg = cardAltBg,
                        textColor = textColor,
                        mutedColor = mutedColor,
                        onSetBalance = { viewModel.playbackManager.setChannelBalance(it) }
                    )
                }
            }
        }

        // In-player Audio Track Selection (if stream/video has audio tracks)
        if (showAudioTracks && playbackState.availableAudioTracks.isNotEmpty()) {
            Surface(
                shape = KCShapes.Card,
                color = cardBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(KCShapes.Card)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Audiotrack,
                            contentDescription = null,
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Audio Track Selection",
                            color = textColor,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.5.sp
                        )
                    }
                    playbackState.availableAudioTracks.forEach { track ->
                        Surface(
                            shape = KCShapes.Card,
                            color = if (track.isSelected) accentColor else cardAltBg,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(KCShapes.Card)
                                .clickable { viewModel.playbackManager.selectAudioTrack(track.index) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = track.name,
                                    color = if (track.isSelected) onAccent else textColor,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${track.channels} • ${track.codec}",
                                    color = if (track.isSelected) onAccent.copy(alpha = 0.72f) else mutedColor,
                                    fontSize = 11.sp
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
private fun VerticalEqBandFader(
    freqLabel: String,
    dbLabel: String,
    levelMb: Int,
    enabled: Boolean,
    accentColor: Color,
    trackBgColor: Color,
    textColor: Color,
    mutedColor: Color,
    onLevelChanged: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = ((levelMb + 1500f) / 3000f).coerceIn(0f, 1f)
    val activeTint = if (enabled) accentColor else mutedColor

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = dbLabel,
            color = if (enabled && levelMb != 0) activeTint else mutedColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )

        BoxWithConstraints(
            modifier = Modifier
                .width(48.dp)
                .height(148.dp)
                .clip(KCShapes.Pill)
                .pointerInput(enabled) {
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    detectTapGestures { offset ->
                        val frac = (1f - (offset.y / h)).coerceIn(0f, 1f)
                        val nextMb = ((frac * 3000f) - 1500f).roundToInt().coerceIn(-1500, 1500)
                        onLevelChanged(nextMb)
                    }
                }
                .pointerInput(enabled) {
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        val frac = (1f - (change.position.y / h)).coerceIn(0f, 1f)
                        val nextMb = ((frac * 3000f) - 1500f).roundToInt().coerceIn(-1500, 1500)
                        onLevelChanged(nextMb)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val heightPx = with(density) { maxHeight.toPx() }
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackW = 6.dp.toPx()
                val centerX = size.width / 2f
                val left = centerX - trackW / 2f
                val padV = 10.dp.toPx()
                val usableH = (size.height - padV * 2f).coerceAtLeast(1f)
                val midY = padV + usableH / 2f
                val thumbY = padV + usableH * (1f - fraction)

                // Background rail
                drawRoundRect(
                    color = trackBgColor,
                    topLeft = Offset(left, padV),
                    size = Size(trackW, usableH),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // Active fill from center (0 dB) to thumbY
                val fillTop = minOf(midY, thumbY)
                val fillBottom = maxOf(midY, thumbY)
                drawRoundRect(
                    color = activeTint.copy(alpha = 0.85f),
                    topLeft = Offset(left, fillTop),
                    size = Size(trackW, (fillBottom - fillTop).coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(trackW / 2f, trackW / 2f)
                )

                // 0dB tick mark
                drawLine(
                    color = mutedColor.copy(alpha = 0.45f),
                    start = Offset(centerX - 10.dp.toPx(), midY),
                    end = Offset(centerX + 10.dp.toPx(), midY),
                    strokeWidth = 1.dp.toPx()
                )

                // Thumb handle
                drawCircle(
                    color = activeTint.copy(alpha = 0.25f),
                    radius = 12.dp.toPx(),
                    center = Offset(centerX, thumbY.coerceIn(padV, padV + usableH))
                )
                drawCircle(
                    color = Color.White,
                    radius = 7.dp.toPx(),
                    center = Offset(centerX, thumbY.coerceIn(padV, padV + usableH))
                )
                drawCircle(
                    color = activeTint,
                    radius = 4.dp.toPx(),
                    center = Offset(centerX, thumbY.coerceIn(padV, padV + usableH))
                )
            }
        }

        Text(
            text = freqLabel,
            color = textColor,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun DspSliderControl(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    textColor: Color,
    mutedColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = textColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = valueText,
                color = accentColor,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        EqualizerStyleSlider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            accentColor = accentColor,
            inactiveTrackColor = mutedColor.copy(alpha = 0.24f),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun EqualizerStyleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = com.kclab.kcplayer.ui.theme.KCTheme.colors.accent,
    inactiveTrackColor: Color = com.kclab.kcplayer.ui.theme.KCTheme.colors.muted.copy(alpha = 0.24f),
    compact: Boolean = false
) {
    val safeStart = valueRange.start
    val safeEnd = valueRange.endInclusive
    val span = (safeEnd - safeStart).takeIf { it > 0.00001f } ?: 1f
    val clamped = value.coerceIn(safeStart, safeEnd)
    val fraction = ((clamped - safeStart) / span).coerceIn(0f, 1f)
    val trackHeight = if (compact) 3.5.dp else 4.5.dp
    val thumbSize = if (compact) 14.dp else 16.dp
    val activeTint = if (enabled) accentColor else inactiveTrackColor

    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val lastHapticBucket = remember { androidx.compose.runtime.mutableIntStateOf(-1) }

    Slider(
        value = clamped,
        onValueChange = { nextVal ->
            val nextFrac = ((nextVal.coerceIn(safeStart, safeEnd) - safeStart) / span).coerceIn(0f, 1f)
            val bucket = (nextFrac * 24f).roundToInt()
            if (bucket != lastHapticBucket.intValue) {
                lastHapticBucket.intValue = bucket
                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            }
            onValueChange(nextVal)
        },
        onValueChangeFinished = {
            lastHapticBucket.intValue = -1
            onValueChangeFinished?.invoke()
        },
        enabled = enabled,
        valueRange = valueRange,
        steps = steps,
        colors = SliderDefaults.colors(
            thumbColor = Color.White,
            activeTrackColor = activeTint,
            inactiveTrackColor = inactiveTrackColor
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(thumbSize + 6.dp)
                    .clip(CircleShape)
                    .background(activeTint.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .clip(CircleShape)
                        .background(activeTint)
                        .padding(2.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
        },
        track = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(trackHeight)
                    .clip(CircleShape)
                    .background(inactiveTrackColor)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(trackHeight)
                        .clip(CircleShape)
                        .background(activeTint)
                )
            }
        },
        modifier = modifier
    )
}

@Composable
fun EqualizerStyleProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    accentColor: Color = com.kclab.kcplayer.ui.theme.KCTheme.colors.accent,
    inactiveTrackColor: Color = com.kclab.kcplayer.ui.theme.KCTheme.colors.muted.copy(alpha = 0.24f),
    trackHeight: androidx.compose.ui.unit.Dp = 2.5.dp,
    showThumb: Boolean = true
) {
    val clamped = progress.coerceIn(0f, 1f)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val tH = 2.5.dp.toPx().coerceAtMost(h)
        val topY = (h - tH) / 2f
        val corner = CornerRadius(tH / 2f, tH / 2f)

        drawRoundRect(
            color = inactiveTrackColor,
            topLeft = Offset(0f, topY),
            size = Size(w, tH),
            cornerRadius = corner
        )

        val fillW = (w * clamped).coerceIn(0f, w)
        if (fillW > 0f) {
            drawRoundRect(
                color = accentColor,
                topLeft = Offset(0f, topY),
                size = Size(fillW, tH),
                cornerRadius = corner
            )
        }

        if (showThumb && clamped > 0.005f) {
            val cy = h / 2f
            val thumbR = (6.dp.toPx()).coerceAtMost(h / 2f)
            val cx = fillW.coerceIn(thumbR, (w - thumbR).coerceAtLeast(thumbR))
            drawCircle(
                color = accentColor,
                radius = thumbR,
                center = Offset(cx, cy)
            )
        }
    }
}

@Composable
fun UnifiedBottomSheetDragHandle(
    color: Color = com.kclab.kcplayer.ui.theme.KCTheme.colors.textSecondary.copy(alpha = 0.35f)
) {
    IosSheetDragHandle(color = color)
}

@Composable
private fun DspSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    trackOffColor: Color,
    textColor: Color,
    mutedColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                color = textColor,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = subtitle,
                color = mutedColor,
                fontSize = 10.5.sp,
                lineHeight = 14.sp
            )
        }
        IosSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            activeTrackColor = accentColor,
            activeThumbColor = onAccentColor
        )
    }
}

@Composable
private fun DualBluetoothAudioSplitSection(
    channelBalance: Float,
    accentColor: Color,
    onAccent: Color,
    cardAltBg: Color,
    textColor: Color,
    mutedColor: Color,
    onSetBalance: (Float) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var dualSplitEnabled by remember { mutableStateOf(false) }
    var splitModeIndex by remember { mutableStateOf(0) } // 0 = Stereo Dual, 1 = L-Only, 2 = R-Only

    val btDeviceNames = remember {
        runCatching {
            val am = context.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M && am != null) {
                am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
                    .filter { dev ->
                        dev.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            dev.type == android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
                                (dev.type == android.media.AudioDeviceInfo.TYPE_BLE_HEADSET ||
                                    dev.type == android.media.AudioDeviceInfo.TYPE_BLE_SPEAKER))
                    }
                    .mapNotNull { it.productName?.toString()?.takeIf { n -> n.isNotBlank() } }
                    .distinct()
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dual_bluetooth_split_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = AppIcons.Bluetooth,
                    contentDescription = null,
                    tint = if (dualSplitEnabled) accentColor else textColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = "Dual Bluetooth Audio Split",
                        color = textColor,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (btDeviceNames.isNotEmpty()) {
                            "Connected: ${btDeviceNames.joinToString(", ")}"
                        } else {
                            "Route audio to dual BT earbuds or split L/R channels"
                        },
                        color = mutedColor,
                        fontSize = 10.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IosSwitch(
                checked = dualSplitEnabled,
                onCheckedChange = { enabled ->
                    dualSplitEnabled = enabled
                    if (!enabled) {
                        splitModeIndex = 0
                        onSetBalance(0f)
                    }
                },
                activeTrackColor = accentColor,
                activeThumbColor = onAccent
            )
        }

        if (dualSplitEnabled) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Dual L+R", "Left BT", "Right BT").forEachIndexed { idx, label ->
                    val selected = splitModeIndex == idx
                    Surface(
                        onClick = {
                            splitModeIndex = idx
                            when (idx) {
                                0 -> onSetBalance(0f)
                                1 -> onSetBalance(-0.85f)
                                2 -> onSetBalance(0.85f)
                            }
                        },
                        color = if (selected) accentColor else cardAltBg,
                        shape = KCShapes.Pill,
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(KCShapes.Pill)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color = if (selected) onAccent else textColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        Surface(
            onClick = {
                val opened = runCatching {
                    val intent = android.content.Intent("com.android.systemui.action.LAUNCH_MEDIA_OUTPUT_DIALOG").apply {
                        putExtra("package_name", context.packageName)
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (!opened) {
                    runCatching {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    }
                }
            },
            color = cardAltBg,
            shape = KCShapes.Pill,
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(KCShapes.Pill)
                .testTag("open_bt_output_switcher_button")
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = AppIcons.Bluetooth,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Bluetooth Audio Output Switcher",
                    color = textColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}


