package com.kclab.kcplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.AudioOutputRoute
import com.kclab.kcplayer.data.model.CodecRegistry
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.StartupBehavior
import com.kclab.kcplayer.data.model.VideoColorRange
import com.kclab.kcplayer.data.model.VideoColorSpace
import com.kclab.kcplayer.data.model.VideoEnhancerPreset
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
fun Codecs35SubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    val categories = remember {
        listOf("All") + CodecRegistry.allCodecs.map { it.category }.distinct()
    }
    val filteredCodecs = remember(searchQuery, selectedCategory) {
        CodecRegistry.allCodecs.filter { spec ->
            val matchesCat = selectedCategory == "All" || spec.category == selectedCategory
            val matchesSearch = searchQuery.isBlank() ||
                spec.name.contains(searchQuery, ignoreCase = true) ||
                spec.mimeType.contains(searchQuery, ignoreCase = true) ||
                spec.category.contains(searchQuery, ignoreCase = true)
            matchesCat && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "35 Supported Codecs", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    label = { Text("Search AV1, HEVC, DTS-HD, RealVideo, Opus...") },
                    leadingIcon = {
                        Icon(
                            imageVector = AppIcons.Search,
                            contentDescription = null,
                            tint = colors.text.copy(alpha = 0.85f)
                        )
                    },
                    singleLine = true,
                    shape = KCShapes.TextField,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    categories.forEach { cat ->
                        val selected = selectedCategory == cat
                        Surface(
                            shape = KCShapes.Pill,
                            color = if (selected) colors.accent else colors.card,
                            modifier = Modifier
                                .clip(KCShapes.Pill)
                                .clickable { selectedCategory = cat }
                        ) {
                            Text(
                                text = cat,
                                color = if (selected) colors.onAccent else colors.text,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.enabledCodecIds.size} of ${CodecRegistry.allCodecs.size} Codecs Selected",
                        color = colors.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { viewModel.setAllCodecsEnabled(false) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.card2,
                                contentColor = colors.text
                            ),
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Clear", color = colors.text, fontSize = 11.5.sp)
                        }
                        Button(
                            onClick = { viewModel.setAllCodecsEnabled(true) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) {
                            Text("Select All (35)", color = colors.onAccent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                SettingsGroupedCard {
                    filteredCodecs.forEachIndexed { idx, spec ->
                        if (idx > 0) SettingsGroupDivider()
                        val isChecked = uiState.enabledCodecIds.contains(spec.id)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setCodecEnabled(spec.id, !isChecked) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 10.dp)
                            ) {
                                Text(
                                    text = spec.name,
                                    color = colors.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${spec.category} • ${spec.mimeType}",
                                    color = colors.muted,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { viewModel.setCodecEnabled(spec.id, it) },
                                colors = CheckboxDefaults.colors(checkedColor = colors.accent)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DecoderPrioritySubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val activeEngine = uiState.defaultEngineMode

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Decoder Priority & Pipeline", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Primary Decoder Engine", topPadding = 4.dp)
                SettingsGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlaybackEngineMode.entries.forEach { mode ->
                            val selected = activeEngine == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KCShapes.Pill)
                                    .background(if (selected) colors.accent else colors.card2)
                                    .clickable { viewModel.setEngineMode(mode) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.shortLabel,
                                    color = if (selected) Color.White else colors.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("Decoder Fallback Priority Order")
                SettingsGroupedCard {
                    uiState.decoderPriorityOrder.forEachIndexed { idx, engineName ->
                        if (idx > 0) SettingsGroupDivider()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. $engineName",
                                color = colors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row {
                                IconButton(
                                    onClick = { if (idx > 0) viewModel.moveDecoderPriority(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.KeyboardArrowUp,
                                        contentDescription = "Move Up",
                                        tint = if (idx > 0) colors.text else colors.muted.copy(alpha = 0.45f)
                                    )
                                }
                                IconButton(
                                    onClick = { if (idx < uiState.decoderPriorityOrder.lastIndex) viewModel.moveDecoderPriority(idx, idx + 1) },
                                    enabled = idx < uiState.decoderPriorityOrder.lastIndex,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.KeyboardArrowDown,
                                        contentDescription = "Move Down",
                                        tint = if (idx < uiState.decoderPriorityOrder.lastIndex) colors.text else colors.muted.copy(alpha = 0.45f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("Pipeline Options")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Accelerate (Smooth 4K Mode)",
                        subtitle = "Slightly lowers quality so 4K videos play smoothly on non-4K devices",
                        checked = uiState.accelerateSmoothVideo,
                        onCheckedChange = { viewModel.setAccelerateSmoothVideo(it) },
                        modifier = Modifier.testTag("settings_accelerate_4k_switch")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Fast Keyframe Seek (4K / Long Files)",
                        subtitle = "Jump directly to nearest IDR keyframe when scrubbing",
                        checked = uiState.fastSeekLongVideos,
                        onCheckedChange = { viewModel.setEnableFastKeyframeSeek(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Prefer Extension / FFmpeg Renderers",
                        subtitle = "Prioritize bundled software & fallback renderers for rare codecs",
                        checked = uiState.preferExtensionRenderer,
                        onCheckedChange = { viewModel.setPreferExtensionRenderer(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Drop Late Frames on Lag",
                        subtitle = "Prevent A/V desync during high-bitrate spikes",
                        checked = uiState.allowFrameDrop,
                        onCheckedChange = { viewModel.setEnableFrameDropOnLag(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Hardware Audio Offload",
                        subtitle = "Save battery on long audio playback sessions",
                        checked = uiState.audioOffloadEnabled,
                        onCheckedChange = { viewModel.setEnableAudioOffload(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("Threading & Buffer")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "SW Decoder Threads: ${uiState.decoderThreadsCount}",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.decoderThreadsCount.toFloat(),
                            onValueChange = { viewModel.setDecoderThreads(it.toInt()) },
                            valueRange = 1f..8f,
                            steps = 6,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Playback Buffer Preset",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("Low Latency (15s)", "Balanced (45s)", "Large (90s)", "4K Ultra (180s)").forEach { preset ->
                                val selected = uiState.bufferSizePreset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setBufferSizePreset(preset) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = preset,
                                        color = if (selected) Color.White else colors.text,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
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
fun HdrColorSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val cfg = uiState.videoEnhancerConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "HDR, Dolby Vision & Color", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Dynamic Range", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "HDR10 / HLG Tone Mapping",
                        subtitle = "Expand dynamic range & highlight contrast for HDR streams",
                        checked = cfg.hdrEnabled,
                        onCheckedChange = { viewModel.setVideoEnhancerHdr(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Dolby Vision Support",
                        subtitle = "Enable Dolby Vision profile detection & dual-layer tone mapping",
                        checked = cfg.dolbyVisionEnabled,
                        onCheckedChange = { viewModel.setVideoEnhancerDolbyVision(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("Video Color Range")
                SettingsGroupedCard {
                    VideoColorRange.entries.forEachIndexed { idx, range ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = range.displayName,
                            selected = cfg.colorRange == range,
                            onClick = { viewModel.setVideoColorRange(range) }
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("Color Space Standard")
                SettingsGroupedCard {
                    VideoColorSpace.entries.forEachIndexed { idx, space ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = space.displayName,
                            selected = cfg.colorSpace == space,
                            onClick = { viewModel.setVideoColorSpace(space) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VideoFiltersSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val cfg = uiState.videoEnhancerConfig

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Video Enhancer & Filters", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Enhancer & Filters", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Enable Video Enhancer",
                        subtitle = "Apply hardware GPU color grading & picture enhancement",
                        checked = cfg.isEnabled,
                        onCheckedChange = { viewModel.setVideoEnhancerEnabled(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Picture Presets",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VideoEnhancerPreset.entries.forEach { preset ->
                                val selected = cfg.preset == preset
                                Box(
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.applyVideoEnhancerPreset(preset) }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = preset.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Deinterlacing",
                        subtitle = "Smooth interlaced broadcast/DVD MPEG-2 & 1080i streams",
                        checked = cfg.deinterlaceEnabled,
                        onCheckedChange = { viewModel.setVideoDeinterlace(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Deband Filter",
                        subtitle = "Reduce color gradient banding in compressed 8-bit videos",
                        checked = cfg.debandEnabled,
                        onCheckedChange = { viewModel.setVideoDeband(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("Picture Adjustments")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Denoise Strength (${(cfg.denoiseLevel * 100).toInt()}%)",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = cfg.denoiseLevel,
                            onValueChange = { viewModel.setVideoDenoise(it) },
                            valueRange = 0f..1f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                        Text(
                            text = "Brightness (${String.format("%+.2f", cfg.brightness)})",
                            color = colors.text,
                            fontSize = 13.5.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = cfg.brightness,
                            onValueChange = { viewModel.updateVideoEnhancer(cfg.copy(isEnabled = true, brightness = it)) },
                            valueRange = -0.4f..0.4f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                        Text(
                            text = "Contrast (${String.format("%.2f", cfg.contrast)}x)",
                            color = colors.text,
                            fontSize = 13.5.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = cfg.contrast,
                            onValueChange = { viewModel.updateVideoEnhancer(cfg.copy(isEnabled = true, contrast = it)) },
                            valueRange = 0.6f..1.8f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                        Text(
                            text = "Saturation (${String.format("%.2f", cfg.saturation)}x)",
                            color = colors.text,
                            fontSize = 13.5.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = cfg.saturation,
                            onValueChange = { viewModel.updateVideoEnhancer(cfg.copy(isEnabled = true, saturation = it)) },
                            valueRange = 0.0f..2.2f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                        Text(
                            text = "Sharpness (${(cfg.sharpness * 100).toInt()}%)",
                            color = colors.text,
                            fontSize = 13.5.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = cfg.sharpness,
                            onValueChange = { viewModel.updateVideoEnhancer(cfg.copy(isEnabled = true, sharpness = it)) },
                            valueRange = 0f..1f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AudioDspSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    playbackState: PlaybackState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val syncMs = playbackState.audioSyncOffsetMs

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Audio Effects, Crossfade & Sync", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Queue & Mix", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Default Shuffle",
                        subtitle = "Start music queues shuffled automatically",
                        checked = uiState.defaultShuffle,
                        onCheckedChange = { viewModel.setDefaultShuffle(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Default Repeat All",
                        subtitle = "Loop active queue continuously",
                        checked = uiState.defaultRepeat,
                        onCheckedChange = { viewModel.setDefaultRepeat(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Audio Crossfade: ${uiState.crossfadeSeconds}s",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.crossfadeSeconds.toFloat(),
                            onValueChange = { viewModel.setCrossfadeSeconds(it.toInt()) },
                            valueRange = 0f..12f,
                            steps = 11,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                        Text(
                            text = "Minimum Track Length Filter: ${uiState.minTrackLengthSeconds}s",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.minTrackLengthSeconds.toFloat(),
                            onValueChange = { viewModel.setMinTrackLengthSeconds(it.toInt()) },
                            valueRange = 0f..120f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (syncMs == 0) {
                                    "Audio Sync Offset: 0.00s"
                                } else {
                                    "Audio Sync Offset: ${String.format(java.util.Locale.US, "%+.2fs", syncMs / 1000f)}"
                                },
                                color = colors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { viewModel.playbackManager.setAudioSyncOffsetMs(0) }) {
                                Text("Reset", color = colors.text, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = syncMs.toFloat(),
                            onValueChange = {
                                val snapped = ((it / 50f).toInt()) * 50
                                viewModel.playbackManager.setAudioSyncOffsetMs(snapped)
                            },
                            valueRange = -5000f..5000f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }

            item {
                val context = androidx.compose.ui.platform.LocalContext.current
                SettingsSectionLabel("Studio Effects & Acoustic Engine")
                com.kclab.kcplayer.ui.components.VisualEqualizerAndDspPanel(
                    playbackState = playbackState,
                    viewModel = viewModel,
                    accentColor = colors.accent,
                    cardBg = colors.card,
                    cardAltBg = colors.card2,
                    borderColor = colors.border,
                    textColor = colors.text,
                    mutedColor = colors.muted,
                    onOpenSystemEq = { viewModel.openSystemEqualizer(context) },
                    showEqualizerCard = false,
                    showFullDspControls = true,
                    showAudioTracks = false
                )
            }
        }
    }
}

@Composable
fun AudioOutputSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    playbackState: PlaybackState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Output Route & Sleep Timer", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Audio Output Route", topPadding = 4.dp)
                SettingsGroupedCard {
                    AudioOutputRoute.entries.forEachIndexed { idx, route ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = route.displayName,
                            selected = playbackState.preferredAudioRoute == route,
                            onClick = { viewModel.playbackManager.setPreferredAudioRoute(route) }
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("DAC & Sleep Timer")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Exclusive Audio Mode (USB DAC / Direct)",
                        subtitle = "Minimize Android mixer resampling when DAC or HDMI is connected",
                        checked = playbackState.exclusiveAudioOutput,
                        onCheckedChange = { enabled ->
                            viewModel.playbackManager.setPreferredAudioRoute(playbackState.preferredAudioRoute, enabled)
                        }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Default Sleep Timer",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(0 to "Off", 15 to "15m", 30 to "30m", 45 to "45m", 60 to "60m", 90 to "90m").forEach { (mins, label) ->
                                val selected = uiState.defaultSleepTimerMinutes == mins
                                Box(
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setDefaultSleepTimerMinutes(mins) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "5-Second Smooth Sleep Fade-Out",
                        subtitle = "Gradually lower volume over 5 seconds before pausing on Sleep Timer",
                        checked = uiState.sleepTimerFadeOutEnabled,
                        onCheckedChange = { viewModel.setSleepTimerFadeOutEnabled(it) }
                    )
                }
            }
        }
    }
}

@Composable
fun LanguagesSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val audioLanguages = listOf("Original", "Auto", "Hindi", "English", "Japanese", "Korean", "Spanish", "Tamil", "Telugu", "Arabic", "French", "German")
    val subtitleLanguages = listOf("Auto", "English", "Hindi", "Off", "Japanese", "Korean", "Spanish", "Tamil", "Telugu", "Arabic", "French", "German")
    val appLanguages = listOf("System Default", "English", "Hindi", "Spanish", "Arabic")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Default Track & App Languages", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Multi-Track MKV/MP4 Auto-Selection", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Preferred Default Audio Language",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            audioLanguages.forEach { lang ->
                                val selected = uiState.preferredAudioLanguage == lang
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setPreferredAudioLanguage(lang) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lang,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Preferred Default Subtitle Language",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            subtitleLanguages.forEach { lang ->
                                val selected = uiState.preferredSubtitleLanguage == lang
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 44.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setPreferredSubtitleLanguage(lang) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = lang,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("App Interface Language")
                SettingsGroupedCard {
                    appLanguages.forEachIndexed { idx, lang ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = lang,
                            selected = uiState.appLanguage == lang,
                            onClick = { viewModel.setAppLanguage(lang) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StartupSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    var showResetConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Startup Tab & Behavior", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Default Start Tab", topPadding = 4.dp)
                SettingsGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(HomeSection.VIDEOS, HomeSection.MUSIC, HomeSection.TOOLS, HomeSection.SETTINGS).forEach { tab ->
                            val selected = uiState.defaultStartTab == tab
                            Box(
                                modifier = Modifier
                                    .clip(KCShapes.Pill)
                                    .background(if (selected) colors.accent else colors.card2)
                                    .clickable { viewModel.setDefaultStartTab(tab) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = tab.title,
                                    color = if (selected) Color.White else colors.text,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp
                                )
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("Launch Action (Startup Behavior)")
                SettingsGroupedCard {
                    StartupBehavior.entries.forEachIndexed { idx, behavior ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = behavior.displayName,
                            subtitle = behavior.subtitle,
                            selected = uiState.startupBehavior == behavior,
                            onClick = { viewModel.setStartupBehavior(behavior) }
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("Library & Reset")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Hide System Folders",
                        subtitle = "Exclude Android/data, cache, and hidden directories",
                        icon = AppIcons.Folder,
                        checked = uiState.hideSystemFolders,
                        onCheckedChange = { viewModel.setHideSystemFolders(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupItemRow(
                        icon = AppIcons.Refresh,
                        title = "Rescan All Device Media",
                        subtitle = "Refresh video & audio directories now",
                        onClick = { viewModel.scanAllMedia() }
                    )
                    SettingsGroupDivider()
                    SettingsGroupItemRow(
                        icon = AppIcons.Warning,
                        title = "Reset All Settings to Defaults",
                        subtitle = "Restore themes, codecs, equalizer & behavior",
                        onClick = { showResetConfirm = true }
                    )
                }
            }
        }
    }

    if (showResetConfirm) {
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset All Settings?", color = colors.text, fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.3).sp) },
            text = { Text("This restores default themes, codecs, equalizer, and playback behavior.", color = colors.muted, fontSize = 13.5.sp) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetAllSettings()
                        showResetConfirm = false
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF453A))
                ) {
                    Text("Reset", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel", color = colors.muted)
                }
            }
        )
    }
}

@Composable
fun NetworkProSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    var proxyInput by remember(uiState.networkProxy) { mutableStateOf(uiState.networkProxy) }
    var headersInput by remember(uiState.networkCustomHeaders) { mutableStateOf(uiState.networkCustomHeaders) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Network & Stream Engine", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Stream Buffer & Cache", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Stream Read-Ahead Buffer: ${uiState.networkBufferMs / 1000}s",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.networkBufferMs.toFloat(),
                            onValueChange = { viewModel.setNetworkProConfig(bufferMs = it.toInt()) },
                            valueRange = 5000f..300000f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Text(
                            text = "Max Cache Size: ${uiState.networkCacheMb} MB",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.networkCacheMb.toFloat(),
                            onValueChange = { viewModel.setNetworkProConfig(cacheMb = it.toInt()) },
                            valueRange = 16f..2048f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Text(
                            text = "Auto Reconnect Attempts: ${uiState.networkReconnectAttempts}",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.networkReconnectAttempts.toFloat(),
                            onValueChange = { viewModel.setNetworkProConfig(reconnectAttempts = it.toInt()) },
                            valueRange = 0f..15f,
                            steps = 14,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("Proxy & Custom HTTP Headers")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = proxyInput,
                            onValueChange = { proxyInput = it },
                            label = { Text("HTTP Proxy (host:port)") },
                            singleLine = true,
                            shape = KCShapes.TextField,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = headersInput,
                            onValueChange = { headersInput = it },
                            label = { Text("Custom Headers (Key: Value per line)") },
                            minLines = 3,
                            maxLines = 5,
                            shape = KCShapes.TextField,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                viewModel.setNetworkProConfig(proxy = proxyInput.trim(), customHeaders = headersInput.trim())
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Proxy & Headers", color = colors.onAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
