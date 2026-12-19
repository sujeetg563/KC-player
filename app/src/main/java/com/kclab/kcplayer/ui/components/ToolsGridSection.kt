package com.kclab.kcplayer.ui.components

import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.SubPage
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.kcResponsiveIconSize

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import com.kclab.kcplayer.ui.theme.PlusJakartaSansFontFamily

private data class KCToolGridItem(
    val id: String,
    val title: String,
    val keywords: String,
    val icon: ImageVector,
    val iconTint: Color,
    val badgeText: String? = null,
    val onClick: () -> Unit
)

/**
 * Clean 3-column (4 in landscape) Tools Grid matching the monochrome KC Player card tile aesthetic.
 * Icons sit directly on the 20dp surface tile with no colored badges or circles behind them.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KCToolsGridSection(
    videos: List<MediaItem>,
    audios: List<MediaItem>,
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    isRearranging: Boolean = false,
    onRearrangingChange: (Boolean) -> Unit = {},
    searchQueryOverride: String? = null,
    gridState: LazyGridState? = null,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current

    var selectedToolId by remember { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(isRearranging) {
        if (!isRearranging) selectedToolId = null
    }

    val iconDownload = AppIcons.Download
    val iconHeadphones = AppIcons.Headphones
    val iconCut = AppIcons.ContentCut
    val iconLock = AppIcons.Lock
    val iconWifi = AppIcons.Wifi
    val iconLanguage = AppIcons.Language
    val iconCloudDownload = AppIcons.CloudDownload
    val iconQueueMusic = AppIcons.QueueMusic
    val iconBookmark = AppIcons.BookmarkAdd
    val iconEdit = AppIcons.Edit
    val iconAnalytics = AppIcons.Analytics
    val iconHistory = AppIcons.History

    val activeDownloadCount = remember(uiState.downloadTasks) {
        uiState.downloadTasks.count { it.statusType.isActiveOrPending }
    }
    val lockedCount = uiState.lockedVideoIds.size

    val tintSapphire = kcColors.accent
    val tintIndigo = if (kcColors.isLight) Color(0xFF4F46E5) else Color(0xFF818CF8)
    val tintTeal = if (kcColors.isLight) Color(0xFF0D9488) else Color(0xFF2DD4BF)
    val tintViolet = if (kcColors.isLight) Color(0xFF7C3AED) else Color(0xFFA78BFA)
    val tintEmerald = kcColors.iosGreen
    val tintAmber = if (kcColors.isLight) Color(0xFFD97706) else Color(0xFFFBBF24)
    val tintRose = kcColors.iosRed
    val tintSky = if (kcColors.isLight) Color(0xFF0284C7) else Color(0xFF38BDF8)

    val defaultTools = remember(viewModel, kcColors.isLight, kcColors.accent, activeDownloadCount, lockedCount) {
        listOf(
            KCToolGridItem(
                id = "video_downloader",
                title = "Video Downloader",
                keywords = "video audio downloader url http youtube playlist download",
                icon = iconDownload,
                iconTint = tintSapphire,
                badgeText = if (activeDownloadCount > 0) "$activeDownloadCount" else null
            ) { viewModel.navigateToSubPage(SubPage.VIDEO_DOWNLOADER) },

            KCToolGridItem(
                id = "mp4_to_mp3",
                title = "MP4 to MP3",
                keywords = "mp4 to mp3 video audio converter batch 128k 192k 320k extract",
                icon = iconHeadphones,
                iconTint = tintViolet
            ) { viewModel.navigateToSubPage(SubPage.TOOLS_MP4_TO_MP3) },

            KCToolGridItem(
                id = "audio_splitter",
                title = "Audio Splitter",
                keywords = "audio splitter cut split equal parts duration interval mp3",
                icon = iconCut,
                iconTint = tintRose
            ) { viewModel.navigateToSubPage(SubPage.TOOLS_AUDIO_SPLITTER) },

            KCToolGridItem(
                id = "private_vault",
                title = "Private Vault",
                keywords = "private videos vault pin biometric lock hide",
                icon = iconLock,
                iconTint = tintIndigo,
                badgeText = if (lockedCount > 0) "$lockedCount" else null
            ) { viewModel.navigateToSubPage(SubPage.PRIVATE_VIDEOS) },

            KCToolGridItem(
                id = "wifi_transfer",
                title = "Wi-Fi Transfer",
                keywords = "wifi file transfer lan share receive http local",
                icon = iconWifi,
                iconTint = tintTeal
            ) { viewModel.navigateToSubPage(SubPage.SHARE_RECEIVE) },

            KCToolGridItem(
                id = "network_stream",
                title = "Network Stream",
                keywords = "network stream hls dash rtsp smb nfs webdav ftp",
                icon = iconLanguage,
                iconTint = tintSky
            ) { viewModel.navigateToSubPage(SubPage.NETWORK_STREAM) },

            KCToolGridItem(
                id = "status_saver",
                title = "Status Saver",
                keywords = "whatsapp status saver download images videos",
                icon = iconCloudDownload,
                iconTint = tintEmerald
            ) {
                viewModel.loadWhatsAppStatuses()
                viewModel.navigateToSubPage(SubPage.STATUS_SAVER)
            },

            KCToolGridItem(
                id = "playlists",
                title = "Playlists",
                keywords = "playlists m3u pls import export audio video",
                icon = iconQueueMusic,
                iconTint = tintAmber
            ) { viewModel.navigateToSubPage(SubPage.PLAYLISTS) },

            KCToolGridItem(
                id = "chapters",
                title = "Chapters",
                keywords = "chapter wise videos timestamp",
                icon = iconBookmark,
                iconTint = tintSapphire
            ) { viewModel.navigateToSubPage(SubPage.CHAPTER_VIDEOS) },

            KCToolGridItem(
                id = "tag_editor",
                title = "Tag Editor",
                keywords = "audio tag editor id3 metadata cover art",
                icon = iconEdit,
                iconTint = tintViolet
            ) { viewModel.openAudioTagEditor(null) },

            KCToolGridItem(
                id = "statistics",
                title = "Statistics",
                keywords = "media statistics analytics library count",
                icon = iconAnalytics,
                iconTint = tintTeal
            ) { viewModel.navigateToSubPage(SubPage.STATISTICS) },

            KCToolGridItem(
                id = "history",
                title = "History",
                keywords = "playback history continue watching recent",
                icon = iconHistory,
                iconTint = tintIndigo
            ) { viewModel.navigateToSubPage(SubPage.HISTORY) }
        )
    }

    val orderedTools = remember(defaultTools, uiState.toolsOrder) {
        if (uiState.toolsOrder.isEmpty()) {
            defaultTools
        } else {
            val byId = defaultTools.associateBy { it.id }
            val ordered = uiState.toolsOrder.mapNotNull { byId[it] }
            val remaining = defaultTools.filter { item -> ordered.none { it.id == item.id } }
            ordered + remaining
        }
    }

    val query = (searchQueryOverride ?: uiState.searchQuery).trim()
    val visibleTools = remember(orderedTools, query) {
        if (query.isBlank()) orderedTools
        else orderedTools.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.keywords.contains(query, ignoreCase = true)
        }
    }

    fun moveTool(fromIndex: Int, toIndex: Int) {
        if (fromIndex == toIndex || fromIndex !in orderedTools.indices || toIndex !in orderedTools.indices) return
        val mutable = orderedTools.map { it.id }.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        viewModel.updateToolsOrder(mutable)
    }

    val effectiveGridState = gridState ?: rememberLazyGridState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (kcColors.isLight) androidx.compose.ui.graphics.Color.Transparent else kcColors.bg),
        contentAlignment = Alignment.TopCenter
    ) {
        val responsiveCols = if (maxWidth >= 600.dp) 4 else 3

        LazyVerticalGrid(
            columns = GridCells.Fixed(responsiveCols),
            state = effectiveGridState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = KCSpacing.MaxContentWidth)
                .testTag("tools_grid"),
            contentPadding = PaddingValues(
                start = KCSpacing.ScreenHorizontal,
                end = KCSpacing.ScreenHorizontal,
                top = KCSpacing.Md,
                bottom = KCSpacing.BottomNavClearance
            ),
            horizontalArrangement = Arrangement.spacedBy(KCSpacing.Md),
            verticalArrangement = Arrangement.spacedBy(KCSpacing.Md)
        ) {
            if (query.isBlank() && isRearranging) {
                item(span = { GridItemSpan(responsiveCols) }, key = "tools_rearrange_bar") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = KCSpacing.Xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedToolId != null) {
                                "Tap destination slot or use arrows"
                            } else {
                                "Tap a tool to move it"
                            },
                            color = kcColors.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = KCSpacing.Xs, end = KCSpacing.Sm)
                        )

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(KCSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.toolsOrder.isNotEmpty()) {
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = kcColors.card,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = KCSpacing.MinTouchTarget)
                                        .clip(KCShapes.Pill)
                                        .clickable {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            selectedToolId = null
                                            viewModel.resetToolsOrder()
                                        }
                                        .testTag("tools_reset_order_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = KCSpacing.Md, vertical = KCSpacing.Sm),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(KCSpacing.Xs)
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.RestartAlt,
                                            contentDescription = "Reset Order",
                                            tint = kcColors.muted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Reset",
                                            color = kcColors.muted,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = KCShapes.Pill,
                                color = kcColors.accent,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = KCSpacing.MinTouchTarget)
                                    .clip(KCShapes.Pill)
                                    .clickable {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        selectedToolId = null
                                        onRearrangingChange(false)
                                    }
                                    .testTag("tools_rearrange_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = AppIcons.Check,
                                        contentDescription = "Done Rearranging",
                                        tint = kcColors.onAccent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Done",
                                        color = kcColors.onAccent,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (visibleTools.isEmpty()) {
                item(span = { GridItemSpan(responsiveCols) }) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(KCSpacing.Xl),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No tools matching \"$query\"",
                            color = kcColors.muted,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal
                        )
                    }
                }
            } else {
                itemsIndexed(visibleTools, key = { _, item -> item.id }) { index, tool ->
                    val isPicked = isRearranging && selectedToolId == tool.id
                    KCToolGridCard(
                        tool = tool,
                        isRearranging = isRearranging && query.isBlank(),
                        isPicked = isPicked,
                        canMoveLeft = index > 0,
                        canMoveRight = index < visibleTools.lastIndex,
                        onMoveLeft = { moveTool(index, index - 1) },
                        onMoveRight = { moveTool(index, index + 1) },
                        onClick = {
                            if (isRearranging && query.isBlank()) {
                                if (selectedToolId == null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    selectedToolId = tool.id
                                } else if (selectedToolId == tool.id) {
                                    selectedToolId = null
                                } else {
                                    val fromIdx = orderedTools.indexOfFirst { it.id == selectedToolId }
                                    val toIdx = orderedTools.indexOfFirst { it.id == tool.id }
                                    if (fromIdx >= 0 && toIdx >= 0) {
                                        moveTool(fromIdx, toIdx)
                                    }
                                    selectedToolId = null
                                }
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                tool.onClick()
                            }
                        },
                        onLongClick = {
                            if (query.isBlank()) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRearrangingChange(true)
                                selectedToolId = tool.id
                            }
                        },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KCToolGridCard(
    tool: KCToolGridItem,
    isRearranging: Boolean,
    isPicked: Boolean,
    canMoveLeft: Boolean,
    canMoveRight: Boolean,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val cardShape = KCShapes.Card
    val cardScale by animateFloatAsState(
        targetValue = if (isPicked) 1.03f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f),
        label = "tool_card_scale"
    )

    val borderModifier = when {
        isPicked -> Modifier.border(2.dp, kcColors.accent, cardShape)
        isRearranging -> Modifier.border(1.dp, kcColors.accent.copy(alpha = 0.45f), cardShape)
        else -> Modifier.border(
            width = 0.8.dp,
            color = kcColors.border.copy(alpha = if (kcColors.isLight) 0.78f else 0.48f),
            shape = cardShape
        )
    }
    val iconPillShape = RoundedCornerShape(14.dp)
    val resolvedTint = if (isPicked) kcColors.accent else tool.iconTint

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 110.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(cardShape)
            .background(kcColors.card)
            .then(borderModifier)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = KCSpacing.Md, vertical = 14.dp)
            .testTag("tool_grid_${tool.id}"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(iconPillShape)
                    .background(resolvedTint.copy(alpha = if (kcColors.isLight) 0.11f else 0.17f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = tool.title,
                    tint = resolvedTint,
                    modifier = Modifier.size((iconSize - 2.dp).coerceAtLeast(20.dp))
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = tool.title,
                color = if (isPicked) kcColors.accent else kcColors.text,
                fontFamily = PlusJakartaSansFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (!isPicked && !tool.badgeText.isNullOrBlank()) {
            Surface(
                shape = KCShapes.Pill,
                color = resolvedTint.copy(alpha = if (kcColors.isLight) 0.14f else 0.24f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 0.dp, end = 0.dp)
            ) {
                Text(
                    text = tool.badgeText,
                    color = resolvedTint,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }

        if (isPicked) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canMoveLeft) {
                    IconButton(
                        onClick = onMoveLeft,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("tool_move_left_${tool.id}")
                    ) {
                        Icon(
                            imageVector = AppIcons.KeyboardArrowLeft,
                            contentDescription = "Move Earlier",
                            tint = kcColors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(32.dp))
                }

                if (canMoveRight) {
                    IconButton(
                        onClick = onMoveRight,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("tool_move_right_${tool.id}")
                    ) {
                        Icon(
                            imageVector = AppIcons.KeyboardArrowRight,
                            contentDescription = "Move Later",
                            tint = kcColors.accent,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}
