package com.kclab.kcplayer.ui.components

import android.app.Application
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.kclab.kcplayer.R
import com.kclab.kcplayer.player.ZipMediaStreamServer
import com.kclab.kcplayer.ui.theme.AppIcons
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object ThumbnailLoader {
    @Volatile
    private var appContext: Application? = null

    fun bindApplication(app: Application) {
        appContext = app
        CoroutineScope(Dispatchers.IO).launch {
            ThumbnailDecodePool.cleanupStaleTempDir(app)
        }
    }

    fun trimMemoryCache() {
        val ctx = appContext ?: return
        runCatching {
            Coil.imageLoader(ctx).memoryCache?.clear()
        }
    }

    @OptIn(ExperimentalCoilApi::class)
    fun clearCache() {
        ThumbnailDecodePool.clearSessionFailures()
        val ctx = appContext ?: return
        runCatching {
            val loader = Coil.imageLoader(ctx)
            loader.memoryCache?.clear()
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { loader.diskCache?.clear() }
                ThumbnailDecodePool.clearPersistentCache(ctx)
                runCatching { File(ctx.cacheDir, "video_thumbs_v3").deleteRecursively() }
                runCatching { File(ctx.cacheDir, "coil_video_thumbs").deleteRecursively() }
            }
        }
    }
}

private const val THUMB_REQ_WIDTH = ThumbnailDecodePool.THUMB_WIDTH
private const val THUMB_REQ_HEIGHT = ThumbnailDecodePool.THUMB_HEIGHT
private val NON_PREVIEW_ARCHIVE_EXTS = setOf("rar", "7z")

private data class ResolvedArchiveTarget(
    val archivePath: String,
    val entryName: String? = null
)

private fun resolveArchiveTarget(uri: Uri, filePath: String): ResolvedArchiveTarget? {
    val uriStr = uri.toString()
    if (ZipMediaStreamServer.isZipMediaUri(uriStr)) {
        val parsed = ZipMediaStreamServer.parseZipMediaUri(uriStr)
        if (parsed != null) {
            return ResolvedArchiveTarget(archivePath = parsed.first, entryName = parsed.second)
        }
        val zipOnly = ZipMediaStreamServer.extractZipFilePath(uriStr)
        if (!zipOnly.isNullOrBlank()) {
            return ResolvedArchiveTarget(archivePath = zipOnly, entryName = null)
        }
    }
    if (filePath.contains("!/")) {
        val zipPart = filePath.substringBefore("!/").takeIf { it.isNotBlank() }
        val entryPart = filePath.substringAfter("!/").takeIf { it.isNotBlank() }
        if (zipPart != null) {
            return ResolvedArchiveTarget(archivePath = zipPart, entryName = entryPart)
        }
    }
    val ext = filePath.substringAfterLast('.', "").lowercase(Locale.US)
    if (ext == "zip" || ext in NON_PREVIEW_ARCHIVE_EXTS) {
        return ResolvedArchiveTarget(archivePath = filePath, entryName = null)
    }
    return null
}

private fun isRemoteHttpUri(uri: Uri): Boolean {
    val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
    return scheme == "http" || scheme == "https"
}

/**
 * Lightweight, scroll-safe thumbnail composable backed directly by the singleton Coil ImageLoader:
 * - Zero main-thread disk I/O; max 3 concurrent native decodes via [ThumbnailDecodePool].
 * - Stable cache keys independent of mutable playback timestamps (`lastModified`) so playing
 *   or updating a video never flickers, resets, or reloads its thumbnail.
 * - Shows KC Logo at 50% opacity underneath while loading or if a file has no decodable frame.
 */
@Composable
fun VideoThumbnail(
    uri: Uri,
    mediaId: Long,
    filePath: String = "",
    customThumbnailUri: String = "",
    lastModified: Long = 0L,
    fileSize: Long = 0L,
    isLocked: Boolean = false,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val effectiveLocked = isLocked || remember(mediaId) {
        mediaId > 0L && com.kclab.kcplayer.util.VideoLockManager.isVideoIdLockedFast(context, "local_video_$mediaId")
    }
    if (effectiveLocked) {
        LockedVideoThumbnailPlaceholder(modifier = modifier.fillMaxSize())
        return
    }

    val uriString = uri.toString()
    // IMPORTANT: Do NOT key on mutable `lastModified` (which updates during video playback) so thumbnails stay locked once loaded!
    val requestModel = remember(uriString, filePath, customThumbnailUri, fileSize) {
        val archiveTarget = if (customThumbnailUri.isBlank()) resolveArchiveTarget(uri, filePath) else null
        when {
            customThumbnailUri.isNotBlank() -> {
                val customKey = "custom_thumb:$customThumbnailUri"
                ImageRequest.Builder(context)
                    .data(Uri.parse(customThumbnailUri))
                    .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                    .crossfade(false)
                    .memoryCacheKey(customKey)
                    .diskCacheKey(customKey)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            archiveTarget != null -> {
                val ext = archiveTarget.archivePath.substringAfterLast('.', "").lowercase(Locale.US)
                if (ext == "zip") {
                    val zipModel = ZipThumb(
                        file = File(archiveTarget.archivePath),
                        entryName = archiveTarget.entryName
                    )
                    val cacheKey = ZipThumbKeyer.buildKey(zipModel)
                    ImageRequest.Builder(context)
                        .data(zipModel)
                        .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                        .crossfade(false)
                        .memoryCacheKey(cacheKey)
                        .diskCacheKey(cacheKey)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build()
                } else {
                    ImageRequest.Builder(context)
                        .data(R.drawable.ic_archive)
                        .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                        .crossfade(false)
                        .build()
                }
            }
            isRemoteHttpUri(uri) -> {
                val httpKey = "http_thumb:$uriString"
                ImageRequest.Builder(context)
                    .data(uri)
                    .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                    .videoFrameMillis(1000L)
                    .crossfade(false)
                    .memoryCacheKey(httpKey)
                    .diskCacheKey(httpKey)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            else -> {
                val model = VideoThumb(
                    uri = uri,
                    filePath = filePath,
                    fileSize = fileSize
                )
                val cacheKey = VideoThumbKeyer.buildKey(model)
                ImageRequest.Builder(context)
                    .data(model)
                    .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                    .crossfade(false)
                    .memoryCacheKey(cacheKey)
                    .diskCacheKey(cacheKey)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
        }
    }

    var isImageLoaded by remember(requestModel) { mutableStateOf(false) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        if (!isImageLoaded) {
            KCThumbnailLogoPlaceholder()
        }
        AsyncImage(
            model = requestModel,
            contentDescription = "Media Thumbnail",
            contentScale = contentScale,
            onSuccess = { isImageLoaded = true },
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Fixed-size archive thumbnail composable for Folder Grid / List cards representing `.zip`, `.rar`, or `.7z` files.
 * - Shows KC Logo at 50% opacity while loading.
 * - `.zip` tries first embedded image, then first embedded video frame (via custom random-access
 *   [ZipEntryMediaDataSource]), falling back cleanly to `R.drawable.ic_archive`.
 * - `.rar` / `.7z` shows `R.drawable.ic_archive` immediately without attempting extraction.
 */
@Composable
fun ZipArchiveThumbnail(
    archiveFilePath: String?,
    archiveName: String,
    modifier: Modifier = Modifier,
    sampleEntryName: String? = null
) {
    val context = LocalContext.current
    val requestModel = remember(archiveFilePath, archiveName, sampleEntryName) {
        val nameExt = archiveName.substringAfterLast('.', "").lowercase(Locale.US)
        val pathExt = archiveFilePath?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
        if ((nameExt == "zip" || pathExt == "zip") && !archiveFilePath.isNullOrBlank()) {
            val zipModel = ZipThumb(
                file = File(archiveFilePath),
                entryName = sampleEntryName,
                allowArchiveFallback = true
            )
            val cacheKey = ZipThumbKeyer.buildKey(zipModel)
            ImageRequest.Builder(context)
                .data(zipModel)
                .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                .crossfade(false)
                .error(R.drawable.ic_archive)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
        } else {
            ImageRequest.Builder(context)
                .data(R.drawable.ic_archive)
                .size(THUMB_REQ_WIDTH, THUMB_REQ_HEIGHT)
                .crossfade(false)
                .build()
        }
    }

    var isArchiveImageLoaded by remember(requestModel) { mutableStateOf(false) }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (!isArchiveImageLoaded) {
            KCThumbnailLogoPlaceholder(logoSizeDp = 24)
        }
        AsyncImage(
            model = requestModel,
            contentDescription = "Archive Thumbnail",
            contentScale = ContentScale.Crop,
            onSuccess = { isArchiveImageLoaded = true },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun KCThumbnailLogoPlaceholder(logoSizeDp: Int = 28) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(0.50f),
        contentAlignment = Alignment.Center
    ) {
        KCDynamicLogo(size = logoSizeDp.dp)
    }
}

@Composable
private fun LockedVideoThumbnailPlaceholder(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                listOf(Color(0xFF1A162B), Color(0xFF100E1C))
            )
        ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.LockFill,
            contentDescription = "Locked Video",
            tint = com.kclab.kcplayer.ui.theme.BrandOrange,
            modifier = Modifier.size(24.dp)
        )
    }
}
