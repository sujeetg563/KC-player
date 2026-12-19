package com.kclab.kcplayer.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.AccentColorOption
import com.kclab.kcplayer.data.model.AudioFocusBehavior
import com.kclab.kcplayer.data.model.GradientColorOption
import com.kclab.kcplayer.data.model.PlayerOrientationMode
import com.kclab.kcplayer.data.model.ResumePlaybackMode
import com.kclab.kcplayer.data.model.VerticalSwipeAction
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme

@Composable
internal fun SettingsToggleItemCard(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    SettingsGroupedCard {
        SettingsGroupSwitchRow(
            title = title,
            subtitle = subtitle,
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
fun ThemeAccentSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    var customAccentInput by remember(uiState.customAccentHex) {
        mutableStateOf(String.format("#%06X", 0xFFFFFFL and uiState.customAccentHex))
    }
    var customGradStartInput by remember(uiState.customGradientStartHex) {
        mutableStateOf(String.format("#%06X", 0xFFFFFFL and uiState.customGradientStartHex))
    }
    var customGradEndInput by remember(uiState.customGradientEndHex) {
        mutableStateOf(String.format("#%06X", 0xFFFFFFL and uiState.customGradientEndHex))
    }

    fun parseColorHex(raw: String): Long? {
        val cleaned = raw.trim().removePrefix("#")
        if (cleaned.length != 6 && cleaned.length != 8) return null
        val parsed = cleaned.toLongOrNull(16) ?: return null
        return if (cleaned.length == 6) (0xFF000000L or parsed) else parsed
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Accent & Gradient Colors", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Accent Color Swatches", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AccentColorOption.entries.forEach { option ->
                                val swatchColor = if (option == AccentColorOption.CUSTOM) {
                                    Color(uiState.customAccentHex)
                                } else {
                                    Color(option.hex)
                                }
                                val selected = uiState.accentColor == option
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { viewModel.setAccentColor(option) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .then(
                                                if (selected) Modifier.border(2.5.dp, colors.text, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(AppIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(option.displayName.substringBefore(" "), color = colors.muted, fontSize = 10.sp)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = customAccentInput,
                                onValueChange = { customAccentInput = it },
                                label = { Text("Custom Hex (#RRGGBB)") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    parseColorHex(customAccentInput)?.let { hex ->
                                        viewModel.setCustomAccentColor(hex)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                shape = KCShapes.Pill
                            ) {
                                Text("Apply", color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("Background Gradient Swatches")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            GradientColorOption.entries.forEach { grad ->
                                val startC = if (grad == GradientColorOption.CUSTOM) Color(uiState.customGradientStartHex) else Color(grad.startHex)
                                val endC = if (grad == GradientColorOption.CUSTOM) Color(uiState.customGradientEndHex) else Color(grad.endHex)
                                val selected = uiState.gradientColor == grad
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.clickable { viewModel.setGradientColor(grad) }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(Brush.linearGradient(listOf(startC, endC)))
                                            .then(
                                                if (selected) Modifier.border(2.5.dp, colors.text, CircleShape)
                                                else Modifier
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(AppIcons.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(grad.displayName.substringBefore(" "), color = colors.muted, fontSize = 10.sp)
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customGradStartInput,
                                onValueChange = { customGradStartInput = it },
                                label = { Text("Top Hex") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = customGradEndInput,
                                onValueChange = { customGradEndInput = it },
                                label = { Text("Bottom Hex") },
                                singleLine = true,
                                shape = KCShapes.TextField,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = {
                                val s = parseColorHex(customGradStartInput)
                                val e = parseColorHex(customGradEndInput)
                                if (s != null && e != null) {
                                    viewModel.setCustomGradientColors(s, e)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.accent,
                                contentColor = colors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Apply Custom Gradient", color = colors.onAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BadgesUiSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Thumbnails & Badges", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Thumbnails", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Show Thumbnails",
                        subtitle = "Render video preview frames and album cover artwork",
                        checked = uiState.showThumbnails,
                        onCheckedChange = { viewModel.setShowThumbnails(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Thumbnail Size Preset",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf("S" to "Small", "M" to "Medium", "L" to "Large").forEach { (key, label) ->
                                val selected = uiState.thumbnailSize == key
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setThumbnailSize(key) }
                                        .padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$key • $label",
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                SettingsSectionLabel("Card Badges")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Show File Size Badge",
                        subtitle = "Display MB / GB storage size on cards",
                        checked = uiState.showFileSizeBadge,
                        onCheckedChange = { viewModel.setShowFileSizeBadge(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Duration Badge",
                        subtitle = "Display playback runtime on thumbnails",
                        checked = uiState.showDurationBadge,
                        onCheckedChange = { viewModel.setShowDurationBadge(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Resolution Badge",
                        subtitle = "Display HD / FHD / 4K quality tags",
                        checked = uiState.showResolutionBadge,
                        onCheckedChange = { viewModel.setShowResolutionBadge(it) }
                    )
                }
            }
        }
    }
}

@Composable
fun SubtitleStyleSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val playbackState by viewModel.playbackState.collectAsState()
    val subCfg = playbackState.subtitleConfig
    val charsets = listOf("Auto", "UTF-8", "UTF-16", "ISO-8859-1", "Windows-1252", "Windows-1256")
    val fonts = listOf("System Sans", "Roboto", "Serif", "Monospace")
    val colorOptions = listOf(
        0xFFFFFFFFL to "White",
        0xFFFFEB3BL to "Yellow",
        0xFF00E5FFL to "Cyan",
        0xFF69F0AEL to "Green",
        0xFFFFAB40L to "Orange",
        0xFFFF80ABL to "Pink"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Freehand Subtitle & OSD Styling", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Live Subtitle Preview & Styling", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(82.dp)
                                .clip(KCShapes.Card)
                                .background(Color(0xFF141824))
                                .border(1.dp, colors.border, KCShapes.Card),
                            contentAlignment = Alignment.Center
                        ) {
                            val bgAlpha = subCfg.backgroundOpacity.coerceIn(0f, 1f)
                            Surface(
                                shape = MaterialTheme.shapes.small,
                                color = Color.Black.copy(alpha = bgAlpha),
                                border = if (bgAlpha >= 0.05f) BorderStroke(0.8.dp, Color.White.copy(alpha = 0.2f)) else null
                            ) {
                                Text(
                                    text = "Sample Subtitle Preview • ${subCfg.textSizeSp.toInt()}sp",
                                    color = Color(subCfg.textColorArgb),
                                    fontSize = subCfg.textSizeSp.coerceIn(12f, 28f).sp,
                                    fontWeight = FontWeight.SemiBold,
                                    style = androidx.compose.ui.text.TextStyle(
                                        shadow = if (subCfg.outlineStrokeEnabled) {
                                            androidx.compose.ui.graphics.Shadow(
                                                color = Color.Black,
                                                offset = Offset(2f, 2f),
                                                blurRadius = 6f
                                            )
                                        } else null
                                    ),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Subtitle Font Size",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${subCfg.textSizeSp.toInt()} sp",
                                color = colors.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = subCfg.textSizeSp.coerceIn(12f, 36f),
                            onValueChange = { viewModel.saveLiveSubtitleStyling(textSizeSp = it) },
                            valueRange = 12f..36f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Background Box Opacity",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${(subCfg.backgroundOpacity * 100).toInt()}%",
                                color = colors.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = subCfg.backgroundOpacity.coerceIn(0f, 1f),
                            onValueChange = { viewModel.saveLiveSubtitleStyling(bgOpacity = it) },
                            valueRange = 0f..1f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Vertical Position Offset",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${if (subCfg.verticalPositionOffsetDp >= 0) "+" else ""}${subCfg.verticalPositionOffsetDp.toInt()} dp",
                                color = colors.accent,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = subCfg.verticalPositionOffsetDp.coerceIn(-24f, 120f),
                            onValueChange = { viewModel.saveLiveSubtitleStyling(verticalOffsetDp = it) },
                            valueRange = -24f..120f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Text(
                            text = "Subtitle Text Color",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            colorOptions.forEach { (argb, label) ->
                                val selected = !subCfg.useDynamicTextColor && subCfg.textColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                        .clip(KCShapes.Pill)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) colors.accent else Color.Black.copy(alpha = 0.25f),
                                            shape = KCShapes.Pill
                                        )
                                        .clickable {
                                            viewModel.playbackManager.setSubtitleDynamicTextColor(false)
                                            viewModel.saveLiveSubtitleStyling(textColorArgb = argb)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = AppIcons.Check,
                                            contentDescription = label,
                                            tint = Color.Black,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Outline / Shadow Stroke",
                        subtitle = "Render high-contrast dark drop shadow around subtitle text",
                        checked = subCfg.outlineStrokeEnabled,
                        onCheckedChange = { viewModel.saveLiveSubtitleStyling(outlineStroke = it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Enable Subtitles by Default",
                        subtitle = "Auto-load matching SRT/ASS/VTT tracks when playback starts",
                        checked = uiState.subtitleDefaultEnabled,
                        onCheckedChange = { viewModel.setSubtitleDefaultEnabled(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("On-Screen Display (OSD) Corner Status Badges")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Timer,
                        title = "Show Current Clock Time",
                        subtitle = "Display live system time in top-right OSD corner pill",
                        checked = uiState.osdShowClock,
                        onCheckedChange = { viewModel.setOsdShowClock(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.SettingsBrightness,
                        title = "Show Battery Percentage",
                        subtitle = "Display live battery level in top-right OSD corner pill",
                        checked = uiState.osdShowBattery,
                        onCheckedChange = { viewModel.setOsdShowBattery(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Memory,
                        title = "Show Active Decoder HW/SW Badge",
                        subtitle = "Display active HW / SW / SW PRO decoder badge in top-right OSD corner",
                        checked = uiState.osdShowDecoderBadge,
                        onCheckedChange = { viewModel.setOsdShowDecoderBadge(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("Subtitle Encoding Charset")
                SettingsGroupedCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        charsets.forEach { cs ->
                            val selected = uiState.subtitleEncodingCharset == cs
                            Box(
                                modifier = Modifier
                                    .heightIn(min = 44.dp)
                                    .clip(KCShapes.Pill)
                                    .background(if (selected) colors.accent else colors.card2)
                                    .clickable { viewModel.setSubtitleEncodingCharset(cs) }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = cs,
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

            item {
                SettingsSectionLabel("Subtitle Font Fallback")
                SettingsGroupedCard {
                    fonts.forEachIndexed { idx, font ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = font,
                            selected = uiState.subtitleFontFallback == font,
                            onClick = { viewModel.setSubtitleFontFallback(font) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun PlaybackBehaviorSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val shortcutLabels = remember {
        mapOf(
            "subtitle" to "Subtitle Selector",
            "audio" to "Audio Track Selector",
            "play_as_short" to "See as Short",
            "play_as_audio" to "Background Audio Only",
            "bookmark" to "Timestamp Bookmarks",
            "ab_repeat" to "A-B Repeat Loop",
            "pip" to "Picture-in-Picture (PiP)",
            "screenshot" to "Capture Frame Screenshot",
            "sleep_timer" to "Sleep Timer",
            "vr_360" to "360° VR Mode",
            "aspect" to "Aspect Ratio Mode",
            "speed" to "Playback Speed",
            "equalizer" to "Equalizer",
            "audio_dsp" to "Audio DSP Studio",
            "enhancer" to "Video Enhancer",
            "decoder" to "HW/SW Decoder Switch",
            "lock" to "Touch Lock",
            "rotate" to "Screen Rotation",
            "mute" to "Quick Mute"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Playback, Gestures & Shortcuts", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Orientation & Resume Rules", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Player Orientation Mode",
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
                            PlayerOrientationMode.entries.forEach { mode ->
                                val selected = uiState.playerOrientationMode == mode
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setPlayerOrientationMode(mode) }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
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
                            text = "Default Resume Mode",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ResumePlaybackMode.entries.forEach { mode ->
                                val selected = uiState.defaultResumeMode == mode
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setDefaultResumeMode(mode) }
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = mode.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Auto-Play Next Video",
                        subtitle = "Advance seamlessly through folder/playlist queue",
                        checked = uiState.autoPlayNext,
                        onCheckedChange = { viewModel.setAutoPlayNext(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Auto Picture-in-Picture (PiP)",
                        subtitle = "Enter floating PiP automatically on Home gesture",
                        checked = uiState.autoPipEnabled,
                        onCheckedChange = { viewModel.setAutoPipEnabled(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Keep Screen On",
                        subtitle = "Prevent display sleep while video is playing",
                        checked = uiState.keepScreenOn,
                        onCheckedChange = { viewModel.setKeepScreenOn(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Background Video Audio",
                        subtitle = "Continue playing video soundtrack when minimized or locked",
                        checked = uiState.isBackgroundVideoEnabled,
                        onCheckedChange = { viewModel.setBackgroundVideoEnabled(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel("Freehand Custom Gesture Mapping")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Swipe Gestures Enabled",
                        subtitle = "Enable vertical & horizontal touch gestures on the player canvas",
                        checked = uiState.swipeGesturesEnabled,
                        onCheckedChange = { viewModel.setSwipeGesturesEnabled(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Left Vertical Swipe",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                VerticalSwipeAction.BRIGHTNESS,
                                VerticalSwipeAction.SEEK,
                                VerticalSwipeAction.OFF
                            ).forEach { action ->
                                val selected = uiState.leftVerticalSwipeAction == action
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setLeftVerticalSwipeAction(action) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = action.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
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
                            text = "Right Vertical Swipe",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                VerticalSwipeAction.VOLUME,
                                VerticalSwipeAction.BRIGHTNESS,
                                VerticalSwipeAction.OFF
                            ).forEach { action ->
                                val selected = uiState.rightVerticalSwipeAction == action
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setRightVerticalSwipeAction(action) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = action.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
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
                            text = "Double-Tap Seek Interval: ${uiState.doubleTapSeekSeconds}s",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                val selected = uiState.doubleTapSeekSeconds == sec
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setDoubleTapSeekSeconds(sec) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${sec}s",
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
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
                            text = "Long-Press Fast Speed: ${uiState.longPressSpeed}x",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(1.5f, 2.0f, 3.0f).forEach { spd ->
                                val selected = kotlin.math.abs(uiState.longPressSpeed - spd) < 0.05f
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setLongPressSpeed(spd) }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "${spd}x",
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Remember Custom Brightness",
                        subtitle = "Keep last video brightness level across sessions",
                        checked = uiState.rememberBrightness,
                        onCheckedChange = { viewModel.setRememberBrightness(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Seek Gesture Sensitivity (${String.format("%.1f", uiState.seekGestureSensitivity)}x)",
                            color = colors.text,
                            fontSize = 14.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.seekGestureSensitivity,
                            onValueChange = { viewModel.setGestureSeekSensitivity(it) },
                            valueRange = 0.3f..2.5f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Text(
                            text = "Volume Gesture Sensitivity (${String.format("%.1f", uiState.volumeGestureSensitivity)}x)",
                            color = colors.text,
                            fontSize = 14.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.volumeGestureSensitivity,
                            onValueChange = { viewModel.setGestureVolumeSensitivity(it) },
                            valueRange = 0.3f..2.5f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )

                        Text(
                            text = "Brightness Gesture Sensitivity (${String.format("%.1f", uiState.brightnessGestureSensitivity)}x)",
                            color = colors.text,
                            fontSize = 14.sp
                        )
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.brightnessGestureSensitivity,
                            onValueChange = { viewModel.setGestureBrightnessSensitivity(it) },
                            valueRange = 0.3f..2.5f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("Pro Audio Behavior & Volume Boost Limit")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Auto-Pause on Headphone Unplug",
                        subtitle = "Pause playback automatically if wired or Bluetooth headphones disconnect",
                        checked = uiState.autoPauseOnHeadphoneUnplug,
                        onCheckedChange = { viewModel.setAutoPauseOnHeadphoneUnplug(it) }
                    )
                    SettingsGroupDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Audio Focus on Calls / Notifications",
                            color = colors.text,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AudioFocusBehavior.entries.forEach { behavior ->
                                val selected = uiState.audioFocusBehavior == behavior
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setAudioFocusBehavior(behavior) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = behavior.displayName,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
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
                                text = "Software Volume Boost Limit",
                                color = colors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Text(
                                text = "${uiState.maxVolumeBoostPercent}%",
                                color = colors.accent,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp
                            )
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = uiState.maxVolumeBoostPercent.toFloat().coerceIn(100f, 200f),
                            onValueChange = { raw ->
                                val stepped = ((raw / 10f).toInt() * 10).coerceIn(100, 200)
                                viewModel.setMaxVolumeBoostPercent(stepped)
                            },
                            valueRange = 100f..200f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }

            item {
                SettingsSectionLabel("Custom Shortcut Row Order (Top 5 Quick Icons)")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "The first 5 shortcuts appear directly in the player's collapsed top shortcut bar. Use Up/Down arrows to reorder.",
                            color = colors.muted,
                            fontSize = 12.sp
                        )
                    }
                    SettingsGroupDivider()
                    val orderList = uiState.videoPlayerShortcutOrder
                    orderList.forEachIndexed { idx, key ->
                        if (idx > 0) SettingsGroupDivider()
                        val isTopFive = idx < 5
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (isTopFive) colors.accent else colors.card2
                                ) {
                                    Text(
                                        text = if (isTopFive) "TOP ${idx + 1}" else "#${idx + 1}",
                                        color = if (isTopFive) Color.White else colors.muted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = shortcutLabels[key] ?: key.replace("_", " ").replaceFirstChar { it.uppercase() },
                                    color = colors.text,
                                    fontWeight = if (isTopFive) FontWeight.SemiBold else FontWeight.Bold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { if (idx > 0) viewModel.moveVideoPlayerShortcut(idx, idx - 1) },
                                    enabled = idx > 0,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.KeyboardArrowUp,
                                        contentDescription = "Move Shortcut Up",
                                        tint = if (idx > 0) colors.text else colors.muted.copy(alpha = 0.35f)
                                    )
                                }
                                IconButton(
                                    onClick = { if (idx < orderList.lastIndex) viewModel.moveVideoPlayerShortcut(idx, idx + 1) },
                                    enabled = idx < orderList.lastIndex,
                                    modifier = Modifier.size(44.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.KeyboardArrowDown,
                                        contentDescription = "Move Shortcut Down",
                                        tint = if (idx < orderList.lastIndex) colors.text else colors.muted.copy(alpha = 0.35f)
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
