package com.kclab.kcplayer.ui.components

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.kclab.kcplayer.HomeSection
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.player.PlaybackProgressState
import com.kclab.kcplayer.player.PlaybackTransportState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCStrings
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.kcResponsiveIconSize
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs

private fun buildNotchTopPath(
    width: Float,
    height: Float,
    notchProgress: Float,
    notchHalfWidthPx: Float,
    notchDepthPx: Float,
    closeBottom: Boolean
): Path {
    val path = Path()
    val cx = width / 2f
    val depth = notchDepthPx * notchProgress
    val halfW = notchHalfWidthPx * notchProgress
    val shoulderW = (notchHalfWidthPx * 0.48f) * notchProgress

    path.moveTo(0f, 0f)
    if (notchProgress > 0.01f) {
        val leftStart = (cx - halfW - shoulderW).coerceAtLeast(0f)
        val rightEnd = (cx + halfW + shoulderW).coerceAtMost(width)

        path.lineTo(leftStart, 0f)
        path.cubicTo(
            cx - halfW * 0.85f, 0f,
            cx - halfW * 0.68f, depth,
            cx, depth
        )
        path.cubicTo(
            cx + halfW * 0.68f, depth,
            cx + halfW * 0.85f, 0f,
            rightEnd, 0f
        )
        path.lineTo(width, 0f)
    } else {
        path.lineTo(width, 0f)
    }

    if (closeBottom) {
        path.lineTo(width, height)
        path.lineTo(0f, height)
        path.close()
    }
    return path
}

/**
 * Ultra-Compact Dynamic 4-Tab Bottom Bar (56.dp height) with 3-Stage Morphing Mini-Player:
 * - State A (Idle): Symmetric 4-tab bar (Video, Music, Tools, Setting) with zero center gap.
 * - Stage 1 (Center Rotating Disc): Smooth spring-animated curved center cradle housing a 54.dp
 *   rotating album artwork disc with Cobalt Blue progress ring, soft Cobalt Blue glow shadow,
 *   and center Play/Pause overlay.
 * - Stage 2 (Expanded Mini-Bar): Sleek floating mini-bar directly above the bottom dock.
 * - Stage 3 (Full-Screen Player): Opens full-screen KC Player Now Playing screen.
 */
@Composable
fun KCMorphingBottomBar(
    currentSection: HomeSection,
    onSelectSection: (HomeSection) -> Unit,
    playbackTransport: PlaybackTransportState,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    hasActiveAudio: Boolean,
    isLandscape: Boolean,
    showSideNavRail: Boolean,
    isExpandedMiniBar: Boolean,
    onSetExpandedMiniBar: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onDismissPlayback: () -> Unit,
    isVideoFolderView: Boolean = false,
    isFloatingNavBar: Boolean = false,
    floatingNavGlassStyle: Boolean = false,
    floatingNavOpacity: Float = 0.92f,
    floatingNavBottomMarginDp: Int = 8,
    floatingNavHorizontalMarginDp: Int = 14,
    floatingNavCornerRadiusDp: Int = 28,
    floatingNavShowLabels: Boolean = true,
    navBarHeightDp: Int = 58,
    showActivePill: Boolean = false,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val currentItem = playbackTransport.currentItem

    // In landscape mode (side nav rail active), mini-player is rendered as a floating toggle circle overlay in HomeScreen
    if (showSideNavRail) return

    val showCenterDisc = hasActiveAudio && !isExpandedMiniBar
    val showDockedCenterDisc = showCenterDisc && !isFloatingNavBar
    val showExpandedBar = hasActiveAudio && isExpandedMiniBar

    val springFloat = remember { spring<Float>(dampingRatio = 0.78f, stiffness = 360f) }
    val springDp = remember { spring<androidx.compose.ui.unit.Dp>(dampingRatio = 0.78f, stiffness = 360f) }

    val notchProgress by animateFloatAsState(
        targetValue = if (showDockedCenterDisc) 1f else 0f,
        animationSpec = springFloat,
        label = "notch_progress"
    )
    val centerGapWidth by animateDpAsState(
        targetValue = if (showDockedCenterDisc) 74.dp else 0.dp,
        animationSpec = springDp,
        label = "notch_center_gap"
    )

    // Battery-friendly lifecycle-aware vinyl disc rotation (read ONLY in graphicsLayer — ZERO recompositions/sec!)
    val discAngleState = remember { mutableFloatStateOf(0f) }
    val discAngleProvider: () -> Float = remember(discAngleState) { { discAngleState.floatValue } }
    LaunchedEffect(playbackTransport.isPlaying, hasActiveAudio, lifecycleOwner) {
        if (playbackTransport.isPlaying && hasActiveAudio) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                var lastMs = android.os.SystemClock.uptimeMillis()
                while (true) {
                    kotlinx.coroutines.delay(33L)
                    val nowMs = android.os.SystemClock.uptimeMillis()
                    val dtSec = ((nowMs - lastMs) / 1000f).coerceIn(0f, 0.08f)
                    lastMs = nowMs
                    discAngleState.floatValue = (discAngleState.floatValue + dtSec * 36f) % 360f
                }
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // STAGE 2: Expanded Mini-Player Pill (morphs cleanly above bottom bar)
        AnimatedVisibility(
            visible = showExpandedBar && currentItem != null,
            enter = fadeIn(tween(180)) + expandVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = 380f),
                expandFrom = Alignment.Bottom
            ),
            exit = fadeOut(tween(140)) + shrinkVertically(
                animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                shrinkTowards = Alignment.Bottom
            )
        ) {
            if (currentItem != null) {
                ExpandedMiniPlayerBar(
                    currentItem = currentItem,
                    isPlaying = playbackTransport.isPlaying,
                    hasNext = playbackTransport.hasNext,
                    hasPrevious = playbackTransport.hasPrevious,
                    playbackProgressFlow = playbackProgressFlow,
                    discAngleProvider = discAngleProvider,
                    isLandscape = isLandscape,
                    showSideNavRail = false,
                    showCollapseToDisc = true,
                    onTogglePlayPause = onTogglePlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onCollapseToDisc = { onSetExpandedMiniBar(false) },
                    onOpenFullScreen = onOpenFullScreen,
                    onDismissPlayback = onDismissPlayback
                )
            }
        }

        // Portrait Bottom Navigation Bar (Docked or Floating Rounded Pill) with Center Notch & Stage 1 Rotating Disc
        if (!showSideNavRail) {
            val notchShape = remember(notchProgress) {
                GenericShape { size, _ ->
                    val notchHalfW = size.width * 0.115f
                    val notchDepth = size.height * 0.44f
                    addPath(
                        buildNotchTopPath(
                            width = size.width,
                            height = size.height,
                            notchProgress = notchProgress,
                            notchHalfWidthPx = notchHalfW,
                            notchDepthPx = notchDepth,
                            closeBottom = true
                        )
                    )
                }
            }
            val floatingPillShape = remember(floatingNavCornerRadiusDp) {
                RoundedCornerShape(floatingNavCornerRadiusDp.coerceIn(14, 34).dp)
            }
            val safeOpacity = floatingNavOpacity.coerceIn(0.25f, 1.0f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isFloatingNavBar) {
                            Modifier
                                .navigationBarsPadding()
                                .padding(
                                    start = floatingNavHorizontalMarginDp.coerceIn(8, 32).dp,
                                    end = floatingNavHorizontalMarginDp.coerceIn(8, 32).dp,
                                    bottom = floatingNavBottomMarginDp.coerceIn(0, 36).dp
                                )
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.BottomCenter
            ) {
                if (isFloatingNavBar) {
                    val glassGradientBrush = remember(kcColors.sheetSurface, kcColors.isLight, safeOpacity) {
                        val topAlpha = (safeOpacity * if (kcColors.isLight) 0.90f else 0.82f).coerceIn(0.28f, 0.96f)
                        val bottomAlpha = (safeOpacity * if (kcColors.isLight) 0.80f else 0.72f).coerceIn(0.22f, 0.92f)
                        val topTint = if (kcColors.isLight) Color.White.copy(alpha = topAlpha) else kcColors.sheetSurface.copy(alpha = topAlpha)
                        val bottomTint = kcColors.sheetSurface.copy(alpha = bottomAlpha)
                        Brush.verticalGradient(colors = listOf(topTint, bottomTint))
                    }
                    val floatingBorderColor = if (floatingNavGlassStyle) {
                        if (kcColors.isLight) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.16f)
                    } else {
                        kcColors.border.copy(alpha = if (kcColors.isLight) 0.42f else 0.30f)
                    }
                    // Clean Floating Pill Navigation Bar (zero translucent shadow-bleed line underneath)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = com.kclab.kcplayer.ui.theme.KCSpacing.MaxContentWidth)
                            .clip(floatingPillShape)
                            .then(
                                if (floatingNavGlassStyle) {
                                    Modifier.background(glassGradientBrush)
                                } else {
                                    Modifier.background(kcColors.sheetSurface.copy(alpha = safeOpacity))
                                }
                            )
                            .border(
                                width = 0.8.dp,
                                color = floatingBorderColor,
                                shape = floatingPillShape
                            )
                            .testTag("floating_bottom_nav_bar")
                    ) {
                        val allTabs = listOf(HomeSection.VIDEOS, HomeSection.MUSIC, HomeSection.TOOLS, HomeSection.SETTINGS)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = if (floatingNavShowLabels) navBarHeightDp.coerceIn(50, 72).dp else 48.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            allTabs.forEach { section ->
                                KCNavTabItem(
                                    section = section,
                                    currentSection = currentSection,
                                    isMusicPlaying = hasActiveAudio && playbackTransport.isPlaying,
                                    isVideoFolderView = isVideoFolderView,
                                    showLabel = floatingNavShowLabels,
                                    isFloating = true,
                                    showActivePill = showActivePill,
                                    onSelectSection = onSelectSection
                                )
                            }
                        }
                    }
                } else {
                    // Standard Docked Bottom Navigation Bar with Curved Center Notch
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(notchShape)
                            .background(kcColors.sheetSurface)
                            .drawWithContent {
                                drawContent()
                                val strokePath = buildNotchTopPath(
                                    width = size.width,
                                    height = size.height,
                                    notchProgress = notchProgress,
                                    notchHalfWidthPx = size.width * 0.115f,
                                    notchDepthPx = size.height * 0.44f,
                                    closeBottom = false
                                )
                                drawPath(
                                    path = strokePath,
                                    color = Color.Transparent,
                                    style = Stroke(width = 0.75.dp.toPx())
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val leftTabs = listOf(HomeSection.VIDEOS, HomeSection.MUSIC)
                        val rightTabs = listOf(HomeSection.TOOLS, HomeSection.SETTINGS)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = com.kclab.kcplayer.ui.theme.KCSpacing.MaxContentWidth)
                                .navigationBarsPadding()
                                .heightIn(min = if (floatingNavShowLabels) navBarHeightDp.coerceIn(50, 72).dp else 48.dp)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            leftTabs.forEach { section ->
                                KCNavTabItem(
                                    section = section,
                                    currentSection = currentSection,
                                    isMusicPlaying = hasActiveAudio && playbackTransport.isPlaying,
                                    isVideoFolderView = isVideoFolderView,
                                    showLabel = floatingNavShowLabels,
                                    showActivePill = showActivePill,
                                    onSelectSection = onSelectSection
                                )
                            }

                            if (centerGapWidth > 0.5.dp) {
                                Spacer(modifier = Modifier.width(centerGapWidth))
                            }

                            rightTabs.forEach { section ->
                                KCNavTabItem(
                                    section = section,
                                    currentSection = currentSection,
                                    isMusicPlaying = hasActiveAudio && playbackTransport.isPlaying,
                                    isVideoFolderView = isVideoFolderView,
                                    showLabel = floatingNavShowLabels,
                                    showActivePill = showActivePill,
                                    onSelectSection = onSelectSection
                                )
                            }
                        }
                    }
                }

                // STAGE 1: Raised 48.dp Rotating Center Disc nested inside the Curved Notch (Docked mode only)
                androidx.compose.animation.AnimatedVisibility(
                    visible = showDockedCenterDisc && currentItem != null,
                    enter = fadeIn(tween(180)) + scaleIn(
                        initialScale = 0.65f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
                    ),
                    exit = fadeOut(tween(130)) + scaleOut(
                        targetScale = 0.65f,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
                    ),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-15).dp)
                ) {
                    if (currentItem != null) {
                        CenterMiniPlayerDisc(
                            currentItem = currentItem,
                            isPlaying = playbackTransport.isPlaying,
                            playbackProgressFlow = playbackProgressFlow,
                            discAngleProvider = discAngleProvider,
                            onTapDisc = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetExpandedMiniBar(true)
                            },
                            onSwipeUp = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFullScreen()
                            },
                            onTogglePlayPause = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTogglePlayPause()
                            },
                            onNext = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNext()
                            },
                            onPrevious = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrevious()
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * Right-Corner Floating Mini-Player Disc shown above the Last Played FAB
 * whenever Floating Navigation Bar mode is enabled.
 */
@Composable
fun FloatingRightCornerMiniDisc(
    playbackTransport: PlaybackTransportState,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    visible: Boolean,
    onExpandMiniBar: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentItem = playbackTransport.currentItem
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    val discAngleState = remember { mutableFloatStateOf(0f) }
    val discAngleProvider: () -> Float = remember(discAngleState) { { discAngleState.floatValue } }
    LaunchedEffect(playbackTransport.isPlaying, visible, lifecycleOwner) {
        if (playbackTransport.isPlaying && visible) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                var lastMs = android.os.SystemClock.uptimeMillis()
                while (true) {
                    kotlinx.coroutines.delay(33L)
                    val nowMs = android.os.SystemClock.uptimeMillis()
                    val dtSec = ((nowMs - lastMs) / 1000f).coerceIn(0f, 0.08f)
                    lastMs = nowMs
                    discAngleState.floatValue = (discAngleState.floatValue + dtSec * 36f) % 360f
                }
            }
        }
    }

    AnimatedVisibility(
        visible = visible && currentItem != null,
        enter = fadeIn(tween(180)) + scaleIn(
            initialScale = 0.65f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
        ),
        exit = fadeOut(tween(130)) + scaleOut(
            targetScale = 0.65f,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f)
        ),
        modifier = modifier
    ) {
        if (currentItem != null) {
            CenterMiniPlayerDisc(
                currentItem = currentItem,
                isPlaying = playbackTransport.isPlaying,
                playbackProgressFlow = playbackProgressFlow,
                discAngleProvider = discAngleProvider,
                onTapDisc = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onExpandMiniBar()
                },
                onSwipeUp = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenFullScreen()
                },
                onTogglePlayPause = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onTogglePlayPause()
                },
                onNext = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onNext()
                },
                onPrevious = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onPrevious()
                }
            )
        }
    }
}

/**
 * Landscape Toggle Circle Mini-Player:
 * Displays a compact floating rotating artwork circle disc in landscape mode instead of a wide bar.
 * Tapping the circle toggles into a compact expanded pill (or collapses right back to circle).
 * Swiping up opens the full-screen Audio Player; swiping left/right skips tracks.
 */
@Composable
fun LandscapeCircleMiniPlayer(
    playbackTransport: PlaybackTransportState,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    isExpanded: Boolean,
    onSetExpanded: (Boolean) -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onDismissPlayback: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentItem = playbackTransport.currentItem ?: return
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    val discAngleState = remember { mutableFloatStateOf(0f) }
    val discAngleProvider: () -> Float = remember(discAngleState) { { discAngleState.floatValue } }
    LaunchedEffect(playbackTransport.isPlaying, lifecycleOwner) {
        if (playbackTransport.isPlaying) {
            lifecycleOwner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                var lastMs = android.os.SystemClock.uptimeMillis()
                while (true) {
                    kotlinx.coroutines.delay(33L)
                    val nowMs = android.os.SystemClock.uptimeMillis()
                    val dtSec = ((nowMs - lastMs) / 1000f).coerceIn(0f, 0.08f)
                    lastMs = nowMs
                    discAngleState.floatValue = (discAngleState.floatValue + dtSec * 36f) % 360f
                }
            }
        }
    }

    Box(modifier = modifier) {
        if (isExpanded) {
            ExpandedMiniPlayerBar(
                currentItem = currentItem,
                isPlaying = playbackTransport.isPlaying,
                hasNext = playbackTransport.hasNext,
                hasPrevious = playbackTransport.hasPrevious,
                playbackProgressFlow = playbackProgressFlow,
                discAngleProvider = discAngleProvider,
                isLandscape = true,
                showSideNavRail = true,
                showCollapseToDisc = true,
                onTogglePlayPause = onTogglePlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onCollapseToDisc = { onSetExpanded(false) },
                onOpenFullScreen = onOpenFullScreen,
                onDismissPlayback = onDismissPlayback
            )
        } else {
            Box(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                CenterMiniPlayerDisc(
                    currentItem = currentItem,
                    isPlaying = playbackTransport.isPlaying,
                    playbackProgressFlow = playbackProgressFlow,
                    discAngleProvider = discAngleProvider,
                    onTapDisc = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSetExpanded(true)
                    },
                    onSwipeUp = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onOpenFullScreen()
                    },
                    onTogglePlayPause = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onTogglePlayPause()
                    },
                    onNext = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onNext()
                    },
                    onPrevious = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onPrevious()
                    }
                )
            }
        }
    }
}

@Composable
private fun RowScope.KCNavTabItem(
    section: HomeSection,
    currentSection: HomeSection,
    isMusicPlaying: Boolean,
    isVideoFolderView: Boolean = false,
    showLabel: Boolean = true,
    isFloating: Boolean = false,
    showActivePill: Boolean = false,
    onSelectSection: (HomeSection) -> Unit
) {
    val kcColors = KCTheme.colors
    val iconSize = com.kclab.kcplayer.ui.theme.kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current
    val selected = currentSection == section ||
        (section == HomeSection.VIDEOS && (currentSection == HomeSection.HOME || currentSection == HomeSection.FOLDERS)) ||
        (section == HomeSection.TOOLS && (currentSection == HomeSection.OTHERS || currentSection == HomeSection.MEDIA_TOOLS))

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val iosSpring = remember { spring<Float>(dampingRatio = 0.72f, stiffness = 420f) }
    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed -> 0.92f
            selected -> 1.03f
            else -> 1.0f
        },
        animationSpec = iosSpring,
        label = "kc_tab_scale"
    )
    val pressAlpha by animateFloatAsState(
        targetValue = if (isPressed) 0.74f else 1.0f,
        animationSpec = iosSpring,
        label = "kc_tab_alpha"
    )

    val activeTint = kcColors.kcBrandBlue
    val inactiveTint = kcColors.muted
    val icon = when (section) {
        HomeSection.VIDEOS -> if (isVideoFolderView) AppIcons.Folder else AppIcons.VideoTab
        HomeSection.MUSIC -> AppIcons.MusicTab
        HomeSection.TOOLS -> AppIcons.ToolsTab
        HomeSection.SETTINGS -> AppIcons.SettingTab
        else -> AppIcons.VideoTab
    }
    val strings = KCStrings.current
    val tabLabel = when (section) {
        HomeSection.VIDEOS -> if (isVideoFolderView) strings.foldersTab else strings.videoTab
        HomeSection.MUSIC -> strings.musicTab
        HomeSection.TOOLS -> strings.toolsTab
        HomeSection.SETTINGS -> strings.settingTab
        else -> section.title
    }

    Column(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .padding(horizontal = if (isFloating) 2.dp else 0.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
                alpha = pressAlpha
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onSelectSection(section)
                }
            )
            .padding(vertical = 4.dp)
            .testTag("nav_section_${section.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = tabLabel,
            tint = if (selected) activeTint else inactiveTint,
            modifier = Modifier.size(iconSize)
        )
        if (showLabel) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = tabLabel,
                color = if (selected) activeTint else inactiveTint,
                fontSize = 10.5.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CenterMiniPlayerDisc(
    currentItem: QueueItem,
    isPlaying: Boolean,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    discAngleProvider: () -> Float,
    onTapDisc: () -> Unit,
    onSwipeUp: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit
) {
    val kcColors = KCTheme.colors
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(
                elevation = 14.dp,
                shape = CircleShape,
                ambientColor = kcColors.accent,
                spotColor = kcColors.accent
            )
            .clip(CircleShape)
            .background(kcColors.card)
            .pointerInput(currentItem.mediaId) {
                detectDragGestures(
                    onDragStart = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragEnd = {
                        if (dragY < -28f && abs(dragY) > abs(dragX)) {
                            onSwipeUp()
                        } else if (dragX < -34f) {
                            onNext()
                        } else if (dragX > 34f) {
                            onPrevious()
                        }
                        dragX = 0f
                        dragY = 0f
                    },
                    onDragCancel = {
                        dragX = 0f
                        dragY = 0f
                    },
                    onDrag = { change, amount ->
                        change.consume()
                        dragX += amount.x
                        dragY += amount.y
                    }
                )
            }
            .clickable(onClick = onTapDisc)
            .testTag("mini_player_center_disc"),
        contentAlignment = Alignment.Center
    ) {
        // Outer Thin Circular Cobalt Blue Playback Progress Ring (isolated 250ms progress scope)
        MiniDiscProgressRing(
            playbackProgressFlow = playbackProgressFlow,
            accentColor = kcColors.accent
        )

        // Rotating Circular Album Artwork
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(CircleShape)
                .graphicsLayer { rotationZ = discAngleProvider() }
                .background(
                    Brush.linearGradient(
                        listOf(kcColors.accent.copy(alpha = 0.85f), kcColors.accent.copy(alpha = 0.45f))
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            MiniDiscArtwork(currentItem = currentItem)
        }

        // Subtle Center Play/Pause Overlay Button
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
                .clickable(onClick = onTogglePlayPause)
                .testTag("mini_disc_play_pause"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

@Composable
private fun MiniDiscProgressRing(
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    accentColor: Color
) {
    val progress by playbackProgressFlow.collectAsState()
    val progressFraction = progress.progressFraction
    Canvas(modifier = Modifier.fillMaxSize()) {
        val strokePx = 2.8.dp.toPx()
        val inset = strokePx / 2f
        val arcSize = Size(size.width - strokePx, size.height - strokePx)
        drawArc(
            color = accentColor.copy(alpha = 0.20f),
            startAngle = -90f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
        drawArc(
            color = accentColor,
            startAngle = -90f,
            sweepAngle = (360f * progressFraction).coerceIn(0f, 360f),
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = arcSize,
            style = Stroke(width = strokePx, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun ExpandedMiniPlayerProgressHairline(
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val progress by playbackProgressFlow.collectAsState()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(2.5.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.18f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(progress.progressFraction)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

@Composable
private fun ExpandedMiniPlayerBar(
    currentItem: QueueItem,
    isPlaying: Boolean,
    hasNext: Boolean,
    hasPrevious: Boolean,
    playbackProgressFlow: StateFlow<PlaybackProgressState>,
    discAngleProvider: () -> Float,
    isLandscape: Boolean,
    showSideNavRail: Boolean,
    showCollapseToDisc: Boolean,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCollapseToDisc: () -> Unit,
    onOpenFullScreen: () -> Unit,
    onDismissPlayback: () -> Unit
) {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }

    val expandedCardShape = remember { RoundedCornerShape(22.dp) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (showSideNavRail) Modifier.navigationBarsPadding() else Modifier)
            .padding(start = 14.dp, end = 14.dp, bottom = 8.dp, top = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = expandedCardShape,
            color = kcColors.card,
            shadowElevation = if (kcColors.isLight) 12.dp else 6.dp,
            tonalElevation = 0.dp,
            modifier = Modifier
                .then(
                    if (isLandscape) {
                        Modifier
                            .fillMaxWidth(0.50f)
                            .widthIn(min = 260.dp, max = 420.dp)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .widthIn(max = KCSpacing.MaxContentWidth)
                    }
                )
                .heightIn(min = 64.dp)
                .clip(expandedCardShape)
                .border(0.75.dp, kcColors.border, expandedCardShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpenFullScreen()
                }
                .pointerInput(currentItem.mediaId) {
                    detectDragGestures(
                        onDragStart = {
                            dragX = 0f
                            dragY = 0f
                        },
                        onDragEnd = {
                            if (dragY < -20f && abs(dragY) > abs(dragX)) {
                                onOpenFullScreen()
                            } else if (dragY > 32f && abs(dragY) > abs(dragX)) {
                                // Swipe down ALWAYS closes the expanded card and stops music silently (never collapses to disc)
                                onDismissPlayback()
                            } else if (dragX < -50f) {
                                onNext()
                            } else if (dragX > 50f) {
                                onPrevious()
                            }
                            dragX = 0f
                            dragY = 0f
                        },
                        onDragCancel = {
                            dragX = 0f
                            dragY = 0f
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dragX += amount.x
                            dragY += amount.y
                        }
                    )
                }
                .testTag("mini_player_bar")
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenFullScreen()
                            }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .graphicsLayer { rotationZ = discAngleProvider() }
                                .background(kcColors.card2),
                            contentAlignment = Alignment.Center
                        ) {
                            MiniDiscArtwork(currentItem = currentItem)
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentItem.title,
                                color = kcColors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.basicMarquee()
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = currentItem.artistOrResolution.ifBlank { "Unknown Artist" },
                                color = kcColors.muted,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onPrevious()
                            },
                            enabled = hasPrevious,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipPrevious,
                                contentDescription = "Previous",
                                tint = if (hasPrevious) kcColors.text else kcColors.muted.copy(alpha = 0.35f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTogglePlayPause()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_play_pause")
                        ) {
                            Icon(
                                imageVector = if (isPlaying) AppIcons.Pause else AppIcons.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = kcColors.accent,
                                modifier = Modifier.size(kcResponsiveIconSize())
                            )
                        }

                        IconButton(
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onNext()
                            },
                            enabled = hasNext,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mini_next_button")
                        ) {
                            Icon(
                                imageVector = AppIcons.SkipNext,
                                contentDescription = "Next",
                                tint = if (hasNext) kcColors.text else kcColors.muted.copy(alpha = 0.35f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        // Collapse-to-disc button removed from expanded rounded card;
                        // Disc vs Expand Bar mode is controlled from Music Quick Settings,
                        // and swipe-down closes playback cleanly.
                    }
                }

                // Bottom Cobalt Blue Progress Hairline (isolated 250ms progress scope)
                ExpandedMiniPlayerProgressHairline(
                    playbackProgressFlow = playbackProgressFlow,
                    accentColor = kcColors.accent,
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}

@Composable
private fun MiniDiscArtwork(currentItem: QueueItem) {
    val kcColors = KCTheme.colors
    val context = LocalContext.current
    val isVideoAsAudio = currentItem.id.startsWith("audio_vid_") ||
        currentItem.uri.contains("/video/", ignoreCase = true)

    when {
        isVideoAsAudio && currentItem.uri.isNotBlank() -> {
            VideoThumbnail(
                uri = Uri.parse(currentItem.uri),
                mediaId = currentItem.mediaId.substringAfterLast("_").toLongOrNull() ?: 0L,
                customThumbnailUri = if (currentItem.artworkUri.isNotBlank() && currentItem.artworkUri != currentItem.uri) currentItem.artworkUri else "",
                modifier = Modifier.fillMaxSize()
            )
        }
        currentItem.artworkUri.isNotBlank() -> {
            val artReq = remember(currentItem.artworkUri) {
                ImageRequest.Builder(context)
                    .data(Uri.parse(currentItem.artworkUri))
                    .size(160, 160)
                    .crossfade(false)
                    .build()
            }
            Icon(
                imageVector = AppIcons.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            AsyncImage(
                model = artReq,
                contentDescription = currentItem.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        else -> {
            Icon(
                imageVector = AppIcons.MusicNote,
                contentDescription = null,
                tint = if (kcColors.isDark) Color.White else kcColors.accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
