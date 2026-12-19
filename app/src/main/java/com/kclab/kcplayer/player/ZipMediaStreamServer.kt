package com.kclab.kcplayer.player

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.kclab.kcplayer.data.local.MediaItemEntity
import com.kclab.kcplayer.data.model.MediaType
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.Closeable
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/**
 * Zero-extraction ZIP (and nested ZIP-inside-ZIP + ZIP64) media scanner and loopback HTTP range streaming server.
 *
 * - Scans `.zip` files AND nested `.zip` archives inside `.zip` (up to depth 3) without extracting to disk.
 * - Exposes media entries via `kczip://entry?zip=<path>&entry=<chainedEntry>` URIs where nested archives
 *   use `!/` between layers (e.g. `inner.zip!/movie.mp4`), so they appear natively in Video, Folder, Tree, and Music lists.
 * - Streams entries on-the-fly over `http://127.0.0.1:<port>/zipstream` directly to LibVLC:
 *   * `STORED` chains (including ZIP64 >4GB and STORED nested ZIPs) support instant O(1) HTTP 206 Range seeking via `RandomAccessFile`.
 *   * `DEFLATED` chains stream decompressed bytes on-the-fly in memory with zero temp-file writes to disk.
 */
object ZipMediaStreamServer {

    private const val TAG = "ZipMediaStream"
    const val SCHEME = "kczip"
    const val NESTED_DELIMITER = "!/"
    private const val MAX_NESTED_ZIP_DEPTH = 3
    private const val MAX_DEFLATED_NESTED_SCAN_BYTES = 128L * 1024L * 1024L

    data class StoredSliceLocation(
        val dataOffset: Long,
        val size: Long
    )

    data class ZipEntryHeaderInfo(
        val name: String,
        val method: Int,
        val compressedSize: Long,
        val uncompressedSize: Long,
        val localHeaderOffset: Long,
        val sliceStartOffset: Long
    )

    data class OpenedEntryStream(
        val inputStream: InputStream,
        val uncompressedSize: Long,
        val compressedSize: Long,
        val method: Int,
        private val closeables: List<Closeable>
    ) : Closeable {
        override fun close() {
            runCatching { inputStream.close() }
            closeables.asReversed().forEach { runCatching { it.close() } }
        }
    }

    private val lock = Any()
    @Volatile
    private var serverSocket: ServerSocket? = null
    @Volatile
    private var serverPort: Int = -1
    private val sessionToken: String by lazy {
        val bytes = ByteArray(24)
        SecureRandom().nextBytes(bytes)
        bytes.joinToString("") { "%02x".format(Locale.US, it) }
    }
    private val allowedZipCanonicalPaths: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val clientPool = Executors.newCachedThreadPool { r ->
        Thread(r, "kc-zip-stream").apply { isDaemon = true }
    }

    internal fun isValidRequestToken(candidate: String?): Boolean {
        if (candidate.isNullOrBlank()) return false
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            sessionToken.toByteArray(Charsets.UTF_8)
        )
    }

    internal fun isProtectedAppInternalPath(path: String): Boolean {
        val normalized = path.replace('\\', '/').lowercase(Locale.US)
        return normalized.contains("/shared_prefs/") ||
            normalized.contains("/databases/") ||
            normalized.contains("/video_lock_headers/") ||
            normalized.contains("/self_destruct/") ||
            normalized.contains("/no_backup/")
    }

    internal fun registerAllowedArchive(file: File): String? {
        if (!file.exists() || !file.isFile || !file.canRead()) return null
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return null
        if (isProtectedAppInternalPath(canonical)) return null
        allowedZipCanonicalPaths.add(canonical)
        return canonical
    }

    internal fun isAllowedArchiveFile(file: File): Boolean {
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return false
        if (isProtectedAppInternalPath(canonical)) return false
        return canonical in allowedZipCanonicalPaths
    }

    fun isZipMediaUri(uriString: String?): Boolean {
        return !uriString.isNullOrBlank() && uriString.startsWith("$SCHEME://", ignoreCase = true)
    }

    fun buildZipMediaUri(zipPath: String, entryName: String): String {
        val encZip = URLEncoder.encode(zipPath, "UTF-8")
        val encEntry = URLEncoder.encode(entryName, "UTF-8")
        return "$SCHEME://entry?zip=$encZip&entry=$encEntry"
    }

    fun parseZipMediaUri(uriString: String): Pair<String, String>? {
        if (!isZipMediaUri(uriString)) return null
        return runCatching {
            val parsed = Uri.parse(uriString)
            val zip = parsed.getQueryParameter("zip")?.takeIf { it.isNotBlank() } ?: return null
            val entry = parsed.getQueryParameter("entry")?.takeIf { it.isNotBlank() } ?: return null
            zip to entry
        }.getOrNull()
    }

    fun extractZipFilePath(uriString: String): String? = parseZipMediaUri(uriString)?.first

    fun resolveToHttpUrl(kczipUri: String): String? {
        val (zipPath, entryName) = parseZipMediaUri(kczipUri) ?: return null
        if (!isSafeEntryChain(entryName)) return null
        val file = File(zipPath)
        val canonical = registerAllowedArchive(file) ?: return null
        val port = ensureServerStarted()
        if (port <= 0) return null
        val encZip = URLEncoder.encode(canonical, "UTF-8")
        val encEntry = URLEncoder.encode(entryName, "UTF-8")
        return "http://127.0.0.1:$port/zipstream?zip=$encZip&entry=$encEntry&token=$sessionToken"
    }

    private fun ensureServerStarted(): Int {
        val existingPort = serverPort
        val existingSocket = serverSocket
        if (existingPort > 0 && existingSocket != null && !existingSocket.isClosed) {
            return existingPort
        }
        synchronized(lock) {
            val s = serverSocket
            if (serverPort > 0 && s != null && !s.isClosed) return serverPort
            return runCatching {
                val sock = ServerSocket(0, 16, InetAddress.getByName("127.0.0.1"))
                serverSocket = sock
                serverPort = sock.localPort
                Thread({ acceptLoop(sock) }, "kc-zip-accept").apply {
                    isDaemon = true
                    start()
                }
                serverPort
            }.onFailure { err ->
                Log.w(TAG, "Failed to start loopback ZIP stream server: ${err.message}")
            }.getOrDefault(-1)
        }
    }

    private fun acceptLoop(sock: ServerSocket) {
        while (!sock.isClosed) {
            try {
                val client = sock.accept()
                clientPool.execute { handleClient(client) }
            } catch (_: Throwable) {
                if (sock.isClosed) break
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 20_000
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val rawTarget = parts[1]

            var rangeHeader: String? = null
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(":").trim()
                }
            }

            val requestPath = rawTarget.substringBefore("?")
            if (requestPath != "/zipstream") {
                writeSimpleResponse(socket, "404 Not Found")
                return
            }
            if (method != "GET" && method != "HEAD") {
                writeSimpleResponse(socket, "405 Method Not Allowed")
                return
            }

            val query = rawTarget.substringAfter("?", "")
            val params = parseQueryParams(query)
            if (!isValidRequestToken(params["token"])) {
                writeSimpleResponse(socket, "403 Forbidden")
                return
            }
            val zipPath = params["zip"]
            val entryName = params["entry"]
            if (zipPath.isNullOrBlank() || entryName.isNullOrBlank() || !isSafeEntryChain(entryName)) {
                writeSimpleResponse(socket, "400 Bad Request")
                return
            }

            val file = File(zipPath)
            if (!isAllowedArchiveFile(file)) {
                writeSimpleResponse(socket, "403 Forbidden")
                return
            }
            if (!file.exists() || !file.isFile || !file.canRead()) {
                writeSimpleResponse(socket, "404 Not Found")
                return
            }

            val leafName = entryName.substringAfterLast(NESTED_DELIMITER)
            val mimeType = guessMimeType(leafName)
            val out = BufferedOutputStream(socket.getOutputStream(), 65536)

            // Fast path: full STORED chain (supports ZIP64 and STORED nested ZIPs with O(1) HTTP 206 seeking)
            val storedSlice = resolveStoredEntrySlice(file, entryName)
            if (storedSlice != null && storedSlice.size > 0L) {
                serveStoredEntry(
                    zipFile = file,
                    dataOffset = storedSlice.dataOffset,
                    totalSize = storedSlice.size,
                    mimeType = mimeType,
                    rangeHeader = rangeHeader,
                    headOnly = method == "HEAD",
                    out = out
                )
                return
            }

            // Streaming path: DEFLATED single or nested entry streamed on-the-fly in memory
            val opened = openEntryStream(file, entryName)
            if (opened == null) {
                writeSimpleResponse(socket, "404 Not Found")
                return
            }
            opened.use { streamInfo ->
                serveStreamedEntry(
                    inputStream = streamInfo.inputStream,
                    totalSize = streamInfo.uncompressedSize,
                    mimeType = mimeType,
                    rangeHeader = rangeHeader,
                    headOnly = method == "HEAD",
                    out = out
                )
            }
        } catch (_: Throwable) {
            // Client closed connection during seek/stop — expected during normal playback
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun serveStoredEntry(
        zipFile: File,
        dataOffset: Long,
        totalSize: Long,
        mimeType: String,
        rangeHeader: String?,
        headOnly: Boolean,
        out: BufferedOutputStream
    ) {
        val (start, end, isPartial) = parseByteRange(rangeHeader, totalSize)
        val contentLength = (end - start + 1L).coerceAtLeast(0L)
        val header = buildString {
            append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mimeType\r\n")
            append("Accept-Ranges: bytes\r\n")
            append("Content-Length: $contentLength\r\n")
            if (isPartial) {
                append("Content-Range: bytes $start-$end/$totalSize\r\n")
            }
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.flush()
        if (headOnly || contentLength <= 0L) return

        RandomAccessFile(zipFile, "r").use { raf ->
            raf.seek(dataOffset + start)
            val buffer = ByteArray(65536)
            var remaining = contentLength
            while (remaining > 0L) {
                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                val read = raf.read(buffer, 0, toRead)
                if (read <= 0) break
                out.write(buffer, 0, read)
                remaining -= read
            }
            out.flush()
        }
    }

    private fun serveStreamedEntry(
        inputStream: InputStream,
        totalSize: Long,
        mimeType: String,
        rangeHeader: String?,
        headOnly: Boolean,
        out: BufferedOutputStream
    ) {
        val hasKnownSize = totalSize > 0L
        val (start, end, isPartial) = if (hasKnownSize) {
            parseByteRange(rangeHeader, totalSize)
        } else {
            Triple(0L, -1L, false)
        }

        val header = buildString {
            append(if (isPartial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mimeType\r\n")
            append("Accept-Ranges: bytes\r\n")
            if (hasKnownSize) {
                val contentLength = (end - start + 1L).coerceAtLeast(0L)
                append("Content-Length: $contentLength\r\n")
                if (isPartial) {
                    append("Content-Range: bytes $start-$end/$totalSize\r\n")
                }
            }
            append("Connection: close\r\n\r\n")
        }
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.flush()
        if (headOnly) return

        val buffered = if (inputStream is BufferedInputStream) inputStream else BufferedInputStream(inputStream, 65536)
        if (start > 0L) {
            skipFully(buffered, start)
        }
        val buffer = ByteArray(65536)
        var remaining = if (hasKnownSize) (end - start + 1L).coerceAtLeast(0L) else Long.MAX_VALUE
        while (remaining > 0L) {
            val toRead = minOf(buffer.size.toLong(), remaining).toInt()
            val read = buffered.read(buffer, 0, toRead)
            if (read <= 0) break
            out.write(buffer, 0, read)
            if (hasKnownSize) remaining -= read
        }
        out.flush()
    }

    private fun skipFully(input: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        val discard = ByteArray(32768)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(discard, 0, minOf(discard.size.toLong(), remaining).toInt())
                if (r <= 0) break
                remaining -= r
            }
        }
    }

    private fun parseByteRange(rangeHeader: String?, totalSize: Long): Triple<Long, Long, Boolean> {
        if (rangeHeader.isNullOrBlank() || !rangeHeader.startsWith("bytes=", ignoreCase = true) || totalSize <= 0L) {
            return Triple(0L, (totalSize - 1L).coerceAtLeast(0L), false)
        }
        val spec = rangeHeader.substringAfter("bytes=").substringBefore(",").trim()
        val dashIdx = spec.indexOf('-')
        if (dashIdx < 0) return Triple(0L, totalSize - 1L, false)
        val startStr = spec.substring(0, dashIdx).trim()
        val endStr = spec.substring(dashIdx + 1).trim()
        val start: Long
        val end: Long
        if (startStr.isEmpty()) {
            val suffixLen = endStr.toLongOrNull() ?: return Triple(0L, totalSize - 1L, false)
            start = (totalSize - suffixLen).coerceAtLeast(0L)
            end = totalSize - 1L
        } else {
            start = (startStr.toLongOrNull() ?: 0L).coerceIn(0L, totalSize - 1L)
            end = (endStr.toLongOrNull() ?: (totalSize - 1L)).coerceIn(start, totalSize - 1L)
        }
        return Triple(start, end, true)
    }

    internal fun isSafeEntryChain(chain: String): Boolean {
        if (chain.isBlank()) return false
        val layers = chain.split(NESTED_DELIMITER)
        if (layers.size > MAX_NESTED_ZIP_DEPTH + 1) return false
        for (layer in layers) {
            if (layer.isBlank()) return false
            val segments = layer.replace('\\', '/').split('/')
            if (segments.any { it == ".." }) return false
        }
        return true
    }

    /**
     * Resolves the exact absolute file offset and uncompressed length for a `STORED` entry
     * (including ZIP64 >4GB archives and arbitrary depth of `STORED` nested `.zip` archives).
     * Returns `null` if any layer in the chain is compressed (`DEFLATED`) or not found.
     */
    fun resolveStoredEntrySlice(zipFile: File, chainedEntryName: String): StoredSliceLocation? {
        if (!zipFile.exists() || !zipFile.isFile || !zipFile.canRead()) return null
        if (!isSafeEntryChain(chainedEntryName)) return null
        val chain = chainedEntryName.split(NESTED_DELIMITER)
        return runCatching {
            RandomAccessFile(zipFile, "r").use { raf ->
                var sliceStart = 0L
                var sliceLen = raf.length()
                for (segment in chain) {
                    val info = findEntryInSlice(raf, sliceStart, sliceLen, segment) ?: return@use null
                    if (info.method != ZipEntry.STORED || info.uncompressedSize <= 0L) return@use null
                    val dataOffset = computeLocalDataOffset(raf, sliceStart, info.localHeaderOffset)
                    if (dataOffset < sliceStart || dataOffset + info.uncompressedSize > sliceStart + sliceLen) {
                        return@use null
                    }
                    sliceStart = dataOffset
                    sliceLen = info.uncompressedSize
                }
                StoredSliceLocation(dataOffset = sliceStart, size = sliceLen)
            }
        }.getOrNull()
    }

    /**
     * Opens an [OpenedEntryStream] for either a direct or nested (`inner.zip!/clip.mp4`) ZIP entry.
     * Uses `ZipFile` for top-level entries, direct `RandomAccessFile` slicing for leading `STORED`
     * nested ZIP layers, and `ZipInputStream` on-the-fly unwrapping for any `DEFLATED` layers.
     */
    fun openEntryStream(zipFile: File, chainedEntryName: String): OpenedEntryStream? {
        if (!zipFile.exists() || !zipFile.isFile || !zipFile.canRead()) return null
        if (!isSafeEntryChain(chainedEntryName)) return null
        val chain = chainedEntryName.split(NESTED_DELIMITER)

        // Single-layer fast path using ZipFile
        if (chain.size == 1) {
            var zf: ZipFile? = null
            return try {
                zf = ZipFile(zipFile)
                val entry = zf.getEntry(chain[0])
                if (entry == null || entry.isDirectory) {
                    zf.close()
                    return null
                }
                val stream = zf.getInputStream(entry)
                OpenedEntryStream(
                    inputStream = stream,
                    uncompressedSize = entry.size,
                    compressedSize = entry.compressedSize,
                    method = entry.method,
                    closeables = listOf(zf)
                )
            } catch (_: Throwable) {
                runCatching { zf?.close() }
                null
            }
        }

        // Multi-layer path: walk leading STORED layers via RandomAccessFile, then unwrap remaining via ZipInputStream
        val closeables = mutableListOf<Closeable>()
        try {
            val raf = RandomAccessFile(zipFile, "r")
            closeables.add(raf)
            var sliceStart = 0L
            var sliceLen = raf.length()
            var layerIdx = 0

            while (layerIdx < chain.lastIndex) {
                val seg = chain[layerIdx]
                val info = findEntryInSlice(raf, sliceStart, sliceLen, seg) ?: break
                if (info.method == ZipEntry.STORED && info.uncompressedSize > 0L) {
                    val dataOffset = computeLocalDataOffset(raf, sliceStart, info.localHeaderOffset)
                    if (dataOffset >= sliceStart && dataOffset + info.uncompressedSize <= sliceStart + sliceLen) {
                        sliceStart = dataOffset
                        sliceLen = info.uncompressedSize
                        layerIdx++
                        continue
                    }
                }
                break
            }

            // Build base stream for layerIdx
            var currentStream: InputStream = if (layerIdx == 0) {
                runCatching { raf.close() }
                closeables.clear()
                val zf = ZipFile(zipFile)
                closeables.add(zf)
                val firstEntry = zf.getEntry(chain[0])
                if (firstEntry == null || firstEntry.isDirectory) {
                    closeables.forEach { runCatching { it.close() } }
                    return null
                }
                layerIdx = 1
                BufferedInputStream(zf.getInputStream(firstEntry), 65536)
            } else {
                // We reached a STORED nested zip slice [sliceStart, sliceStart + sliceLen)
                BoundedRafInputStream(raf, sliceStart, sliceLen)
            }

            // Now unwrap remaining layers with ZipInputStream until we hit the final leaf entry
            var targetEntry: ZipEntry? = null
            var activeZis: ZipInputStream? = null
            for (i in layerIdx until chain.size) {
                val targetName = chain[i]
                val zis = ZipInputStream(BufferedInputStream(currentStream, 65536))
                var found: ZipEntry? = null
                while (true) {
                    val ze = zis.nextEntry ?: break
                    if (!ze.isDirectory && ze.name == targetName) {
                        found = ze
                        break
                    }
                }
                if (found == null) {
                    runCatching { zis.close() }
                    closeables.asReversed().forEach { runCatching { it.close() } }
                    return null
                }
                activeZis = zis
                targetEntry = found
                currentStream = zis
            }

            val finalZis = activeZis ?: run {
                closeables.asReversed().forEach { runCatching { it.close() } }
                return null
            }
            val finalEntry = targetEntry ?: run {
                runCatching { finalZis.close() }
                closeables.asReversed().forEach { runCatching { it.close() } }
                return null
            }
            return OpenedEntryStream(
                inputStream = finalZis,
                uncompressedSize = finalEntry.size,
                compressedSize = finalEntry.compressedSize,
                method = finalEntry.method,
                closeables = closeables
            )
        } catch (_: Throwable) {
            closeables.asReversed().forEach { runCatching { it.close() } }
            return null
        }
    }

    /**
     * Lists Central Directory entries inside a `RandomAccessFile` slice `[sliceStart, sliceStart + sliceLen)`,
     * with full ZIP64 support. Used for fast zero-extraction scanning of both top-level and `STORED` nested ZIPs.
     */
    fun listEntriesInSlice(
        raf: RandomAccessFile,
        sliceStart: Long,
        sliceLen: Long,
        maxEntries: Int = 500
    ): List<ZipEntryHeaderInfo> {
        if (sliceLen < 22L) return emptyList()
        return runCatching {
            val maxSearch = minOf(sliceLen, 65557L).toInt()
            val tail = ByteArray(maxSearch)
            val tailStart = sliceStart + sliceLen - maxSearch
            raf.seek(tailStart)
            raf.readFully(tail)

            var eocdPos = -1
            for (i in maxSearch - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    eocdPos = i
                    break
                }
            }
            if (eocdPos < 0) return@runCatching emptyList()

            val eocdBuf = ByteBuffer.wrap(tail, eocdPos, 22).order(ByteOrder.LITTLE_ENDIAN)
            var entryCount = (eocdBuf.getShort(10).toInt() and 0xFFFF).toLong()
            var cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
            var cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL

            // Handle ZIP64 EOCD Locator + ZIP64 EOCD
            if (entryCount == 0xFFFFL || cdOffset == 0xFFFFFFFFL || cdSize == 0xFFFFFFFFL) {
                val locatorOffset = tailStart + eocdPos - 20L
                if (locatorOffset >= sliceStart) {
                    val loc = ByteArray(20)
                    raf.seek(locatorOffset)
                    raf.readFully(loc)
                    val lb = ByteBuffer.wrap(loc).order(ByteOrder.LITTLE_ENDIAN)
                    if (lb.getInt(0) == 0x07064B50) {
                        val zip64EocdRelOffset = lb.getLong(8)
                        val zip64AbsOffset = sliceStart + zip64EocdRelOffset
                        if (zip64AbsOffset >= sliceStart && zip64AbsOffset + 56L <= sliceStart + sliceLen) {
                            val z64 = ByteArray(56)
                            raf.seek(zip64AbsOffset)
                            raf.readFully(z64)
                            val zb = ByteBuffer.wrap(z64).order(ByteOrder.LITTLE_ENDIAN)
                            if (zb.getInt(0) == 0x06064B50) {
                                entryCount = zb.getLong(32)
                                cdSize = zb.getLong(40)
                                cdOffset = zb.getLong(48)
                            }
                        }
                    }
                }
            }

            if (cdOffset < 0L || cdOffset >= sliceLen) return@runCatching emptyList()

            raf.seek(sliceStart + cdOffset)
            val result = ArrayList<ZipEntryHeaderInfo>(minOf(entryCount, maxEntries.toLong()).toInt().coerceAtLeast(0))
            val headerBytes = ByteArray(46)
            val limit = minOf(entryCount, maxEntries.toLong())
            for (idx in 0L until limit) {
                if (raf.read(headerBytes) != 46) break
                val hb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                if (hb.getInt(0) != 0x02014B50) break
                val method = hb.getShort(10).toInt() and 0xFFFF
                var compSize = hb.getInt(20).toLong() and 0xFFFFFFFFL
                var uncompSize = hb.getInt(24).toLong() and 0xFFFFFFFFL
                val nameLen = hb.getShort(28).toInt() and 0xFFFF
                val extraLen = hb.getShort(30).toInt() and 0xFFFF
                val commentLen = hb.getShort(32).toInt() and 0xFFFF
                var localHeaderOffset = hb.getInt(42).toLong() and 0xFFFFFFFFL

                val nameBytes = ByteArray(nameLen)
                raf.readFully(nameBytes)
                val entryName = String(nameBytes, Charsets.UTF_8)

                if (extraLen > 0) {
                    val extraBytes = ByteArray(extraLen)
                    raf.readFully(extraBytes)
                    if (uncompSize == 0xFFFFFFFFL || compSize == 0xFFFFFFFFL || localHeaderOffset == 0xFFFFFFFFL) {
                        val parsed64 = parseZip64ExtraField(extraBytes, uncompSize, compSize, localHeaderOffset)
                        uncompSize = parsed64.first
                        compSize = parsed64.second
                        localHeaderOffset = parsed64.third
                    }
                }
                if (commentLen > 0) {
                    raf.skipBytes(commentLen)
                }

                result.add(
                    ZipEntryHeaderInfo(
                        name = entryName,
                        method = method,
                        compressedSize = compSize,
                        uncompressedSize = uncompSize,
                        localHeaderOffset = localHeaderOffset,
                        sliceStartOffset = sliceStart
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun findEntryInSlice(
        raf: RandomAccessFile,
        sliceStart: Long,
        sliceLen: Long,
        targetEntryName: String
    ): ZipEntryHeaderInfo? {
        if (sliceLen < 22L) return null
        return runCatching {
            val maxSearch = minOf(sliceLen, 65557L).toInt()
            val tail = ByteArray(maxSearch)
            val tailStart = sliceStart + sliceLen - maxSearch
            raf.seek(tailStart)
            raf.readFully(tail)

            var eocdPos = -1
            for (i in maxSearch - 22 downTo 0) {
                if (tail[i] == 0x50.toByte() &&
                    tail[i + 1] == 0x4B.toByte() &&
                    tail[i + 2] == 0x05.toByte() &&
                    tail[i + 3] == 0x06.toByte()
                ) {
                    eocdPos = i
                    break
                }
            }
            if (eocdPos < 0) return@runCatching null

            val eocdBuf = ByteBuffer.wrap(tail, eocdPos, 22).order(ByteOrder.LITTLE_ENDIAN)
            var entryCount = (eocdBuf.getShort(10).toInt() and 0xFFFF).toLong()
            var cdSize = eocdBuf.getInt(12).toLong() and 0xFFFFFFFFL
            var cdOffset = eocdBuf.getInt(16).toLong() and 0xFFFFFFFFL

            if (entryCount == 0xFFFFL || cdOffset == 0xFFFFFFFFL || cdSize == 0xFFFFFFFFL) {
                val locatorOffset = tailStart + eocdPos - 20L
                if (locatorOffset >= sliceStart) {
                    val loc = ByteArray(20)
                    raf.seek(locatorOffset)
                    raf.readFully(loc)
                    val lb = ByteBuffer.wrap(loc).order(ByteOrder.LITTLE_ENDIAN)
                    if (lb.getInt(0) == 0x07064B50) {
                        val zip64EocdRelOffset = lb.getLong(8)
                        val zip64AbsOffset = sliceStart + zip64EocdRelOffset
                        if (zip64AbsOffset >= sliceStart && zip64AbsOffset + 56L <= sliceStart + sliceLen) {
                            val z64 = ByteArray(56)
                            raf.seek(zip64AbsOffset)
                            raf.readFully(z64)
                            val zb = ByteBuffer.wrap(z64).order(ByteOrder.LITTLE_ENDIAN)
                            if (zb.getInt(0) == 0x06064B50) {
                                entryCount = zb.getLong(32)
                                cdSize = zb.getLong(40)
                                cdOffset = zb.getLong(48)
                            }
                        }
                    }
                }
            }

            if (cdOffset < 0L || cdOffset >= sliceLen) return@runCatching null

            raf.seek(sliceStart + cdOffset)
            val headerBytes = ByteArray(46)
            val maxScan = minOf(entryCount, 65_536L)
            for (idx in 0L until maxScan) {
                if (raf.read(headerBytes) != 46) break
                val hb = ByteBuffer.wrap(headerBytes).order(ByteOrder.LITTLE_ENDIAN)
                if (hb.getInt(0) != 0x02014B50) break
                val method = hb.getShort(10).toInt() and 0xFFFF
                var compSize = hb.getInt(20).toLong() and 0xFFFFFFFFL
                var uncompSize = hb.getInt(24).toLong() and 0xFFFFFFFFL
                val nameLen = hb.getShort(28).toInt() and 0xFFFF
                val extraLen = hb.getShort(30).toInt() and 0xFFFF
                val commentLen = hb.getShort(32).toInt() and 0xFFFF
                var localHeaderOffset = hb.getInt(42).toLong() and 0xFFFFFFFFL

                val nameBytes = ByteArray(nameLen)
                raf.readFully(nameBytes)
                val entryName = String(nameBytes, Charsets.UTF_8)

                if (entryName == targetEntryName) {
                    if (extraLen > 0 && (uncompSize == 0xFFFFFFFFL || compSize == 0xFFFFFFFFL || localHeaderOffset == 0xFFFFFFFFL)) {
                        val extraBytes = ByteArray(extraLen)
                        raf.readFully(extraBytes)
                        val parsed64 = parseZip64ExtraField(extraBytes, uncompSize, compSize, localHeaderOffset)
                        uncompSize = parsed64.first
                        compSize = parsed64.second
                        localHeaderOffset = parsed64.third
                    }
                    return@runCatching ZipEntryHeaderInfo(
                        name = entryName,
                        method = method,
                        compressedSize = compSize,
                        uncompressedSize = uncompSize,
                        localHeaderOffset = localHeaderOffset,
                        sliceStartOffset = sliceStart
                    )
                }
                val toSkip = extraLen + commentLen
                if (toSkip > 0) raf.skipBytes(toSkip)
            }
            null
        }.getOrNull()
    }

    private fun parseZip64ExtraField(
        extra: ByteArray,
        initialUncomp: Long,
        initialComp: Long,
        initialLfhOffset: Long
    ): Triple<Long, Long, Long> {
        var uncomp = initialUncomp
        var comp = initialComp
        var lfh = initialLfhOffset
        var pos = 0
        val bb = ByteBuffer.wrap(extra).order(ByteOrder.LITTLE_ENDIAN)
        while (pos + 4 <= extra.size) {
            val headerId = bb.getShort(pos).toInt() and 0xFFFF
            val dataSize = bb.getShort(pos + 2).toInt() and 0xFFFF
            pos += 4
            if (pos + dataSize > extra.size) break
            if (headerId == 0x0001) {
                var p = pos
                val end = pos + dataSize
                if (uncomp == 0xFFFFFFFFL && p + 8 <= end) {
                    uncomp = bb.getLong(p)
                    p += 8
                }
                if (comp == 0xFFFFFFFFL && p + 8 <= end) {
                    comp = bb.getLong(p)
                    p += 8
                }
                if (lfh == 0xFFFFFFFFL && p + 8 <= end) {
                    lfh = bb.getLong(p)
                }
                break
            }
            pos += dataSize
        }
        return Triple(uncomp, comp, lfh)
    }

    fun computeLocalDataOffset(raf: RandomAccessFile, sliceStart: Long, localHeaderOffset: Long): Long {
        if (localHeaderOffset < 0L) return -1L
        return runCatching {
            raf.seek(sliceStart + localHeaderOffset)
            val lfh = ByteArray(30)
            raf.readFully(lfh)
            val lb = ByteBuffer.wrap(lfh).order(ByteOrder.LITTLE_ENDIAN)
            if (lb.getInt(0) != 0x04034B50) return@runCatching -1L
            val lfhNameLen = lb.getShort(26).toInt() and 0xFFFF
            val lfhExtraLen = lb.getShort(28).toInt() and 0xFFFF
            sliceStart + localHeaderOffset + 30L + lfhNameLen + lfhExtraLen
        }.getOrDefault(-1L)
    }

    private class BoundedRafInputStream(
        private val raf: RandomAccessFile,
        private val startOffset: Long,
        private val length: Long
    ) : InputStream() {
        private var pos = 0L

        override fun read(): Int {
            if (pos >= length) return -1
            synchronized(raf) {
                raf.seek(startOffset + pos)
                val b = raf.read()
                if (b >= 0) pos++
                return b
            }
        }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (pos >= length) return -1
            val toRead = minOf(len.toLong(), length - pos).toInt()
            if (toRead <= 0) return -1
            synchronized(raf) {
                raf.seek(startOffset + pos)
                val r = raf.read(b, off, toRead)
                if (r > 0) pos += r
                return r
            }
        }

        override fun skip(n: Long): Long {
            if (n <= 0L || pos >= length) return 0L
            val skipped = minOf(n, length - pos)
            pos += skipped
            return skipped
        }
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val result = LinkedHashMap<String, String>()
        query.split("&").forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val k = URLDecoder.decode(pair.substring(0, eq), "UTF-8")
                val v = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                result[k] = v
            }
        }
        return result
    }

    private fun writeSimpleResponse(socket: Socket, status: String) {
        runCatching {
            val resp = "HTTP/1.1 $status\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
            socket.getOutputStream().write(resp.toByteArray(Charsets.US_ASCII))
            socket.getOutputStream().flush()
        }
    }

    private fun guessMimeType(name: String): String {
        return when (name.substringAfterLast(".", "").lowercase(Locale.US)) {
            "mp4", "m4v" -> "video/mp4"
            "mkv" -> "video/x-matroska"
            "webm" -> "video/webm"
            "avi" -> "video/x-msvideo"
            "mov" -> "video/quicktime"
            "3gp" -> "video/3gpp"
            "flv" -> "video/x-flv"
            "ts", "m2ts", "mts" -> "video/mp2t"
            "wmv" -> "video/x-ms-wmv"
            "mpg", "mpeg" -> "video/mpeg"
            "mp3" -> "audio/mpeg"
            "m4a", "aac" -> "audio/mp4"
            "wav" -> "audio/wav"
            "flac" -> "audio/flac"
            "ogg", "oga", "opus" -> "audio/ogg"
            else -> "application/octet-stream"
        }
    }

    /**
     * Discovers readable `.zip` files on device storage (including nested `.zip` archives inside `.zip`
     * up to depth 3) and lists contained video/audio items directly from ZIP headers without extracting.
     */
    fun scanZipArchivesForMedia(
        context: Context,
        targetMediaType: MediaType,
        supportedExtensions: Set<String>,
        existingById: Map<String, MediaItemEntity>
    ): List<MediaItemEntity> {
        val zipFiles = LinkedHashMap<String, File>()

        // 1. MediaStore Files query for .zip archives
        runCatching {
            val filesUri = MediaStore.Files.getContentUri("external")
            val projection = arrayOf(MediaStore.Files.FileColumns.DATA)
            val selection = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? OR ${MediaStore.Files.FileColumns.MIME_TYPE} = ?"
            val args = arrayOf("%.zip", "application/zip")
            context.contentResolver.query(filesUri, projection, selection, args, null)?.use { cursor ->
                val dataCol = cursor.getColumnIndex(MediaStore.Files.FileColumns.DATA)
                while (cursor.moveToNext() && zipFiles.size < 160) {
                    val path = if (dataCol != -1) cursor.getString(dataCol) else null
                    if (!path.isNullOrBlank() && path.endsWith(".zip", ignoreCase = true)) {
                        val f = File(path)
                        if (f.exists() && f.isFile && f.canRead() && !isIgnoredSystemZipPath(path)) {
                            zipFiles[f.absolutePath] = f
                        }
                    }
                }
            }
        }

        // 2. Direct quick scan of common user media/download folders (max depth 3)
        runCatching {
            val extRoot = Environment.getExternalStorageDirectory()
            if (extRoot != null && extRoot.exists() && extRoot.canRead()) {
                val rootsToCheck = listOf(
                    File(extRoot, Environment.DIRECTORY_DOWNLOADS),
                    File(extRoot, Environment.DIRECTORY_MOVIES),
                    File(extRoot, Environment.DIRECTORY_MUSIC),
                    File(extRoot, Environment.DIRECTORY_DCIM),
                    File(extRoot, Environment.DIRECTORY_DOCUMENTS),
                    File(extRoot, "KCPlayer"),
                    extRoot
                )
                for (dir in rootsToCheck) {
                    if (zipFiles.size >= 160) break
                    if (dir.exists() && dir.isDirectory && dir.canRead()) {
                        val maxDepth = if (dir == extRoot) 1 else 3
                        collectZipFiles(dir, maxDepth, zipFiles)
                    }
                }
            }
        }

        val discovered = mutableListOf<MediaItemEntity>()
        val md5 = runCatching { MessageDigest.getInstance("MD5") }.getOrNull()

        for (zipFile in zipFiles.values) {
            runCatching {
                val zipLastMod = zipFile.lastModified().takeIf { it > 0L } ?: System.currentTimeMillis()
                val rootLabel = zipFile.name.ifBlank { "Archive.zip" }
                RandomAccessFile(zipFile, "r").use { raf ->
                    scanZipSliceRecursive(
                        zipFile = zipFile,
                        raf = raf,
                        sliceStart = 0L,
                        sliceLen = raf.length(),
                        chainPrefix = "",
                        folderLabel = rootLabel,
                        zipLastMod = zipLastMod,
                        depth = 0,
                        targetMediaType = targetMediaType,
                        supportedExtensions = supportedExtensions,
                        existingById = existingById,
                        md5 = md5,
                        discovered = discovered
                    )
                }
            }
        }
        return discovered
    }

    private fun scanZipSliceRecursive(
        zipFile: File,
        raf: RandomAccessFile,
        sliceStart: Long,
        sliceLen: Long,
        chainPrefix: String,
        folderLabel: String,
        zipLastMod: Long,
        depth: Int,
        targetMediaType: MediaType,
        supportedExtensions: Set<String>,
        existingById: Map<String, MediaItemEntity>,
        md5: MessageDigest?,
        discovered: MutableList<MediaItemEntity>
    ) {
        val entries = listEntriesInSlice(raf, sliceStart, sliceLen, maxEntries = 300)
        var scannedCount = 0
        for (entry in entries) {
            if (scannedCount >= 250) break
            val entryName = entry.name
            if (entryName.isBlank() || entryName.endsWith("/")) continue
            if (entryName.startsWith("__MACOSX/", ignoreCase = true) || entryName.contains("/.")) continue
            val rawFileName = entryName.substringAfterLast('/')
            if (rawFileName.isBlank() || rawFileName.startsWith(".")) continue
            val ext = rawFileName.substringAfterLast('.', "").lowercase(Locale.US)
            val chainedEntry = if (chainPrefix.isEmpty()) entryName else "$chainPrefix$NESTED_DELIMITER$entryName"
            if (!isSafeEntryChain(chainedEntry)) continue

            // Recurse into nested .zip archives (both STORED and DEFLATED!)
            if (ext == "zip" && depth < MAX_NESTED_ZIP_DEPTH) {
                val nestedFolderLabel = "$folderLabel / $rawFileName"
                if (entry.method == ZipEntry.STORED && entry.uncompressedSize > 22L) {
                    val nestedOffset = computeLocalDataOffset(raf, sliceStart, entry.localHeaderOffset)
                    if (nestedOffset >= sliceStart && nestedOffset + entry.uncompressedSize <= sliceStart + sliceLen) {
                        scanZipSliceRecursive(
                            zipFile = zipFile,
                            raf = raf,
                            sliceStart = nestedOffset,
                            sliceLen = entry.uncompressedSize,
                            chainPrefix = chainedEntry,
                            folderLabel = nestedFolderLabel,
                            zipLastMod = zipLastMod,
                            depth = depth + 1,
                            targetMediaType = targetMediaType,
                            supportedExtensions = supportedExtensions,
                            existingById = existingById,
                            md5 = md5,
                            discovered = discovered
                        )
                    }
                } else if (entry.compressedSize in 22L..MAX_DEFLATED_NESTED_SCAN_BYTES) {
                    scanDeflatedNestedZip(
                        zipFile = zipFile,
                        chainedZipEntry = chainedEntry,
                        folderLabel = nestedFolderLabel,
                        zipLastMod = zipLastMod,
                        depth = depth + 1,
                        targetMediaType = targetMediaType,
                        supportedExtensions = supportedExtensions,
                        existingById = existingById,
                        md5 = md5,
                        discovered = discovered
                    )
                }
                continue
            }

            if (ext !in supportedExtensions) continue
            val uncompressedSize = entry.uncompressedSize.coerceAtLeast(entry.compressedSize)
            if (uncompressedSize in 1L..16_384L) continue

            scannedCount++
            discovered.add(
                buildZipMediaEntity(
                    zipFile = zipFile,
                    chainedEntry = chainedEntry,
                    rawFileName = rawFileName,
                    ext = ext,
                    folderLabel = folderLabel,
                    uncompressedSize = uncompressedSize,
                    zipLastMod = zipLastMod,
                    targetMediaType = targetMediaType,
                    existingById = existingById,
                    md5 = md5
                )
            )
        }
    }

    private fun scanDeflatedNestedZip(
        zipFile: File,
        chainedZipEntry: String,
        folderLabel: String,
        zipLastMod: Long,
        depth: Int,
        targetMediaType: MediaType,
        supportedExtensions: Set<String>,
        existingById: Map<String, MediaItemEntity>,
        md5: MessageDigest?,
        discovered: MutableList<MediaItemEntity>
    ) {
        val opened = openEntryStream(zipFile, chainedZipEntry) ?: return
        runCatching {
            opened.use { outer ->
                scanZipInputStreamRecursive(
                    zipFile = zipFile,
                    inputStream = outer.inputStream,
                    chainPrefix = chainedZipEntry,
                    folderLabel = folderLabel,
                    zipLastMod = zipLastMod,
                    depth = depth,
                    targetMediaType = targetMediaType,
                    supportedExtensions = supportedExtensions,
                    existingById = existingById,
                    md5 = md5,
                    discovered = discovered
                )
            }
        }
    }

    private fun scanZipInputStreamRecursive(
        zipFile: File,
        inputStream: InputStream,
        chainPrefix: String,
        folderLabel: String,
        zipLastMod: Long,
        depth: Int,
        targetMediaType: MediaType,
        supportedExtensions: Set<String>,
        existingById: Map<String, MediaItemEntity>,
        md5: MessageDigest?,
        discovered: MutableList<MediaItemEntity>
    ) {
        val zis = ZipInputStream(BufferedInputStream(inputStream, 65536))
        var scannedCount = 0
        while (scannedCount < 250) {
            val entry = runCatching { zis.nextEntry }.getOrNull() ?: break
            if (entry.isDirectory) continue
            val entryName = entry.name ?: continue
            if (entryName.startsWith("__MACOSX/", ignoreCase = true) || entryName.contains("/.")) continue
            val rawFileName = entryName.substringAfterLast('/')
            if (rawFileName.isBlank() || rawFileName.startsWith(".")) continue
            val ext = rawFileName.substringAfterLast('.', "").lowercase(Locale.US)
            val chainedEntry = "$chainPrefix$NESTED_DELIMITER$entryName"
            if (!isSafeEntryChain(chainedEntry)) continue

            if (ext == "zip" && depth < MAX_NESTED_ZIP_DEPTH) {
                val nestedFolderLabel = "$folderLabel / $rawFileName"
                scanZipInputStreamRecursive(
                    zipFile = zipFile,
                    inputStream = NonClosingInputStream(zis),
                    chainPrefix = chainedEntry,
                    folderLabel = nestedFolderLabel,
                    zipLastMod = zipLastMod,
                    depth = depth + 1,
                    targetMediaType = targetMediaType,
                    supportedExtensions = supportedExtensions,
                    existingById = existingById,
                    md5 = md5,
                    discovered = discovered
                )
                continue
            }

            if (ext !in supportedExtensions) continue
            val uncompressedSize = entry.size.coerceAtLeast(entry.compressedSize).coerceAtLeast(0L)
            if (uncompressedSize in 1L..16_384L) continue

            scannedCount++
            discovered.add(
                buildZipMediaEntity(
                    zipFile = zipFile,
                    chainedEntry = chainedEntry,
                    rawFileName = rawFileName,
                    ext = ext,
                    folderLabel = folderLabel,
                    uncompressedSize = uncompressedSize,
                    zipLastMod = zipLastMod,
                    targetMediaType = targetMediaType,
                    existingById = existingById,
                    md5 = md5
                )
            )
        }
    }

    private class NonClosingInputStream(private val delegate: InputStream) : InputStream() {
        override fun read(): Int = delegate.read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = delegate.read(b, off, len)
        override fun skip(n: Long): Long = delegate.skip(n)
        override fun close() { /* Keep parent ZipInputStream open */ }
    }

    private fun buildZipMediaEntity(
        zipFile: File,
        chainedEntry: String,
        rawFileName: String,
        ext: String,
        folderLabel: String,
        uncompressedSize: Long,
        zipLastMod: Long,
        targetMediaType: MediaType,
        existingById: Map<String, MediaItemEntity>,
        md5: MessageDigest?
    ): MediaItemEntity {
        val zipUri = buildZipMediaUri(zipFile.absolutePath, chainedEntry)
        val hashKey = hashId(md5, "${zipFile.absolutePath}!$chainedEntry")
        val prefix = if (targetMediaType == MediaType.VIDEO) "zip_video_" else "zip_audio_"
        val mediaId = "$prefix$hashKey"
        val existing = existingById[mediaId]
        val cleanTitle = rawFileName.substringBeforeLast('.').ifBlank { rawFileName }

        return MediaItemEntity(
            id = mediaId,
            title = cleanTitle,
            fileName = rawFileName,
            filePath = "${zipFile.absolutePath}$NESTED_DELIMITER$chainedEntry",
            folderName = folderLabel,
            uri = zipUri,
            mediaType = targetMediaType.name,
            durationMs = existing?.durationMs ?: 0L,
            sizeBytes = uncompressedSize.coerceAtLeast(0L),
            dateAdded = existing?.dateAdded ?: zipLastMod,
            dateModified = zipLastMod,
            resolution = if (targetMediaType == MediaType.VIDEO) "ZIP" else "ZIP Audio",
            format = "ZIP·${ext.uppercase(Locale.US)}",
            mimeType = guessMimeType(rawFileName),
            lastPositionMs = existing?.lastPositionMs ?: 0L,
            isFavorite = existing?.isFavorite ?: false,
            isWatched = existing?.isWatched ?: false,
            isHidden = existing?.isHidden ?: false,
            artist = if (targetMediaType == MediaType.AUDIO) folderLabel else "",
            album = if (targetMediaType == MediaType.AUDIO) "ZIP Archive" else "",
            artworkUri = existing?.artworkUri ?: ""
        )
    }

    private fun collectZipFiles(dir: File, depthRemaining: Int, out: MutableMap<String, File>) {
        if (depthRemaining < 0 || out.size >= 160) return
        val children = runCatching { dir.listFiles() }.getOrNull() ?: return
        for (child in children) {
            if (out.size >= 160) break
            val name = child.name
            if (name.startsWith(".")) continue
            if (child.isDirectory) {
                if (!isIgnoredSystemZipPath(child.absolutePath) && depthRemaining > 0) {
                    collectZipFiles(child, depthRemaining - 1, out)
                }
            } else if (child.isFile && name.endsWith(".zip", ignoreCase = true) && child.canRead() && child.length() > 1024L) {
                out[child.absolutePath] = child
            }
        }
    }

    private fun isIgnoredSystemZipPath(path: String): Boolean {
        val lower = path.lowercase(Locale.US)
        return lower.contains("/android/data") ||
            lower.contains("/android/obb") ||
            lower.contains("/.statuses") ||
            lower.contains("/.thumbnails") ||
            lower.contains("/.cache")
    }

    private fun hashId(md5: MessageDigest?, input: String): String {
        if (md5 == null) return input.hashCode().toUInt().toString(16)
        return runCatching {
            md5.reset()
            md5.digest(input.toByteArray(Charsets.UTF_8))
                .take(8)
                .joinToString("") { "%02x".format(it) }
        }.getOrDefault(input.hashCode().toUInt().toString(16))
    }
}
