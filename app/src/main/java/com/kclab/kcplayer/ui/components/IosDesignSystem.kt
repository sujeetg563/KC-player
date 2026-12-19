package com.kclab.kcplayer.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.iosClickable
import com.kclab.kcplayer.ui.theme.kcResponsiveIconSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Minimal header accent retained for backwards compatibility.
 */
@Composable
fun KCHeaderAccent(
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(KCSpacing.Xs)
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(kcColors.muted)
        )
        Box(
            modifier = Modifier
                .size(width = 20.dp, height = 4.dp)
                .clip(CircleShape)
                .background(kcColors.text)
        )
    }
}

/**
 * Unified settings/menu list row backed by KCSettingRow (min 56dp height, 16dp horizontal padding,
 * Bold title, Regular muted subtitle, no icon background).
 */
@Composable
fun KCOpenRow(
    icon: ImageVector,
    title: String,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    iconTint: Color? = null,
    shape: Shape = KCShapes.Card,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    KCSettingRow(
        title = title,
        modifier = modifier,
        icon = icon,
        subtitle = subtitle,
        trailingText = trailingText,
        showChevron = showChevron,
        iconTint = iconTint,
        shape = shape,
        trailing = trailing,
        onClick = onClick
    )
}

/**
 * Clean circular radio indicator using theme accent blue (#2F6FDB) when selected.
 */
@Composable
fun KCRadioToggle(
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val kcColors = KCTheme.colors
    val ringColor by animateColorAsState(
        targetValue = if (selected) kcColors.accent else kcColors.muted,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "kc_radio_ring"
    )
    val baseMod = modifier
        .size(22.dp)
        .clip(CircleShape)
        .border(width = 2.dp, color = ringColor, shape = CircleShape)
    Box(
        modifier = if (onClick != null) baseMod.iosClickable(haptic = true, onClick = onClick) else baseMod,
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(kcColors.accent)
            )
        }
    }
}

/**
 * Single action item for KC Player-style Action Bottom Sheet ("Add to chat" pattern).
 */
data class IosSheetAction(
    val label: String,
    val icon: ImageVector? = null,
    val subtitle: String = "",
    val isDestructive: Boolean = false,
    val isSelected: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

@Composable
private fun inferKCActionIcon(label: String, isDestructive: Boolean): ImageVector {
    val lower = label.lowercase().trim()
    return when {
        lower == "off" -> AppIcons.Close
        "newest" in lower -> AppIcons.History
        "oldest" in lower -> AppIcons.ArrowUpward
        "a–z" in lower || "a-z" in lower -> AppIcons.Sort
        "z–a" in lower || "z-a" in lower -> AppIcons.SwapVert
        "longest" in lower -> AppIcons.Timer
        "shortest" in lower -> AppIcons.Speed
        "largest" in lower -> AppIcons.Storage
        "smallest" in lower -> AppIcons.Folder
        "artist" in lower -> AppIcons.Person
        "album" in lower -> AppIcons.Album
        "title" in lower -> AppIcons.MusicNote
        "column" in lower || "grid" in lower -> AppIcons.GridView
        "end of" in lower -> AppIcons.SkipNext
        "0.5" in lower || "0.75" in lower -> AppIcons.FastRewind
        "1.0" in lower || "normal" in lower -> AppIcons.PlayArrow
        "1.75" in lower || "2.0" in lower -> AppIcons.FastForward
        "speed" in lower -> AppIcons.Speed
        "min" in lower || "sleep" in lower || "timer" in lower -> AppIcons.Timer
        isDestructive || "delete" in lower || "remove" in lower -> AppIcons.Delete
        "stream" in lower -> AppIcons.Wifi
        "download" in lower -> AppIcons.CloudDownload
        "play as audio" in lower || "audio" in lower -> AppIcons.Headphones
        "play" in lower -> AppIcons.PlayArrow
        "playlist" in lower || "queue" in lower -> AppIcons.PlaylistAdd
        "equalizer" in lower || "eq" in lower -> AppIcons.Equalizer
        "share" in lower -> AppIcons.Share
        "detail" in lower || "info" in lower -> AppIcons.Info
        "setting" in lower -> AppIcons.Settings
        "favorite" in lower -> AppIcons.Favorite
        "tag" in lower || "cover" in lower -> AppIcons.Palette
        "rename" in lower || "edit" in lower -> AppIcons.Edit
        "private" in lower || "hide" in lower -> AppIcons.VisibilityOff
        "unlock" in lower -> AppIcons.LockOpen
        "lock" in lower -> AppIcons.Lock
        "subtitle" in lower -> AppIcons.Subtitles
        "reset" in lower || "refresh" in lower -> AppIcons.Refresh
        "sort" in lower || "view" in lower || "layout" in lower -> AppIcons.Tune
        else -> AppIcons.MoreHoriz
    }
}

/**
 * Orientation-Aware KC Player-Style Action Sheet ("Add to chat" layout):
 * - Portrait: Bottom sheet with 36dp top corners, 0dp bottom corners, #1A1A1A surface, 50% black scrim,
 *   36x4dp pill drag handle centered 12dp from top.
 * - Landscape: Right-side sheet with 36dp left corners, 0dp right corners, cutout + status/nav bar insets.
 * - Header: X icon at left, Bold centered title, 56dp height.
 * - When >= 4 actions: top 3 render as 3 equal 20dp quick-action tiles (#1F1F1F, icon above label, no icon bg);
 *   remaining render below as full-width 20dp option rows with 12dp spacing.
 */
@Composable
fun IosActionSheet(
    onDismissRequest: () -> Unit,
    actions: List<IosSheetAction>,
    title: String? = null,
    subtitle: String? = null,
    cancelLabel: String = "Cancel",
    translucent: Boolean = false
) {
    val kcColors = KCTheme.colors
    val hostInsets = rememberSheetWindowInsets()

    val resolvedIcons = actions.map { action ->
        action.icon ?: inferKCActionIcon(action.label, action.isDestructive)
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ConfigureEdgeToEdgeSheetDialogWindow(isLightTheme = kcColors.isLight)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight
            val halfScreenWidth = (maxWidth * 0.44f).coerceIn(280.dp, 460.dp)
            val safeInsets = rememberSheetWindowInsets(hostInsets)
            val basePortraitMaxHeight = (maxHeight * 0.55f).coerceAtLeast(260.dp)
            val fixedPortraitMaxHeight = (basePortraitMaxHeight + safeInsets.bottom)
                .coerceAtMost((maxHeight - safeInsets.top - 16.dp).coerceAtLeast(260.dp))
            val cardShape = if (isLandscape) KCShapes.SideSheet else KCShapes.BottomSheet
            val resolvedSheetColor = if (translucent) {
                kcColors.sheetSurface.copy(alpha = if (kcColors.isLight) 0.78f else 0.70f)
            } else {
                kcColors.sheetSurface
            }

            val swipeState = rememberSheetSwipeDismissState(
                isLandscape = isLandscape,
                offscreenDistanceDp = if (isLandscape) halfScreenWidth else fixedPortraitMaxHeight,
                onDismiss = onDismissRequest
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(kcColors.scrim.copy(alpha = kcColors.scrim.alpha * swipeState.scrimAlphaFactor))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    ),
                contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter
            ) {
                Surface(
                    shape = cardShape,
                    color = resolvedSheetColor,
                    contentColor = kcColors.text,
                    border = if (translucent) androidx.compose.foundation.BorderStroke(1.dp, kcColors.border.copy(alpha = 0.55f)) else null,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .then(
                            if (isLandscape) {
                                Modifier
                                    .fillMaxHeight()
                                    .width(halfScreenWidth)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = KCSpacing.MaxContentWidth)
                                    .heightIn(max = fixedPortraitMaxHeight)
                            }
                        )
                        .sheetSwipeToDismiss(swipeState)
                        .clip(cardShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    CompositionLocalProvider(LocalSheetWindowInsets provides safeInsets) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isLandscape) {
                                        Modifier
                                            .fillMaxHeight()
                                            .padding(
                                                top = safeInsets.top,
                                                end = safeInsets.right
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .sheetHeaderSwipeToDismiss(swipeState)
                            ) {
                                if (!isLandscape) {
                                    IosSheetDragHandle()
                                } else {
                                    Spacer(modifier = Modifier.height(KCSpacing.Sm))
                                }

                                KCSheetHeader(
                                    title = title?.takeIf { it.isNotBlank() } ?: "Options",
                                    subtitle = subtitle,
                                    onClose = onDismissRequest
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                                    .padding(
                                        start = if (isLandscape) 12.dp else KCSpacing.Lg,
                                        end = if (isLandscape) 12.dp else KCSpacing.Lg,
                                        top = KCSpacing.Sm,
                                        bottom = KCSpacing.Xl + safeInsets.bottom
                                    ),
                                verticalArrangement = Arrangement.spacedBy(KCSpacing.Md)
                            ) {
                                val useQuickTiles = actions.size >= 4
                                val quickTileCount = if (useQuickTiles) 3 else 0

                                if (quickTileCount == 3) {
                                    val topTiles = actions.take(3).mapIndexed { index, action ->
                                        KCQuickActionTileData(
                                            label = action.label,
                                            icon = resolvedIcons[index],
                                            isSelected = action.isSelected,
                                            isDestructive = action.isDestructive,
                                            enabled = action.enabled,
                                            onClick = {
                                                onDismissRequest()
                                                action.onClick()
                                            }
                                        )
                                    }
                                    KCQuickActionTilesRow(tiles = topTiles)
                                }

                                actions.drop(quickTileCount).forEachIndexed { idx, action ->
                                    val realIdx = idx + quickTileCount
                                    KCSheetOptionRow(
                                        title = action.label,
                                        subtitle = action.subtitle,
                                        icon = resolvedIcons[realIdx],
                                        isSelected = action.isSelected,
                                        isDestructive = action.isDestructive,
                                        enabled = action.enabled,
                                        showChevron = false,
                                        onClick = {
                                            onDismissRequest()
                                            action.onClick()
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shared swipe-to-dismiss controller for fixed-height portrait bottom sheets (55% max height,
 * inner list scrolls smoothly without resizing the sheet; swipe down at top or on header to dismiss)
 * and landscape right-side sheets (swipe right to dismiss).
 */
internal class SheetSwipeDismissState(
    val isLandscape: Boolean,
    private val dismissThresholdPx: Float,
    private val velocityThresholdPx: Float,
    val offscreenTargetPx: Float,
    private val scope: CoroutineScope,
    private val onDismissProvider: () -> Unit
) {
    var offsetPx by mutableFloatStateOf(0f)
        private set
    private var settleJob: Job? = null
    private var dismissed = false

    val scrimAlphaFactor: Float
        get() {
            val progress = if (offscreenTargetPx > 0f) {
                (offsetPx / offscreenTargetPx).coerceIn(0f, 1f)
            } else {
                0f
            }
            return (1f - progress * 0.85f).coerceIn(0.15f, 1f)
        }

    fun reset() {
        settleJob?.cancel()
        settleJob = null
        dismissed = false
        offsetPx = 0f
    }

    fun canConsumeDrag(delta: Float): Boolean {
        if (dismissed || delta == 0f) return false
        return delta > 0f || offsetPx > 0f
    }

    fun onDragDelta(delta: Float): Float {
        if (dismissed || delta == 0f) return 0f
        settleJob?.cancel()
        settleJob = null
        val current = offsetPx
        val target = (current + delta).coerceAtLeast(0f)
        val consumed = target - current
        if (consumed != 0f) {
            offsetPx = target
        }
        return consumed
    }

    fun onDragEnd(velocityPxPerSec: Float = 0f) {
        if (dismissed) return
        val startOffset = offsetPx
        if (startOffset <= 0f) return
        val shouldDismiss = startOffset >= dismissThresholdPx ||
            (velocityPxPerSec >= velocityThresholdPx && startOffset > 12f)
        settleJob?.cancel()
        if (shouldDismiss) {
            dismissed = true
            settleJob = scope.launch {
                val anim = Animatable(startOffset)
                anim.animateTo(
                    targetValue = offscreenTargetPx,
                    animationSpec = tween(durationMillis = 175, easing = FastOutSlowInEasing)
                ) {
                    offsetPx = value
                }
                onDismissProvider()
            }
        } else {
            settleJob = scope.launch {
                val anim = Animatable(startOffset)
                anim.animateTo(
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 420f)
                ) {
                    offsetPx = value
                }
            }
        }
    }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val delta = if (isLandscape) available.x else available.y
            // Only intercept drag-back if the sheet is already pulled away from 0f;
            // inner scrollable content ALWAYS has full priority when offsetPx == 0f!
            if (delta < 0f && offsetPx > 0f) {
                val consumed = onDragDelta(delta)
                return if (isLandscape) Offset(consumed, 0f) else Offset(0f, consumed)
            }
            return Offset.Zero
        }

        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource
        ): Offset {
            if (source != NestedScrollSource.UserInput) return Offset.Zero
            val delta = if (isLandscape) available.x else available.y
            // Only start pulling the sheet down once the inner scroll container hits the top
            // and leaves unconsumed downward UserInput pixels.
            if (delta > 0f) {
                val used = onDragDelta(delta)
                return if (isLandscape) Offset(used, 0f) else Offset(0f, used)
            }
            return Offset.Zero
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            val velocity = if (isLandscape) available.x else available.y
            if (offsetPx > 0f) {
                onDragEnd(velocity)
                return available
            }
            return Velocity.Zero
        }

        override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
            val velocity = if (isLandscape) available.x else available.y
            if (offsetPx > 0f) {
                onDragEnd(velocity)
                return available
            }
            return Velocity.Zero
        }
    }
}

@Composable
internal fun rememberSheetSwipeDismissState(
    isLandscape: Boolean,
    offscreenDistanceDp: Dp,
    onDismiss: () -> Unit
): SheetSwipeDismissState {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val dismissThresholdPx = with(density) { 84.dp.toPx() }
    val velocityThresholdPx = with(density) { 680.dp.toPx() }
    val offscreenTargetPx = with(density) { offscreenDistanceDp.coerceAtLeast(280.dp).toPx() }
    return remember(isLandscape, offscreenTargetPx) {
        SheetSwipeDismissState(
            isLandscape = isLandscape,
            dismissThresholdPx = dismissThresholdPx,
            velocityThresholdPx = velocityThresholdPx,
            offscreenTargetPx = offscreenTargetPx,
            scope = scope,
            onDismissProvider = { currentOnDismiss() }
        )
    }
}

/**
 * Sheet container swipe-to-dismiss via [nestedScroll] ONLY so inner scrollable lists (`LazyColumn`,
 * `verticalScroll`, `Slider`) never fight a parent vertical drag detector.
 */
internal fun Modifier.sheetSwipeToDismiss(state: SheetSwipeDismissState): Modifier = composed {
    this
        .graphicsLayer {
            if (state.isLandscape) {
                translationX = state.offsetPx
            } else {
                translationY = state.offsetPx
            }
        }
        .nestedScroll(state.nestedScrollConnection)
}

/**
 * Direct drag-to-dismiss attached ONLY to the non-scrolling top handle / title header area.
 */
internal fun Modifier.sheetHeaderSwipeToDismiss(state: SheetSwipeDismissState): Modifier = composed {
    this.pointerInput(state) {
        val velocityTracker = VelocityTracker()
        if (state.isLandscape) {
            detectHorizontalDragGestures(
                onDragStart = { velocityTracker.resetTracking() },
                onHorizontalDrag = { change, dragAmount ->
                    if (!change.isConsumed && state.canConsumeDrag(dragAmount)) {
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val consumed = state.onDragDelta(dragAmount)
                        if (consumed != 0f) change.consume()
                    }
                },
                onDragEnd = { state.onDragEnd(velocityTracker.calculateVelocity().x) },
                onDragCancel = { state.onDragEnd(0f) }
            )
        } else {
            detectVerticalDragGestures(
                onDragStart = { velocityTracker.resetTracking() },
                onVerticalDrag = { change, dragAmount ->
                    if (!change.isConsumed && state.canConsumeDrag(dragAmount)) {
                        velocityTracker.addPosition(change.uptimeMillis, change.position)
                        val consumed = state.onDragDelta(dragAmount)
                        if (consumed != 0f) change.consume()
                    }
                },
                onDragEnd = { state.onDragEnd(velocityTracker.calculateVelocity().y) },
                onDragCancel = { state.onDragEnd(0f) }
            )
        }
    }
}

/**
 * Clean top-left back icon button with 48dp touch target and no background container.
 */
@Composable
fun IosCircularBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "Back"
) {
    val kcColors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = KCSpacing.MinTouchTarget, minHeight = KCSpacing.MinTouchTarget)
            .iosClickable(haptic = true, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.ArrowBack,
            contentDescription = contentDescription,
            tint = kcColors.text,
            modifier = Modifier.size(iconSize)
        )
    }
}

/**
 * Bottom sheet drag handle: 36x4dp pill, centered, 12dp from top.
 * Tapping optionally toggles between 40% peek and full expanded height.
 */
@Composable
fun IosSheetDragHandle(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    onClick: (() -> Unit)? = null
) {
    val kcColors = KCTheme.colors
    val handleColor = if (color != Color.Unspecified) color else kcColors.muted.copy(alpha = 0.42f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick
                    )
                } else {
                    Modifier
                }
            )
            .padding(top = 6.dp, bottom = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(4.dp)
                .clip(KCShapes.Pill)
                .background(handleColor)
        )
    }
}

/**
 * Adaptive Modal Sheet:
 * - Portrait: Bottom sheet with 36dp top corners, 0dp bottom corners, #1A1A1A surface, 50% black scrim,
 *   36x4dp drag handle 12dp from top.
 * - Landscape: Right-side sheet with 36dp left corners, cutout + status/nav bar insets.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IosModalBottomSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    maxHeightFraction: Float = 0.55f,
    scrollable: Boolean = true,
    applyBottomInsetPadding: Boolean = true,
    title: String? = null,
    centeredInPortrait: Boolean = false,
    alwaysCentered: Boolean = false,
    translucent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val kcColors = KCTheme.colors
    val hostInsets = rememberSheetWindowInsets()

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ConfigureEdgeToEdgeSheetDialogWindow(isLightTheme = kcColors.isLight)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight
            val isCenteredCard = alwaysCentered || (centeredInPortrait && !isLandscape)
            val isSideSheet = isLandscape && !isCenteredCard
            val halfScreenWidth = (maxWidth * 0.44f).coerceIn(280.dp, 460.dp)
            val safeInsets = rememberSheetWindowInsets(hostInsets)
            val clampedMaxFraction = if (alwaysCentered) {
                maxHeightFraction.coerceIn(0.45f, 0.78f)
            } else {
                maxHeightFraction.coerceIn(0.40f, 0.55f)
            }
            val basePortraitMaxHeight = (maxHeight * clampedMaxFraction).coerceAtLeast(260.dp)
            val fixedPortraitMaxHeight = if (isCenteredCard) {
                basePortraitMaxHeight.coerceAtMost((maxHeight - safeInsets.top - safeInsets.bottom - 32.dp).coerceAtLeast(240.dp))
            } else {
                (basePortraitMaxHeight + safeInsets.bottom)
                    .coerceAtMost((maxHeight - safeInsets.top - 16.dp).coerceAtLeast(260.dp))
            }
            val sheetShape = when {
                isSideSheet -> KCShapes.SideSheet
                isCenteredCard -> RoundedCornerShape(24.dp)
                else -> KCShapes.BottomSheet
            }
            val resolvedSheetColor = if (translucent) {
                kcColors.sheetSurface.copy(alpha = if (kcColors.isLight) 0.78f else 0.70f)
            } else {
                kcColors.sheetSurface
            }

            val swipeState = rememberSheetSwipeDismissState(
                isLandscape = isSideSheet,
                offscreenDistanceDp = if (isSideSheet) halfScreenWidth else fixedPortraitMaxHeight,
                onDismiss = onDismissRequest
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(kcColors.scrim.copy(alpha = kcColors.scrim.alpha * swipeState.scrimAlphaFactor))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    ),
                contentAlignment = when {
                    isSideSheet -> Alignment.CenterEnd
                    isCenteredCard -> Alignment.Center
                    else -> Alignment.BottomCenter
                }
            ) {
                Surface(
                    shape = sheetShape,
                    color = resolvedSheetColor,
                    contentColor = kcColors.text,
                    border = if (translucent || isCenteredCard) {
                        androidx.compose.foundation.BorderStroke(1.dp, kcColors.border.copy(alpha = if (translucent) 0.55f else 0.45f))
                    } else {
                        null
                    },
                    tonalElevation = 0.dp,
                    shadowElevation = if (isCenteredCard) 12.dp else 0.dp,
                    modifier = modifier
                        .then(
                            when {
                                isSideSheet -> Modifier
                                    .fillMaxHeight()
                                    .width(halfScreenWidth)
                                isCenteredCard -> Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 20.dp)
                                    .widthIn(max = 420.dp)
                                    .heightIn(max = fixedPortraitMaxHeight)
                                else -> Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = KCSpacing.MaxContentWidth)
                                    .heightIn(max = fixedPortraitMaxHeight)
                            }
                        )
                        .then(if (!isCenteredCard) Modifier.sheetSwipeToDismiss(swipeState) else Modifier)
                        .clip(sheetShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    CompositionLocalProvider(LocalSheetWindowInsets provides safeInsets) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isSideSheet) {
                                        Modifier
                                            .fillMaxHeight()
                                            .padding(
                                                top = safeInsets.top,
                                                end = safeInsets.right
                                            )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(if (!isCenteredCard) Modifier.sheetHeaderSwipeToDismiss(swipeState) else Modifier)
                            ) {
                                if (!isSideSheet && !isCenteredCard) {
                                    IosSheetDragHandle()
                                } else {
                                    Spacer(modifier = Modifier.height(if (isCenteredCard) 12.dp else KCSpacing.Sm))
                                }
                                if (!title.isNullOrBlank()) {
                                    KCSheetHeader(title = title, onClose = onDismissRequest)
                                }
                            }
                            val hPad = if (isSideSheet) 12.dp else KCSpacing.Lg
                            val bPad = when {
                                isCenteredCard -> KCSpacing.Lg
                                applyBottomInsetPadding -> (if (scrollable) KCSpacing.Xl else KCSpacing.Lg) + safeInsets.bottom
                                else -> 0.dp
                            }
                            if (scrollable) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .verticalScroll(rememberScrollState())
                                        .padding(
                                            start = hPad,
                                            end = hPad,
                                            top = 2.dp,
                                            bottom = bPad
                                        ),
                                    content = content
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false)
                                        .padding(
                                            start = hPad,
                                            end = hPad,
                                            top = 2.dp,
                                            bottom = bPad
                                        ),
                                    content = content
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Adaptive Alert / Confirm Sheet:
 * - Portrait: Bottom sheet (36dp top corners, #1A1A1A surface, 50% black scrim, 36x4dp drag handle 12dp from top).
 * - Landscape: Right-side sheet (36dp left corners, cutout + status/nav bar insets).
 */
@Composable
fun IosAlertSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    title: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    scrollable: Boolean = true
) {
    val kcColors = KCTheme.colors
    val hostInsets = rememberSheetWindowInsets()

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ConfigureEdgeToEdgeSheetDialogWindow(isLightTheme = kcColors.isLight)

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isLandscape = maxWidth > maxHeight
            val halfScreenWidth = (maxWidth * 0.50f).coerceIn(280.dp, 540.dp)
            val safeInsets = rememberSheetWindowInsets(hostInsets)
            val basePortraitMaxHeight = (maxHeight * 0.55f).coerceAtLeast(260.dp)
            val fixedPortraitMaxHeight = (basePortraitMaxHeight + safeInsets.bottom)
                .coerceAtMost((maxHeight - safeInsets.top - 16.dp).coerceAtLeast(260.dp))
            val alertShape = if (isLandscape) KCShapes.SideSheet else KCShapes.BottomSheet

            val swipeState = rememberSheetSwipeDismissState(
                isLandscape = isLandscape,
                offscreenDistanceDp = if (isLandscape) halfScreenWidth else fixedPortraitMaxHeight,
                onDismiss = onDismissRequest
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(kcColors.scrim.copy(alpha = kcColors.scrim.alpha * swipeState.scrimAlphaFactor))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismissRequest
                    ),
                contentAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.BottomCenter
            ) {
                Surface(
                    shape = alertShape,
                    color = kcColors.sheetSurface,
                    contentColor = kcColors.text,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = modifier
                        .then(
                            if (isLandscape) {
                                Modifier
                                    .fillMaxHeight()
                                    .width(halfScreenWidth)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = KCSpacing.MaxContentWidth)
                                    .heightIn(max = fixedPortraitMaxHeight)
                            }
                        )
                        .sheetSwipeToDismiss(swipeState)
                        .clip(alertShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (isLandscape) {
                                    Modifier
                                        .fillMaxHeight()
                                        .padding(
                                            top = safeInsets.top,
                                            end = safeInsets.right
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(
                                start = KCSpacing.Xl,
                                end = KCSpacing.Xl,
                                top = 2.dp,
                                bottom = KCSpacing.Lg + safeInsets.bottom
                            )
                    ) {
                        if (!isLandscape) {
                            IosSheetDragHandle(modifier = Modifier.sheetHeaderSwipeToDismiss(swipeState))
                        }
                        if (icon != null || title != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(KCSpacing.Md),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = KCSpacing.Xs)
                            ) {
                                if (icon != null) {
                                    CompositionLocalProvider(LocalContentColor provides kcColors.text) {
                                        icon()
                                    }
                                }
                                if (title != null) {
                                    Box(modifier = Modifier.weight(1f)) {
                                        CompositionLocalProvider(
                                            LocalContentColor provides kcColors.text,
                                            LocalTextStyle provides TextStyle(
                                                fontFamily = FontFamily.Default,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = kcColors.text
                                            )
                                        ) {
                                            title()
                                        }
                                    }
                                }
                            }
                            if (text != null) {
                                Spacer(modifier = Modifier.height(KCSpacing.Md))
                            }
                        }

                        if (text != null) {
                            val bodyModifier = if (scrollable) {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                                    .verticalScroll(rememberScrollState())
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f, fill = false)
                            }
                            Box(modifier = bodyModifier) {
                                CompositionLocalProvider(
                                    LocalContentColor provides kcColors.muted,
                                    LocalTextStyle provides TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        color = kcColors.muted,
                                        lineHeight = 20.sp
                                    )
                                ) {
                                    text()
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(KCSpacing.Lg))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (dismissButton != null) {
                                CompositionLocalProvider(
                                    LocalContentColor provides kcColors.muted,
                                    LocalTextStyle provides TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = kcColors.muted
                                    )
                                ) {
                                    dismissButton()
                                }
                                Spacer(modifier = Modifier.width(KCSpacing.Sm))
                            }
                            if (confirmButton != null) {
                                CompositionLocalProvider(
                                    LocalContentColor provides kcColors.accent,
                                    LocalTextStyle provides TextStyle(
                                        fontFamily = FontFamily.Default,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = kcColors.accent
                                    )
                                ) {
                                    confirmButton()
                                }
                            } else if (dismissButton == null) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = KCSpacing.MinTouchTarget, minHeight = KCSpacing.MinTouchTarget)
                                        .clip(KCShapes.Pill)
                                        .iosClickable(haptic = true) { onDismissRequest() }
                                        .padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "OK",
                                        color = kcColors.accent,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pill Toggle Switch:
 * - ON track: accent blue (#2F6FDB)
 * - OFF track: gray (#3A3A3A dark / #D2D2CC light)
 * - Thumb: crisp white (#FFFFFF)
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    activeTrackColor: Color = KCTheme.colors.accent,
    activeThumbColor: Color = KCTheme.colors.switchThumb
) {
    val kcColors = KCTheme.colors
    val haptic = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }

    val trackColor by animateColorAsState(
        targetValue = if (checked) activeTrackColor else kcColors.switchOffTrack,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "kc_switch_track"
    )
    val thumbColor by animateColorAsState(
        targetValue = if (checked) activeThumbColor else kcColors.switchThumb,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 380f),
        label = "kc_switch_thumb_color"
    )
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 20.dp else 0.dp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "kc_switch_thumb_offset"
    )

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = KCSpacing.MinTouchTarget, minHeight = KCSpacing.MinTouchTarget)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled
            ) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(width = 48.dp, height = 28.dp)
                .clip(KCShapes.Pill)
                .background(if (enabled) trackColor else trackColor.copy(alpha = 0.45f))
                .padding(2.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (enabled) thumbColor else thumbColor.copy(alpha = 0.7f))
            )
        }
    }
}

/**
 * Grouped card container using surface #1F1F1F (dark) / #FFFFFF (light) and 20dp radius.
 */
@Composable
fun IosGroupedCard(
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    cornerRadius: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val kcColors = KCTheme.colors
    val bg = containerColor ?: kcColors.card
    val cardShape = if (cornerRadius == 20.dp) KCShapes.Card else RoundedCornerShape(cornerRadius)
    Surface(
        shape = cardShape,
        color = bg,
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * 3dp visual gap spacer (no divider lines).
 */
@Composable
fun IosInsetDivider(
    startIndent: Dp = 52.dp,
    modifier: Modifier = Modifier
) {
    Spacer(modifier = modifier.height(KCSpacing.GroupRowGap))
}

/**
 * Section label above a group (Medium, muted color, 16dp left padding, 24dp top margin).
 */
@Composable
fun IosSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    KCSectionLabel(title = title, modifier = modifier)
}

/**
 * Standard grouped row delegating to KCSettingRow.
 */
@Composable
fun IosGroupedRow(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    valueText: String? = null,
    showChevron: Boolean = false,
    iconTint: Color? = null,
    shape: Shape = KCShapes.Card,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    KCSettingRow(
        title = title,
        modifier = modifier,
        icon = icon,
        subtitle = subtitle ?: "",
        trailingText = valueText,
        showChevron = showChevron,
        iconTint = iconTint,
        shape = shape,
        trailing = trailing,
        onClick = onClick
    )
}

/**
 * Orientation-Aware Player Overlay Sheet:
 * - Portrait: Bottom sheet (36dp top corners, 0dp bottom corners, #1A1A1A surface, 50% black scrim).
 * - Landscape: Right-side sheet (36dp left corners, 0dp right corners, status bar + cutout + nav bar insets).
 */
@Composable
fun AdaptivePlayerSheet(
    visible: Boolean,
    isLandscape: Boolean,
    onDismiss: () -> Unit,
    testTag: String = "",
    maxHeightFraction: Float = 0.90f,
    fixedPortraitHeightFraction: Float? = null,
    applyBottomInsetPadding: Boolean = true,
    sheetColor: Color = KCTheme.colors.sheetSurface,
    borderColor: Color = Color.Transparent,
    contentColor: Color = KCTheme.colors.text,
    content: @Composable ColumnScope.() -> Unit
) {
    val kcColors = KCTheme.colors
    val safeInsets = rememberSheetWindowInsets()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val clampedMaxFraction = maxHeightFraction.coerceIn(0.45f, 0.84f)
        val basePortraitMaxHeight = (maxHeight * clampedMaxFraction).coerceAtLeast(280.dp)
        val fixedPortraitMaxHeight = (basePortraitMaxHeight + safeInsets.bottom)
            .coerceAtMost((maxHeight - safeInsets.top - 16.dp).coerceAtLeast(280.dp))
        val exactPortraitHeight = fixedPortraitHeightFraction?.let { frac ->
            (maxHeight * frac.coerceIn(0.35f, 0.90f)).coerceAtLeast(240.dp)
        }
        val landscapeSheetWidth = (maxWidth * 0.44f).coerceIn(280.dp, 460.dp)

        val swipeState = rememberSheetSwipeDismissState(
            isLandscape = isLandscape,
            offscreenDistanceDp = if (isLandscape) landscapeSheetWidth else (exactPortraitHeight ?: fixedPortraitMaxHeight),
            onDismiss = onDismiss
        )

        LaunchedEffect(visible, isLandscape) {
            if (visible) {
                swipeState.reset()
            }
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150)),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(kcColors.scrim.copy(alpha = kcColors.scrim.alpha * swipeState.scrimAlphaFactor))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        if (isLandscape) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInHorizontally(
                    initialOffsetX = { it },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(160)),
                exit = slideOutHorizontally(
                    targetOffsetX = { it },
                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(140)),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(landscapeSheetWidth)
            ) {
                Surface(
                    shape = KCShapes.SideSheet,
                    color = sheetColor,
                    contentColor = contentColor,
                    border = if (borderColor != Color.Transparent) {
                        androidx.compose.foundation.BorderStroke(1.dp, borderColor)
                    } else {
                        null
                    },
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .sheetSwipeToDismiss(swipeState)
                        .clip(KCShapes.SideSheet)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .let { base -> if (testTag.isNotBlank()) base.testTag(testTag) else base }
                ) {
                    CompositionLocalProvider(LocalSheetWindowInsets provides safeInsets) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = 12.dp,
                                    end = 12.dp + safeInsets.right,
                                    top = KCSpacing.Md + safeInsets.top,
                                    bottom = if (applyBottomInsetPadding) KCSpacing.Lg + safeInsets.bottom else 0.dp
                                ),
                            content = content
                        )
                    }
                }
            }
        } else {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = tween(220, easing = FastOutSlowInEasing)
                ) + fadeIn(tween(160)),
                exit = slideOutVertically(
                    targetOffsetY = { it },
                    animationSpec = tween(180, easing = FastOutSlowInEasing)
                ) + fadeOut(tween(140)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                Surface(
                    shape = KCShapes.BottomSheet,
                    color = sheetColor,
                    contentColor = contentColor,
                    border = if (borderColor != Color.Transparent) {
                        androidx.compose.foundation.BorderStroke(1.dp, borderColor)
                    } else {
                        null
                    },
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = KCSpacing.MaxContentWidth)
                        .then(
                            if (exactPortraitHeight != null) {
                                Modifier.height(exactPortraitHeight)
                            } else {
                                Modifier.heightIn(max = fixedPortraitMaxHeight)
                            }
                        )
                        .sheetSwipeToDismiss(swipeState)
                        .then(
                            if (exactPortraitHeight != null) {
                                Modifier.sheetHeaderSwipeToDismiss(swipeState)
                            } else {
                                Modifier
                            }
                        )
                        .clip(KCShapes.BottomSheet)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .let { base -> if (testTag.isNotBlank()) base.testTag(testTag) else base }
                ) {
                    CompositionLocalProvider(LocalSheetWindowInsets provides safeInsets) {
                        Column(
                            modifier = Modifier
                                .then(if (exactPortraitHeight != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                                .padding(
                                    start = KCSpacing.Lg,
                                    end = KCSpacing.Lg,
                                    top = if (exactPortraitHeight != null) KCSpacing.Md else KCSpacing.Sm,
                                    bottom = if (applyBottomInsetPadding) KCSpacing.Lg + safeInsets.bottom else 0.dp
                                ),
                            content = content
                        )
                    }
                }
            }
        }
    }
}
