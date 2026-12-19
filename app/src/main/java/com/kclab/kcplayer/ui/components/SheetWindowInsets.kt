package com.kclab.kcplayer.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.mandatorySystemGestures
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * Resolved system bar, gesture bar, cutout, and IME insets for bottom/side sheets.
 * Safe across Android 6–16 (API 23–36), both Gesture Navigation and 3-Button Navigation,
 * portrait and landscape.
 */
@Immutable
data class SheetWindowInsets(
    val top: Dp = 0.dp,
    val bottom: Dp = 0.dp,
    val left: Dp = 0.dp,
    val right: Dp = 0.dp
)

val LocalSheetWindowInsets = compositionLocalOf { SheetWindowInsets() }

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Reusable Android View extension that additively applies bottom system bar + mandatory gesture
 * insets without replacing the View's original bottom padding.
 */
fun View.applyBottomInsetPadding(includeMandatoryGestures: Boolean = true) {
    val initialBottom = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, windowInsets ->
        val barMask = WindowInsetsCompat.Type.systemBars() or
            WindowInsetsCompat.Type.displayCutout() or
            if (includeMandatoryGestures) WindowInsetsCompat.Type.mandatorySystemGestures() else 0
        val persistentBottom = windowInsets.getInsetsIgnoringVisibility(barMask).bottom
        val visibleBottom = windowInsets.getInsets(barMask or WindowInsetsCompat.Type.ime()).bottom
        v.updatePadding(bottom = initialBottom + maxOf(persistentBottom, visibleBottom))
        windowInsets
    }
    if (isAttachedToWindow) {
        ViewCompat.requestApplyInsets(this)
    } else {
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }
}

/**
 * Configures a Compose Dialog's underlying Android Window for true full-bleed edge-to-edge
 * rendering on Android 6–16 (API 23–36) so gesture nav bars, 3-button nav bars, cutouts, and
 * transparent system bars behave consistently without OEM scrims or collapsed dialog bounds.
 */
@Composable
internal fun ConfigureEdgeToEdgeSheetDialogWindow(
    isLightTheme: Boolean,
    hasDarkScrimOverStatusBar: Boolean = true
) {
    val view = LocalView.current
    SideEffect {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        @Suppress("DEPRECATION")
        window.clearFlags(
            WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS or
                WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
        )
        window.addFlags(
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
        )
        window.setLayout(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        )
        window.setDimAmount(0f)
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else {
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    // Prevent Android 11+ WindowManager from insetting Dialog windows below the status bar,
                    // ensuring the scrim covers BOTH status bar and app content uniformly with identical color.
                    fitInsetsTypes = 0
                    fitInsetsSides = 0
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        // Keep status bar icons crisp against the unified modal scrim while matching the host theme feel.
        controller.isAppearanceLightStatusBars = if (hasDarkScrimOverStatusBar) false else isLightTheme
        controller.isAppearanceLightNavigationBars = if (hasDarkScrimOverStatusBar) false else isLightTheme
    }
}

private data class RawInsetsPx(
    val top: Int = 0,
    val bottom: Int = 0,
    val left: Int = 0,
    val right: Int = 0
)

private fun extractInsetsPx(rootInsets: WindowInsetsCompat?): RawInsetsPx {
    if (rootInsets == null) return RawInsetsPx()
    // Never pass Type.ime() to getInsetsIgnoringVisibility (throws on API 30+)
    val bottomMask = WindowInsetsCompat.Type.systemBars() or
        WindowInsetsCompat.Type.navigationBars() or
        WindowInsetsCompat.Type.mandatorySystemGestures() or
        WindowInsetsCompat.Type.displayCutout()
    val sideMask = WindowInsetsCompat.Type.systemBars() or
        WindowInsetsCompat.Type.navigationBars() or
        WindowInsetsCompat.Type.displayCutout()
    val topMask = WindowInsetsCompat.Type.statusBars() or
        WindowInsetsCompat.Type.displayCutout()

    val persistentBottom = rootInsets.getInsetsIgnoringVisibility(bottomMask).bottom
    val visibleBottom = rootInsets.getInsets(bottomMask).bottom
    val imeBottom = rootInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom

    val persistentSide = rootInsets.getInsetsIgnoringVisibility(sideMask)
    val visibleSide = rootInsets.getInsets(sideMask)

    val persistentTop = rootInsets.getInsetsIgnoringVisibility(topMask).top
    val visibleTop = rootInsets.getInsets(topMask).top

    return RawInsetsPx(
        top = maxOf(persistentTop, visibleTop),
        bottom = maxOf(persistentBottom, visibleBottom, imeBottom),
        left = maxOf(persistentSide.left, visibleSide.left),
        right = maxOf(persistentSide.right, visibleSide.right)
    )
}

/**
 * Computes exact insets overlapped by [currentView] using both its own root WindowInsets and the
 * host Activity's decorView insets (adjusted by on-screen frame overlap so older OEM/Android 8–9
 * dialog frames that sit above the 3-button bar never get double-padded, while Android 10–15
 * Gesture Navigation dialogs that under-report insets inside DialogWrapper always get exact
 * gesture bar clearance).
 */
private fun resolveViewAndActivityInsetsPx(currentView: View): RawInsetsPx {
    val ownPx = extractInsetsPx(ViewCompat.getRootWindowInsets(currentView))
    val activityDecor = currentView.context.findActivity()?.window?.decorView
        ?: return ownPx
    if (activityDecor === currentView || activityDecor === currentView.rootView) {
        return ownPx
    }

    val actPx = extractInsetsPx(ViewCompat.getRootWindowInsets(activityDecor))
    val ownRoot = currentView.rootView

    // Check actual screen overlap so we never double-pad if an older ROM shrinks the Dialog window
    // above the navigation bar, while preserving full insets when edge-to-edge overlaps the bar.
    var effectiveActTop = actPx.top
    var effectiveActBottom = actPx.bottom
    var effectiveActLeft = actPx.left
    var effectiveActRight = actPx.right

    if (ownRoot.isAttachedToWindow && activityDecor.isAttachedToWindow &&
        ownRoot.height > 0 && activityDecor.height > 0 &&
        ownRoot.width > 0 && activityDecor.width > 0
    ) {
        val ownLoc = IntArray(2)
        val actLoc = IntArray(2)
        ownRoot.getLocationOnScreen(ownLoc)
        activityDecor.getLocationOnScreen(actLoc)

        val gapTop = (ownLoc[1] - actLoc[1]).coerceAtLeast(0)
        val gapBottom = ((actLoc[1] + activityDecor.height) - (ownLoc[1] + ownRoot.height)).coerceAtLeast(0)
        val gapLeft = (ownLoc[0] - actLoc[0]).coerceAtLeast(0)
        val gapRight = ((actLoc[0] + activityDecor.width) - (ownLoc[0] + ownRoot.width)).coerceAtLeast(0)

        effectiveActTop = (actPx.top - gapTop).coerceAtLeast(0)
        effectiveActBottom = (actPx.bottom - gapBottom).coerceAtLeast(0)
        effectiveActLeft = (actPx.left - gapLeft).coerceAtLeast(0)
        effectiveActRight = (actPx.right - gapRight).coerceAtLeast(0)
    }

    return RawInsetsPx(
        top = maxOf(ownPx.top, effectiveActTop),
        bottom = maxOf(ownPx.bottom, effectiveActBottom),
        left = maxOf(ownPx.left, effectiveActLeft),
        right = maxOf(ownPx.right, effectiveActRight)
    )
}

/**
 * Reactively resolves safe system bar, gesture navigation bar, cutout, and IME insets for any
 * bottom sheet or landscape side sheet. Never overwrites Compose's internal
 * [ViewCompat.setOnApplyWindowInsetsListener] on `AndroidComposeView`.
 */
@Composable
fun rememberSheetWindowInsets(hostInsets: SheetWindowInsets = SheetWindowInsets()): SheetWindowInsets {
    val view = LocalView.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current

    var refreshTick by remember(view) { mutableIntStateOf(0) }

    DisposableEffect(view) {
        var lastResolved = resolveViewAndActivityInsetsPx(view)

        fun refreshIfChanged() {
            val next = resolveViewAndActivityInsetsPx(view)
            if (next != lastResolved) {
                lastResolved = next
                refreshTick++
            }
        }

        val attachListener = object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                ViewCompat.requestApplyInsets(v)
                refreshIfChanged()
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        }

        val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
            refreshIfChanged()
        }

        view.addOnAttachStateChangeListener(attachListener)
        view.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
        if (view.isAttachedToWindow) {
            ViewCompat.requestApplyInsets(view)
            refreshIfChanged()
        }

        onDispose {
            view.removeOnAttachStateChangeListener(attachListener)
            if (view.viewTreeObserver.isAlive) {
                view.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
            }
        }
    }

    // 1. Compose reactive WindowInsets (auto-recomposes on nav mode / IME / rotation changes)
    val composeTopPx = maxOf(
        WindowInsets.statusBars.getTop(density),
        WindowInsets.systemBars.getTop(density),
        WindowInsets.displayCutout.getTop(density)
    )
    val composeBottomPx = maxOf(
        WindowInsets.navigationBars.getBottom(density),
        WindowInsets.systemBars.getBottom(density),
        WindowInsets.mandatorySystemGestures.getBottom(density),
        WindowInsets.displayCutout.getBottom(density),
        WindowInsets.ime.getBottom(density)
    )
    val composeLeftPx = maxOf(
        WindowInsets.navigationBars.getLeft(density, layoutDirection),
        WindowInsets.systemBars.getLeft(density, layoutDirection),
        WindowInsets.displayCutout.getLeft(density, layoutDirection)
    )
    val composeRightPx = maxOf(
        WindowInsets.navigationBars.getRight(density, layoutDirection),
        WindowInsets.systemBars.getRight(density, layoutDirection),
        WindowInsets.displayCutout.getRight(density, layoutDirection)
    )

    // 2. WindowInsetsCompat fallback (covers hidden bars in fullscreen player + Dialog first-frame)
    @Suppress("UNUSED_EXPRESSION")
    refreshTick
    val compatPx = resolveViewAndActivityInsetsPx(view)
    val hasMeasuredFrame = view.rootView.isAttachedToWindow &&
        view.rootView.height > 0 &&
        view.rootView.width > 0
    val fallbackHost = if (hasMeasuredFrame) SheetWindowInsets() else hostInsets

    val topDp = maxOf(
        fallbackHost.top,
        with(density) { maxOf(composeTopPx, compatPx.top).toDp() }
    )
    val bottomDp = maxOf(
        fallbackHost.bottom,
        with(density) { maxOf(composeBottomPx, compatPx.bottom).toDp() }
    )
    val leftDp = maxOf(
        fallbackHost.left,
        with(density) { maxOf(composeLeftPx, compatPx.left).toDp() }
    )
    val rightDp = maxOf(
        fallbackHost.right,
        with(density) { maxOf(composeRightPx, compatPx.right).toDp() }
    )

    return SheetWindowInsets(
        top = topDp,
        bottom = bottomDp,
        left = leftDp,
        right = rightDp
    )
}
