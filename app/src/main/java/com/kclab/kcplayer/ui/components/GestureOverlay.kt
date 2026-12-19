package com.kclab.kcplayer.ui.components

import com.kclab.kcplayer.ui.theme.AppIcons

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.ui.theme.KCTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

enum class GestureType {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
    PAN,
    DOUBLE_TAP_REWIND,
    DOUBLE_TAP_FORWARD,
    DOUBLE_TAP_PLAY_PAUSE
}

@Composable
fun GestureOverlay(
    isLocked: Boolean,
    isPlaying: Boolean = true,
    isZoomedOrPanMode: Boolean = false,
    currentVolume: Float,
    currentBrightness: Float,
    currentPositionMs: Long,
    totalDurationMs: Long,
    volumeSensitivity: Float = 1.0f,
    brightnessSensitivity: Float = 1.0f,
    seekSensitivity: Float = 1.0f,
    swipeGesturesEnabled: Boolean = true,
    leftVerticalAction: com.kclab.kcplayer.data.model.VerticalSwipeAction =
        com.kclab.kcplayer.data.model.VerticalSwipeAction.BRIGHTNESS,
    rightVerticalAction: com.kclab.kcplayer.data.model.VerticalSwipeAction =
        com.kclab.kcplayer.data.model.VerticalSwipeAction.VOLUME,
    doubleTapSeekSeconds: Int = 10,
    longPressSpeed: Float = 2.0f,
    maxVolumeBoostFactor: Float = 2.0f,
    onVolumeChanged: (Float) -> Unit,
    onBrightnessChanged: (Float) -> Unit,
    onSeek: (Long) -> Unit,
    onSeekScrub: ((Long) -> Unit)? = null,
    onSwipeSeekFinished: ((previousPosMs: Long, targetPosMs: Long) -> Unit)? = null,
    onTogglePlayPause: () -> Unit,
    onToggleControls: () -> Unit,
    onUnlock: (() -> Unit)? = null,
    onTempSpeedChange: ((Float) -> Unit)? = null,
    onRestoreSpeed: (() -> Unit)? = null,
    onPinchZoom: ((Float) -> Unit)? = null,
    onPanDrag: ((dx: Float, dy: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scope = rememberCoroutineScope()
    val accentBlue = KCTheme.colors.accent

    var activeGesture by remember { mutableStateOf(GestureType.NONE) }
    var gestureHudVisible by remember { mutableStateOf(false) }
    var isFingerDown by remember { mutableStateOf(false) }
    var lastTouchActivityTick by remember { mutableIntStateOf(0) }
    var feedbackWillBePlaying by remember { mutableStateOf(isPlaying) }

    val latestVolume by rememberUpdatedState(currentVolume)
    val latestBrightness by rememberUpdatedState(currentBrightness)
    val latestPositionMs by rememberUpdatedState(currentPositionMs)
    val latestDurationMs by rememberUpdatedState(totalDurationMs)
    val latestIsPlaying by rememberUpdatedState(isPlaying)
    val latestIsZoomedOrPanMode by rememberUpdatedState(isZoomedOrPanMode)
    val latestVolSens by rememberUpdatedState(volumeSensitivity)
    val latestBriSens by rememberUpdatedState(brightnessSensitivity)
    val latestSeekSens by rememberUpdatedState(seekSensitivity)
    val latestSwipeEnabled by rememberUpdatedState(swipeGesturesEnabled)
    val latestLeftAction by rememberUpdatedState(leftVerticalAction)
    val latestRightAction by rememberUpdatedState(rightVerticalAction)
    val latestDoubleTapSeconds by rememberUpdatedState(doubleTapSeekSeconds.coerceIn(3, 60))
    val latestLongPressSpeed by rememberUpdatedState(longPressSpeed.coerceIn(1.25f, 4.0f))
    val latestMaxVolBoost by rememberUpdatedState(maxVolumeBoostFactor.coerceIn(1.0f, 2.0f))
    val latestOnToggleControls by rememberUpdatedState(onToggleControls)
    val latestOnTogglePlayPause by rememberUpdatedState(onTogglePlayPause)
    val latestOnUnlock by rememberUpdatedState(onUnlock)
    val latestOnSeek by rememberUpdatedState(onSeek)
    val latestOnSeekScrub by rememberUpdatedState(onSeekScrub)
    val latestOnSwipeSeekFinished by rememberUpdatedState(onSwipeSeekFinished)
    val latestOnVolumeChanged by rememberUpdatedState(onVolumeChanged)
    val latestOnBrightnessChanged by rememberUpdatedState(onBrightnessChanged)
    val latestOnTempSpeedChange by rememberUpdatedState(onTempSpeedChange)
    val latestOnRestoreSpeed by rememberUpdatedState(onRestoreSpeed)
    val latestOnPinchZoom by rememberUpdatedState(onPinchZoom)
    val latestOnPanDrag by rememberUpdatedState(onPanDrag)

    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var targetSeekMs by remember { mutableLongStateOf(0L) }
    var stackedDoubleTapSeconds by remember { mutableIntStateOf(0) }
    var seekHintJob by remember { mutableStateOf<Job?>(null) }

    var tempBrightness by remember { mutableFloatStateOf(currentBrightness) }
    var tempVolume by remember { mutableFloatStateOf(currentVolume) }

    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapX by remember { mutableFloatStateOf(0f) }
    var lastTapY by remember { mutableFloatStateOf(0f) }
    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

    // Auto-hide center gesture HUD once finger lifts or becomes idle
    LaunchedEffect(gestureHudVisible, activeGesture, isFingerDown, lastTouchActivityTick) {
        if (gestureHudVisible && !isFingerDown) {
            val timeoutMs = when (activeGesture) {
                GestureType.SEEK -> 320L
                GestureType.DOUBLE_TAP_PLAY_PAUSE -> 460L
                GestureType.DOUBLE_TAP_REWIND, GestureType.DOUBLE_TAP_FORWARD -> 560L
                else -> 760L
            }
            delay(timeoutMs)
            gestureHudVisible = false
            activeGesture = GestureType.NONE
        } else if (gestureHudVisible && isFingerDown) {
            // Watchdog in case pointer up event was swallowed by system gesture
            delay(1800L)
            isFingerDown = false
            gestureHudVisible = false
            activeGesture = GestureType.NONE
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val totalWidth = constraints.maxWidth.toFloat()
        val totalHeight = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val edgeExclusionPx = with(density) { 24.dp.toPx() }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isLocked, edgeExclusionPx) {
                    if (isLocked) {
                        // Locked mode: ignore all drags/pinches/double-taps; single-tap only reveals the left-center lock icon
                        detectTapGestures(
                            onTap = { latestOnToggleControls() }
                        )
                        return@pointerInput
                    }

                    val touchSlopPx = viewConfiguration.touchSlop.coerceIn(10f, 24f)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = true)
                        val startX = down.position.x
                        val startY = down.position.y
                        val isLeftSide = startX < (totalWidth / 2f)
                        val isNearSystemEdge = startX < edgeExclusionPx || startX > (totalWidth - edgeExclusionPx)

                        isFingerDown = true
                        lastTouchActivityTick++
                        var isDragging = false
                        var isPinching = false
                        var isVerticalSeek = false
                        var dragType = GestureType.NONE
                        val initialVolume = latestVolume
                        val initialBrightness = latestBrightness
                        val initialPos = latestPositionMs
                        var seekCommitted = false

                        var longPressTriggered = false
                        val longPressJob = scope.launch {
                            delay(450)
                            if (!isDragging && !isPinching && !isNearSystemEdge) {
                                longPressTriggered = true
                                latestOnTempSpeedChange?.invoke(latestLongPressSpeed)
                            }
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount == 0) break

                                // Dual-finger pinch -> smooth Zoom/Fit scaling
                                if (pressedCount >= 2) {
                                    isPinching = true
                                    isDragging = true
                                    pendingSingleTapJob?.cancel()
                                    longPressJob.cancel()
                                    if (longPressTriggered) {
                                        latestOnRestoreSpeed?.invoke()
                                        longPressTriggered = false
                                    }
                                    gestureHudVisible = false
                                    activeGesture = GestureType.NONE
                                    val rawZoom = event.calculateZoom()
                                    if (rawZoom.isFinite() && rawZoom > 0f) {
                                        val safeZoom = rawZoom.coerceIn(0.75f, 1.35f)
                                        if (abs(safeZoom - 1f) > 0.002f) {
                                            latestOnPinchZoom?.invoke(safeZoom)
                                        }
                                    }
                                    val pan = event.calculatePan()
                                    if (latestIsZoomedOrPanMode &&
                                        pan.x.isFinite() &&
                                        pan.y.isFinite() &&
                                        (abs(pan.x) > 1.0f || abs(pan.y) > 1.0f)
                                    ) {
                                        latestOnPanDrag?.invoke(pan.x, pan.y)
                                    }
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                if (isPinching) {
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                val change = event.changes.firstOrNull() ?: break
                                if (!change.pressed) break

                                lastTouchActivityTick++
                                val currentX = change.position.x
                                val currentY = change.position.y
                                val totalDx = currentX - startX
                                val totalDy = currentY - startY

                                if (!isDragging) {
                                    if (abs(totalDx) > touchSlopPx || abs(totalDy) > touchSlopPx) {
                                        // Avoid fighting Android's edge back-swipe gesture
                                        if (isNearSystemEdge && abs(totalDx) > abs(totalDy)) {
                                            longPressJob.cancel()
                                            break
                                        }
                                        isDragging = true
                                        pendingSingleTapJob?.cancel()
                                        longPressJob.cancel()
                                        if (longPressTriggered) {
                                            latestOnRestoreSpeed?.invoke()
                                            longPressTriggered = false
                                        }

                                        if (latestIsZoomedOrPanMode && latestOnPanDrag != null) {
                                            dragType = GestureType.PAN
                                            activeGesture = GestureType.PAN
                                            gestureHudVisible = false
                                        } else if (!latestSwipeEnabled) {
                                            dragType = GestureType.NONE
                                            activeGesture = GestureType.NONE
                                            gestureHudVisible = false
                                        } else if (abs(totalDx) > abs(totalDy) * 1.1f) {
                                            seekHintJob?.cancel()
                                            isVerticalSeek = false
                                            dragType = GestureType.SEEK
                                            activeGesture = GestureType.SEEK
                                            gestureHudVisible = true
                                            seekDeltaMs = 0L
                                            targetSeekMs = initialPos
                                        } else {
                                            val sideAction = if (isLeftSide) latestLeftAction else latestRightAction
                                            when (sideAction) {
                                                com.kclab.kcplayer.data.model.VerticalSwipeAction.BRIGHTNESS -> {
                                                    dragType = GestureType.BRIGHTNESS
                                                    activeGesture = GestureType.BRIGHTNESS
                                                    gestureHudVisible = true
                                                    tempBrightness = initialBrightness
                                                }
                                                com.kclab.kcplayer.data.model.VerticalSwipeAction.VOLUME -> {
                                                    dragType = GestureType.VOLUME
                                                    activeGesture = GestureType.VOLUME
                                                    gestureHudVisible = true
                                                    tempVolume = initialVolume
                                                }
                                                com.kclab.kcplayer.data.model.VerticalSwipeAction.SEEK -> {
                                                    seekHintJob?.cancel()
                                                    isVerticalSeek = true
                                                    dragType = GestureType.SEEK
                                                    activeGesture = GestureType.SEEK
                                                    gestureHudVisible = true
                                                    seekDeltaMs = 0L
                                                    targetSeekMs = initialPos
                                                }
                                                com.kclab.kcplayer.data.model.VerticalSwipeAction.OFF -> {
                                                    dragType = GestureType.NONE
                                                    activeGesture = GestureType.NONE
                                                    gestureHudVisible = false
                                                }
                                            }
                                        }
                                    }
                                }

                                if (isDragging) {
                                    change.consume()
                                    when (dragType) {
                                        GestureType.PAN -> {
                                            val stepDx = change.position.x - change.previousPosition.x
                                            val stepDy = change.position.y - change.previousPosition.y
                                            if (abs(stepDx) > 0.1f || abs(stepDy) > 0.1f) {
                                                latestOnPanDrag?.invoke(stepDx, stepDy)
                                            }
                                        }
                                        GestureType.BRIGHTNESS -> {
                                            val delta = (-totalDy / (totalHeight.coerceAtLeast(1f) * 0.70f)) * latestBriSens
                                            val newB = (initialBrightness + delta).coerceIn(0.05f, 1.0f)
                                            tempBrightness = newB
                                            latestOnBrightnessChanged(newB)
                                        }
                                        GestureType.VOLUME -> {
                                            val delta = (-totalDy / (totalHeight.coerceAtLeast(1f) * 0.70f)) * 1.5f * latestVolSens
                                            val newV = (initialVolume + delta).coerceIn(0f, latestMaxVolBoost)
                                            tempVolume = newV
                                            latestOnVolumeChanged(newV)
                                        }
                                        GestureType.SEEK -> {
                                            val fraction = if (isVerticalSeek) {
                                                -totalDy.toDouble() / (totalHeight.toDouble().coerceAtLeast(1.0) * 0.75)
                                            } else {
                                                totalDx.toDouble() / totalWidth.toDouble().coerceAtLeast(1.0)
                                            }
                                            val msDelta = (fraction * 90_000.0 * latestSeekSens.toDouble()).toLong()
                                            seekDeltaMs = msDelta
                                            val maxDur = latestDurationMs.coerceAtLeast(1L)
                                            val newTarget = (initialPos + msDelta).coerceIn(0L, maxDur)
                                            targetSeekMs = newTarget
                                            latestOnSeekScrub?.invoke(newTarget)
                                        }
                                        else -> {}
                                    }
                                }
                            }
                        } finally {
                            isFingerDown = false
                            longPressJob.cancel()
                            if (longPressTriggered) {
                                latestOnRestoreSpeed?.invoke()
                            }
                            if (isDragging && !isPinching) {
                                if (dragType == GestureType.SEEK && !seekCommitted) {
                                    seekCommitted = true
                                    latestOnSeek(targetSeekMs)
                                    if (abs(targetSeekMs - initialPos) >= 1_500L) {
                                        latestOnSwipeSeekFinished?.invoke(initialPos, targetSeekMs)
                                    }
                                }
                                seekHintJob?.cancel()
                                seekHintJob = scope.launch {
                                    delay(300)
                                    gestureHudVisible = false
                                    activeGesture = GestureType.NONE
                                }
                            }
                        }

                        if (!isDragging && !isPinching && !longPressTriggered) {
                            val tapTime = System.currentTimeMillis()
                            val timeSinceLast = tapTime - lastTapTime
                            val distSinceLast = abs(startX - lastTapX) + abs(startY - lastTapY)

                            if (timeSinceLast < 230L && distSinceLast < 120f) {
                                // DOUBLE TAP
                                pendingSingleTapJob?.cancel()
                                lastTapTime = 0L
                                val seekStepSec = latestDoubleTapSeconds
                                val seekStepMs = seekStepSec * 1000L

                                if (startX < totalWidth * 0.30f) {
                                    // Double tap left edge -> rewind by configured interval
                                    if (stackedDoubleTapSeconds > 0) stackedDoubleTapSeconds = 0
                                    stackedDoubleTapSeconds -= seekStepSec
                                    activeGesture = GestureType.DOUBLE_TAP_REWIND
                                    gestureHudVisible = true
                                    val target = (latestPositionMs - seekStepMs).coerceIn(0L, latestDurationMs.coerceAtLeast(1L))
                                    targetSeekMs = target
                                    latestOnSeek(target)
                                    seekHintJob?.cancel()
                                    seekHintJob = scope.launch {
                                        delay(540)
                                        gestureHudVisible = false
                                        activeGesture = GestureType.NONE
                                        stackedDoubleTapSeconds = 0
                                    }
                                } else if (startX > totalWidth * 0.70f) {
                                    // Double tap right edge -> forward by configured interval
                                    if (stackedDoubleTapSeconds < 0) stackedDoubleTapSeconds = 0
                                    stackedDoubleTapSeconds += seekStepSec
                                    activeGesture = GestureType.DOUBLE_TAP_FORWARD
                                    gestureHudVisible = true
                                    val target = (latestPositionMs + seekStepMs).coerceIn(0L, latestDurationMs.coerceAtLeast(1L))
                                    targetSeekMs = target
                                    latestOnSeek(target)
                                    seekHintJob?.cancel()
                                    seekHintJob = scope.launch {
                                        delay(540)
                                        gestureHudVisible = false
                                        activeGesture = GestureType.NONE
                                        stackedDoubleTapSeconds = 0
                                    }
                                } else {
                                    // Double tap center -> instant Play / Pause toggle with center feedback badge
                                    feedbackWillBePlaying = !latestIsPlaying
                                    latestOnTogglePlayPause()
                                    activeGesture = GestureType.DOUBLE_TAP_PLAY_PAUSE
                                    gestureHudVisible = true
                                    seekHintJob?.cancel()
                                    seekHintJob = scope.launch {
                                        delay(460)
                                        gestureHudVisible = false
                                        activeGesture = GestureType.NONE
                                    }
                                }
                            } else {
                                // Single tap toggles HUD controls
                                lastTapTime = tapTime
                                lastTapX = startX
                                lastTapY = startY
                                pendingSingleTapJob?.cancel()
                                pendingSingleTapJob = scope.launch {
                                    delay(150)
                                    latestOnToggleControls()
                                    lastTapTime = 0L
                                }
                            }
                        }
                    }
                }
        ) {
            content()

            val hintTextStyle = androidx.compose.ui.text.TextStyle(
                shadow = androidx.compose.ui.graphics.Shadow(
                    color = Color.Black.copy(alpha = 0.88f),
                    offset = androidx.compose.ui.geometry.Offset(0f, 2f),
                    blurRadius = 8f
                )
            )

            // ==================== TEXT-ONLY BRIGHTNESS HINT (NO ICON, NO BACKGROUND) ====================
            AnimatedVisibility(
                visible = gestureHudVisible && activeGesture == GestureType.BRIGHTNESS,
                enter = fadeIn(tween(100, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
                exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val briFraction = tempBrightness.coerceIn(0f, 1f)
                Text(
                    text = "Brightness ${(briFraction * 100).toInt()}%",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    style = hintTextStyle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // ==================== TEXT-ONLY VOLUME / AUDIO HINT (NO ICON, NO BACKGROUND) ====================
            AnimatedVisibility(
                visible = gestureHudVisible && activeGesture == GestureType.VOLUME,
                enter = fadeIn(tween(100, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
                exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val isBoosted = tempVolume > 1.0f
                val isMuted = tempVolume <= 0.01f
                Text(
                    text = if (isMuted) "Muted" else "Volume ${(tempVolume * 100).toInt()}%",
                    color = if (isBoosted) Color(0xFFFF8A80) else Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    style = hintTextStyle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // ==================== TEXT-ONLY SEEK HINT (NO ICON, NO BACKGROUND) ====================
            AnimatedVisibility(
                visible = gestureHudVisible && (
                    activeGesture == GestureType.SEEK ||
                        activeGesture == GestureType.DOUBLE_TAP_REWIND ||
                        activeGesture == GestureType.DOUBLE_TAP_FORWARD
                    ),
                enter = fadeIn(tween(100, easing = FastOutSlowInEasing)) + scaleIn(initialScale = 0.94f, animationSpec = tween(120)),
                exit = fadeOut(tween(140, easing = FastOutSlowInEasing)) + scaleOut(targetScale = 0.95f, animationSpec = tween(140)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                val deltaFormatted = when (activeGesture) {
                    GestureType.SEEK -> {
                        val sign = if (seekDeltaMs >= 0L) "+" else "-"
                        val sec = abs(seekDeltaMs / 1000L)
                        "$sign${sec}s"
                    }
                    GestureType.DOUBLE_TAP_REWIND -> "${stackedDoubleTapSeconds}s"
                    GestureType.DOUBLE_TAP_FORWARD -> "+${stackedDoubleTapSeconds}s"
                    else -> ""
                }

                Text(
                    text = "$deltaFormatted • ${formatTime(targetSeekMs, forceHours = latestDurationMs >= 3_600_000L)}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    style = hintTextStyle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            // ==================== TEXT-ONLY PLAY/PAUSE HINT (NO ICON, NO BACKGROUND) ====================
            AnimatedVisibility(
                visible = gestureHudVisible && activeGesture == GestureType.DOUBLE_TAP_PLAY_PAUSE,
                enter = fadeIn(tween(100)) + scaleIn(initialScale = 0.92f, animationSpec = tween(120)),
                exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.96f, animationSpec = tween(150)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = if (feedbackWillBePlaying) "Play" else "Pause",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    style = hintTextStyle,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
    }
}

fun formatTime(ms: Long, forceHours: Boolean = false): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (forceHours || hours > 0L) {
        String.format(java.util.Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }
}
