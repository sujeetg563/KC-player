package com.kclab.kcplayer.ui.theme

import android.app.Activity
import android.os.Build
import android.util.Log
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.kclab.kcplayer.data.model.AccentColorOption
import com.kclab.kcplayer.data.model.GradientColorOption
import com.kclab.kcplayer.data.model.PlayerTheme
import com.kclab.kcplayer.data.model.ThemeMode

data class KCThemeColors(
    val bg: Color,
    val surface: Color,
    val sheetSurface: Color,
    val card: Color,
    val card2: Color,
    val text: Color,
    val muted: Color,
    val border: Color,
    val overlay: Color,
    val accent: Color,
    val iosBlue: Color,
    val iosGreen: Color,
    val iosRed: Color,
    val switchOffTrack: Color,
    val switchThumb: Color = KCSwitchThumb,
    val rowIcon: Color = text,
    val quickAction: Color = card2,
    val brandTitle: Color = text,
    val kcBrandBlue: Color = KcBrandTitleLight,
    val isLight: Boolean,
    val isAmoled: Boolean,
    val themeMode: ThemeMode,
    val bgGradient: Brush = Brush.verticalGradient(
        colors = listOf(bg, bg)
    ),
    val topBarGradient: Brush = Brush.horizontalGradient(
        colors = listOf(bg, bg)
    ),
    val primaryGradient: Brush = Brush.verticalGradient(
        colors = listOf(accent, accent)
    ),
    val ambientGlow: Brush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, Color.Transparent)
    )
) {
    val isDark: Boolean get() = !isLight
    val onAccent: Color get() = if (accent.luminance() > 0.62f) Color.Black else Color.White
    val textPrimary: Color get() = text
    val textSecondary: Color get() = muted
    val surfaceElevated: Color get() = card
    val divider: Color get() = border
    val scrim: Color get() = overlay
}

val LocalKCThemeColors = compositionLocalOf {
    KCThemeColors(
        bg = KcDarkBg,
        surface = KcDarkSurface,
        sheetSurface = KCDarkSheet,
        card = KcDarkCard,
        card2 = KcDarkCard2,
        text = KcDarkText,
        muted = KcDarkMuted,
        border = KcDarkBorder,
        overlay = KCScrim,
        accent = KCBlue,
        iosBlue = KCBlue,
        iosGreen = IosGreenDark,
        iosRed = IosRedDark,
        switchOffTrack = KCDarkSwitchOff,
        switchThumb = KCSwitchThumb,
        rowIcon = KcDarkText,
        quickAction = KcDarkCard2,
        brandTitle = KcDarkText,
        kcBrandBlue = KcBrandBlueDark,
        isLight = false,
        isAmoled = false,
        themeMode = ThemeMode.SYSTEM,
        bgGradient = Brush.verticalGradient(colors = listOf(KcDarkBg, KcDarkBg)),
        topBarGradient = Brush.horizontalGradient(colors = listOf(KcDarkBg, KcDarkBg)),
        primaryGradient = Brush.verticalGradient(colors = listOf(KCBlue, KCBlueDeep)),
        ambientGlow = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent))
    )
}

object KCTheme {
    val colors: KCThemeColors
        @Composable
        @ReadOnlyComposable
        get() = LocalKCThemeColors.current

    val shapes: KCShapes
        get() = KCShapes
}

@Composable
fun KCPlayerTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    amoledBlack: Boolean = false,
    accentColor: AccentColorOption = AccentColorOption.BRAND_ORANGE,
    gradientColor: GradientColorOption = GradientColorOption.OCEAN_CRIMSON,
    customAccentHex: Long = 0xFF2F6FDB,
    customGradientStartHex: Long = 0xFF2F6FDB,
    customGradientEndHex: Long = 0xFF2358B5,
    forceBlackSystemBars: Boolean = false,
    playerTheme: PlayerTheme = PlayerTheme.SYSTEM,
    appLanguage: String = "System Default",
    appFontKey: String = "plus_jakarta",
    appFontScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val systemIsDark = isSystemInDarkTheme()
    val effectiveIsDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> systemIsDark
    }
    val effectiveIsLight = !effectiveIsDark
    val effectiveAmoled = effectiveIsDark && amoledBlack

    val targetBg = when {
        effectiveAmoled -> KcAmoledBg
        effectiveIsDark -> KcDarkBg
        else -> KcLightBg
    }
    val targetSurface = when {
        effectiveAmoled -> KcAmoledSurface
        effectiveIsDark -> KcDarkSurface
        else -> KcLightSurface
    }
    val targetSheetSurface = when {
        effectiveAmoled -> KcAmoledSurface
        effectiveIsDark -> KCDarkSheet
        else -> KCLightSheet
    }
    val targetCard = when {
        effectiveAmoled -> KcAmoledCard
        effectiveIsDark -> KcDarkCard
        else -> KcLightCard
    }
    val targetCard2 = when {
        effectiveAmoled -> KcAmoledCard2
        effectiveIsDark -> KcDarkCard2
        else -> KcLightCard2
    }
    val targetText = if (effectiveIsDark) KcDarkText else KcLightText
    val targetMuted = if (effectiveIsDark) KcDarkMuted else KcLightMuted
    val targetBorder = when {
        effectiveAmoled -> KcAmoledBorder
        effectiveIsDark -> KcDarkBorder
        else -> KcLightBorder
    }
    val targetOverlay = KCScrim
    val targetSwitchOff = if (effectiveIsDark) KCDarkSwitchOff else KCLightSwitchOff

    val defaultBrandAccent = if (effectiveIsDark) KcBrandBlueDark else KcBrandBlueLight
    val targetAccent = when (accentColor) {
        AccentColorOption.CUSTOM -> Color(customAccentHex)
        AccentColorOption.BRAND_ORANGE, AccentColorOption.ROYAL_BLUE -> defaultBrandAccent
        else -> Color(accentColor.hex)
    }

    val targetIosBlue = targetAccent
    val targetIosGreen = if (effectiveIsDark) IosGreenDark else IosGreenLight
    val targetIosRed = if (effectiveIsDark) IosRedDark else IosRedLight
    val targetRowIcon = targetText
    val targetQuickAction = targetCard2
    val targetBrandTitle = if (effectiveIsDark) targetText else targetAccent
    val targetKcBrandBlue = targetAccent

    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        hasRenderedFirstFrame = true
    }
    val animSpec = if (hasRenderedFirstFrame) tween<Color>(durationMillis = 160) else snap()

    val bg by animateColorAsState(targetBg, animSpec, label = "kc_bg")
    val surface by animateColorAsState(targetSurface, animSpec, label = "kc_surface")
    val sheetSurface by animateColorAsState(targetSheetSurface, animSpec, label = "kc_sheet_surface")
    val card by animateColorAsState(targetCard, animSpec, label = "kc_card")
    val card2 by animateColorAsState(targetCard2, animSpec, label = "kc_card2")
    val text by animateColorAsState(targetText, animSpec, label = "kc_text")
    val muted by animateColorAsState(targetMuted, animSpec, label = "kc_muted")
    val border by animateColorAsState(targetBorder, animSpec, label = "kc_border")
    val overlay by animateColorAsState(targetOverlay, animSpec, label = "kc_overlay")
    val accent by animateColorAsState(targetAccent, animSpec, label = "kc_accent")
    val iosBlue by animateColorAsState(targetIosBlue, animSpec, label = "kc_ios_blue")
    val iosGreen by animateColorAsState(targetIosGreen, animSpec, label = "kc_ios_green")
    val iosRed by animateColorAsState(targetIosRed, animSpec, label = "kc_ios_red")
    val switchOff by animateColorAsState(targetSwitchOff, animSpec, label = "kc_switch_off")
    val rowIcon by animateColorAsState(targetRowIcon, animSpec, label = "kc_row_icon")
    val quickAction by animateColorAsState(targetQuickAction, animSpec, label = "kc_quick_action")
    val brandTitle by animateColorAsState(targetBrandTitle, animSpec, label = "kc_brand_title")
    val kcBrandBlue by animateColorAsState(targetKcBrandBlue, animSpec, label = "kc_brand_blue")

    val bgGradient = Brush.verticalGradient(colors = listOf(bg, bg))
    val topBarGradient = if (effectiveIsLight) {
        Brush.horizontalGradient(
            colors = listOf(
                KcLightTopBarBlue,
                KcLightTopBarRed,
                KcLightTopBarCyan
            )
        )
    } else {
        Brush.horizontalGradient(colors = listOf(bg, bg))
    }
    val primaryGradient = Brush.verticalGradient(colors = listOf(accent, accent))
    val ambientGlow = Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Transparent))

    val kcColors = KCThemeColors(
        bg = bg,
        surface = surface,
        sheetSurface = sheetSurface,
        card = card,
        card2 = card2,
        text = text,
        muted = muted,
        border = border,
        overlay = overlay,
        accent = accent,
        iosBlue = iosBlue,
        iosGreen = iosGreen,
        iosRed = iosRed,
        switchOffTrack = switchOff,
        switchThumb = KCSwitchThumb,
        rowIcon = rowIcon,
        quickAction = quickAction,
        brandTitle = brandTitle,
        kcBrandBlue = kcBrandBlue,
        isLight = effectiveIsLight,
        isAmoled = effectiveAmoled,
        themeMode = themeMode,
        bgGradient = bgGradient,
        topBarGradient = topBarGradient,
        primaryGradient = primaryGradient,
        ambientGlow = ambientGlow
    )

    val view = LocalView.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
    if (!view.isInEditMode) {
        SideEffect {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                view.isForceDarkAllowed = false
            }
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            if (isLandscape) {
                insetsController.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            } else if (!forceBlackSystemBars) {
                insetsController.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
            }

            if (forceBlackSystemBars) {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                insetsController.isAppearanceLightStatusBars = false
                insetsController.isAppearanceLightNavigationBars = false
            } else {
                window.statusBarColor = android.graphics.Color.TRANSPARENT
                window.navigationBarColor = android.graphics.Color.TRANSPARENT
                insetsController.isAppearanceLightStatusBars = effectiveIsLight
                insetsController.isAppearanceLightNavigationBars = effectiveIsLight
            }
        }
    }

    LaunchedEffect(themeMode, effectiveIsDark, effectiveAmoled, accentColor, forceBlackSystemBars) {
        Log.d("KCTheme", "themeMode=${themeMode.key}, dark=$effectiveIsDark, accent=${accentColor.displayName}")
    }

    val colorScheme = if (effectiveIsLight) {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.14f),
            onPrimaryContainer = accent,
            secondary = text,
            onSecondary = Color.White,
            secondaryContainer = card2,
            onSecondaryContainer = text,
            error = iosRed,
            onError = Color.White,
            background = bg,
            onBackground = text,
            surface = card,
            onSurface = text,
            surfaceVariant = card2,
            onSurfaceVariant = muted,
            outline = border,
            outlineVariant = border
        )
    } else {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accent.copy(alpha = 0.22f),
            onPrimaryContainer = Color.White,
            secondary = iosBlue,
            onSecondary = Color.White,
            secondaryContainer = card2,
            onSecondaryContainer = text,
            error = iosRed,
            onError = Color.White,
            background = bg,
            onBackground = text,
            surface = card,
            onSurface = text,
            surfaceVariant = card2,
            onSurfaceVariant = muted,
            outline = border,
            outlineVariant = border
        )
    }

    val resolvedStrings = remember(appLanguage) { resolveAppStrings(appLanguage) }
    val resolvedFontOption = remember(appFontKey) { AppFontCatalog.byKey(appFontKey) }
    val resolvedTypography = remember(appFontKey, appFontScale) {
        buildAppTypography(fontKey = appFontKey, fontScale = appFontScale)
    }

    CompositionLocalProvider(
        LocalKCThemeColors provides kcColors,
        LocalAppStrings provides resolvedStrings,
        LocalIndication provides IosSpringIndication,
        androidx.compose.material3.LocalTextStyle provides TextStyle(
            fontFamily = resolvedFontOption.bodyFamily,
            fontWeight = FontWeight.Normal
        )
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = resolvedTypography,
            shapes = KCPlayerShapes,
            content = content
        )
    }
}

/**
 * Forces a cinema-dark translucent surface palette for full-screen video player overlays & sheets
 * while preserving the user's selected accent color — prevents blinding white sheets over movies in Light Mode.
 */
@Composable
fun KCCinemaDarkTheme(
    content: @Composable () -> Unit
) {
    val current = KCTheme.colors
    if (!current.isLight) {
        content()
        return
    }
    val cinemaAccent = current.accent
    val cinemaColors = current.copy(
        bg = KcDarkBg,
        surface = KcDarkSurface,
        sheetSurface = KCDarkSheet,
        card = KcDarkCard,
        card2 = KcDarkCard2,
        text = KcDarkText,
        muted = KcDarkMuted,
        border = KcDarkBorder,
        overlay = KCScrim,
        accent = cinemaAccent,
        iosBlue = cinemaAccent,
        iosGreen = IosGreenDark,
        iosRed = IosRedDark,
        switchOffTrack = KCDarkSwitchOff,
        switchThumb = KCSwitchThumb,
        rowIcon = KcDarkText,
        quickAction = KcDarkCard2,
        brandTitle = KcDarkText,
        kcBrandBlue = cinemaAccent,
        isLight = false,
        isAmoled = false,
        bgGradient = Brush.verticalGradient(colors = listOf(KcDarkBg, KcDarkBg)),
        topBarGradient = Brush.horizontalGradient(colors = listOf(KcDarkBg, KcDarkBg)),
        primaryGradient = Brush.verticalGradient(colors = listOf(cinemaAccent, cinemaAccent))
    )
    val cinemaScheme = darkColorScheme(
        primary = cinemaAccent,
        onPrimary = cinemaColors.onAccent,
        primaryContainer = cinemaAccent.copy(alpha = 0.20f),
        onPrimaryContainer = cinemaAccent,
        secondary = cinemaAccent,
        onSecondary = cinemaColors.onAccent,
        background = KcDarkBg,
        onBackground = KcDarkText,
        surface = KcDarkSurface,
        onSurface = KcDarkText,
        surfaceVariant = KcDarkCard,
        onSurfaceVariant = KcDarkMuted,
        surfaceContainerLowest = KcDarkBg,
        surfaceContainerLow = KcDarkSurface,
        surfaceContainer = KcDarkCard,
        surfaceContainerHigh = KcDarkCard2,
        surfaceContainerHighest = KcDarkCard2,
        outline = KcDarkBorder,
        outlineVariant = KcDarkBorder,
        error = IosRedDark,
        onError = Color.White
    )
    CompositionLocalProvider(
        LocalKCThemeColors provides cinemaColors
    ) {
        MaterialTheme(
            colorScheme = cinemaScheme,
            typography = KCPlayerTypography,
            shapes = KCPlayerShapes,
            content = content
        )
    }
}

/**
 * Draws the app base background with a seamless light-theme soft blue/red/cyan wash
 * flowing from the status bar & top bar and fading smoothly downward into the main page.
 */
fun Modifier.kcTopWashBackground(
    kcColors: KCThemeColors,
    fadeHeightDp: Dp = 290.dp,
    topOffsetDp: Dp = 0.dp
): Modifier = drawBehind {
    drawRect(color = kcColors.bg)
    if (kcColors.isLight && size.width > 0f && size.height > 0f) {
        val totalWashPx = fadeHeightDp.toPx()
        val offsetPx = topOffsetDp.toPx().coerceIn(0f, totalWashPx)
        val remainingPx = (totalWashPx - offsetPx).coerceAtLeast(0f).coerceAtMost(size.height)
        if (remainingPx <= 0f) return@drawBehind
        val washSize = Size(size.width, remainingPx)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    KcLightTopBarBlue,
                    KcLightTopBarRed,
                    KcLightTopBarCyan
                ),
                startX = 0f,
                endX = size.width
            ),
            topLeft = Offset.Zero,
            size = washSize
        )
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to kcColors.bg.copy(alpha = 0.00f),
                    0.26f to kcColors.bg.copy(alpha = 0.10f),
                    0.54f to kcColors.bg.copy(alpha = 0.56f),
                    0.82f to kcColors.bg.copy(alpha = 0.89f),
                    1.00f to kcColors.bg
                ),
                startY = -offsetPx,
                endY = totalWashPx - offsetPx
            ),
            topLeft = Offset.Zero,
            size = washSize
        )
    }
}

