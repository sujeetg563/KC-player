package com.kclab.kcplayer.ui.components

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import com.kclab.kcplayer.VideoChapterItem
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Date
import kotlin.math.roundToInt

data class PlayerShortcutItem(
    val id: String,
    val icon: ImageVector,
    val contentDescription: String,
    val isActive: Boolean,
    val testTag: String,
    val onClick: () -> Unit,
    val onLongClickReset: () -> Unit
)

/**
 * 1. Minimal Top-Corner Battery % & Clock Time Indicator.
 * Shown ONLY when the player HUD controls auto-hide during playback.
 * Automatically refreshes every 60 seconds.
 */
@Composable
fun HiddenHudBatteryClockIndicator(
    visible: Boolean,
    showClock: Boolean = true,
    showBattery: Boolean = true,
    showDecoderBadge: Boolean = false,
    decoderBadgeLabel: String = "HW",
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var batteryPct by remember { mutableIntStateOf(readBatteryLevel(context)) }
    var isCharging by remember { mutableStateOf(false) }
    var formattedClock by remember { mutableStateOf(formatCurrentTime(context)) }
    val hasAnyBadge = showClock || showBattery || showDecoderBadge

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (level >= 0) {
                    batteryPct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                }
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        runCatching {
            androidx.core.content.ContextCompat.registerReceiver(
                context,
                receiver,
                filter,
                androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        while (true) {
            formattedClock = formatCurrentTime(context)
            batteryPct = readBatteryLevel(context)
            delay(60_000L)
        }
    }

    AnimatedVisibility(
        visible = visible && hasAnyBadge,
        enter = fadeIn(tween(220)),
        exit = fadeOut(tween(150)),
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 10.dp, end = 14.dp)
            .testTag("hidden_hud_battery_clock")
    ) {
        Surface(
            shape = KCShapes.Pill,
            color = Color.Black.copy(alpha = 0.48f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (showDecoderBadge && decoderBadgeLabel.isNotBlank()) {
                    Surface(
                        shape = KCShapes.Pill,
                        color = com.kclab.kcplayer.ui.theme.KCTheme.colors.accent.copy(alpha = 0.90f)
                    ) {
                        Text(
                            text = decoderBadgeLabel,
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                        )
                    }
                }
                if (showClock) {
                    Text(
                        text = formattedClock,
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (showClock && showBattery) {
                    Box(
                        modifier = Modifier
                            .size(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.45f))
                    )
                }
                if (showBattery) {
                    val batColor = when {
                        isCharging -> Color(0xFF30D158)
                        batteryPct <= 15 -> Color(0xFFFF453A)
                        else -> Color.White.copy(alpha = 0.88f)
                    }
                    Text(
                        text = if (isCharging) "$batteryPct%⚡" else "$batteryPct%",
                        color = batColor,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

private fun readBatteryLevel(context: Context): Int {
    return runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        if (pct in 0..100) pct else 100
    }.getOrDefault(100)
}

private fun formatCurrentTime(context: Context): String {
    return runCatching {
        DateFormat.getTimeFormat(context).format(Date())
    }.getOrDefault("--:--")
}

/**
 * 2. Collapsed-by-Default Smart Priority Shortcut Row with Continuous Scroll-to-Reveal.
 * - Collapsed by default showing top-priority shortcuts + trailing `>` icon.
 * - Dragging right continuously reveals shortcuts 1-by-1 proportionally to drag distance (not all at once).
 * - Continues scrolling smoothly if shortcuts exceed viewport width so every shortcut is reachable.
 * - Dragging left smoothly retracts/closes shortcuts 1-by-1 back to collapsed (NO `<` or `>` close icon).
 * - Zero background and zero border on all icons (active icons tinted with app theme accentColor).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SmartPriorityShortcutRow(
    shortcuts: List<PlayerShortcutItem>,
    accentColor: Color,
    isLandscape: Boolean,
    onScrollInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val scrollState = rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val oneItemStepPx = remember(density) { with(density) { 52.dp.roundToPx() } }
    val expandRangePx = remember(density) { with(density) { 120.dp.toPx() } }
    var isExpanded by remember { mutableStateOf(false) }

    val scrollExpandProgress = (scrollState.value.toFloat() / expandRangePx.coerceAtLeast(1f)).coerceIn(0f, 1f)
    val rawWidthFraction = when {
        isExpanded -> 1f
        scrollState.value > 0 -> (0.60f + (0.40f * scrollExpandProgress)).coerceIn(0.60f, 1f)
        else -> 0.60f
    }
    val animatedWidthFraction by androidx.compose.animation.core.animateFloatAsState(
        targetValue = rawWidthFraction,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "shortcut_bar_width_fraction"
    )

    LaunchedEffect(scrollState.isScrollInProgress, scrollState.value) {
        if (scrollState.isScrollInProgress) {
            onScrollInteraction()
            if (scrollState.value > 24) {
                isExpanded = true
            }
        } else if (scrollState.value == 0 && !scrollState.isScrollInProgress && scrollExpandProgress == 0f) {
            isExpanded = false
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth(animatedWidthFraction)
            .padding(
                start = if (isLandscape) 0.dp else 2.dp,
                end = if (isLandscape) 0.dp else 2.dp,
                top = 0.dp,
                bottom = if (isLandscape) 0.dp else 2.dp
            )
            .testTag("video_utility_row"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            shortcuts.forEach { item ->
                PriorityShortcutIconButton(
                    item = item,
                    accentColor = accentColor,
                    onHaptic = {
                        onScrollInteraction()
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    },
                    onLongHaptic = {
                        onScrollInteraction()
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                )
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onScrollInteraction()
                    scope.launch {
                        if (!isExpanded) {
                            isExpanded = true
                        } else if (scrollState.canScrollForward) {
                            val target = (scrollState.value + oneItemStepPx * 2).coerceAtMost(scrollState.maxValue)
                            scrollState.animateScrollTo(
                                target,
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            )
                        } else if (scrollState.value > 0) {
                            scrollState.animateScrollTo(
                                0,
                                animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                            )
                            isExpanded = false
                        } else {
                            isExpanded = false
                        }
                    }
                }
                .testTag("shortcut_expand_chevron")
        ) {
            val canExpandOrScroll = !isExpanded || scrollState.canScrollForward
            val chevronRotation by animateFloatAsState(
                targetValue = if (canExpandOrScroll) 0f else 180f,
                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                label = "shortcut_chevron_rotation"
            )
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = if (canExpandOrScroll) "Expand or Scroll Shortcuts Forward" else "Collapse Shortcuts",
                tint = Color.White.copy(alpha = if (canExpandOrScroll) 0.90f else 0.72f),
                modifier = Modifier
                    .size(22.dp)
                    .graphicsLayer { rotationZ = chevronRotation }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PriorityShortcutIconButton(
    item: PlayerShortcutItem,
    accentColor: Color,
    onHaptic: () -> Unit,
    onLongHaptic: () -> Unit
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(
                onClick = {
                    onHaptic()
                    item.onClick()
                },
                onLongClick = {
                    onLongHaptic()
                    item.onLongClickReset()
                }
            )
            .testTag(item.testTag)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.contentDescription,
            tint = if (item.isActive) accentColor else Color.White,
            modifier = Modifier.size(22.dp)
        )
    }
}

/**
 * 3. Split-Timestamp Seekbar with Crisp Green Vertical Chapter Cut Markers.
 * - Left Timestamp: Current position (tapping opens Add Chapter dialog)
 * - Right Timestamp: Total duration (tapping opens Chapters List sheet)
 * - Active chapter label (`• Part 2`) shown ONLY while scrubbing or briefly when crossing a chapter cut.
 */
@Composable
fun ChapterSeekbarWithCutMarkers(
    playbackState: PlaybackState,
    chapters: List<VideoChapterItem>,
    loopingChapterId: String?,
    accentColor: Color,
    isLandscape: Boolean,
    isDraggingSlider: Boolean,
    sliderDragFraction: Float,
    onSliderChange: (Float) -> Unit,
    onSliderChangeFinished: () -> Unit,
    onLeftTimestampClick: () -> Unit,
    onRightTimestampClick: () -> Unit,
    onActiveChapterClick: () -> Unit = onRightTimestampClick,
    modifier: Modifier = Modifier
) {
    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val showHours = playbackState.durationMs >= 3_600_000L
    val currentFraction = if (isDraggingSlider) {
        sliderDragFraction.coerceIn(0f, 1f)
    } else {
        (playbackState.positionMs.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }
    val displayedPositionMs = if (isDraggingSlider) {
        (sliderDragFraction.toDouble().coerceIn(0.0, 1.0) * duration.toDouble()).toLong().coerceIn(0L, duration)
    } else {
        playbackState.positionMs.coerceAtLeast(0L)
    }

    val sortedChapters = remember(chapters) {
        chapters.sortedBy { it.positionMs }
    }

    val activeChapter = remember(sortedChapters, displayedPositionMs) {
        sortedChapters.lastOrNull { displayedPositionMs >= it.positionMs }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Floating Scrub Time Bubble while dragging the seekbar (tracks thumb smoothly within bounds)
        AnimatedVisibility(
            visible = isDraggingSlider,
            enter = fadeIn(tween(110)),
            exit = fadeOut(tween(140))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = if (isLandscape) 4.dp else 6.dp)
            ) {
                val totalWidthDp = maxWidth
                val estimatedBubbleWidth = if (activeChapter != null) 186.dp else 132.dp
                val maxOffsetDp = (totalWidthDp - estimatedBubbleWidth).coerceAtLeast(0.dp)
                val targetStartDp = (totalWidthDp * currentFraction - estimatedBubbleWidth / 2f)
                    .coerceIn(0.dp, maxOffsetDp)

                val scrubShadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.85f),
                    offset = Offset(0f, 2f),
                    blurRadius = 6f
                )
                Column(
                    modifier = Modifier
                        .padding(start = targetStartDp)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("seekbar_scrub_time_bubble"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = formatTime(displayedPositionMs, forceHours = showHours),
                            color = Color.White,
                            fontSize = if (isLandscape) 14.sp else 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            style = androidx.compose.ui.text.TextStyle(shadow = scrubShadow)
                        )
                        Text(
                            text = "/ ${formatTime(playbackState.durationMs, forceHours = showHours)}",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = if (isLandscape) 11.5.sp else 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            style = androidx.compose.ui.text.TextStyle(shadow = scrubShadow)
                        )
                    }
                    activeChapter?.let { ch ->
                        Text(
                            text = ch.title,
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = androidx.compose.ui.text.TextStyle(shadow = scrubShadow),
                            modifier = Modifier.widthIn(max = 172.dp)
                        )
                    }
                }
            }
        }

        // Active Chapter / Bookmark label directly above the seekbar (borderless, no background)
        AnimatedVisibility(
            visible = activeChapter != null && !isDraggingSlider,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(160))
        ) {
            val chapterNow = activeChapter
            if (chapterNow != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = if (isLandscape) 2.dp else 6.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(KCShapes.Pill)
                            .clickable(onClick = onActiveChapterClick)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("active_chapter_capsule"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = chapterNow.title,
                            color = Color.White,
                            fontSize = if (isLandscape) 11.5.sp else 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = androidx.compose.ui.text.TextStyle(
                                shadow = androidx.compose.ui.graphics.Shadow(
                                    color = Color.Black.copy(alpha = 0.85f),
                                    offset = Offset(0f, 1.5f),
                                    blurRadius = 5f
                                )
                            ),
                            modifier = Modifier.widthIn(max = if (isLandscape) 240.dp else 200.dp)
                        )
                        Icon(
                            imageVector = AppIcons.ChevronRight,
                            contentDescription = "Open Chapters",
                            tint = Color.White.copy(alpha = 0.82f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }

        // Split Row: [ Left Tappable Current Timestamp ] — [ Cinema Glow Capsule Seekbar ] — [ Right Tappable Duration ]
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(if (isLandscape) 6.dp else 6.dp)
        ) {
            // Left Timestamp -> Tap to Go To Timestamp (clean borderless text, minimal horizontal margin)
            Text(
                text = formatTime(displayedPositionMs, forceHours = showHours),
                color = Color.White,
                fontSize = if (isLandscape) 11.5.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                modifier = Modifier
                    .clip(KCShapes.Pill)
                    .clickable(onClick = onLeftTimestampClick)
                    .padding(horizontal = 3.dp, vertical = 4.dp)
                    .testTag("seekbar_left_timestamp_add_chapter")
            )

            // Distinct Cinema Timeline Seekbar: dual-layer glass + buffer + luminous gradient progress + vertical capsule scrubber
            var trackWidthPx by remember { mutableIntStateOf(1) }
            val bufferedFraction = remember(playbackState.bufferedPositionMs, duration) {
                (playbackState.bufferedPositionMs.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0).toFloat()
            }
            val cutFractions = remember(sortedChapters, duration) {
                sortedChapters
                    .map { (it.positionMs.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0).toFloat() }
                    .filter { it > 0.008f && it < 0.992f }
                    .distinct()
                    .sorted()
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(if (isLandscape) 30.dp else 34.dp)
                    .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                    .pointerInput(duration) {
                        detectTapGestures { offset ->
                            val frac = (offset.x.toDouble() / trackWidthPx.toDouble()).coerceIn(0.0, 1.0).toFloat()
                            onSliderChange(frac)
                            onSliderChangeFinished()
                        }
                    }
                    .pointerInput(duration) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                val frac = (offset.x.toDouble() / trackWidthPx.toDouble()).coerceIn(0.0, 1.0).toFloat()
                                onSliderChange(frac)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                val frac = (change.position.x.toDouble() / trackWidthPx.toDouble()).coerceIn(0.0, 1.0).toFloat()
                                onSliderChange(frac)
                            },
                            onDragEnd = { onSliderChangeFinished() },
                            onDragCancel = { onSliderChangeFinished() }
                        )
                    }
                    .testTag("video_progress_slider"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val cy = size.height / 2f
                    val trackH = (if (isDraggingSlider) 7.dp else if (isLandscape) 4.5.dp else 5.5.dp).toPx()
                    val radius = trackH / 2f
                    val activeW = (w * currentFraction).coerceIn(0f, w)
                    val bufferedW = (w * bufferedFraction).coerceIn(activeW, w)
                    val cutGapPx = 3.dp.toPx()

                    val activeBrush = Brush.horizontalGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.72f),
                            accentColor,
                            Color.White.copy(alpha = 0.92f)
                        ),
                        startX = 0f,
                        endX = activeW.coerceAtLeast(1f)
                    )

                    // Resolve looped chapter range if active
                    val loopRange: Pair<Float, Float>? = if (loopingChapterId != null) {
                        val loopIdx = sortedChapters.indexOfFirst { it.id == loopingChapterId }
                        if (loopIdx >= 0) {
                            val sFrac = (sortedChapters[loopIdx].positionMs.toDouble() / duration.toDouble()).coerceIn(0.0, 1.0).toFloat()
                            val eMs = sortedChapters.getOrNull(loopIdx + 1)?.positionMs ?: duration
                            val eFrac = (eMs.toDouble() / duration.toDouble()).coerceIn(sFrac.toDouble(), 1.0).toFloat()
                            sFrac to eFrac
                        } else null
                    } else null

                    if (cutFractions.isEmpty()) {
                        // Subtle glass capsule rail
                        drawRoundRect(
                            color = Color.White.copy(alpha = 0.20f),
                            topLeft = Offset(0f, cy - radius),
                            size = Size(w, trackH),
                            cornerRadius = CornerRadius(radius, radius)
                        )
                        // Buffered track layer
                        if (bufferedW > activeW + 1f) {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.34f),
                                topLeft = Offset(0f, cy - radius),
                                size = Size(bufferedW, trackH),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                        // Soft ambient glow + luminous gradient played fill
                        if (activeW > 0f) {
                            drawRoundRect(
                                color = accentColor.copy(alpha = 0.24f),
                                topLeft = Offset(0f, cy - radius - 2.dp.toPx()),
                                size = Size(activeW, trackH + 4.dp.toPx()),
                                cornerRadius = CornerRadius(radius + 2.dp.toPx(), radius + 2.dp.toPx())
                            )
                            drawRoundRect(
                                brush = activeBrush,
                                topLeft = Offset(0f, cy - radius),
                                size = Size(activeW, trackH),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    } else {
                        val boundaries = buildList(cutFractions.size + 2) {
                            add(0f)
                            addAll(cutFractions)
                            add(1f)
                        }
                        val segCount = boundaries.size - 1
                        for (i in 0 until segCount) {
                            val segStartFrac = boundaries[i]
                            val segEndFrac = boundaries[i + 1]
                            val leftGap = if (i > 0) cutGapPx / 2f else 0f
                            val rightGap = if (i < segCount - 1) cutGapPx / 2f else 0f
                            val segLeft = (w * segStartFrac + leftGap).coerceIn(0f, w)
                            val segRight = (w * segEndFrac - rightGap).coerceIn(segLeft, w)
                            val segWidth = segRight - segLeft
                            if (segWidth <= 1f) continue

                            val isLoopedSeg = loopRange != null &&
                                segStartFrac >= loopRange.first - 0.005f &&
                                segEndFrac <= loopRange.second + 0.005f
                            drawRoundRect(
                                color = if (isLoopedSeg) Color(0xFF30D158).copy(alpha = 0.40f) else Color.White.copy(alpha = 0.20f),
                                topLeft = Offset(segLeft, cy - radius),
                                size = Size(segWidth, trackH),
                                cornerRadius = CornerRadius(radius, radius)
                            )

                            if (activeW > segLeft) {
                                val filledWidth = (minOf(activeW, segRight) - segLeft).coerceAtLeast(0f)
                                if (filledWidth > 0.5f) {
                                    if (isLoopedSeg) {
                                        drawRoundRect(
                                            color = Color(0xFF30D158),
                                            topLeft = Offset(segLeft, cy - radius),
                                            size = Size(filledWidth, trackH),
                                            cornerRadius = CornerRadius(radius, radius)
                                        )
                                    } else {
                                        drawRoundRect(
                                            brush = activeBrush,
                                            topLeft = Offset(segLeft, cy - radius),
                                            size = Size(filledWidth, trackH),
                                            cornerRadius = CornerRadius(radius, radius)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Distinct Vertical Capsule Scrubber Thumb (modern cinema bar handle instead of plain circle)
                    val pillW = (if (isDraggingSlider) 6.dp else 4.5.dp).toPx()
                    val pillH = (if (isDraggingSlider) 18.dp else 13.5.dp).toPx()
                    val pillCorner = pillW / 2f
                    val pillCenterX = activeW.coerceIn(pillW / 2f, (w - pillW / 2f).coerceAtLeast(pillW / 2f))

                    if (isDraggingSlider) {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.36f),
                            topLeft = Offset(pillCenterX - pillW * 1.15f, cy - pillH * 0.68f),
                            size = Size(pillW * 2.3f, pillH * 1.36f),
                            cornerRadius = CornerRadius(pillW, pillW)
                        )
                    }
                    drawRoundRect(
                        color = Color.White,
                        topLeft = Offset(pillCenterX - pillW / 2f, cy - pillH / 2f),
                        size = Size(pillW, pillH),
                        cornerRadius = CornerRadius(pillCorner, pillCorner)
                    )
                }
            }

            // Right Timestamp -> Tap to Open Chapters / Bookmarks List (clean borderless text, minimal horizontal margin)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier
                    .clip(KCShapes.Pill)
                    .clickable(onClick = onRightTimestampClick)
                    .padding(horizontal = 3.dp, vertical = 4.dp)
                    .testTag("seekbar_right_timestamp_chapters_list")
            ) {
                if (sortedChapters.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                }
                Text(
                    text = formatTime(playbackState.durationMs, forceHours = showHours),
                    color = Color.White.copy(alpha = 0.90f),
                    fontSize = if (isLandscape) 11.5.sp else 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 3b. Floating 4-Second Swipe Seek Undo Pill ("Go to 03:19")
 */
@Composable
fun SwipeSeekUndoPill(
    previousPositionMs: Long?,
    accentColor: Color,
    onUndoClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = previousPositionMs != null,
        enter = fadeIn(tween(150)),
        exit = fadeOut(tween(220)),
        modifier = modifier
    ) {
        val prevMs = previousPositionMs ?: 0L
        Surface(
            shape = KCShapes.Pill,
            color = Color(0xCC14141A),
            shadowElevation = 8.dp,
            modifier = Modifier
                .clip(KCShapes.Pill)
                .clickable(onClick = onUndoClick)
                .testTag("swipe_seek_undo_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Restore,
                    contentDescription = "Undo Seek",
                    tint = accentColor,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Go to ${formatTime(prevMs)}",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * 3c. Icon-Only Left-Center Download Button (Shown ONLY for Online/Cloud URL Streams).
 */
@Composable
fun StreamLeftCenterDownloadButton(
    visible: Boolean,
    onDownloadClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(160)),
        exit = fadeOut(tween(180)),
        modifier = modifier
    ) {
        Surface(
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.56f),
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onDownloadClick()
                }
                .testTag("stream_left_center_download_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = AppIcons.Download,
                    contentDescription = "Download Stream",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
