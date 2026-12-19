package com.kclab.kcplayer.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.VideoSortOption
import com.kclab.kcplayer.VideoViewMode
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickSettingsDialog(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    videoSubTab: VideoFilterSubTab,
    onSelectVideoSubTab: (VideoFilterSubTab) -> Unit,
    audioSubTab: AudioFilterSubTab,
    onSelectAudioSubTab: (AudioFilterSubTab) -> Unit,
    activeVideoFolder: String? = null,
    activeMusicCategory: String? = null,
    onExitVideoFolder: () -> Unit = {},
    hasActiveAudioItem: Boolean = false,
    isMiniPlayerExpanded: Boolean = false,
    onSetMiniPlayerExpanded: (Boolean) -> Unit = {},
    showVideoTopBarQShot: Boolean = true,
    showVideoTopBarHistory: Boolean = false,
    showVideoTopBarStream: Boolean = false,
    showVideoTopBarSearch: Boolean = false,
    onUpdateVideoTopBarIcons: (Boolean, Boolean, Boolean, Boolean) -> Unit = { _, _, _, _ -> },
    isRearrangingTools: Boolean = false,
    onToggleRearrangeTools: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val strings = KCStrings.current
    val context = LocalContext.current
    val isMusicTab = uiState.currentSection == HomeSection.MUSIC
    val isVideoTab = uiState.currentSection == HomeSection.VIDEOS ||
        uiState.currentSection == HomeSection.HOME ||
        uiState.currentSection == HomeSection.FOLDERS
    val isToolsTab = !isMusicTab && !isVideoTab
    val resolvedVideoFolder = activeVideoFolder ?: uiState.selectedFolder
    val isInsideVideoFolder = isVideoTab && !resolvedVideoFolder.isNullOrBlank()
    val isInsideMusicCategory = isMusicTab && !activeMusicCategory.isNullOrBlank()

    // Staged Media View Mode (Video tab) & Mini-Player state (Music tab)
    val initialVideoViewMode = remember(uiState.isFolderLayoutLocked, uiState.currentSection, videoSubTab) {
        when {
            videoSubTab == VideoFilterSubTab.TREE_VIEW -> VideoFilterSubTab.TREE_VIEW
            uiState.isFolderLayoutLocked || uiState.currentSection == HomeSection.FOLDERS -> VideoFilterSubTab.FOLDERS
            else -> VideoFilterSubTab.ALL
        }
    }
    var stagedVideoTab by remember { mutableStateOf(initialVideoViewMode) }
    var videoViewTabEdited by remember { mutableStateOf(false) }

    var stagedMiniPlayerEnabled by remember(uiState.isMiniPlayerEnabled) {
        mutableStateOf(uiState.isMiniPlayerEnabled)
    }
    var stagedMiniPlayerExpanded by remember(isMiniPlayerExpanded) {
        mutableStateOf(isMiniPlayerExpanded)
    }
    var miniPlayerEdited by remember { mutableStateOf(false) }

    // Staged Card Display & Field toggles (tab-scoped)
    var stagedDurationBadge by remember { mutableStateOf(uiState.showDurationBadge) }
    var stagedVideoName by remember { mutableStateOf(uiState.showVideoName) }
    var stagedVideoFormat by remember { mutableStateOf(uiState.showVideoFormat) }
    var stagedVideoFolder by remember { mutableStateOf(uiState.showVideoFolder) }
    var stagedMusicName by remember { mutableStateOf(uiState.showMusicName) }
    var stagedContinueWatching by remember { mutableStateOf(uiState.showContinueWatching) }
    var stagedLastPlayedCard by remember { mutableStateOf(uiState.showLastPlayedCard) }
    var stagedThumbnails by remember { mutableStateOf(uiState.showThumbnails) }
    var stagedResolutionBadge by remember { mutableStateOf(uiState.showResolutionBadge) }
    var stagedFileSizeBadge by remember { mutableStateOf(uiState.showFileSizeBadge) }
    var stagedStoriesRow by remember { mutableStateOf(uiState.showStoriesRow) }
    var stagedTopBarQShot by remember { mutableStateOf(showVideoTopBarQShot) }
    var stagedTopBarHistory by remember { mutableStateOf(showVideoTopBarHistory) }
    var stagedTopBarStream by remember { mutableStateOf(showVideoTopBarStream) }
    var stagedTopBarSearch by remember { mutableStateOf(showVideoTopBarSearch) }
    var stagedShowHiddenFiles by remember { mutableStateOf(uiState.showHiddenFiles) }
    var stagedBlurredCoverBg by remember { mutableStateOf(uiState.showBlurredCoverBg) }

    var showRequestToolDialog by remember { mutableStateOf(false) }
    var requestToolName by remember { mutableStateOf("") }
    var requestToolNotes by remember { mutableStateOf("") }
    var quickSortMenuExpanded by remember { mutableStateOf(false) }

    val activeFolderKey = resolvedVideoFolder?.let { "vfolder_$it" }
    val effectiveVideoViewMode = if (activeFolderKey != null) {
        if (uiState.perFolderViewModes[activeFolderKey] == "LIST") VideoViewMode.LIST
        else if (uiState.perFolderViewModes[activeFolderKey] == "GRID") VideoViewMode.GRID
        else uiState.videoViewMode
    } else {
        uiState.videoViewMode
    }
    val effectiveVideoGridCols = if (activeFolderKey != null) {
        uiState.perFolderGridColumns[activeFolderKey] ?: uiState.videoGridColumns
    } else {
        uiState.videoGridColumns
    }

    val folderDisplayName = resolvedVideoFolder?.substringAfterLast('/')?.ifEmpty { resolvedVideoFolder }
    val quickTitle = when {
        isInsideVideoFolder -> "${folderDisplayName ?: "Folder"} Settings"
        isInsideMusicCategory -> "${activeMusicCategory ?: "Folder"} Settings"
        isMusicTab -> strings.musicQuickSettings
        isVideoTab -> "Quick Settings"
        else -> strings.toolsQuickSettings
    }

    com.kclab.kcplayer.ui.components.IosModalBottomSheet(
        onDismissRequest = onDismiss,
        maxHeightFraction = 0.68f,
        scrollable = true,
        alwaysCentered = true,
        modifier = Modifier.testTag("quick_settings_dialog")
    ) {
        val quickConfig = androidx.compose.ui.platform.LocalConfiguration.current
        val isQuickLandscape = quickConfig.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ||
            quickConfig.screenWidthDp >= 600
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: "Quick Settings" + Icon-only Grid, Grid Size, Sort buttons next to Quick Settings on Video Tab
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = quickTitle,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    color = kcColors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (isVideoTab) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isFolderSubTab = !isInsideVideoFolder && stagedVideoTab == VideoFilterSubTab.FOLDERS
                        val isTreeSubTab = !isInsideVideoFolder && stagedVideoTab == VideoFilterSubTab.TREE_VIEW
                        val currentIsGrid = if (isFolderSubTab) {
                            uiState.folderViewMode == VideoViewMode.GRID
                        } else {
                            effectiveVideoViewMode == VideoViewMode.GRID
                        }

                        // 1. Grid / List Toggle (Icon Only; hidden in Tree View since Tree is hierarchical list)
                        if (!isTreeSubTab) {
                            Surface(
                                shape = CircleShape,
                                color = kcColors.card2,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (isFolderSubTab) {
                                            viewModel.toggleFolderViewMode()
                                        } else if (activeFolderKey != null) {
                                            viewModel.togglePerFolderViewMode(activeFolderKey, uiState.videoViewMode == VideoViewMode.GRID)
                                        } else {
                                            viewModel.setVideoViewMode(
                                                if (uiState.videoViewMode == VideoViewMode.GRID) VideoViewMode.LIST else VideoViewMode.GRID
                                            )
                                        }
                                    }
                                    .testTag("video_view_mode_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (currentIsGrid) AppIcons.GridView else AppIcons.ViewList,
                                        contentDescription = "Toggle Grid/List View",
                                        tint = kcColors.text,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // 2. Grid Size Cycle (Video: Portrait 2-4, Landscape 4-6; Folder: Portrait 3-5, Landscape 4-6)
                        if (currentIsGrid && !isTreeSubTab) {
                            val displayedCols = if (isFolderSubTab) {
                                if (isQuickLandscape) uiState.folderGridColumns.coerceIn(4, 6)
                                else uiState.folderGridColumns.coerceIn(3, 5)
                            } else {
                                if (isQuickLandscape) effectiveVideoGridCols.coerceIn(4, 6)
                                else effectiveVideoGridCols.coerceIn(2, 4)
                            }
                            Surface(
                                shape = CircleShape,
                                color = kcColors.card2,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (isFolderSubTab) {
                                            viewModel.cycleFolderGridColumns(isQuickLandscape)
                                        } else if (activeFolderKey != null) {
                                            viewModel.cyclePerFolderGridColumns(activeFolderKey, displayedCols, isQuickLandscape)
                                        } else {
                                            viewModel.cycleVideoGridColumns(isQuickLandscape)
                                        }
                                    }
                                    .testTag("video_grid_size_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.GridSize,
                                        contentDescription = "Grid Size (${displayedCols}x)",
                                        tint = kcColors.text,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }

                        // 3. Sort Button (Icon Only)
                        Box {
                            Surface(
                                shape = CircleShape,
                                color = kcColors.card2,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable { quickSortMenuExpanded = true }
                                    .testTag("video_sort_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = AppIcons.Sort,
                                        contentDescription = "Sort Videos",
                                        tint = kcColors.accent,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            if (quickSortMenuExpanded) {
                                com.kclab.kcplayer.ui.components.IosActionSheet(
                                    onDismissRequest = { quickSortMenuExpanded = false },
                                    title = "Sort Videos",
                                    actions = VideoSortOption.values().map { option ->
                                        val sortIcon = when (option) {
                                            VideoSortOption.DATE_DESC -> AppIcons.History
                                            VideoSortOption.DATE_ASC -> AppIcons.ArrowUpward
                                            VideoSortOption.NAME_ASC -> AppIcons.Sort
                                            VideoSortOption.NAME_DESC -> AppIcons.SwapVert
                                            VideoSortOption.DURATION_DESC -> AppIcons.Timer
                                            VideoSortOption.DURATION_ASC -> AppIcons.Speed
                                            VideoSortOption.SIZE_DESC -> AppIcons.Storage
                                            VideoSortOption.SIZE_ASC -> AppIcons.Folder
                                        }
                                        com.kclab.kcplayer.ui.components.IosSheetAction(
                                            label = option.displayName,
                                            icon = sortIcon,
                                            isSelected = uiState.videoSortOption == option,
                                            onClick = { viewModel.setVideoSortOption(option) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (isToolsTab) {
                // TOOLS TAB QUICK SETTINGS: Rearrange Tools, Recently Used Tools & Request a Tool
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Tools Layout",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = kcColors.muted
                    )
                    Surface(
                        shape = KCShapes.Card,
                        color = if (isRearrangingTools) kcColors.accent.copy(alpha = 0.14f) else kcColors.card2,
                        border = BorderStroke(
                            1.dp,
                            if (isRearrangingTools) kcColors.accent else kcColors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable {
                                onToggleRearrangeTools()
                                onDismiss()
                            }
                            .testTag("quick_settings_rearrange_tools")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (isRearrangingTools) AppIcons.Check else AppIcons.SwapVert,
                                contentDescription = "Rearrange Tools",
                                tint = if (isRearrangingTools) kcColors.accent else kcColors.text,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isRearrangingTools) "Done Rearranging Tools" else "Rearrange Tools",
                                    color = if (isRearrangingTools) kcColors.accent else kcColors.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isRearrangingTools) {
                                        "Exit rearrange mode on the Tools grid"
                                    } else {
                                        "Customize the order of tools on your Tools tab"
                                    },
                                    color = kcColors.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                            Icon(
                                imageVector = AppIcons.KeyboardArrowRight,
                                contentDescription = null,
                                tint = kcColors.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                HorizontalDivider(color = kcColors.border)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Recently Used Tools",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = kcColors.muted
                    )
                    val toolMeta = uiState.recentTools.mapNotNull { subName ->
                        val sub = runCatching { SubPage.valueOf(subName) }.getOrNull() ?: return@mapNotNull null
                        val meta = when (sub) {
                            SubPage.STATUS_SAVER -> "Status Saver" to AppIcons.Download
                            SubPage.TOOLS_CASTING -> "Cast / DLNA" to AppIcons.Cast
                            SubPage.NETWORK_STREAM -> "Network" to AppIcons.Language
                            SubPage.VIDEO_DOWNLOADER -> "Download" to AppIcons.CloudDownload
                            SubPage.SHARE_RECEIVE -> "LAN Share" to AppIcons.Wifi
                            SubPage.PLAYLISTS -> "Playlists" to AppIcons.QueueMusic
                            SubPage.CHAPTER_VIDEOS -> "Chapters" to AppIcons.BookmarkAdd
                            SubPage.PRIVATE_VIDEOS -> "Private" to AppIcons.Lock
                            SubPage.TOOLS_BATCH_RENAME -> "Batch Tools" to AppIcons.DriveFileMove
                            SubPage.TOOLS_FILE_HASH -> "File Hash" to AppIcons.Fingerprint
                            SubPage.AUDIO_TAG_EDITOR -> "Tag Editor" to AppIcons.EditNote
                            SubPage.STATISTICS -> "Statistics" to AppIcons.Analytics
                            SubPage.HISTORY -> "History" to AppIcons.History
                            else -> return@mapNotNull null
                        }
                        Triple(sub, meta.first, meta.second)
                    }
                    if (toolMeta.isEmpty()) {
                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2,
                            border = BorderStroke(0.5.dp, kcColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "No tools opened yet. Any tool you open from Tools will appear here for one-tap access.",
                                color = kcColors.muted,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            toolMeta.forEach { (sub, label, icon) ->
                                QuickShortcutChip(
                                    icon = icon,
                                    label = label,
                                    onClick = {
                                        onDismiss()
                                        if (sub == SubPage.STATUS_SAVER) {
                                            viewModel.loadWhatsAppStatuses()
                                        }
                                        viewModel.navigateToSubPage(sub)
                                    }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = kcColors.border)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Feedback & Suggestions",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = kcColors.muted
                    )
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2,
                        border = BorderStroke(1.dp, kcColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .clickable { showRequestToolDialog = true }
                            .testTag("request_tool_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Email,
                                contentDescription = "Request a Tool",
                                tint = kcColors.text,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Request a Tool",
                                    color = kcColors.text,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Suggest a new utility or media tool for KC Player",
                                    color = kcColors.muted,
                                    fontSize = 11.5.sp
                                )
                            }
                            Icon(
                                imageVector = AppIcons.KeyboardArrowRight,
                                contentDescription = null,
                                tint = kcColors.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            } else {
                // MUSIC TAB MINI PLAYER OR VIDEO TAB MEDIA VIEW MODE
                if (isMusicTab) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.miniPlayer,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = kcColors.muted
                        )
                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2.copy(alpha = 0.72f),
                            border = BorderStroke(0.5.dp, kcColors.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_settings_mini_player_tile")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.MusicTab,
                                            contentDescription = strings.miniPlayer,
                                            tint = if (stagedMiniPlayerEnabled) kcColors.accent else kcColors.muted,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Column {
                                            Text(
                                                text = strings.floatingMiniPlayer,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = kcColors.text
                                            )
                                            Text(
                                                text = when {
                                                    !stagedMiniPlayerEnabled -> strings.disableMiniPlayer
                                                    stagedMiniPlayerExpanded -> strings.expandBar
                                                    else -> strings.collapseToDisc
                                                },
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = kcColors.muted
                                            )
                                        }
                                    }
                                    Switch(
                                        checked = stagedMiniPlayerEnabled,
                                        onCheckedChange = { enabled ->
                                            stagedMiniPlayerEnabled = enabled
                                            miniPlayerEdited = true
                                            if (!enabled) stagedMiniPlayerExpanded = false
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = kcColors.onAccent,
                                            checkedTrackColor = kcColors.accent,
                                            uncheckedThumbColor = kcColors.muted,
                                            uncheckedTrackColor = kcColors.border
                                        )
                                    )
                                }

                                if (stagedMiniPlayerEnabled) {
                                    QuickSegmentedPillRow(
                                        options = listOf(strings.collapseToDisc, strings.expandBar),
                                        selectedIndex = if (stagedMiniPlayerExpanded) 1 else 0,
                                        onSelect = { idx ->
                                            stagedMiniPlayerEnabled = true
                                            stagedMiniPlayerExpanded = (idx == 1)
                                            miniPlayerEdited = true
                                            viewModel.setMiniPlayerEnabled(true)
                                            onSetMiniPlayerExpanded(stagedMiniPlayerExpanded)
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Music Tab Fields
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Card Info & Badges",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = kcColors.muted
                        )
                        QuickMultiTogglePillRow(
                            items = listOf(
                                Triple("Music Name", stagedMusicName) { stagedMusicName = !stagedMusicName },
                                Triple("Thumbnail", stagedThumbnails) { stagedThumbnails = !stagedThumbnails },
                                Triple("Extension", stagedVideoFormat) { stagedVideoFormat = !stagedVideoFormat },
                                Triple("Duration", stagedDurationBadge) { stagedDurationBadge = !stagedDurationBadge },
                                Triple("Size", stagedFileSizeBadge) { stagedFileSizeBadge = !stagedFileSizeBadge }
                            )
                        )
                    }
                } else if (isInsideVideoFolder && activeFolderKey != null) {
                    // FOLDER-SPECIFIC QUICK SETTINGS (tailored strictly to the currently opened folder)
                    val isFolderGrid = effectiveVideoViewMode == VideoViewMode.GRID
                    val colOptions = if (isQuickLandscape) listOf(4, 5, 6) else listOf(2, 3, 4)
                    val clampedFolderCols = effectiveVideoGridCols.coerceIn(colOptions.first(), colOptions.last())

                    // 1. Folder Layout (List vs Grid + Grid Columns for this folder)
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2.copy(alpha = 0.58f),
                        border = BorderStroke(0.5.dp, kcColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "FOLDER LAYOUT",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = kcColors.muted
                            )
                            QuickSegmentedPillRow(
                                options = listOf("List View", "Grid View"),
                                selectedIndex = if (isFolderGrid) 1 else 0,
                                onSelect = { idx ->
                                    val wantGrid = idx == 1
                                    if (wantGrid != isFolderGrid) {
                                        viewModel.togglePerFolderViewMode(activeFolderKey, uiState.videoViewMode == VideoViewMode.GRID)
                                    }
                                }
                            )
                            if (isFolderGrid) {
                                Text(
                                    text = "GRID COLUMNS",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                    color = kcColors.muted
                                )
                                QuickSegmentedPillRow(
                                    options = colOptions.map { "${it}x" },
                                    selectedIndex = colOptions.indexOf(clampedFolderCols).coerceAtLeast(0),
                                    onSelect = { idx ->
                                        viewModel.setPerFolderGridColumns(activeFolderKey, colOptions[idx])
                                    }
                                )
                            }
                        }
                    }

                    // 2. Folder Video Card Display
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2.copy(alpha = 0.58f),
                        border = BorderStroke(0.5.dp, kcColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "FOLDER CARD DISPLAY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = kcColors.muted
                            )
                            QuickMultiTogglePillRow(
                                items = listOf(
                                    Triple("Video Name", stagedVideoName) { stagedVideoName = !stagedVideoName },
                                    Triple("Extension", stagedVideoFormat) { stagedVideoFormat = !stagedVideoFormat },
                                    Triple("Thumbnail", stagedThumbnails) { stagedThumbnails = !stagedThumbnails }
                                )
                            )
                            HorizontalDivider(color = kcColors.border.copy(alpha = 0.65f))
                            Text(
                                text = "BADGES",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                                color = kcColors.muted
                            )
                            QuickMultiTogglePillRow(
                                items = listOf(
                                    Triple("Duration", stagedDurationBadge) { stagedDurationBadge = !stagedDurationBadge },
                                    Triple("Resolution", stagedResolutionBadge) { stagedResolutionBadge = !stagedResolutionBadge },
                                    Triple("Size", stagedFileSizeBadge) { stagedFileSizeBadge = !stagedFileSizeBadge }
                                )
                            )
                        }
                    }

                    // 3. Folder Quick Actions
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickShortcutChip(
                            icon = AppIcons.Refresh,
                            label = "Rescan Folder",
                            onClick = {
                                viewModel.scanDeviceVideos()
                                onDismiss()
                            }
                        )
                        if (!resolvedVideoFolder.isNullOrBlank()) {
                            QuickShortcutChip(
                                icon = AppIcons.VisibilityOff,
                                label = "Hide Folder",
                                onClick = {
                                    viewModel.hideSelectedFolders(overrideNames = setOf(resolvedVideoFolder))
                                    onExitVideoFolder()
                                    onDismiss()
                                }
                            )
                        }
                    }
                } else {
                    val isFolderQuickMode = stagedVideoTab == VideoFilterSubTab.FOLDERS && resolvedVideoFolder == null
                    val isTreeQuickMode = stagedVideoTab == VideoFilterSubTab.TREE_VIEW && resolvedVideoFolder == null

                    // 1. View & Library Mode (Organized Card)
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2.copy(alpha = 0.58f),
                        border = BorderStroke(0.5.dp, kcColors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "VIEW & LIBRARY",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.6.sp,
                                color = kcColors.muted
                            )
                            val options = listOf(
                                VideoFilterSubTab.FOLDERS to "Folders",
                                VideoFilterSubTab.ALL to "All Videos",
                                VideoFilterSubTab.TREE_VIEW to "Tree View"
                            )
                            QuickSegmentedPillRow(
                                options = options.map { it.second },
                                selectedIndex = options.indexOfFirst { it.first == stagedVideoTab }.coerceAtLeast(0),
                                onSelect = { idx ->
                                    stagedVideoTab = options[idx].first
                                    videoViewTabEdited = true
                                }
                            )
                        }
                    }

                    if (isFolderQuickMode) {
                        // Folder View Specific Options
                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2.copy(alpha = 0.58f),
                            border = BorderStroke(0.5.dp, kcColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "FOLDER VIEW OPTIONS",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    color = kcColors.muted
                                )
                                QuickMultiTogglePillRow(
                                    items = listOf(
                                        Triple("Folder Name", stagedVideoFolder) { stagedVideoFolder = !stagedVideoFolder },
                                        Triple("Last Played", stagedLastPlayedCard) { stagedLastPlayedCard = !stagedLastPlayedCard }
                                    )
                                )
                                HorizontalDivider(color = kcColors.border.copy(alpha = 0.65f))
                                Text(
                                    text = "TOP BAR ICONS",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                    color = kcColors.muted
                                )
                                QuickMultiTogglePillRow(
                                    items = listOf(
                                        Triple("History", stagedTopBarHistory) { stagedTopBarHistory = !stagedTopBarHistory },
                                        Triple("Search", stagedTopBarSearch) { stagedTopBarSearch = !stagedTopBarSearch }
                                    )
                                )
                            }
                        }
                    } else {
                        // 2. Card Display (Info + Badges neatly grouped)
                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2.copy(alpha = 0.58f),
                            border = BorderStroke(0.5.dp, kcColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = if (isTreeQuickMode) "TREE DISPLAY" else "CARD DISPLAY",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.6.sp,
                                    color = kcColors.muted
                                )
                                QuickMultiTogglePillRow(
                                    items = listOf(
                                        Triple("Video Name", stagedVideoName) { stagedVideoName = !stagedVideoName },
                                        Triple("Folder Name", stagedVideoFolder) { stagedVideoFolder = !stagedVideoFolder },
                                        Triple("Extension", stagedVideoFormat) { stagedVideoFormat = !stagedVideoFormat }
                                    )
                                )
                                HorizontalDivider(color = kcColors.border.copy(alpha = 0.65f))
                                Text(
                                    text = "BADGES & THUMBNAILS",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                    color = kcColors.muted
                                )
                                QuickMultiTogglePillRow(
                                    items = listOf(
                                        Triple("Thumbnail", stagedThumbnails) { stagedThumbnails = !stagedThumbnails },
                                        Triple("Duration", stagedDurationBadge) { stagedDurationBadge = !stagedDurationBadge },
                                        Triple("Resolution", stagedResolutionBadge) { stagedResolutionBadge = !stagedResolutionBadge },
                                        Triple("Size", stagedFileSizeBadge) { stagedFileSizeBadge = !stagedFileSizeBadge }
                                    )
                                )
                            }
                        }

                        // 3. Home Feed & Top Bar Shortcuts (Neatly grouped; Shorts & Stream top-bar toggles removed)
                        Surface(
                            shape = KCShapes.Card,
                            color = kcColors.card2.copy(alpha = 0.58f),
                            border = BorderStroke(0.5.dp, kcColors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!isTreeQuickMode) {
                                    Text(
                                        text = "HOME FEED",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        letterSpacing = 0.6.sp,
                                        color = kcColors.muted
                                    )
                                    QuickMultiTogglePillRow(
                                        items = listOf(
                                            Triple("Last Played", stagedLastPlayedCard) { stagedLastPlayedCard = !stagedLastPlayedCard },
                                            Triple("Continue", stagedContinueWatching) { stagedContinueWatching = !stagedContinueWatching },
                                            Triple("Shorts Row", stagedStoriesRow) { stagedStoriesRow = !stagedStoriesRow }
                                        )
                                    )
                                    HorizontalDivider(color = kcColors.border.copy(alpha = 0.65f))
                                }
                                Text(
                                    text = "TOP BAR ICONS",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.5.sp,
                                    color = kcColors.muted
                                )
                                QuickMultiTogglePillRow(
                                    items = listOf(
                                        Triple("History", stagedTopBarHistory) { stagedTopBarHistory = !stagedTopBarHistory },
                                        Triple("Search", stagedTopBarSearch) { stagedTopBarSearch = !stagedTopBarSearch }
                                    )
                                )
                            }
                        }
                    }

                    // Dedicated Show Hidden Files Toggle Switch (applies across Video, Folder & Tree views)
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2.copy(alpha = 0.58f),
                        border = BorderStroke(0.5.dp, kcColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_settings_show_hidden_files_tile")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.FolderOpen,
                                    contentDescription = "Show Hidden Files",
                                    tint = if (stagedShowHiddenFiles) kcColors.accent else kcColors.muted,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = "Show Hidden Files",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = kcColors.text
                                    )
                                    Text(
                                        text = "Include dot-folders, .nomedia & system videos",
                                        fontSize = 10.5.sp,
                                        color = kcColors.muted
                                    )
                                }
                            }
                            Switch(
                                checked = stagedShowHiddenFiles,
                                onCheckedChange = { stagedShowHiddenFiles = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = kcColors.onAccent,
                                    checkedTrackColor = kcColors.accent,
                                    uncheckedThumbColor = kcColors.muted,
                                    uncheckedTrackColor = kcColors.border
                                ),
                                modifier = Modifier.testTag("quick_settings_show_hidden_files_switch")
                            )
                        }
                    }
                }

                // Context shortcuts & Blurred Cover Background toggle for Music tab
                if (isMusicTab) {
                    Surface(
                        shape = KCShapes.Card,
                        color = kcColors.card2.copy(alpha = 0.72f),
                        border = BorderStroke(0.5.dp, kcColors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_settings_blurred_cover_bg_tile")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Palette,
                                    contentDescription = "Blurred Cover Background",
                                    tint = if (stagedBlurredCoverBg) kcColors.accent else kcColors.muted,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column {
                                    Text(
                                        text = "Blurred Cover Background",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = kcColors.text
                                    )
                                    Text(
                                        text = "Show blurred album art in fullscreen player",
                                        fontSize = 11.sp,
                                        color = kcColors.muted
                                    )
                                }
                            }
                            Switch(
                                checked = stagedBlurredCoverBg,
                                onCheckedChange = { enabled ->
                                    stagedBlurredCoverBg = enabled
                                    viewModel.setShowBlurredCoverBg(enabled)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = kcColors.onAccent,
                                    checkedTrackColor = kcColors.accent,
                                    uncheckedThumbColor = kcColors.muted,
                                    uncheckedTrackColor = kcColors.border
                                ),
                                modifier = Modifier.testTag("quick_settings_blurred_cover_bg_switch")
                            )
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickShortcutChip(
                            icon = AppIcons.QueueMusic,
                            label = "Playlists",
                            onClick = {
                                onDismiss()
                                viewModel.navigateToSubPage(SubPage.PLAYLISTS)
                            }
                        )
                        QuickShortcutChip(
                            icon = AppIcons.LibraryMusic,
                            label = "Music Settings",
                            onClick = {
                                onDismiss()
                                viewModel.navigateToSubPage(SubPage.SETTINGS_MUSIC)
                            }
                        )
                    }
                }
            }

            // Footer Buttons: Cancel | Done
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isToolsTab) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("quick_settings_cancel")
                    ) {
                        Text(
                            text = strings.cancel,
                            color = kcColors.muted,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                }
                TextButton(
                    onClick = {
                        if (!isToolsTab) {
                            // 1. Apply Mini Player (Music tab) or Media View Mode (Video tab)
                            if (isMusicTab) {
                                if (miniPlayerEdited || stagedMiniPlayerEnabled != uiState.isMiniPlayerEnabled) {
                                    viewModel.setMiniPlayerEnabled(stagedMiniPlayerEnabled)
                                    if (stagedMiniPlayerEnabled) {
                                        onSetMiniPlayerExpanded(stagedMiniPlayerExpanded)
                                    }
                                }
                            } else if (videoViewTabEdited) {
                                val wantFolder = stagedVideoTab == VideoFilterSubTab.FOLDERS
                                if (wantFolder != uiState.isFolderLayoutLocked) {
                                    viewModel.toggleFolderLayoutLock(forceEnabled = wantFolder)
                                }
                                viewModel.selectFolder(null)
                                onSelectVideoSubTab(stagedVideoTab)
                            }

                            // 2. Apply Card Display & Field toggles scoped to active tab
                            viewModel.setShowDurationBadge(stagedDurationBadge)
                            viewModel.setShowVideoFormat(stagedVideoFormat)
                            viewModel.setShowThumbnails(stagedThumbnails)
                            viewModel.setShowFileSizeBadge(stagedFileSizeBadge)
                            if (isMusicTab) {
                                viewModel.setShowMusicName(stagedMusicName)
                                viewModel.setShowBlurredCoverBg(stagedBlurredCoverBg)
                            } else {
                                viewModel.setShowVideoName(stagedVideoName)
                                viewModel.setShowVideoFolder(stagedVideoFolder)
                                viewModel.setShowLastPlayedCard(stagedLastPlayedCard)
                                viewModel.setShowContinueWatching(stagedContinueWatching)
                                viewModel.setShowResolutionBadge(stagedResolutionBadge)
                                viewModel.setShowStoriesRow(stagedStoriesRow)
                                if (stagedShowHiddenFiles != uiState.showHiddenFiles) {
                                    viewModel.setShowHiddenFiles(stagedShowHiddenFiles)
                                }
                                onUpdateVideoTopBarIcons(
                                    stagedTopBarQShot,
                                    stagedTopBarHistory,
                                    stagedTopBarStream,
                                    stagedTopBarSearch
                                )
                            }
                        }

                        onDismiss()
                    },
                    modifier = Modifier.testTag("quick_settings_done")
                ) {
                    Text(
                        text = if (isToolsTab) strings.close else strings.done,
                        color = kcColors.text,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }

    if (showRequestToolDialog) {
        com.kclab.kcplayer.ui.components.IosAlertSheet(
            onDismissRequest = { showRequestToolDialog = false },
            title = {
                Text(
                    text = "Request a Tool",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    letterSpacing = (-0.3).sp,
                    color = kcColors.text
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Describe the tool or feature you would like added to KC Player.",
                        color = kcColors.muted,
                        fontSize = 13.sp
                    )
                    OutlinedTextField(
                        value = requestToolName,
                        onValueChange = { requestToolName = it },
                        label = { Text("Tool Name") },
                        singleLine = true,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = requestToolNotes,
                        onValueChange = { requestToolNotes = it },
                        label = { Text("How should it work?") },
                        minLines = 2,
                        maxLines = 4,
                        shape = KCShapes.TextField,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val subject = "KC Player Tool Request: ${requestToolName.ifBlank { "New Tool" }}"
                        val body = "Requested Tool: ${requestToolName.ifBlank { "(Not specified)" }}\n\nDetails:\n${requestToolNotes.ifBlank { "Please consider adding this tool to KC Player." }}"
                        try {
                            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                                data = Uri.parse("mailto:${com.kclab.kcplayer.util.AppLogger.DEVELOPER_EMAIL}")
                                putExtra(Intent.EXTRA_SUBJECT, subject)
                                putExtra(Intent.EXTRA_TEXT, body)
                            }
                            context.startActivity(emailIntent)
                        } catch (_: Exception) {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText(subject, "$subject\n\n$body"))
                            Toast.makeText(context, "Copied request for ${com.kclab.kcplayer.util.AppLogger.DEVELOPER_EMAIL}", Toast.LENGTH_LONG).show()
                        }
                        showRequestToolDialog = false
                        onDismiss()
                    },
                    enabled = requestToolName.isNotBlank() || requestToolNotes.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = kcColors.accent, contentColor = kcColors.onAccent),
                    shape = KCShapes.Pill
                ) {
                    Text("Send Request", color = kcColors.onAccent, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRequestToolDialog = false }) {
                    Text("Cancel", color = kcColors.muted)
                }
            }
        )
    }
}

@Composable
private fun QuickSegmentedPillRow(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val kcColors = KCTheme.colors
    Surface(
        shape = KCShapes.Pill,
        color = kcColors.card2,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            options.forEachIndexed { index, label ->
                val isSelected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(KCShapes.Pill)
                        .background(if (isSelected) kcColors.text else Color.Transparent)
                        .clickable { onSelect(index) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) kcColors.bg else kcColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickMultiTogglePillRow(
    items: List<Triple<String, Boolean, () -> Unit>>
) {
    val kcColors = KCTheme.colors
    Surface(
        shape = KCShapes.Pill,
        color = kcColors.card2,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            items.forEach { (label, isSelected, onToggle) ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(KCShapes.Pill)
                        .background(if (isSelected) kcColors.text else Color.Transparent)
                        .clickable { onToggle() }
                        .padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) kcColors.bg else kcColors.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickShortcutChip(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val kcColors = KCTheme.colors
    Surface(
        shape = KCShapes.Pill,
        color = kcColors.card2,
        modifier = Modifier
            .clip(KCShapes.Pill)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = kcColors.text,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = kcColors.text,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}
