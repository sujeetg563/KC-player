package com.kclab.kcplayer.data.model

enum class MediaType {
    VIDEO,
    AUDIO
}

enum class VisualizerStyle(val displayName: String) {
    NONE("Off"),
    GRADIENT("Aurora Gradient"),
    BARS("Spectrum Bars"),
    WAVEFORM("Fluid Waveform"),
    CIRCULAR("Circular Waveform"),
    SPECTRUM("Full Spectrum"),
    RING("Radiating Ring"),
    PULSE("Ambient Pulse"),
    MINIMAL("Minimal Dots");

    fun normalized(): VisualizerStyle = when (this) {
        NONE -> NONE
        GRADIENT -> GRADIENT
        BARS, SPECTRUM, MINIMAL -> BARS
        WAVEFORM, CIRCULAR, RING, PULSE -> WAVEFORM
    }

    companion object {
        val selectableStyles: List<VisualizerStyle> = listOf(NONE, GRADIENT, BARS, WAVEFORM)
        val activeStyles: List<VisualizerStyle> = listOf(GRADIENT, BARS, WAVEFORM)
    }
}

enum class ThemeMode(val key: String, val label: String) {
    LIGHT("light", "Light"),
    DARK("dark", "Dark"),
    SYSTEM("system", "System");

    companion object {
        fun fromKey(key: String?): ThemeMode {
            return entries.firstOrNull {
                it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            } ?: SYSTEM
        }
    }
}

enum class AccentColorOption(val displayName: String, val hex: Long) {
    BRAND_ORANGE("KC Sapphire", 0xFF2563EB),
    ROYAL_PURPLE("Royal Purple", 0xFF7C4DFF),
    CYBER_CYAN("Cyber Cyan", 0xFF00B8D4),
    CRIMSON_ROSE("Crimson Rose", 0xFFFF3366),
    EMERALD_MINT("Emerald Mint", 0xFF00C853),
    SUNSET_EMBER("Sunset Ember", 0xFFFF6B35),
    ROYAL_BLUE("Cobalt Blue", 0xFF2563EB),
    CUSTOM("Custom", 0xFF2563EB)
}

enum class GradientColorOption(
    val displayName: String,
    val startHex: Long,
    val endHex: Long,
    val darkTopHex: Long,
    val darkMidHex: Long,
    val darkBotHex: Long,
    val lightTopHex: Long,
    val lightMidHex: Long,
    val lightBotHex: Long
) {
    OCEAN_CRIMSON(
        "Ocean Crimson",
        0xFF2F6FDB, 0xFF2358B5,
        0xFF141414, 0xFF1A1A1A, 0xFF1F1F1F,
        0xFFF5F4F0, 0xFFFAF9F6, 0xFFFFFFFF
    ),
    CYBER_AURORA(
        "Cyber Aurora",
        0xFF00B8D4, 0xFF7C4DFF,
        0xFF062E3D, 0xFF12183A, 0xFF27104E,
        0xFFD6FAFF, 0xFFE8EAFF, 0xFFF0E4FF
    ),
    EMERALD_TEAL(
        "Emerald Teal",
        0xFF00C853, 0xFF00ACC1,
        0xFF083520, 0xFF0A242E, 0xFF07343C,
        0xFFDCFFE9, 0xFFE0F9FF, 0xFFD8F3FF
    ),
    SUNSET_GOLD(
        "Sunset Gold",
        0xFFFF5A1F, 0xFFFF3366,
        0xFF4A1D0B, 0xFF331222, 0xFF4D0D24,
        0xFFFFE8DC, 0xFFFFE2EC, 0xFFFFDCE6
    ),
    ROYAL_VIOLET(
        "Royal Violet",
        0xFF7C4DFF, 0xFFEC4899,
        0xFF231154, 0xFF26123E, 0xFF4A1032,
        0xFFECE4FF, 0xFFF7E5FF, 0xFFFFE0F0
    ),
    MIDNIGHT_SLATE(
        "Midnight Slate",
        0xFF2F6FDB, 0xFF6366F1,
        0xFF0F1F3D, 0xFF141829, 0xFF1E1B4B,
        0xFFE2EEFF, 0xFFEAECFF, 0xFFE5E7FF
    ),
    CUSTOM(
        "Custom",
        0xFF2F6FDB, 0xFF2358B5,
        0xFF141414, 0xFF1A1A1A, 0xFF1F1F1F,
        0xFFF5F4F0, 0xFFFAF9F6, 0xFFFFFFFF
    )
}

enum class PlayerTheme(val displayName: String, val primaryHex: Long, val backgroundHex: Long) {
    SYSTEM("System Default", 0xFF2F6FDB, 0xFF141414),
    LIGHT("Light Theme", 0xFF2F6FDB, 0xFFF5F4F0),
    DARK("Dark Theme", 0xFF2F6FDB, 0xFF141414),
    AMOLED_BLACK("Dark Theme", 0xFF2F6FDB, 0xFF141414),
    CYBER_CYAN("Cyber Cyan", 0xFF00B8D4, 0xFF141414),
    ROYAL_PURPLE("Royal Purple", 0xFF7C4DFF, 0xFF141414),
    EMERALD_STUDIO("Emerald Studio", 0xFF00C853, 0xFF141414),
    SUNSET_EMBER("Sunset Ember", 0xFF2F6FDB, 0xFF141414),
    CUSTOM("Light Theme", 0xFF2F6FDB, 0xFFF5F4F0),
    AI_THEME("Light Theme", 0xFF2F6FDB, 0xFFF5F4F0);

    companion object {
        val supportedThemes = listOf(LIGHT, DARK)
    }
}

enum class AspectRatioMode(val displayName: String) {
    FIT("Fit to Screen"),
    FILL("Crop / Fill"),
    STRETCH("Stretch"),
    SIXTEEN_NINE("16:9"),
    FOUR_THREE("4:3"),
    ORIGINAL("100% Original")
}

object PlaybackRepeatMode {
    const val OFF = 0
    const val ONE = 1
    const val ALL = 2
}

enum class PlaybackEngineMode(
    val shortLabel: String,
    val displayName: String,
    val description: String
) {
    AUTO("Auto", "Auto", "Hardware decoding with automatic software fallback"),
    HW("HW", "Hardware", "Hardware-accelerated decoding for smooth efficiency"),
    SW("SW", "Software", "Software decoding for maximum format compatibility"),
    SW_PRO("SW", "Software", "Software decoding for maximum format compatibility");

    companion object {
        fun fromSavedKey(raw: String?): PlaybackEngineMode {
            return when (raw?.uppercase()) {
                "AUTO" -> AUTO
                "HW", "HW_PLUS", "HARDWARE" -> HW
                "SW", "SW_FFMPEG", "SOFTWARE", "SW_PRO", "VLC", "LIBVLC" -> SW
                else -> AUTO
            }
        }
    }
}

enum class ActivePlaybackEngine(val label: String) {
    HW("HW"),
    SW("SW"),
    SW_PRO("SW");

    val isSwPro: Boolean
        get() = this == SW || this == SW_PRO
}

enum class DecoderMode(val shortLabel: String, val displayName: String, val description: String) {
    HW("HW", "Hardware", "Hardware-accelerated decoding for smooth efficiency"),
    HW_PLUS("HW", "Hardware", "Hardware-accelerated decoding for smooth efficiency"),
    SW("SW", "Software", "Software decoding for maximum format compatibility"),
    SW_PRO("SW", "Software", "Software decoding for maximum format compatibility"),
    AUTO("Auto", "Auto", "Hardware decoding with automatic software fallback"),
    HARDWARE("HW", "Hardware", "Hardware-accelerated decoding"),
    SOFTWARE("SW", "Software", "Software decoding");

    val normalized: DecoderMode
        get() = when (this) {
            HW, HARDWARE, HW_PLUS -> HW
            SW, SOFTWARE, SW_PRO -> SW
            AUTO -> AUTO
        }

    companion object {
        val selectableModes = listOf(AUTO, HW, SW)
    }
}

enum class VideoEnhancerPreset(
    val displayName: String,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val sharpness: Float,
    val warmth: Float
) {
    STANDARD("Standard", 0f, 1.0f, 1.0f, 0.1f, 0f),
    VIVID("Vivid HDR+", 0.05f, 1.24f, 1.38f, 0.45f, 0.04f),
    CINEMA("Cinema Warm", -0.02f, 1.18f, 1.14f, 0.25f, 0.22f),
    CRISP("Ultra Sharp", 0.04f, 1.28f, 1.15f, 0.75f, -0.04f),
    NIGHT("Night Comfort", -0.12f, 0.90f, 0.85f, 0f, 0.30f)
}

enum class VideoColorRange(val displayName: String) {
    AUTO("Auto"),
    FULL("Full (0-255)"),
    LIMITED("Limited (16-235)")
}

enum class VideoColorSpace(val displayName: String) {
    AUTO("Auto"),
    BT601("BT.601 (SD)"),
    BT709("BT.709 (HD)"),
    BT2020("BT.2020 (UHD / HDR)")
}

enum class StartupBehavior(val displayName: String, val subtitle: String) {
    SHOW_LIBRARY("Show Library", "Open your main media library immediately"),
    RESUME_LAST("Resume Last", "Automatically resume your last played video or track"),
    OPEN_FILE_DIALOG("Open File Dialog", "Launch system file picker right on startup")
}

enum class AudioOutputRoute(val displayName: String) {
    AUTO("Auto (System Default)"),
    SPEAKER("Device Speaker"),
    WIRED_HEADSET("Wired Headphones"),
    BLUETOOTH("Bluetooth Audio"),
    HDMI_USB_DAC("HDMI / USB DAC")
}

enum class QueueSourceType(val label: String) {
    ALL("All Library"),
    FOLDER("Folder Queue"),
    PLAYLIST("Playlist Queue"),
    NETWORK("Network Stream"),
    SINGLE("Single Item")
}

data class CodecSpec(
    val id: String,
    val name: String,
    val category: String,
    val mimeType: String
)

object CodecRegistry {
    val allCodecs: List<CodecSpec> = listOf(
        CodecSpec("av1", "AV1", "Video", "video/av01"),
        CodecSpec("vp9", "VP9", "Video", "video/x-vnd.on2.vp9"),
        CodecSpec("vp8", "VP8", "Video", "video/x-vnd.on2.vp8"),
        CodecSpec("theora", "Theora", "Video", "video/theora"),
        CodecSpec("mjpeg", "MJPEG", "Video", "video/x-motion-jpeg"),
        CodecSpec("prores_422", "ProRes 422", "Video", "video/prores"),
        CodecSpec("dnxhd_vc3", "DNxHD / VC-3", "Video", "video/dnxhd"),
        CodecSpec("mpeg2", "MPEG-2", "Video", "video/mpeg2"),
        CodecSpec("ffv1", "FFV1", "Video", "video/x-ffv1"),
        CodecSpec("h264_avc", "H.264 / AVC", "Video", "video/avc"),
        CodecSpec("h265_hevc", "H.265 / HEVC", "Video", "video/hevc"),
        CodecSpec("ac3", "AC-3", "Audio", "audio/ac3"),
        CodecSpec("eac3", "E-AC-3", "Audio", "audio/eac3"),
        CodecSpec("dts", "DTS", "Audio", "audio/vnd.dts"),
        CodecSpec("dts_hd", "DTS-HD", "Audio", "audio/vnd.dts.hd"),
        CodecSpec("vvc_h266", "VVC / H.266", "Video", "video/vvc"),
        CodecSpec("mpeg4_part2", "MPEG-4 Part 2", "Video", "video/mp4v-es"),
        CodecSpec("ms_mpeg4", "MS-MPEG4", "Video", "video/x-msmpeg"),
        CodecSpec("wmv", "WMV", "Video", "video/x-ms-wmv"),
        CodecSpec("h261", "H.261", "Video", "video/h261"),
        CodecSpec("h263", "H.263", "Video", "video/3gpp"),
        CodecSpec("vc1", "VC-1", "Video", "video/wvc1"),
        CodecSpec("rv10", "RealVideo RV10", "Video", "video/vnd.rn-realvideo"),
        CodecSpec("rv20", "RealVideo RV20", "Video", "video/vnd.rn-realvideo"),
        CodecSpec("rv30", "RealVideo RV30", "Video", "video/vnd.rn-realvideo"),
        CodecSpec("rv40", "RealVideo RV40", "Video", "video/vnd.rn-realvideo"),
        CodecSpec("rv60", "RealVideo RV60", "Video", "video/vnd.rn-realvideo"),
        CodecSpec("dirac", "Dirac", "Video", "video/dirac"),
        CodecSpec("opus", "Opus", "Audio", "audio/opus"),
        CodecSpec("vorbis", "Vorbis", "Audio", "audio/vorbis"),
        CodecSpec("flac", "FLAC", "Audio", "audio/flac"),
        CodecSpec("jpeg2000", "JPEG 2000", "Image / Video", "video/jp2"),
        CodecSpec("jpegls", "JPEG-LS", "Image / Video", "image/jls"),
        CodecSpec("webp", "WebP", "Image / Video", "image/webp"),
        CodecSpec("dolby_vision", "Dolby Vision (HDR)", "HDR / Video", "video/dolby-vision")
    )

    val defaultEnabledIds: Set<String> = allCodecs.map { it.id }.toSet()

    val defaultDecoderPriority: List<String> = listOf(
        "HW Engine",
        "SW Engine",
        "SW PRO Engine",
        "Vulkan Video",
        "OpenGL / Surface"
    )
}

@androidx.compose.runtime.Immutable
data class VideoEnhancerConfig(
    val isEnabled: Boolean = false,
    val preset: VideoEnhancerPreset = VideoEnhancerPreset.VIVID,
    val brightness: Float = 0.05f,   // -0.4f .. 0.4f
    val contrast: Float = 1.24f,     // 0.6f .. 1.8f
    val saturation: Float = 1.38f,   // 0.0f .. 2.2f
    val sharpness: Float = 0.45f,    // 0.0f .. 1.0f
    val warmth: Float = 0.04f,       // -0.4f .. 0.4f
    val zoomScale: Float = 1.0f,     // 0.5f .. 4.0f
    val scaleXFactor: Float = 1.0f,  // 0.5f .. 2.0f
    val scaleYFactor: Float = 1.0f,  // 0.5f .. 2.0f
    val panOffsetX: Float = 0f,      // px translation when zoomed
    val panOffsetY: Float = 0f,      // px translation when zoomed
    val isMirrored: Boolean = false,
    val rotationDegrees: Int = 0,    // 0, 90, 180, 270
    val hdrEnabled: Boolean = false,
    val dolbyVisionEnabled: Boolean = false,
    val colorRange: VideoColorRange = VideoColorRange.AUTO,
    val colorSpace: VideoColorSpace = VideoColorSpace.AUTO,
    val deinterlaceEnabled: Boolean = false,
    val denoiseLevel: Float = 0f,    // 0.0f .. 1.0f
    val debandEnabled: Boolean = false
)

enum class VoiceChangerPreset(
    val displayName: String,
    val pitchFactor: Float,
    val speedFactor: Float = 1.0f
) {
    NORMAL("Normal", 1.0f, 1.0f),
    CHIPMUNK("Chipmunk", 1.48f, 1.05f),
    DEEP("Deep", 0.72f, 0.98f),
    NIGHTCORE("Nightcore", 1.24f, 1.18f),
    HELIUM("Helium", 1.65f, 1.0f),
    RADIO("Radio", 1.02f, 1.0f),
    ROBOT("Robot", 0.92f, 1.0f)
}

enum class HeadphoneChannelEffect(val displayName: String) {
    NORMAL("Normal"),
    LEFT_ONLY("Left Only"),
    RIGHT_ONLY("Right Only"),
    SWAP_LR("Swap L/R"),
    AUTO_PAN_8D("8D Auto-Pan"),
    CROSSFEED("Crossfeed")
}

enum class VerticalSwipeAction(val displayName: String) {
    BRIGHTNESS("Brightness"),
    VOLUME("Volume"),
    SEEK("Seek"),
    OFF("Off")
}

enum class PlayerOrientationMode(val displayName: String) {
    AUTO_SENSOR("Auto Sensor"),
    FORCE_LANDSCAPE("Force Landscape"),
    FORCE_PORTRAIT("Force Portrait"),
    MATCH_VIDEO_ASPECT("Match Video Aspect")
}

enum class ResumePlaybackMode(val displayName: String) {
    ALWAYS_RESUME("Always Resume"),
    ALWAYS_START_OVER("Always Start Over"),
    ASK("Ask")
}

enum class AudioFocusBehavior(val displayName: String) {
    PAUSE("Pause"),
    DUCK("Duck (Lower Volume)")
}

@androidx.compose.runtime.Immutable
data class VideoBookmark(
    val id: String,
    val positionMs: Long,
    val label: String
)


@androidx.compose.runtime.Immutable
data class MediaItem(
    val id: String,
    val title: String,
    val fileName: String = "",
    val filePath: String = "",
    val folderName: String = "Internal Storage",
    val uri: String,
    val mediaType: MediaType = MediaType.VIDEO,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val dateModified: Long = System.currentTimeMillis(),
    val resolution: String = "",
    val format: String = "MP4",
    val mimeType: String = "video/mp4",
    val lastPositionMs: Long = 0L,
    val isFavorite: Boolean = false,
    val isWatched: Boolean = false,
    val isHidden: Boolean = false,
    val artist: String = "",
    val album: String = "",
    val artworkUri: String = ""
) {
    val progressPercent: Float
        get() = if (durationMs > 0) (lastPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

@androidx.compose.runtime.Immutable
data class SubtitleConfig(
    val delayMs: Long = 0L,
    val textSizeSp: Float = 18f,
    val textColorArgb: Long = 0xFFFFFFFF,
    val backgroundColorArgb: Long = 0xAA000000,
    val useDynamicTextColor: Boolean = false,
    val backgroundOpacity: Float = 0.67f,
    val outlineStrokeEnabled: Boolean = true,
    val verticalPositionOffsetDp: Float = 0f,
    val dialogueSyncEnabled: Boolean = false,
    val isEnabled: Boolean = false,
    val customSubtitleUri: String? = null,
    val selectedSubtitleTrackIndex: Int = -1,
    val encodingCharset: String = "Auto",
    val fontFallback: String = "System Sans"
)

@androidx.compose.runtime.Immutable
data class AudioTrackInfo(
    val id: String,
    val name: String,
    val language: String,
    val channels: String,
    val codec: String,
    val index: Int,
    val isSelected: Boolean,
    val trackId: Int = index,
    val groupIndex: Int = index,
    val trackIndexInGroup: Int = 0
)

@androidx.compose.runtime.Immutable
data class SubtitleTrackInfo(
    val id: String,
    val name: String,
    val language: String,
    val index: Int,
    val isSelected: Boolean,
    val isExternal: Boolean = false,
    val trackId: Int = index,
    val groupIndex: Int = index,
    val trackIndexInGroup: Int = 0
)
