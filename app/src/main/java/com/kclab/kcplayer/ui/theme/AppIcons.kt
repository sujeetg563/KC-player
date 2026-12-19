package com.kclab.kcplayer.ui.theme

import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Unified Iconsax Squircle & Organic Rounded Icon System.
 * Preserves the exact bold rounded stroke weight (2.4dp on 24dp viewport, equivalent to 26/256)
 * across all tabs, player controls, menus, and settings screens.
 */
object AppIcons {

    // Bottom Navigation Tabs (Iconsax Squircle Regular + Fill)
    val VideoTab: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_video_square",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M9.5,12 V10.52 C9.5,8.61 10.85,7.84 12.5,8.79 L13.78,9.53 L15.06,10.27 C16.71,11.22 16.71,12.78 15.06,13.73 L13.78,14.47 L12.5,15.21 C10.85,16.16 9.5,15.39 9.5,13.48 V12 Z"
        )
    }
    val VideoTabFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_video_square_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M15.06,13.73 L13.78,14.47 L12.5,15.21 C10.85,16.16 9.5,15.39 9.5,13.48 V10.52 C9.5,8.61 10.85,7.84 12.5,8.79 L13.78,9.53 L15.06,10.27 C16.71,11.22 16.71,12.78 15.06,13.73 Z",
            evenOdd = true
        )
    }
    val MusicTab: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_music",
            "M6.28,21.5 A2.8,2.8 0 1,0 6.28,15.9 A2.8,2.8 0 1,0 6.28,21.5 Z",
            "M17.72,19.2 A2.8,2.8 0 1,0 17.72,13.6 A2.8,2.8 0 1,0 17.72,19.2 Z",
            "M9.08,18.7 V6.9 C9.08,5.1 10.15,4.1 11.88,3.65 L17.95,2.15 C19.55,1.75 20.52,2.7 20.52,4.35 V16.4",
            "M9.08,9.8 L20.52,6.9"
        )
    }
    val MusicTabFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_music_fill",
            "M19.8,2.2 C19.2,1.75 18.4,1.62 17.55,1.84 L11.45,3.38 C9.45,3.88 8.2,5.15 8.2,7.25 V15.6 C7.62,15.28 6.95,15.1 6.25,15.1 C4.18,15.1 2.5,16.78 2.5,18.85 C2.5,20.92 4.18,22.6 6.25,22.6 C8.32,22.6 10,20.92 10,18.85 V10.7 L19.6,8.28 V13.3 C19.02,12.98 18.35,12.8 17.65,12.8 C15.58,12.8 13.9,14.48 13.9,16.55 C13.9,18.62 15.58,20.3 17.65,20.3 C19.72,20.3 21.4,18.62 21.4,16.55 V4.6 C21.4,3.45 20.75,2.7 19.8,2.2 Z"
        )
    }
    val Download: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_receive_square",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M9,11.5 L12,14.5 L15,11.5",
            "M12,14.5 V6.8",
            "M6.8,17.2 C10.1,18.3 13.9,18.3 17.2,17.2"
        )
    }
    val DownloadFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_receive_square_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M15.7,12.2 L12.7,15.2 C12.3,15.6 11.7,15.6 11.3,15.2 L8.3,12.2 C7.9,11.8 7.9,11.2 8.3,10.8 C8.7,10.4 9.3,10.4 9.7,10.8 L11,12.1 V6.8 C11,6.25 11.45,5.8 12,5.8 C12.55,5.8 13,6.25 13,6.8 V12.1 L14.3,10.8 C14.7,10.4 15.3,10.4 15.7,10.8 C16.1,11.2 16.1,11.8 15.7,12.2 Z M17.5,18.2 C14,19.35 10,19.35 6.5,18.2 C5.98,18.02 5.7,17.46 5.88,16.94 C6.06,16.42 6.62,16.14 7.14,16.32 C10.22,17.34 13.78,17.34 16.86,16.32 C17.38,16.14 17.94,16.42 18.12,16.94 C18.3,17.46 18.02,18.02 17.5,18.2 Z",
            evenOdd = true
        )
    }
    val ToolsTab: ImageVector by lazy {
        // Iconsax squircle toolbox / utility kit (bold rounded 2.4f stroke)
        iconsaxStroke(
            "iconsax_tools_tab",
            "M6.5,21 H17.5 C20.3,21 22,19.3 22,16.5 V11.5 C22,8.7 20.3,7 17.5,7 H6.5 C3.7,7 2,8.7 2,11.5 V16.5 C2,19.3 3.7,21 6.5,21 Z",
            "M8.5,7 V5.4 C8.5,3.8 9.6,3 11.2,3 H12.8 C14.4,3 15.5,3.8 15.5,5.4 V7",
            "M2.4,13 H9.2",
            "M14.8,13 H21.6",
            "M9.4,11.6 H14.6 V14.6 C14.6,15.2 14.1,15.6 13.5,15.6 H10.5 C9.9,15.6 9.4,15.2 9.4,14.6 Z"
        )
    }
    val ToolsTabFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_tools_tab_fill",
            "M15.5,7 V5.4 C15.5,3.7 14.3,2.5 12.6,2.5 H11.4 C9.7,2.5 8.5,3.7 8.5,5.4 V7 H6.5 C3.5,7 1.8,8.7 1.8,11.7 V16.5 C1.8,19.5 3.5,21.2 6.5,21.2 H17.5 C20.5,21.2 22.2,19.5 22.2,16.5 V11.7 C22.2,8.7 20.5,7 17.5,7 H15.5 Z M10.2,5.4 C10.2,4.6 10.6,4.2 11.4,4.2 H12.6 C13.4,4.2 13.8,4.6 13.8,5.4 V7 H10.2 V5.4 Z M9.2,12.2 H14.8 C15.3,12.2 15.7,12.6 15.7,13.1 V14.7 C15.7,15.5 15.1,16.1 14.3,16.1 H9.7 C8.9,16.1 8.3,15.5 8.3,14.7 V13.1 C8.3,12.6 8.7,12.2 9.2,12.2 Z",
            evenOdd = true
        )
    }
    val MediaEditor: ImageVector by lazy {
        // Iconsax squircle film-frame + edit trim bars for Video Editor
        iconsaxStroke(
            "iconsax_media_editor",
            "M8.5,21.5 H15.5 C20,21.5 21.8,19.7 21.8,15.2 V8.8 C21.8,4.3 20,2.5 15.5,2.5 H8.5 C4,2.5 2.2,4.3 2.2,8.8 V15.2 C2.2,19.7 4,21.5 8.5,21.5 Z",
            "M7.2,2.8 V21.2",
            "M16.8,2.8 V21.2",
            "M2.6,8.5 H7.2",
            "M2.6,15.5 H7.2",
            "M16.8,8.5 H21.4",
            "M16.8,15.5 H21.4",
            "M10.4,10.2 L13.8,12 L10.4,13.8 Z"
        )
    }
    val VideoEditor: ImageVector get() = MediaEditor
    val AudioEditor: ImageVector by lazy {
        // Iconsax squircle studio audio waveform editor icon
        iconsaxStroke(
            "iconsax_audio_editor",
            "M8.5,21.5 H15.5 C20,21.5 21.8,19.7 21.8,15.2 V8.8 C21.8,4.3 20,2.5 15.5,2.5 H8.5 C4,2.5 2.2,4.3 2.2,8.8 V15.2 C2.2,19.7 4,21.5 8.5,21.5 Z",
            "M6.5,10.5 V13.5",
            "M9.3,8.0 V16.0",
            "M12.0,6.2 V17.8",
            "M14.7,8.5 V15.5",
            "M17.5,10.5 V13.5"
        )
    }
    val MoreTab: ImageVector by lazy {
        iconsaxMixed(
            "iconsax_more_square",
            strokePaths = listOf(
                "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z"
            ),
            fillPaths = listOf(
                "M7.8,13.4 A1.4,1.4 0 1,0 7.8,10.6 A1.4,1.4 0 1,0 7.8,13.4 Z",
                "M12,13.4 A1.4,1.4 0 1,0 12,10.6 A1.4,1.4 0 1,0 12,13.4 Z",
                "M16.2,13.4 A1.4,1.4 0 1,0 16.2,10.6 A1.4,1.4 0 1,0 16.2,13.4 Z"
            )
        )
    }
    val MoreTabFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_more_square_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M7.8,13.5 A1.5,1.5 0 1,1 7.8,10.5 A1.5,1.5 0 1,1 7.8,13.5 Z M12,13.5 A1.5,1.5 0 1,1 12,10.5 A1.5,1.5 0 1,1 12,13.5 Z M16.2,13.5 A1.5,1.5 0 1,1 16.2,10.5 A1.5,1.5 0 1,1 16.2,13.5 Z",
            evenOdd = true
        )
    }
    val SettingTab: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_setting_2",
            "M12,15 A3,3 0 1,0 12,9 A3,3 0 1,0 12,15 Z",
            "M2.2,12.85 V11.15 C2.2,10.12 3.04,9.28 4.07,9.28 C5.85,9.28 6.57,8.02 5.68,6.48 C5.17,5.6 5.47,4.45 6.36,3.94 L8.06,2.97 C8.84,2.5 9.84,2.78 10.3,3.55 L10.4,3.74 C11.29,5.28 12.71,5.28 13.6,3.74 L13.7,3.55 C14.16,2.78 15.16,2.5 15.94,2.97 L17.64,3.94 C18.53,4.45 18.83,5.6 18.32,6.48 C17.43,8.02 18.15,9.28 19.93,9.28 C20.96,9.28 21.8,10.12 21.8,11.15 V12.85 C21.8,13.88 20.96,14.72 19.93,14.72 C18.15,14.72 17.43,15.98 18.32,17.52 C18.83,18.4 18.53,19.55 17.64,20.06 L15.94,21.03 C15.16,21.5 14.16,21.22 13.7,20.45 L13.6,20.26 C12.71,18.72 11.29,18.72 10.4,20.26 L10.3,20.45 C9.84,21.22 8.84,21.5 8.06,21.03 L6.36,20.06 C5.47,19.55 5.17,18.4 5.68,17.52 C6.57,15.98 5.85,14.72 4.07,14.72 C3.04,14.72 2.2,13.88 2.2,12.85 Z"
        )
    }
    val SettingTabFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_setting_2_fill",
            "M2.2,12.85 V11.15 C2.2,10.12 3.04,9.28 4.07,9.28 C5.85,9.28 6.57,8.02 5.68,6.48 C5.17,5.6 5.47,4.45 6.36,3.94 L8.06,2.97 C8.84,2.5 9.84,2.78 10.3,3.55 L10.4,3.74 C11.29,5.28 12.71,5.28 13.6,3.74 L13.7,3.55 C14.16,2.78 15.16,2.5 15.94,2.97 L17.64,3.94 C18.53,4.45 18.83,5.6 18.32,6.48 C17.43,8.02 18.15,9.28 19.93,9.28 C20.96,9.28 21.8,10.12 21.8,11.15 V12.85 C21.8,13.88 20.96,14.72 19.93,14.72 C18.15,14.72 17.43,15.98 18.32,17.52 C18.83,18.4 18.53,19.55 17.64,20.06 L15.94,21.03 C15.16,21.5 14.16,21.22 13.7,20.45 L13.6,20.26 C12.71,18.72 11.29,18.72 10.4,20.26 L10.3,20.45 C9.84,21.22 8.84,21.5 8.06,21.03 L6.36,20.06 C5.47,19.55 5.17,18.4 5.68,17.52 C6.57,15.98 5.85,14.72 4.07,14.72 C3.04,14.72 2.2,13.88 2.2,12.85 Z M12,15.2 A3.2,3.2 0 1,1 12,8.8 A3.2,3.2 0 1,1 12,15.2 Z",
            evenOdd = true
        )
    }
    val Settings: ImageVector get() = SettingTab

    // Navigation & Arrows
    val Back: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_arrow_left",
            "M15,19.5 L8.5,13 C7.95,12.45 7.95,11.55 8.5,11 L15,4.5"
        )
    }
    val ArrowBack: ImageVector get() = Back
    val ArrowForward: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_arrow_right_full",
            "M14.43,5.93 L20.5,12 L14.43,18.07",
            "M3.5,12 H20.33"
        )
    }
    val KeyboardArrowLeft: ImageVector get() = Back
    val KeyboardArrowRight: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_chevron_right",
            "M9,4.5 L15.5,11 C16.05,11.55 16.05,12.45 15.5,13 L9,19.5"
        )
    }
    val ChevronRight: ImageVector get() = KeyboardArrowRight
    val KeyboardArrowDown: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_chevron_down",
            "M19.5,9 L13,15.5 C12.45,16.05 11.55,16.05 11,15.5 L4.5,9"
        )
    }
    val ChevronDown: ImageVector get() = KeyboardArrowDown
    val KeyboardArrowUp: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_chevron_up",
            "M4.5,15 L11,8.5 C11.55,7.95 12.45,7.95 13,8.5 L19.5,15"
        )
    }
    val ArrowDownward: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_arrow_down",
            "M18.07,14.43 L12,20.5 L5.93,14.43",
            "M12,3.5 V20.33"
        )
    }
    val ArrowUpward: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_arrow_up",
            "M5.93,9.57 L12,3.5 L18.07,9.57",
            "M12,20.5 V3.67"
        )
    }

    // Toolbar, Search & View Modes
    val KcLogoGrid: ImageVector get() = GridView
    val ThemeToggle: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_moon",
            "M20.5,14.42 C19.5,14.79 18.4,15 17.25,15 C12.69,15 9,11.31 9,6.75 C9,5.55 9.26,4.41 9.72,3.38 C5.88,4.38 3,7.86 3,12 C3,16.97 7.03,21 12,21 C15.89,21 19.2,18.52 20.5,14.42 Z"
        )
    }
    val DarkMode: ImageVector get() = ThemeToggle
    val LightMode: ImageVector get() = AppIconsExtra.BrightnessMedium
    val Search: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_search_normal",
            "M11.5,20.5 A9,9 0 1,0 11.5,2.5 A9,9 0 1,0 11.5,20.5 Z",
            "M21.5,21.5 L19.5,19.5"
        )
    }
    val MoreVert: ImageVector by lazy {
        iconsaxFill(
            "iconsax_more_vert",
            "M12,6.8 A1.75,1.75 0 1,0 12,3.3 A1.75,1.75 0 1,0 12,6.8 Z",
            "M12,13.75 A1.75,1.75 0 1,0 12,10.25 A1.75,1.75 0 1,0 12,13.75 Z",
            "M12,20.7 A1.75,1.75 0 1,0 12,17.2 A1.75,1.75 0 1,0 12,20.7 Z"
        )
    }
    val MoreHoriz: ImageVector by lazy {
        iconsaxFill(
            "iconsax_more_horiz",
            "M5.05,13.75 A1.75,1.75 0 1,0 5.05,10.25 A1.75,1.75 0 1,0 5.05,13.75 Z",
            "M12,13.75 A1.75,1.75 0 1,0 12,10.25 A1.75,1.75 0 1,0 12,13.75 Z",
            "M18.95,13.75 A1.75,1.75 0 1,0 18.95,10.25 A1.75,1.75 0 1,0 18.95,13.75 Z"
        )
    }
    val GridView: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_category",
            "M5,10 H7 C9,10 10,9 10,7 V5 C10,3 9,2 7,2 H5 C3,2 2,3 2,5 V7 C2,9 3,10 5,10 Z",
            "M17,10 H19 C21,10 22,9 22,7 V5 C22,3 21,2 19,2 H17 C15,2 14,3 14,5 V7 C14,9 15,10 17,10 Z",
            "M17,22 H19 C21,22 22,21 22,19 V17 C22,15 21,14 19,14 H17 C15,14 14,15 14,17 V19 C14,21 15,22 17,22 Z",
            "M5,22 H7 C9,22 10,21 10,19 V17 C10,15 9,14 7,14 H5 C3,14 2,15 2,17 V19 C2,21 3,22 5,22 Z"
        )
    }
    val GridViewFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_category_fill",
            "M5,10 H7 C9,10 10,9 10,7 V5 C10,3 9,2 7,2 H5 C3,2 2,3 2,5 V7 C2,9 3,10 5,10 Z",
            "M17,10 H19 C21,10 22,9 22,7 V5 C22,3 21,2 19,2 H17 C15,2 14,3 14,5 V7 C14,9 15,10 17,10 Z",
            "M17,22 H19 C21,22 22,21 22,19 V17 C22,15 21,14 19,14 H17 C15,14 14,15 14,17 V19 C14,21 15,22 17,22 Z",
            "M5,22 H7 C9,22 10,21 10,19 V17 C10,15 9,14 7,14 H5 C3,14 2,15 2,17 V19 C2,21 3,22 5,22 Z"
        )
    }
    val GridOn: ImageVector get() = GridView
    val GridSize: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_grid_size",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M9,2.4 V21.6",
            "M15,2.4 V21.6",
            "M2.4,12 H21.6"
        )
    }
    val ViewAgenda: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_list",
            "M8.5,6 H20.5",
            "M8.5,12 H20.5",
            "M8.5,18 H20.5",
            "M3.8,6 H4.2",
            "M3.8,12 H4.2",
            "M3.8,18 H4.2"
        )
    }
    val ViewList: ImageVector get() = ViewAgenda
    val List: ImageVector get() = ViewAgenda
    val Tune: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_tune_sliders",
            "M3,7 H12.5",
            "M18.5,7 H21",
            "M15.5,9.5 A2.5,2.5 0 1,0 15.5,4.5 A2.5,2.5 0 1,0 15.5,9.5 Z",
            "M3,17 H5.5",
            "M11.5,17 H21",
            "M8.5,19.5 A2.5,2.5 0 1,0 8.5,14.5 A2.5,2.5 0 1,0 8.5,19.5 Z"
        )
    }
    val AudioDsp: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_audio_dsp_wave",
            "M3,10 V14",
            "M7.5,6.5 V17.5",
            "M12,3.5 V20.5",
            "M16.5,7.5 V16.5",
            "M21,10 V14"
        )
    }
    val Sort: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_sort",
            "M3,7 H21",
            "M6,12 H18",
            "M10,17 H14"
        )
    }
    val CloudDownload: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_cloud_download",
            "M6.5,16.5 C3.9,16.3 2,14.2 2,11.6 C2,9.3 3.7,7.3 6,7 C6.9,4.4 9.4,2.6 12.2,2.6 C15.8,2.6 18.7,5.4 18.8,9 C20.7,9.4 22,11 22,13 C22,14.9 20.6,16.4 18.8,16.6",
            "M12,11.5 V20.5",
            "M9,17.8 L12,20.8 L15,17.8"
        )
    }
    val Share: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_share",
            "M17.5,8 A2.8,2.8 0 1,0 17.5,2.4 A2.8,2.8 0 1,0 17.5,8 Z",
            "M6.5,14.8 A2.8,2.8 0 1,0 6.5,9.2 A2.8,2.8 0 1,0 6.5,14.8 Z",
            "M17.5,21.6 A2.8,2.8 0 1,0 17.5,16 A2.8,2.8 0 1,0 17.5,21.6 Z",
            "M8.95,10.6 L15.05,6.6",
            "M8.95,13.4 L15.05,17.4"
        )
    }
    val ShareArrow: ImageVector get() = Share
    val Send: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_send_2",
            "M7.4,6.32 L15.89,3.49 C19.7,2.22 21.77,4.3 20.51,8.11 L17.68,16.6 C15.78,22.31 12.66,22.31 10.76,16.6 L9.92,14.08 L7.4,13.24 C1.69,11.34 1.69,8.23 7.4,6.32 Z",
            "M10.11,13.65 L13.69,10.06"
        )
    }
    val Shorts: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_shorts_vertical_reel",
            "M9.4,2 H14.6 C17.5,2 18.6,3.2 18.6,6.1 V17.9 C18.6,20.8 17.5,22 14.6,22 H9.4 C6.5,22 5.4,20.8 5.4,17.9 V6.1 C5.4,3.2 6.5,2 9.4,2 Z",
            "M2.4,7.6 V16.4",
            "M21.6,7.6 V16.4",
            "M10.2,11.6 V10.3 C10.2,9.1 11.1,8.6 12.1,9.2 L14.4,10.5 C15.4,11.1 15.4,12.1 14.4,12.7 L12.1,14.0 C11.1,14.6 10.2,14.1 10.2,12.9 V11.6 Z",
            "M8.8,18.2 H15.2"
        )
    }
    val Star: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_star",
            "M13.73,3.51 L15.49,7.03 C15.73,7.52 16.37,7.99 16.91,8.08 L20.1,8.61 C22.14,8.95 22.62,10.43 21.15,11.89 L18.67,14.37 C18.25,14.79 18.02,15.6 18.15,16.18 L18.86,19.25 C19.42,21.68 18.13,22.62 15.98,21.35 L12.99,19.58 C12.45,19.26 11.56,19.26 11.01,19.58 L8.02,21.35 C5.88,22.62 4.58,21.67 5.14,19.25 L5.85,16.18 C5.98,15.6 5.75,14.79 5.33,14.37 L2.85,11.89 C1.39,10.43 1.86,8.95 3.9,8.61 L7.09,8.08 C7.62,7.99 8.26,7.52 8.5,7.03 L10.26,3.51 C11.22,1.6 12.78,1.6 13.73,3.51 Z"
        )
    }
    val StarFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_star_fill",
            "M13.73,3.51 L15.49,7.03 C15.73,7.52 16.37,7.99 16.91,8.08 L20.1,8.61 C22.14,8.95 22.62,10.43 21.15,11.89 L18.67,14.37 C18.25,14.79 18.02,15.6 18.15,16.18 L18.86,19.25 C19.42,21.68 18.13,22.62 15.98,21.35 L12.99,19.58 C12.45,19.26 11.56,19.26 11.01,19.58 L8.02,21.35 C5.88,22.62 4.58,21.67 5.14,19.25 L5.85,16.18 C5.98,15.6 5.75,14.79 5.33,14.37 L2.85,11.89 C1.39,10.43 1.86,8.95 3.9,8.61 L7.09,8.08 C7.62,7.99 8.26,7.52 8.5,7.03 L10.26,3.51 C11.22,1.6 12.78,1.6 13.73,3.51 Z"
        )
    }
    val Folder: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_folder_2",
            "M21.8,11 V17 C21.8,20.8 20.8,21.8 17,21.8 H7 C3.2,21.8 2.2,20.8 2.2,17 V7 C2.2,3.2 3.2,2.2 7,2.2 H8.5 C10,2.2 10.33,2.64 10.9,3.4 L12.4,5.4 C12.78,5.9 13,6.2 14,6.2 H17 C20.8,6.2 21.8,7.2 21.8,11 Z"
        )
    }
    val FolderFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_folder_2_fill",
            "M21.8,11 V17 C21.8,20.8 20.8,21.8 17,21.8 H7 C3.2,21.8 2.2,20.8 2.2,17 V7 C2.2,3.2 3.2,2.2 7,2.2 H8.5 C10,2.2 10.33,2.64 10.9,3.4 L12.4,5.4 C12.78,5.9 13,6.2 14,6.2 H17 C20.8,6.2 21.8,7.2 21.8,11 Z"
        )
    }
    val FolderOpen: ImageVector get() = Folder
    val DriveFileMove: ImageVector get() = Folder
    val Headphones: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_headphone",
            "M3.5,14.5 V12 C3.5,7.03 7.3,3 12,3 C16.7,3 20.5,7.03 20.5,12 V14.5",
            "M5.5,20.5 H5 C3.3,20.5 2.5,19.5 2.5,17.8 V15.2 C2.5,13.5 3.3,12.5 5,12.5 H5.5 C6.8,12.5 7.5,13.2 7.5,14.5 V18.5 C7.5,19.8 6.8,20.5 5.5,20.5 Z",
            "M19,20.5 H18.5 C17.2,20.5 16.5,19.8 16.5,18.5 V14.5 C16.5,13.2 17.2,12.5 18.5,12.5 H19 C20.7,12.5 21.5,13.5 21.5,15.2 V17.8 C21.5,19.5 20.7,20.5 19,20.5 Z"
        )
    }

    // Player Controls (Iconsax Organic Rounded Regular + Fill)
    val PlayArrow: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_play",
            "M4.5,12 V8.44 C4.5,4.02 7.63,2.21 11.46,4.42 L14.55,6.2 L17.64,7.98 C21.47,10.19 21.47,13.81 17.64,16.02 L14.55,17.8 L11.46,19.58 C7.63,21.79 4.5,19.98 4.5,15.56 V12 Z"
        )
    }
    val PlayFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_play_fill",
            "M4.5,12 V8.44 C4.5,4.02 7.63,2.21 11.46,4.42 L14.55,6.2 L17.64,7.98 C21.47,10.19 21.47,13.81 17.64,16.02 L14.55,17.8 L11.46,19.58 C7.63,21.79 4.5,19.98 4.5,15.56 V12 Z"
        )
    }
    val PlayCircleFilled: ImageVector get() = VideoTabFill
    val Pause: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_pause",
            "M8.4,20.8 H5.8 C4.5,20.8 4,20.2 4,18.8 V5.2 C4,3.8 4.5,3.2 5.8,3.2 H8.4 C9.7,3.2 10.2,3.8 10.2,5.2 V18.8 C10.2,20.2 9.7,20.8 8.4,20.8 Z",
            "M18.2,20.8 H15.6 C14.3,20.8 13.8,20.2 13.8,18.8 V5.2 C13.8,3.8 14.3,3.2 15.6,3.2 H18.2 C19.5,3.2 20,3.8 20,5.2 V18.8 C20,20.2 19.5,20.8 18.2,20.8 Z"
        )
    }
    val PauseFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_pause_fill",
            "M8.4,20.8 H5.8 C4.5,20.8 4,20.2 4,18.8 V5.2 C4,3.8 4.5,3.2 5.8,3.2 H8.4 C9.7,3.2 10.2,3.8 10.2,5.2 V18.8 C10.2,20.2 9.7,20.8 8.4,20.8 Z",
            "M18.2,20.8 H15.6 C14.3,20.8 13.8,20.2 13.8,18.8 V5.2 C13.8,3.8 14.3,3.2 15.6,3.2 H18.2 C19.5,3.2 20,3.8 20,5.2 V18.8 C20,20.2 19.5,20.8 18.2,20.8 Z"
        )
    }
    val SkipNext: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_next",
            "M4.2,7.22 V16.78 C4.2,18.74 6.33,19.96 8.02,18.98 L12.17,16.59 L16.32,14.2 C18.01,13.22 18.01,10.78 16.32,9.8 L12.17,7.41 L8.02,5.02 C6.33,4.04 4.2,5.26 4.2,7.22 Z",
            "M20,5.2 V18.8"
        )
    }
    val SkipPrevious: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_previous",
            "M19.8,7.22 V16.78 C19.8,18.74 17.67,19.96 15.98,18.98 L11.83,16.59 L7.68,14.2 C5.99,13.22 5.99,10.78 7.68,9.8 L11.83,7.41 L15.98,5.02 C17.67,4.04 19.8,5.26 19.8,7.22 Z",
            "M4,5.2 V18.8"
        )
    }
    val Replay10: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_backward_10",
            "M10.02,4.47 L12,2",
            "M4.91,7.8 C3.8,9.28 3.11,11.11 3.11,13.11 C3.11,18.02 7.09,22 12,22 C16.91,22 20.89,18.02 20.89,13.11 C20.89,8.2 16.91,4.22 12,4.22 C11.32,4.22 10.66,4.31 10.02,4.46",
            "M9.4,15.8 V10.6 L8.1,12",
            "M14.2,10.6 C15.2,10.6 15.9,11.5 15.9,13.2 C15.9,14.9 15.2,15.8 14.2,15.8 C13.2,15.8 12.5,14.9 12.5,13.2 C12.5,11.5 13.2,10.6 14.2,10.6 Z"
        )
    }
    val Forward10: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_forward_10",
            "M13.98,4.47 L12,2",
            "M19.09,7.8 C20.2,9.28 20.89,11.11 20.89,13.11 C20.89,18.02 16.91,22 12,22 C7.09,22 3.11,18.02 3.11,13.11 C3.11,8.2 7.09,4.22 12,4.22 C12.68,4.22 13.34,4.31 13.98,4.46",
            "M9.4,15.8 V10.6 L8.1,12",
            "M14.2,10.6 C15.2,10.6 15.9,11.5 15.9,13.2 C15.9,14.9 15.2,15.8 14.2,15.8 C13.2,15.8 12.5,14.9 12.5,13.2 C12.5,11.5 13.2,10.6 14.2,10.6 Z"
        )
    }
    val FastRewind: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_backward",
            "M11.6,15.46 V8.54 C11.6,7.04 9.97,6.12 8.69,6.86 L3.82,9.68 C2.54,10.42 2.54,12.26 3.82,13 L8.69,15.82 C9.97,16.56 11.6,15.64 11.6,15.46 Z",
            "M21.2,15.46 V8.54 C21.2,7.04 19.57,6.12 18.29,6.86 L13.42,9.68 C12.14,10.42 12.14,12.26 13.42,13 L18.29,15.82 C19.57,16.56 21.2,15.64 21.2,15.46 Z"
        )
    }
    val FastForward: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_forward",
            "M2.8,8.54 V15.46 C2.8,16.96 4.43,17.88 5.71,17.14 L10.58,14.32 C11.86,13.58 11.86,11.74 10.58,11 L5.71,8.18 C4.43,7.44 2.8,8.36 2.8,8.54 Z",
            "M12.4,8.54 V15.46 C12.4,16.96 14.03,17.88 15.31,17.14 L20.18,14.32 C21.46,13.58 21.46,11.74 20.18,11 L15.31,8.18 C14.03,7.44 12.4,8.36 12.4,8.54 Z"
        )
    }
    val Shuffle: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_shuffle",
            "M3,17.98 L5.55,17.99 C6.46,17.99 7.31,17.54 7.81,16.79 L14.2,7.21 C14.7,6.46 15.55,6 16.46,6.01 L21.01,6.03",
            "M19,19.98 L21,17.98 L19,15.98",
            "M8.89,8.62 L7.81,7.12 C7.3,6.41 6.48,5.99 5.61,6 L3,6.01",
            "M13,15.38 L14.19,16.95 C14.7,17.61 15.5,18 16.34,18 L21.01,17.98",
            "M21,6.02 L19,4.02"
        )
    }
    val Repeat: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_repeat",
            "M3.58,5.16 H17.42 C19.08,5.16 20.42,6.5 20.42,8.16 V11.48",
            "M6.74,2.5 L3.58,5.16 L6.74,7.82",
            "M20.42,18.84 H6.58 C4.92,18.84 3.58,17.5 3.58,15.84 V12.52",
            "M17.26,21.5 L20.42,18.84 L17.26,16.18"
        )
    }
    val RepeatOne: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_repeat_one",
            "M3.58,5.16 H17.42 C19.08,5.16 20.42,6.5 20.42,8.16 V11.48",
            "M6.74,2.5 L3.58,5.16 L6.74,7.82",
            "M20.42,18.84 H6.58 C4.92,18.84 3.58,17.5 3.58,15.84 V12.52",
            "M17.26,21.5 L20.42,18.84 L17.26,16.18",
            "M12.2,14.8 V9.4 L10.7,10.7"
        )
    }
    val Subtitles: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_subtitle",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M17.5,17.08 H15.65",
            "M12.97,17.08 H6.5",
            "M17.5,13.32 H11.97",
            "M9.27,13.32 H6.5"
        )
    }
    val SubtitlesFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_subtitle_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M6.5,12.2 H9.5 C10.05,12.2 10.5,12.65 10.5,13.2 C10.5,13.75 10.05,14.2 9.5,14.2 H6.5 C5.95,14.2 5.5,13.75 5.5,13.2 C5.5,12.65 5.95,12.2 6.5,12.2 Z M12.9,18.1 H6.5 C5.95,18.1 5.5,17.65 5.5,17.1 C5.5,16.55 5.95,16.1 6.5,16.1 H12.9 C13.45,16.1 13.9,16.55 13.9,17.1 C13.9,17.65 13.45,18.1 12.9,18.1 Z M17.5,18.1 H15.6 C15.05,18.1 14.6,17.65 14.6,17.1 C14.6,16.55 15.05,16.1 15.6,16.1 H17.5 C18.05,16.1 18.5,16.55 18.5,17.1 C18.5,17.65 18.05,18.1 17.5,18.1 Z M17.5,14.2 H12.2 C11.65,14.2 11.2,13.75 11.2,13.2 C11.2,12.65 11.65,12.2 12.2,12.2 H17.5 C18.05,12.2 18.5,12.65 18.5,13.2 C18.5,13.75 18.05,14.2 17.5,14.2 Z",
            evenOdd = true
        )
    }
    val ClosedCaption: ImageVector get() = Subtitles
    val Equalizer: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_setting_4",
            "M21.5,6.5 H16",
            "M6,6.5 H2.5",
            "M10,10 A3.5,3.5 0 1,0 10,3 A3.5,3.5 0 1,0 10,10 Z",
            "M21.5,17.5 H18",
            "M8,17.5 H2.5",
            "M14,21 A3.5,3.5 0 1,0 14,14 A3.5,3.5 0 1,0 14,21 Z"
        )
    }
    val GraphicEq: ImageVector get() = Equalizer
    val Speed: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_speedometer",
            "M19.14,19.5 C20.6,17.74 21.5,15.48 21.5,13 C21.5,7.48 17.25,3 12,3 C6.75,3 2.5,7.48 2.5,13 C2.5,15.48 3.4,17.74 4.86,19.5",
            "M12,17.2 A2.7,2.7 0 1,0 12,11.8 A2.7,2.7 0 1,0 12,17.2 Z",
            "M14,12.5 L17.2,9.3"
        )
    }
    val SpeedFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_speedometer_fill",
            "M12,2.5 C6.48,2.5 2,6.98 2,12.5 C2,15.3 3.15,17.83 5.01,19.64 C5.45,20.06 6.15,20.05 6.57,19.6 C6.99,19.16 6.98,18.46 6.53,18.04 C5.1,16.65 4.2,14.68 4.2,12.5 C4.2,8.19 7.69,4.7 12,4.7 C16.31,4.7 19.8,8.19 19.8,12.5 C19.8,14.68 18.9,16.65 17.47,18.04 C17.02,18.46 17.01,19.16 17.43,19.6 C17.85,20.05 18.55,20.06 18.99,19.64 C20.85,17.83 22,15.3 22,12.5 C22,6.98 17.52,2.5 12,2.5 Z M17.7,8.8 L14.4,12.1 C14.78,12.68 15,13.36 15,14.1 C15,15.76 13.66,17.1 12,17.1 C10.34,17.1 9,15.76 9,14.1 C9,12.44 10.34,11.1 12,11.1 C12.46,11.1 12.9,11.21 13.28,11.39 L16.29,7.39 C16.68,7 17.31,7 17.7,7.39 C18.09,7.78 18.09,8.41 17.7,8.8 Z"
        )
    }
    val Timer: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_timer",
            "M12,21.5 A8.5,8.5 0 1,0 12,4.5 A8.5,8.5 0 1,0 12,21.5 Z",
            "M12,8.5 V13.2",
            "M9,2.2 H15"
        )
    }
    val ScreenRotation: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_rotate",
            "M14.89,5.08 C14.02,4.82 13.06,4.65 12,4.65 C7.21,4.65 3.33,8.53 3.33,13.32 C3.33,18.12 7.21,22 12,22 C16.79,22 20.67,18.12 20.67,13.33 C20.67,11.55 20.13,9.89 19.21,8.51",
            "M16.13,5.32 L13.24,2",
            "M16.13,5.32 L12.76,7.78"
        )
    }
    val PlayerRotate: ImageVector by lazy {
        // Distinct tilted device + dual curved orientation flip arrows for Full-Screen Video Player
        iconsaxStroke(
            "iconsax_player_rotate_device",
            "M9.4,5.4 L18.6,14.6 C19.5,15.5 19.5,16.9 18.6,17.8 L17.4,19.0 C16.5,19.9 15.1,19.9 14.2,19.0 L5.0,9.8 C4.1,8.9 4.1,7.5 5.0,6.6 L6.2,5.4 C7.1,4.5 8.5,4.5 9.4,5.4 Z",
            "M15.2,3.0 C18.4,3.8 20.6,6.3 21.1,9.5",
            "M17.3,2.3 L15.0,2.9 L16.2,5.1",
            "M8.8,21.0 C5.6,20.2 3.4,17.7 2.9,14.5",
            "M6.7,21.7 L9.0,21.1 L7.8,18.9"
        )
    }
    val Refresh: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_refresh",
            "M20.5,12 C20.5,16.69 16.69,20.5 12,20.5 C7.31,20.5 4.44,15.77 4.44,15.77",
            "M4.44,15.77 H8.2",
            "M4.44,15.77 V19.9",
            "M3.5,12 C3.5,7.31 7.28,3.5 12,3.5 C17.67,3.5 19.56,8.23 19.56,8.23",
            "M19.56,8.23 H15.8",
            "M19.56,8.23 V4.1"
        )
    }
    val RestartAlt: ImageVector get() = Refresh
    val Restore: ImageVector get() = AppIconsExtra.History
    val Sync: ImageVector get() = Refresh
    val Lock: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_lock",
            "M6.5,10 V8 C6.5,4.69 7.5,2.2 12,2.2 C16.5,2.2 17.5,4.69 17.5,8 V10",
            "M7.5,21.8 H16.5 C20.2,21.8 21.5,20.5 21.5,16.8 V14.8 C21.5,11.1 20.2,9.8 16.5,9.8 H7.5 C3.8,9.8 2.5,11.1 2.5,14.8 V16.8 C2.5,20.5 3.8,21.8 7.5,21.8 Z",
            "M12,17.2 A1.8,1.8 0 1,0 12,13.6 A1.8,1.8 0 1,0 12,17.2 Z"
        )
    }
    val LockFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_lock_fill",
            "M17.5,9.8 V8 C17.5,4.69 16.5,2.2 12,2.2 C7.5,2.2 6.5,4.69 6.5,8 V9.8 C3.6,10.05 2.5,11.4 2.5,14.8 V16.8 C2.5,20.5 3.8,21.8 7.5,21.8 H16.5 C20.2,21.8 21.5,20.5 21.5,16.8 V14.8 C21.5,11.4 20.4,10.05 17.5,9.8 Z M8.5,8 C8.5,5.5 9.1,4.2 12,4.2 C14.9,4.2 15.5,5.5 15.5,8 V9.7 H8.5 V8 Z M12,17.8 A2,2 0 1,1 12,13.8 A2,2 0 1,1 12,17.8 Z",
            evenOdd = true
        )
    }
    val LockOpen: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_unlock",
            "M6.5,10 V8 C6.5,4.69 7.5,2.2 12,2.2 C16.05,2.2 17.25,4.1 17.45,6.8",
            "M7.5,21.8 H16.5 C20.2,21.8 21.5,20.5 21.5,16.8 V14.8 C21.5,11.1 20.2,9.8 16.5,9.8 H7.5 C3.8,9.8 2.5,11.1 2.5,14.8 V16.8 C2.5,20.5 3.8,21.8 7.5,21.8 Z",
            "M12,17.2 A1.8,1.8 0 1,0 12,13.6 A1.8,1.8 0 1,0 12,17.2 Z"
        )
    }
    val AspectRatio: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_maximize",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M17.5,6.5 L6.5,17.5",
            "M17.5,10.5 V6.5 H13.5",
            "M6.5,13.5 V17.5 H10.5"
        )
    }
    val AspectRatioFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_maximize_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M18.5,10.5 C18.5,11.05 18.05,11.5 17.5,11.5 C16.95,11.5 16.5,11.05 16.5,10.5 V8.91 L8.91,16.5 H10.5 C11.05,16.5 11.5,16.95 11.5,17.5 C11.5,18.05 11.05,18.5 10.5,18.5 H6.5 C5.95,18.5 5.5,18.05 5.5,17.5 V13.5 C5.5,12.95 5.95,12.5 6.5,12.5 C7.05,12.5 7.5,12.95 7.5,13.5 V15.09 L15.09,7.5 H13.5 C12.95,7.5 12.5,7.05 12.5,6.5 C12.5,5.95 12.95,5.5 13.5,5.5 H17.5 C18.05,5.5 18.5,5.95 18.5,6.5 V10.5 Z",
            evenOdd = true
        )
    }
    val Fullscreen: ImageVector get() = AspectRatio
    val OpenInFull: ImageVector get() = AspectRatio
    val Pip: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_pip",
            "M9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 Z",
            "M13.5,18.2 H16.5 C18,18.2 18.5,17.7 18.5,16.2 V14.2 C18.5,12.7 18,12.2 16.5,12.2 H13.5 C12,12.2 11.5,12.7 11.5,14.2 V16.2 C11.5,17.7 12,18.2 13.5,18.2 Z"
        )
    }
    val PipFill: ImageVector by lazy {
        iconsaxFill(
            "iconsax_pip_fill",
            "M15,2 H9 C4,2 2,4 2,9 V15 C2,20 4,22 9,22 H15 C20,22 22,20 22,15 V9 C22,4 20,2 15,2 Z M18.5,16.2 C18.5,17.7 18,18.2 16.5,18.2 H13.5 C12,18.2 11.5,17.7 11.5,16.2 V14.2 C11.5,12.7 12,12.2 13.5,12.2 H16.5 C18,12.2 18.5,12.7 18.5,14.2 V16.2 Z",
            evenOdd = true
        )
    }
    val QueueMusic: ImageVector by lazy {
        iconsaxStroke(
            "iconsax_music_playlist",
            "M3,6 H21",
            "M3,11.5 H14",
            "M3,17 H12",
            "M17.5,20.5 A2.2,2.2 0 1,0 17.5,16.1 A2.2,2.2 0 1,0 17.5,20.5 Z",
            "M19.7,18.3 V11.5 L21.5,12.3"
        )
    }
    val QueueVideo: ImageVector get() = QueueMusic

    // Delegated secondary Iconsax squircle icons
    val Favorite: ImageVector get() = AppIconsExtra.Favorite
    val FavoriteBorder: ImageVector get() = AppIconsExtra.FavoriteBorder
    val Lyrics: ImageVector get() = AppIconsExtra.Lyrics
    val Edit: ImageVector get() = AppIconsExtra.Edit
    val EditNote: ImageVector get() = AppIconsExtra.Edit
    val Close: ImageVector get() = AppIconsExtra.Close
    val Clear: ImageVector get() = AppIconsExtra.Close
    val ClearAll: ImageVector get() = AppIconsExtra.Delete
    val MusicNote: ImageVector get() = AppIconsExtra.MusicNote
    val Audiotrack: ImageVector get() = AppIconsExtra.MusicNote
    val LibraryMusic: ImageVector get() = MusicTab
    val Album: ImageVector get() = AppIconsExtra.Album
    val VolumeUp: ImageVector get() = AppIconsExtra.VolumeUp
    val VolumeOff: ImageVector get() = AppIconsExtra.VolumeOff
    val Add: ImageVector get() = AppIconsExtra.Add
    val AllInclusive: ImageVector get() = AppIconsExtra.AllInclusive
    val Analytics: ImageVector get() = AppIconsExtra.Analytics
    val BarChart: ImageVector get() = AppIconsExtra.Analytics
    val AutoAwesome: ImageVector get() = AppIconsExtra.AutoAwesome
    val VideoEnhancer: ImageVector by lazy {
        // Unique Cinema Prism Enhancer icon (Iconsax bold rounded squircle style)
        iconsaxStroke(
            "iconsax_video_enhancer_prism",
            "M2,9 C2,5.5 4.2,3.5 7.8,3.5 H16.2 C19.8,3.5 22,5.5 22,9 V15 C22,18.5 19.8,20.5 16.2,20.5 H7.8 C4.2,20.5 2,18.5 2,15 Z",
            "M12,7.2 L13.4,10.6 L16.8,12 L13.4,13.4 L12,16.8 L10.6,13.4 L7.2,12 L10.6,10.6 Z",
            "M6.2,7.6 L6.8,7.6",
            "M17.4,16.4 L18.0,16.4"
        )
    }
    val PlayerEnhancer: ImageVector by lazy {
        // Sleek open Cinema Magic Wand + twin sparkles (distinct from boxy prism)
        iconsaxStroke(
            "iconsax_player_enhancer_wand",
            "M4.2,19.8 L14.4,9.6",
            "M12.2,7.4 L16.6,11.8",
            "M16.8,3.2 L17.6,5.4 L19.8,6.2 L17.6,7.0 L16.8,9.2 L16.0,7.0 L13.8,6.2 L16.0,5.4 Z",
            "M7.5,4.5 L8.1,6.0 L9.6,6.6 L8.1,7.2 L7.5,8.7 L6.9,7.2 L5.4,6.6 L6.9,6.0 Z",
            "M18.6,14.4 L19.1,15.6 L20.3,16.1 L19.1,16.6 L18.6,17.8 L18.1,16.6 L16.9,16.1 L18.1,15.6 Z"
        )
    }
    val Bluetooth: ImageVector get() = AppIconsExtra.Bluetooth
    val BookmarkAdd: ImageVector get() = AppIconsExtra.BookmarkAdd
    val BrightnessMedium: ImageVector get() = AppIconsExtra.BrightnessMedium
    val SettingsBrightness: ImageVector get() = AppIconsExtra.BrightnessMedium
    val BugReport: ImageVector get() = AppIconsExtra.Warning
    val CameraAlt: ImageVector get() = AppIconsExtra.CameraAlt
    val PhotoCamera: ImageVector get() = AppIconsExtra.CameraAlt
    val Campaign: ImageVector get() = AppIconsExtra.VolumeUp
    val Cast: ImageVector get() = AppIconsExtra.Cast
    val Chat: ImageVector get() = AppIconsExtra.Chat
    val Check: ImageVector get() = AppIconsExtra.Check
    val CheckCircle: ImageVector get() = AppIconsExtra.CheckCircle
    val CheckCircleRegular: ImageVector get() = AppIconsExtra.CheckCircleRegular
    val RadioButtonUnchecked: ImageVector get() = AppIconsExtra.RadioButtonUnchecked
    val Palette: ImageVector get() = AppIconsExtra.Palette
    val ColorLens: ImageVector get() = AppIconsExtra.Palette
    val ContentCopy: ImageVector get() = AppIconsExtra.ContentCopy
    val ContentCut: ImageVector get() = AppIconsExtra.ContentCut
    val ContentPaste: ImageVector get() = AppIconsExtra.ContentPaste
    val Delete: ImageVector get() = AppIconsExtra.Delete
    val Email: ImageVector get() = AppIconsExtra.Email
    val ErrorOutline: ImageVector get() = AppIconsExtra.Warning
    val Info: ImageVector get() = AppIconsExtra.Info
    val Warning: ImageVector get() = AppIconsExtra.Warning
    val FileOpen: ImageVector get() = Folder
    val Fingerprint: ImageVector get() = AppIconsExtra.Security
    val HdrOn: ImageVector get() = AppIconsExtra.AutoAwesome
    val HighQuality: ImageVector get() = AppIconsExtra.FilmStrip
    val History: ImageVector get() = AppIconsExtra.History
    val Key: ImageVector get() = AppIconsExtra.Key
    val Language: ImageVector get() = AppIconsExtra.Language
    val Memory: ImageVector get() = AppIconsExtra.Memory
    val FilmStrip: ImageVector get() = AppIconsExtra.FilmStrip
    val Movie: ImageVector get() = AppIconsExtra.FilmStrip
    val Videocam: ImageVector get() = VideoTab
    val VideoLibrary: ImageVector get() = AppIconsExtra.FilmStrip
    val Person: ImageVector get() = AppIconsExtra.Person
    val PhoneAndroid: ImageVector get() = AppIconsExtra.PhoneAndroid
    val PlaylistAdd: ImageVector get() = QueueMusic
    val QrCode: ImageVector get() = AppIconsExtra.QrCode
    val Save: ImageVector get() = AppIconsExtra.Save
    val Security: ImageVector get() = AppIconsExtra.Security
    val SelectAll: ImageVector get() = AppIconsExtra.CheckCircle
    val SidebarPanel: ImageVector get() = List
    val Spatial3DAudio: ImageVector get() = Headphones
    val Storage: ImageVector get() = AppIconsExtra.Storage
    val SwapVert: ImageVector get() = AppIconsExtra.SwapVert
    val TouchApp: ImageVector get() = Speed
    val Visibility: ImageVector get() = AppIconsExtra.Visibility
    val VisibilityOff: ImageVector get() = AppIconsExtra.VisibilityOff
    val Wifi: ImageVector get() = AppIconsExtra.Wifi
    val VrView: ImageVector get() = AspectRatio
    val FlipVertical: ImageVector get() = AppIconsExtra.FlipVertical
    val Mic: ImageVector get() = AppIconsExtra.Mic
    val MicOff: ImageVector get() = AppIconsExtra.MicOff
}
