package com.kclab.kcplayer.ui.components

import android.media.MediaDataSource
import com.kclab.kcplayer.player.ZipMediaStreamServer
import java.io.BufferedInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile

/**
 * Custom random-access [MediaDataSource] backed directly by a single or nested (`inner.zip!/clip.mp4`)
 * entry inside a `.zip` archive (including ZIP64 >4GB archives) with ZERO full extraction to disk:
 *
 * - **`STORED` chains (single or nested, any size including >4GB):** Resolves exact file offset via
 *   [ZipMediaStreamServer.resolveStoredEntrySlice] and reads directly through [RandomAccessFile] in O(1).
 * - **`DEFLATED` entries (single or nested, any size):** Serves repeated header probes near offset 0
 *   from a 256 KB head cache, skips forward along the active inflated stream, and uses a bounded
 *   inflation budget so fast-start MP4/MKV videos of any size (even >200 MB) decode thumbnails rapidly
 *   without stalling I/O threads.
 */
class ZipEntryMediaDataSource private constructor(
    private val entrySize: Long,
    private val storedRaf: RandomAccessFile?,
    private val storedDataOffset: Long,
    private val archiveFile: File?,
    private val chainedEntryName: String?,
    private val maxInflateBudget: Long
) : MediaDataSource() {

    private var closed = false
    private var activeOpened: ZipMediaStreamServer.OpenedEntryStream? = null
    private var activeStream: InputStream? = null
    private var streamPos: Long = 0L
    private var totalBytesInflated: Long = 0L

    // 256 KB head cache eliminates reopening deflate streams when Stagefright probes container headers
    private var headCache: ByteArray? = null
    private var headCacheLen: Int = 0

    @Synchronized
    override fun getSize(): Long = if (closed) -1L else entrySize

    @Synchronized
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0L || offset < 0 || size < 0 || offset + size > buffer.size) {
            return -1
        }
        if (size == 0) return 0
        if (entrySize >= 0L && position >= entrySize) return -1

        val clampedSize = if (entrySize >= 0L) {
            minOf(size.toLong(), entrySize - position).toInt()
        } else {
            size
        }
        if (clampedSize <= 0) return -1

        // Fast path 1: STORED chain -> true O(1) RandomAccessFile read (supports ZIP64 & nested STORED zips)
        val raf = storedRaf
        if (raf != null) {
            return readStored(raf, position, buffer, offset, clampedSize)
        }

        // Fast path 2: DEFLATED single or nested entry -> head cache + bounded on-demand inflation
        return readDeflated(position, buffer, offset, clampedSize)
    }

    private fun readStored(
        raf: RandomAccessFile,
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int
    ): Int {
        return try {
            raf.seek(storedDataOffset + position)
            var totalRead = 0
            while (totalRead < length) {
                val r = raf.read(buffer, offset + totalRead, length - totalRead)
                if (r <= 0) break
                totalRead += r
            }
            if (totalRead == 0) -1 else totalRead
        } catch (_: IOException) {
            -1
        }
    }

    private fun readDeflated(
        position: Long,
        buffer: ByteArray,
        offset: Int,
        length: Int
    ): Int {
        val file = archiveFile ?: return -1
        val entry = chainedEntryName ?: return -1

        if (headCache == null) {
            populateHeadCache(file, entry)
        }

        val cache = headCache
        if (cache != null && position < headCacheLen) {
            val startIdx = position.toInt()
            val available = headCacheLen - startIdx
            val toCopy = minOf(available, length)
            System.arraycopy(cache, startIdx, buffer, offset, toCopy)
            return toCopy
        }

        if (totalBytesInflated >= maxInflateBudget) {
            return -1
        }
        // Avoid inflating past budget on a single huge tail seek (e.g. moov at end of a 1 GB deflated file)
        val distanceFromCurrent = if (activeStream != null && position >= streamPos) position - streamPos else position
        if (totalBytesInflated + distanceFromCurrent > maxInflateBudget) {
            return -1
        }

        return try {
            if (activeStream == null || position < streamPos) {
                closeActiveStream()
                val opened = ZipMediaStreamServer.openEntryStream(file, entry) ?: return -1
                activeOpened = opened
                activeStream = BufferedInputStream(opened.inputStream, STREAM_BUFFER_BYTES)
                streamPos = 0L
            }

            val stream = activeStream ?: return -1
            if (position > streamPos) {
                val skipped = skipExact(stream, position - streamPos)
                streamPos += skipped
                totalBytesInflated += skipped
                if (streamPos < position) return -1
            }

            var totalRead = 0
            while (totalRead < length) {
                val r = stream.read(buffer, offset + totalRead, length - totalRead)
                if (r <= 0) break
                totalRead += r
                streamPos += r
                totalBytesInflated += r
            }
            if (totalRead == 0) -1 else totalRead
        } catch (_: Throwable) {
            closeActiveStream()
            -1
        }
    }

    private fun populateHeadCache(file: File, entry: String) {
        val cap = if (entrySize in 1L..HEAD_CACHE_BYTES.toLong()) entrySize.toInt() else HEAD_CACHE_BYTES
        val buf = ByteArray(cap)
        var filled = 0
        try {
            val opened = ZipMediaStreamServer.openEntryStream(file, entry)
            if (opened != null) {
                activeOpened = opened
                val stream = BufferedInputStream(opened.inputStream, STREAM_BUFFER_BYTES)
                activeStream = stream
                streamPos = 0L
                while (filled < cap) {
                    val r = stream.read(buf, filled, cap - filled)
                    if (r <= 0) break
                    filled += r
                    streamPos += r
                    totalBytesInflated += r
                }
            }
        } catch (_: Throwable) {
            closeActiveStream()
        }
        headCache = buf
        headCacheLen = filled
    }

    private fun skipExact(stream: InputStream, bytesToSkip: Long): Long {
        var remaining = bytesToSkip
        var totalSkipped = 0L
        val discard = ByteArray(32768)
        while (remaining > 0L && totalBytesInflated + totalSkipped < maxInflateBudget) {
            val skipped = stream.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
                totalSkipped += skipped
            } else {
                val toRead = minOf(discard.size.toLong(), remaining).toInt()
                val r = stream.read(discard, 0, toRead)
                if (r <= 0) break
                remaining -= r
                totalSkipped += r
            }
        }
        return totalSkipped
    }

    private fun closeActiveStream() {
        runCatching { activeStream?.close() }
        activeStream = null
        runCatching { activeOpened?.close() }
        activeOpened = null
        streamPos = 0L
    }

    @Synchronized
    override fun close() {
        if (closed) return
        closed = true
        closeActiveStream()
        runCatching { storedRaf?.close() }
        headCache = null
        headCacheLen = 0
    }

    companion object {
        const val MAX_COMPRESSED_VIDEO_BYTES: Long = 200L * 1024L * 1024L
        private const val SMALL_DEFLATED_INFLATE_BUDGET: Long = 220L * 1024L * 1024L
        private const val LARGE_DEFLATED_FASTSTART_BUDGET: Long = 28L * 1024L * 1024L
        private const val HEAD_CACHE_BYTES: Int = 256 * 1024
        private const val STREAM_BUFFER_BYTES: Int = 32 * 1024

        /**
         * Opens a random-access [ZipEntryMediaDataSource] for [entryName] (single or nested `inner.zip!/clip.mp4`)
         * inside [file]. Supports ZIP64 >4GB archives, STORED nested chains in O(1), and DEFLATED entries
         * of any size (with a fast-start inflation budget for large compressed entries).
         */
        fun open(file: File, entryName: String): ZipEntryMediaDataSource? {
            if (!file.exists() || !file.isFile || !file.canRead()) return null

            // Fast path 1: Full STORED chain (supports ZIP64 >4GB & nested STORED zips with O(1) random access)
            val storedSlice = ZipMediaStreamServer.resolveStoredEntrySlice(file, entryName)
            if (storedSlice != null && storedSlice.size > 0L) {
                return runCatching {
                    val raf = RandomAccessFile(file, "r")
                    ZipEntryMediaDataSource(
                        entrySize = storedSlice.size,
                        storedRaf = raf,
                        storedDataOffset = storedSlice.dataOffset,
                        archiveFile = null,
                        chainedEntryName = null,
                        maxInflateBudget = 0L
                    )
                }.getOrNull()
            }

            // Fast path 2: DEFLATED single or nested entry (probe metadata via openEntryStream once)
            val probe = ZipMediaStreamServer.openEntryStream(file, entryName) ?: return null
            val uncompSize = probe.uncompressedSize
            val compSize = probe.compressedSize
            runCatching { probe.close() }

            val isLargeDeflated = compSize > MAX_COMPRESSED_VIDEO_BYTES ||
                (compSize < 0L && uncompSize > MAX_COMPRESSED_VIDEO_BYTES)
            val budget = if (isLargeDeflated) LARGE_DEFLATED_FASTSTART_BUDGET else SMALL_DEFLATED_INFLATE_BUDGET

            return ZipEntryMediaDataSource(
                entrySize = if (uncompSize >= 0L) uncompSize else -1L,
                storedRaf = null,
                storedDataOffset = -1L,
                archiveFile = file,
                chainedEntryName = entryName,
                maxInflateBudget = budget
            )
        }
    }
}
