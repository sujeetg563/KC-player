package com.kclab.kcplayer.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kclab.kcplayer.data.model.ThemeMode
import com.kclab.kcplayer.ui.theme.KCTheme

private const val KC_PLAYER_LOGO_SVG_PATH =
    "M116 110Q116 96 128.1 103L241.4 168.4Q246.6 171.4 242.4 175.6" +
        "L180.2 237.8Q176 242 176 236L176 170.7Q176 164.7 170.8 161.7" +
        "L153.2 151.5Q148 148.5 148 154.5L148 357.5Q148 363.5 153.2 360.5" +
        "L170.8 350.3Q176 347.3 176 341.3L176 276Q176 270 180.2 274.2" +
        "L242.4 336.4Q246.6 340.6 241.4 343.6L128.1 409Q116 416 116 402Z" +
        "M205.8 260.2Q201.6 256 205.8 251.8L267.6 190Q271.8 185.8 277 188.8" +
        "L377.4 247Q393 256 377.4 265L277 323.2Q271.8 326.2 267.6 322Z"

private val CACHED_KC_LOGO_PATH by lazy {
    PathParser().parsePathString(KC_PLAYER_LOGO_SVG_PATH).toPath().apply {
        fillType = PathFillType.NonZero
    }
}

enum class AppLogoStyle(
    val key: String,
    val label: String,
    val subtitle: String
) {
    SYSTEM_THEME("SYSTEM_THEME", "Device Theme", "Badge follows device Material You & theme style"),
    APP_ACCENT("APP_ACCENT", "App Accent", "Badge matches your chosen in-app accent color"),
    LIGHT_CIRCLE("LIGHT_CIRCLE", "Light Frost", "Clean white curved badge with cobalt player emblem"),
    DARK_CIRCLE("DARK_CIRCLE", "Midnight Dark", "Deep obsidian curved badge with crisp white emblem"),
    MINIMAL_OUTLINE("MINIMAL_OUTLINE", "Minimal Ring", "Transparent curved badge with themed outline");

    companion object {
        fun fromKey(key: String?): AppLogoStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM_THEME
    }
}

/**
 * Curved Squircle KC Player Emblem rendered from the custom vector mark:
 * centered inside a device-theme-adaptive (or user-selected) curved rounded-square badge,
 * with complete transparency outside the curved shape.
 */
@Composable
fun KCDynamicLogo(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    cornerRadius: Dp = size * 0.28f,
    showContainer: Boolean = true,
    tintColor: Color? = null,
    circleColor: Color? = null,
    logoStyle: AppLogoStyle = AppLogoStyle.SYSTEM_THEME
) {
    val context = LocalContext.current
    val colors = KCTheme.colors
    val systemDark = isSystemInDarkTheme()
    val parsedPath = CACHED_KC_LOGO_PATH

    val deviceCircleColor = remember(context, systemDark, colors.accent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val scheme = if (systemDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            scheme.primary
        } else {
            colors.accent
        }
    }

    val resolvedCircleColor = circleColor ?: when (logoStyle) {
        AppLogoStyle.SYSTEM_THEME -> deviceCircleColor
        AppLogoStyle.APP_ACCENT -> colors.accent
        AppLogoStyle.LIGHT_CIRCLE -> Color(0xFFF8FAFC)
        AppLogoStyle.DARK_CIRCLE -> Color(0xFF111827)
        AppLogoStyle.MINIMAL_OUTLINE -> Color.Transparent
    }

    val resolvedFgColor = tintColor ?: when (logoStyle) {
        AppLogoStyle.LIGHT_CIRCLE -> Color(0xFF1650FF)
        AppLogoStyle.DARK_CIRCLE -> Color.White
        AppLogoStyle.MINIMAL_OUTLINE -> if (circleColor == null) deviceCircleColor else colors.accent
        AppLogoStyle.APP_ACCENT -> if (resolvedCircleColor.luminance() > 0.62f) Color(0xFF0F172A) else Color.White
        AppLogoStyle.SYSTEM_THEME -> if (resolvedCircleColor.luminance() > 0.62f) Color(0xFF0F172A) else Color.White
    }

    val ringBorderColor = if (logoStyle == AppLogoStyle.MINIMAL_OUTLINE) {
        resolvedFgColor.copy(alpha = 0.85f)
    } else {
        Color.Transparent
    }

    val curvedBadgeShape = remember(size, cornerRadius) {
        val resolvedRadius = if (cornerRadius == 22.dp && size != 88.dp) {
            size * 0.28f
        } else {
            cornerRadius.coerceIn(size * 0.22f, size * 0.34f)
        }
        RoundedCornerShape(resolvedRadius)
    }

    Box(
        modifier = modifier
            .size(size)
            .background(Color.Transparent),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (showContainer) {
                        Modifier
                            .clip(curvedBadgeShape)
                            .background(resolvedCircleColor)
                            .then(
                                if (logoStyle == AppLogoStyle.MINIMAL_OUTLINE) {
                                    Modifier.border(
                                        width = (size.value * 0.055f).coerceIn(1.2f, 2.6f).dp,
                                        color = ringBorderColor,
                                        shape = curvedBadgeShape
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    } else {
                        Modifier
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scaleX = this.size.width / 512f
                val scaleY = this.size.height / 512f
                val glyphScale = if (showContainer) 0.98f else 1.36f
                withTransform({
                    scale(scaleX = scaleX, scaleY = scaleY, pivot = Offset.Zero)
                    translate(left = 256f, top = 256f)
                    scale(scaleX = glyphScale, scaleY = glyphScale, pivot = Offset.Zero)
                    translate(left = -250.6f, top = -256f)
                }) {
                    drawPath(
                        path = parsedPath,
                        color = resolvedFgColor
                    )
                }
            }
        }
    }
}

/**
 * Synchronizes the system-wide launcher icon alias when the user switches between
 * Device Theme, App Accent, Light Frost, or Midnight Dark styles.
 */
object SystemLauncherLogoHelper {
    private const val ALIAS_SYSTEM = "com.kclab.kcplayer.MainActivity"
    private const val ALIAS_LIGHT = "com.kclab.kcplayer.MainActivityLightLogo"
    private const val ALIAS_DARK = "com.kclab.kcplayer.MainActivityDarkLogo"
    private const val ALIAS_ACCENT = "com.kclab.kcplayer.MainActivityAccentLogo"

    fun syncSystemLauncherLogo(context: Context, themeMode: ThemeMode) {
        val style = when (themeMode) {
            ThemeMode.SYSTEM -> AppLogoStyle.SYSTEM_THEME
            ThemeMode.LIGHT -> AppLogoStyle.LIGHT_CIRCLE
            ThemeMode.DARK -> AppLogoStyle.DARK_CIRCLE
        }
        syncLauncherIcon(context, style, themeMode)
    }

    fun syncLauncherIcon(context: Context, logoStyle: AppLogoStyle, themeMode: ThemeMode = ThemeMode.SYSTEM) {
        try {
            val pm = context.packageManager
            val pkg = context.packageName
            val targetAlias = when (logoStyle) {
                AppLogoStyle.SYSTEM_THEME -> ALIAS_SYSTEM
                AppLogoStyle.LIGHT_CIRCLE -> ALIAS_LIGHT
                AppLogoStyle.DARK_CIRCLE -> ALIAS_DARK
                AppLogoStyle.APP_ACCENT, AppLogoStyle.MINIMAL_OUTLINE -> ALIAS_ACCENT
            }
            val allAliases = listOf(ALIAS_SYSTEM, ALIAS_LIGHT, ALIAS_DARK, ALIAS_ACCENT)
            val probeComp = ComponentName(pkg, ALIAS_LIGHT)
            try {
                val disabledFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    PackageManager.MATCH_DISABLED_COMPONENTS
                } else {
                    @Suppress("DEPRECATION")
                    PackageManager.GET_DISABLED_COMPONENTS
                }
                pm.getActivityInfo(probeComp, disabledFlag)
            } catch (_: Exception) {
                return
            }

            allAliases.forEach { aliasName ->
                val comp = ComponentName(pkg, aliasName)
                val desiredState = if (aliasName == targetAlias) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                val currentState = pm.getComponentEnabledSetting(comp)
                val isCurrentlyEnabled = currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                    (currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && aliasName == ALIAS_SYSTEM)
                if ((desiredState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) != isCurrentlyEnabled) {
                    pm.setComponentEnabledSetting(
                        comp,
                        desiredState,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        } catch (_: Exception) {
            // Safe no-op if launcher restricts component state changes
        }
    }
}
