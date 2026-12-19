package com.kclab.kcplayer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.components.KCSectionLabel
import com.kclab.kcplayer.ui.components.KCThemePicker
import com.kclab.kcplayer.ui.components.VisualEqualizerAndDspPanel
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper

@Composable
fun GeneralSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "General Settings", onBack = onBack)

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = KCSpacing.MaxContentWidth)
                    .padding(horizontal = KCSpacing.ScreenHorizontal),
                contentPadding = PaddingValues(top = KCSpacing.Sm, bottom = KCSpacing.BottomNavClearance)
            ) {
                item(key = "general_theme_section") {
                    KCSectionLabel(title = "Theme", topPadding = KCSpacing.Sm)
                    KCThemePicker(
                        selectedMode = uiState.themeMode,
                        onSelectMode = { viewModel.setThemeMode(it) }
                    )
                }
                item {
                    KCSectionLabel(title = "Navigation Bar")
                    SettingsGroupedCard {
                        SettingsGroupSwitchRow(
                            icon = AppIcons.Tune,
                            title = "Floating Navigation Bar",
                            subtitle = "Floating pill dock with customizable glass look & spacing",
                            checked = uiState.useFloatingNavBar,
                            onCheckedChange = { viewModel.setUseFloatingNavBar(it) },
                            modifier = Modifier.testTag("floating_nav_bar_toggle")
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(visible = uiState.useFloatingNavBar) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            KCSectionLabel(title = "Floating Bar Style & Position")
                            SettingsGroupedCard {
                                SettingsGroupSwitchRow(
                                    icon = AppIcons.AutoAwesome,
                                    title = "Glass Style",
                                    subtitle = "Translucent frosted glass surface with luminous edge",
                                    checked = uiState.floatingNavGlassStyle,
                                    onCheckedChange = { viewModel.setFloatingNavGlassStyle(it) },
                                    modifier = Modifier.testTag("floating_nav_glass_toggle")
                                )
                                SettingsGroupDivider()
                                SettingsGroupSwitchRow(
                                    icon = AppIcons.Subtitles,
                                    title = "Show Tab Labels",
                                    subtitle = "Hide text labels for a sleeker compact pill",
                                    checked = uiState.floatingNavShowLabels,
                                    onCheckedChange = { viewModel.setFloatingNavShowLabels(it) },
                                    modifier = Modifier.testTag("floating_nav_labels_toggle")
                                )
                                SettingsGroupDivider()
                                FloatingNavSliderRow(
                                    title = "Opacity",
                                    valueText = "${(uiState.floatingNavOpacity * 100f).toInt()}%",
                                    value = uiState.floatingNavOpacity,
                                    valueRange = 0.25f..1.0f,
                                    onValueChange = { viewModel.setFloatingNavOpacity(it) },
                                    sliderTestTag = "floating_nav_opacity_slider"
                                )
                                SettingsGroupDivider()
                                FloatingNavSliderRow(
                                    title = "Bottom Margin",
                                    valueText = "${uiState.floatingNavBottomMarginDp} dp",
                                    value = uiState.floatingNavBottomMarginDp.toFloat(),
                                    valueRange = 0f..36f,
                                    onValueChange = { viewModel.setFloatingNavBottomMarginDp(it.toInt()) },
                                    sliderTestTag = "floating_nav_bottom_margin_slider"
                                )
                                SettingsGroupDivider()
                                FloatingNavSliderRow(
                                    title = "Side Margin",
                                    valueText = "${uiState.floatingNavHorizontalMarginDp} dp",
                                    value = uiState.floatingNavHorizontalMarginDp.toFloat(),
                                    valueRange = 8f..32f,
                                    onValueChange = { viewModel.setFloatingNavHorizontalMarginDp(it.toInt()) },
                                    sliderTestTag = "floating_nav_side_margin_slider"
                                )
                                SettingsGroupDivider()
                                FloatingNavSliderRow(
                                    title = "Corner Roundness",
                                    valueText = "${uiState.floatingNavCornerRadiusDp} dp",
                                    value = uiState.floatingNavCornerRadiusDp.toFloat(),
                                    valueRange = 14f..34f,
                                    onValueChange = { viewModel.setFloatingNavCornerRadiusDp(it.toInt()) },
                                    sliderTestTag = "floating_nav_radius_slider"
                                )
                                SettingsGroupDivider()
                                SettingsGroupItemRow(
                                    icon = AppIcons.Refresh,
                                    title = "Reset Floating Bar Defaults",
                                    subtitle = "Restore default opacity, margins & corner radius",
                                    onClick = { viewModel.resetFloatingNavBarDefaults() }
                                )
                            }
                        }
                    }

                    KCSectionLabel(title = "Layout & Folders")
                    SettingsMenuGroupList(
                        entries = listOf(
                            SettingsMenuEntry(
                                keywords = emptyArray(),
                                icon = AppIcons.ScreenRotation,
                                title = "Landscape Tab Bar Position",
                                trailingText = if (uiState.landscapeTabPosition == "RIGHT") "Right" else "Left",
                                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_GENERAL_LANDSCAPE_TAB) }
                            ),
                            SettingsMenuEntry(
                                keywords = emptyArray(),
                                icon = AppIcons.Folder,
                                title = "Folder Visibility (Video List & Shorts)",
                                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_GENERAL_FOLDER_VISIBILITY) }
                            )
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun FloatingNavSliderRow(
    title: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    sliderTestTag: String
) {
    val colors = KCTheme.colors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = colors.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                color = colors.kcBrandBlue,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.kcBrandBlue,
                activeTrackColor = colors.kcBrandBlue,
                inactiveTrackColor = colors.border
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(sliderTestTag)
        )
    }
}

@Composable
fun GeneralCardDisplayPage(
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
        SubPageTopBar(title = "Card Display (Show / Hide)", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        title = "Show Video Name",
                        checked = uiState.showVideoName,
                        onCheckedChange = { viewModel.setShowVideoName(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Video File Type",
                        checked = uiState.showVideoFormat,
                        onCheckedChange = { viewModel.setShowVideoFormat(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Video Folder Name",
                        checked = uiState.showVideoFolder,
                        onCheckedChange = { viewModel.setShowVideoFolder(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Video Duration",
                        checked = uiState.showDurationBadge,
                        onCheckedChange = { viewModel.setShowDurationBadge(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Music Name",
                        checked = uiState.showMusicName,
                        onCheckedChange = { viewModel.setShowMusicName(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        title = "Show Continue Watching History",
                        checked = uiState.showContinueWatching,
                        onCheckedChange = { viewModel.setShowContinueWatching(it) }
                    )
                }
            }
        }
    }
}

@Composable
fun GeneralLandscapeTabPage(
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
        SubPageTopBar(title = "Landscape Tab Bar Position", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel(title = "Navigation Bar Position", topPadding = 4.dp)
                SettingsGroupedCard {
                    listOf("LEFT" to "Left Side", "RIGHT" to "Right Side").forEachIndexed { idx, (posKey, label) ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = label,
                            subtitle = "Place side navigation rail on the ${label.lowercase()} in landscape mode",
                            selected = uiState.landscapeTabPosition == posKey,
                            onClick = { viewModel.setLandscapeTabPosition(posKey) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun GeneralFolderVisibilityPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem> = emptyList(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val allFolders = remember(allVideos) {
        allVideos.map { it.folderName.ifBlank { "Internal Storage" } }.distinct().sorted()
    }
    val isWhitelistMode = uiState.folderFilterMode == "WHITELIST"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Folder Filter & Privacy", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel(title = "Auto-Hide Clip Filters", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Videocam,
                        title = "Auto-Hide Short Clips (< 10s)",
                        subtitle = "Exclude videos shorter than 10 seconds from main library",
                        checked = uiState.autoHideShortClipsUnder10s,
                        onCheckedChange = { viewModel.setAutoHideShortClipsUnder10s(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Storage,
                        title = "Auto-Hide Small Clips (< 5MB)",
                        subtitle = "Exclude video files smaller than 5 MB from main library",
                        checked = uiState.autoHideSmallClipsUnder5Mb,
                        onCheckedChange = { viewModel.setAutoHideSmallClipsUnder5Mb(it) }
                    )
                }
            }

            item {
                SettingsSectionLabel(title = "Folder Scan Mode (Blacklist vs Whitelist)")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "BLACKLIST" to "Blacklist Mode",
                                "WHITELIST" to "Whitelist Mode"
                            ).forEach { (modeKey, label) ->
                                val selected = uiState.folderFilterMode == modeKey
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .clip(KCShapes.Pill)
                                        .background(if (selected) colors.accent else colors.card2)
                                        .clickable { viewModel.setFolderFilterMode(modeKey) }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        color = if (selected) Color.White else colors.text,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (isWhitelistMode) {
                                "Whitelist Mode: Only folders toggled ON below will appear in your Video Library."
                            } else {
                                "Blacklist Mode: All folders appear except those you toggle OFF below."
                            },
                            color = colors.muted,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            if (allFolders.isEmpty()) {
                item {
                    SettingsGroupedCard {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No video folders detected yet.", color = colors.muted, fontSize = 13.5.sp)
                        }
                    }
                }
            } else {
                allFolders.forEachIndexed { idx, folder ->
                    item(key = folder) {
                        val showInVideos = if (isWhitelistMode) {
                            uiState.whitelistedVideoFolders.isEmpty() || uiState.whitelistedVideoFolders.contains(folder)
                        } else {
                            !uiState.excludedVideoFolders.contains(folder)
                        }
                        val showInShorts = !uiState.excludedShortsFolders.contains(folder)
                        if (idx > 0) Spacer(modifier = Modifier.height(14.dp))
                        SettingsSectionLabel(title = folder, topPadding = 4.dp)
                        SettingsGroupedCard {
                            SettingsGroupSwitchRow(
                                icon = AppIcons.Folder,
                                title = if (isWhitelistMode) "Include in Whitelist" else "Show in Video List",
                                checked = showInVideos,
                                onCheckedChange = {
                                    if (isWhitelistMode) {
                                        viewModel.toggleWhitelistedVideoFolder(folder)
                                    } else {
                                        viewModel.toggleExcludedVideoFolder(folder)
                                    }
                                }
                            )
                            SettingsGroupDivider()
                            SettingsGroupSwitchRow(
                                icon = AppIcons.Videocam,
                                title = "Show in Shorts",
                                checked = showInShorts,
                                onCheckedChange = { viewModel.toggleExcludedShortsFolder(folder) }
                            )
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// CONTACT PAGE
// -------------------------------------------------------------
@Composable
fun ContactPage(
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val colors = KCTheme.colors
    val email = com.kclab.kcplayer.util.AppLogger.DEVELOPER_EMAIL

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(
            title = "Contact Developer",
            onBack = onBack,
            actions = {
                InfoHintIcon(
                    title = "Contact Developer",
                    message = "Report bugs and suggest features on GitHub Issues, or send an email directly to the developer."
                )
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Spacer(modifier = Modifier.height(12.dp))
                Box(
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(colors.card2),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Email,
                        contentDescription = null,
                        tint = colors.text.copy(alpha = 0.85f),
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Get in Touch",
                    color = colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            item {
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Developer Email", color = colors.muted, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = email,
                            color = colors.text,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Developer Email", email)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "Email copied", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.card2,
                                    contentColor = colors.text
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Copy", color = colors.text, fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = {
                                    try {
                                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = Uri.parse("mailto:$email")
                                            putExtra(Intent.EXTRA_SUBJECT, "KC Player Feedback")
                                        }
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                        Toast.makeText(context, "No email app found", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accent,
                                    contentColor = colors.onAccent
                                ),
                                shape = KCShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Send Email", color = colors.onAccent, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Bug Reports & Issues", color = colors.muted, fontSize = 12.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "github.com/sujeetg563/KC-Player",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(com.kclab.kcplayer.util.AppLogger.GITHUB_NEW_ISSUE_URL)
                                        )
                                    )
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.card2,
                                contentColor = colors.text
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("contact_github_issues_button")
                        ) {
                            Icon(AppIcons.BugReport, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open GitHub Issue", color = colors.text, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// EQUALIZER SUB-PAGE
// -------------------------------------------------------------
@Composable
fun EqualizerSubPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    playbackState: PlaybackState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Visual Equalizer & DSP", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                VisualEqualizerAndDspPanel(
                    playbackState = playbackState,
                    viewModel = viewModel,
                    accentColor = colors.accent,
                    cardBg = colors.card,
                    cardAltBg = colors.card2,
                    borderColor = colors.border,
                    textColor = colors.text,
                    mutedColor = colors.muted,
                    onOpenSystemEq = { viewModel.openSystemEqualizer(context) },
                    showFullDspControls = true,
                    showAudioTracks = true
                )
            }
        }
    }
}

// -------------------------------------------------------------
// SUBTITLE SYNC SUB-PAGE
// -------------------------------------------------------------
@Composable
fun SubtitleSyncSubPage(
    viewModel: KCPlayerViewModel,
    playbackState: PlaybackState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    var delayMs by remember { mutableLongStateOf(playbackState.subtitleConfig.delayMs) }
    var textSizeSp by remember { mutableFloatStateOf(playbackState.subtitleConfig.textSizeSp) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Subtitle Synchronizer", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Timing & Scale", topPadding = 4.dp)
                SettingsGroupedCard {
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Subtitle Delay Offset: ${if (delayMs > 0) "+${delayMs}ms" else "${delayMs}ms"}",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = {
                                delayMs = 0L
                                viewModel.playbackManager.setSubtitleDelay(0L)
                            }) {
                                Text("Reset", color = colors.text, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = delayMs.toFloat().coerceIn(-5000f, 5000f),
                            onValueChange = {
                                val rounded = (Math.round(it / 100f) * 100L)
                                delayMs = rounded
                                viewModel.playbackManager.setSubtitleDelay(rounded)
                            },
                            valueRange = -5000f..5000f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                    SettingsGroupDivider()
                    Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                        Text(
                            text = "Subtitle Text Size: ${textSizeSp.toInt()} sp",
                            color = colors.text,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        com.kclab.kcplayer.ui.components.EqualizerStyleSlider(
                            value = textSizeSp,
                            onValueChange = {
                                textSizeSp = it
                                viewModel.playbackManager.setSubtitleTextSize(it)
                            },
                            valueRange = 12f..36f,
                            accentColor = colors.accent,
                            inactiveTrackColor = colors.muted.copy(alpha = 0.24f)
                        )
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// ADVANCED CODEC & PLAYER ENGINE SETTINGS PAGE
// -------------------------------------------------------------
@Composable
fun AdvancedCodecSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    val customizerGroup = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.TouchApp,
            title = "Freehand Gestures & Shortcut Row",
            subtitle = "Swipe mapping, double-tap seek, hold speed & top 5 icons",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_PLAYBACK_BEHAVIOR) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.ClosedCaption,
            title = "Freehand Subtitle & OSD Status",
            subtitle = "Live font styling, vertical offset & clock/battery/decoder OSD",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_SUBTITLE_STYLE) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Language,
            title = "Default Track Preferences",
            subtitle = "Audio: ${uiState.preferredAudioLanguage} • Sub: ${uiState.preferredSubtitleLanguage}",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_LANGUAGES) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Folder,
            title = "Folder Filter & Privacy Rules",
            subtitle = "Whitelist / Blacklist mode & hide short or small clips",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_GENERAL_FOLDER_VISIBILITY) }
        )
    )

    val engineCodecGroup = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.HighQuality,
            title = "35 Supported Codecs",
            subtitle = "AV1, HEVC, VVC, Dolby Vision, DTS-HD, Opus, FLAC & more",
            trailingText = "${uiState.enabledCodecIds.size}/35",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_CODECS_35) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Tune,
            title = "Decoder Priority, Threads & Pipeline",
            subtitle = "Reorder decoders, keyframe seek, frame drop & buffer size",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_DECODER_PRIORITY) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Language,
            title = "Network Buffer & Proxy Engine",
            subtitle = "Stream cache, reconnect attempts & custom headers",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_NETWORK_PRO) }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Advanced Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsMenuGroupList(entries = customizerGroup)
            }
            item {
                SettingsSectionLabel("Engine & Codecs")
                SettingsMenuGroupList(entries = engineCodecGroup)
            }

            // On-Device Preference & Skip Learning Reset Card
            item {
                val context = LocalContext.current
                SettingsSectionLabel("On-Device Preference & Skip Learning")
                SettingsGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Short Watch & Intro/Outro Skip Learning",
                            color = colors.text,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Locally tracks watch completion, immediate skips, and folder intro/outro patterns (${uiState.learnedQShotCount} videos learned) with zero background CPU drain.",
                            color = colors.muted,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                        OutlinedButton(
                            onClick = {
                                viewModel.resetAllLearningData { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            shape = KCShapes.Pill,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(40.dp)
                                .testTag("reset_learning_data_button")
                        ) {
                            Icon(AppIcons.Refresh, contentDescription = null, tint = colors.text, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reset Learning Data", color = colors.text, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// SYSTEM PERMISSIONS PAGE & STARTUP PERMISSION ROW
// -------------------------------------------------------------
@Composable
fun StartupPermRow(
    label: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    val colors = KCTheme.colors
    Surface(
        shape = KCShapes.Card,
        color = colors.card2,
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.Card)
            .clickable { if (!granted) onGrant() }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = colors.text,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 10.dp)
            )
            Surface(
                shape = KCShapes.Pill,
                color = if (granted) colors.card else colors.accent
            ) {
                Text(
                    text = if (granted) "Granted" else "Allow",
                    color = if (granted) colors.muted else colors.onAccent,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroupPermissionRow(
    icon: ImageVector,
    label: String,
    granted: Boolean,
    onGrant: () -> Unit
) {
    val colors = KCTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { if (!granted) onGrant() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.text.copy(alpha = 0.85f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            color = colors.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp)
        )
        Surface(
            shape = KCShapes.Pill,
            color = if (granted) colors.card2 else colors.accent
        ) {
            Text(
                text = if (granted) "Granted" else "Allow",
                color = if (granted) colors.muted else colors.onAccent,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun PermissionsSettingsPage(
    viewModel: KCPlayerViewModel,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    val colors = KCTheme.colors
    val lifecycleOwner = LocalLifecycleOwner.current
    var status by remember { mutableStateOf(SystemPermissionHelper.getStatus(context)) }

    val runtimePermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        status = SystemPermissionHelper.getStatus(context)
        viewModel.setStoragePermission(status.hasMediaRead || status.hasAllFilesAccess)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = SystemPermissionHelper.getStatus(context)
                viewModel.setStoragePermission(status.hasMediaRead || status.hasAllFilesAccess)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "System Permissions", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel("Device & System Access", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupPermissionRow(
                        icon = AppIcons.Folder,
                        label = "Internal Media & Storage",
                        granted = status.hasMediaRead,
                        onGrant = {
                            SystemPermissionHelper.requestBroadStorageAccess(context) { perms ->
                                runtimePermLauncher.launch(perms)
                            }
                        }
                    )
                    SettingsGroupDivider()
                    SettingsGroupPermissionRow(
                        icon = AppIcons.Campaign,
                        label = "Notifications (Background Player)",
                        granted = status.hasNotifications,
                        onGrant = { runtimePermLauncher.launch(SystemPermissionHelper.requiredRuntimePermissions()) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupPermissionRow(
                        icon = AppIcons.Storage,
                        label = "All Files Access (Rename / Delete / Statuses)",
                        granted = status.hasAllFilesAccess,
                        onGrant = { SystemPermissionHelper.openAllFilesAccessSettings(context) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupPermissionRow(
                        icon = AppIcons.LightMode,
                        label = "Modify System Settings (System Brightness)",
                        granted = status.canWriteSystemSettings,
                        onGrant = { SystemPermissionHelper.openWriteSettings(context) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupPermissionRow(
                        icon = AppIcons.PhoneAndroid,
                        label = "Display Over Other Apps (Floating Popup)",
                        granted = status.canDrawOverlays,
                        onGrant = { SystemPermissionHelper.openOverlaySettings(context) }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SettingsGroupDivider()
                        SettingsGroupPermissionRow(
                            icon = AppIcons.Security,
                            label = "Manage Media (Direct System Edit/Delete)",
                            granted = status.canManageMedia,
                            onGrant = { SystemPermissionHelper.openManageMediaSettings(context) }
                        )
                    }
                }
            }
        }
    }
}
