package com.kclab.kcplayer.util

import android.content.Context
import android.media.MediaRouter
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import com.kclab.kcplayer.data.model.MediaItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom

data class DiscoveredCastDevice(
    val id: String,
    val name: String,
    val protocol: String, // "Google Cast" / "DLNA / UPnP" / "Wireless Display"
    val address: String,
    val description: String = ""
)

object LanShareAndCastHelper {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    @Volatile
    private var sharedItems: List<MediaItem> = emptyList()
    @Volatile
    private var activeSessionToken: String = ""

    private val _isServerRunning = MutableStateFlow(false)
    val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

    private val _serverUrl = MutableStateFlow("")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private fun generateSessionToken(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
        val rng = SecureRandom()
        return buildString(12) {
            repeat(12) {
                append(alphabet[rng.nextInt(alphabet.length)])
            }
        }
    }

    private fun escapeHtml(raw: String): String {
        return buildString(raw.length + 16) {
            raw.forEach { ch ->
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }
    }

    private fun sanitizeHeaderValue(raw: String, fallback: String): String {
        val clean = raw
            .replace("\r", "")
            .replace("\n", "")
            .replace("\"", "")
            .filter { it.code in 0x20..0x7E }
            .trim()
        return clean.ifBlank { fallback }
    }

    private fun tokenMatches(provided: String, expected: String): Boolean {
        if (provided.isEmpty() || expected.isEmpty()) return false
        return MessageDigest.isEqual(
            provided.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    fun getLocalWifiIpAddress(): String {
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("127.")) return ip
                    }
                }
            }
        }
        return "127.0.0.1"
    }

    private val serverScope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    fun startHttpShareServer(
        context: Context,
        scope: CoroutineScope,
        items: List<MediaItem>
    ) {
        stopHttpShareServer()
        sharedItems = items.toList()
        val sessionToken = generateSessionToken()
        activeSessionToken = sessionToken
        val preferredPort = 8899
        val ip = getLocalWifiIpAddress()

        serverJob = serverScope.launch(Dispatchers.IO) {
            runCatching {
                val socket = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(java.net.InetSocketAddress(preferredPort))
                    }
                }.getOrElse {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(java.net.InetSocketAddress(0))
                    }
                }
                val boundPort = socket.localPort
                serverSocket = socket
                _serverUrl.value = "http://$ip:$boundPort/s/$sessionToken"
                _isServerRunning.value = true
                AppLogger.log("INFO", "LanShare", "Protected HTTP Share server started at http://$ip:$boundPort (${items.size} items)")

                while (!socket.isClosed) {
                    val client = socket.accept()
                    serverScope.launch(Dispatchers.IO) {
                        runCatching { handleHttpClient(context.applicationContext, client) }
                    }
                }
            }.onFailure { err ->
                AppLogger.log("WARN", "LanShare", "HTTP Share server stopped: ${err.message}")
                _isServerRunning.value = false
            }
        }
    }

    fun stopHttpShareServer() {
        runCatching { serverSocket?.close() }
        serverSocket = null
        serverJob?.cancel()
        serverJob = null
        activeSessionToken = ""
        sharedItems = emptyList()
        _isServerRunning.value = false
        _serverUrl.value = ""
    }

    private fun handleHttpClient(context: Context, client: Socket) {
        client.use { sock ->
            sock.soTimeout = 15_000
            val reader = BufferedReader(InputStreamReader(sock.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase() ?: ""
            val rawTarget = parts.getOrNull(1) ?: "/"
            val rawPath = rawTarget.substringBefore("?")
            val rawQuery = rawTarget.substringAfter("?", "")
            val forceAttachment = rawQuery.contains("download=1")

            // Drain request headers with an upper bound and capture Range header for video/audio seeking
            var rangeHeader: String? = null
            var headerLines = 0
            var line = reader.readLine()
            while (!line.isNullOrBlank() && headerLines < 64) {
                if (line.startsWith("Range:", ignoreCase = true)) {
                    rangeHeader = line.substringAfter(":").trim()
                }
                headerLines++
                line = reader.readLine()
            }

            val out = sock.getOutputStream()
            if (method != "GET" && method != "HEAD") {
                val msg = "405 Method Not Allowed"
                val header = "HTTP/1.1 405 Method Not Allowed\r\nContent-Length: ${msg.length}\r\nConnection: close\r\n\r\n"
                out.write(header.toByteArray())
                out.write(msg.toByteArray())
                out.flush()
                return
            }

            val expectedToken = activeSessionToken
            val tokenPrefix = "/s/"
            val remainderAfterS = if (rawPath.startsWith(tokenPrefix)) rawPath.removePrefix(tokenPrefix) else ""
            val providedToken = remainderAfterS.substringBefore("/")
            val subPath = if (remainderAfterS.contains("/")) "/" + remainderAfterS.substringAfter("/") else "/"

            if (!tokenMatches(providedToken, expectedToken)) {
                val msg = "401 Unauthorized — scan the current QR code or copy the active share URL from KC Player."
                val msgBytes = msg.toByteArray(Charsets.UTF_8)
                val header = "HTTP/1.1 401 Unauthorized\r\n" +
                    "Content-Type: text/plain; charset=utf-8\r\n" +
                    "X-Content-Type-Options: nosniff\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Content-Length: ${msgBytes.size}\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(header.toByteArray())
                if (method == "GET") out.write(msgBytes)
                out.flush()
                return
            }

            val itemsSnapshot = sharedItems
            if (subPath.startsWith("/file/")) {
                val index = subPath.removePrefix("/file/").substringBefore("/").toIntOrNull()
                val item = index?.let { itemsSnapshot.getOrNull(it) }
                if (item == null) {
                    val msg = "404 File Not Found"
                    val header = "HTTP/1.1 404 Not Found\r\nX-Content-Type-Options: nosniff\r\nContent-Length: ${msg.length}\r\nConnection: close\r\n\r\n"
                    out.write(header.toByteArray())
                    if (method == "GET") out.write(msg.toByteArray())
                    out.flush()
                    return
                }
                val directFile = item.filePath.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.canRead() }
                val safeName = sanitizeHeaderValue(
                    item.fileName.ifBlank { "${item.title}.${item.format.lowercase()}" },
                    fallback = "kc_shared_media"
                )
                val mime = sanitizeHeaderValue(
                    item.mimeType,
                    fallback = "application/octet-stream"
                )
                val disposition = if (!forceAttachment && (mime.startsWith("video/") || mime.startsWith("audio/"))) {
                    "inline"
                } else {
                    "attachment"
                }

                if (directFile != null) {
                    val totalLen = directFile.length()
                    var start = 0L
                    var end = (totalLen - 1L).coerceAtLeast(0L)
                    var isPartial = false
                    if (!rangeHeader.isNullOrBlank() && rangeHeader.startsWith("bytes=", ignoreCase = true) && totalLen > 0L) {
                        val spec = rangeHeader.substringAfter("bytes=").substringBefore(",").trim()
                        val dashIdx = spec.indexOf('-')
                        if (dashIdx >= 0) {
                            val startStr = spec.substring(0, dashIdx).trim()
                            val endStr = spec.substring(dashIdx + 1).trim()
                            val parsedStart = startStr.toLongOrNull()
                            val parsedEnd = endStr.toLongOrNull()
                            if (parsedStart != null) {
                                start = parsedStart
                                end = parsedEnd?.coerceAtMost(totalLen - 1L) ?: (totalLen - 1L)
                                isPartial = true
                            } else if (parsedEnd != null && parsedEnd > 0L) {
                                start = (totalLen - parsedEnd).coerceAtLeast(0L)
                                end = totalLen - 1L
                                isPartial = true
                            }
                        }
                    }
                    if (isPartial && (start < 0L || start >= totalLen || end < start)) {
                        val header = "HTTP/1.1 416 Range Not Satisfiable\r\n" +
                            "Content-Range: bytes */$totalLen\r\n" +
                            "Connection: close\r\n\r\n"
                        out.write(header.toByteArray())
                        out.flush()
                        return
                    }
                    val contentLen = if (totalLen == 0L) 0L else (end - start + 1L)
                    val statusLine = if (isPartial) "HTTP/1.1 206 Partial Content" else "HTTP/1.1 200 OK"
                    val rangeRespHeader = if (isPartial) "Content-Range: bytes $start-$end/$totalLen\r\n" else ""
                    val respHeader = "$statusLine\r\n" +
                        "Content-Type: $mime\r\n" +
                        "Accept-Ranges: bytes\r\n" +
                        "X-Content-Type-Options: nosniff\r\n" +
                        "Cache-Control: no-store\r\n" +
                        rangeRespHeader +
                        "Content-Length: $contentLen\r\n" +
                        "Content-Disposition: $disposition; filename=\"$safeName\"\r\n" +
                        "Connection: close\r\n\r\n"
                    out.write(respHeader.toByteArray())
                    if (method == "GET" && contentLen > 0L) {
                        java.io.RandomAccessFile(directFile, "r").use { raf ->
                            raf.seek(start)
                            val buf = ByteArray(32 * 1024)
                            var remaining = contentLen
                            while (remaining > 0L) {
                                val toRead = minOf(remaining, buf.size.toLong()).toInt()
                                val read = raf.read(buf, 0, toRead)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                                remaining -= read
                            }
                        }
                    }
                    out.flush()
                } else {
                    val stream = context.contentResolver.openInputStream(Uri.parse(item.uri))
                    if (stream == null) {
                        val msg = "403 Cannot Read File"
                        val header = "HTTP/1.1 403 Forbidden\r\nX-Content-Type-Options: nosniff\r\nContent-Length: ${msg.length}\r\nConnection: close\r\n\r\n"
                        out.write(header.toByteArray())
                        if (method == "GET") out.write(msg.toByteArray())
                        out.flush()
                        return
                    }
                    stream.use { input ->
                        val respHeader = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: $mime\r\n" +
                            "X-Content-Type-Options: nosniff\r\n" +
                            "Cache-Control: no-store\r\n" +
                            "Content-Disposition: $disposition; filename=\"$safeName\"\r\n" +
                            "Connection: close\r\n\r\n"
                        out.write(respHeader.toByteArray())
                        if (method == "GET") {
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                out.write(buf, 0, read)
                            }
                        }
                        out.flush()
                    }
                }
            } else {
                val html = buildString {
                    append("<!DOCTYPE html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>")
                    append("<title>KC Player Share</title>")
                    append("<style>body{font-family:sans-serif;background:#121214;color:#F3F4F6;padding:20px;margin:0}h2{color:#4C8DFF}a{display:block;padding:12px;margin:8px 0;background:#1B1C20;color:#F3F4F6;text-decoration:none;border-radius:12px;border:1px solid #2A2C33}</style></head><body>")
                    append("<h2>KC Player Local Share</h2>")
                    if (itemsSnapshot.isEmpty()) {
                        append("<p>No files selected yet.</p>")
                    } else {
                        itemsSnapshot.forEachIndexed { idx, media ->
                            val label = escapeHtml("${media.title} (${media.format})")
                            append("<a href='/s/$expectedToken/file/$idx'>$label</a>")
                        }
                    }
                    append("</body></html>")
                }.toByteArray(Charsets.UTF_8)
                val header = "HTTP/1.1 200 OK\r\n" +
                    "Content-Type: text/html; charset=utf-8\r\n" +
                    "X-Content-Type-Options: nosniff\r\n" +
                    "Cache-Control: no-store\r\n" +
                    "Content-Length: ${html.size}\r\n" +
                    "Connection: close\r\n\r\n"
                out.write(header.toByteArray())
                if (method == "GET") out.write(html)
                out.flush()
            }
        }
    }

    suspend fun discoverCastAndDlnaDevices(context: Context): List<DiscoveredCastDevice> = withContext(Dispatchers.IO) {
        val found = mutableListOf<DiscoveredCastDevice>()
        val seenIds = mutableSetOf<String>()

        // 1. System MediaRouter routes (Cast, Wireless Display, Bluetooth audio receivers)
        withContext(Dispatchers.Main) {
            runCatching {
                val router = context.getSystemService(Context.MEDIA_ROUTER_SERVICE) as? MediaRouter
                if (router != null) {
                    val count = router.routeCount
                    for (i in 0 until count) {
                        val route = router.getRouteAt(i)
                        val name = route.name?.toString()?.trim().orEmpty()
                        if (name.isBlank()) continue
                        val desc = route.description?.toString().orEmpty()
                        val isRemoteDeviceType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                            route.deviceType != MediaRouter.RouteInfo.DEVICE_TYPE_UNKNOWN
                        val isRemote = isRemoteDeviceType ||
                            name.contains("TV", true) ||
                            name.contains("Cast", true) ||
                            desc.contains("Cast", true)
                        val protocol = when {
                            name.contains("Cast", true) || desc.contains("Cast", true) -> "Google Cast"
                            isRemote -> "Wireless Route"
                            else -> "System Output"
                        }
                        val id = "mr_${name}_$i"
                        if (seenIds.add(id)) {
                            found.add(
                                DiscoveredCastDevice(
                                    id = id,
                                    name = name,
                                    protocol = protocol,
                                    address = desc.ifBlank { "System Media Route" },
                                    description = if (route.isEnabled) "Ready" else "Unavailable"
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Real SSDP M-SEARCH UDP Multicast discovery for DLNA MediaRenderer & DIAL/Cast devices on LAN
        runCatching {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val lock = wifiManager?.createMulticastLock("kc_ssdp_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            try {
                val mSearch = (
                    "M-SEARCH * HTTP/1.1\r\n" +
                        "HOST: 239.255.255.250:1900\r\n" +
                        "MAN: \"ssdp:discover\"\r\n" +
                        "MX: 2\r\n" +
                        "ST: ssdp:all\r\n\r\n"
                    ).toByteArray()

                val socket = DatagramSocket().apply {
                    soTimeout = 1600
                    broadcast = true
                }
                socket.use { udp ->
                    val group = InetAddress.getByName("239.255.255.250")
                    udp.send(DatagramPacket(mSearch, mSearch.size, group, 1900))
                    val buf = ByteArray(2048)
                    val deadline = System.currentTimeMillis() + 1800L
                    while (System.currentTimeMillis() < deadline) {
                        val packet = DatagramPacket(buf, buf.size)
                        try {
                            udp.receive(packet)
                            val payload = String(packet.data, 0, packet.length, Charsets.UTF_8)
                            val stLine = payload.lines().firstOrNull { it.startsWith("ST:", true) }?.substringAfter(":")?.trim().orEmpty()
                            val serverLine = payload.lines().firstOrNull { it.startsWith("SERVER:", true) }?.substringAfter(":")?.trim().orEmpty()
                            val locLine = payload.lines().firstOrNull { it.startsWith("LOCATION:", true) }?.substringAfter(":")?.trim().orEmpty()
                            val hostIp = packet.address?.hostAddress ?: "LAN"
                            val isCast = stLine.contains("google.com:cast", true) || serverLine.contains("Chromecast", true)
                            val isDlna = stLine.contains("MediaRenderer", true) || stLine.contains("AVTransport", true) || stLine.contains("upnp", true)
                            if (isCast || isDlna || locLine.isNotBlank()) {
                                val id = "ssdp_${hostIp}_$stLine"
                                if (seenIds.add(id)) {
                                    found.add(
                                        DiscoveredCastDevice(
                                            id = id,
                                            name = serverLine.ifBlank { if (isCast) "Chromecast Device" else "DLNA Renderer ($hostIp)" },
                                            protocol = if (isCast) "Google Cast" else "DLNA / UPnP",
                                            address = locLine.ifBlank { hostIp },
                                            description = stLine.ifBlank { "UPnP Device" }
                                        )
                                    )
                                }
                            }
                        } catch (_: Exception) {
                            break
                        }
                    }
                }
            } finally {
                runCatching { lock?.release() }
            }
        }

        found
    }

    fun getAndroidVersionNote(): String = "Android ${Build.VERSION.RELEASE} • Wi-Fi ${getLocalWifiIpAddress()}"
}
