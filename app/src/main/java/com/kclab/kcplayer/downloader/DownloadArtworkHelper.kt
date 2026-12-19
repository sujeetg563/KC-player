package com.kclab.kcplayer.downloader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kclab.kcplayer.util.AppLogger
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Post-download HD artwork embedder & matched cover cache manager.
 *
 * 1. Fetches and normalizes HD cover artwork to clean JPEG bytes.
 * 2. Embeds cover artwork directly into MP3 (ID3v2.3 APIC) and safely into trailing-moov MP4/M4A
 *    containers (with strict MediaMetadataRetriever verification before replacing the output file).
 * 3. Always saves a matched sidecar cover cache entry keyed by absolute file path in app cache +
 *    `kc_custom_artwork` SharedPreferences so both Video and Audio tabs display the thumbnail at 0ms.
 */
object DownloadArtworkHelper {

    private const val COVER_CACHE_DIR = "downloaded_covers"
    private const val ARTWORK_PREFS = "kc_custom_artwork"
    private const val BROWSER_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val artClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun coverCacheFileForPath(context: Context, filePath: String): File {
        val dir = File(context.cacheDir, COVER_CACHE_DIR).apply { if (!exists()) mkdirs() }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(filePath.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(dir, "$digest.jpg")
    }

    fun findCachedCoverForPath(context: Context, filePath: String): File? {
        if (filePath.isBlank()) return null
        val f = coverCacheFileForPath(context, filePath)
        return if (f.exists() && f.length() > 256L) f else null
    }

    fun embedAndCacheArtwork(
        context: Context,
        mediaFile: File,
        thumbnailUrl: String,
        title: String,
        isAudioOnly: Boolean
    ): String {
        if (!mediaFile.exists() || mediaFile.length() <= 0L) return ""
        val validUrl = ProMediaParser.validateHttpUrl(thumbnailUrl) ?: return ""

        val jpegBytes = fetchNormalizedJpeg(validUrl) ?: return ""

        // 1. Save matched cover cache entry (zero Gallery clutter, 0ms load in Video & Audio tabs)
        val cachedCover = coverCacheFileForPath(context, mediaFile.absolutePath)
        runCatching {
            FileOutputStream(cachedCover).use { it.write(jpegBytes) }
        }
        val coverUriStr = if (cachedCover.exists() && cachedCover.length() > 256L) {
            Uri.fromFile(cachedCover).toString()
        } else {
            ""
        }

        if (coverUriStr.isNotBlank()) {
            context.getSharedPreferences(ARTWORK_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString("path_art_${mediaFile.absolutePath}", coverUriStr)
                .apply()
        }

        // 2. Embed artwork directly inside output file metadata when container supports safe in-place tagging
        val ext = mediaFile.extension.lowercase(Locale.US)
        when (ext) {
            "mp3" -> runCatching { embedId3ApicIntoMp3(context, mediaFile, jpegBytes, title) }
            "m4a", "mp4", "m4v" -> runCatching { embedCovrIntoTrailingMoovMp4(context, mediaFile, jpegBytes) }
        }

        return coverUriStr
    }

    private fun fetchNormalizedJpeg(url: String): ByteArray? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", BROWSER_UA)
                .build()
            artClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val raw = resp.body?.bytes() ?: return@runCatching null
                if (raw.size < 256) return@runCatching null

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                // Cap max dimension at 1080px to keep embedded tags compact & fast
                var sample = 1
                while (bounds.outWidth / sample > 1080 || bounds.outHeight / sample > 1080) {
                    sample *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                val bmp = BitmapFactory.decodeByteArray(raw, 0, raw.size, decodeOpts) ?: return@runCatching null
                try {
                    val out = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, 90, out)
                    out.toByteArray()
                } finally {
                    bmp.recycle()
                }
            }
        }.getOrNull()
    }

    /**
     * Prepends a standards-compliant ID3v2.3 header containing APIC (Cover Front) and TIT2
     * to an MP3 file without altering audio frames. Validates output before replacing.
     */
    private fun embedId3ApicIntoMp3(context: Context, mp3File: File, jpegBytes: ByteArray, title: String) {
        val workDir = File(context.cacheDir, "kc_dl_work").apply { if (!exists()) mkdirs() }
        val tmpOut = File(workDir, "tag_${System.nanoTime()}.mp3.part")
        try {
            // Skip any existing ID3v2 tag header so we don't stack duplicate headers
            var audioOffset = 0L
            RandomAccessFile(mp3File, "r").use { raf ->
                if (raf.length() > 10L) {
                    val hdr = ByteArray(10)
                    raf.readFully(hdr)
                    if (hdr[0] == 'I'.code.toByte() && hdr[1] == 'D'.code.toByte() && hdr[2] == '3'.code.toByte()) {
                        val tagSize = ((hdr[6].toInt() and 0x7F) shl 21) or
                            ((hdr[7].toInt() and 0x7F) shl 14) or
                            ((hdr[8].toInt() and 0x7F) shl 7) or
                            (hdr[9].toInt() and 0x7F)
                        val candidateOffset = 10L + tagSize.toLong()
                        if (candidateOffset in 10L until raf.length()) {
                            audioOffset = candidateOffset
                        }
                    }
                }
            }

            val frames = ByteArrayOutputStream()

            // TIT2 frame (UTF-8 / ISO-8859-1 title)
            val cleanTitle = title.trim().ifBlank { mp3File.nameWithoutExtension }
            val titlePayload = ByteArrayOutputStream().apply {
                write(0x03) // UTF-8 encoding byte (widely supported in ID3v2.3/2.4 Android MMR)
                write(cleanTitle.toByteArray(Charsets.UTF_8))
            }.toByteArray()
            frames.write(buildId3Frame("TIT2", titlePayload))

            // APIC frame (Front cover JPEG)
            val apicPayload = ByteArrayOutputStream().apply {
                write(0x00) // ISO-8859-1 text encoding
                write("image/jpeg".toByteArray(Charsets.US_ASCII))
                write(0x00) // MIME null terminator
                write(0x03) // Picture type: Cover (front)
                write(0x00) // Description empty null terminator
                write(jpegBytes)
            }.toByteArray()
            frames.write(buildId3Frame("APIC", apicPayload))

            val framesBytes = frames.toByteArray()
            val header = buildId3v23Header(framesBytes.size)

            FileOutputStream(tmpOut).use { out ->
                out.write(header)
                out.write(framesBytes)
                FileInputStream(mp3File).use { input ->
                    if (audioOffset > 0L) {
                        var toSkip = audioOffset
                        while (toSkip > 0L) {
                            val skipped = input.skip(toSkip)
                            if (skipped <= 0L) break
                            toSkip -= skipped
                        }
                    }
                    input.copyTo(out, 64 * 1024)
                }
            }

            if (verifyTaggedFileReadable(tmpOut)) {
                replaceFileSafely(tmpOut, mp3File)
            }
        } catch (e: Exception) {
            AppLogger.log("WARN", "DownloadArtwork", "MP3 APIC embed skipped: ${e.message}")
        } finally {
            runCatching { if (tmpOut.exists()) tmpOut.delete() }
        }
    }

    private fun buildId3v23Header(payloadSize: Int): ByteArray {
        val header = ByteArray(10)
        header[0] = 'I'.code.toByte()
        header[1] = 'D'.code.toByte()
        header[2] = '3'.code.toByte()
        header[3] = 3 // v2.3
        header[4] = 0
        header[5] = 0
        // Syncsafe 28-bit integer
        header[6] = ((payloadSize shr 21) and 0x7F).toByte()
        header[7] = ((payloadSize shr 14) and 0x7F).toByte()
        header[8] = ((payloadSize shr 7) and 0x7F).toByte()
        header[9] = (payloadSize and 0x7F).toByte()
        return header
    }

    private fun buildId3Frame(frameId: String, payload: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(10 + payload.size).order(ByteOrder.BIG_ENDIAN)
        buf.put(frameId.toByteArray(Charsets.US_ASCII), 0, 4)
        buf.putInt(payload.size)
        buf.putShort(0)
        buf.put(payload)
        return buf.array()
    }

    /**
     * Safely embeds an ISO BMFF `udta -> meta -> hdlr + ilst -> covr -> data(JPEG)` box
     * ONLY when `moov` appears after `mdat` (leaving all `stco`/`co64` offsets 100% untouched).
     * Always verifies with `MediaMetadataRetriever` before replacing the destination file.
     */
    private fun embedCovrIntoTrailingMoovMp4(context: Context, mp4File: File, jpegBytes: ByteArray) {
        val fileLen = mp4File.length()
        if (fileLen < 64L || fileLen > Int.MAX_VALUE.toLong()) return

        data class TopBox(val type: String, val offset: Long, val size: Long)
        val boxes = mutableListOf<TopBox>()

        RandomAccessFile(mp4File, "r").use { raf ->
            var pos = 0L
            val hdr = ByteArray(8)
            while (pos + 8L <= fileLen) {
                raf.seek(pos)
                raf.readFully(hdr)
                val size32 = ByteBuffer.wrap(hdr, 0, 4).order(ByteOrder.BIG_ENDIAN).int.toLong() and 0xFFFFFFFFL
                val type = String(hdr, 4, 4, Charsets.US_ASCII)
                val boxSize = when (size32) {
                    0L -> fileLen - pos
                    1L -> {
                        if (pos + 16L > fileLen) break
                        val extBuf = ByteArray(8)
                        raf.readFully(extBuf)
                        ByteBuffer.wrap(extBuf).order(ByteOrder.BIG_ENDIAN).long
                    }
                    else -> size32
                }
                if (boxSize < 8L || pos + boxSize > fileLen) break
                boxes.add(TopBox(type, pos, boxSize))
                pos += boxSize
            }
        }

        val moov = boxes.firstOrNull { it.type == "moov" } ?: return
        val lastMdat = boxes.lastOrNull { it.type == "mdat" } ?: return
        // Only modify when moov sits strictly after mdat so mdat byte offsets never shift
        if (moov.offset < lastMdat.offset) return
        // Only handle standard 32-bit sized moov atoms under 64 MB
        if (moov.size > 64L * 1024L * 1024L) return

        val moovBytes = ByteArray(moov.size.toInt())
        RandomAccessFile(mp4File, "r").use { raf ->
            raf.seek(moov.offset)
            raf.readFully(moovBytes)
        }

        val udtaBox = buildMp4UdtaCoverAtom(jpegBytes)
        val newMoovSize = moovBytes.size + udtaBox.size
        if (newMoovSize <= 0) return

        val workDir = File(context.cacheDir, "kc_dl_work").apply { if (!exists()) mkdirs() }
        val tmpOut = File(workDir, "covr_${System.nanoTime()}.${mp4File.extension}.part")
        try {
            FileOutputStream(tmpOut).use { out ->
                // Copy everything before moov unchanged
                FileInputStream(mp4File).use { input ->
                    copyExactBytes(input, out, moov.offset)
                    // Skip old moov
                    var toSkip = moov.size
                    while (toSkip > 0L) {
                        val s = input.skip(toSkip)
                        if (s <= 0L) break
                        toSkip -= s
                    }
                    // Write updated moov header + existing moov children + new udta cover atom
                    val updatedMoovHeader = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                        .putInt(newMoovSize)
                        .put("moov".toByteArray(Charsets.US_ASCII))
                        .array()
                    out.write(updatedMoovHeader)
                    out.write(moovBytes, 8, moovBytes.size - 8)
                    out.write(udtaBox)
                    // Copy any trailing atoms after moov
                    input.copyTo(out, 64 * 1024)
                }
            }

            if (verifyTaggedFileReadable(tmpOut, requireEmbeddedPicture = true)) {
                replaceFileSafely(tmpOut, mp4File)
            }
        } catch (e: Exception) {
            AppLogger.log("WARN", "DownloadArtwork", "MP4 covr embed skipped: ${e.message}")
        } finally {
            runCatching { if (tmpOut.exists()) tmpOut.delete() }
        }
    }

    private fun buildMp4Box(type: String, payload: ByteArray): ByteArray {
        val buf = ByteBuffer.allocate(8 + payload.size).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(8 + payload.size)
        buf.put(type.toByteArray(Charsets.US_ASCII), 0, 4)
        buf.put(payload)
        return buf.array()
    }

    private fun buildMp4UdtaCoverAtom(jpegBytes: ByteArray): ByteArray {
        // data atom: version/flags (4 bytes: 0x0000000D = JPEG) + reserved (4 bytes: 0) + jpegBytes
        val dataPayload = ByteBuffer.allocate(8 + jpegBytes.size).order(ByteOrder.BIG_ENDIAN)
            .putInt(13) // type 13 = JPEG
            .putInt(0)
            .put(jpegBytes)
            .array()
        val dataAtom = buildMp4Box("data", dataPayload)
        val covrAtom = buildMp4Box("covr", dataAtom)
        val ilstAtom = buildMp4Box("ilst", covrAtom)

        // hdlr atom for meta: version/flags(4) + pre_defined(4) + handler_type("mdir") + reserved("appl", 0, 0) + name(0)
        val hdlrPayload = ByteBuffer.allocate(25).order(ByteOrder.BIG_ENDIAN)
            .putInt(0)
            .putInt(0)
            .put("mdir".toByteArray(Charsets.US_ASCII))
            .put("appl".toByteArray(Charsets.US_ASCII))
            .putInt(0)
            .putInt(0)
            .put(0.toByte())
            .array()
        val hdlrAtom = buildMp4Box("hdlr", hdlrPayload)

        // meta is a FullBox: 4 bytes version/flags (0) + hdlr + ilst
        val metaPayload = ByteArrayOutputStream().apply {
            write(ByteArray(4))
            write(hdlrAtom)
            write(ilstAtom)
        }.toByteArray()
        val metaAtom = buildMp4Box("meta", metaPayload)
        return buildMp4Box("udta", metaAtom)
    }

    private fun copyExactBytes(input: FileInputStream, out: FileOutputStream, byteCount: Long) {
        val buf = ByteArray(64 * 1024)
        var remaining = byteCount
        while (remaining > 0L) {
            val toRead = minOf(buf.size.toLong(), remaining).toInt()
            val read = input.read(buf, 0, toRead)
            if (read <= 0) break
            out.write(buf, 0, read)
            remaining -= read
        }
    }

    private fun verifyTaggedFileReadable(file: File, requireEmbeddedPicture: Boolean = false): Boolean {
        if (!file.exists() || file.length() <= 1024L) return false
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(file.absolutePath)
            val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val pic = mmr.embeddedPicture
            if (requireEmbeddedPicture && (pic == null || pic.size < 128)) return false
            dur > 0L || (pic != null && pic.size >= 128)
        } catch (_: Exception) {
            false
        } finally {
            runCatching { mmr.release() }
        }
    }

    private fun replaceFileSafely(src: File, dst: File) {
        if (src.renameTo(dst)) return
        val backup = File(dst.parentFile, ".kc_bak_${System.nanoTime()}_${dst.name}")
        val movedBackup = dst.renameTo(backup)
        try {
            src.inputStream().use { input ->
                FileOutputStream(dst).use { out ->
                    input.copyTo(out, 64 * 1024)
                }
            }
            src.delete()
            if (movedBackup) backup.delete()
        } catch (e: Exception) {
            runCatching { dst.delete() }
            if (movedBackup) runCatching { backup.renameTo(dst) }
            throw e
        }
    }
}
