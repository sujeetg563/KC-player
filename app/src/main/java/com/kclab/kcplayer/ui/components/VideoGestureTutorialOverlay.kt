package com.kclab.kcplayer.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import kotlin.math.abs

private enum class TutorialZone {
    LEFT_EDGE,
    RIGHT_EDGE,
    CENTER_HORIZONTAL,
    DOUBLE_TAP_SIDES,
    PINCH_ZOOM
}

private data class GestureStep(
    val title: String,
    val instruction: String,
    val actionHint: String,
    val icon: ImageVector,
    val alignment: Alignment,
    val zone: TutorialZone
)

/**
 * Interactive one-by-one gesture tutorial overlay rendered directly over the video screen
 * with a transparent background so the playing video stays clearly visible underneath.
 */
@Composable
fun VideoGestureTutorialOverlay(
    visible: Boolean = true,
    accentColor: Color = Color(0xFFFFB300),
    isLandscape: Boolean = false,
    onDismiss: () -> Unit = {}
) {
    val iconBrightness = AppIcons.BrightnessMedium
    val iconVolume = AppIcons.VolumeUp
    val iconFastForward = AppIcons.FastForward
    val iconForward10 = AppIcons.Forward10
    val iconZoom = AppIcons.AspectRatio

    val steps = remember {
        listOf(
            GestureStep(
                title = "Brightness Control",
                instruction = "Swipe up or down on the LEFT side of the screen to adjust screen brightness.",
                actionHint = "Try swiping up/down on the left side",
                icon = iconBrightness,
                alignment = Alignment.CenterStart,
                zone = TutorialZone.LEFT_EDGE
            ),
            GestureStep(
                title = "Volume & Boost",
                instruction = "Swipe up or down on the RIGHT side of the screen to adjust audio volume.",
                actionHint = "Try swiping up/down on the right side",
                icon = iconVolume,
                alignment = Alignment.CenterEnd,
                zone = TutorialZone.RIGHT_EDGE
            ),
            GestureStep(
                title = "Seek Timeline",
                instruction = "Swipe LEFT or RIGHT anywhere across the video to scrub forward or backward.",
                actionHint = "Try swiping horizontally now",
                icon = iconFastForward,
                alignment = Alignment.Center,
                zone = TutorialZone.CENTER_HORIZONTAL
            ),
            GestureStep(
                title = "Quick Skip & 2× Speed",
                instruction = "Double-tap the left or right edge for ±10s skip, or press and hold for 2× speed.",
                actionHint = "Try double-tapping or tap Next",
                icon = iconForward10,
                alignment = Alignment.Center,
                zone = TutorialZone.DOUBLE_TAP_SIDES
            ),
            GestureStep(
                title = "Pinch to Zoom",
                instruction = "Pinch with two fingers on the video to zoom in or out.",
                actionHint = "Tap Start Watching to begin",
                icon = iconZoom,
                alignment = Alignment.Center,
                zone = TutorialZone.PINCH_ZOOM
            )
        )
    }

    var currentStep by remember { mutableIntStateOf(0) }

    val infiniteTransition = rememberInfiniteTransition(label = "gesture_tutorial_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(750, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    val readableShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.92f),
            offset = Offset(0f, 2f),
            blurRadius = 10f
        )
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut()
    ) {
        val step = steps[currentStep]
        val isLastStep = currentStep == steps.lastIndex

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(currentStep) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        val isVertical = abs(dragAmount.y) > abs(dragAmount.x)
                        val touchX = change.position.x
                        val halfWidth = size.width / 2f

                        when (currentStep) {
                            0 -> if (isVertical && touchX < halfWidth && abs(dragAmount.y) > 16f) {
                                currentStep = 1
                            }
                            1 -> if (isVertical && touchX >= halfWidth && abs(dragAmount.y) > 16f) {
                                currentStep = 2
                            }
                            2 -> if (!isVertical && abs(dragAmount.x) > 16f) {
                                currentStep = 3
                            }
                        }
                    }
                }
                .pointerInput(currentStep) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (currentStep == 3) {
                                currentStep = 4
                            } else if (currentStep == 4) {
                                onDismiss()
                            }
                        }
                    )
                }
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = if (isLandscape) 24.dp else 18.dp, vertical = 18.dp)
                .testTag("video_gesture_tutorial_overlay")
        ) {
            // Crisp dashed zone outlines without dark backdrop fills
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val dash = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 12f), 0f)
                )
                when (step.zone) {
                    TutorialZone.LEFT_EDGE -> {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.80f),
                            topLeft = Offset(0f, h * 0.16f),
                            size = Size(w * 0.30f, h * 0.68f),
                            cornerRadius = CornerRadius(20.dp.toPx()),
                            style = dash
                        )
                    }
                    TutorialZone.RIGHT_EDGE -> {
                        val zw = w * 0.30f
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.80f),
                            topLeft = Offset(w - zw, h * 0.16f),
                            size = Size(zw, h * 0.68f),
                            cornerRadius = CornerRadius(20.dp.toPx()),
                            style = dash
                        )
                    }
                    TutorialZone.CENTER_HORIZONTAL -> {
                        drawRoundRect(
                            color = accentColor.copy(alpha = 0.78f),
                            topLeft = Offset(w * 0.10f, h * 0.38f),
                            size = Size(w * 0.80f, h * 0.24f),
                            cornerRadius = CornerRadius(20.dp.toPx()),
                            style = dash
                        )
                    }
                    TutorialZone.DOUBLE_TAP_SIDES -> {
                        val r = (minOf(w, h) * 0.14f).coerceIn(36f, 84f) * pulseScale
                        drawCircle(color = accentColor.copy(alpha = 0.80f), radius = r, center = Offset(w * 0.18f, h * 0.50f), style = dash)
                        drawCircle(color = accentColor.copy(alpha = 0.80f), radius = r, center = Offset(w * 0.82f, h * 0.50f), style = dash)
                    }
                    TutorialZone.PINCH_ZOOM -> Unit
                }
            }

            // Top bar: Step indicator + Skip All button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    steps.indices.forEach { index ->
                        Box(
                            modifier = Modifier
                                .height(6.dp)
                                .width(if (index == currentStep) 24.dp else 8.dp)
                                .background(
                                    color = if (index <= currentStep) accentColor else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                        )
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("gesture_tutorial_skip_button")
                ) {
                    Text(
                        text = "Skip All",
                        color = Color.White,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            shadow = readableShadow
                        )
                    )
                }
            }

            // Background-free Active Step Guide (floats cleanly over the video with drop shadows)
            AnimatedContent(
                targetState = step,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                modifier = Modifier
                    .align(step.alignment)
                    .padding(horizontal = 10.dp),
                label = "step_card"
            ) { activeStep ->
                Column(
                    modifier = Modifier
                        .widthIn(max = 310.dp)
                        .padding(if (isLandscape) 12.dp else 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isLandscape) 52.dp else 60.dp)
                            .scale(pulseScale),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = activeStep.icon,
                            contentDescription = activeStep.title,
                            tint = accentColor,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Step ${currentStep + 1}/${steps.size}: ${activeStep.title}",
                        color = Color.White,
                        style = TextStyle(
                            fontSize = if (isLandscape) 15.5.sp else 17.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            shadow = readableShadow
                        )
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = activeStep.instruction,
                        color = Color.White,
                        style = TextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 19.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            shadow = readableShadow
                        )
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = activeStep.actionHint,
                        color = accentColor,
                        style = TextStyle(
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            shadow = readableShadow
                        )
                    )
                }
            }

            // Bottom Back + Next / Start Watching Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentStep > 0) {
                    OutlinedButton(
                        onClick = { currentStep-- },
                        shape = KCShapes.Pill,
                        border = androidx.compose.foundation.BorderStroke(1.2.dp, Color.White.copy(alpha = 0.55f)),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("gesture_tutorial_prev_button")
                    ) {
                        Text(
                            text = "Back",
                            color = Color.White,
                            style = TextStyle(
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                shadow = readableShadow
                            )
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }

                Button(
                    onClick = {
                        if (!isLastStep) {
                            currentStep++
                        } else {
                            onDismiss()
                        }
                    },
                    shape = KCShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp),
                    modifier = Modifier.testTag(if (isLastStep) "gesture_tutorial_done_button" else "gesture_tutorial_next_button")
                ) {
                    Text(
                        text = if (!isLastStep) "Next" else "Start Watching",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}
