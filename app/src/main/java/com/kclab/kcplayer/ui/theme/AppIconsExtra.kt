package com.kclab.kcplayer.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Refined rounded stroke weight (lightly reduced for clean crisp legibility)
internal const val ICONSAX_STROKE_WIDTH = 1.95f

internal fun iconsaxStroke(name: String, vararg paths: String): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    paths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = SolidColor(Color.White),
            strokeLineWidth = ICONSAX_STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    return builder.build()
}

internal fun iconsaxFill(
    name: String,
    vararg paths: String,
    evenOdd: Boolean = false
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    paths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            pathFillType = if (evenOdd) PathFillType.EvenOdd else PathFillType.NonZero,
            fill = SolidColor(Color.White)
        )
    }
    return builder.build()
}

internal fun iconsaxMixed(
    name: String,
    strokePaths: List<String> = emptyList(),
    fillPaths: List<String> = emptyList()
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    )
    strokePaths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            stroke = SolidColor(Color.White),
            strokeLineWidth = ICONSAX_STROKE_WIDTH,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        )
    }
    fillPaths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = SolidColor(Color.White)
        )
    }
    return builder.build()
}

/**
 * Secondary Iconsax squircle & organic rounded icon definitions referenced by [AppIcons].
 */
internal object AppIconsExtra {

    // Favorites, Editing, Media & Actions
    val Favorite: ImageVector by lazy {
        iconsaxFill(
            "iconsax_heart_fill",
            "M16.44,3.1 C14.63,3.1 13.01,3.98 12,5.33 C10.99,3.98 9.37,3.1 7.56,3.1 C4.49,3.1 2,5.6 2,8.69 C2,9.88 2.19,10.98 2.52,12 C4.1,17 8.97,19.99 11.38,20.81 C11.72,20.93 12.28,20.93 12.62,20.81 C15.03,19.99 19.9,17 21.48,12 C21.81,10.98 22,9.88 22,8.69 C22,5.6 19.51,3.1 16.44,3.1 Z"
        )
    }
    val FavoriteBorder: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_heart",
            "M12.62,20.81 C12.28,20.93 11.72,20.93 11.38,20.81 C8.48,19.82 2,15.69 2,8.69 C2,5.6 4.49,3.1 7.56,3.1 C9.38,3.1 10.99,3.98 12,5.34 C13.01,3.98 14.63,3.1 16.44,3.1 C19.51,3.1 22,5.6 22,8.69 C22,15.69 15.52,19.82 12.62,20.81 Z"
        )
    }
    val Lyrics: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_lyrics",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M7.5,8.5 H16.5",
            "M7.5,12.5 H14.5",
            "M7.5,16.5 H11.5"
        )
    }
    val Edit: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_edit",
            "M13.26,3.6 L5.05,12.29 C4.74,12.62 4.44,13.27 4.38,13.72 L4.01,16.96 C3.88,18.13 4.72,18.93 5.88,18.73 L9.1,18.18 C9.55,18.1 10.18,17.77 10.49,17.43 L18.7,8.74 C20.12,7.24 20.76,5.53 18.55,3.44 C16.35,1.37 14.68,2.1 13.26,3.6 Z",
            "M3,22 H21"
        )
    }
    val Close: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_close",
            "M6,6 L18,18",
            "M18,6 L6,18"
        )
    }
    val MusicNote: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_music_note",
            "M8.5,21 A3.5,3.5 0 1,0 8.5,14 A3.5,3.5 0 1,0 8.5,21 Z",
            "M12,17.5 V5.2 C12,3.6 13.1,2.65 14.65,3.15 L18.55,4.45 C19.55,4.78 20.2,5.68 20.2,6.75 V8.6 C20.2,9.9 19.2,10.65 17.95,10.22 L12,8.25"
        )
    }
    val Album: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_disc",
            "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z",
            "M12,15 A3,3 0 1,0 12,9 A3,3 0 1,0 12,15 Z"
        )
    }
    val VolumeUp: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_volume_high",
            "M2.5,10 V14 C2.5,16 3.5,17 5.5,17 H6.93 C7.3,17 7.67,17.11 7.99,17.3 L10.91,19.13 C13.43,20.71 15.5,19.56 15.5,16.59 V7.41 C15.5,4.43 13.43,3.29 10.91,4.87 L7.99,6.7 C7.67,6.89 7.3,7 6.93,7 H5.5 C3.5,7 2.5,8 2.5,10 Z",
            "M18.5,8.2 C20.2,10.45 20.2,13.55 18.5,15.8",
            "M20.7,6 C22.5,9.5 22.5,14.5 20.7,18"
        )
    }
    val VolumeOff: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_volume_slash",
            "M15,8.37 V7.41 C15,4.43 12.93,3.29 10.41,4.87 L7.49,6.7 C7.17,6.89 6.8,7 6.43,7 H5 C3,7 2,8 2,10 V14 C2,16 3,17 5,17 H7",
            "M10.41,19.13 C12.93,20.71 15,19.56 15,16.59 V13",
            "M21.5,2.5 L2.5,21.5"
        )
    }
    val Add: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_add",
            "M6,12 H18",
            "M12,18 V6"
        )
    }
    val AllInclusive: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_loop_ab",
            "M16.5,8 C18.99,8 21,9.79 21,12 C21,14.21 18.99,16 16.5,16 C14.4,16 13.1,14.3 12,12 C10.9,9.7 9.6,8 7.5,8 C5.01,8 3,9.79 3,12 C3,14.21 5.01,16 7.5,16 C9.6,16 10.9,14.3 12,12 C13.1,9.7 14.4,8 16.5,8 Z"
        )
    }
    val Analytics: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_chart_square",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M7.5,16.5 V12.5",
            "M12,16.5 V7.5",
            "M16.5,16.5 V10.5"
        )
    }
    val AutoAwesome: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_magic_star",
            "M11.5,3 L13.4,8.6 L19,10.5 L13.4,12.4 L11.5,18 L9.6,12.4 L4,10.5 L9.6,8.6 Z",
            "M18.5,16 V21",
            "M16,18.5 H21"
        )
    }
    val Bluetooth: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_bluetooth",
            "M6.5,7.5 L17.5,16.5 L12,21 V3 L17.5,7.5 L6.5,16.5"
        )
    }
    val BookmarkAdd: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_bookmark",
            "M5,6.2 C5,3.8 6.4,2.5 8.8,2.5 H15.2 C17.6,2.5 19,3.8 19,6.2 V19.6 C19,21.2 17.7,21.9 16.3,21 L12.7,18.7 C12.25,18.42 11.75,18.42 11.3,18.7 L7.7,21 C6.3,21.9 5,21.2 5,19.6 Z"
        )
    }
    val BrightnessMedium: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_sun",
            "M12,16.2 A4.2,4.2 0 1,0 12,7.8 A4.2,4.2 0 1,0 12,16.2 Z",
            "M12,2.5 V4.2",
            "M12,19.8 V21.5",
            "M2.5,12 H4.2",
            "M19.8,12 H21.5",
            "M5.3,5.3 L6.5,6.5",
            "M17.5,17.5 L18.7,18.7",
            "M18.7,5.3 L17.5,6.5",
            "M6.5,17.5 L5.3,18.7"
        )
    }
    val CameraAlt: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_camera",
            "M6.76,21.5 H17.24 C20,21.5 21.1,19.81 21.23,17.75 L21.75,9.99 C21.89,7.83 20.17,6 18,6 C17.39,6 16.83,5.65 16.55,5.11 L15.83,3.66 C15.37,2.75 14.17,2 13.15,2 H10.86 C9.83,2 8.63,2.75 8.17,3.66 L7.45,5.11 C7.17,5.65 6.61,6 6,6 C3.83,6 2.11,7.83 2.25,9.99 L2.77,17.75 C2.89,19.81 4,21.5 6.76,21.5 Z",
            "M12,16.8 A3.3,3.3 0 1,0 12,10.2 A3.3,3.3 0 1,0 12,16.8 Z"
        )
    }
    val Cast: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_cast",
            "M2.5,9.5 V8 C2.5,4.8 4.3,3 7.5,3 H16.5 C19.7,3 21.5,4.8 21.5,8 V16 C21.5,19.2 19.7,21 16.5,21 H14.5",
            "M2.5,13.5 C6.64,13.5 10,16.86 10,21",
            "M2.5,17 C4.71,17 6.5,18.79 6.5,21",
            "M2.8,20.8 H2.82"
        )
    }
    val Chat: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_message",
            "M8.5,19 H8 C4,19 2,18 2,13 V8 C2,4 4,2 8,2 H16 C20,2 22,4 22,8 V13 C22,17 20,19 16,19 H15.5 C15.19,19 14.89,19.15 14.7,19.4 L13.2,21.4 C12.54,22.28 11.46,22.28 10.8,21.4 L9.3,19.4 C9.14,19.18 8.77,19 8.5,19 Z",
            "M7.5,10.5 H16.5"
        )
    }
    val Check: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_check",
            "M4.5,12.5 L9.5,17.5 L19.5,6.5"
        )
    }
    val CheckCircle: ImageVector by lazy {
        iconsaxFill(
            "iconsax_tick_circle_fill",
            "M12,2 C6.49,2 2,6.49 2,12 C2,17.51 6.49,22 12,22 C17.51,22 22,17.51 22,12 C22,6.49 17.51,2 12,2 Z M16.78,9.7 L11.11,15.37 C10.97,15.51 10.78,15.59 10.58,15.59 C10.38,15.59 10.19,15.51 10.05,15.37 L7.22,12.54 C6.93,12.25 6.93,11.77 7.22,11.48 C7.51,11.19 7.99,11.19 8.28,11.48 L10.58,13.78 L15.72,8.64 C16.01,8.35 16.49,8.35 16.78,8.64 C17.07,8.93 17.07,9.4 16.78,9.7 Z",
            evenOdd = true
        )
    }
    val CheckCircleRegular: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_tick_circle",
            "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z",
            "M7.8,12.2 L10.6,15 L16.2,9.2"
        )
    }
    val RadioButtonUnchecked: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_circle",
            "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z"
        )
    }
    val Palette: ImageVector by lazy {
        iconsaxMixed(
            "iconsax_palette",
            strokePaths = listOf(
                "M12,2.5 C6.75,2.5 2.5,6.75 2.5,12 C2.5,17.25 6.75,21.5 12,21.5 C13.4,21.5 14.4,20.5 14.4,19.2 C14.4,18.6 14.18,18.08 13.84,17.68 C13.52,17.3 13.34,16.82 13.34,16.3 C13.34,15.05 14.35,14.05 15.6,14.05 H17.4 C19.94,14.05 21.5,12.2 21.5,9.8 C21.5,5.6 17.2,2.5 12,2.5 Z"
            ),
            fillPaths = listOf(
                "M7.5,11.5 A1.35,1.35 0 1,0 7.5,8.8 A1.35,1.35 0 1,0 7.5,11.5 Z",
                "M11.2,8.4 A1.35,1.35 0 1,0 11.2,5.7 A1.35,1.35 0 1,0 11.2,8.4 Z",
                "M15.8,9.4 A1.35,1.35 0 1,0 15.8,6.7 A1.35,1.35 0 1,0 15.8,9.4 Z"
            )
        )
    }
    val ContentCopy: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_copy",
            "M16,12.9 V17.1 C16,20.6 14.6,22 11.1,22 H6.9 C3.4,22 2,20.6 2,17.1 V12.9 C2,9.4 3.4,8 6.9,8 H11.1 C14.6,8 16,9.4 16,12.9 Z",
            "M22,6.9 V11.1 C22,14.6 20.6,16 17.1,16 H16 V12.9 C16,9.4 14.6,8 11.1,8 H8 V6.9 C8,3.4 9.4,2 12.9,2 H17.1 C20.6,2 22,3.4 22,6.9 Z"
        )
    }
    val ContentCut: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_scissor",
            "M6,10 A3,3 0 1,0 6,4 A3,3 0 1,0 6,10 Z",
            "M6,20 A3,3 0 1,0 6,14 A3,3 0 1,0 6,20 Z",
            "M8.5,8.5 L20,18",
            "M8.5,15.5 L20,6"
        )
    }
    val ContentPaste: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_clipboard",
            "M10,6 H14 C15.8,6 16,5.1 16,4 C16,2.2 15.1,2 14,2 H10 C8.9,2 8,2.2 8,4 C8,5.1 8.2,6 10,6 Z",
            "M16,4.02 C19.33,4.2 21,5.43 21,10 V16 C21,20 20,22 15,22 H9 C4,22 3,20 3,16 V10 C3,5.44 4.67,4.2 8,4.02"
        )
    }
    val Delete: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_trash",
            "M20.5,6 C17.3,5.68 14.08,5.52 10.87,5.52 C8.97,5.52 7.07,5.62 5.17,5.81 L3.5,6",
            "M8.5,5 L8.72,3.7 C8.88,2.75 9,2.2 10.69,2.2 H13.31 C15,2.2 15.13,2.78 15.28,3.71 L15.5,5",
            "M18.6,9.2 L17.95,19.1 C17.84,20.64 17.75,21.8 15.05,21.8 H8.95 C6.25,21.8 6.16,20.64 6.05,19.1 L5.4,9.2",
            "M10.3,16.5 H13.7",
            "M9.5,12.5 H14.5"
        )
    }
    val Email: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_sms",
            "M7,20.5 H17 C20,20.5 22,19 22,15.5 V8.5 C22,5 20,3.5 17,3.5 H7 C4,3.5 2,5 2,8.5 V15.5 C2,19 4,20.5 7,20.5 Z",
            "M17,9 L13.87,11.5 C12.84,12.32 11.15,12.32 10.12,11.5 L7,9"
        )
    }
    val Info: ImageVector by lazy {
        iconsaxMixed(
            "iconsax_info_circle",
            strokePaths = listOf(
                "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z",
                "M12,11.5 V16.2"
            ),
            fillPaths = listOf(
                "M12,9.2 A1.35,1.35 0 1,0 12,6.5 A1.35,1.35 0 1,0 12,9.2 Z"
            )
        )
    }
    val Warning: ImageVector by lazy {
        iconsaxMixed(
            "iconsax_danger",
            strokePaths = listOf(
                "M12,9 V13.8",
                "M12,21.2 H5.94 C2.47,21.2 1.02,18.72 2.7,15.69 L5.82,10.07 L8.76,4.79 C10.54,1.59 13.46,1.59 15.24,4.79 L18.18,10.08 L21.3,15.7 C22.98,18.73 21.52,21.2 18.06,21.2 H12 Z"
            ),
            fillPaths = listOf(
                "M12,18.4 A1.35,1.35 0 1,0 12,15.7 A1.35,1.35 0 1,0 12,18.4 Z"
            )
        )
    }
    val History: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_clock",
            "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z",
            "M15.4,14.8 L12.3,12.9 C11.75,12.58 11.4,12 11.4,11.36 V7.5"
        )
    }
    val Key: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_key",
            "M8.5,19.5 A5.5,5.5 0 1,0 8.5,8.5 A5.5,5.5 0 1,0 8.5,19.5 Z",
            "M12.6,10.2 L19.8,3",
            "M17.2,5.6 L20.2,8.6",
            "M14.8,8 L17.4,10.6"
        )
    }
    val Language: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_global",
            "M12,21.5 A9.5,9.5 0 1,0 12,2.5 A9.5,9.5 0 1,0 12,21.5 Z",
            "M3,12 H21",
            "M12,2.5 C14.6,5.2 16,8.5 16,12 C16,15.5 14.6,18.8 12,21.5 C9.4,18.8 8,15.5 8,12 C8,8.5 9.4,5.2 12,2.5 Z"
        )
    }
    val Memory: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_cpu",
            "M9.6,19.5 H14.4 C18.2,19.5 19.5,18.2 19.5,14.4 V9.6 C19.5,5.8 18.2,4.5 14.4,4.5 H9.6 C5.8,4.5 4.5,5.8 4.5,9.6 V14.4 C4.5,18.2 5.8,19.5 9.6,19.5 Z",
            "M10.5,15 H13.5 C14.6,15 15,14.6 15,13.5 V10.5 C15,9.4 14.6,9 13.5,9 H10.5 C9.4,9 9,9.4 9,10.5 V13.5 C9,14.6 9.4,15 10.5,15 Z",
            "M9,2.2 V4.5",
            "M15,2.2 V4.5",
            "M9,19.5 V21.8",
            "M15,19.5 V21.8",
            "M2.2,9 H4.5",
            "M2.2,15 H4.5",
            "M19.5,9 H21.8",
            "M19.5,15 H21.8"
        )
    }
    val FilmStrip: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_video_vertical",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M6.8,2.5 V21.5",
            "M17.2,2.5 V21.5",
            "M2.5,12 H21.5",
            "M2.5,7.2 H6.8",
            "M2.5,16.8 H6.8",
            "M17.2,7.2 H21.5",
            "M17.2,16.8 H21.5"
        )
    }
    val Person: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_user",
            "M12,11.5 A4.5,4.5 0 1,0 12,2.5 A4.5,4.5 0 1,0 12,11.5 Z",
            "M4,21.5 C4,17.8 7.58,15.2 12,15.2 C16.42,15.2 20,17.8 20,21.5"
        )
    }
    val PhoneAndroid: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_mobile",
            "M10,22 H14 C17.5,22 19,20.5 19,17 V7 C19,3.5 17.5,2 14,2 H10 C6.5,2 5,3.5 5,7 V17 C5,20.5 6.5,22 10,22 Z",
            "M10.5,5.5 H13.5",
            "M11.5,18.2 H12.5"
        )
    }
    val QrCode: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_scan_qr",
            "M5.5,10 H8.5 C9.6,10 10,9.6 10,8.5 V5.5 C10,4.4 9.6,4 8.5,4 H5.5 C4.4,4 4,4.4 4,5.5 V8.5 C4,9.6 4.4,10 5.5,10 Z",
            "M15.5,10 H18.5 C19.6,10 20,9.6 20,8.5 V5.5 C20,4.4 19.6,4 18.5,4 H15.5 C14.4,4 14,4.4 14,5.5 V8.5 C14,9.6 14.4,10 15.5,10 Z",
            "M5.5,20 H8.5 C9.6,20 10,19.6 10,18.5 V15.5 C10,14.4 9.6,14 8.5,14 H5.5 C4.4,14 4,14.4 4,15.5 V18.5 C4,19.6 4.4,20 5.5,20 Z",
            "M14.5,14.5 H17 V17",
            "M20,14.5 V18.5 C20,19.6 19.6,20 18.5,20 H14.5"
        )
    }
    val Save: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_save",
            "M9,22 H15 C20,22 22,20 22,15 V9.5 C22,8.1 21.5,7 20.5,6 L18,3.5 C17,2.5 15.9,2 14.5,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M7.5,2.5 V7.2 C7.5,8.2 8.2,8.8 9.2,8.8 H14.2 C15.2,8.8 15.8,8.2 15.8,7.2 V2.5",
            "M7.5,21.5 V15.6 C7.5,14.4 8.3,13.6 9.5,13.6 H14.5 C15.7,13.6 16.5,14.4 16.5,15.6 V21.5"
        )
    }
    val Security: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_shield_tick",
            "M10.49,2.23 L5.5,4.11 C4.35,4.54 3.41,5.9 3.41,7.12 V14.55 C3.41,15.73 4.19,17.28 5.14,17.99 L9.44,21.2 C10.85,22.26 13.17,22.26 14.58,21.2 L18.88,17.99 C19.83,17.28 20.61,15.73 20.61,14.55 V7.12 C20.61,5.89 19.67,4.53 18.52,4.1 L13.53,2.23 C12.68,1.92 11.32,1.92 10.49,2.23 Z",
            "M9.05,11.87 L10.95,13.77 L15.25,9.47"
        )
    }
    val Storage: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_driver",
            "M6,10 H18 C20.4,10 21.5,9 21.5,6.8 V5.7 C21.5,3.5 20.4,2.5 18,2.5 H6 C3.6,2.5 2.5,3.5 2.5,5.7 V6.8 C2.5,9 3.6,10 6,10 Z",
            "M6,21.5 H18 C20.4,21.5 21.5,20.5 21.5,18.3 V17.2 C21.5,15 20.4,14 18,14 H6 C3.6,14 2.5,15 2.5,17.2 V18.3 C2.5,20.5 3.6,21.5 6,21.5 Z",
            "M6.5,6.25 H9.5",
            "M6.5,17.75 H9.5",
            "M16.8,6.25 H17.5",
            "M16.8,17.75 H17.5"
        )
    }
    val SwapVert: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_arrow_swap_vertical",
            "M8.5,4 V20",
            "M4.5,8 L8.5,4 L12.5,8",
            "M15.5,20 V4",
            "M11.5,16 L15.5,20 L19.5,16"
        )
    }
    val Visibility: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_eye",
            "M12,15.3 A3.3,3.3 0 1,0 12,8.7 A3.3,3.3 0 1,0 12,15.3 Z",
            "M12,20 C15.53,20 18.82,17.92 21.11,14.32 C22.01,12.91 22.01,11.08 21.11,9.67 C18.82,6.07 15.53,4 12,4 C8.47,4 5.18,6.07 2.89,9.67 C1.99,11.08 1.99,12.91 2.89,14.32 C5.18,17.92 8.47,20 12,20 Z"
        )
    }
    val VisibilityOff: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_eye_slash",
            "M14.53,9.47 L9.47,14.53 C8.82,13.88 8.42,12.99 8.42,12 C8.42,10.02 10.02,8.42 12,8.42 C12.99,8.42 13.88,8.82 14.53,9.47 Z",
            "M17.82,5.77 C16.07,4.45 14.07,3.73 12,3.73 C8.47,3.73 5.18,5.81 2.89,9.41 C1.99,10.82 1.99,12.65 2.89,14.06 C3.68,15.3 4.6,16.37 5.6,17.23",
            "M9.5,19.6 C10.3,19.86 11.14,20 12,20 C15.53,20 18.82,17.92 21.11,14.32 C22.01,12.91 22.01,11.08 21.11,9.67 C20.78,9.15 20.42,8.66 20.05,8.2",
            "M21.5,2.5 L2.5,21.5"
        )
    }
    val Wifi: ImageVector by lazy {
        iconsaxMixed(
            "iconsax_wifi",
            strokePaths = listOf(
                "M2.8,9 C8.2,4.4 15.8,4.4 21.2,9",
                "M5.8,12.8 C9.5,9.7 14.5,9.7 18.2,12.8",
                "M8.9,16.4 C10.8,14.8 13.2,14.8 15.1,16.4"
            ),
            fillPaths = listOf(
                "M12,21.2 A1.5,1.5 0 1,0 12,18.2 A1.5,1.5 0 1,0 12,21.2 Z"
            )
        )
    }
    val FlipVertical: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_mirror",
            "M12,3 V21",
            "M8,6.5 L3.5,17.5 H8 V6.5 Z",
            "M16,6.5 L20.5,17.5 H16 V6.5 Z"
        )
    }
    val Mic: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_microphone",
            "M12,15.2 C14.21,15.2 16,13.41 16,11.2 V6.5 C16,4.29 14.21,2.5 12,2.5 C9.79,2.5 8,4.29 8,6.5 V11.2 C8,13.41 9.79,15.2 12,15.2 Z",
            "M4.5,10.5 V11.2 C4.5,15.34 7.86,18.7 12,18.7 C16.14,18.7 19.5,15.34 19.5,11.2 V10.5",
            "M12,18.7 V21.8"
        )
    }
    val MicOff: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_microphone_slash",
            "M16,6.5 C16,4.29 14.21,2.5 12,2.5 C9.79,2.5 8,4.29 8,6.5 V11.2",
            "M15.6,12.8 C14.95,14.25 13.59,15.2 12,15.2",
            "M4.5,10.5 V11.2 C4.5,12.8 5,14.28 5.85,15.5",
            "M9.4,18.25 C10.22,18.54 11.09,18.7 12,18.7 C16.14,18.7 19.5,15.34 19.5,11.2 V10.5",
            "M12,18.7 V21.8",
            "M21.5,2.5 L2.5,21.5"
        )
    }
}
