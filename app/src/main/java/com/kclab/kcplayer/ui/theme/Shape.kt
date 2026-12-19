package com.kclab.kcplayer.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * Centralized Material 3 Shapes for KC Player:
 * - small      = 12.dp (video thumbnails & compact media frames)
 * - medium     = 20.dp (cards, tiles, standalone option rows, theme previews)
 * - large      = 28.dp (dialogs, alert dialogs, outer corners of grouped rows)
 * - extraLarge = 36.dp (bottom sheets & side sheets)
 */
val KCPlayerShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp)
)

/**
 * Single source of truth for semantic corner shapes across KC Player.
 */
object KCShapes {
    /** Video thumbnails in lists (12dp) */
    val Thumbnail = KCPlayerShapes.small

    /** Cards, quick-action tiles, sheet option rows, theme preview tiles (20dp) */
    val Card = KCPlayerShapes.medium

    /** Dialogs and alert dialogs (28dp) */
    val Dialog = KCPlayerShapes.large

    /** Portrait bottom sheets / modal sheets (top 36dp, bottom 0dp) */
    val BottomSheet = RoundedCornerShape(
        topStart = 36.dp,
        topEnd = 36.dp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )

    /** Landscape right-side modal sheets (left 36dp, right 0dp) */
    val SideSheet = RoundedCornerShape(
        topStart = 36.dp,
        bottomStart = 36.dp,
        topEnd = 0.dp,
        bottomEnd = 0.dp
    )

    /** Text fields and search inputs (16dp) */
    val TextField = RoundedCornerShape(16.dp)

    /** Popup menus and dropdown containers (16dp) */
    val Dropdown = RoundedCornerShape(16.dp)

    /** Buttons, chips, tags, drag handles, switch/progress tracks (pill 50%) */
    val Pill = CircleShape

    /** Circular elements / avatars (50%) */
    val Circle = CircleShape

    // -----------------------------------------------------------------
    // Stacked Grouped List Row Shapes (KC Player Settings aesthetic)
    // 3dp gap between rows, no dividers:
    // - First row: top 28dp, bottom 6dp
    // - Middle rows: all 6dp
    // - Last row: top 6dp, bottom 28dp
    // - Single-row group: all 28dp
    // -----------------------------------------------------------------
    val GroupFirst = RoundedCornerShape(
        topStart = 28.dp,
        topEnd = 28.dp,
        bottomStart = 6.dp,
        bottomEnd = 6.dp
    )

    val GroupMiddle = RoundedCornerShape(6.dp)

    val GroupLast = RoundedCornerShape(
        topStart = 6.dp,
        topEnd = 6.dp,
        bottomStart = 28.dp,
        bottomEnd = 28.dp
    )

    val GroupSingle = RoundedCornerShape(28.dp)

    fun groupedRowShape(index: Int, count: Int): RoundedCornerShape = when {
        count <= 1 -> GroupSingle
        index == 0 -> GroupFirst
        index >= count - 1 -> GroupLast
        else -> GroupMiddle
    }
}
