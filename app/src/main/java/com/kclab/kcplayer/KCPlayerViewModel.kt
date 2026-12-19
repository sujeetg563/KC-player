package com.kclab.kcplayer

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kclab.kcplayer.data.model.AccentColorOption
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.AudioOutputRoute
import com.kclab.kcplayer.data.model.CodecRegistry
import com.kclab.kcplayer.data.model.DecoderMode
import com.kclab.kcplayer.data.model.GradientColorOption
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.NamedQueue
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.PlayerTheme
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.data.model.QueueSourceType
import com.kclab.kcplayer.data.model.StartupBehavior
import com.kclab.kcplayer.data.model.ThemeMode
import com.kclab.kcplayer.data.model.VideoBookmark
import com.kclab.kcplayer.data.model.VideoColorRange
import com.kclab.kcplayer.data.model.VideoColorSpace
import com.kclab.kcplayer.data.model.VideoEnhancerConfig
import com.kclab.kcplayer.data.model.VideoEnhancerPreset
import com.kclab.kcplayer.data.model.VisualizerStyle
import com.kclab.kcplayer.player.KCPlaybackManager
import com.kclab.kcplayer.player.PlaybackState
import com.kclab.kcplayer.player.VisualizerFrame
import com.kclab.kcplayer.ui.components.ThumbnailLoader
import com.kclab.kcplayer.util.AppLogger
import com.kclab.kcplayer.util.FileToolsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

class KCPlayerViewModel(application: Application) : AndroidViewModel(application) {
    internal val app = application as KCPlayerApplication
    internal val mediaRepository = app.mediaRepository
    private val queueRepository = app.queueRepository

    val playbackManager = app.playbackManager

    private var wasMusicPlayingBeforeVideo: Boolean = false
    private var savedMusicQueue: List<QueueItem> = emptyList()
    private var savedMusicIndex: Int = -1
    private var savedMusicPositionMs: Long = 0L

    internal var authenticatedVideoIdForPlay: String? = null
    private var currentlyUnlockedForPlayback: MediaItem? = null
    internal var pendingLockedPlayVideo: MediaItem? = null
    internal var pendingLockedPlayList: List<MediaItem> = emptyList()
    internal var pendingLockedResume: Boolean = true
    internal var pendingLockedCustomStartPos: Long? = null
    internal var pendingLockedSourceType: QueueSourceType? = null
    internal var pendingLockedSourceLabel: String? = null

    internal val _uiState = MutableStateFlow(UiState())
    val uiState: StateFlow<UiState> = _uiState.asStateFlow()

    internal val _cloudMediaItems = MutableStateFlow<List<MediaItem>>(emptyList())

    val visualizerFrame: StateFlow<VisualizerFrame> = playbackManager.visualizerAnalyzer.visualizerState

    val allVideos = kotlinx.coroutines.flow.combine(mediaRepository.allVideos, _cloudMediaItems) { local, cloud ->
        val effectiveLocal = if (local.isEmpty()) {
            val cached = mediaRepository.getInitialCachedVideos()
            if (cached.isNotEmpty() && (_uiState.value.isScanning || !_uiState.value.hasCompletedInitialLoad)) {
                cached
            } else {
                local
            }
        } else {
            local
        }
        (effectiveLocal + cloud.filter { it.mediaType == MediaType.VIDEO })
            .distinctBy { it.uri.ifBlank { "kcmedia://${it.id}" } }
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly, mediaRepository.getInitialCachedVideos()
    )

    val hiddenVideos = mediaRepository.hiddenVideos.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allAudios = kotlinx.coroutines.flow.combine(mediaRepository.allAudios, _cloudMediaItems) { local, cloud ->
        val effectiveLocal = if (local.isEmpty()) {
            val cached = mediaRepository.getInitialCachedAudios()
            if (cached.isNotEmpty() && (_uiState.value.isScanning || !_uiState.value.hasCompletedInitialLoad)) {
                cached
            } else {
                local
            }
        } else {
            local
        }
        (effectiveLocal + cloud.filter { it.mediaType == MediaType.AUDIO })
            .distinctBy { it.uri.ifBlank { "kcmedia://${it.id}" } }
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly, mediaRepository.getInitialCachedAudios()
    )

    val favoriteVideos = mediaRepository.favoriteVideos.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val favoriteAudios = mediaRepository.favoriteAudios.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val continueWatchingVideos = mediaRepository.continueWatchingVideos.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val videoHistory = mediaRepository.videoHistory.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allQueues = queueRepository.allQueues.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val allStreams = app.database.streamDao().getAllStreams().stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList()
    )

    val playbackState: StateFlow<PlaybackState> = playbackManager.playbackState
    val playbackProgress: StateFlow<com.kclab.kcplayer.player.PlaybackProgressState> = playbackManager.playbackProgress
    val playbackTransport: StateFlow<com.kclab.kcplayer.player.PlaybackTransportState> = playbackManager.playbackTransport

    internal val inAppUpdaterManager = com.kclab.kcplayer.updater.InAppUpdaterManager(app)
    val appUpdateTransferState: StateFlow<com.kclab.kcplayer.updater.InAppUpdateTransferState> =
        inAppUpdaterManager.transferState

    private val _mp3ConversionState = MutableStateFlow(Mp3ConversionState())
    val mp3ConversionState: StateFlow<Mp3ConversionState> = _mp3ConversionState.asStateFlow()
    private var mp3ConversionJob: kotlinx.coroutines.Job? = null

    init {
        val prefs = app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
        val savedThemeModeKey = prefs.getString("themeMode", ThemeMode.SYSTEM.key)
        val themeMode = ThemeMode.fromKey(savedThemeModeKey)
        val savedAccentStr = prefs.getString("accentColor", AccentColorOption.BRAND_ORANGE.name) ?: AccentColorOption.BRAND_ORANGE.name
        val accentOption = try { AccentColorOption.valueOf(savedAccentStr) } catch (_: Exception) { AccentColorOption.BRAND_ORANGE }
        val savedGradientStr = prefs.getString("gradientColor", GradientColorOption.OCEAN_CRIMSON.name) ?: GradientColorOption.OCEAN_CRIMSON.name
        val gradientOption = try { GradientColorOption.valueOf(savedGradientStr) } catch (_: Exception) { GradientColorOption.OCEAN_CRIMSON }
        val savedCustomAccentHex = prefs.getLong("custom_accent_hex", 0xFFFF5A1FL)
        val savedCustomGradStartHex = prefs.getLong("custom_grad_start_hex", 0xFFFF5A1FL)
        val savedCustomGradEndHex = prefs.getLong("custom_grad_end_hex", 0xFFE04810L)
        val theme = when (themeMode) {
            ThemeMode.LIGHT -> PlayerTheme.LIGHT
            ThemeMode.DARK -> PlayerTheme.DARK
            ThemeMode.SYSTEM -> PlayerTheme.SYSTEM
        }
        val savedAudioMode = prefs.getString("audio_view_mode", AudioViewMode.LIST.name) ?: AudioViewMode.LIST.name
        val savedVideoMode = prefs.getString("video_view_mode", VideoViewMode.LIST.name) ?: VideoViewMode.LIST.name
        val savedFolderMode = prefs.getString("folder_view_mode_v2", VideoViewMode.GRID.name) ?: VideoViewMode.GRID.name
        val savedFolderLocked = prefs.getBoolean("is_folder_layout_locked_v2", true)
        val savedFolderCols = prefs.getInt("folder_grid_columns", 3).coerceIn(3, 6)
        val savedVideoColumns = prefs.getInt("video_grid_columns", 2).coerceIn(2, 6)
        val savedColumns = prefs.getInt("audio_grid_columns", 2).coerceIn(2, 6)
        val savedBgVideo = prefs.getBoolean("bg_video_enabled", false)
        val hasAskedPerm = prefs.getBoolean("has_asked_storage_permission", false)
        val savedVisualizer = prefs.getString("visualizer_style", VisualizerStyle.NONE.name) ?: VisualizerStyle.NONE.name
        val audioMode = try { AudioViewMode.valueOf(savedAudioMode) } catch (_: Exception) { AudioViewMode.LIST }
        val videoMode = try { VideoViewMode.valueOf(savedVideoMode) } catch (_: Exception) { VideoViewMode.LIST }
        val folderMode = try { VideoViewMode.valueOf(savedFolderMode) } catch (_: Exception) { VideoViewMode.GRID }
        val savedVideoSort = prefs.getString("video_sort_option", VideoSortOption.DATE_DESC.name) ?: VideoSortOption.DATE_DESC.name
        val videoSortOpt = try { VideoSortOption.valueOf(savedVideoSort) } catch (_: Exception) { VideoSortOption.DATE_DESC }
        val savedAudioSort = prefs.getString("audio_sort_option", AudioSortOption.TITLE_ASC.name) ?: AudioSortOption.TITLE_ASC.name
        val audioSortOpt = try { AudioSortOption.valueOf(savedAudioSort) } catch (_: Exception) { AudioSortOption.TITLE_ASC }
        val visualizerStyle = try { VisualizerStyle.valueOf(savedVisualizer).normalized() } catch (_: Exception) { VisualizerStyle.NONE }

        val showThumbs = prefs.getBoolean("show_thumbnails", true)
        val thumbSize = prefs.getString("thumbnail_size", "M") ?: "M"
        val showSize = prefs.getBoolean("show_file_size_badge", true)
        val showDur = prefs.getBoolean("show_duration_badge", true)
        val showRes = prefs.getBoolean("show_resolution_badge", true)
        val showVidName = prefs.getBoolean("show_video_name", true)
        val showVidFmt = prefs.getBoolean("show_video_format", true)
        val showVidFld = prefs.getBoolean("show_video_folder", true)
        val showMusName = prefs.getBoolean("show_music_name", true)
        val showContWatch = prefs.getBoolean("show_continue_watching", true)
        val showLastPlayed = prefs.getBoolean("show_last_played_card", true)
        val showSidebar = prefs.getBoolean("show_media_sidebar", true)
        val landTabPos = prefs.getString("landscape_tab_position", "LEFT") ?: "LEFT"
        val exclVidFolders = prefs.getStringSet("excluded_video_folders", emptySet()) ?: emptySet()
        val exclShortsFolders = prefs.getStringSet("excluded_shorts_folders", emptySet()) ?: emptySet()
        val defaultShortcuts = listOf("SUBTITLE", "AUDIO", "SPEED", "SCREENSHOT", "ROTATE", "FRAME_STEP", "PIP", "ENHANCER", "CHAPTERS", "EQ", "LOOP_AB", "SLEEP", "BG_AUDIO", "MIRROR", "REPEAT")
        val savedShortcutStr = prefs.getString("video_player_shortcut_order", null)
        val shortcutOrder = if (!savedShortcutStr.isNullOrBlank()) {
            val parsed = savedShortcutStr.split(",").filter { it.isNotBlank() && it != "LOCK" && it != "DECODER" && it != "OPEN_SHORT" }
            (parsed + defaultShortcuts).distinct()
        } else {
            defaultShortcuts
        }
        val savedEnabledCodecs = prefs.getStringSet("enabled_codec_ids", null)?.takeIf { it.isNotEmpty() }
            ?: CodecRegistry.defaultEnabledIds
        val savedDecPriorityStr = prefs.getString("decoder_priority_order", null)
        val savedDecPriority = if (!savedDecPriorityStr.isNullOrBlank()) {
            (savedDecPriorityStr.split("|").filter { it.isNotBlank() } + CodecRegistry.defaultDecoderPriority).distinct()
        } else {
            CodecRegistry.defaultDecoderPriority
        }
        val savedStartupBehaviorStr = prefs.getString("startup_behavior", StartupBehavior.SHOW_LIBRARY.name) ?: StartupBehavior.SHOW_LIBRARY.name
        val savedStartupBehavior = try { StartupBehavior.valueOf(savedStartupBehaviorStr) } catch (_: Exception) { StartupBehavior.SHOW_LIBRARY }
        val prefAudioLang = prefs.getString("preferred_audio_lang", "Auto") ?: "Auto"
        val prefSubLang = prefs.getString("preferred_sub_lang", "Auto") ?: "Auto"
        val subCharset = prefs.getString("subtitle_encoding_charset", "Auto") ?: "Auto"
        val subFontFallback = prefs.getString("subtitle_font_fallback", "System Sans") ?: "System Sans"
        val sleepFadeOut = prefs.getBoolean("sleep_timer_fade_out", true)
        val netBufMs = prefs.getInt("network_buffer_ms", 90000).coerceIn(5000, 300000)
        val netCacheMb = prefs.getInt("network_cache_mb", 128).coerceIn(16, 2048)
        val netReconn = prefs.getInt("network_reconnect_attempts", 3).coerceIn(0, 15)
        val netProxy = prefs.getString("network_proxy", "") ?: ""
        val netHeaders = prefs.getString("network_custom_headers", "") ?: ""
        val hdrEnabled = prefs.getBoolean("video_hdr_enabled", false)
        val dvEnabled = prefs.getBoolean("video_dolby_vision_enabled", false)
        val colorRangeStr = prefs.getString("video_color_range", VideoColorRange.AUTO.name) ?: VideoColorRange.AUTO.name
        val colorRange = try { VideoColorRange.valueOf(colorRangeStr) } catch (_: Exception) { VideoColorRange.AUTO }
        val colorSpaceStr = prefs.getString("video_color_space", VideoColorSpace.AUTO.name) ?: VideoColorSpace.AUTO.name
        val colorSpace = try { VideoColorSpace.valueOf(colorSpaceStr) } catch (_: Exception) { VideoColorSpace.AUTO }
        val deinterlace = prefs.getBoolean("video_deinterlace", false)
        val denoise = prefs.getFloat("video_denoise", 0f)
        val deband = prefs.getBoolean("video_deband", false)
        val savedEngineStr = prefs.getString("default_engine_mode", PlaybackEngineMode.AUTO.name) ?: PlaybackEngineMode.AUTO.name
        val savedEngineMode = PlaybackEngineMode.fromSavedKey(savedEngineStr)
        val loadedEnhancer = VideoEnhancerConfig(
            isEnabled = prefs.getBoolean("video_enhancer_enabled", false),
            preset = runCatching { VideoEnhancerPreset.valueOf(prefs.getString("video_enhancer_preset", VideoEnhancerPreset.VIVID.name) ?: VideoEnhancerPreset.VIVID.name) }.getOrDefault(VideoEnhancerPreset.VIVID),
            hdrEnabled = hdrEnabled,
            dolbyVisionEnabled = dvEnabled,
            colorRange = colorRange,
            colorSpace = colorSpace,
            deinterlaceEnabled = deinterlace,
            denoiseLevel = denoise,
            debandEnabled = deband
        )
        val loadedPerFolderModes = loadPerFolderModesFromPrefs(prefs)
        val loadedPerFolderCols = loadPerFolderColsFromPrefs(prefs)
        val defSpeed = prefs.getFloat("default_playback_speed", 1.0f)
        val defAspectStr = prefs.getString("default_aspect_ratio", AspectRatioMode.FIT.name) ?: AspectRatioMode.FIT.name
        val defAspect = try { AspectRatioMode.valueOf(defAspectStr) } catch (_: Exception) { AspectRatioMode.FIT }
        val resumePb = prefs.getBoolean("resume_playback", true)
        val autoNext = prefs.getBoolean("auto_play_next", true)
        val swipeGest = prefs.getBoolean("swipe_gestures_enabled", true)
        val seekSec = prefs.getInt("double_tap_seek_seconds", 10)
        val remBright = prefs.getBoolean("remember_brightness", true)
        val subDef = prefs.getBoolean("subtitle_default_enabled", false)
        val subSize = prefs.getString("subtitle_default_size", "M") ?: "M"
        val autoPip = prefs.getBoolean("auto_pip_enabled", true)
        val keepScreen = prefs.getBoolean("keep_screen_on", true)
        val defShuff = prefs.getBoolean("default_shuffle", false)
        val defRep = prefs.getBoolean("default_repeat", false)
        val crossfade = prefs.getInt("crossfade_seconds", 0)
        val sleepTimer = prefs.getInt("default_sleep_timer_minutes", 0)
        val minTrackLen = prefs.getInt("min_track_length_seconds", 0)
        val startTabStr = prefs.getString("default_start_tab", HomeSection.VIDEOS.name) ?: HomeSection.VIDEOS.name
        val rawStartTab = try { HomeSection.valueOf(startTabStr) } catch (_: Exception) { HomeSection.VIDEOS }
        val startTab = if (rawStartTab == HomeSection.VIDEOS && savedFolderLocked) HomeSection.FOLDERS else rawStartTab
        val appLang = prefs.getString("app_language", "System Default") ?: "System Default"
        val hideSys = prefs.getBoolean("hide_system_folders", true)
        val miniPlayerEnabled = prefs.getBoolean("mini_player_enabled", true)
        val showStories = prefs.getBoolean("show_stories_row", true)
        val storiesMaxLen = prefs.getInt("stories_max_length_sec", 60)
        val shortsFullScreen = prefs.getBoolean("shorts_default_fullscreen", true)
        val hideShortsAll = prefs.getBoolean("hide_shorts_from_all_videos", true)
        val autoShuffleSh = prefs.getBoolean("auto_shuffle_shorts", true)
        val autoMusicSilentSh = prefs.getBoolean("auto_music_silent_shorts", false)
        val shortsAutoScroll = prefs.getBoolean("shorts_auto_scroll_next", true)
        val shortsLoopStr = prefs.getString("shorts_loop_mode", "AUTO") ?: "AUTO"
        val shortsIncludeWa = prefs.getBoolean("include_whatsapp_in_shorts", true)
        val vaultPin = com.kclab.kcplayer.util.VaultPinSecurity.uiSentinelIfConfigured(app)
        val vaultBio = prefs.getBoolean("private_vault_biometric", true)
        val defaultUpdateJsonUrl = "https://raw.githubusercontent.com/sujeetg563/KC-Player/main/version.json"
        val rawSavedUpdateUrl = prefs.getString("app_update_json_url", null)?.trim().orEmpty()
        val savedUpdateJsonUrl = when {
            rawSavedUpdateUrl.isBlank() -> defaultUpdateJsonUrl
            rawSavedUpdateUrl.contains("sujeetg563/KC-Player-1.0.0", ignoreCase = true) -> {
                rawSavedUpdateUrl.replace("KC-Player-1.0.0", "KC-Player", ignoreCase = true).also { migrated ->
                    prefs.edit().putString("app_update_json_url", migrated).apply()
                }
            }
            else -> rawSavedUpdateUrl
        }
        val savedDirectApkUrl = prefs.getString("custom_direct_apk_url", "") ?: ""
        val savedStatusFolderUri = prefs.getString("whatsapp_status_folder_uri", null)
        val volSens = prefs.getFloat("volume_gesture_sensitivity", 1.0f)
        val briSens = prefs.getFloat("brightness_gesture_sensitivity", 1.0f)
        val seekSens = prefs.getFloat("seek_gesture_sensitivity", 1.0f)
        val vidAssist = prefs.getBoolean("video_assistant_enabled", true)
        val prefExt = prefs.getBoolean("prefer_extension_renderer", true)
        val frameDrop = prefs.getBoolean("allow_frame_drop", true)
        val audOffload = prefs.getBoolean("audio_offload_enabled", false)
        val fastSeekLong = prefs.getBoolean("fast_seek_long_videos", true)
        val decThreads = prefs.getInt("decoder_threads_count", 4)
        val bufPreset = prefs.getString("buffer_size_preset", "Large (90s)") ?: "Large (90s)"
        val accelerate4k = prefs.getBoolean("accelerate_smooth_video", false)
        playbackManager.setAccelerateSmoothVideo(accelerate4k, reloadIfPlaying = false)
        val seenStories = prefs.getStringSet("seen_stories", emptySet()) ?: emptySet()
        val storyMuted = prefs.getBoolean("is_story_muted", false)
        val recentUrls = prefs.getStringSet("recent_stream_urls", emptySet())?.toList() ?: emptyList()
        val savedLyricsEnabled = prefs.getBoolean("is_lyrics_enabled", false)
        val initialVolumePercent = runCatching {
            val am = app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0.8f)
        val showStartupPerms = false

        val savedUserName = prefs.getString("user_name", "") ?: ""
        val savedUserPhotoUri = prefs.getString("user_photo_uri", null)
        val savedRecentTools = prefs.getString("recent_tools", "")
            ?.split(",")
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val savedToolsOrder = prefs.getString("tools_grid_order", "")
            ?.split(",")
            ?.filter { it.isNotBlank() }
            .orEmpty()
        val defaultDlDir = com.kclab.kcplayer.util.KCStorageManager.getDefaultFeatureDir(
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
        ).absolutePath
        val savedDlPath = com.kclab.kcplayer.util.KCStorageManager.getFeaturePathDisplay(
            app,
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
        ).ifBlank { defaultDlDir }
        val savedDlQuality = prefs.getString("download_default_quality", "BEST_MP4") ?: "BEST_MP4"
        val savedDlWifiOnly = prefs.getBoolean("download_wifi_only", false)
        val savedDlEmbedMeta = prefs.getBoolean("download_embed_metadata", true)

        _uiState.value = _uiState.value.copy(
            userName = savedUserName,
            userPhotoUri = savedUserPhotoUri,
            recentTools = savedRecentTools,
            toolsOrder = savedToolsOrder,
            downloadPath = savedDlPath,
            downloadDefaultQuality = savedDlQuality,
            downloadWifiOnly = savedDlWifiOnly,
            downloadEmbedMetadata = savedDlEmbedMeta,
            themeMode = themeMode,
            amoledBlackEnabled = themeMode == ThemeMode.DARK,
            accentColor = accentOption,
            gradientColor = gradientOption,
            customThemeHexConfig = CustomThemeHexConfig(
                customAccentHex = savedCustomAccentHex,
                customGradientStartHex = savedCustomGradStartHex,
                customGradientEndHex = savedCustomGradEndHex
            ),
            selectedTheme = theme,
            currentSection = startTab,
            showStartupPermissionsSheet = showStartupPerms,
            volumePercent = initialVolumePercent,
            whatsappStatusFolderUri = savedStatusFolderUri,
            recentStreamUrls = recentUrls,
            videoViewMode = videoMode,
            videoGridColumns = savedVideoColumns,
            videoSortOption = videoSortOpt,
            isFolderLayoutLocked = savedFolderLocked,
            folderViewMode = folderMode,
            folderGridColumns = savedFolderCols,
            perFolderViewModes = loadedPerFolderModes,
            perFolderGridColumns = loadedPerFolderCols,
            hasAskedStoragePermission = hasAskedPerm,
            audioViewMode = audioMode,
            audioGridColumns = savedColumns,
            audioSortOption = audioSortOpt,
            isBackgroundVideoEnabled = savedBgVideo,
            visualizerStyle = visualizerStyle,
            showThumbnails = showThumbs,
            thumbnailSize = thumbSize,
            showFileSizeBadge = showSize,
            showDurationBadge = showDur,
            showResolutionBadge = showRes,
            showVideoName = showVidName,
            showVideoFormat = showVidFmt,
            showVideoFolder = showVidFld,
            showMusicName = showMusName,
            showContinueWatching = showContWatch,
            showLastPlayedCard = showLastPlayed,
            showVideoTabAll = prefs.getBoolean("show_video_tab_all_v2", false),
            showVideoTabFavorites = prefs.getBoolean("show_video_tab_favorites_v2", false),
            showVideoTabHistory = prefs.getBoolean("show_video_tab_history_v2", false),
            showVideoTabPlaylists = prefs.getBoolean("show_video_tab_playlists_v2", false),
            showStatusBarInVideoPlayer = prefs.getBoolean("show_status_bar_in_video_player", false),
            useFloatingNavBar = prefs.getBoolean("use_floating_nav_bar", false),
            floatingNavConfig = FloatingNavBarConfig(
                glassStyle = prefs.getBoolean("floating_nav_glass_style", false),
                opacity = prefs.getFloat("floating_nav_opacity", 0.92f).coerceIn(0.25f, 1.0f),
                bottomMarginDp = prefs.getInt("floating_nav_bottom_margin_dp", 8).coerceIn(0, 36),
                horizontalMarginDp = prefs.getInt("floating_nav_horizontal_margin_dp", 14).coerceIn(8, 32),
                cornerRadiusDp = prefs.getInt("floating_nav_corner_radius_dp", 28).coerceIn(14, 34),
                showLabels = prefs.getBoolean("floating_nav_show_labels", true)
            ),
            isMiniPlayerExpandedPref = prefs.getBoolean("mini_player_expanded_pref", false),
            showBlurredCoverBg = prefs.getBoolean("show_blurred_cover_bg", true),
            showHiddenFiles = prefs.getBoolean("show_hidden_files", false),
            customization = AppCustomizationConfig(
                customisationEnabled = prefs.getBoolean("customisation_enabled", false),
                appFontKey = prefs.getString("custom_app_font_key", "plus_jakarta") ?: "plus_jakarta",
                appFontScale = prefs.getFloat("custom_app_font_scale", 1.0f).coerceIn(0.85f, 1.25f),
                appLogoStyle = com.kclab.kcplayer.ui.components.AppLogoStyle.fromKey(
                    prefs.getString("custom_app_logo_style", null)
                ),
                showTopBarLogo = prefs.getBoolean("custom_show_top_bar_logo", true),
                navBarIndicatorPill = false,
                navBarHeightDp = prefs.getInt("custom_nav_height_dp", 58).coerceIn(50, 72),
                audioAlbumArtStyle = AudioAlbumArtStyle.fromKey(
                    prefs.getString("custom_audio_album_art_style", null)
                )
            ),
            accelerateSmoothVideo = accelerate4k,
            showMediaSidebar = showSidebar,
            landscapeTabPosition = landTabPos,
            excludedVideoFolders = exclVidFolders,
            excludedShortsFolders = exclShortsFolders,
            videoPlayerShortcutOrder = shortcutOrder,
            defaultPlaybackSpeed = defSpeed,
            defaultAspectRatio = defAspect,
            resumePlayback = resumePb,
            autoPlayNext = autoNext,
            swipeGesturesEnabled = swipeGest,
            doubleTapSeekSeconds = seekSec,
            rememberBrightness = remBright,
            subtitleDefaultEnabled = subDef,
            subtitleDefaultSize = subSize,
            autoPipEnabled = autoPip,
            keepScreenOn = keepScreen,
            defaultShuffle = defShuff,
            defaultRepeat = defRep,
            crossfadeSeconds = crossfade,
            defaultSleepTimerMinutes = sleepTimer,
            minTrackLengthSeconds = minTrackLen,
            defaultStartTab = startTab,
            appLanguage = appLang,
            hideSystemFolders = hideSys,
            isMiniPlayerEnabled = miniPlayerEnabled,
            showStoriesRow = showStories,
            shortsPrefs = ShortsPrefsConfig(
                storiesMaxLengthSec = storiesMaxLen,
                shortsDefaultFullScreen = shortsFullScreen,
                hideShortsFromAllVideos = hideShortsAll,
                autoShuffleShorts = prefs.getBoolean("auto_shuffle_shorts", true),
                autoMusicSilentShorts = autoMusicSilentSh,
                shortsAutoScrollNext = shortsAutoScroll,
                shortsLoopMode = shortsLoopStr,
                includeWhatsappInShorts = shortsIncludeWa,
                shortsControlsAutoHideSec = prefs.getInt("shorts_controls_auto_hide_sec", 3),
                shortsShowProgressBar = prefs.getBoolean("shorts_show_progress_bar", true),
                shortsDoubleTapLikeEnabled = prefs.getBoolean("shorts_double_tap_like", true),
                shortsHold2xSpeedEnabled = prefs.getBoolean("shorts_hold_2x_speed", true)
            ),
            privateVaultPin = vaultPin,
            privateVaultBiometricEnabled = vaultBio,
            appUpdateJsonUrl = savedUpdateJsonUrl,
            customDirectApkUrl = savedDirectApkUrl,
            volumeGestureSensitivity = volSens,
            brightnessGestureSensitivity = briSens,
            seekGestureSensitivity = seekSens,
            videoAssistantEnabled = vidAssist,
            preferExtensionRenderer = prefExt,
            allowFrameDrop = frameDrop,
            audioOffloadEnabled = audOffload,
            fastSeekLongVideos = fastSeekLong,
            decoderThreadsCount = decThreads,
            bufferSizePreset = bufPreset,
            seenStoryIds = seenStories,
            isStoryMuted = storyMuted,
            isLyricsEnabled = savedLyricsEnabled,
            videoEnhancerConfig = loadedEnhancer,
            defaultEngineMode = savedEngineMode,
            enabledCodecIds = savedEnabledCodecs,
            decoderPriorityOrder = savedDecPriority,
            startupBehavior = savedStartupBehavior,
            preferredAudioLanguage = prefAudioLang,
            preferredSubtitleLanguage = prefSubLang,
            subtitleEncodingCharset = subCharset,
            subtitleFontFallback = subFontFallback,
            sleepTimerFadeOutEnabled = sleepFadeOut,
            networkProConfig = NetworkProConfig(
                bufferMs = netBufMs,
                cacheMb = netCacheMb,
                reconnectAttempts = netReconn,
                proxy = netProxy,
                customHeaders = netHeaders
            ),
            downloadMaxConcurrent = prefs.getInt("download_max_concurrent", 3).coerceIn(1, 5),
            downloadSpeedLimitMb = prefs.getFloat("download_speed_limit_mb", 0f).coerceAtLeast(0f),
            downloadCheckStorage = prefs.getBoolean("download_check_storage", true),
            isAdvancedSettingsMode = prefs.getBoolean("is_advanced_settings_mode", false),
            leftVerticalSwipeAction = runCatching {
                com.kclab.kcplayer.data.model.VerticalSwipeAction.valueOf(
                    prefs.getString("left_vertical_swipe_action", "BRIGHTNESS") ?: "BRIGHTNESS"
                )
            }.getOrDefault(com.kclab.kcplayer.data.model.VerticalSwipeAction.BRIGHTNESS),
            rightVerticalSwipeAction = runCatching {
                com.kclab.kcplayer.data.model.VerticalSwipeAction.valueOf(
                    prefs.getString("right_vertical_swipe_action", "VOLUME") ?: "VOLUME"
                )
            }.getOrDefault(com.kclab.kcplayer.data.model.VerticalSwipeAction.VOLUME),
            longPressSpeed = prefs.getFloat("long_press_speed", 2.0f).coerceIn(1.25f, 4.0f),
            osdShowClock = prefs.getBoolean("osd_show_clock", true),
            osdShowBattery = prefs.getBoolean("osd_show_battery", true),
            osdShowDecoderBadge = prefs.getBoolean("osd_show_decoder_badge", false),
            autoPauseOnHeadphoneUnplug = prefs.getBoolean("auto_pause_headphone_unplug", true),
            audioFocusBehavior = runCatching {
                com.kclab.kcplayer.data.model.AudioFocusBehavior.valueOf(
                    prefs.getString("audio_focus_behavior", "PAUSE") ?: "PAUSE"
                )
            }.getOrDefault(com.kclab.kcplayer.data.model.AudioFocusBehavior.PAUSE),
            maxVolumeBoostPercent = prefs.getInt("max_volume_boost_percent", 200).coerceIn(100, 200),
            playerOrientationMode = runCatching {
                com.kclab.kcplayer.data.model.PlayerOrientationMode.valueOf(
                    prefs.getString("player_orientation_mode", "AUTO_SENSOR") ?: "AUTO_SENSOR"
                )
            }.getOrDefault(com.kclab.kcplayer.data.model.PlayerOrientationMode.AUTO_SENSOR),
            defaultResumeMode = runCatching {
                val defaultName = if (resumePb) "ALWAYS_RESUME" else "ALWAYS_START_OVER"
                com.kclab.kcplayer.data.model.ResumePlaybackMode.valueOf(
                    prefs.getString("default_resume_mode", defaultName) ?: defaultName
                )
            }.getOrDefault(com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_RESUME),
            folderFilterMode = prefs.getString("folder_filter_mode", "BLACKLIST") ?: "BLACKLIST",
            whitelistedVideoFolders = prefs.getStringSet("whitelisted_video_folders", emptySet()) ?: emptySet(),
            autoHideShortClipsUnder10s = prefs.getBoolean("auto_hide_short_clips_10s", false),
            autoHideSmallClipsUnder5Mb = prefs.getBoolean("auto_hide_small_clips_5mb", false),
            lockedVideoIds = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(app),
            hasStoragePermission = com.kclab.kcplayer.util.SystemPermissionHelper.hasDefaultFileAccess(app),
            hasCompletedInitialLoad = mediaRepository.getInitialCachedVideos().isNotEmpty() ||
                mediaRepository.getInitialCachedAudios().isNotEmpty()
        )
        playbackManager.setBackgroundVideoEnabled(savedBgVideo)
        playbackManager.setEngineMode(savedEngineMode, reloadIfPlaying = false)
        playbackManager.updateVideoEnhancer(loadedEnhancer)
        playbackManager.setSubtitleCharset(subCharset)
        playbackManager.applyTrackLanguagePreferences(prefAudioLang, prefSubLang)
        playbackManager.updateNetworkProConfig(netHeaders, netProxy)
        playbackManager.setAutoPauseOnHeadphoneUnplug(_uiState.value.autoPauseOnHeadphoneUnplug)
        playbackManager.setAudioFocusBehavior(_uiState.value.audioFocusBehavior)
        playbackManager.setMaxVolumeBoostPercent(_uiState.value.maxVolumeBoostPercent)
        playbackManager.setSubtitleTextSize(prefs.getFloat("subtitle_text_size_sp", 18f).coerceIn(12f, 36f))
        playbackManager.setSubtitleTextColor(prefs.getLong("subtitle_text_color_argb", 0xFFFFFFFFL))
        playbackManager.setSubtitleBackgroundOpacity(prefs.getFloat("subtitle_bg_opacity", 0.67f).coerceIn(0f, 1f))
        playbackManager.setSubtitleOutlineStroke(prefs.getBoolean("subtitle_outline_stroke", true))
        playbackManager.setSubtitleVerticalOffsetDp(prefs.getFloat("subtitle_vertical_offset_dp", 0f).coerceIn(-24f, 140f))
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { com.kclab.kcplayer.util.PlayerDataStore.saveShortcutOrder(app, shortcutOrder) }
        }

        playbackManager.shouldStopAtEndOfCurrentFile = {
            if (_uiState.value.sleepTimerEndOfFile) {
                _uiState.value = _uiState.value.copy(
                    sleepTimerEndOfFile = false,
                    activeSleepTimerMinutes = 0
                )
                true
            } else {
                false
            }
        }

        playbackManager.onTrackCompleted = { item ->
            app.applicationScope.launch(Dispatchers.IO) {
                mediaRepository.updateLastPosition(item.mediaId, item.durationMs, item.durationMs)
            }
        }

        playbackManager.onPositionUpdated = { item, pos ->
            val duration = playbackManager.playbackState.value.durationMs
            app.applicationScope.launch(Dispatchers.IO) {
                mediaRepository.updateLastPosition(item.mediaId, pos, duration)
            }
        }

        // Offload heavy JSON/SharedPreferences deserialization & disk checks strictly onto Dispatchers.IO to eliminate launch ANRs
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { mediaRepository.warmUpFromRoom() }
            val hasWarmCache = mediaRepository.getInitialCachedVideos().isNotEmpty() ||
                mediaRepository.getInitialCachedAudios().isNotEmpty()
            val loadedChapters = loadChaptersFromRoomAndPrefs(prefs)
            val loadedBookmarks = loadBookmarksFromPrefs(prefs)
            val loadedPlaylists = loadPlaylistsFromPrefs(prefs)
            val loadedLyrics = loadLyricsFromPrefs(prefs)
            val loadedGenres = loadGenresFromPrefs(prefs)
            val loadedIntroSkips = loadLearnedIntroSkipsFromPrefs(prefs)
            val artPrefs = app.getSharedPreferences("kc_category_artwork", android.content.Context.MODE_PRIVATE)
            val loadedCategoryArtworks = artPrefs.all.mapNotNull { (k, v) -> (v as? String)?.takeIf { it.isNotBlank() }?.let { k to it } }.toMap()
            val verifiedStatusUri = verifyPersistedStatusUri(savedStatusFolderUri)
            val loadedCloudAccounts = com.kclab.kcplayer.util.CloudAndBackupManager.loadAccounts(app)
            val loadedLastBackup = com.kclab.kcplayer.util.CloudAndBackupManager.getLastBackupTimestamp(app)
            val loadedCloudMedia = com.kclab.kcplayer.util.CloudAndBackupManager.loadCachedCloudMedia(app)
            com.kclab.kcplayer.downloader.DownloadProgressHub.initHistory(app)
            _cloudMediaItems.value = loadedCloudMedia
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    whatsappStatusFolderUri = verifiedStatusUri,
                    learnedFolderIntroSkips = loadedIntroSkips,
                    videoChapters = loadedChapters,
                    savedVideoBookmarks = loadedBookmarks,
                    userPlaylists = loadedPlaylists,
                    customLyrics = loadedLyrics,
                    customAudioGenres = loadedGenres,
                    categoryArtworks = loadedCategoryArtworks,
                    cloudAccounts = loadedCloudAccounts,
                    lastCloudBackupMs = loadedLastBackup,
                    hasCompletedInitialLoad = _uiState.value.hasCompletedInitialLoad || hasWarmCache
                )
            }
        }

        viewModelScope.launch {
            com.kclab.kcplayer.downloader.DownloadProgressHub.tasks.collect { activeTasks ->
                _uiState.value = _uiState.value.copy(downloadTasks = activeTasks)
            }
        }
        viewModelScope.launch {
            com.kclab.kcplayer.downloader.DownloadProgressHub.completedFileTick.collect { tick ->
                if (tick > 0L) scanAllMedia()
            }
        }
        viewModelScope.launch {
            playbackManager.playbackState.collect { pState ->
                val cur = pState.currentItem
                if (cur != null && pState.embeddedChapters.isNotEmpty()) {
                    mergeDiscoveredChaptersForVideo(cur.mediaId, pState.embeddedChapters)
                }
            }
        }
        _uiState.value = _uiState.value.copy(
            learnedQShotCount = com.kclab.kcplayer.util.QShotPreferenceScorer.getTrackedItemsCount(app)
        )

        scanAllMedia()

        // Silent 24-hour throttled in-app update check after initial startup settles
        viewModelScope.launch {
            kotlinx.coroutines.delay(5000L)
            if (inAppUpdaterManager.shouldRunAutoCheckNow()) {
                checkForAppUpdate(openDialog = true, silent = true)
            }
        }
    }

    private val sectionBackStack = ArrayDeque<HomeSection>()

    fun setSection(section: HomeSection) {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
        }
        val targetSection = when (section) {
            HomeSection.HOME -> if (_uiState.value.isFolderLayoutLocked) HomeSection.FOLDERS else HomeSection.VIDEOS
            HomeSection.VIDEOS -> if (_uiState.value.isFolderLayoutLocked) HomeSection.FOLDERS else HomeSection.VIDEOS
            HomeSection.OTHERS, HomeSection.MEDIA_TOOLS -> HomeSection.TOOLS
            else -> section
        }
        subPageBackStack.clear()
        if (_uiState.value.currentSection != targetSection) {
            sectionBackStack.addLast(_uiState.value.currentSection)
        }
        _uiState.value = _uiState.value.copy(
            currentSection = targetSection,
            currentSubPage = SubPage.NONE,
            isAudioPlayerOpen = false,
            isAboutScreenOpen = false,
            isPrivateVaultUnlocked = false
        )
    }

    fun toggleFolderLayoutLock(forceEnabled: Boolean? = null) {
        val next = forceEnabled ?: !_uiState.value.isFolderLayoutLocked
        val nextSection = if (next) {
            HomeSection.FOLDERS
        } else {
            HomeSection.VIDEOS
        }
        sectionBackStack.removeAll { it == HomeSection.FOLDERS || it == HomeSection.VIDEOS }
        _uiState.value = _uiState.value.copy(
            isFolderLayoutLocked = next,
            currentSection = nextSection,
            selectedFolder = null,
            currentSubPage = SubPage.NONE
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("is_folder_layout_locked_v2", next).apply()
    }

    fun setFolderViewMode(mode: VideoViewMode) {
        _uiState.value = _uiState.value.copy(folderViewMode = mode)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("folder_view_mode_v2", mode.name).apply()
    }

    fun toggleFolderViewMode() {
        val next = if (_uiState.value.folderViewMode == VideoViewMode.GRID) VideoViewMode.LIST else VideoViewMode.GRID
        setFolderViewMode(next)
    }

    fun setFolderGridColumns(cols: Int) {
        val clamped = cols.coerceIn(3, 6)
        _uiState.value = _uiState.value.copy(folderGridColumns = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("folder_grid_columns", clamped).apply()
    }

    fun cycleFolderGridColumns(isLandscape: Boolean = false) {
        val current = _uiState.value.folderGridColumns
        val next = if (isLandscape) {
            when (current) {
                4 -> 5
                5 -> 6
                else -> 4
            }
        } else {
            when (current) {
                3 -> 4
                4 -> 5
                else -> 3
            }
        }
        setFolderGridColumns(next)
    }

    fun setBackgroundProcessRunning(running: Boolean) {
        _uiState.value = _uiState.value.copy(isBackgroundProcessRunning = running)
    }

    fun setShowMediaSidebar(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            showMediaSidebar = enabled,
            isMediaSidebarExpanded = if (!enabled) false else _uiState.value.isMediaSidebarExpanded
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_media_sidebar", enabled).apply()
    }

    fun setMediaSidebarExpanded(expanded: Boolean) {
        _uiState.value = _uiState.value.copy(isMediaSidebarExpanded = expanded)
    }

    fun toggleMediaSidebarExpanded() {
        _uiState.value = _uiState.value.copy(isMediaSidebarExpanded = !_uiState.value.isMediaSidebarExpanded)
    }

    fun toggleFolderSelection(folderName: String) {
        val current = _uiState.value.selectedFolderNames.toMutableSet()
        if (!current.add(folderName)) {
            current.remove(folderName)
        }
        _uiState.value = _uiState.value.copy(selectedFolderNames = current)
    }

    fun selectAllFolders(names: List<String>) {
        _uiState.value = _uiState.value.copy(selectedFolderNames = names.toSet())
    }

    fun clearFolderSelection() {
        _uiState.value = _uiState.value.copy(selectedFolderNames = emptySet())
    }

    fun hideSelectedFolders(overrideNames: Set<String>? = null) {
        val toHide = overrideNames ?: _uiState.value.selectedFolderNames
        if (toHide.isEmpty()) return
        val updated = _uiState.value.excludedVideoFolders + toHide
        _uiState.value = _uiState.value.copy(
            excludedVideoFolders = updated,
            selectedFolderNames = emptySet()
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("excluded_video_folders", updated).apply()
    }

    fun playSelectedFolders(allVideosList: List<MediaItem>, overrideNames: Set<String>? = null) {
        val selected = overrideNames ?: _uiState.value.selectedFolderNames
        if (selected.isEmpty()) return
        val matching = allVideosList.filter { selected.contains(it.folderName) }
        _uiState.value = _uiState.value.copy(selectedFolderNames = emptySet())
        if (matching.isNotEmpty()) {
            playVideoInList(
                clickedVideo = matching.first(),
                videoList = matching,
                resume = false,
                sourceType = QueueSourceType.FOLDER,
                sourceLabel = if (selected.size == 1) selected.first() else "${selected.size} Folders"
            )
        }
    }

    fun deleteSelectedFolders(allVideosList: List<MediaItem>, overrideNames: Set<String>? = null) {
        val selected = overrideNames ?: _uiState.value.selectedFolderNames
        if (selected.isEmpty()) return
        val items = allVideosList.filter { selected.contains(it.folderName) }
        _uiState.value = _uiState.value.copy(selectedFolderNames = emptySet())
        if (items.isEmpty()) return
        viewModelScope.launch {
            val batchResult = mediaRepository.deleteBatchMediaSystemLevel(items)
            batchResult.deletedIds.forEach { id -> removeItemFromActiveQueue(id) }
            if (batchResult.needsBroadStorageAccess && !com.kclab.kcplayer.util.SystemPermissionHelper.hasBroadStorageAccess(app)) {
                com.kclab.kcplayer.util.SystemPermissionHelper.requestBroadStorageAccess(app)
            }
            if (batchResult.intentSender != null && batchResult.pendingApprovalItems.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    pendingDeleteItem = batchResult.pendingApprovalItems.first(),
                    pendingDeleteItems = batchResult.pendingApprovalItems,
                    pendingDeleteIntentSender = batchResult.intentSender
                )
            }
        }
    }

    private fun loadPerFolderModesFromPrefs(prefs: android.content.SharedPreferences): Map<String, String> {
        val raw = prefs.getStringSet("per_folder_view_modes", emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            val idx = entry.indexOf("::MODE::")
            if (idx > 0) entry.substring(0, idx) to entry.substring(idx + 8) else null
        }.toMap()
    }

    private fun loadPerFolderColsFromPrefs(prefs: android.content.SharedPreferences): Map<String, Int> {
        val raw = prefs.getStringSet("per_folder_grid_cols", emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            val idx = entry.indexOf("::COLS::")
            if (idx > 0) {
                val c = entry.substring(idx + 8).toIntOrNull() ?: return@mapNotNull null
                entry.substring(0, idx) to c
            } else null
        }.toMap()
    }

    fun setPerFolderViewMode(scopeKey: String, modeName: String) {
        val updated = _uiState.value.perFolderViewModes.toMutableMap()
        updated[scopeKey] = modeName
        _uiState.value = _uiState.value.copy(perFolderViewModes = updated)
        val entries = updated.map { (k, v) -> "$k::MODE::$v" }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("per_folder_view_modes", entries).apply()
    }

    fun togglePerFolderViewMode(scopeKey: String, defaultIsGrid: Boolean) {
        val current = _uiState.value.perFolderViewModes[scopeKey]
        val isCurrentlyGrid = when (current) {
            "GRID" -> true
            "LIST" -> false
            else -> defaultIsGrid
        }
        setPerFolderViewMode(scopeKey, if (isCurrentlyGrid) "LIST" else "GRID")
    }

    fun setPerFolderGridColumns(scopeKey: String, columns: Int) {
        val clamped = columns.coerceIn(2, 6)
        val updated = _uiState.value.perFolderGridColumns.toMutableMap()
        updated[scopeKey] = clamped
        _uiState.value = _uiState.value.copy(perFolderGridColumns = updated)
        val entries = updated.map { (k, v) -> "$k::COLS::$v" }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("per_folder_grid_cols", entries).apply()
    }

    fun cyclePerFolderGridColumns(scopeKey: String, currentColumns: Int, isLandscape: Boolean = false) {
        val next = if (isLandscape) {
            when (currentColumns) {
                4 -> 5
                5 -> 6
                else -> 4
            }
        } else {
            when (currentColumns) {
                2 -> 3
                3 -> 4
                else -> 2
            }
        }
        setPerFolderGridColumns(scopeKey, next)
    }

    fun toggleMediaSelection(mediaId: String) {
        val current = _uiState.value.selectedMediaIds.toMutableSet()
        if (!current.add(mediaId)) {
            current.remove(mediaId)
        }
        _uiState.value = _uiState.value.copy(selectedMediaIds = current)
    }

    fun selectAllMedia(mediaIds: List<String>) {
        _uiState.value = _uiState.value.copy(selectedMediaIds = mediaIds.toSet())
    }

    fun clearMediaSelection() {
        _uiState.value = _uiState.value.copy(selectedMediaIds = emptySet())
    }

    fun clearSelection() {
        clearMediaSelection()
    }

    fun deleteSelectedMedia(items: List<MediaItem>, overrideIds: Set<String>? = null) {
        val ids = overrideIds ?: _uiState.value.selectedMediaIds
        val toDelete = items.filter { ids.contains(it.id) }.distinctBy { it.id }
        _uiState.value = _uiState.value.copy(selectedMediaIds = emptySet())
        if (toDelete.isEmpty()) return
        viewModelScope.launch {
            val batchResult = mediaRepository.deleteBatchMediaSystemLevel(toDelete)
            batchResult.deletedIds.forEach { id -> removeItemFromActiveQueue(id) }
            if (batchResult.needsBroadStorageAccess && !com.kclab.kcplayer.util.SystemPermissionHelper.hasBroadStorageAccess(app)) {
                com.kclab.kcplayer.util.SystemPermissionHelper.requestBroadStorageAccess(app)
            }
            if (batchResult.intentSender != null && batchResult.pendingApprovalItems.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    pendingDeleteItem = batchResult.pendingApprovalItems.first(),
                    pendingDeleteItems = batchResult.pendingApprovalItems,
                    pendingDeleteIntentSender = batchResult.intentSender
                )
            }
        }
    }

    fun onSystemDeleteApproved(approved: Boolean) {
        val pendingSingle = _uiState.value.pendingDeleteItem
        val pendingBatch = _uiState.value.pendingDeleteItems
        val itemsToFinalize = if (pendingBatch.isNotEmpty()) pendingBatch else listOfNotNull(pendingSingle)
        _uiState.value = _uiState.value.copy(
            pendingDeleteItem = null,
            pendingDeleteItems = emptyList(),
            pendingDeleteIntentSender = null
        )
        if (approved && itemsToFinalize.isNotEmpty()) {
            viewModelScope.launch {
                for (item in itemsToFinalize) {
                    runCatching {
                        if (com.kclab.kcplayer.util.VideoLockManager.isVideoLocked(app, item.id)) {
                            com.kclab.kcplayer.util.VideoLockManager.unlockVideo(app, item)
                        }
                    }
                    mediaRepository.removeMediaRecordOnly(item.id)
                    removeItemFromActiveQueue(item.id)
                }
                _uiState.value = _uiState.value.copy(
                    lockedVideoIds = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(app)
                )
            }
        }
    }

    fun dismissStartupPermissionsSheet() {
        _uiState.value = _uiState.value.copy(showStartupPermissionsSheet = false)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("has_completed_startup_permissions", true).apply()
    }

    fun openStartupPermissionsSheet() {
        _uiState.value = _uiState.value.copy(showStartupPermissionsSheet = true)
    }

    internal var pendingPrivateVaultBatch: List<MediaItem> = emptyList()

    fun makeSelectedMediaPrivate(items: List<MediaItem>, overrideIds: Set<String>? = null) {
        val ids = overrideIds ?: _uiState.value.selectedMediaIds
        val toHide = items.filter { ids.contains(it.id) && it.mediaType == MediaType.VIDEO }
        if (toHide.isEmpty()) return
        _uiState.value = _uiState.value.copy(selectedMediaIds = emptySet())
        pendingPrivateVaultBatch = toHide
        _uiState.value = _uiState.value.copy(
            pendingVideoLockTarget = toHide.first(),
            pendingVideoLockAction = "MAKE_PRIVATE"
        )
    }

    fun hideSelectedMedia(items: List<MediaItem>, overrideIds: Set<String>? = null) {
        makeSelectedMediaPrivate(items, overrideIds)
    }

    fun renameMediaItem(media: MediaItem, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            mediaRepository.renameMedia(media.id, clean)
        }
    }

    fun switchTabBySwipe(direction: Int) {
        val tabs = HomeSection.bottomTabs
        val currentNormalized = when (_uiState.value.currentSection) {
            HomeSection.HOME, HomeSection.FOLDERS -> HomeSection.VIDEOS
            HomeSection.OTHERS, HomeSection.MEDIA_TOOLS -> HomeSection.TOOLS
            else -> _uiState.value.currentSection
        }
        val currentIndex = tabs.indexOf(currentNormalized).coerceAtLeast(0)
        val nextIndex = (currentIndex + direction).coerceIn(0, tabs.size - 1)
        if (nextIndex != currentIndex) {
            setSection(tabs[nextIndex])
        }
    }

    fun setEngineMode(mode: PlaybackEngineMode) {
        playbackManager.setEngineMode(mode, reloadIfPlaying = true)
        val mappedDecoder = playbackManager.playbackState.value.decoderMode
        _uiState.value = _uiState.value.copy(
            defaultEngineMode = mode,
            defaultDecoderMode = mappedDecoder
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("default_engine_mode", mode.name)
            .putString("default_decoder_mode", mappedDecoder.name)
            .apply()
    }

    fun setDefaultDecoderMode(mode: DecoderMode) {
        val normalized = mode.normalized
        val mappedEngine = when (normalized) {
            DecoderMode.SW, DecoderMode.SOFTWARE -> PlaybackEngineMode.SW
            DecoderMode.SW_PRO -> PlaybackEngineMode.SW_PRO
            DecoderMode.HW, DecoderMode.HARDWARE, DecoderMode.HW_PLUS -> PlaybackEngineMode.HW
            DecoderMode.AUTO -> PlaybackEngineMode.AUTO
        }
        _uiState.value = _uiState.value.copy(
            defaultDecoderMode = normalized,
            defaultEngineMode = mappedEngine
        )
        playbackManager.setEngineMode(mappedEngine, reloadIfPlaying = true)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("default_decoder_mode", normalized.name)
            .putString("default_engine_mode", mappedEngine.name)
            .apply()
    }

    fun cycleDecoderMode(): DecoderMode {
        val next = playbackManager.cycleDecoderMode()
        val nextEngine = playbackManager.playbackState.value.engineMode
        _uiState.value = _uiState.value.copy(
            defaultDecoderMode = next,
            defaultEngineMode = nextEngine
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("default_decoder_mode", next.name)
            .putString("default_engine_mode", nextEngine.name)
            .apply()
        return next
    }

    fun setAccelerateSmoothVideo(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(accelerateSmoothVideo = enabled)
        playbackManager.setAccelerateSmoothVideo(enabled, reloadIfPlaying = true)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("accelerate_smooth_video", enabled).apply()
    }

    fun setVideoEnhancerEnabled(enabled: Boolean) {
        val updated = _uiState.value.videoEnhancerConfig.copy(isEnabled = enabled)
        _uiState.value = _uiState.value.copy(videoEnhancerConfig = updated)
        playbackManager.setVideoEnhancerEnabled(enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_enhancer_enabled", enabled).apply()
    }

    fun applyVideoEnhancerPreset(preset: VideoEnhancerPreset) {
        playbackManager.applyVideoEnhancerPreset(preset)
        val updated = playbackManager.playbackState.value.videoEnhancer
        _uiState.value = _uiState.value.copy(videoEnhancerConfig = updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("video_enhancer_enabled", updated.isEnabled)
            .putString("video_enhancer_preset", preset.name)
            .apply()
    }

    fun updateVideoEnhancer(config: VideoEnhancerConfig) {
        _uiState.value = _uiState.value.copy(videoEnhancerConfig = config)
        playbackManager.updateVideoEnhancer(config)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("video_enhancer_enabled", config.isEnabled)
            .putString("video_enhancer_preset", config.preset.name)
            .apply()
    }

    fun setGestureHelpDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isGestureHelpDialogVisible = visible)
    }

    fun setVideoEnhancerDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isVideoEnhancerDialogVisible = visible)
    }

    fun setSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun selectFolder(folder: String?) {
        _uiState.value = _uiState.value.copy(
            selectedFolder = folder,
            currentSubPage = SubPage.NONE,
            searchQuery = if (folder != null) "" else _uiState.value.searchQuery
        )
    }

    fun setStoragePermission(granted: Boolean) {
        val wasGranted = _uiState.value.hasStoragePermission
        _uiState.value = _uiState.value.copy(hasStoragePermission = granted)
        if (granted && (!wasGranted || (!_uiState.value.isScanning && allVideos.value.isEmpty()))) {
            scanAllMedia()
        }
    }

    fun scanDeviceVideos() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanning = true, scanCountMessage = null)
            var count = 0
            try {
                count = mediaRepository.scanDeviceVideos()
            } finally {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    hasCompletedInitialLoad = true,
                    scanCountMessage = when {
                        count == 1 -> "Discovered 1 local video"
                        count > 1 -> "Discovered $count local videos"
                        else -> "Scan finished"
                    }
                )
            }
        }
    }

    fun scanDeviceAudios() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanning = true, scanCountMessage = null)
            var count = 0
            try {
                count = mediaRepository.scanDeviceAudios()
            } finally {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    hasCompletedInitialLoad = true,
                    scanCountMessage = if (count > 0) "Discovered $count local songs" else "Music scan finished"
                )
            }
        }
    }

    fun scanAllMedia() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isScanning = true, scanCountMessage = null)
            var videos = 0
            var audios = 0
            try {
                val res = mediaRepository.scanAllLocalMedia()
                videos = res.first
                audios = res.second
            } finally {
                _uiState.value = _uiState.value.copy(
                    isScanning = false,
                    hasCompletedInitialLoad = true,
                    scanCountMessage = "Discovered $videos videos & $audios audio tracks"
                )
            }
        }
    }

    fun playVideoInList(
        clickedVideo: MediaItem,
        videoList: List<MediaItem>,
        resume: Boolean = true,
        customStartPositionMs: Long? = null,
        sourceType: QueueSourceType? = null,
        sourceLabel: String? = null,
        forceFullscreen: Boolean = false
    ) {
        val isTargetLocked = clickedVideo.id in _uiState.value.lockedVideoIds ||
            com.kclab.kcplayer.util.VideoLockManager.isVideoLocked(app, clickedVideo.id, clickedVideo.filePath)
        if (!forceFullscreen && !isTargetLocked && clickedVideo.durationMs in 1L..89_999L) {
            val shortQueue = videoList.filter { it.id == clickedVideo.id || it.durationMs in 1L..89_999L }
                .ifEmpty { listOf(clickedVideo) }
            val startIdx = shortQueue.indexOfFirst { it.id == clickedVideo.id }.coerceAtLeast(0)
            openStoryViewer(shortQueue, startIdx)
            return
        }
        if (isTargetLocked && authenticatedVideoIdForPlay != clickedVideo.id) {
            if (clickedVideo.id !in _uiState.value.lockedVideoIds) {
                _uiState.value = _uiState.value.copy(
                    lockedVideoIds = _uiState.value.lockedVideoIds + clickedVideo.id
                )
            }
            pendingLockedPlayVideo = clickedVideo
            pendingLockedPlayList = videoList
            pendingLockedResume = resume
            pendingLockedCustomStartPos = customStartPositionMs
            pendingLockedSourceType = sourceType
            pendingLockedSourceLabel = sourceLabel
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = clickedVideo,
                pendingVideoLockAction = "PLAY"
            )
            return
        }

        authenticatedVideoIdForPlay = null
        currentlyUnlockedForPlayback?.let { prev ->
            if (prev.id != clickedVideo.id) {
                com.kclab.kcplayer.util.VideoLockManager.reengageDiskLockIfNeeded(app, prev.id, prev.filePath)
            }
        }
        if (isTargetLocked) {
            val (allowed, ruleMsg) = com.kclab.kcplayer.util.VideoLockManager.checkAndConsumePlayRule(app, clickedVideo.id)
            if (!allowed) {
                android.widget.Toast.makeText(
                    app,
                    ruleMsg ?: "Locked video play limit or expiry reached",
                    android.widget.Toast.LENGTH_LONG
                ).show()
                return
            }
            if (!ruleMsg.isNullOrBlank()) {
                android.widget.Toast.makeText(app, ruleMsg, android.widget.Toast.LENGTH_SHORT).show()
            }
            com.kclab.kcplayer.util.VideoLockManager.temporarilyRestoreForKcPlayback(app, clickedVideo)
            currentlyUnlockedForPlayback = clickedVideo
        } else {
            currentlyUnlockedForPlayback = null
        }

        val currentLockedSet = _uiState.value.lockedVideoIds
        val effectiveVideoList = videoList.filter { it.id == clickedVideo.id || it.id !in currentLockedSet }
            .ifEmpty { listOf(clickedVideo) }

        viewModelScope.launch {
            AppLogger.log("INFO", "VideoPlayer", "Opened video: ${clickedVideo.title}")

            // Single audio source: when video starts, pause music and save music state
            val currentMedia = playbackState.value.currentItem
            if (currentMedia?.mediaType == MediaType.AUDIO) {
                wasMusicPlayingBeforeVideo = playbackState.value.isPlaying
                savedMusicQueue = _uiState.value.activeQueue
                savedMusicIndex = playbackState.value.currentQueueIndex
                savedMusicPositionMs = playbackState.value.positionMs
                playbackManager.pause()
            } else {
                wasMusicPlayingBeforeVideo = false
            }

            // Only hop to IO when vault items actually require decryption; normal local videos start immediately on single click
            val hasVaultItems = effectiveVideoList.any { it.isHidden || it.filePath.contains(".kc_private_vault") }
            val preparedVideoList = if (hasVaultItems) {
                kotlinx.coroutines.withContext(Dispatchers.IO) {
                    effectiveVideoList.map { media ->
                        if (media.isHidden || media.filePath.contains(".kc_private_vault")) {
                            com.kclab.kcplayer.util.VideoLockManager.prepareVaultVideoForPlayback(app, media)
                        } else {
                            media
                        }
                    }
                }
            } else {
                effectiveVideoList
            }

            val queueItems = preparedVideoList.mapIndexed { index, media ->
                QueueItem(
                    id = "video_${media.id}",
                    queueId = "video_active_queue",
                    mediaId = media.id,
                    title = media.title,
                    artistOrResolution = if (media.resolution.isNotBlank()) media.resolution else "${media.folderName} • ${media.format}",
                    uri = media.uri,
                    mediaType = media.mediaType,
                    durationMs = media.durationMs,
                    format = media.format,
                    orderIndex = index,
                    artworkUri = media.artworkUri,
                    album = media.album
                )
            }

            val startIndex = effectiveVideoList.indexOfFirst { it.id == clickedVideo.id }.coerceAtLeast(0)
            val hasResumeCandidate = resume && clickedVideo.lastPositionMs > 5000 && !clickedVideo.isWatched
            val resumeMode = _uiState.value.defaultResumeMode
            val startPos: Long = when {
                customStartPositionMs != null -> customStartPositionMs
                !hasResumeCandidate -> 0L
                resumeMode == com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_RESUME -> clickedVideo.lastPositionMs
                resumeMode == com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_START_OVER -> 0L
                resumeMode == com.kclab.kcplayer.data.model.ResumePlaybackMode.ASK -> 0L
                else -> clickedVideo.lastPositionMs
            }
            val askResumePromptPos: Long? = if (
                customStartPositionMs == null &&
                hasResumeCandidate &&
                resumeMode == com.kclab.kcplayer.data.model.ResumePlaybackMode.ASK
            ) clickedVideo.lastPositionMs else null

            val selectedFld = _uiState.value.selectedFolder
            val resolvedType = sourceType ?: if (selectedFld != null) QueueSourceType.FOLDER else QueueSourceType.ALL
            val resolvedLabel = sourceLabel ?: selectedFld ?: "All Videos"

            _uiState.value = _uiState.value.copy(
                activeQueue = queueItems,
                isVideoPlayerFullscreen = true,
                isFloatingVideoPopupActive = false,
                isAudioPlayerOpen = false,
                suggestedSubtitlePath = null,
                pendingResumePromptPosMs = askResumePromptPos
            )

            playbackManager.setQueue(
                queueItems,
                startIndex = startIndex,
                autoPlay = true,
                sourceType = resolvedType,
                sourceLabel = resolvedLabel
            )
            if (startPos > 0L) {
                playbackManager.seekTo(startPos)
            }

            // Record play history and scan sidecar subtitles in background so opening a video never blocks the click
            launch(Dispatchers.IO) {
                runCatching { mediaRepository.recordVideoPlayed(clickedVideo) }
                val sidecar = runCatching { mediaRepository.findSidecarSubtitle(clickedVideo.filePath) }.getOrNull()
                if (sidecar != null) {
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        if (playbackState.value.currentItem?.mediaId == clickedVideo.id) {
                            _uiState.value = _uiState.value.copy(suggestedSubtitlePath = sidecar)
                            if (_uiState.value.subtitleDefaultEnabled) {
                                playbackManager.loadExternalSubtitle(android.net.Uri.fromFile(java.io.File(sidecar)))
                            }
                        }
                    }
                }
            }
        }
    }

    fun playAudioInList(
        clickedAudio: MediaItem,
        audioList: List<MediaItem>,
        sourceType: QueueSourceType = QueueSourceType.ALL,
        sourceLabel: String = "All Music"
    ) {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
        }
        wasMusicPlayingBeforeVideo = false
        viewModelScope.launch {
            val queueItems = audioList.mapIndexed { index, media ->
                QueueItem(
                    id = "audio_${media.id}",
                    queueId = "audio_active_queue",
                    mediaId = media.id,
                    title = media.title,
                    artistOrResolution = if (media.artist.isNotBlank()) media.artist else "Unknown Artist",
                    uri = media.uri,
                    mediaType = media.mediaType,
                    durationMs = media.durationMs,
                    format = media.format,
                    orderIndex = index,
                    artworkUri = media.artworkUri,
                    album = media.album
                )
            }

            val startIndex = audioList.indexOfFirst { it.id == clickedAudio.id }.coerceAtLeast(0)

            val isMiniPlayerActive = playbackState.value.currentItem?.mediaType == MediaType.AUDIO &&
                !_uiState.value.isAudioPlayerOpen

            _uiState.value = _uiState.value.copy(
                activeQueue = queueItems,
                isAudioPlayerOpen = !isMiniPlayerActive,
                isVideoPlayerFullscreen = false,
                isFloatingVideoPopupActive = false
            )

            playbackManager.setQueue(
                queueItems,
                startIndex = startIndex,
                autoPlay = true,
                sourceType = sourceType,
                sourceLabel = sourceLabel
            )
        }
    }

    fun playMediaItem(media: MediaItem, resume: Boolean = true) {
        if (media.mediaType == MediaType.AUDIO) {
            val currentAudios = allAudios.value
            val list = if (currentAudios.any { it.id == media.id }) currentAudios else listOf(media)
            playAudioInList(media, list, QueueSourceType.ALL, "All Music")
        } else {
            val currentVideos = allVideos.value
            val list = if (currentVideos.any { it.id == media.id }) currentVideos else listOf(media)
            playVideoInList(media, list, resume, sourceType = QueueSourceType.ALL, sourceLabel = "All Videos")
        }
    }

    fun playFromPlaylist(
        clickedItem: MediaItem,
        playlistItems: List<MediaItem>,
        shuffle: Boolean = false,
        playlistName: String = "Playlist"
    ) {
        if (playlistItems.isEmpty()) return
        val orderedList = if (shuffle) playlistItems.shuffled() else playlistItems
        val targetItem = if (shuffle) orderedList.first() else clickedItem

        if (_uiState.value.isVideoPlayerFullscreen && targetItem.mediaType == MediaType.AUDIO) {
            closeVideoPlayer()
        }
        if (targetItem.mediaType == MediaType.VIDEO) {
            val currentMedia = playbackState.value.currentItem
            if (currentMedia?.mediaType == MediaType.AUDIO) {
                wasMusicPlayingBeforeVideo = playbackState.value.isPlaying
                savedMusicQueue = _uiState.value.activeQueue
                savedMusicIndex = playbackState.value.currentQueueIndex
                savedMusicPositionMs = playbackState.value.positionMs
                playbackManager.pause()
            } else {
                wasMusicPlayingBeforeVideo = false
            }
        } else {
            wasMusicPlayingBeforeVideo = false
        }

        viewModelScope.launch {
            val queueItems = orderedList.mapIndexed { index, media ->
                QueueItem(
                    id = "pl_${media.id}",
                    queueId = "playlist_active_queue",
                    mediaId = media.id,
                    title = media.title,
                    artistOrResolution = if (media.mediaType == MediaType.AUDIO) {
                        media.artist.ifBlank { "Unknown Artist" }
                    } else {
                        media.resolution.ifBlank { "${media.folderName} • ${media.format}" }
                    },
                    uri = media.uri,
                    mediaType = media.mediaType,
                    durationMs = media.durationMs,
                    format = media.format,
                    orderIndex = index,
                    artworkUri = media.artworkUri,
                    album = media.album
                )
            }
            val startIndex = orderedList.indexOfFirst { it.id == targetItem.id }.coerceAtLeast(0)
            val isMiniPlayerActive = playbackState.value.currentItem?.mediaType == MediaType.AUDIO &&
                !_uiState.value.isAudioPlayerOpen
            _uiState.value = _uiState.value.copy(
                activeQueue = queueItems,
                isAudioPlayerOpen = targetItem.mediaType == MediaType.AUDIO && !isMiniPlayerActive,
                isVideoPlayerFullscreen = targetItem.mediaType == MediaType.VIDEO,
                isFloatingVideoPopupActive = false
            )
            playbackManager.setQueue(
                queueItems,
                startIndex = startIndex,
                autoPlay = true,
                sourceType = QueueSourceType.PLAYLIST,
                sourceLabel = playlistName
            )
        }
    }

    fun playAll(videoList: List<MediaItem>, startIndex: Int = 0) {
        if (videoList.isEmpty()) return
        playVideoInList(videoList[startIndex.coerceIn(0, videoList.size - 1)], videoList, resume = false)
    }

    fun playAllAudio(audioList: List<MediaItem>, startIndex: Int = 0, sourceLabel: String = "All Music") {
        if (audioList.isEmpty()) return
        playAudioInList(audioList[startIndex.coerceIn(0, audioList.size - 1)], audioList, QueueSourceType.ALL, sourceLabel)
    }

    fun shuffleAllAudio(audioList: List<MediaItem>, sourceLabel: String = "All Music") {
        if (audioList.isEmpty()) return
        val shuffled = audioList.shuffled()
        playAudioInList(shuffled.first(), shuffled, QueueSourceType.ALL, sourceLabel)
    }

    fun toggleFavorite(media: MediaItem) {
        viewModelScope.launch {
            mediaRepository.toggleFavorite(media.id, !media.isFavorite)
        }
    }

    fun toggleFavoriteById(mediaId: String, currentFavorite: Boolean) {
        viewModelScope.launch {
            mediaRepository.toggleFavorite(mediaId, !currentFavorite)
        }
    }

    fun resetProgress(video: MediaItem) {
        viewModelScope.launch {
            mediaRepository.resetProgress(video.id)
        }
    }

    fun hideVideo(video: MediaItem, requirePasswordAuth: Boolean = true) {
        if (requirePasswordAuth) {
            pendingPrivateVaultBatch = listOf(video)
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = video,
                pendingVideoLockAction = "MAKE_PRIVATE"
            )
            return
        }
        viewModelScope.launch {
            mediaRepository.hideVideo(video.id)
        }
    }

    fun hideVideosBatchWithPassword(videos: List<MediaItem>) {
        if (videos.isEmpty()) return
        pendingPrivateVaultBatch = videos
        _uiState.value = _uiState.value.copy(
            pendingVideoLockTarget = videos.first(),
            pendingVideoLockAction = "MAKE_PRIVATE"
        )
    }

    fun unhideVideo(video: MediaItem, requirePasswordAuth: Boolean = true) {
        if (requirePasswordAuth) {
            pendingPrivateVaultBatch = listOf(video)
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = video,
                pendingVideoLockAction = "REMOVE_PRIVATE"
            )
            return
        }
        viewModelScope.launch {
            mediaRepository.unhideVideo(video.id)
        }
    }

    fun deleteVideo(video: MediaItem) {
        viewModelScope.launch {
            when (val result = mediaRepository.deleteMediaSystemLevel(video)) {
                is com.kclab.kcplayer.data.repository.DeleteMediaResult.Deleted -> {
                    removeItemFromActiveQueue(video.id)
                }
                is com.kclab.kcplayer.data.repository.DeleteMediaResult.NeedsUserApproval -> {
                    _uiState.value = _uiState.value.copy(
                        pendingDeleteItem = video,
                        pendingDeleteIntentSender = result.intentSender
                    )
                }
                is com.kclab.kcplayer.data.repository.DeleteMediaResult.Failed -> {
                    android.widget.Toast.makeText(app, "Could not delete file — grant Manage Media/All Files in Settings", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun importUri(uri: Uri, explicitMimeType: String? = null) {
        openExternalMediaUri(uri, explicitMimeType)
    }

    fun openExternalMediaUri(uri: Uri, explicitMimeType: String? = null) {
        viewModelScope.launch {
            if (com.kclab.kcplayer.util.MediaToolsEngine.isSelfDestructPackageUri(app, uri, explicitMimeType)) {
                val importRes = com.kclab.kcplayer.util.MediaToolsEngine.importSelfDestructPackage(app, uri)
                importRes.onSuccess { pkg ->
                    _uiState.value = _uiState.value.copy(
                        currentSection = HomeSection.TOOLS,
                        currentSubPage = SubPage.TOOLS_SELF_DESTRUCT_SHARE,
                        isVideoPlayerFullscreen = false,
                        isAudioPlayerOpen = false
                    )
                    if (!pkg.hasPin) {
                        val unlockRes = com.kclab.kcplayer.util.MediaToolsEngine.unlockAndPreparePlayback(app, pkg, "")
                        unlockRes.onSuccess { (ephemeralFile, updatedPkg) ->
                            val isAudio = updatedPkg.mimeType.startsWith("audio/")
                            playLocalFileDirect(ephemeralFile.absolutePath, updatedPkg.title, isAudio)
                        }.onFailure { err ->
                            android.widget.Toast.makeText(
                                app,
                                err.message ?: "Imported '${pkg.title}' in Self-Destruct Share",
                                android.widget.Toast.LENGTH_LONG
                            ).show()
                        }
                    } else {
                        android.widget.Toast.makeText(
                            app,
                            "Imported '${pkg.title}' — enter PIN to unlock & play",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                }.onFailure { err ->
                    android.widget.Toast.makeText(
                        app,
                        err.message ?: "Unable to open protected KC Player package",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
                return@launch
            }

            val item = mediaRepository.importFromUri(uri, explicitMimeType)
            if (item.mediaType == MediaType.AUDIO) {
                playAudioInList(item, listOf(item), QueueSourceType.SINGLE, item.title)
                _uiState.value = _uiState.value.copy(
                    isAudioPlayerOpen = true,
                    isVideoPlayerFullscreen = false
                )
            } else {
                playVideoInList(
                    clickedVideo = item,
                    videoList = listOf(item),
                    resume = false,
                    sourceType = QueueSourceType.SINGLE,
                    sourceLabel = item.title
                )
            }
        }
    }

    fun loadExternalSubtitle(uri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {}
        playbackManager.loadExternalSubtitle(uri)
        _uiState.value = _uiState.value.copy(isSubtitleDialogVisible = false)
    }

    fun loadSuggestedSubtitle(path: String) {
        playbackManager.loadExternalSubtitle(Uri.parse(path))
        _uiState.value = _uiState.value.copy(
            isSubtitleDialogVisible = false,
            suggestedSubtitlePath = null
        )
    }

    fun setLyricsEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isLyricsEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("is_lyrics_enabled", enabled).apply()
    }

    fun setVideoViewMode(mode: VideoViewMode) {
        _uiState.value = _uiState.value.copy(videoViewMode = mode)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("video_view_mode", mode.name).apply()
    }

    fun setVideoGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 6)
        _uiState.value = _uiState.value.copy(videoGridColumns = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("video_grid_columns", clamped).apply()
    }

    fun toggleVideoGridColumns(isLandscape: Boolean = false) {
        cycleVideoGridColumns(isLandscape)
    }

    fun playVideoAsAudio(video: MediaItem) {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
        }
        wasMusicPlayingBeforeVideo = false
        viewModelScope.launch {
            val cachedThumbUri = kotlinx.coroutines.withContext(Dispatchers.IO) {
                playbackManager.prepareVideoAudioThumbnailUri(
                    uriString = video.uri,
                    mediaId = video.id,
                    existingArtworkUri = video.artworkUri
                )
            }
            val qItem = QueueItem(
                id = "audio_vid_${video.id}",
                queueId = "audio_active_queue",
                mediaId = video.id,
                title = video.title,
                artistOrResolution = "${video.folderName} • Audio Mode",
                uri = video.uri,
                mediaType = MediaType.AUDIO,
                durationMs = video.durationMs,
                format = video.format,
                orderIndex = 0,
                artworkUri = cachedThumbUri,
                album = video.folderName
            )
            _uiState.value = _uiState.value.copy(
                activeQueue = listOf(qItem),
                isAudioPlayerOpen = false,
                isVideoPlayerFullscreen = false
            )
            playbackManager.setQueue(
                listOf(qItem),
                startIndex = 0,
                autoPlay = true,
                sourceType = QueueSourceType.SINGLE,
                sourceLabel = video.title
            )
        }
    }

    /**
     * Instantly switches the currently playing video into background audio mode
     * without closing ExoPlayer or losing current timestamp.
     */
    fun switchCurrentVideoToBackgroundAudio() {
        val switched = playbackManager.switchCurrentVideoToAudioMode()
        if (switched) {
            _uiState.value = _uiState.value.copy(
                activeQueue = playbackManager.getActiveQueue(),
                isVideoPlayerFullscreen = false,
                isFloatingVideoPopupActive = false,
                isScreenLocked = false
            )
        }
    }

    fun switchCurrentAudioToVideoMode() {
        val switched = playbackManager.switchCurrentAudioToVideoMode()
        if (switched) {
            _uiState.value = _uiState.value.copy(
                activeQueue = playbackManager.getActiveQueue(),
                isAudioPlayerOpen = false,
                isVideoPlayerFullscreen = true,
                isFloatingVideoPopupActive = false,
                isScreenLocked = false
            )
        }
    }

    fun setAudioViewMode(mode: AudioViewMode) {
        _uiState.value = _uiState.value.copy(audioViewMode = mode)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("audio_view_mode", mode.name).apply()
    }

    fun toggleAudioViewMode() {
        val newMode = if (_uiState.value.audioViewMode == AudioViewMode.GRID) AudioViewMode.LIST else AudioViewMode.GRID
        setAudioViewMode(newMode)
    }

    fun setAudioGridColumns(columns: Int) {
        val clamped = columns.coerceIn(2, 6)
        _uiState.value = _uiState.value.copy(audioGridColumns = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("audio_grid_columns", clamped).apply()
    }

    fun setBackgroundVideoEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isBackgroundVideoEnabled = enabled)
        playbackManager.setBackgroundVideoEnabled(enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("bg_video_enabled", enabled).apply()
    }

    fun toggleBackgroundVideo() {
        setBackgroundVideoEnabled(!_uiState.value.isBackgroundVideoEnabled)
    }

    fun markStoragePermissionAsked() {
        _uiState.value = _uiState.value.copy(hasAskedStoragePermission = true)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("has_asked_storage_permission", true).apply()
    }

    fun setVideoSortOption(option: VideoSortOption) {
        _uiState.value = _uiState.value.copy(videoSortOption = option)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("video_sort_option", option.name).apply()
    }

    fun setAudioSortOption(option: AudioSortOption) {
        _uiState.value = _uiState.value.copy(audioSortOption = option)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("audio_sort_option", option.name).apply()
    }

    fun setThemeMode(mode: ThemeMode) {
        val mappedPlayerTheme = when (mode) {
            ThemeMode.LIGHT -> PlayerTheme.LIGHT
            ThemeMode.DARK -> PlayerTheme.DARK
            ThemeMode.SYSTEM -> PlayerTheme.SYSTEM
        }
        val isDark = mode == ThemeMode.DARK
        _uiState.value = _uiState.value.copy(
            themeMode = mode,
            amoledBlackEnabled = isDark,
            selectedTheme = mappedPlayerTheme
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("themeMode", mode.key)
            .putBoolean("amoledBlack", isDark)
            .putString("selected_theme", mappedPlayerTheme.name)
            .apply()
    }

    fun setAmoledBlackEnabled(enabled: Boolean) {
        setThemeMode(if (enabled) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    fun setAccentColor(accent: AccentColorOption) {
        _uiState.value = _uiState.value.copy(accentColor = accent)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("accentColor", accent.name)
            .apply()
    }

    fun setCustomAccentColor(hex: Long) {
        val currentHex = _uiState.value.customThemeHexConfig
        _uiState.value = _uiState.value.copy(
            accentColor = AccentColorOption.CUSTOM,
            customThemeHexConfig = currentHex.copy(customAccentHex = hex)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("accentColor", AccentColorOption.CUSTOM.name)
            .putLong("custom_accent_hex", hex)
            .apply()
    }

    fun setGradientColor(gradient: GradientColorOption) {
        if (gradient == GradientColorOption.SUNSET_GOLD) {
            _uiState.value = _uiState.value.copy(
                gradientColor = gradient,
                themeMode = ThemeMode.LIGHT,
                amoledBlackEnabled = false,
                selectedTheme = PlayerTheme.LIGHT
            )
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("gradientColor", gradient.name)
                .putString("themeMode", ThemeMode.LIGHT.key)
                .putBoolean("amoledBlack", false)
                .putString("selected_theme", PlayerTheme.LIGHT.name)
                .apply()
        } else {
            _uiState.value = _uiState.value.copy(gradientColor = gradient)
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("gradientColor", gradient.name)
                .apply()
        }
    }

    fun setCustomGradientColors(startHex: Long, endHex: Long) {
        val currentHex = _uiState.value.customThemeHexConfig
        _uiState.value = _uiState.value.copy(
            gradientColor = GradientColorOption.CUSTOM,
            customThemeHexConfig = currentHex.copy(
                customGradientStartHex = startHex,
                customGradientEndHex = endHex
            )
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("gradientColor", GradientColorOption.CUSTOM.name)
            .putLong("custom_grad_start_hex", startHex)
            .putLong("custom_grad_end_hex", endHex)
            .apply()
    }

    fun setShowVideoName(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoName = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_name", show).apply()
    }

    fun setShowVideoFormat(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoFormat = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_format", show).apply()
    }

    fun setShowVideoFolder(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoFolder = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_folder", show).apply()
    }

    fun setShowMusicName(show: Boolean) {
        _uiState.value = _uiState.value.copy(showMusicName = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_music_name", show).apply()
    }

    fun setShowContinueWatching(show: Boolean) {
        _uiState.value = _uiState.value.copy(showContinueWatching = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_continue_watching", show).apply()
    }

    fun setShowLastPlayedCard(show: Boolean) {
        _uiState.value = _uiState.value.copy(showLastPlayedCard = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_last_played_card", show).apply()
    }

    fun toggleShowLastPlayedCard() {
        setShowLastPlayedCard(!_uiState.value.showLastPlayedCard)
    }

    fun setShowVideoTabAll(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoTabAll = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_tab_all_v2", show).apply()
    }

    fun setShowVideoTabFavorites(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoTabFavorites = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_tab_favorites_v2", show).apply()
    }

    fun setShowVideoTabHistory(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoTabHistory = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_tab_history_v2", show).apply()
    }

    fun setShowVideoTabPlaylists(show: Boolean) {
        _uiState.value = _uiState.value.copy(showVideoTabPlaylists = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_video_tab_playlists_v2", show).apply()
    }

    fun setShowStatusBarInVideoPlayer(show: Boolean) {
        _uiState.value = _uiState.value.copy(showStatusBarInVideoPlayer = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_status_bar_in_video_player", show).apply()
    }

    fun setUseFloatingNavBar(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(useFloatingNavBar = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("use_floating_nav_bar", enabled).apply()
    }

    fun setFloatingNavGlassStyle(enabled: Boolean) {
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(glassStyle = enabled))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("floating_nav_glass_style", enabled).apply()
    }

    fun setFloatingNavOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.25f, 1.0f)
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(opacity = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("floating_nav_opacity", clamped).apply()
    }

    fun setFloatingNavBottomMarginDp(marginDp: Int) {
        val clamped = marginDp.coerceIn(0, 36)
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(bottomMarginDp = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("floating_nav_bottom_margin_dp", clamped).apply()
    }

    fun setFloatingNavHorizontalMarginDp(marginDp: Int) {
        val clamped = marginDp.coerceIn(8, 32)
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(horizontalMarginDp = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("floating_nav_horizontal_margin_dp", clamped).apply()
    }

    fun setFloatingNavCornerRadiusDp(radiusDp: Int) {
        val clamped = radiusDp.coerceIn(14, 34)
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(cornerRadiusDp = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("floating_nav_corner_radius_dp", clamped).apply()
    }

    fun setFloatingNavShowLabels(show: Boolean) {
        val current = _uiState.value.floatingNavConfig
        _uiState.value = _uiState.value.copy(floatingNavConfig = current.copy(showLabels = show))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("floating_nav_show_labels", show).apply()
    }

    fun resetFloatingNavBarDefaults() {
        _uiState.value = _uiState.value.copy(
            floatingNavConfig = FloatingNavBarConfig(),
            customization = _uiState.value.customization.copy(
                navBarIndicatorPill = false,
                navBarHeightDp = 58
            )
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("floating_nav_glass_style", false)
            .putFloat("floating_nav_opacity", 0.92f)
            .putInt("floating_nav_bottom_margin_dp", 8)
            .putInt("floating_nav_horizontal_margin_dp", 14)
            .putInt("floating_nav_corner_radius_dp", 28)
            .putBoolean("floating_nav_show_labels", true)
            .putBoolean("custom_nav_indicator_pill", false)
            .putInt("custom_nav_height_dp", 58)
            .apply()
    }

    fun setAppFontKey(fontKey: String) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(appFontKey = fontKey))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("custom_app_font_key", fontKey).apply()
    }

    fun setAppFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.85f, 1.25f)
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(appFontScale = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("custom_app_font_scale", clamped).apply()
    }

    fun setAppLogoStyle(style: com.kclab.kcplayer.ui.components.AppLogoStyle) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(appLogoStyle = style))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("custom_app_logo_style", style.key).apply()
        com.kclab.kcplayer.ui.components.SystemLauncherLogoHelper.syncLauncherIcon(
            context = app,
            logoStyle = style,
            themeMode = _uiState.value.themeMode
        )
    }

    fun setShowTopBarLogo(show: Boolean) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(showTopBarLogo = show))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("custom_show_top_bar_logo", show).apply()
    }

    fun setNavBarIndicatorPill(enabled: Boolean) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(navBarIndicatorPill = enabled))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("custom_nav_indicator_pill", enabled).apply()
    }

    fun setNavBarHeightDp(heightDp: Int) {
        val clamped = heightDp.coerceIn(50, 72)
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(navBarHeightDp = clamped))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("custom_nav_height_dp", clamped).apply()
    }

    fun setCustomisationEnabled(enabled: Boolean) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(customisationEnabled = enabled))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("customisation_enabled", enabled).apply()
        com.kclab.kcplayer.ui.components.SystemLauncherLogoHelper.syncLauncherIcon(
            context = app,
            logoStyle = if (enabled) current.appLogoStyle else com.kclab.kcplayer.ui.components.AppLogoStyle.SYSTEM_THEME,
            themeMode = _uiState.value.themeMode
        )
    }

    fun setAudioAlbumArtStyle(style: AudioAlbumArtStyle) {
        val current = _uiState.value.customization
        _uiState.value = _uiState.value.copy(customization = current.copy(audioAlbumArtStyle = style))
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("custom_audio_album_art_style", style.key).apply()
    }

    fun resetAllCustomizationDefaults() {
        setThemeMode(com.kclab.kcplayer.data.model.ThemeMode.SYSTEM)
        setAccentColor(com.kclab.kcplayer.data.model.AccentColorOption.BRAND_ORANGE)
        setUseFloatingNavBar(false)
        resetFloatingNavBarDefaults()
        setAppLogoStyle(com.kclab.kcplayer.ui.components.AppLogoStyle.SYSTEM_THEME)
        setShowTopBarLogo(true)
        setAppFontKey("plus_jakarta")
        setAppFontScale(1.0f)
        setAudioAlbumArtStyle(AudioAlbumArtStyle.ROUNDED_CARD)
        setCustomisationEnabled(false)
    }

    fun setMiniPlayerExpandedPref(expanded: Boolean) {
        _uiState.value = _uiState.value.copy(isMiniPlayerExpandedPref = expanded)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("mini_player_expanded_pref", expanded).apply()
    }

    fun setShowBlurredCoverBg(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(showBlurredCoverBg = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_blurred_cover_bg", enabled).apply()
    }

    fun setShowHiddenFiles(show: Boolean) {
        _uiState.value = _uiState.value.copy(
            showHiddenFiles = show,
            hideSystemFolders = !show
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putBoolean("show_hidden_files", show)
            .putBoolean("hide_system_folders", !show)
            .apply()
        scanAllMedia()
    }

    fun setLandscapeTabPosition(position: String) {
        val norm = if (position.equals("RIGHT", ignoreCase = true)) "RIGHT" else "LEFT"
        _uiState.value = _uiState.value.copy(landscapeTabPosition = norm)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("landscape_tab_position", norm).apply()
    }

    fun toggleExcludedVideoFolder(folderName: String) {
        val current = _uiState.value.excludedVideoFolders.toMutableSet()
        if (!current.add(folderName)) {
            current.remove(folderName)
        }
        _uiState.value = _uiState.value.copy(excludedVideoFolders = current)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("excluded_video_folders", current).apply()
    }

    fun toggleExcludedShortsFolder(folderName: String) {
        val current = _uiState.value.excludedShortsFolders.toMutableSet()
        if (!current.add(folderName)) {
            current.remove(folderName)
        }
        _uiState.value = _uiState.value.copy(excludedShortsFolders = current)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("excluded_shorts_folders", current).apply()
    }

    fun setVideoPlayerShortcutOrder(order: List<String>) {
        if (order.isEmpty()) return
        _uiState.value = _uiState.value.copy(videoPlayerShortcutOrder = order)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("video_player_shortcut_order", order.joinToString(",")).apply()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { com.kclab.kcplayer.util.PlayerDataStore.saveShortcutOrder(app, order) }
        }
    }

    fun moveVideoPlayerShortcut(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.videoPlayerShortcutOrder.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            setVideoPlayerShortcutOrder(list)
        }
    }

    fun setAdvancedSettingsMode(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isAdvancedSettingsMode = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("is_advanced_settings_mode", enabled).apply()
    }

    fun setLeftVerticalSwipeAction(action: com.kclab.kcplayer.data.model.VerticalSwipeAction) {
        _uiState.value = _uiState.value.copy(leftVerticalSwipeAction = action)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("left_vertical_swipe_action", action.name).apply()
    }

    fun setRightVerticalSwipeAction(action: com.kclab.kcplayer.data.model.VerticalSwipeAction) {
        _uiState.value = _uiState.value.copy(rightVerticalSwipeAction = action)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("right_vertical_swipe_action", action.name).apply()
    }

    fun setLongPressSpeed(speed: Float) {
        val clamped = speed.coerceIn(1.25f, 4.0f)
        _uiState.value = _uiState.value.copy(longPressSpeed = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("long_press_speed", clamped).apply()
    }

    fun setOsdShowClock(show: Boolean) {
        _uiState.value = _uiState.value.copy(osdShowClock = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("osd_show_clock", show).apply()
    }

    fun setOsdShowBattery(show: Boolean) {
        _uiState.value = _uiState.value.copy(osdShowBattery = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("osd_show_battery", show).apply()
    }

    fun setOsdShowDecoderBadge(show: Boolean) {
        _uiState.value = _uiState.value.copy(osdShowDecoderBadge = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("osd_show_decoder_badge", show).apply()
    }

    fun setAutoPauseOnHeadphoneUnplug(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoPauseOnHeadphoneUnplug = enabled)
        playbackManager.setAutoPauseOnHeadphoneUnplug(enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_pause_headphone_unplug", enabled).apply()
    }

    fun setAudioFocusBehavior(behavior: com.kclab.kcplayer.data.model.AudioFocusBehavior) {
        _uiState.value = _uiState.value.copy(audioFocusBehavior = behavior)
        playbackManager.setAudioFocusBehavior(behavior)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("audio_focus_behavior", behavior.name).apply()
    }

    fun setMaxVolumeBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(100, 200)
        _uiState.value = _uiState.value.copy(maxVolumeBoostPercent = clamped)
        playbackManager.setMaxVolumeBoostPercent(clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("max_volume_boost_percent", clamped).apply()
    }

    fun setPlayerOrientationMode(mode: com.kclab.kcplayer.data.model.PlayerOrientationMode) {
        _uiState.value = _uiState.value.copy(playerOrientationMode = mode)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("player_orientation_mode", mode.name).apply()
    }

    fun setDefaultResumeMode(mode: com.kclab.kcplayer.data.model.ResumePlaybackMode) {
        val resumeBool = mode != com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_START_OVER
        _uiState.value = _uiState.value.copy(
            defaultResumeMode = mode,
            resumePlayback = resumeBool
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("default_resume_mode", mode.name)
            .putBoolean("resume_playback", resumeBool)
            .apply()
    }

    fun confirmPendingResumePrompt(resume: Boolean) {
        val targetPos = _uiState.value.pendingResumePromptPosMs
        _uiState.value = _uiState.value.copy(pendingResumePromptPosMs = null)
        if (resume && targetPos != null && targetPos > 0L) {
            playbackManager.seekTo(targetPos)
        }
    }

    fun setFolderFilterMode(mode: String) {
        val norm = if (mode.equals("WHITELIST", ignoreCase = true)) "WHITELIST" else "BLACKLIST"
        _uiState.value = _uiState.value.copy(folderFilterMode = norm)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("folder_filter_mode", norm).apply()
    }

    fun toggleWhitelistedVideoFolder(folderName: String) {
        val current = _uiState.value.whitelistedVideoFolders.toMutableSet()
        if (!current.add(folderName)) {
            current.remove(folderName)
        }
        _uiState.value = _uiState.value.copy(whitelistedVideoFolders = current)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("whitelisted_video_folders", current).apply()
    }

    fun setAutoHideShortClipsUnder10s(hide: Boolean) {
        _uiState.value = _uiState.value.copy(autoHideShortClipsUnder10s = hide)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_hide_short_clips_10s", hide).apply()
    }

    fun setAutoHideSmallClipsUnder5Mb(hide: Boolean) {
        _uiState.value = _uiState.value.copy(autoHideSmallClipsUnder5Mb = hide)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_hide_small_clips_5mb", hide).apply()
    }

    fun saveLiveSubtitleStyling(
        textSizeSp: Float = playbackManager.playbackState.value.subtitleConfig.textSizeSp,
        textColorArgb: Long = playbackManager.playbackState.value.subtitleConfig.textColorArgb,
        bgOpacity: Float = playbackManager.playbackState.value.subtitleConfig.backgroundOpacity,
        outlineStroke: Boolean = playbackManager.playbackState.value.subtitleConfig.outlineStrokeEnabled,
        verticalOffsetDp: Float = playbackManager.playbackState.value.subtitleConfig.verticalPositionOffsetDp
    ) {
        val clampedSize = textSizeSp.coerceIn(12f, 36f)
        val clampedOpacity = bgOpacity.coerceIn(0f, 1f)
        val clampedOffset = verticalOffsetDp.coerceIn(-24f, 140f)
        playbackManager.setSubtitleTextSize(clampedSize)
        playbackManager.setSubtitleTextColor(textColorArgb)
        playbackManager.setSubtitleBackgroundOpacity(clampedOpacity)
        playbackManager.setSubtitleOutlineStroke(outlineStroke)
        playbackManager.setSubtitleVerticalOffsetDp(clampedOffset)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putFloat("subtitle_text_size_sp", clampedSize)
            .putLong("subtitle_text_color_argb", textColorArgb)
            .putFloat("subtitle_bg_opacity", clampedOpacity)
            .putBoolean("subtitle_outline_stroke", outlineStroke)
            .putFloat("subtitle_vertical_offset_dp", clampedOffset)
            .apply()
    }

    fun setTheme(theme: PlayerTheme) {
        val mode = when (theme) {
            PlayerTheme.SYSTEM -> ThemeMode.SYSTEM
            PlayerTheme.LIGHT, PlayerTheme.CUSTOM, PlayerTheme.AI_THEME -> ThemeMode.LIGHT
            else -> ThemeMode.DARK
        }
        setThemeMode(mode)
    }

    fun setShowThumbnails(show: Boolean) {
        _uiState.value = _uiState.value.copy(showThumbnails = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_thumbnails", show).apply()
    }

    fun setThumbnailSize(size: String) {
        _uiState.value = _uiState.value.copy(thumbnailSize = size)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("thumbnail_size", size).apply()
    }

    fun setShowFileSizeBadge(show: Boolean) {
        _uiState.value = _uiState.value.copy(showFileSizeBadge = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_file_size_badge", show).apply()
    }

    fun setShowDurationBadge(show: Boolean) {
        _uiState.value = _uiState.value.copy(showDurationBadge = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_duration_badge", show).apply()
    }

    fun setShowResolutionBadge(show: Boolean) {
        _uiState.value = _uiState.value.copy(showResolutionBadge = show)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_resolution_badge", show).apply()
    }

    fun setDefaultPlaybackSpeed(speed: Float) {
        _uiState.value = _uiState.value.copy(defaultPlaybackSpeed = speed)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("default_playback_speed", speed).apply()
    }

    fun setDefaultAspectRatio(mode: AspectRatioMode) {
        _uiState.value = _uiState.value.copy(defaultAspectRatio = mode)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("default_aspect_ratio", mode.name).apply()
    }

    fun setResumePlayback(resume: Boolean) {
        _uiState.value = _uiState.value.copy(resumePlayback = resume)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("resume_playback", resume).apply()
    }

    fun setAutoPlayNext(auto: Boolean) {
        _uiState.value = _uiState.value.copy(autoPlayNext = auto)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_play_next", auto).apply()
    }

    fun setSwipeGesturesEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(swipeGesturesEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("swipe_gestures_enabled", enabled).apply()
    }

    fun setDoubleTapSeekSeconds(seconds: Int) {
        _uiState.value = _uiState.value.copy(doubleTapSeekSeconds = seconds)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("double_tap_seek_seconds", seconds).apply()
    }

    fun setRememberBrightness(remember: Boolean) {
        _uiState.value = _uiState.value.copy(rememberBrightness = remember)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("remember_brightness", remember).apply()
    }

    fun setSubtitleDefaultEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(subtitleDefaultEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("subtitle_default_enabled", enabled).apply()
    }

    fun setSubtitleDefaultSize(size: String) {
        _uiState.value = _uiState.value.copy(subtitleDefaultSize = size)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("subtitle_default_size", size).apply()
    }

    fun setAutoPipEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(autoPipEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_pip_enabled", enabled).apply()
    }

    fun setKeepScreenOn(keep: Boolean) {
        _uiState.value = _uiState.value.copy(keepScreenOn = keep)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("keep_screen_on", keep).apply()
    }

    fun setDefaultShuffle(shuffle: Boolean) {
        _uiState.value = _uiState.value.copy(defaultShuffle = shuffle)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("default_shuffle", shuffle).apply()
    }

    fun setDefaultRepeat(repeat: Boolean) {
        _uiState.value = _uiState.value.copy(defaultRepeat = repeat)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("default_repeat", repeat).apply()
    }

    fun setCrossfadeSeconds(seconds: Int) {
        _uiState.value = _uiState.value.copy(crossfadeSeconds = seconds)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("crossfade_seconds", seconds).apply()
    }

    fun setDefaultSleepTimerMinutes(minutes: Int) {
        _uiState.value = _uiState.value.copy(defaultSleepTimerMinutes = minutes)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("default_sleep_timer_minutes", minutes).apply()
    }

    private var sleepTimerJob: kotlinx.coroutines.Job? = null

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.value = _uiState.value.copy(
                activeSleepTimerMinutes = 0,
                sleepTimerEndOfFile = false
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            activeSleepTimerMinutes = minutes,
            sleepTimerEndOfFile = false
        )
        sleepTimerJob = viewModelScope.launch {
            val totalMs = minutes * 60 * 1000L
            val fadeMs = if (_uiState.value.sleepTimerFadeOutEnabled && totalMs > 5000L) 5000L else 0L
            if (totalMs > fadeMs) {
                kotlinx.coroutines.delay(totalMs - fadeMs)
            }
            if (fadeMs > 0L) {
                val startVol = playbackManager.playbackState.value.volume.coerceIn(0.05f, 1.0f)
                val steps = 10
                val stepDelay = fadeMs / steps
                for (i in 1..steps) {
                    val ratio = 1f - (i.toFloat() / steps.toFloat())
                    playbackManager.setVolume((startVol * ratio).coerceIn(0f, 1f))
                    kotlinx.coroutines.delay(stepDelay)
                }
                playbackManager.pause()
                playbackManager.setVolume(startVol)
            } else {
                playbackManager.pause()
            }
            _uiState.value = _uiState.value.copy(
                activeSleepTimerMinutes = 0,
                sleepTimerEndOfFile = false
            )
        }
    }

    fun setSleepTimerEndOfFile(enabled: Boolean) {
        sleepTimerJob?.cancel()
        _uiState.value = _uiState.value.copy(
            activeSleepTimerMinutes = 0,
            sleepTimerEndOfFile = enabled
        )
    }

    fun setMinTrackLengthSeconds(seconds: Int) {
        _uiState.value = _uiState.value.copy(minTrackLengthSeconds = seconds)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("min_track_length_seconds", seconds).apply()
    }

    fun setDefaultStartTab(tab: HomeSection) {
        _uiState.value = _uiState.value.copy(defaultStartTab = tab)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("default_start_tab", tab.name).apply()
    }

    fun setAppLanguage(lang: String) {
        _uiState.value = _uiState.value.copy(appLanguage = lang)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("app_language", lang).apply()
    }

    fun setHideSystemFolders(hide: Boolean) {
        _uiState.value = _uiState.value.copy(hideSystemFolders = hide)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("hide_system_folders", hide).apply()
    }

    fun resetAllSettings() {
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().clear().apply()
        _uiState.value = _uiState.value.copy(
            themeMode = ThemeMode.SYSTEM,
            amoledBlackEnabled = false,
            accentColor = AccentColorOption.BRAND_ORANGE,
            selectedTheme = PlayerTheme.SYSTEM,
            isMiniPlayerEnabled = true,
            videoGridColumns = 2,
            isFolderLayoutLocked = true,
            audioGridColumns = 2,
            folderGridColumns = 3,
            videoViewMode = VideoViewMode.LIST,
            audioViewMode = AudioViewMode.LIST,
            folderViewMode = VideoViewMode.GRID,
            visualizerStyle = VisualizerStyle.NONE,
            shortsPrefs = ShortsPrefsConfig(),
            floatingNavConfig = FloatingNavBarConfig(),
            isBackgroundVideoEnabled = false,
            showThumbnails = true,
            thumbnailSize = "M",
            showFileSizeBadge = true,
            showDurationBadge = true,
            showResolutionBadge = true,
            defaultPlaybackSpeed = 1.0f,
            defaultAspectRatio = AspectRatioMode.FIT,
            resumePlayback = true,
            autoPlayNext = true,
            swipeGesturesEnabled = true,
            doubleTapSeekSeconds = 10,
            rememberBrightness = true,
            subtitleDefaultEnabled = true,
            subtitleDefaultSize = "M",
            autoPipEnabled = true,
            keepScreenOn = true,
            defaultShuffle = false,
            defaultRepeat = false,
            crossfadeSeconds = 0,
            defaultSleepTimerMinutes = 0,
            minTrackLengthSeconds = 0,
            defaultStartTab = HomeSection.VIDEOS,
            appLanguage = "System Default",
            hideSystemFolders = true,
            recentTools = emptyList(),
            downloadDefaultQuality = "BEST_MP4",
            downloadWifiOnly = false,
            downloadEmbedMetadata = true
        )
    }

    fun setDownloadPath(path: String) {
        val clean = path.trim()
        if (clean.isBlank()) return
        com.kclab.kcplayer.util.KCStorageManager.setFeatureDirPath(
            app,
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS,
            clean
        )
        _uiState.value = _uiState.value.copy(downloadPath = clean)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("download_path", clean).apply()
    }

    fun setDownloadPathFromTreeUri(treeUri: Uri) {
        val resolvedPath = com.kclab.kcplayer.util.KCStorageManager.setFeatureDirFromTreeUri(
            app,
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS,
            treeUri
        )
        setDownloadPath(resolvedPath)
    }

    fun resetDownloadPath() {
        val defPath = com.kclab.kcplayer.util.KCStorageManager.resetFeatureDir(
            app,
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
        )
        _uiState.value = _uiState.value.copy(downloadPath = defPath)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("download_path", defPath).apply()
    }

    fun setDownloadDefaultQuality(quality: String) {
        _uiState.value = _uiState.value.copy(downloadDefaultQuality = quality)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("download_default_quality", quality).apply()
    }

    fun setDownloadWifiOnly(wifiOnly: Boolean) {
        _uiState.value = _uiState.value.copy(downloadWifiOnly = wifiOnly)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("download_wifi_only", wifiOnly).apply()
    }

    fun setDownloadEmbedMetadata(embed: Boolean) {
        _uiState.value = _uiState.value.copy(downloadEmbedMetadata = embed)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("download_embed_metadata", embed).apply()
    }

    fun setBrightness(percent: Float) {
        val clamped = percent.coerceIn(0.05f, 1.0f)
        _uiState.value = _uiState.value.copy(brightnessPercent = clamped)
        if (com.kclab.kcplayer.util.SystemPermissionHelper.canWriteSystemSettings(app)) {
            runCatching {
                android.provider.Settings.System.putInt(
                    app.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                android.provider.Settings.System.putInt(
                    app.contentResolver,
                    android.provider.Settings.System.SCREEN_BRIGHTNESS,
                    (clamped * 255f).toInt().coerceIn(8, 255)
                )
            }
        }
    }

    fun syncVolumeFromSystem() {
        val current = _uiState.value.volumePercent
        if (current > 1.0f) return
        runCatching {
            val am = app.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
            val max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
            _uiState.value = _uiState.value.copy(volumePercent = (cur.toFloat() / max.toFloat()).coerceIn(0f, 1f))
        }
    }

    fun setVolume(percent: Float) {
        val clamped = percent.coerceIn(0f, 2.0f)
        _uiState.value = _uiState.value.copy(volumePercent = clamped)
        val audioManager = app.getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
        if (audioManager != null) {
            val maxVol = audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            if (clamped <= 1.0f) {
                val targetIndex = kotlin.math.round(clamped * maxVol).toInt().coerceIn(0, maxVol)
                runCatching {
                    audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, targetIndex, 0)
                }
                playbackManager.setVolume(if (clamped <= 0.005f) 0f else 1.0f)
                playbackManager.setVolumeBoost(1.0f)
            } else {
                runCatching {
                    audioManager.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, maxVol, 0)
                }
                playbackManager.setVolume(1.0f)
                playbackManager.setVolumeBoost(clamped)
            }
        } else {
            if (clamped <= 1.0f) {
                playbackManager.setVolume(clamped)
                playbackManager.setVolumeBoost(1.0f)
            } else {
                playbackManager.setVolume(1.0f)
                playbackManager.setVolumeBoost(clamped)
            }
        }
    }

    fun setVolumeGestureSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(0.25f, 2.5f)
        _uiState.value = _uiState.value.copy(volumeGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("volume_gesture_sensitivity", clamped).apply()
    }

    fun setBrightnessGestureSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(0.25f, 2.5f)
        _uiState.value = _uiState.value.copy(brightnessGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("brightness_gesture_sensitivity", clamped).apply()
    }

    fun setSeekGestureSensitivity(sensitivity: Float) {
        val clamped = sensitivity.coerceIn(0.25f, 2.5f)
        _uiState.value = _uiState.value.copy(seekGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("seek_gesture_sensitivity", clamped).apply()
    }

    fun resetGestureSensitivity() {
        _uiState.value = _uiState.value.copy(
            volumeGestureSensitivity = 1.0f,
            brightnessGestureSensitivity = 1.0f,
            seekGestureSensitivity = 1.0f
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putFloat("volume_gesture_sensitivity", 1.0f)
            .putFloat("brightness_gesture_sensitivity", 1.0f)
            .putFloat("seek_gesture_sensitivity", 1.0f)
            .apply()
    }

    fun toggleScreenLock() {
        _uiState.value = _uiState.value.copy(isScreenLocked = !_uiState.value.isScreenLocked)
    }

    fun setInPipMode(isInPip: Boolean) {
        _uiState.value = _uiState.value.copy(isInPipMode = isInPip)
    }

    fun closeVideoPlayer(fromPip: Boolean = false) {
        if (_uiState.value.isInPipMode && !fromPip) {
            _uiState.value = _uiState.value.copy(isVideoPlayerFullscreen = false)
            return
        }

        // 1. Capture playback snapshot in memory (0ms, zero native lock, zero disk I/O)
        val closingItem = playbackManager.playbackState.value.currentItem
        val closingPosMs = playbackManager.currentPositionMs()
        val closingDurMs = playbackManager.playbackState.value.durationMs

        // 2. Close VideoPlayer UI IMMEDIATELY so Back navigation is instant with zero freeze
        _uiState.value = _uiState.value.copy(
            isVideoPlayerFullscreen = false,
            isFloatingVideoPopupActive = false,
            isInPipMode = false,
            isScreenLocked = false,
            isVideoAssistantOpen = false,
            screenOffAudioActive = false
        )

        // 3. Persist watch position asynchronously on applicationScope (survives Activity close)
        if (closingItem != null && closingPosMs > 0L) {
            app.applicationScope.launch(Dispatchers.IO) {
                runCatching {
                    mediaRepository.updateLastPosition(closingItem.mediaId, closingPosMs, closingDurMs)
                }
            }
        }

        // 4. Detach surface & stop native decoder asynchronously on worker thread (skip duplicate save)
        playbackManager.stopVideoPlayback(skipPositionSave = true)

        currentlyUnlockedForPlayback?.let { locked ->
            app.applicationScope.launch(Dispatchers.IO) {
                com.kclab.kcplayer.util.VideoLockManager.reengageDiskLockIfNeeded(app, locked.id, locked.filePath)
            }
        }
        currentlyUnlockedForPlayback = null

        // Single audio source: restore music only if it was playing before video started
        if (wasMusicPlayingBeforeVideo && savedMusicQueue.isNotEmpty()) {
            val resumeIndex = savedMusicIndex.coerceIn(0, savedMusicQueue.size - 1)
            _uiState.value = _uiState.value.copy(activeQueue = savedMusicQueue)
            playbackManager.setQueue(savedMusicQueue, startIndex = resumeIndex, autoPlay = true)
            if (savedMusicPositionMs > 0L) {
                playbackManager.seekTo(savedMusicPositionMs)
            }
            wasMusicPlayingBeforeVideo = false
        }
    }

    fun openFloatingVideoPopup() {
        if (com.kclab.kcplayer.util.SystemPermissionHelper.canDrawOverlays(app)) {
            _uiState.value = _uiState.value.copy(
                isVideoPlayerFullscreen = false,
                isFloatingVideoPopupActive = false,
                isScreenLocked = false
            )
            com.kclab.kcplayer.player.FloatingPopupService.start(app)
        } else {
            _uiState.value = _uiState.value.copy(
                isVideoPlayerFullscreen = false,
                isFloatingVideoPopupActive = true,
                isScreenLocked = false
            )
            android.widget.Toast.makeText(
                app,
                "Grant 'Display over other apps' so popup stays visible outside KC Player",
                android.widget.Toast.LENGTH_LONG
            ).show()
            com.kclab.kcplayer.util.SystemPermissionHelper.openOverlaySettings(app)
        }
    }

    fun closeFloatingVideoPopup(expandToFullscreen: Boolean = false) {
        com.kclab.kcplayer.player.FloatingPopupService.stop(app)
        if (expandToFullscreen) {
            _uiState.value = _uiState.value.copy(
                isFloatingVideoPopupActive = false,
                isVideoPlayerFullscreen = true,
                isAudioPlayerOpen = false
            )
        } else {
            closeVideoPlayer()
        }
    }

    fun openVideoPlayer() {
        // Release list thumbnail RAM cache to maximize memory headroom for 1GB+ video decoding
        ThumbnailLoader.trimMemoryCache()
        _uiState.value = _uiState.value.copy(
            isVideoPlayerFullscreen = true,
            isFloatingVideoPopupActive = false,
            isAudioPlayerOpen = false
        )
    }

    fun closeAudioPlayer() {
        playbackManager.saveCurrentPosition()
        _uiState.value = _uiState.value.copy(isAudioPlayerOpen = false)
    }

    fun openAudioPlayer() {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
        }
        _uiState.value = _uiState.value.copy(isAudioPlayerOpen = true, isVideoPlayerFullscreen = false)
    }

    fun setSubtitleDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isSubtitleDialogVisible = visible)
    }

    fun setAudioTrackDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isAudioTrackDialogVisible = visible)
    }

    fun setVideoInfoDialogVisible(video: MediaItem?) {
        _uiState.value = _uiState.value.copy(
            isVideoInfoDialogVisible = video != null,
            selectedVideoForDetails = video
        )
    }

    fun setQueueManagerVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isQueueManagerVisible = visible)
    }

    fun setSaveQueueDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isSaveQueueDialogVisible = visible)
    }

    fun setGestureSettingsDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isGestureSettingsDialogVisible = visible)
    }

    fun playQueueItem(item: QueueItem) {
        playbackManager.playItem(item, autoPlay = true)
        if (item.mediaType == MediaType.AUDIO) {
            _uiState.value = _uiState.value.copy(isAudioPlayerOpen = true, isVideoPlayerFullscreen = false)
        } else {
            _uiState.value = _uiState.value.copy(isVideoPlayerFullscreen = true, isAudioPlayerOpen = false)
        }
    }

    fun removeItemFromActiveQueue(itemId: String) {
        val updated = _uiState.value.activeQueue.filter { it.id != itemId }
        _uiState.value = _uiState.value.copy(activeQueue = updated)
    }

    fun reorderActiveQueue(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.activeQueue.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            _uiState.value = _uiState.value.copy(activeQueue = list)
        }
    }

    fun clearActiveQueue() {
        _uiState.value = _uiState.value.copy(activeQueue = emptyList())
    }

    fun saveCurrentQueueAs(name: String) {
        viewModelScope.launch {
            queueRepository.saveQueueSnapshot(name, _uiState.value.activeQueue)
            _uiState.value = _uiState.value.copy(isSaveQueueDialogVisible = false)
        }
    }

    fun clearThumbnailCache() {
        ThumbnailLoader.clearCache()
    }

    fun clearPlaybackHistory() {
        viewModelScope.launch {
            mediaRepository.clearAllHistoryAndProgress()
        }
    }

    fun setVisualizerStyle(style: VisualizerStyle) {
        _uiState.value = _uiState.value.copy(visualizerStyle = style)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("visualizer_style", style.name).apply()
    }

    fun setCustomArtwork(mediaId: String, uri: Uri) {
        viewModelScope.launch {
            mediaRepository.setCustomArtwork(mediaId, uri.toString())
        }
    }

    fun removeCustomArtwork(mediaId: String) {
        viewModelScope.launch {
            mediaRepository.removeCustomArtwork(mediaId)
        }
    }

    fun restoreEmbeddedArtwork(mediaId: String, originalArtworkUri: String) {
        viewModelScope.launch {
            mediaRepository.restoreEmbeddedArtwork(mediaId, originalArtworkUri)
        }
    }

    fun setStreamDialogVisible(visible: Boolean) {
        _uiState.value = _uiState.value.copy(isStreamDialogVisible = visible)
    }

    fun setEqualizerDialogVisible(visible: Boolean) {
        if (visible) {
            navigateToSubPage(SubPage.EQUALIZER)
        }
        _uiState.value = _uiState.value.copy(isEqualizerDialogVisible = false)
    }

    fun setEqualizerPreset(preset: String) {
        _uiState.value = _uiState.value.copy(selectedEqualizerPreset = preset)
    }

    fun openSystemEqualizer(context: android.content.Context) {
        try {
            val sessionId = playbackManager.playbackState.value.audioSessionId.takeIf { it > 0 } ?: 0
            val eqIntent = android.content.Intent(android.media.audiofx.AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                putExtra(android.media.audiofx.AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(android.media.audiofx.AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                putExtra(android.media.audiofx.AudioEffect.EXTRA_CONTENT_TYPE, android.media.audiofx.AudioEffect.CONTENT_TYPE_MUSIC)
            }
            if (context is android.app.Activity) {
                context.startActivityForResult(eqIntent, 1099)
            } else {
                eqIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(eqIntent)
            }
        } catch (e: Exception) {
            android.widget.Toast.makeText(
                context,
                "System Equalizer not available on this device",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun isSocialOrExtractorUrl(url: String): Boolean {
        val lower = url.lowercase()
        val pathOnly = lower.substringBefore("?")
        if (pathOnly.endsWith(".mp4") || pathOnly.endsWith(".mkv") || pathOnly.endsWith(".webm") ||
            pathOnly.endsWith(".m3u8") || pathOnly.endsWith(".mpd") || pathOnly.endsWith(".ts") ||
            pathOnly.endsWith(".mp3") || pathOnly.endsWith(".m4a") || pathOnly.endsWith(".flac") ||
            pathOnly.endsWith(".wav") || lower.startsWith("rtsp://") || lower.startsWith("rtmp://")
        ) {
            return false
        }
        return lower.contains("youtube.com") ||
            lower.contains("youtu.be") ||
            lower.contains("instagram.com") ||
            lower.contains("facebook.com") ||
            lower.contains("fb.watch") ||
            lower.contains("twitter.com") ||
            lower.contains("x.com") ||
            lower.contains("tiktok.com") ||
            lower.contains("vimeo.com") ||
            lower.contains("dailymotion.com") ||
            lower.contains("reddit.com") ||
            lower.contains("twitch.tv")
    }

    private fun normalizeStreamUrl(raw: String): String {
        val rawTrimmed = raw.trim()
        if (rawTrimmed.isBlank()) return ""
        val lower = rawTrimmed.lowercase()
        return when {
            lower.startsWith("http://") -> "http://" + rawTrimmed.substring(7)
            lower.startsWith("https://") -> "https://" + rawTrimmed.substring(8)
            lower.startsWith("rtsp://") -> "rtsp://" + rawTrimmed.substring(7)
            lower.startsWith("smb://") -> "smb://" + rawTrimmed.substring(6)
            lower.startsWith("nfs://") -> "nfs://" + rawTrimmed.substring(6)
            lower.startsWith("ftp://") -> "ftp://" + rawTrimmed.substring(6)
            rawTrimmed.contains("://") -> rawTrimmed
            rawTrimmed.startsWith("//") -> "http:$rawTrimmed"
            rawTrimmed.startsWith("192.168.") ||
                rawTrimmed.startsWith("10.") ||
                rawTrimmed.startsWith("172.") ||
                rawTrimmed.startsWith("127.") ||
                rawTrimmed.startsWith("localhost", ignoreCase = true) ||
                Regex("""^\d{1,3}(\.\d{1,3}){3}(:\d+)?(/.*)?$""").matches(rawTrimmed) ||
                Regex("""^[^/:\s]+:\d+(/.*)?$""").matches(rawTrimmed) -> "http://$rawTrimmed"
            else -> "https://$rawTrimmed"
        }
    }

    fun playNetworkStream(title: String, url: String) {
        viewModelScope.launch {
            val normalizedUrl = normalizeStreamUrl(url)
            if (normalizedUrl.isBlank()) return@launch

            var resolvedPlayUrl = normalizedUrl
            var effectiveTitle = title.trim().ifBlank {
                normalizedUrl.substringAfterLast("/").substringBefore("?").ifBlank { "Network Stream" }
            }
            var resolvedThumb = ""

            if (isSocialOrExtractorUrl(normalizedUrl)) {
                android.widget.Toast.makeText(app, "Resolving online stream...", android.widget.Toast.LENGTH_SHORT).show()
                val extracted = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.kclab.kcplayer.downloader.YouTubeExtractorEngine.extractMetadata(normalizedUrl)
                }
                val bestStream = extracted.qualityOptions.firstOrNull { !it.isAudioOnly && !it.isVideoOnly }
                    ?: extracted.qualityOptions.firstOrNull { !it.isAudioOnly }
                if (bestStream != null && bestStream.videoUrl.isNotBlank()) {
                    resolvedPlayUrl = bestStream.videoUrl
                    if (extracted.title.isNotBlank()) {
                        effectiveTitle = extracted.title
                    }
                    if (extracted.thumbnailUrl.isNotBlank()) {
                        resolvedThumb = extracted.thumbnailUrl
                    }
                } else {
                    if (extracted.needsWebViewFallback || shouldTriggerWebViewFallback(normalizedUrl, extracted.errorMessage)) {
                        openWebViewFallback(normalizedUrl, effectiveTitle)
                    }
                    android.widget.Toast.makeText(
                        app,
                        extracted.errorMessage ?: "Could not extract direct playable stream from this link.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
            }

            Log.d("KCPlayer", "Video player OPENED (stream): $effectiveTitle -> $resolvedPlayUrl")

            val currentMedia = playbackState.value.currentItem
            if (currentMedia?.mediaType == MediaType.AUDIO) {
                wasMusicPlayingBeforeVideo = playbackState.value.isPlaying
                savedMusicQueue = _uiState.value.activeQueue
                savedMusicIndex = playbackState.value.currentQueueIndex
                savedMusicPositionMs = playbackState.value.positionMs
                playbackManager.pause()
            } else {
                wasMusicPlayingBeforeVideo = false
            }

            val lowerUrl = resolvedPlayUrl.lowercase()
            val streamItem = QueueItem(
                id = UUID.randomUUID().toString(),
                queueId = _uiState.value.currentPlayingQueueId,
                mediaId = "stream_${System.currentTimeMillis()}",
                title = effectiveTitle,
                artistOrResolution = "Live Network Stream",
                uri = resolvedPlayUrl,
                artworkUri = resolvedThumb,
                mediaType = MediaType.VIDEO,
                durationMs = 0L,
                format = when {
                    lowerUrl.contains(".m3u8") -> "HLS"
                    lowerUrl.contains(".mpd") -> "DASH"
                    lowerUrl.startsWith("rtsp://") -> "RTSP"
                    lowerUrl.startsWith("http://") -> "HTTP"
                    else -> "STREAM"
                },
                orderIndex = 0
            )
            val currentQueue = _uiState.value.activeQueue.toMutableList()
            currentQueue.add(0, streamItem)
            _uiState.value = _uiState.value.copy(
                activeQueue = currentQueue,
                isStreamDialogVisible = false,
                isVideoPlayerFullscreen = true
            )
            playbackManager.playItem(streamItem, autoPlay = true)
        }
    }

    @Volatile
    var lastDirectPlaySourceUrl: String = ""
        private set

    fun playDirectSharedStream(
        originalUrl: String,
        resolvedStreamUrl: String,
        title: String,
        thumbnailUrl: String,
        durationMs: Long
    ) {
        val cleanOriginal = normalizeStreamUrl(originalUrl)
        val cleanStream = normalizeStreamUrl(resolvedStreamUrl)
        lastDirectPlaySourceUrl = cleanOriginal.ifBlank { cleanStream }

        if (cleanStream.isBlank() || (cleanStream == cleanOriginal && isSocialOrExtractorUrl(cleanOriginal))) {
            playNetworkStream(title, cleanOriginal.ifBlank { cleanStream })
            return
        }

        val currentMedia = playbackState.value.currentItem
        if (currentMedia?.mediaType == MediaType.AUDIO) {
            wasMusicPlayingBeforeVideo = playbackState.value.isPlaying
            savedMusicQueue = _uiState.value.activeQueue
            savedMusicIndex = playbackState.value.currentQueueIndex
            savedMusicPositionMs = playbackState.value.positionMs
            playbackManager.pause()
        } else {
            wasMusicPlayingBeforeVideo = false
        }

        val effectiveTitle = title.trim().ifBlank {
            cleanStream.substringAfterLast("/").substringBefore("?").ifBlank { "Shared Stream" }
        }
        val lowerUrl = cleanStream.lowercase()
        val streamItem = QueueItem(
            id = UUID.randomUUID().toString(),
            queueId = _uiState.value.currentPlayingQueueId,
            mediaId = "stream_${System.currentTimeMillis()}",
            title = effectiveTitle,
            artistOrResolution = "Direct Stream",
            uri = cleanStream,
            artworkUri = thumbnailUrl,
            mediaType = MediaType.VIDEO,
            durationMs = durationMs.coerceAtLeast(0L),
            format = when {
                lowerUrl.contains(".m3u8") -> "HLS"
                lowerUrl.contains(".mpd") -> "DASH"
                lowerUrl.startsWith("rtsp://") -> "RTSP"
                else -> "STREAM"
            },
            orderIndex = 0
        )
        val currentQueue = _uiState.value.activeQueue.toMutableList()
        currentQueue.add(0, streamItem)
        _uiState.value = _uiState.value.copy(
            activeQueue = currentQueue,
            isStreamDialogVisible = false,
            isVideoPlayerFullscreen = true
        )
        playbackManager.playItem(streamItem, autoPlay = true)
    }

    fun downloadCurrentStreamFromVideoPlayer() {
        val item = playbackState.value.currentItem ?: return
        val sourceUrl = lastDirectPlaySourceUrl.takeIf { it.isNotBlank() } ?: item.uri
        val taskId = com.kclab.kcplayer.downloader.DownloadProgressHub.nextTaskId()
        val dedupKey = com.kclab.kcplayer.downloader.ProMediaParser.buildDownloadDedupKey(
            sourcePageUrl = sourceUrl,
            isAudioOnly = false,
            resolutionHeight = 0,
            qualityLabel = item.format.ifBlank { "MP4" },
            outputExt = "mp4"
        )
        val req = com.kclab.kcplayer.downloader.ProDownloadRequest(
            taskId = taskId,
            sourcePageUrl = sourceUrl,
            title = item.title.ifBlank { "KC Stream Video" },
            thumbnailUrl = item.artworkUri,
            qualityLabel = item.format.ifBlank { "MP4" },
            codecLabel = "MP4",
            videoUrl = item.uri,
            outputExt = "mp4",
            isAdaptiveVideo = false,
            isProgressive = !item.uri.lowercase().contains(".m3u8"),
            isHls = item.uri.lowercase().contains(".m3u8"),
            isAudioOnly = false,
            dedupKey = dedupKey
        )
        val enqueuedId = com.kclab.kcplayer.downloader.DownloadForegroundService.enqueueProDownload(app, req)
        val msg = if (enqueuedId < 0L) {
            "'${item.title}' is already downloading or completed"
        } else {
            "Downloading '${item.title}' in background..."
        }
        android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun playNetworkStream(url: String, openAsAudio: Boolean) {
        val normalizedUrl = normalizeStreamUrl(url)
        if (normalizedUrl.isBlank()) return
        addRecentStreamUrl(normalizedUrl)
        val title = normalizedUrl.substringAfterLast("/").substringBefore("?").ifBlank { "Network Stream" }
        val lower = normalizedUrl.lowercase()
        val isAudioExt = openAsAudio || lower.endsWith(".mp3") || lower.endsWith(".aac") ||
            lower.endsWith(".flac") || lower.endsWith(".wav") || lower.endsWith(".m4a") || lower.endsWith(".ogg")
        if (isAudioExt) {
            viewModelScope.launch {
                var resolvedAudioUrl = normalizedUrl
                var resolvedTitle = title
                var resolvedThumb = ""
                if (isSocialOrExtractorUrl(normalizedUrl)) {
                    val info = kotlinx.coroutines.withContext(Dispatchers.IO) {
                        com.kclab.kcplayer.downloader.YouTubeExtractorEngine.extractMetadata(normalizedUrl)
                    }
                    val audioOpt = info.qualityOptions.firstOrNull { it.isAudioOnly }
                        ?: info.qualityOptions.lastOrNull()
                    if (audioOpt != null && audioOpt.videoUrl.isNotBlank()) {
                        resolvedAudioUrl = audioOpt.videoUrl
                        if (info.title.isNotBlank()) resolvedTitle = info.title
                        if (info.thumbnailUrl.isNotBlank()) resolvedThumb = info.thumbnailUrl
                    } else {
                        android.widget.Toast.makeText(
                            app,
                            info.errorMessage ?: "Could not extract playable audio stream from this link.",
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }
                }
                val item = MediaItem(
                    id = "stream_${System.currentTimeMillis()}",
                    title = resolvedTitle,
                    uri = resolvedAudioUrl,
                    artworkUri = resolvedThumb,
                    mediaType = MediaType.AUDIO,
                    durationMs = 0L,
                    format = if (lower.startsWith("http://")) "HTTP" else "STREAM",
                    artist = "Live Audio Stream"
                )
                playMediaItem(item, resume = false)
            }
        } else {
            playNetworkStream(title, normalizedUrl)
        }
    }

    fun playNetworkStreamPlaylist(
        playlistName: String,
        entries: List<com.kclab.kcplayer.downloader.ProPlaylistEntry>,
        startIndex: Int = 0,
        openAsAudio: Boolean = false
    ) {
        if (entries.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, entries.lastIndex)
        val queueId = "stream_pl_${System.currentTimeMillis()}"
        viewModelScope.launch {
            val targetEntry = entries[safeIndex]
            var resolvedStartUrl = normalizeStreamUrl(targetEntry.url)
            var resolvedStartTitle = targetEntry.title.ifBlank { "Stream Item ${safeIndex + 1}" }
            var resolvedStartThumb = targetEntry.thumbnailUrl
            if (isSocialOrExtractorUrl(resolvedStartUrl)) {
                android.widget.Toast.makeText(app, "Resolving playlist stream...", android.widget.Toast.LENGTH_SHORT).show()
                val extracted = kotlinx.coroutines.withContext(Dispatchers.IO) {
                    com.kclab.kcplayer.downloader.YouTubeExtractorEngine.extractMetadata(resolvedStartUrl)
                }
                val chosen = if (openAsAudio) {
                    extracted.qualityOptions.firstOrNull { it.isAudioOnly } ?: extracted.qualityOptions.lastOrNull()
                } else {
                    extracted.qualityOptions.firstOrNull { !it.isAudioOnly && !it.isVideoOnly }
                        ?: extracted.qualityOptions.firstOrNull { !it.isAudioOnly }
                }
                if (chosen != null && chosen.videoUrl.isNotBlank()) {
                    resolvedStartUrl = chosen.videoUrl
                    if (extracted.title.isNotBlank()) resolvedStartTitle = extracted.title
                    if (extracted.thumbnailUrl.isNotBlank()) resolvedStartThumb = extracted.thumbnailUrl
                } else {
                    android.widget.Toast.makeText(
                        app,
                        extracted.errorMessage ?: "Could not extract stream URL for '${targetEntry.title}'",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
            }
            val queueItems = entries.mapIndexed { idx, entry ->
                val itemUrl = if (idx == safeIndex) resolvedStartUrl else normalizeStreamUrl(entry.url)
                val itemTitle = if (idx == safeIndex) resolvedStartTitle else entry.title.ifBlank { "Stream ${idx + 1}" }
                val itemThumb = if (idx == safeIndex) resolvedStartThumb else entry.thumbnailUrl
                val lower = itemUrl.lowercase()
                val isAudioItem = openAsAudio || lower.endsWith(".mp3") || lower.endsWith(".aac") ||
                    lower.endsWith(".flac") || lower.endsWith(".wav") || lower.endsWith(".m4a") || lower.endsWith(".ogg")
                QueueItem(
                    id = "${queueId}_$idx",
                    queueId = queueId,
                    mediaId = "stream_${entry.id}_$idx",
                    title = itemTitle,
                    artistOrResolution = entry.uploader.ifBlank { playlistName.ifBlank { "Network Playlist" } },
                    uri = itemUrl,
                    mediaType = if (isAudioItem) MediaType.AUDIO else MediaType.VIDEO,
                    durationMs = (entry.durationSeconds * 1000L).coerceAtLeast(0L),
                    format = if (lower.contains(".m3u8")) "HLS" else if (lower.startsWith("http://")) "HTTP" else "STREAM",
                    orderIndex = idx,
                    artworkUri = itemThumb,
                    album = playlistName.ifBlank { "Network Playlist" }
                )
            }
            val startIsAudio = queueItems[safeIndex].mediaType == MediaType.AUDIO
            _uiState.value = _uiState.value.copy(
                activeQueue = queueItems,
                isAudioPlayerOpen = startIsAudio,
                isVideoPlayerFullscreen = !startIsAudio,
                isFloatingVideoPopupActive = false
            )
            playbackManager.setQueue(
                queue = queueItems,
                startIndex = safeIndex,
                autoPlay = true,
                sourceType = com.kclab.kcplayer.data.model.QueueSourceType.PLAYLIST,
                sourceLabel = playlistName.ifBlank { "Network Playlist" }
            )
        }
    }

    fun loadSavedStreamPlaylists(): List<Pair<String, String>> {
        val prefs = app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
        val raw = prefs.getString("saved_stream_playlists_json", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = org.json.JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").trim()
                    val url = obj.optString("url").trim()
                    if (name.isNotBlank() && url.isNotBlank()) add(name to url)
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveStreamPlaylist(name: String, url: String) {
        val cleanName = name.trim().ifBlank { "Stream Playlist" }
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) return
        val existing = loadSavedStreamPlaylists().filterNot { it.second.equals(cleanUrl, ignoreCase = true) }
        val updated = (listOf(cleanName to cleanUrl) + existing).take(25)
        persistSavedStreamPlaylists(updated)
    }

    fun removeSavedStreamPlaylist(url: String) {
        val updated = loadSavedStreamPlaylists().filterNot { it.second.equals(url.trim(), ignoreCase = true) }
        persistSavedStreamPlaylists(updated)
    }

    private fun persistSavedStreamPlaylists(items: List<Pair<String, String>>) {
        val arr = org.json.JSONArray()
        items.forEach { (name, url) ->
            arr.put(
                org.json.JSONObject()
                    .put("name", name)
                    .put("url", url)
            )
        }
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("saved_stream_playlists_json", arr.toString())
            .apply()
    }

    fun openAboutScreen() {
        _uiState.value = _uiState.value.copy(isAboutScreenOpen = true)
    }

    fun closeAboutScreen() {
        _uiState.value = _uiState.value.copy(isAboutScreenOpen = false)
    }

    fun dismissMiniPlayer() {
        playbackManager.stop()
    }

    fun setMiniPlayerEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(isMiniPlayerEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("mini_player_enabled", enabled).apply()
    }

    private var wasAudioPlayingBeforeStory = false

    fun setShowStoriesRow(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(showStoriesRow = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_stories_row", enabled).apply()
    }

    fun setStoriesMaxLengthSec(seconds: Int) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(storiesMaxLengthSec = seconds)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("stories_max_length_sec", seconds).apply()
    }

    fun markStoryAsSeen(id: String) {
        val updated = _uiState.value.seenStoryIds + id
        _uiState.value = _uiState.value.copy(seenStoryIds = updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("seen_stories", updated).apply()
    }

    fun clearSeenStoriesHistory() {
        _uiState.value = _uiState.value.copy(seenStoryIds = emptySet())
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().remove("seen_stories").apply()
    }

    fun toggleStoryMuted() {
        val newMuted = !_uiState.value.isStoryMuted
        _uiState.value = _uiState.value.copy(isStoryMuted = newMuted)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("is_story_muted", newMuted).apply()
    }

    fun openStoryViewer(stories: List<MediaItem>, initialIndex: Int) {
        val fullUnifiedQueue = buildShortsMediaList("ALL")
        val mergedStories = if (stories.isNotEmpty()) {
            (stories + fullUnifiedQueue).distinctBy { it.id }
        } else {
            fullUnifiedQueue
        }
        val safeIndex = initialIndex.coerceIn(0, (mergedStories.size - 1).coerceAtLeast(0))
        Log.d("KCStory", "Story opened index: $safeIndex reason: user_avatar_tap")
        wasAudioPlayingBeforeStory = playbackState.value.isPlaying
        if (wasAudioPlayingBeforeStory) {
            playbackManager.pause()
        }
        _uiState.value = _uiState.value.copy(
            isStoryViewerOpen = true,
            activeStories = mergedStories,
            currentStoryIndex = safeIndex,
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsSourceFilter = "ALL")
        )
        if (mergedStories.isNotEmpty()) {
            markStoryAsSeen(mergedStories[safeIndex].id)
        }
    }

    fun setStoryIndex(index: Int, reason: String = "auto") {
        val stories = _uiState.value.activeStories
        if (index in stories.indices) {
            Log.d("KCStory", "Story advance to index: $index reason: $reason")
            _uiState.value = _uiState.value.copy(currentStoryIndex = index)
            markStoryAsSeen(stories[index].id)
        } else {
            Log.d("KCStory", "Story closed at index: $index reason: $reason")
            closeStoryViewer()
        }
    }

    fun closeStoryViewer() {
        Log.d("KCStory", "Story viewer closed")
        _uiState.value = _uiState.value.copy(
            isStoryViewerOpen = false,
            activeStories = emptyList(),
            currentStoryIndex = 0
        )
        if (wasAudioPlayingBeforeStory) {
            wasAudioPlayingBeforeStory = false
            playbackManager.play()
        }
    }

    private val subPageBackStack = ArrayDeque<SubPage>()

    fun openAudioTagEditor(targetSong: MediaItem? = null) {
        _uiState.value = _uiState.value.copy(tagEditorTargetAudio = targetSong)
        navigateToSubPage(SubPage.AUDIO_TAG_EDITOR)
    }

    private val trackableToolSubPages = setOf(
        SubPage.STATUS_SAVER,
        SubPage.TOOLS_CASTING,
        SubPage.NETWORK_STREAM,
        SubPage.VIDEO_DOWNLOADER,
        SubPage.SHARE_RECEIVE,
        SubPage.PLAYLISTS,
        SubPage.CHAPTER_VIDEOS,
        SubPage.PRIVATE_VIDEOS,
        SubPage.VIDEO_RECORDER_FILTERS,
        SubPage.TOOLS_BATCH_RENAME,
        SubPage.TOOLS_FILE_HASH,
        SubPage.AUDIO_TAG_EDITOR,
        SubPage.EQUALIZER,
        SubPage.STATISTICS,
        SubPage.HISTORY,
        SubPage.TOOLS_LOG_VIEWER
    )

    fun navigateToSubPage(subPage: SubPage) {
        val wasPrivate = _uiState.value.currentSubPage == SubPage.PRIVATE_VIDEOS && subPage != SubPage.PRIVATE_VIDEOS
        if (_uiState.value.currentSubPage != SubPage.NONE && _uiState.value.currentSubPage != subPage) {
            subPageBackStack.addLast(_uiState.value.currentSubPage)
        }
        val updatedRecentTools = if (subPage in trackableToolSubPages) {
            val nextList = (listOf(subPage.name) + _uiState.value.recentTools.filter { it != subPage.name }).take(8)
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("recent_tools", nextList.joinToString(",")).apply()
            nextList
        } else {
            _uiState.value.recentTools
        }
        _uiState.value = _uiState.value.copy(
            currentSubPage = subPage,
            recentTools = updatedRecentTools,
            isPrivateVaultUnlocked = if (wasPrivate || subPage == SubPage.PRIVATE_VIDEOS) false else _uiState.value.isPrivateVaultUnlocked,
            tagEditorTargetAudio = if (subPage == SubPage.AUDIO_TAG_EDITOR) _uiState.value.tagEditorTargetAudio else null
        )
    }

    fun updateToolsOrder(newOrder: List<String>) {
        val clean = newOrder.distinct().filter { it.isNotBlank() }
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("tools_grid_order", clean.joinToString(",")).apply()
        _uiState.value = _uiState.value.copy(toolsOrder = clean)
    }

    fun resetToolsOrder() {
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().remove("tools_grid_order").apply()
        _uiState.value = _uiState.value.copy(toolsOrder = emptyList())
    }

    fun navigateBack(): Boolean {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
            return true
        }
        if (_uiState.value.isStoryViewerOpen) {
            closeStoryViewer()
            return true
        }
        if (_uiState.value.isAudioPlayerOpen) {
            closeAudioPlayer()
            return true
        }
        if (_uiState.value.selectedFolderNames.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(selectedFolderNames = emptySet())
            return true
        }
        if (_uiState.value.selectedMediaIds.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(selectedMediaIds = emptySet())
            return true
        }
        if (_uiState.value.searchQuery.isNotEmpty()) {
            _uiState.value = _uiState.value.copy(searchQuery = "")
            return true
        }
        if (_uiState.value.selectedFolder != null) {
            _uiState.value = _uiState.value.copy(
                selectedFolder = null,
                currentSection = if (_uiState.value.isFolderLayoutLocked) HomeSection.FOLDERS else _uiState.value.currentSection
            )
            return true
        }
        if (subPageBackStack.isNotEmpty()) {
            val prevSub = subPageBackStack.removeLast()
            _uiState.value = _uiState.value.copy(
                currentSubPage = prevSub,
                isPrivateVaultUnlocked = false,
                tagEditorTargetAudio = if (prevSub == SubPage.AUDIO_TAG_EDITOR) _uiState.value.tagEditorTargetAudio else null
            )
            return true
        }
        if (_uiState.value.currentSubPage != SubPage.NONE) {
            _uiState.value = _uiState.value.copy(
                currentSubPage = SubPage.NONE,
                isPrivateVaultUnlocked = false,
                tagEditorTargetAudio = null
            )
            return true
        }
        if (sectionBackStack.isNotEmpty()) {
            val rawPrev = sectionBackStack.removeLast()
            val prev = if (rawPrev == HomeSection.VIDEOS && _uiState.value.isFolderLayoutLocked) {
                HomeSection.FOLDERS
            } else {
                rawPrev
            }
            if (prev == _uiState.value.currentSection && sectionBackStack.isEmpty()) {
                return false
            }
            _uiState.value = _uiState.value.copy(
                currentSection = prev,
                isPrivateVaultUnlocked = false
            )
            return true
        }
        return false
    }

    fun canNavigateBack(): Boolean {
        return _uiState.value.isVideoPlayerFullscreen ||
               _uiState.value.isStoryViewerOpen ||
               _uiState.value.isAudioPlayerOpen ||
               _uiState.value.selectedFolderNames.isNotEmpty() ||
               _uiState.value.selectedMediaIds.isNotEmpty() ||
               _uiState.value.searchQuery.isNotEmpty() ||
               _uiState.value.selectedFolder != null ||
               subPageBackStack.isNotEmpty() ||
               _uiState.value.currentSubPage != SubPage.NONE ||
               sectionBackStack.isNotEmpty()
    }

    fun toggleStoriesRow() {
        val next = !_uiState.value.showStoriesRow
        _uiState.value = _uiState.value.copy(showStoriesRow = next)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("show_stories_row", next).apply()
    }

    fun cycleVideoGridColumns(isLandscape: Boolean = false) {
        val current = _uiState.value.videoGridColumns
        val next = if (isLandscape) {
            when (current) {
                4 -> 5
                5 -> 6
                else -> 4
            }
        } else {
            when (current) {
                2 -> 3
                3 -> 4
                else -> 2
            }
        }
        _uiState.value = _uiState.value.copy(videoGridColumns = next)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("video_grid_columns", next).apply()
    }

    private fun whatsappStatusVideosAsMediaItems(): List<MediaItem> {
        return _uiState.value.statusItems
            .filter { it.isVideo }
            .mapNotNull { st ->
                val rawName = st.displayName.ifBlank { st.file?.name ?: "WhatsApp Status.mp4" }
                val resolvedUri = st.uri.ifBlank { st.file?.let { Uri.fromFile(it).toString() } ?: "" }
                if (resolvedUri.isBlank()) return@mapNotNull null
                val modifiedMs = st.file?.lastModified()?.takeIf { it > 0L } ?: System.currentTimeMillis()
                MediaItem(
                    id = "wa_status_${st.id}",
                    title = rawName.substringBeforeLast(".").ifBlank { rawName },
                    fileName = rawName,
                    filePath = st.file?.absolutePath ?: "",
                    folderName = "WhatsApp Status",
                    uri = resolvedUri,
                    mediaType = MediaType.VIDEO,
                    durationMs = 30_000L,
                    sizeBytes = st.file?.length() ?: 0L,
                    dateAdded = modifiedMs,
                    dateModified = modifiedMs,
                    format = rawName.substringAfterLast(".", "MP4").uppercase(),
                    mimeType = "video/mp4"
                )
            }
            .sortedWith { a, b -> com.kclab.kcplayer.util.NaturalSort.compare(a.title, b.title) }
    }

    fun buildShortsMediaList(sourceFilter: String = _uiState.value.shortsSourceFilter): List<MediaItem> {
        val excluded = _uiState.value.excludedShortsFolders
        val allVids = allVideos.value.filter { !it.isHidden && !excluded.contains(it.folderName) }
        val maxDurationMs = (_uiState.value.storiesMaxLengthSec.coerceAtLeast(15)) * 1000L
        val virtualMinDurationMs = maxOf(
            com.kclab.kcplayer.util.SilentSubjectFramingHelper.VIRTUAL_SHORT_MIN_DURATION_MS,
            maxDurationMs
        )
        val naturalSortedAll = allVids.sortedWith { a, b ->
            com.kclab.kcplayer.util.NaturalSort.compare(a.title, b.title)
        }
        val localShorts = naturalSortedAll.filter { it.durationMs in 1..maxDurationMs }
        val virtualLongs = naturalSortedAll.filter { it.durationMs > virtualMinDurationMs }
        val waVideos = if (_uiState.value.includeWhatsappInShorts) whatsappStatusVideosAsMediaItems() else emptyList()

        return when (sourceFilter.uppercase()) {
            "WHATSAPP" -> whatsappStatusVideosAsMediaItems()
            "VIRTUAL" -> virtualLongs
            "LOCAL" -> if (localShorts.isNotEmpty()) localShorts else naturalSortedAll.take(30)
            else -> {
                val combined = (localShorts + waVideos + virtualLongs).distinctBy { it.id }
                if (combined.isNotEmpty()) combined else naturalSortedAll
            }
        }
    }

    fun setShortsSourceFilter(source: String) {
        val normalized = source.uppercase()
        if (normalized == "WHATSAPP" || normalized == "ALL") {
            loadWhatsAppStatuses()
        }
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsSourceFilter = normalized)
        )
        val rebuilt = buildShortsMediaList(normalized)
        if (_uiState.value.isStoryViewerOpen && rebuilt.isNotEmpty()) {
            val ordered = com.kclab.kcplayer.util.QShotPreferenceScorer.rankVideosForQShotFeed(
                context = app,
                videos = rebuilt
            )
            _uiState.value = _uiState.value.copy(
                activeStories = ordered,
                currentStoryIndex = 0
            )
        }
    }

    fun toggleAutoMusicSilentShorts() {
        val next = !_uiState.value.autoMusicSilentShorts
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(autoMusicSilentShorts = next)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_music_silent_shorts", next).apply()
    }

    fun openShortsFeed() {
        loadWhatsAppStatuses()
        val baseList = buildShortsMediaList(_uiState.value.shortsSourceFilter)
        val targetList = com.kclab.kcplayer.util.QShotPreferenceScorer.rankVideosForQShotFeed(
            context = app,
            videos = baseList
        )
        openStoryViewer(targetList, 0)
    }

    fun openCurrentVideoAsShort() {
        loadWhatsAppStatuses()
        val currentQueueItem = playbackState.value.currentItem ?: return
        val currentMedia = allVideos.value.find { it.id == currentQueueItem.mediaId }
            ?: MediaItem(
                id = currentQueueItem.mediaId,
                title = currentQueueItem.title,
                filePath = currentQueueItem.uri,
                uri = currentQueueItem.uri,
                mediaType = MediaType.VIDEO,
                durationMs = playbackState.value.durationMs.coerceAtLeast(currentQueueItem.durationMs),
                format = currentQueueItem.format,
                artworkUri = currentQueueItem.artworkUri
            )
        val others = buildShortsMediaList("ALL").filter { it.id != currentMedia.id }
        val rankedOthers = com.kclab.kcplayer.util.QShotPreferenceScorer.rankVideosForQShotFeed(
            context = app,
            videos = others
        )
        val finalStories = listOf(currentMedia) + rankedOthers
        closeVideoPlayer()
        openStoryViewer(finalStories, 0)
    }

    fun shuffleActiveShorts() {
        val current = _uiState.value.activeStories
        if (current.size > 1) {
            _uiState.value = _uiState.value.copy(
                activeStories = current.shuffled(),
                currentStoryIndex = 0
            )
        }
    }

    fun setHideShortsFromAllVideos(hide: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(hideShortsFromAllVideos = hide)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("hide_shorts_from_all_videos", hide).apply()
    }

    fun setAutoShuffleShorts(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(autoShuffleShorts = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("auto_shuffle_shorts", enabled).apply()
    }

    // --- Persisted Video Timestamp Bookmarks ---
    private fun loadBookmarksFromPrefs(prefs: android.content.SharedPreferences): Map<String, List<VideoBookmark>> {
        val raw = prefs.getStringSet("video_bookmarks_entries", emptySet()) ?: emptySet()
        val grouped = mutableMapOf<String, MutableList<VideoBookmark>>()
        raw.forEach { line ->
            val parts = line.split("||")
            if (parts.size >= 4) {
                val pos = parts[3].toLongOrNull() ?: return@forEach
                val bm = VideoBookmark(id = parts[0], label = parts[2], positionMs = pos)
                grouped.getOrPut(parts[1]) { mutableListOf() }.add(bm)
            }
        }
        return grouped.mapValues { (_, list) -> list.sortedBy { it.positionMs } }
    }

    private fun persistBookmarks(map: Map<String, List<VideoBookmark>>) {
        val serialized = mutableSetOf<String>()
        map.forEach { (videoId, list) ->
            list.forEach { bm ->
                val safeLabel = bm.label.replace("||", " ").trim().ifBlank { "Bookmark" }
                serialized.add("${bm.id}||$videoId||$safeLabel||${bm.positionMs}")
            }
        }
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("video_bookmarks_entries", serialized).apply()
    }

    fun syncBookmarksForVideo(videoId: String) {
        val list = _uiState.value.savedVideoBookmarks[videoId].orEmpty()
        playbackManager.setBookmarks(list)
    }

    fun addTimestampBookmark(videoId: String, positionMs: Long, customLabel: String? = null): VideoBookmark {
        val currentMap = _uiState.value.savedVideoBookmarks.toMutableMap()
        val existing = currentMap[videoId].orEmpty()
        val bm = VideoBookmark(
            id = "bm_${System.currentTimeMillis()}",
            positionMs = positionMs.coerceAtLeast(0L),
            label = customLabel?.trim()?.takeIf { it.isNotBlank() } ?: "Bookmark #${existing.size + 1}"
        )
        val updatedList = (existing + bm).sortedBy { it.positionMs }
        currentMap[videoId] = updatedList
        _uiState.value = _uiState.value.copy(savedVideoBookmarks = currentMap)
        persistBookmarks(currentMap)
        playbackManager.setBookmarks(updatedList)
        return bm
    }

    fun removeTimestampBookmark(videoId: String, bookmarkId: String) {
        val currentMap = _uiState.value.savedVideoBookmarks.toMutableMap()
        val updatedList = currentMap[videoId].orEmpty().filterNot { it.id == bookmarkId }
        if (updatedList.isEmpty()) currentMap.remove(videoId) else currentMap[videoId] = updatedList
        _uiState.value = _uiState.value.copy(savedVideoBookmarks = currentMap)
        persistBookmarks(currentMap)
        playbackManager.setBookmarks(updatedList)
    }

    fun clearTimestampBookmarksForVideo(videoId: String) {
        val currentMap = _uiState.value.savedVideoBookmarks.toMutableMap()
        if (videoId.isNotBlank()) {
            currentMap.remove(videoId)
            _uiState.value = _uiState.value.copy(savedVideoBookmarks = currentMap)
            persistBookmarks(currentMap)
        }
        playbackManager.setBookmarks(emptyList())
    }

    fun clearVideoChaptersForVideo(videoId: String) {
        if (videoId.isBlank()) return
        val current = _uiState.value.videoChapters.toMutableMap()
        current.remove(videoId)
        _uiState.value = _uiState.value.copy(videoChapters = current)
        saveChaptersToPrefs(current)
        saveChaptersSidecarFileAsync(current)
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { app.database.mediaDao().deleteChaptersForVideo(videoId) }
        }
    }

    // --- Chapters Management (Room + SharedPreferences + Persistent Sidecar + Embedded Sync) ---
    private suspend fun loadChaptersFromRoomAndPrefs(
        prefs: android.content.SharedPreferences
    ): Map<String, List<VideoChapterItem>> {
        val merged = loadChaptersFromPrefs(prefs).toMutableMap()
        val sidecarMap = loadChaptersSidecarFile()
        sidecarMap.forEach { (vId, list) ->
            if (list.isNotEmpty()) {
                val combined = (merged[vId].orEmpty() + list)
                    .distinctBy { "${it.positionMs / 1000L}_${it.title.lowercase()}" }
                    .sortedBy { it.positionMs }
                merged[vId] = combined
            }
        }
        val roomRows: List<com.kclab.kcplayer.data.local.VideoChapterEntity> =
            runCatching { app.database.mediaDao().getAllVideoChaptersOnce() }.getOrDefault(emptyList())
        if (roomRows.isEmpty()) {
            if (merged.isNotEmpty()) {
                val entities = merged.values.flatten().map {
                    com.kclab.kcplayer.data.local.VideoChapterEntity(
                        id = it.id,
                        videoId = it.videoId,
                        title = it.title,
                        positionMs = it.positionMs
                    )
                }
                runCatching { app.database.mediaDao().insertVideoChapters(entities) }
            }
            return merged
        }
        roomRows.groupBy { it.videoId }.forEach { (vId, rows) ->
            val fromRoom = rows.map {
                VideoChapterItem(
                    id = it.id,
                    videoId = it.videoId,
                    title = it.title,
                    positionMs = it.positionMs
                )
            }
            merged[vId] = (merged[vId].orEmpty() + fromRoom)
                .distinctBy { "${it.positionMs / 1000L}_${it.title.lowercase()}" }
                .sortedBy { it.positionMs }
        }
        return merged
    }

    private fun loadChaptersSidecarFile(): Map<String, List<VideoChapterItem>> {
        return runCatching {
            val dir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
                app,
                com.kclab.kcplayer.util.KCStorageFeature.CHAPTERS_META
            )
            val file = java.io.File(dir, "chapters_store.json")
            if (!file.exists() || !file.canRead()) return emptyMap()
            val root = org.json.JSONObject(file.readText())
            val out = mutableMapOf<String, List<VideoChapterItem>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val videoId = keys.next()
                val arr = root.optJSONArray(videoId) ?: continue
                val items = mutableListOf<VideoChapterItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").ifBlank { UUID.randomUUID().toString() }
                    val title = obj.optString("title").ifBlank { "Chapter ${i + 1}" }
                    val pos = obj.optLong("positionMs", 0L).coerceAtLeast(0L)
                    val embedded = obj.optBoolean("isEmbedded", false)
                    items.add(VideoChapterItem(id = id, videoId = videoId, title = title, positionMs = pos, isEmbedded = embedded))
                }
                if (items.isNotEmpty()) {
                    out[videoId] = items.sortedBy { it.positionMs }
                }
            }
            out
        }.getOrDefault(emptyMap())
    }

    private fun saveChaptersSidecarFileAsync(map: Map<String, List<VideoChapterItem>>) {
        val snapshot = map.mapValues { (_, v) -> v.toList() }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val dir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
                    app,
                    com.kclab.kcplayer.util.KCStorageFeature.CHAPTERS_META
                )
                val file = java.io.File(dir, "chapters_store.json")
                val root = org.json.JSONObject()
                snapshot.forEach { (videoId, list) ->
                    if (list.isNotEmpty()) {
                        val arr = org.json.JSONArray()
                        list.forEach { ch ->
                            arr.put(
                                org.json.JSONObject().apply {
                                    put("id", ch.id)
                                    put("title", ch.title)
                                    put("positionMs", ch.positionMs)
                                    put("isEmbedded", ch.isEmbedded)
                                }
                            )
                        }
                        root.put(videoId, arr)
                    }
                }
                file.writeText(root.toString())
            }
        }
    }

    fun mergeDiscoveredChaptersForVideo(videoId: String, discovered: List<VideoChapterItem>) {
        if (videoId.isBlank() || discovered.isEmpty()) return
        val current = _uiState.value.videoChapters.toMutableMap()
        val existing = current[videoId].orEmpty()
        val merged = (existing + discovered.map { it.copy(videoId = videoId) })
            .distinctBy { it.positionMs / 1000L }
            .sortedBy { it.positionMs }
        if (merged.size == existing.size && merged.zip(existing).all { (a, b) -> a.positionMs == b.positionMs && a.title == b.title }) {
            return
        }
        current[videoId] = merged
        _uiState.value = _uiState.value.copy(videoChapters = current)
        saveChaptersToPrefs(current)
        saveVideoChaptersToRoomAsync(videoId, merged)
        saveChaptersSidecarFileAsync(current)
    }

    /**
     * Scans videos for pre-existing chapters (downloaded chapter metadata, sidecar `.chapters.json`,
     * and embedded MP4 `chpl` Nero chapter atoms) so videos that already contain chapters appear
     * automatically in the Chapters screen.
     */
    fun discoverPreExistingChaptersForVideos(videos: List<MediaItem>) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val prefs = app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            val discoveredByVideo = mutableMapOf<String, List<VideoChapterItem>>()
            for (video in videos) {
                val path = video.filePath
                if (path.isBlank()) continue
                val found = mutableListOf<VideoChapterItem>()

                // 1. Chapters saved by DownloadForegroundService keyed by file path hash
                val dlKey = "video_chapters_${path.hashCode()}"
                val dlRaw = prefs.getString(dlKey, null)
                if (!dlRaw.isNullOrBlank()) {
                    runCatching {
                        val arr = org.json.JSONArray(dlRaw)
                        for (i in 0 until arr.length()) {
                            val parts = arr.optString(i).split("::")
                            val title = parts.getOrNull(0)?.trim().orEmpty().ifBlank { "Chapter ${i + 1}" }
                            val pos = parts.getOrNull(1)?.toLongOrNull() ?: continue
                            if (pos >= 0L) {
                                found.add(
                                    VideoChapterItem(
                                        id = "dl_ch_${video.id}_${pos}",
                                        videoId = video.id,
                                        title = title,
                                        positionMs = pos,
                                        isEmbedded = true
                                    )
                                )
                            }
                        }
                    }
                }

                // 2. Sidecar `<videoName>.chapters.json` next to video file
                val mediaFile = java.io.File(path)
                val sidecar = mediaFile.parentFile?.let { java.io.File(it, "${mediaFile.nameWithoutExtension}.chapters.json") }
                if (sidecar != null && sidecar.exists() && sidecar.canRead()) {
                    runCatching {
                        val arr = org.json.JSONArray(sidecar.readText())
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val pos = obj.optLong("startTimeMs", obj.optLong("positionMs", -1L))
                            val title = obj.optString("title", "Chapter ${i + 1}").ifBlank { "Chapter ${i + 1}" }
                            if (pos >= 0L) {
                                found.add(
                                    VideoChapterItem(
                                        id = "sc_ch_${video.id}_${pos}",
                                        videoId = video.id,
                                        title = title,
                                        positionMs = pos,
                                        isEmbedded = true
                                    )
                                )
                            }
                        }
                    }
                }

                // 3. Embedded MP4/M4V/MOV Nero `chpl` chapter box scan (fast header/tail read)
                val extLower = mediaFile.extension.lowercase(java.util.Locale.US)
                if (found.isEmpty() && mediaFile.exists() && mediaFile.canRead() && extLower in setOf("mp4", "m4v", "mov")) {
                    found.addAll(extractMp4ChplChapters(mediaFile, video.id))
                }

                if (found.isNotEmpty()) {
                    discoveredByVideo[video.id] = found.distinctBy { it.positionMs / 1000L }.sortedBy { it.positionMs }
                }
            }

            if (discoveredByVideo.isNotEmpty()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    val current = _uiState.value.videoChapters.toMutableMap()
                    var changed = false
                    discoveredByVideo.forEach { (videoId, list) ->
                        val existing = current[videoId].orEmpty()
                        val merged = (existing + list).distinctBy { it.positionMs / 1000L }.sortedBy { it.positionMs }
                        if (merged.size != existing.size) {
                            current[videoId] = merged
                            changed = true
                            saveVideoChaptersToRoomAsync(videoId, merged)
                        }
                    }
                    if (changed) {
                        _uiState.value = _uiState.value.copy(videoChapters = current)
                        saveChaptersToPrefs(current)
                        saveChaptersSidecarFileAsync(current)
                    }
                }
            }
        }
    }

    private fun extractMp4ChplChapters(file: java.io.File, videoId: String): List<VideoChapterItem> {
        val out = mutableListOf<VideoChapterItem>()
        runCatching {
            val len = file.length()
            if (len < 64L) return emptyList()
            val maxScanBytes = 256 * 1024
            java.io.RandomAccessFile(file, "r").use { raf ->
                val ranges = mutableListOf<Pair<Long, Int>>()
                ranges.add(0L to minOf(len, maxScanBytes.toLong()).toInt())
                if (len > maxScanBytes) {
                    val tailStart = (len - maxScanBytes).coerceAtLeast(0L)
                    ranges.add(tailStart to (len - tailStart).toInt())
                }
                for ((offset, size) in ranges) {
                    val buf = ByteArray(size)
                    raf.seek(offset)
                    raf.readFully(buf)
                    val chplIdx = indexOfAscii(buf, "chpl")
                    if (chplIdx >= 4 && chplIdx + 13 < buf.size) {
                        val boxSize = ((buf[chplIdx - 4].toInt() and 0xFF) shl 24) or
                            ((buf[chplIdx - 3].toInt() and 0xFF) shl 16) or
                            ((buf[chplIdx - 2].toInt() and 0xFF) shl 8) or
                            (buf[chplIdx - 1].toInt() and 0xFF)
                        val boxEnd = (chplIdx - 4 + boxSize).coerceAtMost(buf.size)
                        val version = buf[chplIdx + 4].toInt() and 0xFF
                        var cursor = if (version == 1) chplIdx + 12 else chplIdx + 8
                        if (cursor >= boxEnd) continue
                        val count = buf[cursor].toInt() and 0xFF
                        cursor++
                        for (i in 0 until count) {
                            if (cursor + 9 > boxEnd) break
                            var ts100ns = 0L
                            for (b in 0 until 8) {
                                ts100ns = (ts100ns shl 8) or (buf[cursor + b].toLong() and 0xFFL)
                            }
                            cursor += 8
                            val strLen = buf[cursor].toInt() and 0xFF
                            cursor++
                            if (cursor + strLen > boxEnd) break
                            val title = String(buf, cursor, strLen, Charsets.UTF_8)
                                .trim()
                                .ifBlank { "Chapter ${i + 1}" }
                            cursor += strLen
                            val posMs = (ts100ns / 10_000L).coerceAtLeast(0L)
                            out.add(
                                VideoChapterItem(
                                    id = "mp4_ch_${videoId}_${posMs}_$i",
                                    videoId = videoId,
                                    title = title,
                                    positionMs = posMs,
                                    isEmbedded = true
                                )
                            )
                        }
                        if (out.isNotEmpty()) break
                    }
                }
            }
        }
        return out
    }

    private fun indexOfAscii(haystack: ByteArray, needle: String): Int {
        val n = needle.toByteArray(Charsets.US_ASCII)
        outer@ for (i in 0..(haystack.size - n.size)) {
            for (j in n.indices) {
                if (haystack[i + j] != n[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun saveVideoChaptersToRoomAsync(videoId: String, items: List<VideoChapterItem>) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                app.database.mediaDao().deleteChaptersForVideo(videoId)
                if (items.isNotEmpty()) {
                    app.database.mediaDao().insertVideoChapters(
                        items.map {
                            com.kclab.kcplayer.data.local.VideoChapterEntity(
                                id = it.id,
                                videoId = it.videoId,
                                title = it.title,
                                positionMs = it.positionMs
                            )
                        }
                    )
                }
            }
        }
    }

    internal fun loadChaptersFromPrefs(prefs: android.content.SharedPreferences): Map<String, List<VideoChapterItem>> {
        val raw = prefs.getStringSet("video_chapters_entries", emptySet()) ?: emptySet()
        val list = raw.mapNotNull { line ->
            val parts = line.split("||")
            if (parts.size >= 4) {
                val pos = parts[3].toLongOrNull() ?: return@mapNotNull null
                VideoChapterItem(id = parts[0], videoId = parts[1], title = parts[2], positionMs = pos)
            } else null
        }
        return list.groupBy { it.videoId }.mapValues { (_, v) -> v.sortedBy { it.positionMs } }
    }

    private fun saveChaptersToPrefs(map: Map<String, List<VideoChapterItem>>) {
        val entries = map.values.flatten().map { "${it.id}||${it.videoId}||${it.title.replace("||", " ")}||${it.positionMs}" }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("video_chapters_entries", entries).apply()
    }

    fun getChaptersForVideo(videoId: String): List<VideoChapterItem> {
        return _uiState.value.videoChapters[videoId].orEmpty().sortedBy { it.positionMs }
    }

    fun addVideoChapter(videoId: String, title: String, positionMs: Long) {
        val trimmed = title.trim().ifBlank { "Chapter" }
        val current = _uiState.value.videoChapters.toMutableMap()
        val list = current[videoId].orEmpty().toMutableList()
        list.add(
            VideoChapterItem(
                id = UUID.randomUUID().toString(),
                videoId = videoId,
                title = trimmed,
                positionMs = positionMs.coerceAtLeast(0L)
            )
        )
        val sorted = list.sortedBy { it.positionMs }
        current[videoId] = sorted
        _uiState.value = _uiState.value.copy(videoChapters = current)
        saveChaptersToPrefs(current)
        saveVideoChaptersToRoomAsync(videoId, sorted)
        saveChaptersSidecarFileAsync(current)
    }

    fun removeVideoChapter(videoId: String, chapterId: String) {
        val current = _uiState.value.videoChapters.toMutableMap()
        val updated = current[videoId].orEmpty().filterNot { it.id == chapterId }
        if (updated.isEmpty()) current.remove(videoId) else current[videoId] = updated
        _uiState.value = _uiState.value.copy(videoChapters = current)
        saveChaptersToPrefs(current)
        saveVideoChaptersToRoomAsync(videoId, updated)
        saveChaptersSidecarFileAsync(current)
    }

    private fun loadLearnedIntroSkipsFromPrefs(prefs: android.content.SharedPreferences): Map<String, Pair<Long, Long>> {
        val raw = prefs.getStringSet("learned_folder_intro_skips", emptySet()) ?: emptySet()
        val out = mutableMapOf<String, Pair<Long, Long>>()
        raw.forEach { entry ->
            val parts = entry.split("||")
            if (parts.size >= 3) {
                val folder = parts[0]
                val s = parts[1].toLongOrNull() ?: 0L
                val e = parts[2].toLongOrNull() ?: 0L
                if (folder.isNotBlank() && e > s + 3_000L) {
                    out[folder] = s to e
                }
            }
        }
        return out
    }

    fun recordLearnedIntroSkip(folderName: String, startMs: Long, targetEndMs: Long) {
        val key = folderName.trim()
        if (key.isBlank() || targetEndMs <= startMs + 3_000L) return
        val updated = _uiState.value.learnedFolderIntroSkips.toMutableMap()
        updated[key] = startMs.coerceAtLeast(0L) to targetEndMs
        _uiState.value = _uiState.value.copy(learnedFolderIntroSkips = updated)
        val encoded = updated.entries.map { (k, pair) ->
            "${k.replace("||", " ")}||${pair.first}||${pair.second}"
        }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("learned_folder_intro_skips", encoded).apply()
    }

    fun updateVideoChapter(videoId: String, chapterId: String, newTitle: String, newPositionMs: Long? = null) {
        val cleanTitle = newTitle.trim().ifBlank { return }
        val current = _uiState.value.videoChapters.toMutableMap()
        val updated = current[videoId].orEmpty().map { ch ->
            if (ch.id == chapterId) {
                ch.copy(
                    title = cleanTitle,
                    positionMs = (newPositionMs ?: ch.positionMs).coerceAtLeast(0L)
                )
            } else {
                ch
            }
        }.sortedBy { it.positionMs }
        if (updated.isNotEmpty()) {
            current[videoId] = updated
            _uiState.value = _uiState.value.copy(videoChapters = current)
            saveChaptersToPrefs(current)
            saveVideoChaptersToRoomAsync(videoId, updated)
            saveChaptersSidecarFileAsync(current)
        }
    }

    fun autoGenerateChapters(video: MediaItem, partsCount: Int = 5) {
        val duration = video.durationMs.coerceAtLeast(60_000L)
        val step = duration / partsCount.coerceAtLeast(2)
        val current = _uiState.value.videoChapters.toMutableMap()
        val generated = (0 until partsCount).map { idx ->
            val label = when (idx) {
                0 -> "Intro & Opening"
                partsCount - 1 -> "Climax & Outro"
                else -> "Part ${idx + 1}"
            }
            VideoChapterItem(
                id = UUID.randomUUID().toString(),
                videoId = video.id,
                title = label,
                positionMs = idx * step
            )
        }
        current[video.id] = generated
        _uiState.value = _uiState.value.copy(videoChapters = current)
        saveChaptersToPrefs(current)
        saveVideoChaptersToRoomAsync(video.id, generated)
        saveChaptersSidecarFileAsync(current)
    }

    /**
     * Exports currently loaded subtitle cues to a `.srt` file in `/storage/emulated/0/KC Player/Subtitles/`.
     */
    fun exportCurrentSubtitlesAsSrt(onResult: (String) -> Unit = {}) {
        val currentItem = playbackState.value.currentItem
        val parsed = playbackManager.getParsedSubtitleCues()
        if (parsed.isEmpty()) {
            onResult("No active subtitles to export. Load subtitles first.")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val baseDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
                    app,
                    com.kclab.kcplayer.util.KCStorageFeature.SUBTITLES
                )
                if (!baseDir.exists()) baseDir.mkdirs()
                val safeTitle = (currentItem?.title ?: "KC_Video")
                    .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
                    .trim()
                    .ifBlank { "KC_Video" }
                val srtFile = java.io.File(baseDir, "$safeTitle.srt")
                val sb = StringBuilder()
                parsed.forEachIndexed { idx, cue ->
                    val startMs = cue.startMs.coerceAtLeast(0L)
                    val endMs = cue.endMs.coerceAtLeast(startMs + 500L)
                    fun fmtSrtTime(ms: Long): String {
                        val h = ms / 3_600_000L
                        val m = (ms % 3_600_000L) / 60_000L
                        val s = (ms % 60_000L) / 1_000L
                        val millis = ms % 1_000L
                        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", h, m, s, millis)
                    }
                    sb.append(idx + 1).append('\n')
                    sb.append(fmtSrtTime(startMs)).append(" --> ").append(fmtSrtTime(endMs)).append('\n')
                    sb.append(cue.text.trim()).append("\n\n")
                }
                srtFile.writeText(sb.toString(), Charsets.UTF_8)
                srtFile
            }.onSuccess { file ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onResult("Saved .srt to ${file.absolutePath}")
                }
            }.onFailure { err ->
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    onResult("Export failed: ${err.message ?: "Storage error"}")
                }
            }
        }
    }

    /**
     * Resets all on-device Q-Shot preference learning & folder intro/outro skip learning data.
     */
    fun resetAllLearningData(onResult: (String) -> Unit = {}) {
        com.kclab.kcplayer.util.QShotPreferenceScorer.resetAllLearningData(app)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .remove("learned_folder_intro_skips")
            .apply()
        _uiState.value = _uiState.value.copy(
            learnedFolderIntroSkips = emptyMap(),
            learnedQShotCount = 0
        )
        onResult("All on-device preference & skip learning data reset")
    }

    // --- User Playlists Management ---
    private fun loadPlaylistsFromPrefs(prefs: android.content.SharedPreferences): List<UserPlaylist> {
        val raw = prefs.getStringSet("user_playlists_entries", emptySet()) ?: emptySet()
        return raw.mapNotNull { line ->
            val parts = line.split("||")
            if (parts.size >= 4) {
                val created = parts[2].toLongOrNull() ?: System.currentTimeMillis()
                val mediaIds = if (parts[3].isBlank()) emptyList() else parts[3].split(",").filter { it.isNotBlank() }
                UserPlaylist(id = parts[0], name = parts[1], mediaIds = mediaIds, createdAt = created)
            } else null
        }.sortedByDescending { it.createdAt }
    }

    private fun savePlaylistsToPrefs(playlists: List<UserPlaylist>) {
        val entries = playlists.map { pl ->
            "${pl.id}||${pl.name.replace("||", " ")}||${pl.createdAt}||${pl.mediaIds.joinToString(",")}"
        }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("user_playlists_entries", entries).apply()
    }

    fun createPlaylist(name: String, initialMediaIds: List<String> = emptyList()) {
        val trimmed = name.trim().ifBlank { "My Playlist" }
        val newPl = UserPlaylist(
            id = UUID.randomUUID().toString(),
            name = trimmed,
            mediaIds = initialMediaIds.distinct(),
            createdAt = System.currentTimeMillis()
        )
        val updated = listOf(newPl) + _uiState.value.userPlaylists
        _uiState.value = _uiState.value.copy(userPlaylists = updated)
        savePlaylistsToPrefs(updated)
    }

    fun deletePlaylist(playlistId: String) {
        val updated = _uiState.value.userPlaylists.filterNot { it.id == playlistId }
        _uiState.value = _uiState.value.copy(userPlaylists = updated)
        savePlaylistsToPrefs(updated)
    }

    fun addMediaToPlaylist(playlistId: String, mediaId: String) {
        val updated = _uiState.value.userPlaylists.map { pl ->
            if (pl.id == playlistId && !pl.mediaIds.contains(mediaId)) {
                pl.copy(mediaIds = pl.mediaIds + mediaId)
            } else pl
        }
        _uiState.value = _uiState.value.copy(userPlaylists = updated)
        savePlaylistsToPrefs(updated)
    }

    fun removeMediaFromPlaylist(playlistId: String, mediaId: String) {
        val updated = _uiState.value.userPlaylists.map { pl ->
            if (pl.id == playlistId) {
                pl.copy(mediaIds = pl.mediaIds.filterNot { it == mediaId })
            } else pl
        }
        _uiState.value = _uiState.value.copy(userPlaylists = updated)
        savePlaylistsToPrefs(updated)
    }

    // --- Custom & Downloaded Lyrics Management (Persisted to Local Storage + SharedPreferences) ---
    private fun getLyricsStorageDir(): java.io.File {
        return java.io.File(app.filesDir, "lyrics_storage").apply {
            if (!exists()) mkdirs()
        }
    }

    private fun safeLyricsFileName(key: String): String {
        return key.trim().replace(Regex("[^a-zA-Z0-9._-]"), "_").take(100).ifBlank { "default" } + ".lrc"
    }

    internal fun persistLyricsToDiskAndPrefs(map: Map<String, String>) {
        try {
            val entries = map.map { (k, v) -> "$k::LYR::$v" }.toSet()
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putStringSet("custom_lyrics_entries", entries).apply()
            val lyrPrefs = app.getSharedPreferences("kc_lyrics_store", android.content.Context.MODE_PRIVATE)
            val editor = lyrPrefs.edit()
            val dir = getLyricsStorageDir()
            for ((k, v) in map) {
                if (k.isNotBlank() && v.isNotBlank()) {
                    editor.putString("lyr_$k", v)
                    runCatching {
                        java.io.File(dir, safeLyricsFileName(k)).writeText(v, Charsets.UTF_8)
                    }
                }
            }
            editor.apply()
        } catch (_: Exception) {}
    }

    private fun loadLyricsFromPrefs(prefs: android.content.SharedPreferences): Map<String, String> {
        val result = mutableMapOf<String, String>()
        val raw = prefs.getStringSet("custom_lyrics_entries", emptySet()) ?: emptySet()
        for (entry in raw) {
            val idx = entry.indexOf("::LYR::")
            if (idx > 0) {
                val id = entry.substring(0, idx)
                val text = entry.substring(idx + 7)
                if (text.isNotBlank()) result[id] = text
            }
        }
        try {
            val lyrPrefs = app.getSharedPreferences("kc_lyrics_store", android.content.Context.MODE_PRIVATE)
            for ((k, v) in lyrPrefs.all) {
                if (k.startsWith("lyr_") && v is String && v.isNotBlank()) {
                    result[k.removePrefix("lyr_")] = v
                }
            }
        } catch (_: Exception) {}
        return result
    }

    fun saveLyricsForSong(mediaId: String, lyrics: String) {
        val current = _uiState.value.customLyrics.toMutableMap()
        if (lyrics.isBlank()) {
            current.remove(mediaId)
            runCatching {
                java.io.File(getLyricsStorageDir(), safeLyricsFileName(mediaId)).delete()
                app.getSharedPreferences("kc_lyrics_store", android.content.Context.MODE_PRIVATE)
                    .edit().remove("lyr_$mediaId").apply()
            }
        } else {
            current[mediaId] = lyrics.trim()
        }
        _uiState.value = _uiState.value.copy(customLyrics = current)
        viewModelScope.launch(Dispatchers.IO) {
            persistLyricsToDiskAndPrefs(current)
        }
    }

    fun getLyricsForSong(mediaId: String, title: String, artist: String): String {
        val customById = _uiState.value.customLyrics[mediaId]
        if (!customById.isNullOrBlank()) return customById
        val customByTitle = _uiState.value.customLyrics[title.trim()]
        if (!customByTitle.isNullOrBlank()) return customByTitle
        val sanitizedTitle = sanitizeMediaTitleForSearch(title)
        val customBySanitized = _uiState.value.customLyrics[sanitizedTitle]
        if (!customBySanitized.isNullOrBlank()) return customBySanitized

        // Check local storage .lrc files if not in memory map yet
        val candidateKeys = listOf(mediaId, title.trim(), sanitizedTitle).filter { it.isNotBlank() }
        val dir = getLyricsStorageDir()
        for (key in candidateKeys) {
            val file = java.io.File(dir, safeLyricsFileName(key))
            if (file.exists() && file.canRead()) {
                val diskText = runCatching { file.readText(Charsets.UTF_8).trim() }.getOrDefault("")
                if (diskText.isNotBlank()) {
                    return diskText
                }
            }
        }
        return ""
    }

    private val autoFetchedLyricsIds = mutableSetOf<String>()

    fun autoFetchLyricsIfNeeded(mediaId: String, title: String, artist: String) {
        if (mediaId.isBlank() && title.isBlank()) return
        if (getLyricsForSong(mediaId, title, artist).isNotBlank()) return
        val key = "$mediaId::$title"
        if (!autoFetchedLyricsIds.add(key)) return

        viewModelScope.launch(Dispatchers.IO) {
            val fetched = fetchOnlineLyricsInternal(title, artist)
            val best = fetched.firstOrNull { it.syncedLyrics.isNotBlank() } ?: fetched.firstOrNull()
            if (best != null) {
                val content = best.syncedLyrics.ifBlank { best.plainLyrics }.trim()
                if (content.isNotBlank()) {
                    val currentMap = _uiState.value.customLyrics.toMutableMap()
                    if (mediaId.isNotBlank()) currentMap[mediaId] = content
                    if (title.isNotBlank()) currentMap[title.trim()] = content
                    val cleanT = sanitizeMediaTitleForSearch(title)
                    if (cleanT.isNotBlank()) currentMap[cleanT] = content
                    _uiState.value = _uiState.value.copy(customLyrics = currentMap)
                    persistLyricsToDiskAndPrefs(currentMap)
                }
            }
        }
    }

    internal fun sanitizeMediaTitleForSearch(raw: String): String {
        return raw
            .replace(Regex("""\.[a-zA-Z0-9]{2,4}$"""), "")
            .replace(Regex("""\[[^\]]*\]|\([^\)]*\)"""), " ")
            .replace(Regex("""(?i)\b(official|video|audio|lyrics|lyric|hd|4k|1080p|720p|480p|bluray|webrip|web-dl|x264|x265|hevc|320kbps|128kbps|mp3|mp4|mkv|full|song)\b"""), " ")
            .replace(Regex("""[_.\-]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .ifBlank { raw.trim() }
    }

    fun addRecentStreamUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) return
        val current = _uiState.value.recentStreamUrls.toMutableList()
        current.remove(trimmed)
        current.add(0, trimmed)
        val limited = current.take(10)
        _uiState.value = _uiState.value.copy(recentStreamUrls = limited)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("recent_stream_urls", limited.toSet()).apply()
    }

    fun removeRecentStreamUrl(url: String) {
        val current = _uiState.value.recentStreamUrls.filter { it != url }
        _uiState.value = _uiState.value.copy(recentStreamUrls = current)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("recent_stream_urls", current.toSet()).apply()
    }

    fun clearRecentStreamUrls() {
        _uiState.value = _uiState.value.copy(recentStreamUrls = emptyList())
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().remove("recent_stream_urls").apply()
    }

    private fun shouldTriggerWebViewFallback(url: String, errorMsg: String?): Boolean {
        val lowerUrl = url.lowercase()
        val lowerErr = errorMsg?.lowercase().orEmpty()
        val isProtectedSocial = lowerUrl.contains("instagram.com") ||
            lowerUrl.contains("facebook.com") ||
            lowerUrl.contains("fb.watch")
        val isAuthOrExtractorErr = lowerErr.contains("login") ||
            lowerErr.contains("sign in") ||
            lowerErr.contains("cookie") ||
            lowerErr.contains("auth") ||
            lowerErr.contains("403") ||
            lowerErr.contains("401") ||
            lowerErr.contains("extractor") ||
            lowerErr.contains("rate-limit") ||
            lowerErr.contains("empty media response")
        return isProtectedSocial || isAuthOrExtractorErr
    }

    private fun formatYtDlError(err: Throwable?): String {
        val raw = err?.message.orEmpty().trim().replace(Regex("\\s+"), " ")
        return if (raw.isNotBlank()) raw.take(180) else "Extractor failed to download media"
    }

    private var analyzeUrlJob: kotlinx.coroutines.Job? = null

    fun analyzeDownloaderUrl(rawUrl: String) {
        val clean = com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl(rawUrl)
        if (clean.isBlank() || (!clean.startsWith("http://", true) && !clean.startsWith("https://", true))) {
            analyzeUrlJob?.cancel()
            _uiState.value = _uiState.value.copy(
                analyzedDownloaderMedia = null,
                isAnalyzingDownloaderUrl = false
            )
            return
        }
        analyzeUrlJob?.cancel()
        _uiState.value = _uiState.value.copy(isAnalyzingDownloaderUrl = true)
        analyzeUrlJob = viewModelScope.launch(Dispatchers.IO) {
            val meta = com.kclab.kcplayer.downloader.YouTubeExtractorEngine.extractMetadata(clean)
            _uiState.value = _uiState.value.copy(
                analyzedDownloaderMedia = meta,
                isAnalyzingDownloaderUrl = false
            )
        }
    }

    fun clearAnalyzedDownloaderMedia() {
        analyzeUrlJob?.cancel()
        _uiState.value = _uiState.value.copy(
            analyzedDownloaderMedia = null,
            isAnalyzingDownloaderUrl = false
        )
    }

    fun openDownloaderWithUrl(url: String) {
        val clean = com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl(url)
        _uiState.value = _uiState.value.copy(
            currentSection = HomeSection.TOOLS,
            currentSubPage = SubPage.VIDEO_DOWNLOADER,
            pendingDownloaderUrl = clean
        )
        if (clean.isNotBlank()) {
            analyzeDownloaderUrl(clean)
        }
    }

    fun openDownloadsQueue() {
        if (_uiState.value.isVideoPlayerFullscreen) {
            closeVideoPlayer()
        }
        _uiState.value = _uiState.value.copy(
            currentSubPage = SubPage.DOWNLOAD_QUEUE,
            isAudioPlayerOpen = false,
            isAboutScreenOpen = false
        )
    }

    fun consumePendingDownloaderUrl() {
        if (_uiState.value.pendingDownloaderUrl.isNotBlank()) {
            _uiState.value = _uiState.value.copy(pendingDownloaderUrl = "")
        }
    }

    fun updateYtDlpEngine() {
        _uiState.value = _uiState.value.copy(
            isUpdatingYtDlp = false,
            ytDlpUpdateStatus = "NewPipeExtractor + Native Android MediaMuxer active"
        )
        android.widget.Toast.makeText(
            app,
            "Native NewPipeExtractor + MediaMuxer engine is active",
            android.widget.Toast.LENGTH_SHORT
        ).show()
    }

    fun openWebViewFallback(url: String, title: String = "") {
        val normalized = normalizeStreamUrl(url)
        if (normalized.isBlank()) return
        _uiState.value = _uiState.value.copy(
            webViewFallbackUrl = normalized,
            webViewFallbackTitle = title
        )
    }

    fun dismissWebViewFallback() {
        _uiState.value = _uiState.value.copy(
            webViewFallbackUrl = null,
            webViewFallbackTitle = ""
        )
    }

    fun downloadWithSystemManager(mediaUrl: String, pageTitle: String = "") {
        val cleanUrl = mediaUrl.trim()
        if (cleanUrl.isBlank()) return
        val downloadsDir = com.kclab.kcplayer.util.KCStorageManager.getFeatureDir(
            app,
            com.kclab.kcplayer.util.KCStorageFeature.VIDEO_DOWNLOADS
        )
        val baseName = pageTitle
            .ifBlank { Uri.parse(cleanUrl).lastPathSegment?.substringBefore("?").orEmpty() }
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .trim('_')
            .take(64)
            .ifBlank { "KC_Video_${System.currentTimeMillis()}" }
        val fileName = if (baseName.endsWith(".mp4", ignoreCase = true)) baseName else "$baseName.mp4"
        try {
            val dm = app.getSystemService(android.content.Context.DOWNLOAD_SERVICE) as android.app.DownloadManager
            val targetFile = java.io.File(downloadsDir, fileName)
            val req = android.app.DownloadManager.Request(Uri.parse(cleanUrl)).apply {
                setTitle(fileName)
                setDescription("Downloading via KC Player")
                setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                runCatching { setDestinationUri(Uri.fromFile(targetFile)) }.onFailure {
                    setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, "KC Player/Videos/$fileName")
                }
                addRequestHeader(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                val cookie = runCatching { android.webkit.CookieManager.getInstance().getCookie(cleanUrl) }.getOrNull()
                if (!cookie.isNullOrBlank()) {
                    addRequestHeader("Cookie", cookie)
                }
            }
            dm.enqueue(req)
            val savedTarget = targetFile.absolutePath
            val id = System.currentTimeMillis()
            val task = DownloadItem(
                id = id,
                title = fileName,
                url = cleanUrl,
                progressPercent = 1f,
                speedText = "System DownloadManager",
                sizeText = "KC Player/Videos",
                status = "Queued in System",
                filePath = savedTarget,
                qualityLabel = "MP4"
            )
            com.kclab.kcplayer.downloader.DownloadProgressHub.upsertTask(task)
            _uiState.value = _uiState.value.copy(
                webViewFallbackUrl = null,
                webViewFallbackTitle = ""
            )
            android.widget.Toast.makeText(
                app,
                "Downloading $fileName to Downloads/KCPlayer",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        } catch (e: Exception) {
            val msg = "DownloadManager error: ${formatYtDlError(e)}"
            AppLogger.log("ERROR", "Downloader", msg)
            android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun startDownload(
        url: String,
        formatPreset: String = _uiState.value.downloadDefaultQuality,
        resolvedOption: com.kclab.kcplayer.downloader.ResolvedQualityOption? = null,
        resolvedTitle: String = ""
    ) {
        if (_uiState.value.downloadWifiOnly) {
            val cm = app.getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            val isWifi = caps?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            if (!isWifi) {
                android.widget.Toast.makeText(
                    app,
                    "Wi-Fi Only mode is enabled in Download Settings",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                return
            }
        }
        val normalizedUrl = com.kclab.kcplayer.downloader.YouTubeExtractorEngine.normalizeUrl(url)
        if (normalizedUrl.isBlank()) return

        val analyzed = _uiState.value.analyzedDownloaderMedia
        val matchedOpt = resolvedOption
            ?: analyzed?.takeIf { it.originalUrl.equals(normalizedUrl, ignoreCase = true) }?.let { meta ->
                if (formatPreset == "AUDIO_MP3") {
                    meta.qualityOptions.firstOrNull { it.isAudioOnly }
                } else {
                    meta.qualityOptions.firstOrNull { it.id.equals(formatPreset, ignoreCase = true) }
                        ?: meta.qualityOptions.firstOrNull { !it.isAudioOnly }
                }
            }

        val effectiveTitle = resolvedTitle.ifBlank {
            analyzed?.takeIf { it.originalUrl.equals(normalizedUrl, ignoreCase = true) }?.title.orEmpty()
        }

        val enqueuedId = com.kclab.kcplayer.downloader.DownloadForegroundService.enqueueDownload(
            context = app,
            url = normalizedUrl,
            title = effectiveTitle,
            qualityId = matchedOpt?.id ?: formatPreset,
            option = matchedOpt
        )
        val toastText = if (enqueuedId < 0L) {
            "Already in downloads or completed"
        } else {
            "Downloading ${matchedOpt?.label ?: formatPreset} in background..."
        }
        android.widget.Toast.makeText(app, toastText, android.widget.Toast.LENGTH_SHORT).show()
    }

    fun cancelDownload(id: Long) {
        com.kclab.kcplayer.downloader.DownloadForegroundService.cancelDownload(app, id)
        com.kclab.kcplayer.downloader.DownloadProgressHub.removeTask(id)
    }

    internal fun verifyPersistedStatusUri(savedUriStr: String?): String? {
        val persisted = try {
            app.contentResolver.persistedUriPermissions.firstOrNull {
                it.isReadPermission && (
                    it.uri.toString().contains("Statuses", ignoreCase = true) ||
                        it.uri.toString().contains("WhatsApp", ignoreCase = true)
                    )
            }?.uri?.toString()
        } catch (_: Exception) {
            null
        }
        val validSaved = savedUriStr?.takeIf {
            it.isNotBlank() && (
                it.contains("Statuses", ignoreCase = true) ||
                    it.contains("WhatsApp", ignoreCase = true)
                )
        }
        val resolved = persisted ?: validSaved
        Log.d("KCStatus", "SAF URI state checked silently: persisted=$persisted resolved=$resolved")
        if (resolved != null && resolved != savedUriStr) {
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("whatsapp_status_folder_uri", resolved).apply()
        }
        return resolved
    }

    fun hasValidStatusFolderAccess(): Boolean {
        if (com.kclab.kcplayer.util.SystemPermissionHelper.hasAllFilesAccess(app)) {
            return true
        }
        val persisted = verifyPersistedStatusUri(_uiState.value.whatsappStatusFolderUri)
        if (!persisted.isNullOrBlank()) {
            if (_uiState.value.whatsappStatusFolderUri != persisted) {
                _uiState.value = _uiState.value.copy(whatsappStatusFolderUri = persisted)
            }
            return true
        }
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val directDirs = listOf(
            java.io.File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "WhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
            java.io.File(extRoot, "WhatsApp Business/Media/.Statuses"),
            java.io.File(extRoot, "Android/media/com.gbwhatsapp/GBWhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "GBWhatsApp/Media/.Statuses")
        )
        return directDirs.any { it.exists() && it.isDirectory && it.canRead() }
    }

    fun setWhatsAppStatusFolderUri(treeUri: Uri) { setWhatsAppStatusFolderUriImpl(treeUri) }

    fun loadWhatsAppStatuses() { loadWhatsAppStatusesImpl() }

    fun saveStatusItem(statusItem: StatusItem) { saveStatusItemImpl(statusItem) }

    fun openVideoPlayerFromStory(video: MediaItem, startPositionMs: Long = 0L) {
        Log.d("KCStory", "Open video player from story: ${video.title} at ${startPositionMs}ms")
        closeStoryViewer()
        playVideoInList(
            clickedVideo = video,
            videoList = listOf(video),
            resume = false,
            customStartPositionMs = startPositionMs,
            forceFullscreen = true
        )
    }

    // --- Bulk Text Timestamp Chapter Parser (e.g. "20:30 introduction , 12:56 this part 80:43 that part") ---
    fun parseAndAddChaptersFromText(videoId: String, rawText: String): Int {
        if (rawText.isBlank()) return 0
        // Matches HH:MM:SS or MMM:SS (including >60 min like 80:43)
        val regex = Regex("""(\d{1,3}):(\d{2})(?::(\d{2}))?""")
        val matches = regex.findAll(rawText).toList()
        if (matches.isEmpty()) return 0

        val current = _uiState.value.videoChapters.toMutableMap()
        val list = current[videoId].orEmpty().toMutableList()
        var addedCount = 0

        for (i in matches.indices) {
            val match = matches[i]
            val g1 = match.groupValues[1].toLongOrNull() ?: 0L
            val g2 = match.groupValues[2].toLongOrNull() ?: 0L
            val g3 = match.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() }?.toLongOrNull()

            val posMs = if (g3 != null) {
                (g1 * 3600L + g2 * 60L + g3) * 1000L
            } else {
                (g1 * 60L + g2) * 1000L
            }

            val startAfterTimestamp = match.range.last + 1
            val endBeforeNextTimestamp = if (i + 1 < matches.size) matches[i + 1].range.first else rawText.length
            var label = rawText.substring(startAfterTimestamp, endBeforeNextTimestamp)
                .trim()
                .trim(',', ';', '-', '–', '—', ':', '|', '.', '\n', '\r')
                .trim()

            if (label.isBlank() && i == 0 && match.range.first > 0) {
                label = rawText.substring(0, match.range.first)
                    .trim()
                    .trim(',', ';', '-', '–', '—', ':', '|')
                    .trim()
            }
            if (label.isBlank()) {
                label = "Chapter ${list.size + addedCount + 1}"
            }

            list.add(
                VideoChapterItem(
                    id = UUID.randomUUID().toString(),
                    videoId = videoId,
                    title = label,
                    positionMs = posMs.coerceAtLeast(0L)
                )
            )
            addedCount++
        }

        if (addedCount > 0) {
            val sorted = list.sortedBy { it.positionMs }
            current[videoId] = sorted
            _uiState.value = _uiState.value.copy(videoChapters = current)
            saveChaptersToPrefs(current)
            saveVideoChaptersToRoomAsync(videoId, sorted)
        }
        return addedCount
    }

    // --- Audio Tag Editor Support ---
    private fun loadGenresFromPrefs(prefs: android.content.SharedPreferences): Map<String, String> {
        val raw = prefs.getStringSet("custom_audio_genres", emptySet()) ?: emptySet()
        return raw.mapNotNull { entry ->
            val idx = entry.indexOf("::GEN::")
            if (idx > 0) entry.substring(0, idx) to entry.substring(idx + 7) else null
        }.toMap()
    }

    fun updateAudioMetadataTags(mediaId: String, title: String, artist: String, album: String, genre: String) {
        val cleanTitle = title.trim().ifBlank { "Untitled Track" }
        val cleanArtist = artist.trim().ifBlank { "Unknown Artist" }
        val cleanAlbum = album.trim().ifBlank { "Unknown Album" }
        val cleanGenre = genre.trim().ifBlank { "Pop / Studio" }

        val genresMap = _uiState.value.customAudioGenres.toMutableMap()
        genresMap[mediaId] = cleanGenre
        _uiState.value = _uiState.value.copy(customAudioGenres = genresMap)

        val entries = genresMap.map { (k, v) -> "$k::GEN::$v" }.toSet()
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("custom_audio_genres", entries).apply()

        viewModelScope.launch {
            mediaRepository.updateMediaTags(mediaId, cleanTitle, cleanArtist, cleanAlbum)
        }
    }

    // --- Online Subtitles (OpenSubtitles & Multi-Provider) Search & Download ---
    fun showOnlineSubtitleDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(
            isOnlineSubtitleDialogVisible = show,
            onlineSubtitleStatusMessage = null
        )
        if (show) {
            val defaultQuery = playbackState.value.currentItem?.title ?: ""
            if (defaultQuery.isNotBlank() && _uiState.value.onlineSubtitleResults.isEmpty()) {
                searchOnlineSubtitles(defaultQuery, "English")
            }
        }
    }

    fun searchOnlineSubtitles(query: String, language: String = "English") {
        searchOnlineSubtitlesImpl(query, language)
    }

    fun downloadAndApplyOnlineSubtitle(item: OnlineSubtitleItem) {
        downloadAndApplyOnlineSubtitleImpl(item)
    }

    // --- Online Synced Lyrics (LRCLIB + Lyrics.ovh Multi-Provider) Search & Download ---
    fun showOnlineLyricsDialog(show: Boolean) {
        _uiState.value = _uiState.value.copy(
            isOnlineLyricsDialogVisible = show,
            onlineLyricsStatusMessage = null
        )
        if (show) {
            val current = playbackState.value.currentItem
            if (current != null) {
                searchOnlineLyrics(current.title, current.artistOrResolution)
            }
        }
    }

    private fun fetchOnlineLyricsInternal(trackTitle: String, artistName: String): List<OnlineLyricsItem> =
        fetchOnlineLyricsInternalImpl(trackTitle, artistName)

    fun searchOnlineLyrics(trackTitle: String, artistName: String) {
        searchOnlineLyricsImpl(trackTitle, artistName)
    }

    fun downloadAndApplyOnlineLyrics(mediaId: String, item: OnlineLyricsItem) {
        downloadAndApplyOnlineLyricsImpl(mediaId, item)
    }

    // --- Realme Video Assistant & Advanced Codec Controls ---
    fun setVideoAssistantEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(videoAssistantEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_assistant_enabled", enabled).apply()
    }

    fun toggleVideoAssistantPanel(open: Boolean? = null) {
        val next = open ?: !_uiState.value.isVideoAssistantOpen
        _uiState.value = _uiState.value.copy(isVideoAssistantOpen = next)
    }

    fun setScreenOffAudioActive(active: Boolean) {
        _uiState.value = _uiState.value.copy(screenOffAudioActive = active)
    }

    fun toggleVoiceClarityEnhancer() {
        val next = !_uiState.value.voiceClarityActive
        _uiState.value = _uiState.value.copy(voiceClarityActive = next)
        if (next) {
            playbackManager.setEqualizerEnabled(true)
            playbackManager.setVirtualizer(650)
            playbackManager.setBassBoost(300)
        } else {
            playbackManager.setVirtualizer(0)
        }
    }

    fun toggleDndInPlayer() {
        _uiState.value = _uiState.value.copy(dndInPlayerActive = !_uiState.value.dndInPlayerActive)
    }

    fun setPreferExtensionRenderer(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(preferExtensionRenderer = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("prefer_extension_renderer", enabled).apply()
    }

    fun setAllowFrameDrop(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(allowFrameDrop = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("allow_frame_drop", enabled).apply()
    }

    fun setAudioOffloadEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(audioOffloadEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("audio_offload_enabled", enabled).apply()
    }

    fun setFastSeekLongVideos(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(fastSeekLongVideos = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("fast_seek_long_videos", enabled).apply()
    }

    fun setDecoderThreadsCount(threads: Int) {
        val clamped = threads.coerceIn(1, 8)
        _uiState.value = _uiState.value.copy(decoderThreadsCount = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("decoder_threads_count", clamped).apply()
    }

    fun setBufferSizePreset(preset: String) {
        _uiState.value = _uiState.value.copy(bufferSizePreset = preset)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("buffer_size_preset", preset).apply()
    }

    fun toggleStoryMute(forceMute: Boolean? = null) {
        val next = forceMute ?: !_uiState.value.isStoryMuted
        _uiState.value = _uiState.value.copy(isStoryMuted = next)
    }

    fun setCustomArtwork(media: MediaItem, uri: Uri) {
        setCustomArtwork(media.id, uri)
    }

    fun setCustomVideoThumbnail(video: MediaItem, uri: String) {
        setCustomArtwork(video.id, Uri.parse(uri))
    }

    fun openOnlineSubtitleSearch(defaultTitle: String = "") {
        val q = defaultTitle.ifBlank { playbackState.value.currentItem?.title ?: "" }
        _uiState.value = _uiState.value.copy(
            isOnlineSubtitleDialogVisible = true,
            onlineSubtitleQuery = q,
            onlineSubtitleStatusMessage = null
        )
        if (q.isNotBlank()) {
            searchOnlineSubtitles(q, _uiState.value.onlineSubtitleLanguage)
        }
    }

    fun closeOnlineSubtitleDialog() {
        _uiState.value = _uiState.value.copy(isOnlineSubtitleDialogVisible = false)
    }

    fun openOnlineLyricsSearch(title: String, artist: String) {
        val cleanTitle = title.ifBlank { playbackState.value.currentItem?.title ?: "" }
        val cleanArtist = artist.ifBlank { playbackState.value.currentItem?.artistOrResolution ?: "" }
        _uiState.value = _uiState.value.copy(
            isOnlineLyricsDialogVisible = true,
            onlineLyricsQueryTitle = cleanTitle,
            onlineLyricsQueryArtist = cleanArtist,
            onlineLyricsStatusMessage = null
        )
        if (cleanTitle.isNotBlank()) {
            searchOnlineLyrics(cleanTitle, cleanArtist)
        }
    }

    fun closeOnlineLyricsDialog() {
        _uiState.value = _uiState.value.copy(isOnlineLyricsDialogVisible = false)
    }

    fun setVideoAssistantOpen(open: Boolean) {
        toggleVideoAssistantPanel(open)
    }

    fun toggleScreenOffAudio() {
        setScreenOffAudioActive(!_uiState.value.screenOffAudioActive)
    }

    fun toggleVoiceClarityBoost() {
        toggleVoiceClarityEnhancer()
    }

    fun toggleVideoDnd() {
        toggleDndInPlayer()
    }

    fun setGestureSeekSensitivity(value: Float) {
        val clamped = value.coerceIn(0.3f, 2.5f)
        _uiState.value = _uiState.value.copy(seekGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("seek_gesture_sensitivity", clamped).apply()
    }

    fun setGestureVolumeSensitivity(value: Float) {
        val clamped = value.coerceIn(0.3f, 2.5f)
        _uiState.value = _uiState.value.copy(volumeGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("volume_gesture_sensitivity", clamped).apply()
    }

    fun setGestureBrightnessSensitivity(value: Float) {
        val clamped = value.coerceIn(0.3f, 2.5f)
        _uiState.value = _uiState.value.copy(brightnessGestureSensitivity = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("brightness_gesture_sensitivity", clamped).apply()
    }

    fun setEnableFastKeyframeSeek(enabled: Boolean) {
        setFastSeekLongVideos(enabled)
    }

    fun setEnableFrameDropOnLag(enabled: Boolean) {
        setAllowFrameDrop(enabled)
    }

    fun setEnableAudioOffload(enabled: Boolean) {
        setAudioOffloadEnabled(enabled)
    }

    fun setDecoderThreads(threads: Int) {
        setDecoderThreadsCount(threads)
    }

    fun setShortsDefaultFullScreen(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsDefaultFullScreen = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("shorts_default_fullscreen", enabled).apply()
    }

    fun setShortsAutoScrollNext(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsAutoScrollNext = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("shorts_auto_scroll_next", enabled).apply()
    }

    fun setShortsLoopMode(mode: String) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsLoopMode = mode)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("shorts_loop_mode", mode).apply()
    }

    fun setIncludeWhatsappInShorts(include: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(includeWhatsappInShorts = include)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("include_whatsapp_in_shorts", include).apply()
        val rebuilt = buildShortsMediaList(_uiState.value.shortsSourceFilter)
        if (_uiState.value.isStoryViewerOpen && rebuilt.isNotEmpty()) {
            val ordered = if (_uiState.value.autoShuffleShorts) rebuilt.shuffled() else rebuilt
            _uiState.value = _uiState.value.copy(
                activeStories = ordered,
                currentStoryIndex = 0
            )
        }
    }

    fun setShortsControlsAutoHideSec(seconds: Int) {
        val clamped = seconds.coerceIn(0, 30)
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsControlsAutoHideSec = clamped)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("shorts_controls_auto_hide_sec", clamped).apply()
    }

    fun setShortsShowProgressBar(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsShowProgressBar = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("shorts_show_progress_bar", enabled).apply()
    }

    fun setShortsDoubleTapLikeEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsDoubleTapLikeEnabled = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("shorts_double_tap_like", enabled).apply()
    }

    fun setShortsHold2xSpeedEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(
            shortsPrefs = _uiState.value.shortsPrefs.copy(shortsHold2xSpeedEnabled = enabled)
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("shorts_hold_2x_speed", enabled).apply()
    }

    fun setStoryMuted(muted: Boolean) {
        _uiState.value = _uiState.value.copy(isStoryMuted = muted)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("is_story_muted", muted).apply()
    }

    fun openFolderFromStory(folderName: String) {
        closeStoryViewer()
        val lower = folderName.trim().lowercase()
        if (lower == "whatsapp status" || lower == ".statuses" || lower == "statuses") {
            loadWhatsAppStatuses()
            _uiState.value = _uiState.value.copy(
                currentSection = HomeSection.TOOLS,
                currentSubPage = SubPage.STATUS_SAVER,
                selectedFolder = null
            )
            return
        }
        _uiState.value = _uiState.value.copy(
            currentSection = HomeSection.VIDEOS,
            currentSubPage = SubPage.NONE,
            selectedFolder = folderName
        )
    }

    fun setPrivateVaultPin(pin: String) {
        val trimmed = pin.trim()
        if (trimmed.isEmpty()) return
        com.kclab.kcplayer.util.VaultPinSecurity.setPin(app, trimmed)
        _uiState.value = _uiState.value.copy(
            privateVaultPin = com.kclab.kcplayer.util.VaultPinSecurity.UI_SENTINEL_CONFIGURED,
            isPrivateVaultUnlocked = true
        )
    }

    fun verifyPrivateVaultPin(enteredPin: String): Boolean {
        val matched = com.kclab.kcplayer.util.VaultPinSecurity.verifyPin(app, enteredPin)
        if (matched) {
            _uiState.value = _uiState.value.copy(
                privateVaultPin = com.kclab.kcplayer.util.VaultPinSecurity.UI_SENTINEL_CONFIGURED,
                isPrivateVaultUnlocked = true
            )
        }
        return matched
    }

    fun unlockPrivateVault() {
        _uiState.value = _uiState.value.copy(isPrivateVaultUnlocked = true)
    }

    fun lockPrivateVault() {
        _uiState.value = _uiState.value.copy(isPrivateVaultUnlocked = false)
    }

    fun setPrivateVaultBiometricEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(privateVaultBiometricEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("private_vault_biometric", enabled).apply()
    }

    // -------------------------------------------------------------------------
    // In-App Self-Update System (KC STUDIO LABS)
    // -------------------------------------------------------------------------
    fun setAppUpdateJsonUrl(url: String) {
        val clean = url.trim().ifBlank { "https://raw.githubusercontent.com/sujeetg563/KC-Player/main/version.json" }
        _uiState.value = _uiState.value.copy(appUpdateJsonUrl = clean)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("app_update_json_url", clean).apply()
    }

    fun setCustomDirectApkUrl(url: String) {
        val clean = url.trim()
        _uiState.value = _uiState.value.copy(customDirectApkUrl = clean)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("custom_direct_apk_url", clean).apply()
    }

    fun setAppUpdateDialogVisible(visible: Boolean) {
        if (!visible) {
            inAppUpdaterManager.resetTransferState()
        }
        _uiState.value = _uiState.value.copy(isAppUpdateDialogVisible = visible)
    }

    fun checkForAppUpdate(openDialog: Boolean = false, silent: Boolean = false) {
        checkForAppUpdateImpl(openDialog = openDialog, silent = silent)
    }

    fun downloadAndInstallAppUpdate(apkUrl: String, versionLabel: String = "Latest") {
        downloadAndInstallAppUpdateImpl(apkUrl, versionLabel)
    }

    fun cancelAppUpdateDownload() {
        inAppUpdaterManager.cancelDownload()
    }

    fun installReadyAppUpdate() {
        inAppUpdaterManager.installDownloadedApkIfReady()
    }

    fun openInstallPermissionSettings() {
        inAppUpdaterManager.openUnknownSourcesSettings()
    }

    fun onUpdaterHostResumed() {
        inAppUpdaterManager.onHostResumed()
    }

    fun setAppUiForeground(foreground: Boolean) {
        playbackManager.setUiForeground(foreground)
    }

    internal val attemptedArtworkKeys = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun fetchCategoryArtworkIfNeeded(categoryKey: String, query: String, isArtist: Boolean = false) {
        fetchCategoryArtworkIfNeededImpl(categoryKey, query, isArtist)
    }

    // -------------------------------------------------------------------------
    // Phase 2 Setters: Codecs, HDR/Dolby Vision, Video Filters, DSP, Startup, Playlists & Utilities
    // -------------------------------------------------------------------------
    fun setCodecEnabled(codecId: String, enabled: Boolean) {
        val current = _uiState.value.enabledCodecIds.toMutableSet()
        if (enabled) current.add(codecId) else current.remove(codecId)
        _uiState.value = _uiState.value.copy(enabledCodecIds = current)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("enabled_codec_ids", current).apply()
    }

    fun setAllCodecsEnabled(enabled: Boolean) {
        val next = if (enabled) CodecRegistry.defaultEnabledIds else emptySet()
        _uiState.value = _uiState.value.copy(enabledCodecIds = next)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putStringSet("enabled_codec_ids", next).apply()
    }

    fun moveDecoderPriority(fromIndex: Int, toIndex: Int) {
        val list = _uiState.value.decoderPriorityOrder.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            _uiState.value = _uiState.value.copy(decoderPriorityOrder = list)
            app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                .edit().putString("decoder_priority_order", list.joinToString("|")).apply()
        }
    }

    fun setStartupBehavior(behavior: StartupBehavior) {
        _uiState.value = _uiState.value.copy(startupBehavior = behavior)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("startup_behavior", behavior.name).apply()
    }

    private var startupActionApplied = false
    fun applyStartupBehaviorOnLaunch() {
        if (startupActionApplied) return
        startupActionApplied = true
        when (_uiState.value.startupBehavior) {
            StartupBehavior.SHOW_LIBRARY -> Unit
            StartupBehavior.OPEN_FILE_DIALOG -> {
                _uiState.value = _uiState.value.copy(shouldTriggerStartupFileDialog = true)
            }
            StartupBehavior.RESUME_LAST -> {
                val lastVid = continueWatchingVideos.value.firstOrNull() ?: allVideos.value.firstOrNull()
                if (lastVid != null) {
                    playVideoInList(lastVid, allVideos.value, resume = true)
                }
            }
        }
    }

    fun consumeStartupFileDialog() {
        _uiState.value = _uiState.value.copy(shouldTriggerStartupFileDialog = false)
    }

    fun setPreferredAudioLanguage(lang: String) {
        _uiState.value = _uiState.value.copy(preferredAudioLanguage = lang)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("preferred_audio_lang", lang).apply()
        playbackManager.applyTrackLanguagePreferences(lang, _uiState.value.preferredSubtitleLanguage)
    }

    fun setPreferredSubtitleLanguage(lang: String) {
        _uiState.value = _uiState.value.copy(preferredSubtitleLanguage = lang)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("preferred_sub_lang", lang).apply()
        playbackManager.applyTrackLanguagePreferences(_uiState.value.preferredAudioLanguage, lang)
    }

    fun setSubtitleEncodingCharset(charset: String) {
        _uiState.value = _uiState.value.copy(subtitleEncodingCharset = charset)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("subtitle_encoding_charset", charset).apply()
        playbackManager.setSubtitleCharset(charset)
    }

    fun setSubtitleFontFallback(font: String) {
        _uiState.value = _uiState.value.copy(subtitleFontFallback = font)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("subtitle_font_fallback", font).apply()
    }

    fun setSleepTimerFadeOutEnabled(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(sleepTimerFadeOutEnabled = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("sleep_timer_fade_out", enabled).apply()
    }

    fun setNetworkProConfig(
        bufferMs: Int = _uiState.value.networkBufferMs,
        cacheMb: Int = _uiState.value.networkCacheMb,
        reconnectAttempts: Int = _uiState.value.networkReconnectAttempts,
        proxy: String = _uiState.value.networkProxy,
        customHeaders: String = _uiState.value.networkCustomHeaders
    ) {
        val cBuf = bufferMs.coerceIn(5000, 300000)
        val cCache = cacheMb.coerceIn(16, 2048)
        val cReconn = reconnectAttempts.coerceIn(0, 15)
        _uiState.value = _uiState.value.copy(
            networkProConfig = NetworkProConfig(
                bufferMs = cBuf,
                cacheMb = cCache,
                reconnectAttempts = cReconn,
                proxy = proxy,
                customHeaders = customHeaders
            )
        )
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE).edit()
            .putInt("network_buffer_ms", cBuf)
            .putInt("network_cache_mb", cCache)
            .putInt("network_reconnect_attempts", cReconn)
            .putString("network_proxy", proxy)
            .putString("network_custom_headers", customHeaders)
            .apply()
        playbackManager.updateNetworkProConfig(customHeaders, proxy)
    }

    fun setVideoEnhancerHdr(enabled: Boolean) {
        val updated = _uiState.value.videoEnhancerConfig.copy(hdrEnabled = enabled)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_hdr_enabled", enabled).apply()
    }

    fun setVideoEnhancerDolbyVision(enabled: Boolean) {
        val updated = _uiState.value.videoEnhancerConfig.copy(dolbyVisionEnabled = enabled)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_dolby_vision_enabled", enabled).apply()
    }

    fun setVideoColorRange(range: VideoColorRange) {
        val updated = _uiState.value.videoEnhancerConfig.copy(colorRange = range)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("video_color_range", range.name).apply()
    }

    fun setVideoColorSpace(space: VideoColorSpace) {
        val updated = _uiState.value.videoEnhancerConfig.copy(colorSpace = space)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putString("video_color_space", space.name).apply()
    }

    fun setVideoDeinterlace(enabled: Boolean) {
        val updated = _uiState.value.videoEnhancerConfig.copy(deinterlaceEnabled = enabled)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_deinterlace", enabled).apply()
    }

    fun setVideoDenoise(level: Float) {
        val clamped = level.coerceIn(0f, 1f)
        val updated = _uiState.value.videoEnhancerConfig.copy(denoiseLevel = clamped)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("video_denoise", clamped).apply()
    }

    fun setVideoDeband(enabled: Boolean) {
        val updated = _uiState.value.videoEnhancerConfig.copy(debandEnabled = enabled)
        updateVideoEnhancer(updated)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("video_deband", enabled).apply()
    }

    fun addMediaToNewPlaylist(name: String, mediaId: String) {
        createPlaylist(name, listOf(mediaId))
    }

    fun importPlaylistFromUri(context: android.content.Context, uri: Uri, onComplete: (Int) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val rawText = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            val parsed = FileToolsHelper.parsePlaylistEntries(rawText)
            val allLibrary = allVideos.value + allAudios.value
            val matchedIds = mutableListOf<String>()
            for ((title, pathOrUri) in parsed) {
                val match = allLibrary.firstOrNull { m ->
                    m.filePath.equals(pathOrUri, ignoreCase = true) ||
                        m.uri.equals(pathOrUri, ignoreCase = true) ||
                        m.fileName.equals(pathOrUri.substringAfterLast("/"), ignoreCase = true) ||
                        (!title.isNullOrBlank() && m.title.equals(title, ignoreCase = true))
                }
                if (match != null) matchedIds.add(match.id)
            }
            val rawFileName = uri.lastPathSegment?.substringAfterLast("/")?.substringBeforeLast(".") ?: "Imported Playlist"
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                createPlaylist(rawFileName, matchedIds)
                onComplete(matchedIds.size)
            }
        }
    }

    fun exportPlaylistToUri(
        context: android.content.Context,
        uri: Uri,
        playlist: UserPlaylist,
        format: String,
        onComplete: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val allLibrary = allVideos.value + allAudios.value
            val items = playlist.mediaIds.mapNotNull { id -> allLibrary.find { it.id == id } }
            val text = if (format.equals("PLS", ignoreCase = true)) {
                FileToolsHelper.exportPlaylistPls(items)
            } else {
                FileToolsHelper.exportPlaylistM3u(playlist.name, items)
            }
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                onComplete(ok)
            }
        }
    }

    fun setUserName(name: String) {
        val trimmed = name.trim()
        _uiState.value = _uiState.value.copy(userName = trimmed)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit()
            .putString("user_name", trimmed)
            .apply()
    }

    fun setUserPhotoUri(uri: String?) {
        _uiState.value = _uiState.value.copy(userPhotoUri = uri)
        val editor = app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE).edit()
        if (uri.isNullOrBlank()) {
            editor.remove("user_photo_uri")
        } else {
            editor.putString("user_photo_uri", uri)
        }
        editor.apply()
    }

    // -------------------------------------------------------------
    // MULTI-THREAD DOWNLOADER & DYNAMIC PARSER
    // -------------------------------------------------------------
    internal var inspectProUrlJob: kotlinx.coroutines.Job? = null

    fun inspectProDownloadUrl(rawUrl: String) { inspectProDownloadUrlImpl(rawUrl) }

    fun clearProParsedMedia() {
        inspectProUrlJob?.cancel()
        _uiState.value = _uiState.value.copy(proParsedMedia = null, isInspectingProUrl = false)
    }

    fun enqueueProSingleDownload(
        parsed: com.kclab.kcplayer.downloader.ProParsedMedia,
        selectedVideo: com.kclab.kcplayer.downloader.ProVideoStreamOption?,
        selectedAudio: com.kclab.kcplayer.downloader.ProAudioTrackOption?,
        audioOnlyMode: Boolean,
        selectedSubtitle: com.kclab.kcplayer.downloader.ProSubtitleOption?,
        embedChapters: Boolean
    ) {
        enqueueProSingleDownloadImpl(
            parsed, selectedVideo, selectedAudio, audioOnlyMode, selectedSubtitle, embedChapters
        )
    }

    fun enqueueProPlaylistDownloads(
        playlistName: String,
        entries: List<com.kclab.kcplayer.downloader.ProPlaylistEntry>,
        audioOnlyMode: Boolean,
        preferredAudioLang: String = "Original",
        maxResolutionHeight: Int = 0,
        qualityLabel: String = "",
        preferredAudioExt: String = ""
    ) {
        enqueueProPlaylistDownloadsImpl(
            playlistName, entries, audioOnlyMode, preferredAudioLang, maxResolutionHeight, qualityLabel, preferredAudioExt
        )
    }

    fun sendCloudItemToDownloadQueue(item: MediaItem) { sendCloudItemToDownloadQueueImpl(item) }

    fun pauseDownload(id: Long) {
        com.kclab.kcplayer.downloader.DownloadForegroundService.pauseDownload(app, id)
    }

    fun resumeDownload(id: Long) {
        com.kclab.kcplayer.downloader.DownloadForegroundService.resumeDownload(app, id)
    }

    fun retryDownload(id: Long) {
        com.kclab.kcplayer.downloader.DownloadForegroundService.retryDownload(app, id)
    }

    fun clearCompletedDownloadHistory() {
        com.kclab.kcplayer.downloader.DownloadProgressHub.clearCompletedHistory(app)
    }

    fun removeSingleDownloadHistoryItem(taskId: Long) {
        com.kclab.kcplayer.downloader.DownloadProgressHub.removeTask(taskId)
        com.kclab.kcplayer.downloader.DownloadProgressHub.persistCompletedHistory(app)
    }

    fun requestVideoLockToggle(video: MediaItem) {
        val isLocked = video.id in _uiState.value.lockedVideoIds ||
            com.kclab.kcplayer.util.VideoLockManager.isVideoLocked(app, video.id, video.filePath)
        _uiState.value = _uiState.value.copy(
            pendingVideoLockTarget = video,
            pendingVideoLockAction = if (isLocked) "UNLOCK" else "LOCK"
        )
    }

    fun dismissVideoLockDialog() {
        pendingLockedPlayVideo = null
        pendingLockedPlayList = emptyList()
        pendingPrivateVaultBatch = emptyList()
        _uiState.value = _uiState.value.copy(
            pendingVideoLockTarget = null,
            pendingVideoLockAction = ""
        )
    }

    fun completeVideoLockAction(
        newPasswordIfConfigured: String = "",
        expiryDurationMs: Long = 0L,
        maxPlays: Int = 0
    ) {
        completeVideoLockActionImpl(newPasswordIfConfigured, expiryDurationMs, maxPlays)
    }

    fun deleteDownloadedTaskAndFile(task: DownloadItem) {
        if (task.filePath.isNotBlank()) {
            runCatching { java.io.File(task.filePath).delete() }
        }
        com.kclab.kcplayer.downloader.DownloadProgressHub.removeTask(task.id)
        com.kclab.kcplayer.downloader.DownloadProgressHub.persistCompletedHistory(app)
        scanAllMedia()
    }

    fun playLocalFileDirect(filePath: String, title: String, isAudio: Boolean) {
        val f = java.io.File(filePath)
        if (!f.exists() || f.length() == 0L) {
            android.widget.Toast.makeText(app, "File not ready for playback yet", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val mediaItem = MediaItem(
            id = "local_${f.absolutePath.hashCode()}",
            title = title.ifBlank { f.nameWithoutExtension },
            fileName = f.name,
            filePath = f.absolutePath,
            folderName = f.parentFile?.name ?: "KC Player",
            uri = Uri.fromFile(f).toString(),
            mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
            sizeBytes = f.length(),
            format = f.extension.uppercase().ifBlank { if (isAudio) "M4A" else "MP4" },
            mimeType = if (isAudio) "audio/*" else "video/*"
        )
        if (isAudio) {
            playAudioInList(mediaItem, listOf(mediaItem))
        } else {
            playVideoInList(mediaItem, listOf(mediaItem))
        }
    }

    fun setDownloadMaxConcurrent(count: Int) {
        val clamped = count.coerceIn(1, 5)
        _uiState.value = _uiState.value.copy(downloadMaxConcurrent = clamped)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("download_max_concurrent", clamped).apply()
        com.kclab.kcplayer.downloader.DownloadForegroundService.notifySettingsChanged(app)
    }

    fun setDownloadSpeedLimitMb(mbPerSec: Float) {
        val clean = mbPerSec.coerceIn(0f, 100f)
        _uiState.value = _uiState.value.copy(downloadSpeedLimitMb = clean)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putFloat("download_speed_limit_mb", clean).apply()
    }

    fun setDownloadCheckStorage(enabled: Boolean) {
        _uiState.value = _uiState.value.copy(downloadCheckStorage = enabled)
        app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putBoolean("download_check_storage", enabled).apply()
    }

    // -------------------------------------------------------------
    // CLOUD STORAGE ACCOUNTS & SETTINGS BACKUP / RESTORE
    // -------------------------------------------------------------
    fun addOrUpdateCloudAccount(account: com.kclab.kcplayer.util.CloudAccountConfig, onResult: (Boolean, String) -> Unit) {
        addOrUpdateCloudAccountImpl(account, onResult)
    }

    fun removeCloudAccount(accountId: String) { removeCloudAccountImpl(accountId) }

    fun syncAllCloudAccountsNow() { syncAllCloudAccountsNowImpl() }

    fun performCloudSettingsBackup(account: com.kclab.kcplayer.util.CloudAccountConfig, onDone: (Boolean, String) -> Unit) {
        performCloudSettingsBackupImpl(account, onDone)
    }

    fun performCloudSettingsRestore(account: com.kclab.kcplayer.util.CloudAccountConfig, onDone: (Boolean, String) -> Unit) {
        performCloudSettingsRestoreImpl(account, onDone)
    }

    fun exportSettingsBackupToUri(uri: Uri, onDone: (Boolean, String) -> Unit) {
        exportSettingsBackupToUriImpl(uri, onDone)
    }

    fun importSettingsBackupFromUri(uri: Uri, onDone: (Boolean, String) -> Unit) {
        importSettingsBackupFromUriImpl(uri, onDone)
    }

    // -------------------------------------------------------------
    // PERSISTENT MP4 TO MP3 CONVERSION (SURVIVES BACK NAVIGATION)
    // -------------------------------------------------------------
    fun openMp4ToMp3ForVideo(video: MediaItem) {
        _mp3ConversionState.value = _mp3ConversionState.value.copy(
            preselectedVideoId = video.id
        )
        navigateToSubPage(SubPage.TOOLS_MP4_TO_MP3)
    }

    fun consumePreselectedMp3VideoId() {
        if (_mp3ConversionState.value.preselectedVideoId != null) {
            _mp3ConversionState.value = _mp3ConversionState.value.copy(preselectedVideoId = null)
        }
    }

    fun setMp3BitrateKbps(bitrateKbps: Int) {
        if (_mp3ConversionState.value.isConverting) return
        _mp3ConversionState.value = _mp3ConversionState.value.copy(bitrateKbps = bitrateKbps)
    }

    fun dismissMp3CompletedMessage() {
        if (_mp3ConversionState.value.lastCompletedMessage != null) {
            _mp3ConversionState.value = _mp3ConversionState.value.copy(lastCompletedMessage = null)
        }
    }

    fun startMp3Conversion(videos: List<MediaItem>, bitrateKbps: Int) {
        if (videos.isEmpty() || _mp3ConversionState.value.isConverting) return
        mp3ConversionJob?.cancel()
        _mp3ConversionState.value = _mp3ConversionState.value.copy(
            isConverting = true,
            bitrateKbps = bitrateKbps,
            currentFileIndex = 1,
            totalFilesCount = videos.size,
            currentFileTitle = videos.first().title,
            currentFileThumbnailUri = videos.first().artworkUri.ifBlank { videos.first().uri },
            currentFileProgress = 0f,
            lastCompletedMessage = null
        )
        mp3ConversionJob = viewModelScope.launch {
            var successCount = 0
            try {
                for ((idx, video) in videos.withIndex()) {
                    _mp3ConversionState.value = _mp3ConversionState.value.copy(
                        currentFileIndex = idx + 1,
                        totalFilesCount = videos.size,
                        currentFileTitle = video.title,
                        currentFileThumbnailUri = video.artworkUri.ifBlank { video.uri },
                        currentFileProgress = 0f
                    )
                    val res = com.kclab.kcplayer.util.MediaToolsEngine.convertVideoToAudio(
                        context = app,
                        video = video,
                        bitrateKbps = bitrateKbps,
                        onProgress = { pct ->
                            val cur = _mp3ConversionState.value
                            if (cur.isConverting) {
                                _mp3ConversionState.value = cur.copy(currentFileProgress = pct.coerceIn(0f, 1f))
                            }
                        }
                    )
                    res.onSuccess { converted ->
                        successCount++
                        val cur = _mp3ConversionState.value
                        val updated = listOf(converted) + cur.results.filterNot {
                            it.outputFile.absolutePath == converted.outputFile.absolutePath
                        }
                        _mp3ConversionState.value = cur.copy(
                            currentFileProgress = 1f,
                            results = updated
                        )
                    }.onFailure { err ->
                        android.widget.Toast.makeText(
                            app,
                            "Failed '${video.title}': ${err.message}",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                val doneMsg = if (successCount > 0) {
                    if (successCount == 1) "Converted 1 audio file (${bitrateKbps}k)"
                    else "Converted $successCount audio files (${bitrateKbps}k)"
                } else {
                    null
                }
                _mp3ConversionState.value = _mp3ConversionState.value.copy(
                    isConverting = false,
                    currentFileProgress = if (successCount > 0) 1f else 0f,
                    lastCompletedMessage = doneMsg
                )
                if (successCount > 0) {
                    scanAllMedia()
                    android.widget.Toast.makeText(
                        app,
                        "Converted $successCount file(s) to Music/KC Player/",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                _mp3ConversionState.value = _mp3ConversionState.value.copy(
                    isConverting = false,
                    currentFileProgress = 0f
                )
                throw ce
            } catch (_: Throwable) {
                _mp3ConversionState.value = _mp3ConversionState.value.copy(
                    isConverting = false
                )
            }
        }
    }

    fun cancelMp3Conversion() {
        mp3ConversionJob?.cancel()
        mp3ConversionJob = null
        _mp3ConversionState.value = _mp3ConversionState.value.copy(
            isConverting = false,
            currentFileProgress = 0f
        )
    }

    override fun onCleared() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mp3ConversionJob?.cancel()
        mp3ConversionJob = null
        runCatching { playbackManager.saveCurrentPosition() }
        super.onCleared()
    }
}
