package com.kclab.kcplayer.util

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.kclab.kcplayer.data.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

data class FileHashResult(
    val fileName: String,
    val sizeBytes: Long,
    val md5: String,
    val sha256: String
)

object FileToolsHelper {

    suspend fun computeFileHashes(
        context: Context,
        uriString: String,
        filePath: String,
        displayName: String
    ): Result<FileHashResult> = withContext(Dispatchers.IO) {
        runCatching {
            val md5Digest = MessageDigest.getInstance("MD5")
            val shaDigest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val buffer = ByteArray(64 * 1024)

            val directFile = filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
            val input = when {
                directFile != null -> FileInputStream(directFile)
                uriString.isNotBlank() -> context.contentResolver.openInputStream(Uri.parse(uriString))
                else -> null
            } ?: throw IllegalStateException("Cannot open file stream for hashing")

            input.use { stream ->
                while (true) {
                    val read = stream.read(buffer)
                    if (read <= 0) break
                    totalBytes += read
                    md5Digest.update(buffer, 0, read)
                    shaDigest.update(buffer, 0, read)
                }
            }

            FileHashResult(
                fileName = displayName.ifBlank { directFile?.name ?: "file" },
                sizeBytes = totalBytes,
                md5 = md5Digest.digest().joinToString("") { "%02x".format(it) },
                sha256 = shaDigest.digest().joinToString("") { "%02x".format(it) }
            )
        }
    }

    fun exportPlaylistM3u(playlistName: String, items: List<MediaItem>): String = buildString {
        appendLine("#EXTM3U")
        appendLine("#PLAYLIST:$playlistName")
        items.forEach { item ->
            val sec = (item.durationMs / 1000L).coerceAtLeast(0L)
            val artistPrefix = if (item.artist.isNotBlank()) "${item.artist} - " else ""
            appendLine("#EXTINF:$sec,$artistPrefix${item.title}")
            appendLine(item.filePath.ifBlank { item.uri })
        }
    }

    fun exportPlaylistPls(items: List<MediaItem>): String = buildString {
        appendLine("[playlist]")
        items.forEachIndexed { idx, item ->
            val num = idx + 1
            appendLine("File$num=${item.filePath.ifBlank { item.uri }}")
            appendLine("Title$num=${item.title}")
            appendLine("Length$num=${(item.durationMs / 1000L).coerceAtLeast(-1L)}")
        }
        appendLine("NumberOfEntries=${items.size}")
        appendLine("Version=2")
    }

    fun parsePlaylistEntries(rawContent: String): List<Pair<String?, String>> {
        val lines = rawContent.lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.any { it.equals("[playlist]", ignoreCase = true) } || lines.any { it.startsWith("File1=", ignoreCase = true) }) {
            val files = mutableMapOf<Int, String>()
            val titles = mutableMapOf<Int, String>()
            for (line in lines) {
                val eq = line.indexOf('=')
                if (eq <= 0) continue
                val key = line.substring(0, eq).trim()
                val value = line.substring(eq + 1).trim()
                when {
                    key.startsWith("File", ignoreCase = true) -> {
                        val idx = key.drop(4).toIntOrNull()
                        if (idx != null && value.isNotBlank()) files[idx] = value
                    }
                    key.startsWith("Title", ignoreCase = true) -> {
                        val idx = key.drop(5).toIntOrNull()
                        if (idx != null && value.isNotBlank()) titles[idx] = value
                    }
                }
            }
            return files.toSortedMap().map { (idx, path) -> titles[idx] to path }
        }

        // M3U / M3U8 parser
        val result = mutableListOf<Pair<String?, String>>()
        var pendingTitle: String? = null
        for (line in lines) {
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingTitle = line.substringAfter(',', "").trim().takeIf { it.isNotBlank() }
            } else if (!line.startsWith("#")) {
                result.add(pendingTitle to line)
                pendingTitle = null
            }
        }
        return result
    }

    internal fun sanitizeRenamePrefix(prefix: String): String {
        val cleaned = prefix.trim()
            .replace(Regex("[/\\\\:*?\"<>|\\r\\n\\t]"), "_")
            .replace("..", "_")
            .trim('.', ' ', '_')
            .take(64)
        return cleaned.ifBlank { "KC_Media" }
    }

    suspend fun batchRenameFiles(
        context: Context,
        items: List<MediaItem>,
        prefix: String,
        startNumber: Int
    ): Int = withContext(Dispatchers.IO) {
        var successCount = 0
        val cleanPrefix = sanitizeRenamePrefix(prefix)
        items.forEachIndexed { idx, item ->
            val numStr = (startNumber + idx).toString().padStart(2, '0')
            val ext = item.fileName.substringAfterLast('.', "").ifBlank {
                item.format.lowercase().ifBlank { "mp4" }
            }.replace(Regex("[^a-zA-Z0-9]"), "").ifBlank { "mp4" }
            val newDisplayTitle = "${cleanPrefix}_$numStr"
            val newFileName = "$newDisplayTitle.$ext"

            var renamedPhysical = false
            val file = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
            val parent = file?.parentFile
            if (file != null && file.exists() && parent != null) {
                val dest = File(parent, newFileName)
                val safeDest = runCatching {
                    dest.canonicalPath.startsWith(parent.canonicalPath + File.separator)
                }.getOrDefault(false)
                if (safeDest && !dest.exists()) {
                    renamedPhysical = runCatching { file.renameTo(dest) }.getOrDefault(false)
                    if (renamedPhysical) {
                        MediaScannerConnection.scanFile(
                            context,
                            arrayOf(file.absolutePath, dest.absolutePath),
                            null,
                            null
                        )
                    }
                }
            }

            if (!renamedPhysical && item.uri.startsWith("content://")) {
                runCatching {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, newFileName)
                        put(MediaStore.MediaColumns.TITLE, newDisplayTitle)
                    }
                    if (context.contentResolver.update(Uri.parse(item.uri), values, null, null) > 0) {
                        renamedPhysical = true
                    }
                }
            }

            if (renamedPhysical) successCount++
        }
        successCount
    }

    suspend fun batchMoveFiles(
        context: Context,
        items: List<MediaItem>,
        targetDirPath: String
    ): Int = withContext(Dispatchers.IO) {
        val targetDir = File(targetDirPath).apply { if (!exists()) mkdirs() }
        if (!targetDir.exists() || !targetDir.isDirectory) return@withContext 0
        val targetCanonicalPrefix = runCatching { targetDir.canonicalPath + File.separator }.getOrNull()
            ?: return@withContext 0
        var moved = 0
        for (item in items) {
            val src = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) } ?: continue
            if (!src.exists()) continue
            val dest = File(targetDir, src.name)
            val safeDest = runCatching { dest.canonicalPath.startsWith(targetCanonicalPrefix) }.getOrDefault(false)
            if (!safeDest || src.absolutePath == dest.absolutePath || dest.exists()) continue
            val expectedLen = src.length()
            val ok = runCatching {
                if (src.renameTo(dest)) {
                    true
                } else {
                    src.copyTo(dest, overwrite = false)
                    if (dest.exists() && dest.length() == expectedLen) {
                        val deleted = src.delete()
                        if (!deleted) {
                            // Keep destination only if we didn't lose data, but avoid silent duplicate count
                            AppLogger.log("WARN", "FileTools", "Copied ${src.name} but could not delete original")
                        }
                        deleted
                    } else {
                        runCatching { dest.delete() }
                        false
                    }
                }
            }.getOrDefault(false)
            if (ok) {
                moved++
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(src.absolutePath, dest.absolutePath),
                    null,
                    null
                )
            }
        }
        moved
    }
}
