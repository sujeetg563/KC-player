package com.kclab.kcplayer

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.data.model.PlaybackEngineMode
import com.kclab.kcplayer.data.model.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal fun KCPlayerViewModel.inspectProDownloadUrlImpl(rawUrl: String) {
    val clean = rawUrl.trim()
    if (clean.isBlank()) {
        clearProParsedMedia()
        return
    }
    inspectProUrlJob?.cancel()
    _uiState.value = _uiState.value.copy(isInspectingProUrl = true, proParsedMedia = null)
    inspectProUrlJob = viewModelScope.launch {
        val cloudHeaders = com.kclab.kcplayer.util.CloudAndBackupManager.resolveHeadersForUrl(app, clean)
        val parsed = com.kclab.kcplayer.downloader.ProMediaParser.inspectUrl(clean, cloudHeaders)
        _uiState.value = _uiState.value.copy(
            proParsedMedia = parsed,
            isInspectingProUrl = false
        )
    }
}

internal fun KCPlayerViewModel.enqueueProSingleDownloadImpl(
    parsed: com.kclab.kcplayer.downloader.ProParsedMedia,
    selectedVideo: com.kclab.kcplayer.downloader.ProVideoStreamOption?,
    selectedAudio: com.kclab.kcplayer.downloader.ProAudioTrackOption?,
    audioOnlyMode: Boolean,
    selectedSubtitle: com.kclab.kcplayer.downloader.ProSubtitleOption?,
    embedChapters: Boolean
) {
    val taskId = com.kclab.kcplayer.downloader.DownloadProgressHub.nextTaskId()
    val req = if (audioOnlyMode || selectedVideo == null) {
        val aud = selectedAudio ?: parsed.audioTracks.firstOrNull() ?: return
        val dedupKey = com.kclab.kcplayer.downloader.ProMediaParser.buildDownloadDedupKey(
            sourcePageUrl = parsed.originalUrl,
            isAudioOnly = true,
            resolutionHeight = 0,
            qualityLabel = aud.label,
            outputExt = aud.outputExt
        )
        com.kclab.kcplayer.downloader.ProDownloadRequest(
            taskId = taskId,
            sourcePageUrl = parsed.originalUrl,
            title = parsed.title,
            thumbnailUrl = parsed.thumbnailUrl,
            qualityLabel = aud.label,
            codecLabel = aud.codec,
            videoUrl = aud.url,
            audioLanguage = aud.language,
            outputExt = aud.outputExt,
            isAdaptiveVideo = false,
            isProgressive = true,
            isAudioOnly = true,
            estimatedTotalBytes = aud.sizeBytes,
            chapters = if (embedChapters) parsed.chapters else emptyList(),
            dedupKey = dedupKey
        )
    } else {
        val compatibleAudioTrack = com.kclab.kcplayer.downloader.ProMediaParser.resolveCompatibleAudioTrack(
            video = selectedVideo,
            requestedAudio = selectedAudio,
            allAudioTracks = parsed.audioTracks
        )
        val pairedAudio = com.kclab.kcplayer.downloader.ProMediaParser.resolveCompatibleAudioUrl(
            video = selectedVideo,
            requestedAudio = selectedAudio,
            allAudioTracks = parsed.audioTracks
        )
        val estTotal = if (!selectedVideo.isProgressive && compatibleAudioTrack != null && compatibleAudioTrack.sizeBytes > 0L) {
            selectedVideo.videoSizeBytes + compatibleAudioTrack.sizeBytes
        } else {
            selectedVideo.totalSizeBytes
        }
        val dedupKey = com.kclab.kcplayer.downloader.ProMediaParser.buildDownloadDedupKey(
            sourcePageUrl = parsed.originalUrl,
            isAudioOnly = false,
            resolutionHeight = selectedVideo.resolutionHeight,
            qualityLabel = selectedVideo.label,
            outputExt = selectedVideo.containerExt
        )
        com.kclab.kcplayer.downloader.ProDownloadRequest(
            taskId = taskId,
            sourcePageUrl = parsed.originalUrl,
            title = parsed.title,
            thumbnailUrl = parsed.thumbnailUrl,
            qualityLabel = selectedVideo.label,
            codecLabel = selectedVideo.codec,
            fps = selectedVideo.fps,
            resolutionHeight = selectedVideo.resolutionHeight,
            videoUrl = selectedVideo.videoUrl,
            audioUrl = pairedAudio,
            audioLanguage = compatibleAudioTrack?.language ?: selectedAudio?.language ?: "Original",
            outputExt = selectedVideo.containerExt,
            isAdaptiveVideo = !selectedVideo.isProgressive && !selectedVideo.isHls,
            isProgressive = selectedVideo.isProgressive,
            isHls = selectedVideo.isHls,
            isAudioOnly = false,
            estimatedTotalBytes = estTotal,
            subtitleUrl = selectedSubtitle?.url,
            subtitleExt = selectedSubtitle?.formatExt,
            chapters = if (embedChapters) parsed.chapters else emptyList(),
            dedupKey = dedupKey
        )
    }
    val enqueuedId = com.kclab.kcplayer.downloader.DownloadForegroundService.enqueueProDownload(app, req)
    val msg = if (enqueuedId < 0L) {
        "'${parsed.title}' is already queued or downloaded"
    } else {
        "Added '${parsed.title}' to download queue"
    }
    android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_SHORT).show()
}

internal fun KCPlayerViewModel.enqueueProPlaylistDownloadsImpl(
    playlistName: String,
    entries: List<com.kclab.kcplayer.downloader.ProPlaylistEntry>,
    audioOnlyMode: Boolean,
    preferredAudioLang: String,
    maxResolutionHeight: Int,
    qualityLabel: String,
    preferredAudioExt: String
) {
    if (entries.isEmpty()) return
    val effectiveQualityLabel = qualityLabel.ifBlank {
        if (audioOnlyMode) {
            if (preferredAudioExt.isNotBlank()) "Audio Only ${preferredAudioExt.uppercase()}" else "Best Audio"
        } else if (maxResolutionHeight > 0) {
            "${maxResolutionHeight}p"
        } else {
            "Best Available"
        }
    }
    val effectiveOutExt = if (audioOnlyMode) preferredAudioExt.ifBlank { "m4a" } else "mp4"

    var addedCount = 0
    var skippedCount = 0
    val batchSeenKeys = mutableSetOf<String>()

    entries.forEach { entry ->
        val dedupKey = com.kclab.kcplayer.downloader.ProMediaParser.buildDownloadDedupKey(
            sourcePageUrl = entry.url,
            isAudioOnly = audioOnlyMode,
            resolutionHeight = maxResolutionHeight,
            qualityLabel = effectiveQualityLabel,
            outputExt = effectiveOutExt
        )
        if (dedupKey.isNotBlank() && !batchSeenKeys.add(dedupKey)) {
            skippedCount++
            return@forEach
        }
        val taskId = com.kclab.kcplayer.downloader.DownloadProgressHub.nextTaskId()
        val req = com.kclab.kcplayer.downloader.ProDownloadRequest(
            taskId = taskId,
            sourcePageUrl = entry.url,
            title = entry.title,
            thumbnailUrl = entry.thumbnailUrl,
            qualityLabel = effectiveQualityLabel,
            resolutionHeight = if (audioOnlyMode) 0 else maxResolutionHeight,
            audioLanguage = preferredAudioLang,
            outputExt = effectiveOutExt,
            isAudioOnly = audioOnlyMode,
            playlistFolderName = playlistName,
            dedupKey = dedupKey
        )
        val id = com.kclab.kcplayer.downloader.DownloadForegroundService.enqueueProDownload(app, req)
        if (id >= 0L) addedCount++ else skippedCount++
    }

    val folderRoot = if (audioOnlyMode) "Music/KC Player" else "Movies/KC Player"
    val safeFolder = com.kclab.kcplayer.downloader.ProMediaParser.sanitizeFileName(playlistName, 32, "Playlist")
    val msg = when {
        addedCount == 0 -> "All selected items are already queued or downloaded"
        skippedCount > 0 -> "Queued $addedCount items ($skippedCount duplicates skipped) • $effectiveQualityLabel"
        else -> "Queued $addedCount items ($effectiveQualityLabel) into $folderRoot/$safeFolder"
    }
    android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_LONG).show()
}

internal fun KCPlayerViewModel.sendCloudItemToDownloadQueueImpl(item: MediaItem) {
    val taskId = com.kclab.kcplayer.downloader.DownloadProgressHub.nextTaskId()
    val isAudio = item.mediaType == MediaType.AUDIO
    val ext = item.fileName.substringAfterLast('.', "").ifBlank { if (isAudio) "m4a" else "mp4" }
    val dedupKey = com.kclab.kcplayer.downloader.ProMediaParser.buildDownloadDedupKey(
        sourcePageUrl = item.uri,
        isAudioOnly = isAudio,
        resolutionHeight = 0,
        qualityLabel = item.format.ifBlank { ext.uppercase() },
        outputExt = ext
    )
    val req = com.kclab.kcplayer.downloader.ProDownloadRequest(
        taskId = taskId,
        sourcePageUrl = item.uri,
        title = item.title,
        thumbnailUrl = item.artworkUri,
        qualityLabel = item.format.ifBlank { ext.uppercase() },
        codecLabel = ext.uppercase(),
        videoUrl = item.uri,
        outputExt = ext,
        isAdaptiveVideo = false,
        isProgressive = true,
        isAudioOnly = isAudio,
        estimatedTotalBytes = item.sizeBytes,
        dedupKey = dedupKey
    )
    val enqueuedId = com.kclab.kcplayer.downloader.DownloadForegroundService.enqueueProDownload(app, req)
    val msg = if (enqueuedId < 0L) {
        "'${item.title}' is already queued or downloaded"
    } else {
        "Added '${item.title}' to download queue"
    }
    android.widget.Toast.makeText(app, msg, android.widget.Toast.LENGTH_SHORT).show()
}

internal fun KCPlayerViewModel.completeVideoLockActionImpl(
    newPasswordIfConfigured: String,
    expiryDurationMs: Long,
    maxPlays: Int
) {
    val target = _uiState.value.pendingVideoLockTarget ?: return
    val action = _uiState.value.pendingVideoLockAction
    if (newPasswordIfConfigured.isNotBlank()) {
        com.kclab.kcplayer.util.VideoLockManager.setPassword(app, newPasswordIfConfigured)
        if (_uiState.value.privateVaultPin.isBlank()) {
            _uiState.value = _uiState.value.copy(
                privateVaultPin = com.kclab.kcplayer.util.VaultPinSecurity.UI_SENTINEL_CONFIGURED
            )
        }
    }
    when (action) {
        "LOCK" -> {
            com.kclab.kcplayer.ui.components.ThumbnailLoader.clearCache()
            viewModelScope.launch(Dispatchers.IO) {
                com.kclab.kcplayer.util.VideoLockManager.lockVideo(
                    context = app,
                    video = target,
                    expiryDurationMs = expiryDurationMs,
                    maxPlays = maxPlays
                )
                val updated = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(app)
                _uiState.value = _uiState.value.copy(
                    lockedVideoIds = updated,
                    pendingVideoLockTarget = null,
                    pendingVideoLockAction = ""
                )
            }
            android.widget.Toast.makeText(
                app,
                "'${target.title}' is now Password Protected & Encrypted",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        "UNLOCK" -> {
            viewModelScope.launch(Dispatchers.IO) {
                com.kclab.kcplayer.util.VideoLockManager.unlockVideo(app, target)
                val updated = com.kclab.kcplayer.util.VideoLockManager.getLockedVideoIds(app)
                _uiState.value = _uiState.value.copy(
                    lockedVideoIds = updated,
                    pendingVideoLockTarget = null,
                    pendingVideoLockAction = ""
                )
            }
            android.widget.Toast.makeText(
                app,
                "'${target.title}' decrypted & unlocked",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        "MAKE_PRIVATE" -> {
            val batch = pendingPrivateVaultBatch.ifEmpty { listOf(target) }
            pendingPrivateVaultBatch = emptyList()
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = null,
                pendingVideoLockAction = ""
            )
            viewModelScope.launch(Dispatchers.IO) {
                batch.forEach { item ->
                    mediaRepository.hideVideo(item.id)
                }
            }
            android.widget.Toast.makeText(
                app,
                if (batch.size > 1) "${batch.size} videos encrypted & moved to Private Vault"
                else "'${target.title}' encrypted & moved to Private Vault",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        "REMOVE_PRIVATE" -> {
            val batch = pendingPrivateVaultBatch.ifEmpty { listOf(target) }
            pendingPrivateVaultBatch = emptyList()
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = null,
                pendingVideoLockAction = ""
            )
            viewModelScope.launch(Dispatchers.IO) {
                batch.forEach { item ->
                    mediaRepository.unhideVideo(item.id)
                }
            }
            android.widget.Toast.makeText(
                app,
                "'${target.title}' decrypted & restored from Private Vault",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
        "PLAY" -> {
            val playTarget = pendingLockedPlayVideo ?: target
            val playList = pendingLockedPlayList.ifEmpty { listOf(playTarget) }
            val res = pendingLockedResume
            val startPos = pendingLockedCustomStartPos
            val srcType = pendingLockedSourceType
            val srcLabel = pendingLockedSourceLabel
            pendingLockedPlayVideo = null
            pendingLockedPlayList = emptyList()
            _uiState.value = _uiState.value.copy(
                pendingVideoLockTarget = null,
                pendingVideoLockAction = ""
            )
            authenticatedVideoIdForPlay = playTarget.id
            playVideoInList(
                clickedVideo = playTarget,
                videoList = playList,
                resume = res,
                customStartPositionMs = startPos,
                sourceType = srcType,
                sourceLabel = srcLabel
            )
        }
    }
}

internal fun KCPlayerViewModel.addOrUpdateCloudAccountImpl(
    account: com.kclab.kcplayer.util.CloudAccountConfig,
    onResult: (Boolean, String) -> Unit
) {
    viewModelScope.launch {
        _uiState.value = _uiState.value.copy(isSyncingCloud = true, cloudSyncStatus = "Connecting to ${account.name}...")
        val testRes = com.kclab.kcplayer.util.CloudAndBackupManager.testAndIndexAccount(account)
        val current = _uiState.value.cloudAccounts.filterNot { it.id == account.id }.toMutableList()
        if (testRes.isSuccess) {
            val indexed = testRes.getOrDefault(emptyList())
            val updatedAcc = account.copy(
                lastSyncedAtMs = System.currentTimeMillis(),
                indexedVideoCount = indexed.count { it.mediaType == MediaType.VIDEO },
                indexedAudioCount = indexed.count { it.mediaType == MediaType.AUDIO }
            )
            current.add(0, updatedAcc)
            com.kclab.kcplayer.util.CloudAndBackupManager.saveAccounts(app, current)
            val otherMedia = _cloudMediaItems.value.filterNot { it.id.startsWith("cloud_${account.id}_") }
            val mergedMedia = otherMedia + indexed
            com.kclab.kcplayer.util.CloudAndBackupManager.saveCachedCloudMedia(app, mergedMedia)
            _cloudMediaItems.value = mergedMedia
            _uiState.value = _uiState.value.copy(
                cloudAccounts = current,
                isSyncingCloud = false,
                cloudSyncStatus = "Connected • Indexed ${indexed.size} media files"
            )
            onResult(true, "Connected! Indexed ${indexed.size} media files")
        } else {
            val err = testRes.exceptionOrNull()?.message ?: "Connection failed"
            _uiState.value = _uiState.value.copy(isSyncingCloud = false, cloudSyncStatus = err)
            onResult(false, err)
        }
    }
}

internal fun KCPlayerViewModel.removeCloudAccountImpl(accountId: String) {
    val remainingAccounts = _uiState.value.cloudAccounts.filterNot { it.id == accountId }
    val remainingMedia = _cloudMediaItems.value.filterNot { it.id.startsWith("cloud_${accountId}_") }
    com.kclab.kcplayer.util.CloudAndBackupManager.saveAccounts(app, remainingAccounts)
    com.kclab.kcplayer.util.CloudAndBackupManager.saveCachedCloudMedia(app, remainingMedia)
    _cloudMediaItems.value = remainingMedia
    _uiState.value = _uiState.value.copy(cloudAccounts = remainingAccounts)
}

internal fun KCPlayerViewModel.syncAllCloudAccountsNowImpl() {
    viewModelScope.launch {
        _uiState.value = _uiState.value.copy(isSyncingCloud = true, cloudSyncStatus = "Indexing cloud libraries...")
        val res = com.kclab.kcplayer.util.CloudAndBackupManager.syncAllCloudAccounts(app)
        res.onSuccess { (accounts, media) ->
            _cloudMediaItems.value = media
            _uiState.value = _uiState.value.copy(
                cloudAccounts = accounts,
                isSyncingCloud = false,
                cloudSyncStatus = "Synced ${media.size} remote files across ${accounts.size} account(s)"
            )
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(
                isSyncingCloud = false,
                cloudSyncStatus = err.message ?: "Cloud sync failed"
            )
        }
    }
}

internal fun KCPlayerViewModel.performCloudSettingsBackupImpl(
    account: com.kclab.kcplayer.util.CloudAccountConfig,
    onDone: (Boolean, String) -> Unit
) {
    viewModelScope.launch {
        _uiState.value = _uiState.value.copy(isCloudBackupRunning = true)
        val res = com.kclab.kcplayer.util.CloudAndBackupManager.uploadSettingsCloudBackup(app, account)
        res.onSuccess { ts ->
            _uiState.value = _uiState.value.copy(isCloudBackupRunning = false, lastCloudBackupMs = ts)
            onDone(true, "Settings backed up to ${account.name}")
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(isCloudBackupRunning = false)
            onDone(false, err.message ?: "Cloud backup failed")
        }
    }
}

internal fun KCPlayerViewModel.performCloudSettingsRestoreImpl(
    account: com.kclab.kcplayer.util.CloudAccountConfig,
    onDone: (Boolean, String) -> Unit
) {
    viewModelScope.launch {
        _uiState.value = _uiState.value.copy(isCloudBackupRunning = true)
        val res = com.kclab.kcplayer.util.CloudAndBackupManager.downloadAndRestoreCloudBackup(app, account)
        res.onSuccess { count ->
            refreshUiFromRestoredPrefsImpl()
            _uiState.value = _uiState.value.copy(isCloudBackupRunning = false)
            onDone(true, "Restored $count settings from ${account.name}")
        }.onFailure { err ->
            _uiState.value = _uiState.value.copy(isCloudBackupRunning = false)
            onDone(false, err.message ?: "Cloud restore failed")
        }
    }
}

internal fun KCPlayerViewModel.exportSettingsBackupToUriImpl(uri: Uri, onDone: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        val res = runCatching {
            val json = com.kclab.kcplayer.util.CloudAndBackupManager.buildSettingsBackupJson(app)
            app.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(json.toByteArray(Charsets.UTF_8))
            } ?: throw IllegalStateException("Cannot write backup file")
        }
        kotlinx.coroutines.withContext(Dispatchers.Main) {
            if (res.isSuccess) onDone(true, "Exported KC Player settings backup (.json)")
            else onDone(false, res.exceptionOrNull()?.message ?: "Export failed")
        }
    }
}

internal fun KCPlayerViewModel.importSettingsBackupFromUriImpl(uri: Uri, onDone: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
        val res = runCatching {
            val raw = app.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                ?: throw IllegalStateException("Cannot read backup file")
            com.kclab.kcplayer.util.CloudAndBackupManager.restoreSettingsFromJson(app, raw).getOrThrow()
        }
        kotlinx.coroutines.withContext(Dispatchers.Main) {
            if (res.isSuccess) {
                refreshUiFromRestoredPrefsImpl()
                onDone(true, "Restored ${res.getOrDefault(0)} settings from JSON backup")
            } else {
                onDone(false, res.exceptionOrNull()?.message ?: "Restore failed")
            }
        }
    }
}

internal fun KCPlayerViewModel.refreshUiFromRestoredPrefsImpl() {
    val prefs = app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
    val themeMode = ThemeMode.fromKey(prefs.getString("themeMode", ThemeMode.LIGHT.key))
    val engineMode = PlaybackEngineMode.fromSavedKey(prefs.getString("default_engine_mode", PlaybackEngineMode.AUTO.name))
    val restoredShortcuts = prefs.getString("video_player_shortcut_order", null)
        ?.split(",")
        ?.filter { it.isNotBlank() }
        ?.takeIf { it.isNotEmpty() }
        ?: _uiState.value.videoPlayerShortcutOrder
    val restoredAudioLang = prefs.getString("preferred_audio_language", "Auto") ?: "Auto"
    val restoredSubLang = prefs.getString("preferred_subtitle_language", "Auto") ?: "Auto"
    val restoredAutoPauseUnplug = prefs.getBoolean("auto_pause_headphone_unplug", true)
    val restoredAudioFocus = runCatching {
        com.kclab.kcplayer.data.model.AudioFocusBehavior.valueOf(
            prefs.getString("audio_focus_behavior", "PAUSE") ?: "PAUSE"
        )
    }.getOrDefault(com.kclab.kcplayer.data.model.AudioFocusBehavior.PAUSE)
    val restoredMaxBoost = prefs.getInt("max_volume_boost_percent", 200).coerceIn(100, 200)
    _uiState.value = _uiState.value.copy(
        themeMode = themeMode,
        defaultEngineMode = engineMode,
        isAdvancedSettingsMode = prefs.getBoolean("is_advanced_settings_mode", _uiState.value.isAdvancedSettingsMode),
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
        doubleTapSeekSeconds = prefs.getInt("double_tap_seek_seconds", 10),
        longPressSpeed = prefs.getFloat("long_press_speed", 2.0f).coerceIn(1.25f, 4.0f),
        videoPlayerShortcutOrder = restoredShortcuts,
        preferredAudioLanguage = restoredAudioLang,
        preferredSubtitleLanguage = restoredSubLang,
        osdShowClock = prefs.getBoolean("osd_show_clock", true),
        osdShowBattery = prefs.getBoolean("osd_show_battery", true),
        osdShowDecoderBadge = prefs.getBoolean("osd_show_decoder_badge", false),
        autoPauseOnHeadphoneUnplug = restoredAutoPauseUnplug,
        audioFocusBehavior = restoredAudioFocus,
        maxVolumeBoostPercent = restoredMaxBoost,
        playerOrientationMode = runCatching {
            com.kclab.kcplayer.data.model.PlayerOrientationMode.valueOf(
                prefs.getString("player_orientation_mode", "AUTO_SENSOR") ?: "AUTO_SENSOR"
            )
        }.getOrDefault(com.kclab.kcplayer.data.model.PlayerOrientationMode.AUTO_SENSOR),
        defaultResumeMode = runCatching {
            com.kclab.kcplayer.data.model.ResumePlaybackMode.valueOf(
                prefs.getString("default_resume_mode", "ALWAYS_RESUME") ?: "ALWAYS_RESUME"
            )
        }.getOrDefault(com.kclab.kcplayer.data.model.ResumePlaybackMode.ALWAYS_RESUME),
        folderFilterMode = prefs.getString("folder_filter_mode", "BLACKLIST") ?: "BLACKLIST",
        whitelistedVideoFolders = prefs.getStringSet("whitelisted_video_folders", emptySet()) ?: emptySet(),
        excludedVideoFolders = prefs.getStringSet("excluded_video_folders", emptySet()) ?: emptySet(),
        autoHideShortClipsUnder10s = prefs.getBoolean("auto_hide_short_clips_10s", false),
        autoHideSmallClipsUnder5Mb = prefs.getBoolean("auto_hide_small_clips_5mb", false),
        downloadMaxConcurrent = prefs.getInt("download_max_concurrent", 3).coerceIn(1, 5),
        downloadSpeedLimitMb = prefs.getFloat("download_speed_limit_mb", 0f).coerceAtLeast(0f),
        downloadCheckStorage = prefs.getBoolean("download_check_storage", true),
        downloadWifiOnly = prefs.getBoolean("download_wifi_only", false),
        downloadPath = prefs.getString("download_path", "") ?: "",
        cloudAccounts = com.kclab.kcplayer.util.CloudAndBackupManager.loadAccounts(app),
        videoChapters = loadChaptersFromPrefs(prefs)
    )
    playbackManager.setEngineMode(engineMode, reloadIfPlaying = false)
    playbackManager.applyTrackLanguagePreferences(restoredAudioLang, restoredSubLang)
    playbackManager.setAutoPauseOnHeadphoneUnplug(restoredAutoPauseUnplug)
    playbackManager.setAudioFocusBehavior(restoredAudioFocus)
    playbackManager.setMaxVolumeBoostPercent(restoredMaxBoost)
    playbackManager.setSubtitleTextSize(prefs.getFloat("subtitle_text_size_sp", 18f).coerceIn(12f, 36f))
    playbackManager.setSubtitleTextColor(prefs.getLong("subtitle_text_color_argb", 0xFFFFFFFFL))
    playbackManager.setSubtitleBackgroundOpacity(prefs.getFloat("subtitle_bg_opacity", 0.67f).coerceIn(0f, 1f))
    playbackManager.setSubtitleOutlineStroke(prefs.getBoolean("subtitle_outline_stroke", true))
    playbackManager.setSubtitleVerticalOffsetDp(prefs.getFloat("subtitle_vertical_offset_dp", 0f).coerceIn(-24f, 140f))
    viewModelScope.launch(Dispatchers.IO) {
        runCatching { com.kclab.kcplayer.util.PlayerDataStore.saveShortcutOrder(app, restoredShortcuts) }
    }
}
