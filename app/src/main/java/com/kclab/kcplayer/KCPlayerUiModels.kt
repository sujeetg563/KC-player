package com.kclab.kcplayer

import com.kclab.kcplayer.data.model.AccentColorOption
import com.kclab.kcplayer.data.model.AspectRatioMode
import com.kclab.kcplayer.data.model.CodecRegistry
import com.kclab.kcplayer.data.model.DecoderMode
import com.kclab.kcplayer.data.model.GradientColorOption
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.PlayerTheme
import com.kclab.kcplayer.data.model.QueueItem
import com.kclab.kcplayer.data.model.StartupBehavior
import com.kclab.kcplayer.data.model.ThemeMode
import com.kclab.kcplayer.data.model.VideoBookmark
import com.kclab.kcplayer.data.model.VideoEnhancerConfig
import com.kclab.kcplayer.data.model.VisualizerStyle

enum class HomeSection(val title: String) {
    VIDEOS("Video"),
    MUSIC("Music"),
    TOOLS("Tools"),
    SETTINGS("Settings"),
    HOME("Video"),
    FOLDERS("Folders"),
    OTHERS("Tools"),
    MEDIA_TOOLS("Tools");

    companion object {
        val bottomTabs = listOf(VIDEOS, MUSIC, TOOLS, SETTINGS)
    }
}

enum class SubPage {
    NONE,
    SETTINGS_HOME,
    SETTINGS_APPEARANCE,
    SETTINGS_VIDEO,
    SETTINGS_SHORTS,
    SETTINGS_MUSIC,
    SETTINGS_APP,
    SETTINGS_PERMISSIONS,
    SETTINGS_ABOUT,
    SETTINGS_DONATE,
    SETTINGS_CONTACT,
    GRID_LAYOUT,
    HISTORY,
    STATISTICS,
    NETWORK_STREAM,
    STATUS_SAVER,
    VIDEO_DOWNLOADER,
    DOWNLOAD_QUEUE,
    SHARE_RECEIVE,
    EQUALIZER,
    SUBTITLE_SYNC,
    CHAPTER_VIDEOS,
    PLAYLISTS,
    PRIVATE_VIDEOS,
    VIDEO_RECORDER_FILTERS,
    AUDIO_TAG_EDITOR,
    SETTINGS_ADVANCED,
    SETTINGS_GENERAL,
    SETTINGS_GENERAL_CARD_DISPLAY,
    SETTINGS_GENERAL_LANDSCAPE_TAB,
    SETTINGS_GENERAL_FOLDER_VISIBILITY,
    SETTINGS_THEME_ACCENT,
    SETTINGS_BADGES_UI,
    SETTINGS_SUBTITLE_STYLE,
    SETTINGS_PLAYBACK_BEHAVIOR,
    SETTINGS_CODECS_35,
    SETTINGS_DECODER_PRIORITY,
    SETTINGS_HDR_COLOR,
    SETTINGS_VIDEO_FILTERS,
    SETTINGS_AUDIO_DSP,
    SETTINGS_AUDIO_OUTPUT,
    SETTINGS_LANGUAGES,
    SETTINGS_STARTUP,
    SETTINGS_NETWORK_PRO,
    TOOLS_CASTING,
    TOOLS_BATCH_RENAME,
    TOOLS_FILE_HASH,
    TOOLS_LOG_VIEWER,
    TOOLS_MP4_TO_MP3,
    TOOLS_AUDIO_SPLITTER,
    TOOLS_SELF_DESTRUCT_SHARE,
    SETTINGS_CLOUD_BACKUP,
    SHORTS_GRID
}

data class OnlineSubtitleItem(
    val id: String,
    val title: String,
    val language: String,
    val provider: String = "OpenSubtitles",
    val format: String = "SRT",
    val downloads: Int = 1850,
    val rating: String = "9.7",
    val releaseName: String = "",
    val downloadUrl: String = ""
) {
    val downloadCount: Int get() = downloads
}

data class OnlineLyricsItem(
    val id: String,
    val trackName: String,
    val artistName: String,
    val albumName: String = "",
    val provider: String = "LRCLIB Sync",
    val isSynced: Boolean = true,
    val syncedLyrics: String = "",
    val plainLyrics: String = ""
) {
    val syncedLyricsLrc: String get() = syncedLyrics
    val source: String get() = provider
}

data class VideoChapterItem(
    val id: String,
    val videoId: String,
    val title: String,
    val positionMs: Long,
    val isEmbedded: Boolean = false
)

data class UserPlaylist(
    val id: String,
    val name: String,
    val mediaIds: List<String> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

enum class DownloadStatusType(val label: String) {
    QUEUED("Queued"),
    DOWNLOADING("Downloading"),
    PAUSED("Paused"),
    PAUSED_NETWORK("Paused • Waiting for network"),
    MERGING("Merging"),
    COMPLETED("Completed"),
    ERROR("Error");

    val isActiveOrPending: Boolean
        get() = this == QUEUED || this == DOWNLOADING || this == PAUSED_NETWORK || this == MERGING
}

data class DownloadItem(
    val id: Long,
    val title: String,
    val url: String,
    val progressPercent: Float = 0f,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val speedText: String = "",
    val etaText: String = "",
    val sizeText: String = "",
    val status: String = "Downloading",
    val statusType: DownloadStatusType = DownloadStatusType.DOWNLOADING,
    val filePath: String = "",
    val partFilePath: String = "",
    val qualityLabel: String = "",
    val codecLabel: String = "",
    val fps: Int = 0,
    val thumbnailUrl: String = "",
    val isProgressive: Boolean = false,
    val isAudioOnly: Boolean = false,
    val playlistFolderName: String = "",
    val activeThreads: Int = 0,
    val dedupKey: String = ""
)

data class StatusItem(
    val id: String,
    val file: java.io.File? = null,
    val uri: String = "",
    val displayName: String = "",
    val isVideo: Boolean,
    val isSaved: Boolean = false
)

data class AppUpdateInfo(
    val latestVersionName: String,
    val latestVersionCode: Int,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val companyName: String = "KC STUDIO LABS",
    val isUpdateAvailable: Boolean = false,
    val expectedSha256: String = "",
    val apkSizeBytes: Long = 0L,
    val matchedAbi: String = ""
)

enum class VideoViewMode(val displayName: String) {
    GRID("Grid View"),
    LIST("List View")
}

enum class VideoSortOption(val displayName: String) {
    DATE_DESC("Date (Newest First)"),
    DATE_ASC("Date (Oldest First)"),
    NAME_ASC("Name (A–Z)"),
    NAME_DESC("Name (Z–A)"),
    DURATION_DESC("Duration (Longest First)"),
    DURATION_ASC("Duration (Shortest First)"),
    SIZE_DESC("File Size (Largest First)"),
    SIZE_ASC("File Size (Smallest First)")
}

enum class AudioViewMode(val displayName: String) {
    GRID("Grid View"),
    LIST("List View")
}

enum class AudioSortOption(val displayName: String) {
    TITLE_ASC("Title (A–Z)"),
    TITLE_DESC("Title (Z–A)"),
    ARTIST_ASC("Artist (A–Z)"),
    ARTIST_DESC("Artist (Z–A)"),
    ALBUM_ASC("Album (A–Z)"),
    ALBUM_DESC("Album (Z–A)"),
    DURATION_DESC("Duration (Longest First)"),
    DURATION_ASC("Duration (Shortest First)"),
    DATE_DESC("Date (Newest First)"),
    DATE_ASC("Date (Oldest First)")
}

@androidx.compose.runtime.Immutable
data class FloatingNavBarConfig(
    val glassStyle: Boolean = false,
    val opacity: Float = 0.92f,
    val bottomMarginDp: Int = 8,
    val horizontalMarginDp: Int = 14,
    val cornerRadiusDp: Int = 28,
    val showLabels: Boolean = true
)

enum class AudioAlbumArtStyle(val key: String, val label: String, val subtitle: String) {
    ROUNDED_CARD("ROUNDED_CARD", "Classic Card", "Rounded cinema cover artwork"),
    DISC_STYLE("DISC_STYLE", "Disc Style", "Spinning vinyl disc with center artwork & grooves"),
    CIRCLE_ART("CIRCLE_ART", "Circle Art", "Full circular album artwork with accent ring"),
    VINYL_SLEEVE("VINYL_SLEEVE", "Vinyl Sleeve", "Album cover jacket with peeking spinning vinyl");

    companion object {
        fun fromKey(key: String?): AudioAlbumArtStyle {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: ROUNDED_CARD
        }
    }
}

@androidx.compose.runtime.Immutable
data class AppCustomizationConfig(
    val customisationEnabled: Boolean = false,
    val appFontKey: String = "plus_jakarta",
    val appFontScale: Float = 1.0f,
    val appLogoStyle: com.kclab.kcplayer.ui.components.AppLogoStyle =
        com.kclab.kcplayer.ui.components.AppLogoStyle.SYSTEM_THEME,
    val showTopBarLogo: Boolean = true,
    val navBarIndicatorPill: Boolean = false,
    val navBarHeightDp: Int = 58,
    val audioAlbumArtStyle: AudioAlbumArtStyle = AudioAlbumArtStyle.ROUNDED_CARD
)

@androidx.compose.runtime.Immutable
data class CustomThemeHexConfig(
    val customAccentHex: Long = 0xFFFF5A1F,
    val customGradientStartHex: Long = 0xFFFF5A1F,
    val customGradientEndHex: Long = 0xFFE04810
)

@androidx.compose.runtime.Immutable
data class NetworkProConfig(
    val bufferMs: Int = 90000,
    val cacheMb: Int = 128,
    val reconnectAttempts: Int = 3,
    val proxy: String = "",
    val customHeaders: String = ""
)

@androidx.compose.runtime.Immutable
data class ShortsPrefsConfig(
    val storiesMaxLengthSec: Int = 60,
    val shortsDefaultFullScreen: Boolean = true,
    val hideShortsFromAllVideos: Boolean = true,
    val autoShuffleShorts: Boolean = true,
    val autoMusicSilentShorts: Boolean = false,
    val shortsAutoScrollNext: Boolean = true,
    val shortsLoopMode: String = "AUTO",
    val includeWhatsappInShorts: Boolean = true,
    val shortsSourceFilter: String = "ALL",
    val shortsControlsAutoHideSec: Int = 3,
    val shortsShowProgressBar: Boolean = true,
    val shortsDoubleTapLikeEnabled: Boolean = true,
    val shortsHold2xSpeedEnabled: Boolean = true
)

@androidx.compose.runtime.Immutable
data class Mp3ConversionState(
    val isConverting: Boolean = false,
    val bitrateKbps: Int = 192,
    val currentFileIndex: Int = 0,
    val totalFilesCount: Int = 0,
    val currentFileTitle: String = "",
    val currentFileThumbnailUri: String = "",
    val currentFileProgress: Float = 0f,
    val preselectedVideoId: String? = null,
    val results: List<com.kclab.kcplayer.util.ConvertedAudioResult> = emptyList(),
    val lastCompletedMessage: String? = null
) {
    val overallProgress: Float
        get() = if (totalFilesCount <= 0) 0f
        else (((currentFileIndex - 1).coerceAtLeast(0) + currentFileProgress.coerceIn(0f, 1f)) / totalFilesCount.toFloat())
            .coerceIn(0f, 1f)
}

@androidx.compose.runtime.Immutable
data class UiState(
    val userName: String = "",
    val userPhotoUri: String? = null,
    val currentSection: HomeSection = HomeSection.FOLDERS,
    val currentSubPage: SubPage = SubPage.NONE,
    val recentStreamUrls: List<String> = emptyList(),
    val downloadTasks: List<DownloadItem> = emptyList(),
    val statusItems: List<StatusItem> = emptyList(),
    val whatsappStatusFolderUri: String? = null,
    val searchQuery: String = "",
    val selectedFolder: String? = null,
    val isScanning: Boolean = false,
    val hasCompletedInitialLoad: Boolean = false,
    val hasStoragePermission: Boolean = true,
    val hasAskedStoragePermission: Boolean = false,
    val showStartupPermissionsSheet: Boolean = false,
    val pendingDeleteItem: MediaItem? = null,
    val pendingDeleteItems: List<MediaItem> = emptyList(),
    val pendingDeleteIntentSender: android.content.IntentSender? = null,
    val videoViewMode: VideoViewMode = VideoViewMode.LIST,
    val videoGridColumns: Int = 2,
    val videoSortOption: VideoSortOption = VideoSortOption.DATE_DESC,
    val isFolderLayoutLocked: Boolean = true,
    val folderViewMode: VideoViewMode = VideoViewMode.GRID,
    val folderGridColumns: Int = 3,
    val perFolderViewModes: Map<String, String> = emptyMap(),
    val perFolderGridColumns: Map<String, Int> = emptyMap(),
    val selectedMediaIds: Set<String> = emptySet(),
    val selectedFolderNames: Set<String> = emptySet(),
    val audioViewMode: AudioViewMode = AudioViewMode.LIST,
    val audioGridColumns: Int = 2,
    val audioSortOption: AudioSortOption = AudioSortOption.TITLE_ASC,
    val isBackgroundVideoEnabled: Boolean = false,
    val activeQueue: List<QueueItem> = emptyList(),
    val currentPlayingQueueId: String = "active_default_queue",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val amoledBlackEnabled: Boolean = false,
    val accentColor: AccentColorOption = AccentColorOption.BRAND_ORANGE,
    val gradientColor: GradientColorOption = GradientColorOption.OCEAN_CRIMSON,
    val customThemeHexConfig: CustomThemeHexConfig = CustomThemeHexConfig(),
    val isFloatingVideoPopupActive: Boolean = false,
    val selectedTheme: PlayerTheme = PlayerTheme.SYSTEM,
    val isBackgroundProcessRunning: Boolean = false,
    val isVideoPlayerFullscreen: Boolean = false,
    val isAudioPlayerOpen: Boolean = false,
    val isScreenLocked: Boolean = false,
    val isInPipMode: Boolean = false,
    val brightnessPercent: Float = 0.7f,
    val volumePercent: Float = 0.8f,
    val volumeGestureSensitivity: Float = 1.0f,
    val brightnessGestureSensitivity: Float = 1.0f,
    val seekGestureSensitivity: Float = 1.0f,
    val isSubtitleDialogVisible: Boolean = false,
    val isAudioTrackDialogVisible: Boolean = false,
    val isVideoInfoDialogVisible: Boolean = false,
    val isQueueManagerVisible: Boolean = false,
    val isSaveQueueDialogVisible: Boolean = false,
    val isGestureSettingsDialogVisible: Boolean = false,
    val isGestureHelpDialogVisible: Boolean = false,
    val isVideoEnhancerDialogVisible: Boolean = false,
    val selectedVideoForDetails: MediaItem? = null,
    val tagEditorTargetAudio: MediaItem? = null,
    val suggestedSubtitlePath: String? = null,
    val scanCountMessage: String? = null,
    val visualizerStyle: VisualizerStyle = VisualizerStyle.NONE,
    val isStreamDialogVisible: Boolean = false,
    val isEqualizerDialogVisible: Boolean = false,
    val selectedEqualizerPreset: String = "Flat (Studio Neutral)",
    val isLyricsEnabled: Boolean = false,
    // User Settings: Appearance
    val showThumbnails: Boolean = true,
    val thumbnailSize: String = "M",
    val showFileSizeBadge: Boolean = true,
    val showDurationBadge: Boolean = true,
    val showResolutionBadge: Boolean = true,
    // User Settings: Video & Decoder & Enhancer
    val defaultDecoderMode: DecoderMode = DecoderMode.AUTO,
    val defaultEngineMode: PlaybackEngineMode = PlaybackEngineMode.AUTO,
    val videoEnhancerConfig: VideoEnhancerConfig = VideoEnhancerConfig(),
    val defaultPlaybackSpeed: Float = 1.0f,
    val defaultAspectRatio: AspectRatioMode = AspectRatioMode.FIT,
    val resumePlayback: Boolean = true,
    val autoPlayNext: Boolean = true,
    val swipeGesturesEnabled: Boolean = true,
    val doubleTapSeekSeconds: Int = 10,
    val rememberBrightness: Boolean = true,
    val subtitleDefaultEnabled: Boolean = false,
    val subtitleDefaultSize: String = "M",
    val autoPipEnabled: Boolean = true,
    val keepScreenOn: Boolean = true,
    // User Settings: General Display & Visibility
    val showVideoName: Boolean = true,
    val showVideoFormat: Boolean = true,
    val showVideoFolder: Boolean = true,
    val showMusicName: Boolean = true,
    val showContinueWatching: Boolean = true,
    val showLastPlayedCard: Boolean = true,
    val showVideoTabAll: Boolean = false,
    val showVideoTabFavorites: Boolean = false,
    val showVideoTabHistory: Boolean = false,
    val showVideoTabPlaylists: Boolean = false,
    val landscapeTabPosition: String = "LEFT",
    val excludedVideoFolders: Set<String> = emptySet(),
    val excludedShortsFolders: Set<String> = emptySet(),
    val videoPlayerShortcutOrder: List<String> = listOf(
        "SUBTITLE", "AUDIO", "SPEED", "ROTATE", "FRAME_STEP", "PIP", "ENHANCER", "CHAPTERS", "EQ", "LOOP_AB", "SLEEP", "BG_AUDIO", "MIRROR", "REPEAT"
    ),
    // User Settings: Music
    val defaultShuffle: Boolean = false,
    val defaultRepeat: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val defaultSleepTimerMinutes: Int = 0,
    val sleepTimerFadeOutEnabled: Boolean = true,
    val minTrackLengthSeconds: Int = 0,
    // User Settings: Codecs, DSP, Languages, Network Pro & Startup
    val enabledCodecIds: Set<String> = CodecRegistry.defaultEnabledIds,
    val decoderPriorityOrder: List<String> = CodecRegistry.defaultDecoderPriority,
    val startupBehavior: StartupBehavior = StartupBehavior.SHOW_LIBRARY,
    val shouldTriggerStartupFileDialog: Boolean = false,
    val preferredAudioLanguage: String = "Auto",
    val preferredSubtitleLanguage: String = "Auto",
    val subtitleEncodingCharset: String = "Auto",
    val subtitleFontFallback: String = "System Sans",
    val networkProConfig: NetworkProConfig = NetworkProConfig(),
    // User Settings: App
    val defaultStartTab: HomeSection = HomeSection.VIDEOS,
    val appLanguage: String = "System Default",
    val hideSystemFolders: Boolean = true,
    val isMiniPlayerEnabled: Boolean = true,
    val activeSleepTimerMinutes: Int = 0,
    val sleepTimerEndOfFile: Boolean = false,
    val isAboutScreenOpen: Boolean = false,
    // Stories (<30s fixed) & Shorts/Reels (user-configurable duration)
    val showStoriesRow: Boolean = true,
    val shortsPrefs: ShortsPrefsConfig = ShortsPrefsConfig(),
    val seenStoryIds: Set<String> = emptySet(),
    val isStoryViewerOpen: Boolean = false,
    val activeStories: List<MediaItem> = emptyList(),
    val currentStoryIndex: Int = 0,
    val isStoryMuted: Boolean = false,
    val videoChapters: Map<String, List<VideoChapterItem>> = emptyMap(),
    val savedVideoBookmarks: Map<String, List<VideoBookmark>> = emptyMap(),
    val userPlaylists: List<UserPlaylist> = emptyList(),
    val customLyrics: Map<String, String> = emptyMap(),
    val customAudioGenres: Map<String, String> = emptyMap(),
    val categoryArtworks: Map<String, String> = emptyMap(),
    // Private Vault PIN / Password & Biometric Authentication
    val privateVaultPin: String = "",
    val privateVaultBiometricEnabled: Boolean = true,
    val isPrivateVaultUnlocked: Boolean = false,
    // Online Subtitles & Synced Lyrics Search
    val isOnlineSubtitleDialogVisible: Boolean = false,
    val onlineSubtitleQuery: String = "",
    val onlineSubtitleLanguage: String = "English",
    val isSearchingOnlineSubtitles: Boolean = false,
    val onlineSubtitleResults: List<OnlineSubtitleItem> = emptyList(),
    val onlineSubtitleStatusMessage: String? = null,
    val isOnlineLyricsDialogVisible: Boolean = false,
    val onlineLyricsQueryTitle: String = "",
    val onlineLyricsQueryArtist: String = "",
    val isSearchingOnlineLyrics: Boolean = false,
    val onlineLyricsResults: List<OnlineLyricsItem> = emptyList(),
    val onlineLyricsStatusMessage: String? = null,
    // Video Assistant & Advanced Codec Settings
    val videoAssistantEnabled: Boolean = true,
    val isVideoAssistantOpen: Boolean = false,
    val screenOffAudioActive: Boolean = false,
    val voiceClarityActive: Boolean = false,
    val dndInPlayerActive: Boolean = false,
    val preferExtensionRenderer: Boolean = true,
    val allowFrameDrop: Boolean = true,
    val audioOffloadEnabled: Boolean = false,
    val fastSeekLongVideos: Boolean = true,
    val decoderThreadsCount: Int = 4,
    val bufferSizePreset: String = "Large (90s)",
    val accelerateSmoothVideo: Boolean = false,
    // Company, Version 1.0 & In-App Self Update
    val appVersionName: String = BuildConfig.VERSION_NAME,
    val companyName: String = "KC STUDIO LABS",
    val appUpdateJsonUrl: String = "https://raw.githubusercontent.com/sujeetg563/KC-Player/main/version.json",
    val customDirectApkUrl: String = "",
    val isCheckingAppUpdate: Boolean = false,
    val appUpdateStatusMessage: String? = null,
    val availableAppUpdate: AppUpdateInfo? = null,
    val isAppUpdateDialogVisible: Boolean = false,
    val recentTools: List<String> = emptyList(),
    val toolsOrder: List<String> = emptyList(),
    val downloadPath: String = "",
    val downloadDefaultQuality: String = "BEST_MP4",
    val downloadWifiOnly: Boolean = false,
    val downloadEmbedMetadata: Boolean = true,
    val isUpdatingYtDlp: Boolean = false,
    val ytDlpUpdateStatus: String? = null,
    val webViewFallbackUrl: String? = null,
    val webViewFallbackTitle: String = "",
    val analyzedDownloaderMedia: com.kclab.kcplayer.downloader.ExtractedMediaMetadata? = null,
    val isAnalyzingDownloaderUrl: Boolean = false,
    val pendingDownloaderUrl: String = "",
    // Multi-Thread Downloader & Queue Settings
    val proParsedMedia: com.kclab.kcplayer.downloader.ProParsedMedia? = null,
    val isInspectingProUrl: Boolean = false,
    val downloadMaxConcurrent: Int = 3,
    val downloadSpeedLimitMb: Float = 0f,
    val downloadCheckStorage: Boolean = true,
    // Cloud Storage Accounts & Settings Backup/Restore
    val cloudAccounts: List<com.kclab.kcplayer.util.CloudAccountConfig> = emptyList(),
    val isSyncingCloud: Boolean = false,
    val cloudSyncStatus: String = "",
    val lastCloudBackupMs: Long = 0L,
    val isCloudBackupRunning: Boolean = false,
    // Advance Media Sidebar in Video & Audio Tabs
    val showMediaSidebar: Boolean = true,
    val isMediaSidebarExpanded: Boolean = false,
    // Smart Skip Intro learned per-folder timestamps: folder -> (introStartMs to introEndMs)
    val learnedFolderIntroSkips: Map<String, Pair<Long, Long>> = emptyMap(),
    // Freehand Player & Gesture Customizer + Pro Controls
    val isAdvancedSettingsMode: Boolean = false,
    val leftVerticalSwipeAction: com.kclab.kcplayer.data.model.VerticalSwipeAction =
        com.kclab.kcplayer.data.model.VerticalSwipeAction.BRIGHTNESS,
    val rightVerticalSwipeAction: com.kclab.kcplayer.data.model.VerticalSwipeAction =
        com.kclab.kcplayer.data.model.VerticalSwipeAction.VOLUME,
    val longPressSpeed: Float = 2.0f,
    val osdShowClock: Boolean = true,
    val osdShowBattery: Boolean = true,
    val osdShowDecoderBadge: Boolean = false,
    val showStatusBarInVideoPlayer: Boolean = false,
    val useFloatingNavBar: Boolean = false,
    val floatingNavConfig: FloatingNavBarConfig = FloatingNavBarConfig(),
    val isMiniPlayerExpandedPref: Boolean = false,
    val showBlurredCoverBg: Boolean = true,
    val showHiddenFiles: Boolean = false,
    val autoPauseOnHeadphoneUnplug: Boolean = true,
    val audioFocusBehavior: com.kclab.kcplayer.data.model.AudioFocusBehavior =
        com.kclab.kcplayer.data.model.AudioFocusBehavior.PAUSE,
    val maxVolumeBoostPercent: Int = 200,
    val playerOrientationMode: com.kclab.kcplayer.data.model.PlayerOrientationMode =
        com.kclab.kcplayer.data.model.PlayerOrientationMode.AUTO_SENSOR,
    val defaultResumeMode: com.kclab.kcplayer.data.model.ResumePlaybackMode =
        com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_RESUME,
    val pendingResumePromptPosMs: Long? = null,
    val folderFilterMode: String = "BLACKLIST",
    val whitelistedVideoFolders: Set<String> = emptySet(),
    val autoHideShortClipsUnder10s: Boolean = false,
    val autoHideSmallClipsUnder5Mb: Boolean = false,
    val lockedVideoIds: Set<String> = emptySet(),
    val pendingVideoLockTarget: MediaItem? = null,
    val pendingVideoLockAction: String = "",
    val learnedQShotCount: Int = 0,
    val customization: AppCustomizationConfig = AppCustomizationConfig()
) {
    val gestureSeekSensitivity: Float get() = seekGestureSensitivity
    val gestureVolumeSensitivity: Float get() = volumeGestureSensitivity
    val gestureBrightnessSensitivity: Float get() = brightnessGestureSensitivity
    val enableFastKeyframeSeek: Boolean get() = fastSeekLongVideos
    val enableFrameDropOnLag: Boolean get() = allowFrameDrop
    val enableAudioOffload: Boolean get() = audioOffloadEnabled
    val decoderThreads: Int get() = decoderThreadsCount
    val voiceClarityBoost: Boolean get() = voiceClarityActive
    val videoDndActive: Boolean get() = dndInPlayerActive

    // Delegated getters for nested config groups (keeps UiState.copy$default safely below Android DEX 255-register cap)
    val floatingNavGlassStyle: Boolean get() = floatingNavConfig.glassStyle
    val floatingNavOpacity: Float get() = floatingNavConfig.opacity
    val floatingNavBottomMarginDp: Int get() = floatingNavConfig.bottomMarginDp
    val floatingNavHorizontalMarginDp: Int get() = floatingNavConfig.horizontalMarginDp
    val floatingNavCornerRadiusDp: Int get() = floatingNavConfig.cornerRadiusDp
    val floatingNavShowLabels: Boolean get() = floatingNavConfig.showLabels
    val audioAlbumArtStyle: AudioAlbumArtStyle get() = customization.audioAlbumArtStyle

    val customAccentHex: Long get() = customThemeHexConfig.customAccentHex
    val customGradientStartHex: Long get() = customThemeHexConfig.customGradientStartHex
    val customGradientEndHex: Long get() = customThemeHexConfig.customGradientEndHex

    val networkBufferMs: Int get() = networkProConfig.bufferMs
    val networkCacheMb: Int get() = networkProConfig.cacheMb
    val networkReconnectAttempts: Int get() = networkProConfig.reconnectAttempts
    val networkProxy: String get() = networkProConfig.proxy
    val networkCustomHeaders: String get() = networkProConfig.customHeaders

    val storiesMaxLengthSec: Int get() = shortsPrefs.storiesMaxLengthSec
    val shortsDefaultFullScreen: Boolean get() = shortsPrefs.shortsDefaultFullScreen
    val hideShortsFromAllVideos: Boolean get() = shortsPrefs.hideShortsFromAllVideos
    val autoShuffleShorts: Boolean get() = shortsPrefs.autoShuffleShorts
    val autoMusicSilentShorts: Boolean get() = shortsPrefs.autoMusicSilentShorts
    val shortsAutoScrollNext: Boolean get() = shortsPrefs.shortsAutoScrollNext
    val shortsLoopMode: String get() = shortsPrefs.shortsLoopMode
    val includeWhatsappInShorts: Boolean get() = shortsPrefs.includeWhatsappInShorts
    val shortsSourceFilter: String get() = shortsPrefs.shortsSourceFilter
    val shortsControlsAutoHideSec: Int get() = shortsPrefs.shortsControlsAutoHideSec
    val shortsShowProgressBar: Boolean get() = shortsPrefs.shortsShowProgressBar
    val shortsDoubleTapLikeEnabled: Boolean get() = shortsPrefs.shortsDoubleTapLikeEnabled
    val shortsHold2xSpeedEnabled: Boolean get() = shortsPrefs.shortsHold2xSpeedEnabled
}
