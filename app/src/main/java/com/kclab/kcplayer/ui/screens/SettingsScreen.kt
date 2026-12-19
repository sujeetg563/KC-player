package com.kclab.kcplayer.ui.screens

import com.kclab.kcplayer.ui.theme.AppIcons

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kclab.kcplayer.AudioAlbumArtStyle
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.AudioFocusBehavior
import com.kclab.kcplayer.ui.components.KCGroupedColumn
import com.kclab.kcplayer.ui.components.KCRadioRow
import com.kclab.kcplayer.ui.components.KCSectionLabel
import com.kclab.kcplayer.ui.components.KCSettingRow
import com.kclab.kcplayer.ui.components.KCThemePicker
import com.kclab.kcplayer.ui.components.KCToggleRow
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.util.SystemPermissionHelper

@Composable
fun SettingsRow(
    icon: ImageVector,
    iconTint: Color = KCTheme.colors.text,
    iconBg: Color = Color.Transparent,
    title: String,
    subtitle: String = "",
    trailingBadge: String? = null,
    onClick: () -> Unit
) {
    KCSettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        trailingText = trailingBadge,
        iconTint = iconTint,
        shape = KCShapes.GroupMiddle,
        onClick = onClick
    )
}

internal data class SettingsMenuEntry(
    val keywords: Array<String>,
    val icon: ImageVector,
    val title: String,
    val subtitle: String = "",
    val trailingText: String? = null,
    val useUnfoldTrailing: Boolean = false,
    val onClick: () -> Unit
)

@Composable
internal fun SettingsSectionLabel(
    title: String,
    topPadding: androidx.compose.ui.unit.Dp = KCSpacing.Xl
) {
    KCSectionLabel(
        title = title,
        topPadding = topPadding
    )
}

@Composable
internal fun SettingsGroupDivider() {
    // No divider: 3dp group spacing separates stacked rows cleanly.
}

@Composable
internal fun SettingsGroupedCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(KCShapes.GroupSingle),
        verticalArrangement = Arrangement.spacedBy(KCSpacing.GroupRowGap),
        content = content
    )
}

@Composable
internal fun SettingsGroupItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    trailingText: String? = null,
    useUnfoldTrailing: Boolean = false,
    showChevron: Boolean = true,
    shape: Shape = KCShapes.GroupMiddle,
    onClick: () -> Unit
) {
    KCSettingRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        trailingText = trailingText,
        showChevron = showChevron,
        shape = shape,
        onClick = onClick
    )
}

@Composable
internal fun SettingsGroupSwitchRow(
    title: String,
    subtitle: String = "",
    icon: ImageVector? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = KCShapes.GroupMiddle
) {
    KCToggleRow(
        title = title,
        subtitle = subtitle,
        icon = icon,
        checked = checked,
        onCheckedChange = onCheckedChange,
        shape = shape,
        modifier = modifier
    )
}

@Composable
internal fun SettingsGroupRadioRow(
    title: String,
    subtitle: String = "",
    selected: Boolean,
    shape: Shape = KCShapes.GroupMiddle,
    onClick: () -> Unit
) {
    KCRadioRow(
        title = title,
        subtitle = subtitle,
        selected = selected,
        shape = shape,
        onClick = onClick
    )
}

@Composable
internal fun SettingsMenuGroupList(
    entries: List<SettingsMenuEntry>
) {
    KCGroupedColumn {
        entries.forEachIndexed { index, entry ->
            SettingsGroupItemRow(
                icon = entry.icon,
                title = entry.title,
                subtitle = entry.subtitle,
                trailingText = entry.trailingText,
                useUnfoldTrailing = entry.useUnfoldTrailing,
                shape = KCShapes.groupedRowShape(index, entries.size),
                onClick = entry.onClick
            )
        }
    }
}

// -------------------------------------------------------------
// SETTINGS HOME (Open Borderless KC Player Icon-Row List)
// -------------------------------------------------------------
@Composable
fun SettingsHomeScreen(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit,
    searchQueryOverride: String? = null,
    listState: androidx.compose.foundation.lazy.LazyListState? = null,
    enableBackHandler: Boolean = true
) {
    if (enableBackHandler) {
        BackHandler { onBack() }
    }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var permStatus by remember { mutableStateOf(SystemPermissionHelper.getStatus(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permStatus = SystemPermissionHelper.getStatus(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val query = (searchQueryOverride ?: uiState.searchQuery).trim()
    fun matchesQuery(keywords: Array<String>): Boolean {
        if (query.isBlank()) return true
        return keywords.any { it.contains(query, ignoreCase = true) }
    }

    val missingPerms = permStatus.missingSpecialCount +
        (if (!permStatus.hasMediaRead) 1 else 0) +
        (if (!permStatus.hasNotifications) 1 else 0)

    val playbackEntries = remember(viewModel) {
        listOf(
            SettingsMenuEntry(
                keywords = arrayOf("General Settings", "General", "Theme", "Appearance", "Dark", "Light", "Navigation", "Floating", "Landscape", "Folder Visibility", "Shorts Folder"),
                icon = AppIcons.Tune,
                title = "General Settings",
                subtitle = "Theme, navigation bar, landscape tabs & folder visibility",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_GENERAL) }
            ),
            SettingsMenuEntry(
                keywords = arrayOf("Video Player Settings", "Video", "Enhancer", "Gesture", "Subtitles", "Resume", "PiP"),
                icon = AppIcons.VideoTab,
                title = "Video Player Settings",
                subtitle = "Decoders, gestures, subtitles, HDR & enhancer",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_VIDEO) }
            ),
            SettingsMenuEntry(
                keywords = arrayOf("Shorts Settings", "Short", "Shorts", "Reels", "Duration", "Full Screen", "Auto-Shuffle"),
                icon = AppIcons.Shorts,
                title = "Shorts Settings",
                subtitle = "Shorts duration, full screen & auto-shuffle",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_SHORTS) }
            ),
            SettingsMenuEntry(
                keywords = arrayOf("Music Player", "Hardware Equalizer", "3D Audio", "Audio DSP", "Equalizer Setting", "Spatial"),
                icon = AppIcons.MusicNote,
                title = "Music Player",
                subtitle = "3D Audio, Studio Audio DSP & Equalizer setting",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_MUSIC) }
            )
        )
    }

    val appVerName = com.kclab.kcplayer.BuildConfig.VERSION_NAME
    val systemEntries = remember(viewModel, missingPerms, appVerName) {
        listOf(
            SettingsMenuEntry(
                keywords = arrayOf("Advanced Settings", "Advanced", "Gestures", "Shortcuts", "Codecs", "Decoder", "OSD", "Subtitles", "Audio Focus", "Volume Boost", "Orientation", "Folder Filter", "Proxy", "Network Buffer"),
                icon = AppIcons.Memory,
                title = "Advanced Settings",
                subtitle = "Codecs, decoder pipeline, gestures, OSD & folder filters",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_ADVANCED) }
            ),
            SettingsMenuEntry(
                keywords = arrayOf("App & Storage", "Default start tab", "System folders", "Media scan", "Backup", "Restore", "Export", "Import", "JSON", "Storage", "Folder", "Permissions"),
                icon = AppIcons.Storage,
                title = "App & Storage",
                subtitle = "Storage folders, media scanner, backup & restore",
                trailingText = if (missingPerms > 0) "$missingPerms needed" else null,
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_APP) }
            ),
            SettingsMenuEntry(
                keywords = arrayOf("About KC Player", "About", "Version", appVerName, "Developer", "Sujeet Gautam", "Donate", "Copyright", "Update"),
                icon = AppIcons.Info,
                title = "About KC Player",
                subtitle = "Version $appVerName • Developer & updates",
                onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_ABOUT) }
            )
        )
    }

    val filteredEntries = remember(playbackEntries, systemEntries, query) {
        (playbackEntries + systemEntries).filter { matchesQuery(it.keywords) }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg),
        contentAlignment = Alignment.TopCenter
    ) {
        val effectiveListState = listState ?: androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(
            state = effectiveListState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = KCSpacing.MaxContentWidth)
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = KCSpacing.Sm, bottom = KCSpacing.BottomNavClearance)
        ) {
            if (query.isBlank()) {
                item(key = "settings_playback_group") {
                    KCSectionLabel(title = "Playback", topPadding = KCSpacing.Sm)
                    SettingsMenuGroupList(entries = playbackEntries)
                }
                item(key = "settings_system_group") {
                    KCSectionLabel(title = "General & System")
                    SettingsMenuGroupList(entries = systemEntries)
                }
            } else {
                item(key = "settings_search_results") {
                    if (filteredEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(KCSpacing.Xl),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No settings matching \"$query\"",
                                color = colors.muted,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(KCSpacing.Sm))
                        SettingsMenuGroupList(entries = filteredEntries)
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 1. APPEARANCE SETTINGS PAGE (KC Player-style Light / Dark / System Tiles)
// -------------------------------------------------------------
@Composable
fun AppearanceSettingsPage(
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
        SubPageTopBar(title = "Appearance & Theme", onBack = onBack)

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
                item {
                    KCSectionLabel(title = "Theme", topPadding = KCSpacing.Sm)
                    KCThemePicker(
                        selectedMode = uiState.themeMode,
                        onSelectMode = { viewModel.setThemeMode(it) }
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 2. VIDEO SETTINGS PAGE
// -------------------------------------------------------------
@Composable
fun VideoSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors

    val playbackGroup = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.TouchApp,
            title = "Playback & Gestures",
            subtitle = "Resume, Auto PiP, Swipe gestures & Double-tap seek",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_PLAYBACK_BEHAVIOR) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.HdrOn,
            title = "HDR, Dolby Vision & Color",
            subtitle = "HDR tone mapping, Dolby Vision, color range & space",
            trailingText = if (uiState.videoEnhancerConfig.hdrEnabled) "HDR ON" else "SDR",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_HDR_COLOR) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.AutoAwesome,
            title = "Video Enhancer & Filters",
            subtitle = "Presets, deinterlacing, denoise & deband filters",
            trailingText = uiState.videoEnhancerConfig.preset.displayName,
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_VIDEO_FILTERS) }
        )
    )

    val subtitleLangGroup = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.ClosedCaption,
            title = "Subtitles, Charset & Font",
            subtitle = "${uiState.subtitleEncodingCharset} • ${uiState.subtitleFontFallback}",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_SUBTITLE_STYLE) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Language,
            title = "Preferred Languages",
            subtitle = "Audio: ${uiState.preferredAudioLanguage} • Sub: ${uiState.preferredSubtitleLanguage}",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_LANGUAGES) }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Video Player Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsMenuGroupList(entries = playbackGroup)
            }
            item {
                SettingsSectionLabel(title = "Videos Page Tabs")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.VideoTab,
                        title = "Show Videos Tab",
                        subtitle = "Display Videos (count) tab on the Videos page",
                        checked = uiState.showVideoTabAll,
                        onCheckedChange = { viewModel.setShowVideoTabAll(it) },
                        modifier = Modifier.testTag("video_tab_all_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Favorite,
                        title = "Show Favorites Tab",
                        subtitle = "Display Favorites tab on the Videos page",
                        checked = uiState.showVideoTabFavorites,
                        onCheckedChange = { viewModel.setShowVideoTabFavorites(it) },
                        modifier = Modifier.testTag("video_tab_favorites_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.History,
                        title = "Show History Tab",
                        subtitle = "Display History tab for recently played videos",
                        checked = uiState.showVideoTabHistory,
                        onCheckedChange = { viewModel.setShowVideoTabHistory(it) },
                        modifier = Modifier.testTag("video_tab_history_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.QueueMusic,
                        title = "Show Playlists Tab",
                        subtitle = "Display Playlists tab on the Videos page",
                        checked = uiState.showVideoTabPlaylists,
                        onCheckedChange = { viewModel.setShowVideoTabPlaylists(it) },
                        modifier = Modifier.testTag("video_tab_playlists_toggle")
                    )
                }
            }
            item {
                SettingsSectionLabel(title = "Subtitles & Languages")
                SettingsMenuGroupList(entries = subtitleLangGroup)
            }
        }
    }
}

// -------------------------------------------------------------
// 2B. SHORTS SETTINGS PAGE
// -------------------------------------------------------------
@Composable
fun ShortsSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    var showMaxLengthSheet by remember { mutableStateOf(false) }
    var showLoopModeSheet by remember { mutableStateOf(false) }
    var showAutoHideSheet by remember { mutableStateOf(false) }

    val loopModeLabel = when (uiState.shortsLoopMode) {
        "ALWAYS_LOOP" -> "Always Loop"
        "PLAY_ONCE" -> "Play Once"
        else -> "Smart Auto"
    }
    val autoHideLabel = when (uiState.shortsControlsAutoHideSec) {
        0 -> "Never (Always Show)"
        else -> "${uiState.shortsControlsAutoHideSec}s"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Shorts Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel(title = "Feed & Discovery", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Shorts,
                        title = "Show Shorts Row on Videos Tab",
                        subtitle = "Show quick circular Shorts strip at top of Videos",
                        checked = uiState.showStoriesRow,
                        onCheckedChange = { viewModel.setShowStoriesRow(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.VisibilityOff,
                        title = "Hide Shorts from All Videos",
                        subtitle = "Keep short vertical clips separated from full video list",
                        checked = uiState.hideShortsFromAllVideos,
                        onCheckedChange = { viewModel.setHideShortsFromAllVideos(it) },
                        modifier = Modifier.testTag("hide_shorts_from_all_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Folder,
                        title = "Include WhatsApp Status Clips",
                        subtitle = "Show saved WhatsApp video statuses inside Shorts feed",
                        checked = uiState.includeWhatsappInShorts,
                        onCheckedChange = { viewModel.setIncludeWhatsappInShorts(it) },
                        modifier = Modifier.testTag("shorts_include_whatsapp_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Shuffle,
                        title = "Auto-Shuffle Shorts Feed",
                        subtitle = "Randomize clip order each time Shorts opens",
                        checked = uiState.autoShuffleShorts,
                        onCheckedChange = { viewModel.setAutoShuffleShorts(it) },
                        modifier = Modifier.testTag("shorts_auto_shuffle_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsRow(
                        icon = AppIcons.Timer,
                        title = "Max Short Video Length",
                        subtitle = "Maximum clip length treated as a Short",
                        trailingBadge = "${uiState.storiesMaxLengthSec}s",
                        onClick = { showMaxLengthSheet = true }
                    )
                }
            }

            item {
                SettingsSectionLabel(title = "Playback")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.SkipNext,
                        title = "Auto-Scroll to Next Short",
                        subtitle = "Automatically advance when a Short finishes playing",
                        checked = uiState.shortsAutoScrollNext,
                        onCheckedChange = { viewModel.setShortsAutoScrollNext(it) },
                        modifier = Modifier.testTag("shorts_auto_scroll_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsRow(
                        icon = AppIcons.Repeat,
                        title = "Loop Mode",
                        subtitle = "Choose whether Shorts repeat or move to the next clip",
                        trailingBadge = loopModeLabel,
                        onClick = { showLoopModeSheet = true }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.VolumeOff,
                        title = "Start Shorts Muted",
                        subtitle = "Open Shorts silently until you tap the Sound button",
                        checked = uiState.isStoryMuted,
                        onCheckedChange = { viewModel.setStoryMuted(it) },
                        modifier = Modifier.testTag("shorts_start_muted_toggle")
                    )
                }
            }

            item {
                SettingsSectionLabel(title = "Controls & Gestures")
                SettingsGroupedCard {
                    SettingsRow(
                        icon = AppIcons.Visibility,
                        title = "Auto-Hide Controls",
                        subtitle = "Hide player buttons automatically; swipe to show again",
                        trailingBadge = autoHideLabel,
                        onClick = { showAutoHideSheet = true }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Tune,
                        title = "Show Bottom Progress Bar",
                        subtitle = "Display playback progress line at bottom of Shorts",
                        checked = uiState.shortsShowProgressBar,
                        onCheckedChange = { viewModel.setShortsShowProgressBar(it) },
                        modifier = Modifier.testTag("shorts_progress_bar_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Favorite,
                        title = "Double-Tap to Like",
                        subtitle = "Double-tap anywhere on a Short to favorite it",
                        checked = uiState.shortsDoubleTapLikeEnabled,
                        onCheckedChange = { viewModel.setShortsDoubleTapLikeEnabled(it) },
                        modifier = Modifier.testTag("shorts_double_tap_like_toggle")
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.FastForward,
                        title = "Press & Hold for 2x Speed",
                        subtitle = "Hold anywhere on the screen to fast-forward at 2.0x",
                        checked = uiState.shortsHold2xSpeedEnabled,
                        onCheckedChange = { viewModel.setShortsHold2xSpeedEnabled(it) },
                        modifier = Modifier.testTag("shorts_hold_2x_toggle")
                    )
                }
            }

            item {
                SettingsSectionLabel(title = "History & Reset")
                SettingsGroupedCard {
                    SettingsRow(
                        icon = AppIcons.Refresh,
                        title = "Reset Seen Shorts History",
                        subtitle = if (uiState.seenStoryIds.isEmpty()) {
                            "All Shorts are currently marked unseen"
                        } else {
                            "${uiState.seenStoryIds.size} seen clips will reappear as fresh"
                        },
                        trailingBadge = if (uiState.seenStoryIds.isNotEmpty()) "Clear" else null,
                        onClick = {
                            viewModel.clearSeenStoriesHistory()
                            Toast.makeText(context, "Seen Shorts history cleared", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }
    }

    if (showMaxLengthSheet) {
        val durations = listOf(30, 60, 90, 120, 180)
        com.kclab.kcplayer.ui.components.IosActionSheet(
            onDismissRequest = { showMaxLengthSheet = false },
            title = "Max Short Video Length",
            actions = durations.map { sec ->
                com.kclab.kcplayer.ui.components.IosSheetAction(
                    label = if (sec < 60) "$sec seconds" else "${sec / 60} min${if (sec % 60 > 0) " ${sec % 60}s" else ""} ($sec s)",
                    icon = AppIcons.Timer,
                    isSelected = uiState.storiesMaxLengthSec == sec,
                    onClick = { viewModel.setStoriesMaxLengthSec(sec) }
                )
            }
        )
    }

    if (showLoopModeSheet) {
        val modes = listOf(
            "AUTO" to "Smart Auto",
            "ALWAYS_LOOP" to "Always Loop",
            "PLAY_ONCE" to "Play Once"
        )
        com.kclab.kcplayer.ui.components.IosActionSheet(
            onDismissRequest = { showLoopModeSheet = false },
            title = "Shorts Loop Mode",
            actions = modes.map { (key, label) ->
                com.kclab.kcplayer.ui.components.IosSheetAction(
                    label = label,
                    icon = AppIcons.Repeat,
                    isSelected = uiState.shortsLoopMode == key,
                    onClick = { viewModel.setShortsLoopMode(key) }
                )
            }
        )
    }

    if (showAutoHideSheet) {
        val options = listOf(
            3 to "3 seconds (Default)",
            5 to "5 seconds",
            10 to "10 seconds",
            0 to "Never (Always Visible)"
        )
        com.kclab.kcplayer.ui.components.IosActionSheet(
            onDismissRequest = { showAutoHideSheet = false },
            title = "Auto-Hide Shorts Controls",
            actions = options.map { (sec, label) ->
                com.kclab.kcplayer.ui.components.IosSheetAction(
                    label = label,
                    icon = AppIcons.Visibility,
                    isSelected = uiState.shortsControlsAutoHideSec == sec,
                    onClick = { viewModel.setShortsControlsAutoHideSec(sec) }
                )
            }
        )
    }
}

// -------------------------------------------------------------
// 3. MUSIC SETTINGS PAGE
// -------------------------------------------------------------
@Composable
fun MusicSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val playbackState by viewModel.playbackState.collectAsState()

    val musicFeatureEntries = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Tune,
            title = "Audio DSP",
            subtitle = "Slow + Reverb, Voice Changer, Karaoke, L/R Channel & Balance",
            trailingText = if (uiState.crossfadeSeconds > 0) "${uiState.crossfadeSeconds}s" else null,
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_AUDIO_DSP) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Equalizer,
            title = "Equalizer Setting",
            subtitle = "5-band EQ curve, Bass Boost, Volume Boost & Presets",
            trailingText = uiState.selectedEqualizerPreset,
            onClick = { viewModel.navigateToSubPage(SubPage.EQUALIZER) }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "Music Player Settings", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsSectionLabel(title = "1. 3D Audio", topPadding = 4.dp)
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Spatial3DAudio,
                        title = "3D Audio",
                        subtitle = "Immersive 3D spatial surround stage & stereo widening",
                        checked = playbackState.surround3DEnabled,
                        onCheckedChange = { enabled ->
                            viewModel.playbackManager.setSurround3D(enabled)
                            if (enabled && playbackState.stereoWidening < 0.25f) {
                                viewModel.playbackManager.setStereoWidening(0.45f)
                            }
                        },
                        modifier = Modifier.testTag("music_settings_3d_audio_toggle")
                    )
                }
            }
            item {
                SettingsSectionLabel(title = "2. Audio DSP & 3. Equalizer Setting")
                SettingsMenuGroupList(entries = musicFeatureEntries)
            }
            item {
                SettingsSectionLabel(title = "4. Pro Audio Behavior & Boost Limit")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Headphones,
                        title = "Auto-Pause on Headphone Unplug",
                        subtitle = "Pause playback immediately when wired or Bluetooth headphones disconnect",
                        checked = uiState.autoPauseOnHeadphoneUnplug,
                        onCheckedChange = { viewModel.setAutoPauseOnHeadphoneUnplug(it) }
                    )
                    SettingsGroupDivider()
                    Surface(
                        shape = KCShapes.GroupMiddle,
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Audio Focus on Calls & Notifications",
                                color = colors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(KCSpacing.Sm)
                            ) {
                                AudioFocusBehavior.entries.forEach { behavior ->
                                    val selected = uiState.audioFocusBehavior == behavior
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = KCSpacing.MinTouchTarget)
                                            .clip(KCShapes.Pill)
                                            .background(if (selected) colors.accent else colors.card2)
                                            .clickable { viewModel.setAudioFocusBehavior(behavior) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = behavior.displayName,
                                            color = if (selected) colors.onAccent else colors.text,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    SettingsGroupDivider()
                    Surface(
                        shape = KCShapes.GroupMiddle,
                        color = colors.card,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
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
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${uiState.maxVolumeBoostPercent}%",
                                    color = colors.accent,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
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
                                inactiveTrackColor = colors.switchOffTrack
                            )
                        }
                    }
                }
            }
            item {
                SettingsSectionLabel(title = "5. Album Art Style")
                SettingsGroupedCard {
                    AudioAlbumArtStyle.entries.forEachIndexed { idx, style ->
                        val selected = uiState.audioAlbumArtStyle == style
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupRadioRow(
                            title = style.label,
                            subtitle = style.subtitle,
                            selected = selected,
                            onClick = { viewModel.setAudioAlbumArtStyle(style) }
                        )
                    }
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.AutoAwesome,
                        title = "Blurred Album Cover Backdrop",
                        subtitle = "Ambient color blur behind full-screen music player",
                        checked = uiState.showBlurredCoverBg,
                        onCheckedChange = { viewModel.setShowBlurredCoverBg(it) },
                        modifier = Modifier.testTag("music_settings_blurred_cover_toggle")
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 4. APP & STORAGE SETTINGS PAGE
// -------------------------------------------------------------
@Composable
fun AppSettingsPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportSettingsBackupToUri(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSettingsBackupFromUri(uri) { _, msg ->
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }

    var pendingStorageFeature by remember { mutableStateOf<com.kclab.kcplayer.util.KCStorageFeature?>(null) }
    var storageRefreshTick by remember { mutableIntStateOf(0) }
    val featureStoragePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        val targetFeature = pendingStorageFeature
        if (treeUri != null && targetFeature != null) {
            val resolved = com.kclab.kcplayer.util.KCStorageManager.setFeatureDirFromTreeUri(
                context,
                targetFeature,
                treeUri
            )
            if (targetFeature == com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS) {
                viewModel.setDownloadPath(resolved)
            }
            storageRefreshTick++
            Toast.makeText(context, "${targetFeature.displayLabel} folder updated", Toast.LENGTH_SHORT).show()
        }
        pendingStorageFeature = null
    }

    val engineGroup = listOf(
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Tune,
            title = "Startup Tab & Behavior",
            subtitle = "${uiState.defaultStartTab.title} • ${uiState.startupBehavior.displayName}",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_STARTUP) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.Language,
            title = "Network & Stream Engine",
            subtitle = "${uiState.networkBufferMs / 1000}s buffer • ${uiState.networkCacheMb} MB cache",
            onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_NETWORK_PRO) }
        ),
        SettingsMenuEntry(
            keywords = emptyArray(),
            icon = AppIcons.BugReport,
            title = "Debug Logs & Crash Reports",
            subtitle = "View runtime logs and send diagnostic report",
            onClick = { viewModel.navigateToSubPage(SubPage.TOOLS_LOG_VIEWER) }
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(title = "App & Storage", onBack = onBack)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = KCSpacing.ScreenHorizontal),
            contentPadding = PaddingValues(top = 12.dp, bottom = KCSpacing.BottomNavClearance)
        ) {
            item {
                SettingsMenuGroupList(entries = engineGroup)
            }
            item {
                SettingsSectionLabel(title = "Storage & Privacy Filters")
                SettingsGroupedCard {
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Folder,
                        title = "Hide System Folders",
                        subtitle = "Exclude hidden, cache, and Android system directories",
                        checked = uiState.hideSystemFolders,
                        onCheckedChange = { viewModel.setHideSystemFolders(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Videocam,
                        title = "Auto-Hide Short Clips (< 10s)",
                        subtitle = "Hide tiny status fragments and micro clips under 10 seconds from main library",
                        checked = uiState.autoHideShortClipsUnder10s,
                        onCheckedChange = { viewModel.setAutoHideShortClipsUnder10s(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupSwitchRow(
                        icon = AppIcons.Storage,
                        title = "Auto-Hide Small Clips (< 5MB)",
                        subtitle = "Hide low-size cache or thumbnail video files under 5 MB from main library",
                        checked = uiState.autoHideSmallClipsUnder5Mb,
                        onCheckedChange = { viewModel.setAutoHideSmallClipsUnder5Mb(it) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupItemRow(
                        icon = AppIcons.Folder,
                        title = "Folder Whitelist / Blacklist Manager",
                        subtitle = "Mode: ${uiState.folderFilterMode} • Choose included or excluded folders",
                        onClick = { viewModel.navigateToSubPage(SubPage.SETTINGS_GENERAL_FOLDER_VISIBILITY) }
                    )
                    SettingsGroupDivider()
                    SettingsGroupItemRow(
                        icon = AppIcons.Refresh,
                        title = "Rescan Media Storage",
                        subtitle = "Refresh video & audio folders on device",
                        onClick = { viewModel.scanAllMedia() }
                    )
                }
            }
            item {
                val configurableFeatures = remember {
                    listOf(
                        com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS,
                        com.kclab.kcplayer.util.KCStorageFeature.AUDIO_DOWNLOADS,
                        com.kclab.kcplayer.util.KCStorageFeature.MP4_TO_MP3,
                        com.kclab.kcplayer.util.KCStorageFeature.AUDIO_SPLITTER,
                        com.kclab.kcplayer.util.KCStorageFeature.SHORTS,
                        com.kclab.kcplayer.util.KCStorageFeature.SUBTITLES,
                        com.kclab.kcplayer.util.KCStorageFeature.SCREEN_CAPTURE
                    )
                }
                val resolvedPaths = remember(storageRefreshTick) {
                    configurableFeatures.associateWith { feat ->
                        com.kclab.kcplayer.util.KCStorageManager.getFeaturePathDisplay(context, feat)
                    }
                }
                SettingsSectionLabel(title = "Feature Storage Locations (KC Player)")
                SettingsGroupedCard {
                    configurableFeatures.forEachIndexed { idx, feature ->
                        if (idx > 0) SettingsGroupDivider()
                        SettingsGroupItemRow(
                            icon = AppIcons.FolderOpen,
                            title = feature.displayLabel,
                            subtitle = resolvedPaths[feature].orEmpty(),
                            onClick = {
                                pendingStorageFeature = feature
                                featureStoragePickerLauncher.launch(null)
                            }
                        )
                    }
                }
            }
            item {
                SettingsSectionLabel(title = "JSON Settings Backup & Restore")
                SettingsGroupedCard {
                    SettingsGroupItemRow(
                        icon = AppIcons.Save,
                        title = "Export Settings (.json)",
                        subtitle = "1-tap backup of all custom gestures, shortcuts, subtitle styling, folders & bookmarks",
                        onClick = { exportJsonLauncher.launch("kc_player_backup.json") }
                    )
                    SettingsGroupDivider()
                    SettingsGroupItemRow(
                        icon = AppIcons.Restore,
                        title = "Import Settings (.json)",
                        subtitle = "1-tap restore of all KC Player configurations from a JSON backup file",
                        onClick = { importJsonLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                }
            }
        }
    }
}

// -------------------------------------------------------------
// 5. ABOUT PAGE (Version Management, Official Links, Legal Dialogs & Donate)
// -------------------------------------------------------------
@Composable
fun AboutPage(
    viewModel: KCPlayerViewModel? = null,
    uiState: UiState = UiState(),
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    val colors = KCTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeLegalDialog by remember { mutableStateOf<String?>(null) }

    val versionName = com.kclab.kcplayer.BuildConfig.VERSION_NAME
    val versionCode = com.kclab.kcplayer.BuildConfig.VERSION_CODE

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (colors.isLight) Color.Transparent else colors.bg)
    ) {
        SubPageTopBar(
            title = "About KC Player",
            onBack = onBack,
            actions = {
                Surface(
                    shape = KCShapes.Pill,
                    color = colors.card2,
                    border = BorderStroke(0.5.dp, colors.border),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(KCShapes.Pill)
                        .clickable(enabled = !uiState.isCheckingAppUpdate) {
                            if (viewModel != null) {
                                viewModel.checkForAppUpdate()
                            } else {
                                Toast.makeText(
                                    context,
                                    "You're on the latest version ($versionName)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .testTag("check_version_update_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (uiState.isCheckingAppUpdate) {
                            CircularProgressIndicator(
                                color = colors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Checking...",
                                color = colors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        } else {
                            Icon(
                                imageVector = AppIcons.Refresh,
                                contentDescription = "Check for Updates",
                                tint = colors.text,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Updates",
                                color = colors.text,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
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
                com.kclab.kcplayer.ui.components.KCDynamicLogo(
                    size = 88.dp,
                    logoStyle = com.kclab.kcplayer.ui.components.AppLogoStyle.SYSTEM_THEME
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text("KC Player", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Fast, Lightweight, Privacy-First Media Player",
                    color = colors.muted,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Version $versionName (Build $versionCode)",
                    color = colors.muted,
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            // Developer Section
            item {
                SettingsSectionLabel("Developer")
                SettingsMenuGroupList(
                    entries = listOf(
                        SettingsMenuEntry(
                            keywords = emptyArray(),
                            icon = AppIcons.Person,
                            title = "Sujeet Gautam",
                            subtitle = "",
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sujeetgautam.space")))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ),
                        SettingsMenuEntry(
                            keywords = arrayOf("GitHub", "Source", "Open Source", "Repo", "Code"),
                            icon = AppIcons.Language,
                            title = "GitHub Repository",
                            subtitle = "github.com/sujeetg563/KC-Player",
                            onClick = {
                                try {
                                    context.startActivity(
                                        Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse(com.kclab.kcplayer.util.AppLogger.GITHUB_REPO_URL)
                                        )
                                    )
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ),
                        SettingsMenuEntry(
                            keywords = arrayOf("Bug", "Issue", "Crash", "Logs", "GitHub"),
                            icon = AppIcons.BugReport,
                            title = "Report Bug on GitHub",
                            subtitle = "Open issue with diagnostic logs",
                            onClick = {
                                try {
                                    context.startActivity(com.kclab.kcplayer.util.AppLogger.buildGitHubBugReportIntent())
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Unable to open browser", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    )
                )
            }

            // Open Source Licenses & Legal Information
            item {
                Spacer(modifier = Modifier.height(14.dp))
                SettingsSectionLabel("Legal & Open Source")
                SettingsMenuGroupList(
                    entries = listOf(
                        SettingsMenuEntry(
                            keywords = emptyArray(),
                            icon = AppIcons.Info,
                            title = "Open Source Licenses",
                            subtitle = "LibVLC, Jetpack Compose, Coil, NewPipe Extractor, OkHttp, Room",
                            onClick = { activeLegalDialog = "LICENSES" }
                        ),
                        SettingsMenuEntry(
                            keywords = emptyArray(),
                            icon = AppIcons.Security,
                            title = "Privacy Notice",
                            subtitle = "100% local playback • Zero hidden analytics",
                            onClick = { activeLegalDialog = "PRIVACY" }
                        ),
                        SettingsMenuEntry(
                            keywords = emptyArray(),
                            icon = AppIcons.Info,
                            title = "Terms & Disclaimer",
                            subtitle = "Usage terms & media responsibility",
                            onClick = { activeLegalDialog = "TERMS" }
                        )
                    )
                )
            }

            // Single Clean Donate Button (no instructions, no visible UPI ID)
            item {
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = {
                        try {
                            val uri = Uri.parse(com.kclab.kcplayer.util.AppLogger.DONATE_URL)
                            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                        } catch (_: Exception) {
                            Toast.makeText(context, "Unable to open donation link", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = KCShapes.Pill,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("about_donate_button")
                ) {
                    Icon(AppIcons.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Donate", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            item {
                Spacer(modifier = Modifier.height(18.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Sujeet Gautam",
                        color = colors.text.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }

    // Native Jetpack Compose Legal & Open Source Licenses Dialogs
    activeLegalDialog?.let { dialogType ->
        val dialogTitle = when (dialogType) {
            "LICENSES" -> "Open Source Licenses"
            "PRIVACY" -> "Privacy Notice"
            else -> "Terms & Disclaimer"
        }
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { activeLegalDialog = null },
            title = {
                Text(dialogTitle, color = colors.text, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (dialogType) {
                        "LICENSES" -> {
                            listOf(
                                "LibVLC / VideoLAN" to "GNU Lesser General Public License (LGPL v2.1+) • Hardware & software multi-format video and audio playback engine",
                                "AndroidX Jetpack Compose & Material 3" to "Apache License 2.0 • Copyright © The Android Open Source Project • Declarative UI toolkit",
                                "Coil & Coil Video" to "Apache License 2.0 • Lightweight image loading and video frame thumbnail extraction",
                                "NewPipe Extractor" to "GNU General Public License (GPL v3.0) • Media stream extraction library",
                                "OkHttp" to "Apache License 2.0 • Square, Inc. • HTTP networking and media download client",
                                "AndroidX Room, DataStore & Kotlin Coroutines" to "Apache License 2.0 • Local database, preferences persistence, and asynchronous concurrency"
                            ).forEach { (lib, desc) ->
                                Surface(
                                    shape = KCShapes.Card,
                                    color = colors.card2,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(lib, color = colors.text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        Text(desc, color = colors.muted, fontSize = 11.5.sp, lineHeight = 16.sp)
                                    }
                                }
                            }
                        }
                        "PRIVACY" -> {
                            Text(
                                text = "1. 100% Local Media Playback\nKC Player scans and plays your local videos and music directly on your device. Your media library, watch history, locked videos, and Short engagement scores never leave your device.\n\n" +
                                    "2. Opt-In Network Features\nBy default, KC Player runs 100% offline with zero background traffic. Network connections occur ONLY when you explicitly check for updates, download media, stream a URL, or verify a Pro License.\n\n" +
                                    "3. Zero Tracking or Hidden Telemetry\nKC Player contains no third-party ad SDKs, no behavioral analytics trackers, and no background data harvesting.",
                                color = colors.text,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                        else -> {
                            Text(
                                text = "1. As-Is Software License\nKC Player is provided \"as is\" without warranties of any kind. Users are solely responsible for the media files, streams, and downloads they access or store using the application.\n\n" +
                                    "2. Pro License Terms\nPro Licenses are cryptographically signed and bound to your device fingerprint for the purchased duration. Keep a backup of your license file or UTR reference number for easy restoration after reinstalling.",
                                color = colors.text,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { activeLegalDialog = null },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.accent,
                        contentColor = colors.onAccent
                    ),
                    shape = KCShapes.Pill
                ) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
