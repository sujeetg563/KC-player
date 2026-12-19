package com.kclab.kcplayer.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Unified 4 / 8 / 12 / 16 / 24 dp spacing & responsive sizing scale.
 */
object KCSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 12.dp
    val Lg = 16.dp
    val Xl = 24.dp

    val GroupRowGap = 3.dp
    val MinTouchTarget = 48.dp
    val MinRowHeight = 56.dp
    val SheetHeaderHeight = 56.dp
    val MaxContentWidth = 600.dp

    val ScreenHorizontal = 16.dp
    val SectionGap = 24.dp
    val ItemGap = 12.dp
    val CardPadding = 16.dp
    val BottomNavClearance = 148.dp
    val BottomSheetCornerRadius = 36.dp
    val VideoThumbCornerRadius = 12.dp
    val PillCapsuleRadius = 28.dp
}

/**
 * Returns 28.dp on tablet/foldable widths (>= 600dp) and 24.dp on phones.
 */
@Composable
fun kcResponsiveIconSize(): Dp {
    val widthDp = LocalConfiguration.current.screenWidthDp
    return if (widthDp >= 600) 28.dp else 24.dp
}

/**
 * Centers content and constrains max width to 600dp on wide displays (tablets / foldables).
 */
@Composable
fun KCResponsiveContainer(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = KCSpacing.MaxContentWidth),
            content = content
        )
    }
}

/**
 * Global smooth press indication (subtle press opacity and spring scale).
 */
object IosSpringIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return IosSpringIndicationNode(interactionSource)
    }

    override fun hashCode(): Int = 0x10559176

    override fun equals(other: Any?): Boolean = other === this
}

private class IosSpringIndicationNode(
    private val interactionSource: InteractionSource
) : Modifier.Node(), DrawModifierNode {

    private val scaleAnim = Animatable(1f)
    private val alphaAnim = Animatable(1f)
    private val layerPaint = Paint()

    private val iosSpring = spring<Float>(
        dampingRatio = 0.85f,
        stiffness = 380f
    )

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collectLatest { interaction ->
                when (interaction) {
                    is PressInteraction.Press -> {
                        launch { scaleAnim.animateTo(0.97f, iosSpring) }
                        launch { alphaAnim.animateTo(0.72f, iosSpring) }
                    }
                    is PressInteraction.Release,
                    is PressInteraction.Cancel -> {
                        launch { scaleAnim.animateTo(1f, iosSpring) }
                        launch { alphaAnim.animateTo(1f, iosSpring) }
                    }
                }
            }
        }
    }

    override fun ContentDrawScope.draw() {
        val currentScale = scaleAnim.value
        val currentAlpha = alphaAnim.value
        if (currentScale == 1f && currentAlpha == 1f) {
            drawContent()
        } else {
            layerPaint.alpha = currentAlpha
            drawContext.canvas.saveLayer(Rect(Offset.Zero, size), layerPaint)
            scale(scale = currentScale, pivot = center) {
                this@draw.drawContent()
            }
            drawContext.canvas.restore()
        }
    }
}

fun Modifier.iosClickable(
    enabled: Boolean = true,
    haptic: Boolean = false,
    role: Role? = null,
    pressedScale: Float = 0.97f,
    pressedAlpha: Float = 0.72f,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val iosSpring = remember { spring<Float>(dampingRatio = 0.85f, stiffness = 380f) }

    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = iosSpring,
        label = "ios_click_scale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedAlpha else 1f,
        animationSpec = iosSpring,
        label = "ios_click_alpha"
    )

    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            role = role,
            onClick = {
                if (haptic) {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                onClick()
            }
        )
}
