package com.kclab.kcplayer

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.kclab.kcplayer.data.model.AccentColorOption
import com.kclab.kcplayer.data.model.GradientColorOption
import com.kclab.kcplayer.data.model.PlayerTheme
import com.kclab.kcplayer.data.model.ThemeMode
import com.kclab.kcplayer.downloader.DownloadForegroundService
import com.kclab.kcplayer.downloader.DownloadProgressHub
import com.kclab.kcplayer.downloader.ProAudioTrackOption
import com.kclab.kcplayer.downloader.ProChapterItem
import com.kclab.kcplayer.downloader.ProDownloadRequest
import com.kclab.kcplayer.downloader.ProMediaParser
import com.kclab.kcplayer.downloader.ProParsedMedia
import com.kclab.kcplayer.downloader.ProSubtitleOption
import com.kclab.kcplayer.downloader.ProVideoStreamOption
import com.kclab.kcplayer.downloader.YouTubeExtractorEngine
import com.kclab.kcplayer.ui.components.formatTime
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCPlayerTheme
import com.kclab.kcplayer.ui.theme.KCShapes
import com.kclab.kcplayer.ui.theme.KCTheme

/**
 * Lightweight transparent floating Share-to-Download overlay sheet.
 * Opens directly over YouTube / Instagram / Facebook / X / Browser without launching MainActivity.
 * Supports:
 * - Video Quality selection
 * - Audio Quality / Track selection (plus Audio-Only download mode)
 * - Subtitle Download toggle & language selection
 * - Chapters Download toggle
 * - Direct Play ("Play Now") in Full Video Player with "Download Later" option inside the player
 */
class ShareReceiverActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_DOWNLOADER_URL = "com.kclab.kcplayer.EXTRA_OPEN_DOWNLOADER_URL"
        const val EXTRA_DIRECT_PLAY_STREAM_URL = "com.kclab.kcplayer.EXTRA_DIRECT_PLAY_STREAM_URL"
        const val EXTRA_DIRECT_PLAY_ORIGINAL_URL = "com.kclab.kcplayer.EXTRA_DIRECT_PLAY_ORIGINAL_URL"
        const val EXTRA_DIRECT_PLAY_TITLE = "com.kclab.kcplayer.EXTRA_DIRECT_PLAY_TITLE"
        const val EXTRA_DIRECT_PLAY_THUMB = "com.kclab.kcplayer.EXTRA_DIRECT_PLAY_THUMB"
        const val EXTRA_DIRECT_PLAY_DURATION_MS = "com.kclab.kcplayer.EXTRA_DIRECT_PLAY_DURATION_MS"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val subjectHint = intent?.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
        val extractedUrl = YouTubeExtractorEngine.normalizeUrl(sharedText)

        if (extractedUrl.isBlank()) {
            Toast.makeText(this, "No valid media link shared", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        val prefs = getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        val themeMode = ThemeMode.fromKey(prefs.getString("themeMode", ThemeMode.SYSTEM.key))
        val accentOpt = runCatching {
            AccentColorOption.valueOf(
                prefs.getString("accentColor", AccentColorOption.BRAND_ORANGE.name) ?: AccentColorOption.BRAND_ORANGE.name
            )
        }.getOrDefault(AccentColorOption.BRAND_ORANGE)
        val gradientOpt = runCatching {
            GradientColorOption.valueOf(
                prefs.getString("gradientColor", GradientColorOption.OCEAN_CRIMSON.name) ?: GradientColorOption.OCEAN_CRIMSON.name
            )
        }.getOrDefault(GradientColorOption.OCEAN_CRIMSON)
        val customAccentHex = prefs.getLong("custom_accent_hex", 0xFF2563EBL)
        val appLanguage = prefs.getString("app_language", "System Default") ?: "System Default"
        val defaultQuality = prefs.getString("download_default_quality", "BEST_MP4") ?: "BEST_MP4"

        setContent {
            KCPlayerTheme(
                themeMode = themeMode,
                amoledBlack = themeMode == ThemeMode.DARK,
                accentColor = accentOpt,
                gradientColor = gradientOpt,
                customAccentHex = customAccentHex,
                forceBlackSystemBars = false,
                playerTheme = if (themeMode == ThemeMode.DARK) PlayerTheme.DARK else PlayerTheme.LIGHT,
                appLanguage = appLanguage
            ) {
                ShareDownloadOverlaySheet(
                    sharedUrl = extractedUrl,
                    titleHint = subjectHint,
                    defaultQualityPreset = defaultQuality,
                    onStartProDownload = { request, summaryLabel ->
                        val enqueuedId = DownloadForegroundService.enqueueProDownload(
                            context = this,
                            request = request
                        )
                        val msg = if (enqueuedId < 0L) {
                            "Already in downloads or completed"
                        } else {
                            "Downloading $summaryLabel in background..."
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                        closeCleanly()
                    },
                    onDirectPlay = { playableStreamUrl, title, thumbUrl, durationMs ->
                        val playIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_DIRECT_PLAY_ORIGINAL_URL, extractedUrl)
                            putExtra(EXTRA_DIRECT_PLAY_STREAM_URL, playableStreamUrl)
                            putExtra(EXTRA_DIRECT_PLAY_TITLE, title)
                            putExtra(EXTRA_DIRECT_PLAY_THUMB, thumbUrl)
                            putExtra(EXTRA_DIRECT_PLAY_DURATION_MS, durationMs)
                        }
                        startActivity(playIntent)
                        closeCleanly()
                    },
                    onOpenInKcPlayer = {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(EXTRA_OPEN_DOWNLOADER_URL, extractedUrl)
                        }
                        startActivity(openIntent)
                        closeCleanly()
                    },
                    onDismiss = { closeCleanly() }
                )
            }
        }
    }

    private fun closeCleanly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareDownloadOverlaySheet(
    sharedUrl: String,
    titleHint: String,
    defaultQualityPreset: String,
    onStartProDownload: (request: ProDownloadRequest, summaryLabel: String) -> Unit,
    onDirectPlay: (playableStreamUrl: String, title: String, thumbUrl: String, durationMs: Long) -> Unit,
    onOpenInKcPlayer: () -> Unit,
    onDismiss: () -> Unit
) {
    val kcColors = KCTheme.colors
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val screenHeight = configuration.screenHeightDp.dp

    var parsedMedia by remember { mutableStateOf<ProParsedMedia?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    // Download mode: false = Video + Audio, true = Audio Only
    var isAudioOnlyMode by remember { mutableStateOf(false) }
    var selectedVideoStream by remember { mutableStateOf<ProVideoStreamOption?>(null) }
    var selectedAudioTrack by remember { mutableStateOf<ProAudioTrackOption?>(null) }
    var selectedAudioQualityPreset by remember { mutableStateOf("320kbps MP3") }

    // Subtitles & Chapters options
    var downloadSubtitlesEnabled by remember { mutableStateOf(false) }
    var selectedSubtitle by remember { mutableStateOf<ProSubtitleOption?>(null) }
    var downloadChaptersEnabled by remember { mutableStateOf(true) }

    LaunchedEffect(sharedUrl) {
        isLoading = true
        val inspected = runCatching { ProMediaParser.inspectUrl(sharedUrl) }.getOrNull()
        if (inspected != null && (inspected.videoStreams.isNotEmpty() || inspected.audioTracks.isNotEmpty())) {
            parsedMedia = inspected
            val vList = inspected.videoStreams.filter { !it.isAudioOnly }
            selectedVideoStream = vList.firstOrNull { it.resolutionHeight == 1080 }
                ?: vList.firstOrNull { it.resolutionHeight == 720 }
                ?: vList.firstOrNull()
            selectedAudioTrack = inspected.audioTracks.maxByOrNull { it.bitrateKbps }
            selectedSubtitle = inspected.subtitles.firstOrNull()
            downloadSubtitlesEnabled = inspected.subtitles.isNotEmpty()
            downloadChaptersEnabled = inspected.chapters.isNotEmpty()
        } else {
            // Fallback to YouTubeExtractorEngine
            val fallback = YouTubeExtractorEngine.extractMetadata(sharedUrl)
            val mappedVideos = fallback.qualityOptions.filter { !it.isAudioOnly }.map { opt ->
                ProVideoStreamOption(
                    id = opt.id,
                    label = opt.label,
                    resolutionHeight = opt.resolutionHeight,
                    fps = opt.fps,
                    codec = opt.outputExt.uppercase(),
                    containerExt = opt.outputExt,
                    isProgressive = !opt.isVideoOnly,
                    isAudioOnly = false,
                    videoUrl = opt.videoUrl,
                    defaultAudioUrl = opt.audioUrl,
                    totalSizeBytes = opt.estimatedSizeBytes,
                    sizeText = opt.estimatedSizeText
                )
            }
            val mappedAudios = fallback.qualityOptions.filter { it.isAudioOnly }.mapIndexed { idx, opt ->
                ProAudioTrackOption(
                    id = opt.id,
                    label = opt.label,
                    language = "Original",
                    codec = opt.outputExt.uppercase(),
                    bitrateKbps = if (idx == 0) 192 else 128,
                    url = opt.videoUrl,
                    outputExt = opt.outputExt,
                    sizeBytes = opt.estimatedSizeBytes,
                    sizeText = opt.estimatedSizeText
                )
            }
            parsedMedia = ProParsedMedia(
                originalUrl = sharedUrl,
                title = fallback.title,
                uploader = fallback.uploader,
                thumbnailUrl = fallback.thumbnailUrl,
                durationSeconds = fallback.durationSeconds,
                videoStreams = mappedVideos,
                audioTracks = mappedAudios,
                needsWebViewFallback = fallback.needsWebViewFallback,
                errorMessage = fallback.errorMessage
            )
            selectedVideoStream = mappedVideos.firstOrNull()
            selectedAudioTrack = mappedAudios.firstOrNull()
        }
        isLoading = false
    }

    val containerAlignment = if (isLandscape) Alignment.CenterEnd else Alignment.Center
    val surfaceShape = if (isLandscape) {
        KCShapes.SideSheet
    } else {
        KCShapes.Dialog
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = containerAlignment
    ) {
        Surface(
            shape = surfaceShape,
            color = kcColors.card,
            shadowElevation = 24.dp,
            modifier = (if (isLandscape) {
                Modifier
                    .fillMaxWidth(0.50f)
                    .fillMaxHeight()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 20.dp)
                    .widthIn(max = 500.dp)
                    .heightIn(max = screenHeight * 0.84f)
            }).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(KCShapes.Circle)
                                .background(kcColors.accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = AppIcons.CloudDownload,
                                contentDescription = null,
                                tint = kcColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "KC Player Smart Download",
                                color = kcColors.text,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Video • Audio • Subtitles • Chapters • Direct Play",
                                color = kcColors.muted,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = onOpenInKcPlayer,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.OpenInFull,
                                contentDescription = "Open Full Downloader",
                                tint = kcColors.accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close",
                                tint = kcColors.muted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .background(kcColors.card2)
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = kcColors.accent,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = titleHint.ifBlank { "Analyzing shared link..." },
                                color = kcColors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Fetching video/audio quality, subtitles & chapters...",
                                color = kcColors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                } else {
                    val meta = parsedMedia
                    val displayTitle = meta?.title?.takeIf { it.isNotBlank() }
                        ?: titleHint.ifBlank { "Shared Media" }
                    val videoList = meta?.videoStreams?.filter { !it.isAudioOnly }.orEmpty()
                    val audioList = meta?.audioTracks.orEmpty()
                    val subtitleList = meta?.subtitles.orEmpty()
                    val chapterList = meta?.chapters.orEmpty()

                    // Media Preview Card + Quick Direct Play button
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .background(kcColors.card2)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 88.dp, height = 56.dp)
                                .clip(KCShapes.Thumbnail)
                                .background(kcColors.card)
                                .clickable {
                                    val directUrl = selectedVideoStream?.videoUrl?.takeIf { it.isNotBlank() }
                                        ?: videoList.firstOrNull { it.isProgressive }?.videoUrl
                                        ?: videoList.firstOrNull()?.videoUrl
                                        ?: sharedUrl
                                    onDirectPlay(
                                        directUrl,
                                        displayTitle,
                                        meta?.thumbnailUrl.orEmpty(),
                                        (meta?.durationSeconds ?: 0L) * 1000L
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            val thumbUrl = meta?.thumbnailUrl
                            if (!thumbUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = thumbUrl,
                                    contentDescription = displayTitle,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.65f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = AppIcons.PlayArrow,
                                    contentDescription = "Direct Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayTitle,
                                color = kcColors.text,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val subtitleInfo = listOfNotNull(
                                meta?.uploader?.takeIf { it.isNotBlank() },
                                meta?.durationSeconds?.takeIf { it > 0L }?.let { formatTime(it * 1000L) },
                                if (chapterList.isNotEmpty()) "${chapterList.size} Chapters" else null
                            ).joinToString(" • ").ifBlank { sharedUrl }
                            Text(
                                text = subtitleInfo,
                                color = kcColors.muted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Mode Switcher: Video vs Audio Only
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Pill)
                            .background(kcColors.card2)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(false to "Video + Audio", true to "Audio Only").forEach { (audioMode, label) ->
                            val selected = isAudioOnlyMode == audioMode
                            Surface(
                                shape = KCShapes.Pill,
                                color = if (selected) kcColors.accent else Color.Transparent,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(KCShapes.Pill)
                                    .clickable { isAudioOnlyMode = audioMode }
                            ) {
                                Text(
                                    text = label,
                                    color = if (selected) kcColors.onAccent else kcColors.text,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 1. Video Quality Section (shown when not in Audio-Only mode)
                    if (!isAudioOnlyMode) {
                        Text(
                            text = "Video Quality",
                            color = kcColors.muted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        if (videoList.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                videoList.forEach { opt ->
                                    val isSelected = selectedVideoStream?.id == opt.id
                                    val pillText = if (opt.sizeText.isNotBlank()) {
                                        "${opt.label} • ${opt.sizeText}"
                                    } else {
                                        opt.label
                                    }
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (isSelected) kcColors.accent else kcColors.card2,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .border(
                                                width = if (isSelected) 0.dp else 0.75.dp,
                                                color = if (isSelected) Color.Transparent else kcColors.border,
                                                shape = KCShapes.Pill
                                            )
                                            .clickable { selectedVideoStream = opt }
                                    ) {
                                        Text(
                                            text = pillText,
                                            color = if (isSelected) kcColors.onAccent else kcColors.text,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = meta?.errorMessage ?: "Direct stream link ready — tap Direct Play or Download.",
                                color = kcColors.muted,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // 2. Audio Quality Selection (Always available so user can set audio quality for video or audio-only)
                    Text(
                        text = if (isAudioOnlyMode) "Audio Format & Quality" else "Audio Quality / Track",
                        color = kcColors.muted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    val audioPresets = listOf("320kbps MP3", "256kbps M4A", "192kbps M4A", "128kbps AAC")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        if (audioList.isNotEmpty()) {
                            audioList.forEach { track ->
                                val isSelected = selectedAudioTrack?.id == track.id
                                val trackText = listOfNotNull(
                                    track.label.ifBlank { "${track.bitrateKbps}kbps" },
                                    track.sizeText.takeIf { it.isNotBlank() }
                                ).joinToString(" • ")
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (isSelected) kcColors.accent else kcColors.card2,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .border(
                                            width = if (isSelected) 0.dp else 0.75.dp,
                                            color = if (isSelected) Color.Transparent else kcColors.border,
                                            shape = KCShapes.Pill
                                        )
                                        .clickable { selectedAudioTrack = track }
                                ) {
                                    Text(
                                        text = trackText,
                                        color = if (isSelected) kcColors.onAccent else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        } else {
                            audioPresets.forEach { preset ->
                                val isSelected = selectedAudioQualityPreset == preset
                                Surface(
                                    shape = KCShapes.Pill,
                                    color = if (isSelected) kcColors.accent else kcColors.card2,
                                    modifier = Modifier
                                        .clip(KCShapes.Pill)
                                        .border(
                                            width = if (isSelected) 0.dp else 0.75.dp,
                                            color = if (isSelected) Color.Transparent else kcColors.border,
                                            shape = KCShapes.Pill
                                        )
                                        .clickable { selectedAudioQualityPreset = preset }
                                ) {
                                    Text(
                                        text = preset,
                                        color = if (isSelected) kcColors.onAccent else kcColors.text,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // 3. Subtitles & Chapters Download Controls
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(KCShapes.Card)
                            .background(kcColors.card2)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Subtitle Download Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.Subtitles,
                                    contentDescription = null,
                                    tint = kcColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Download Subtitles",
                                        color = kcColors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (subtitleList.isNotEmpty()) {
                                            "${subtitleList.size} tracks available (${selectedSubtitle?.languageName ?: "Auto"})"
                                        } else {
                                            "Auto-extract sidecar .SRT / .VTT if present"
                                        },
                                        color = kcColors.muted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Switch(
                                checked = downloadSubtitlesEnabled,
                                onCheckedChange = { downloadSubtitlesEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = kcColors.accent)
                            )
                        }

                        if (downloadSubtitlesEnabled && subtitleList.isNotEmpty()) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                subtitleList.take(8).forEach { sub ->
                                    val isSel = selectedSubtitle?.id == sub.id
                                    Surface(
                                        shape = KCShapes.Pill,
                                        color = if (isSel) kcColors.accent else kcColors.card,
                                        modifier = Modifier
                                            .clip(KCShapes.Pill)
                                            .clickable { selectedSubtitle = sub }
                                    ) {
                                        Text(
                                            text = sub.languageName.ifBlank { sub.languageTag },
                                            color = if (isSel) kcColors.onAccent else kcColors.text,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Chapters Download Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = AppIcons.BookmarkAdd,
                                    contentDescription = null,
                                    tint = kcColors.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Download Chapters",
                                        color = kcColors.text,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (chapterList.isNotEmpty()) {
                                            "${chapterList.size} chapters detected • Save timeline markers"
                                        } else {
                                            "Include chapter markers & timeline metadata"
                                        },
                                        color = kcColors.muted,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                            Switch(
                                checked = downloadChaptersEnabled,
                                onCheckedChange = { downloadChaptersEnabled = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = kcColors.accent)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Action Buttons Row: Direct Play ("Play Now") + Download
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val directUrl = if (isAudioOnlyMode) {
                                    selectedAudioTrack?.url?.takeIf { it.isNotBlank() } ?: sharedUrl
                                } else {
                                    selectedVideoStream?. takeIf { it.isProgressive }?.videoUrl
                                        ?: videoList.firstOrNull { it.isProgressive }?.videoUrl
                                        ?: selectedVideoStream?.videoUrl
                                        ?: sharedUrl
                                }
                                onDirectPlay(
                                    directUrl,
                                    displayTitle,
                                    meta?.thumbnailUrl.orEmpty(),
                                    (meta?.durationSeconds ?: 0L) * 1000L
                                )
                            },
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.PlayArrow,
                                contentDescription = null,
                                tint = kcColors.text,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Direct Play",
                                color = kcColors.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = {
                                val taskId = DownloadProgressHub.nextTaskId()
                                val chosenAudio = selectedAudioTrack
                                val chosenSub = if (downloadSubtitlesEnabled) selectedSubtitle else null
                                val chosenChapters: List<ProChapterItem> = if (downloadChaptersEnabled) chapterList else emptyList()

                                val req = if (isAudioOnlyMode) {
                                    val ext = chosenAudio?.outputExt ?: if (selectedAudioQualityPreset.contains("MP3")) "mp3" else "m4a"
                                    val label = chosenAudio?.label ?: selectedAudioQualityPreset
                                    ProDownloadRequest(
                                        taskId = taskId,
                                        sourcePageUrl = sharedUrl,
                                        title = displayTitle,
                                        thumbnailUrl = meta?.thumbnailUrl.orEmpty(),
                                        qualityLabel = label,
                                        codecLabel = ext.uppercase(),
                                        videoUrl = chosenAudio?.url ?: sharedUrl,
                                        audioUrl = chosenAudio?.url,
                                        audioLanguage = chosenAudio?.language ?: "Original",
                                        outputExt = ext,
                                        isAdaptiveVideo = false,
                                        isProgressive = true,
                                        isAudioOnly = true,
                                        estimatedTotalBytes = chosenAudio?.sizeBytes ?: 0L,
                                        subtitleUrl = chosenSub?.url,
                                        subtitleExt = chosenSub?.formatExt,
                                        chapters = chosenChapters
                                    )
                                } else {
                                    val vOpt = selectedVideoStream
                                    val ext = vOpt?.containerExt?.ifBlank { "mp4" } ?: "mp4"
                                    val label = vOpt?.label ?: defaultQualityPreset
                                    val allAudios = meta?.audioTracks.orEmpty()
                                    val compatibleAudio = if (vOpt != null) {
                                        ProMediaParser.resolveCompatibleAudioTrack(vOpt, chosenAudio, allAudios)
                                    } else chosenAudio
                                    val pairedAudioUrl = if (vOpt != null) {
                                        ProMediaParser.resolveCompatibleAudioUrl(vOpt, chosenAudio, allAudios)
                                    } else chosenAudio?.url
                                    val estTotal = if (vOpt != null && !vOpt.isProgressive && compatibleAudio != null && compatibleAudio.sizeBytes > 0L) {
                                        vOpt.videoSizeBytes + compatibleAudio.sizeBytes
                                    } else {
                                        vOpt?.totalSizeBytes ?: 0L
                                    }
                                    ProDownloadRequest(
                                        taskId = taskId,
                                        sourcePageUrl = sharedUrl,
                                        title = displayTitle,
                                        thumbnailUrl = meta?.thumbnailUrl.orEmpty(),
                                        qualityLabel = label,
                                        codecLabel = vOpt?.codec ?: ext.uppercase(),
                                        fps = vOpt?.fps ?: 30,
                                        resolutionHeight = vOpt?.resolutionHeight ?: 0,
                                        videoUrl = vOpt?.videoUrl ?: sharedUrl,
                                        audioUrl = pairedAudioUrl,
                                        audioLanguage = compatibleAudio?.language ?: chosenAudio?.language ?: "Original",
                                        outputExt = ext,
                                        isAdaptiveVideo = vOpt != null && !vOpt.isProgressive && !vOpt.isHls,
                                        isProgressive = vOpt?.isProgressive ?: true,
                                        isHls = vOpt?.isHls == true,
                                        isAudioOnly = false,
                                        estimatedTotalBytes = estTotal,
                                        subtitleUrl = chosenSub?.url,
                                        subtitleExt = chosenSub?.formatExt,
                                        chapters = chosenChapters
                                    )
                                }
                                onStartProDownload(req, req.qualityLabel)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = kcColors.accent,
                                contentColor = kcColors.onAccent
                            ),
                            shape = KCShapes.Pill,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.Download,
                                contentDescription = null,
                                tint = kcColors.onAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Download",
                                color = kcColors.onAccent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
