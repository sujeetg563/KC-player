package com.kclab.kcplayer.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kclab.kcplayer.data.model.ThemeMode
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCDarkBg
import com.kclab.kcplayer.ui.theme.KCDarkSurface
import com.kclab.kcplayer.ui.theme.KCDarkText
import com.kclab.kcplayer.ui.theme.KCLightBg
import com.kclab.kcplayer.ui.theme.KCLightSurface
import com.kclab.kcplayer.ui.theme.KCLightText
import androidx.compose.foundation.BorderStroke
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCSpacing
import com.kclab.kcplayer.ui.theme.KCTheme
import com.kclab.kcplayer.ui.theme.PlusJakartaSansFontFamily
import com.kclab.kcplayer.ui.theme.kcResponsiveIconSize

/**
 * Section label positioned above a grouped list, outside the row cards.
 * Medium weight, muted beige-gray color, 16dp start padding, 24dp top margin.
 */
@Composable
fun KCSectionLabel(
    title: String,
    modifier: Modifier = Modifier,
    topPadding: Dp = KCSpacing.Xl,
    startPadding: Dp = KCSpacing.Lg
) {
    val colors = KCTheme.colors
    Text(
        text = title,
        color = colors.muted,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 18.sp,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = startPadding,
                end = KCSpacing.Lg,
                top = topPadding,
                bottom = KCSpacing.Sm
            )
    )
}

/**
 * Container for stacked rows in one settings/menu group:
 * 3dp gap between rows and no dividers.
 */
@Composable
fun KCGroupedColumn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KCSpacing.GroupRowGap)
    ) {
        content()
    }
}

/**
 * Standard grouped Settings / Menu Row:
 * - Surface #1F1F1F (dark) / #FFFFFF (light), clipped to grouped shape (28dp outer / 6dp inner)
 * - Icon at left (24dp phone / 28dp tablet, NO background, primary text tint)
 * - Bold title + optional Regular muted subtitle (wraps cleanly at large font scales)
 * - Min height 56dp, 16dp horizontal padding
 */
@Composable
fun KCSettingRow(
    title: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    subtitle: String = "",
    trailingText: String? = null,
    showChevron: Boolean = false,
    isSelected: Boolean = false,
    iconTint: Color? = null,
    shape: Shape = KCShapes.GroupSingle,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null
) {
    val colors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current
    val resolvedIconTint = iconTint ?: if (isSelected) colors.accent else colors.text

    Surface(
        shape = shape,
        color = colors.card,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = 0.75.dp,
            color = colors.border.copy(alpha = if (colors.isLight) 0.65f else 0.42f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    }
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KCSpacing.MinRowHeight)
                .padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = resolvedIconTint,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(KCSpacing.Lg))
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    color = if (isSelected) colors.accent else colors.text,
                    fontFamily = PlusJakartaSansFontFamily,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }
            }

            if (!trailingText.isNullOrBlank()) {
                Spacer(modifier = Modifier.width(KCSpacing.Md))
                Text(
                    text = trailingText,
                    color = colors.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (trailing != null) {
                Spacer(modifier = Modifier.width(KCSpacing.Md))
                trailing()
            } else if (showChevron) {
                Spacer(modifier = Modifier.width(KCSpacing.Sm))
                Icon(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    tint = colors.muted.copy(alpha = 0.72f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Grouped Toggle Row with pill blue-on / gray-off switch on the right.
 */
@Composable
fun KCToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    icon: ImageVector? = null,
    shape: Shape = KCShapes.GroupSingle,
    enabled: Boolean = true
) {
    val colors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current

    Surface(
        shape = shape,
        color = colors.card,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(
            width = 0.75.dp,
            color = colors.border.copy(alpha = if (colors.isLight) 0.65f else 0.42f)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onCheckedChange(!checked)
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KCSpacing.MinRowHeight)
                .padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (checked) colors.accent else colors.text,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(KCSpacing.Lg))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = KCSpacing.Md),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 22.sp
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(KCSpacing.Xs))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }
            }

            IosSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled
            )
        }
    }
}

/**
 * Grouped Radio selection row (min height 56dp, 16dp horizontal padding, Bold title).
 */
@Composable
fun KCRadioRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    icon: ImageVector? = null,
    shape: Shape = KCShapes.GroupSingle
) {
    val colors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current

    Surface(
        shape = shape,
        color = colors.card,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KCSpacing.MinRowHeight)
                .padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = if (selected) colors.accent else colors.text,
                    modifier = Modifier.size(iconSize)
                )
                Spacer(modifier = Modifier.width(KCSpacing.Lg))
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = KCSpacing.Md)
            ) {
                Text(
                    text = title,
                    color = if (selected) colors.accent else colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 22.sp
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(KCSpacing.Xs))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }
            }
            KCRadioToggle(selected = selected)
        }
    }
}

/**
 * KC Player-style Theme Picker with 3 equal visual preview tiles: Light, Dark, System.
 * - 20dp corner radius
 * - Selected tile has a 2dp blue (#2F6FDB) outline and a blue Bold label.
 */
@Composable
fun KCThemePicker(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = KCTheme.colors
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KCSpacing.Md)
    ) {
        ThemeMode.entries.forEach { mode ->
            val isSelected = selectedMode == mode
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(KCShapes.Card)
                    .clickable {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectMode(mode)
                    }
                    .testTag("theme_segment_${mode.key}"),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(76.dp)
                        .clip(KCShapes.Card)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.accent else colors.border,
                            shape = KCShapes.Card
                        )
                ) {
                    when (mode) {
                        ThemeMode.LIGHT -> ThemePreviewMiniCanvas(
                            bg = KCLightBg,
                            card = KCLightSurface,
                            linePrimary = KCLightText,
                            accent = colors.accent,
                            modifier = Modifier.fillMaxSize()
                        )
                        ThemeMode.DARK -> ThemePreviewMiniCanvas(
                            bg = KCDarkBg,
                            card = KCDarkSurface,
                            linePrimary = KCDarkText,
                            accent = colors.accent,
                            modifier = Modifier.fillMaxSize()
                        )
                        ThemeMode.SYSTEM -> {
                            Row(modifier = Modifier.fillMaxSize()) {
                                ThemePreviewMiniCanvas(
                                    bg = KCLightBg,
                                    card = KCLightSurface,
                                    linePrimary = KCLightText,
                                    accent = colors.accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                                ThemePreviewMiniCanvas(
                                    bg = KCDarkBg,
                                    card = KCDarkSurface,
                                    linePrimary = KCDarkText,
                                    accent = colors.accent,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(KCSpacing.Sm))

                Text(
                    text = mode.label,
                    color = if (isSelected) colors.accent else colors.muted,
                    fontSize = 13.5.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ThemePreviewMiniCanvas(
    bg: Color,
    card: Color,
    linePrimary: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .background(bg)
            .padding(KCSpacing.Sm),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(0.55f)
                .height(6.dp)
                .clip(KCShapes.Pill)
                .background(linePrimary.copy(alpha = 0.72f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(card)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.52f)
                        .height(5.dp)
                        .clip(KCShapes.Pill)
                        .background(linePrimary.copy(alpha = 0.45f))
                )
                Box(
                    modifier = Modifier
                        .size(width = 12.dp, height = 7.dp)
                        .clip(KCShapes.Pill)
                        .background(accent)
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(card)
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.65f)
                    .height(4.dp)
                    .clip(KCShapes.Pill)
                    .background(linePrimary.copy(alpha = 0.30f))
            )
        }
    }
}

/**
 * Bottom sheet header:
 * Centered Bold title with optional muted subtitle (dismissed via swipe-down or scrim tap).
 */
@Composable
fun KCSheetHeader(
    title: String,
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier,
    subtitle: String? = null
) {
    val colors = KCTheme.colors

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 34.dp)
            .padding(horizontal = KCSpacing.Lg, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    color = colors.muted,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Normal,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

data class KCQuickActionTileData(
    val label: String,
    val icon: ImageVector,
    val isSelected: Boolean = false,
    val isDestructive: Boolean = false,
    val enabled: Boolean = true,
    val onClick: () -> Unit
)

/**
 * Three equal quick-action tiles at the top of a bottom sheet (KC Player "Add to chat" style):
 * 20dp radius, surface #1F1F1F, icon (no background) centered above Bold label.
 */
@Composable
fun KCQuickActionTilesRow(
    tiles: List<KCQuickActionTileData>,
    modifier: Modifier = Modifier
) {
    val colors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(KCSpacing.Md)
    ) {
        tiles.forEach { tile ->
            val contentTint = when {
                !tile.enabled -> colors.muted.copy(alpha = 0.45f)
                tile.isDestructive -> colors.iosRed
                tile.isSelected -> colors.accent
                else -> colors.text
            }
            Surface(
                shape = KCShapes.Card,
                color = colors.card,
                tonalElevation = 0.dp,
                shadowElevation = 0.dp,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 84.dp)
                    .clip(KCShapes.Card)
                    .clickable(enabled = tile.enabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        tile.onClick()
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = KCSpacing.Sm, vertical = KCSpacing.Lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = tile.label,
                        tint = contentTint,
                        modifier = Modifier.size(iconSize)
                    )
                    Spacer(modifier = Modifier.height(KCSpacing.Sm))
                    Text(
                        text = tile.label,
                        color = contentTint,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * Full-width option row inside bottom sheets:
 * 20dp radius, surface #1F1F1F, icon at left (no background), Bold title,
 * optional muted Regular subtitle, optional trailing control or selected checkmark.
 */
@Composable
fun KCSheetOptionRow(
    title: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    isSelected: Boolean = false,
    isDestructive: Boolean = false,
    enabled: Boolean = true,
    showChevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit
) {
    val colors = KCTheme.colors
    val iconSize = kcResponsiveIconSize()
    val haptic = LocalHapticFeedback.current
    val itemTint = when {
        !enabled -> colors.muted.copy(alpha = 0.45f)
        isDestructive -> colors.iosRed
        isSelected -> colors.accent
        else -> colors.text
    }

    Surface(
        shape = KCShapes.Card,
        color = colors.card,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(KCShapes.Card)
            .clickable(enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = KCSpacing.MinRowHeight)
                .padding(horizontal = KCSpacing.Lg, vertical = KCSpacing.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = itemTint,
                modifier = Modifier.size(iconSize)
            )
            Spacer(modifier = Modifier.width(KCSpacing.Lg))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = itemTint,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = 21.sp
                )
                if (subtitle.isNotBlank()) {
                    Spacer(modifier = Modifier.height(KCSpacing.Xs))
                    Text(
                        text = subtitle,
                        color = colors.muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Normal,
                        lineHeight = 18.sp
                    )
                }
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(KCSpacing.Md))
                trailing()
            } else if (isSelected) {
                Spacer(modifier = Modifier.width(KCSpacing.Sm))
                Icon(
                    imageVector = AppIcons.Check,
                    contentDescription = "Selected",
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
