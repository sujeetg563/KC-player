package com.kclab.kcplayer.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.KCPlayerViewModel
import com.kclab.kcplayer.UiState
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.ui.components.VideoThumbnail
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

/**
 * Dedicated Shorts Browse Page rendered under the same top bar theme as the Video tab.
 * Displays short videos in a 2x2 vertical viewport grid (4 cards visible per screen in portrait).
 */
@Composable
fun ShortsGridPage(
    viewModel: KCPlayerViewModel,
    uiState: UiState,
    allVideos: List<MediaItem>,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val kcColors = KCTheme.colors
    var showLikedOnly by remember { mutableStateOf(false) }

    val allShorts = remember(
        allVideos,
        uiState.shortsSourceFilter,
        uiState.shortsPrefs,
        uiState.excludedShortsFolders,
        uiState.lockedVideoIds
    ) {
        viewModel.buildShortsMediaList("ALL").filter { it.id !in uiState.lockedVideoIds }
    }
    val shortsList = remember(allShorts, showLikedOnly) {
        if (showLikedOnly) allShorts.filter { it.isFavorite } else allShorts
    }

    SubPageTopBar(
        title = if (showLikedOnly) "Liked Shorts" else "Shorts",
        onBack = onBack,
        actions = {
            androidx.compose.material3.IconButton(
                onClick = { showLikedOnly = !showLikedOnly },
                modifier = Modifier
                    .size(com.kclab.kcplayer.ui.theme.KCSpacing.MinTouchTarget)
                    .testTag("shorts_grid_liked_filter_button")
            ) {
                Icon(
                    imageVector = if (showLikedOnly) AppIcons.Favorite else AppIcons.FavoriteBorder,
                    contentDescription = "Liked Videos",
                    tint = if (showLikedOnly) Color(0xFFE11D48) else kcColors.text,
                    modifier = Modifier.size(21.dp)
                )
            }
            androidx.compose.material3.IconButton(
                onClick = { viewModel.navigateToSubPage(com.kclab.kcplayer.SubPage.SETTINGS_SHORTS) },
                modifier = Modifier
                    .size(com.kclab.kcplayer.ui.theme.KCSpacing.MinTouchTarget)
                    .testTag("shorts_grid_settings_button")
            ) {
                Icon(
                    imageVector = AppIcons.Settings,
                    contentDescription = "Shorts Settings",
                    tint = kcColors.text,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    )

    if (shortsList.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .testTag("shorts_grid_empty"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (showLikedOnly) AppIcons.FavoriteBorder else AppIcons.Shorts,
                    contentDescription = if (showLikedOnly) "Liked Videos" else "Shorts",
                    tint = kcColors.muted,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (showLikedOnly) "No Liked Shorts Yet" else "No Shorts Found",
                    color = kcColors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (showLikedOnly) {
                        "Tap Like on any Short to view your liked collection here."
                    } else {
                        "Short videos on your device will appear here."
                    },
                    color = kcColors.muted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .testTag("shorts_grid_page")
    ) {
        val isWide = maxWidth >= 600.dp
        val columns = if (isWide) 4 else 2
        val gridGap = 8.dp
        val topPad = 6.dp
        val bottomPad = 14.dp
        // Frame exactly 4 tall portrait cards (2x2) comfortably inside the portrait viewport
        val cardHeight: Dp = if (isWide) {
            (maxHeight - topPad - bottomPad).coerceIn(210.dp, 360.dp)
        } else {
            ((maxHeight - topPad - bottomPad - gridGap) / 2f).coerceIn(220.dp, 420.dp)
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .testTag("shorts_grid_list"),
            contentPadding = PaddingValues(
                start = 8.dp,
                end = 8.dp,
                top = topPad,
                bottom = bottomPad
            ),
            horizontalArrangement = Arrangement.spacedBy(gridGap),
            verticalArrangement = Arrangement.spacedBy(gridGap)
        ) {
            itemsIndexed(
                items = shortsList,
                key = { _, item -> "short_grid_${item.id}" },
                contentType = { _, _ -> "shorts_grid_card" }
            ) { index, video ->
                ShortsGridCard(
                    video = video,
                    cardHeight = cardHeight,
                    onClick = {
                        viewModel.openStoryViewer(shortsList, index)
                    }
                )
            }
        }
    }
}

@Composable
private fun ShortsGridCard(
    video: MediaItem,
    cardHeight: Dp,
    onClick: () -> Unit
) {
    val kcColors = KCTheme.colors
    val cardShape = RoundedCornerShape(14.dp)
    val parsedUri = remember(video.uri) { Uri.parse(video.uri) }
    val parsedMediaId = remember(video.id) { video.id.substringAfterLast("_").toLongOrNull() ?: 0L }
    val formattedDuration = remember(video.durationMs) {
        if (video.durationMs > 0L) formatTime(video.durationMs) else ""
    }
    val displayTitle = remember(video.title, video.fileName) {
        video.title.ifBlank { video.fileName.substringBeforeLast('.') }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(cardHeight)
            .clip(cardShape)
            .background(kcColors.card)
            .clickable(onClick = onClick)
            .testTag("shorts_grid_card_${video.id}")
    ) {
        VideoThumbnail(
            uri = parsedUri,
            mediaId = parsedMediaId,
            filePath = video.filePath,
            customThumbnailUri = video.artworkUri,
            lastModified = video.dateModified,
            modifier = Modifier.fillMaxSize()
        )

        // Subtle top-to-bottom legibility gradient at the bottom of the vertical Shorts card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.86f)
                        )
                    )
                )
        )

        // Duration pill at top-right
        if (formattedDuration.isNotEmpty()) {
            Surface(
                shape = KCShapes.Pill,
                color = Color.Black.copy(alpha = 0.62f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(8.dp)
            ) {
                Text(
                    text = formattedDuration,
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                )
            }
        }

        // Bottom title & folder metadata
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = displayTitle,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (video.folderName.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = video.folderName,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
