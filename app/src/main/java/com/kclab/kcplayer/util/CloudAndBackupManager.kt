package com.kclab.kcplayer.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.kclab.kcplayer.data.model.MediaItem
import com.kclab.kcplayer.data.model.MediaType
import com.kclab.kcplayer.downloader.ProMediaParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.URI
import java.net.URLDecoder
import java.security.KeyStore
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

enum class CloudProviderType(val displayName: String) {
    GOOGLE_DRIVE("Google Drive"),
    WEBDAV("WebDAV Server"),
    DIRECT_CLOUD("Direct Cloud Folder")
}

data class CloudAccountConfig(
    val id: String,
    val name: String,
    val provider: CloudProviderType,
    val endpointUrl: String, // WebDAV base URL, Direct folder/M3U URL, or Google Drive Folder URL/ID
    val username: String = "",
    val secretToken: String = "", // WebDAV password or Google Drive OAuth Bearer / API key (encrypted at rest)
    val lastSyncedAtMs: Long = 0L,
    val indexedVideoCount: Int = 0,
    val indexedAudioCount: Int = 0
)

/**
 * Android Keystore AES-256-GCM helper for encrypting cloud credentials at rest.
 */
private object KeystoreSecretCipher {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "kc_player_cloud_vault_key_v1"

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val enc = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(iv.size + enc.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(enc, 0, combined, iv.size, enc.size)
            "enc:" + Base64.encodeToString(combined, Base64.NO_WRAP)
        }.getOrDefault("")
    }

    fun decrypt(encoded: String): String {
        if (encoded.isEmpty()) return ""
        if (!encoded.startsWith("enc:")) return ""
        return runCatching {
            val raw = Base64.decode(encoded.removePrefix("enc:"), Base64.NO_WRAP)
            if (raw.size <= 12) return ""
            val iv = raw.copyOfRange(0, 12)
            val ciphertext = raw.copyOfRange(12, raw.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrDefault("")
    }
}

/**
 * Cloud Storage Accounts manager (Google Drive, WebDAV, Direct Cloud Folders)
 * + 1-Tap Cloud Settings Backup & Restore (with Local JSON export/import fallback).
 */
object CloudAndBackupManager {

    private const val PREF_CLOUD_ACCOUNTS = "cloud_accounts_json_v1"
    private const val PREF_CLOUD_INDEXED_MEDIA = "cloud_indexed_media_v1"
    private const val PREF_LAST_BACKUP_MS = "cloud_last_backup_ms"
    private const val BACKUP_FILENAME = "kc_player_settings_backup.json"

    private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "mov", "avi", "ts", "m3u8", "flv", "m4v", "3gp", "wmv")
    private val AUDIO_EXTS = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(18, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    // Thread-safe cached auth headers keyed by normalized origin ("scheme://host:port")
    private val authHeadersCache = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()
    private const val GOOGLE_DRIVE_ORIGIN_KEY = "https://www.googleapis.com:443/drive/"

    internal fun normalizeOriginKey(rawUrl: String): String? {
        return runCatching {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase(Locale.US)?.takeIf { it.isNotBlank() } ?: return null
            val effectivePort = when {
                uri.port > 0 -> uri.port
                scheme == "https" -> 443
                else -> 80
            }
            "$scheme://$host:$effectivePort"
        }.getOrNull()
    }

    internal fun matchOriginHeaders(url: String, headersByKey: Map<String, Map<String, String>>): Map<String, String> {
        val origin = normalizeOriginKey(url) ?: return emptyMap()
        if (origin == "https://www.googleapis.com:443") {
            val path = runCatching { URI(url.trim()).rawPath.orEmpty() }.getOrDefault("")
            if (path.startsWith("/drive/")) {
                headersByKey[GOOGLE_DRIVE_ORIGIN_KEY]?.let { return it }
            }
        }
        return headersByKey[origin] ?: emptyMap()
    }

    internal fun isSafeBackupPrefKey(key: String): Boolean {
        if (key.isBlank()) return false
        if (key == PREF_CLOUD_ACCOUNTS || key == PREF_CLOUD_INDEXED_MEDIA) return false
        val lower = key.lowercase(Locale.US)
        val blockedSubstrings = listOf(
            "pin", "password", "secret", "token", "auth", "vault",
            "update_apk", "update_url", "custom_update", "key_hash"
        )
        return blockedSubstrings.none { lower.contains(it) }
    }

    fun isInternetAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    fun isCloudMediaItem(item: MediaItem): Boolean {
        return item.id.startsWith("cloud_") || item.filePath.startsWith("cloud://")
    }

    fun resolveHeadersForUrl(context: Context, url: String): Map<String, String> {
        if (authHeadersCache.isEmpty()) {
            rebuildAuthHeaderCache(loadAccounts(context))
        }
        return matchOriginHeaders(url, authHeadersCache)
    }

    fun loadAccounts(context: Context): List<CloudAccountConfig> {
        val prefs = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        val raw = prefs.getString(PREF_CLOUD_ACCOUNTS, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        val accounts = runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                CloudAccountConfig(
                    id = obj.getString("id"),
                    name = obj.getString("name"),
                    provider = runCatching { CloudProviderType.valueOf(obj.getString("provider")) }
                        .getOrDefault(CloudProviderType.DIRECT_CLOUD),
                    endpointUrl = obj.getString("endpointUrl"),
                    username = obj.optString("username", ""),
                    secretToken = KeystoreSecretCipher.decrypt(obj.optString("secretEnc", "")),
                    lastSyncedAtMs = obj.optLong("lastSyncedAtMs", 0L),
                    indexedVideoCount = obj.optInt("indexedVideoCount", 0),
                    indexedAudioCount = obj.optInt("indexedAudioCount", 0)
                )
            }
        }.getOrDefault(emptyList())
        rebuildAuthHeaderCache(accounts)
        return accounts
    }

    fun saveAccounts(context: Context, accounts: List<CloudAccountConfig>) {
        val arr = JSONArray()
        accounts.forEach { acc ->
            arr.put(JSONObject().apply {
                put("id", acc.id)
                put("name", acc.name)
                put("provider", acc.provider.name)
                put("endpointUrl", acc.endpointUrl)
                put("username", acc.username)
                put("secretEnc", KeystoreSecretCipher.encrypt(acc.secretToken))
                put("lastSyncedAtMs", acc.lastSyncedAtMs)
                put("indexedVideoCount", acc.indexedVideoCount)
                put("indexedAudioCount", acc.indexedAudioCount)
            })
        }
        context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_CLOUD_ACCOUNTS, arr.toString())
            .apply()
        rebuildAuthHeaderCache(accounts)
    }

    private fun rebuildAuthHeaderCache(accounts: List<CloudAccountConfig>) {
        val fresh = HashMap<String, Map<String, String>>()
        accounts.forEach { acc ->
            val headers = buildAuthHeaders(acc)
            if (headers.isNotEmpty()) {
                when (acc.provider) {
                    CloudProviderType.GOOGLE_DRIVE -> fresh[GOOGLE_DRIVE_ORIGIN_KEY] = headers
                    CloudProviderType.WEBDAV, CloudProviderType.DIRECT_CLOUD -> {
                        normalizeOriginKey(acc.endpointUrl)?.let { originKey ->
                            fresh[originKey] = headers
                        }
                    }
                }
            }
        }
        authHeadersCache.clear()
        authHeadersCache.putAll(fresh)
    }

    private fun buildAuthHeaders(account: CloudAccountConfig): Map<String, String> {
        return when (account.provider) {
            CloudProviderType.WEBDAV -> {
                if (account.username.isNotBlank() || account.secretToken.isNotBlank()) {
                    val creds = "${account.username}:${account.secretToken}".toByteArray(Charsets.UTF_8)
                    mapOf("Authorization" to "Basic ${Base64.encodeToString(creds, Base64.NO_WRAP)}")
                } else emptyMap()
            }
            CloudProviderType.GOOGLE_DRIVE -> {
                val token = account.secretToken.trim()
                if (token.isNotBlank() && !token.startsWith("AIza")) {
                    val bearer = if (token.startsWith("Bearer ", true)) token else "Bearer $token"
                    mapOf("Authorization" to bearer)
                } else emptyMap()
            }
            CloudProviderType.DIRECT_CLOUD -> {
                val token = account.secretToken.trim()
                if (token.isNotBlank()) {
                    if (account.username.isNotBlank()) {
                        val creds = "${account.username}:$token".toByteArray(Charsets.UTF_8)
                        mapOf("Authorization" to "Basic ${Base64.encodeToString(creds, Base64.NO_WRAP)}")
                    } else {
                        mapOf("Authorization" to if (token.startsWith("Bearer ", true)) token else "Bearer $token")
                    }
                } else emptyMap()
            }
        }
    }

    fun loadCachedCloudMedia(context: Context): List<MediaItem> {
        val raw = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .getString(PREF_CLOUD_INDEXED_MEDIA, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MediaItem(
                    id = o.getString("id"),
                    title = o.getString("title"),
                    fileName = o.optString("fileName", o.getString("title")),
                    filePath = o.optString("filePath", "cloud://remote"),
                    folderName = o.optString("folderName", "Cloud"),
                    uri = o.getString("uri"),
                    mediaType = if (o.optString("mediaType") == "AUDIO") MediaType.AUDIO else MediaType.VIDEO,
                    durationMs = o.optLong("durationMs", 0L),
                    sizeBytes = o.optLong("sizeBytes", 0L),
                    format = o.optString("format", "MP4"),
                    mimeType = o.optString("mimeType", "video/mp4"),
                    artist = o.optString("artist", ""),
                    album = o.optString("album", "Cloud Library"),
                    artworkUri = o.optString("artworkUri", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCachedCloudMedia(context: Context, items: List<MediaItem>) {
        val arr = JSONArray()
        items.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("title", m.title)
                put("fileName", m.fileName)
                put("filePath", m.filePath)
                put("folderName", m.folderName)
                put("uri", m.uri)
                put("mediaType", m.mediaType.name)
                put("durationMs", m.durationMs)
                put("sizeBytes", m.sizeBytes)
                put("format", m.format)
                put("mimeType", m.mimeType)
                put("artist", m.artist)
                put("album", m.album)
                put("artworkUri", m.artworkUri)
            })
        }
        context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putString(PREF_CLOUD_INDEXED_MEDIA, arr.toString())
            .apply()
    }

    /**
     * Indexes all connected cloud storage accounts (WebDAV PROPFIND, Google Drive API v3,
     * and Direct HTTP/S3/M3U cloud directories) and returns real remote video & audio items.
     */
    suspend fun syncAllCloudAccounts(context: Context): Result<Pair<List<CloudAccountConfig>, List<MediaItem>>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val accounts = loadAccounts(context)
                if (accounts.isEmpty()) {
                    saveCachedCloudMedia(context, emptyList())
                    return@runCatching emptyList<CloudAccountConfig>() to emptyList<MediaItem>()
                }

                val updatedAccounts = mutableListOf<CloudAccountConfig>()
                val allMedia = mutableListOf<MediaItem>()
                val now = System.currentTimeMillis()

                for (acc in accounts) {
                    val items = runCatching { indexSingleAccount(acc) }.getOrElse { err ->
                        AppLogger.log("ERROR", "CloudSync", "Account '${acc.name}' sync error: ${err.message}")
                        emptyList()
                    }
                    allMedia.addAll(items)
                    updatedAccounts.add(
                        acc.copy(
                            lastSyncedAtMs = now,
                            indexedVideoCount = items.count { it.mediaType == MediaType.VIDEO },
                            indexedAudioCount = items.count { it.mediaType == MediaType.AUDIO }
                        )
                    )
                }

                saveAccounts(context, updatedAccounts)
                saveCachedCloudMedia(context, allMedia)
                updatedAccounts to allMedia
            }
        }

    suspend fun testAndIndexAccount(account: CloudAccountConfig): Result<List<MediaItem>> =
        withContext(Dispatchers.IO) {
            runCatching { indexSingleAccount(account) }
        }

    private fun indexSingleAccount(account: CloudAccountConfig): List<MediaItem> {
        return when (account.provider) {
            CloudProviderType.WEBDAV -> indexWebDav(account)
            CloudProviderType.GOOGLE_DRIVE -> indexGoogleDrive(account)
            CloudProviderType.DIRECT_CLOUD -> indexDirectCloudFolder(account)
        }
    }

    private fun indexWebDav(account: CloudAccountConfig): List<MediaItem> {
        val safeUrl = ProMediaParser.validateHttpUrl(account.endpointUrl)
            ?: throw IllegalArgumentException("Invalid WebDAV URL")
        val headers = buildAuthHeaders(account)
        val propfindBody = """<?xml version="1.0" encoding="utf-8"?>
            <d:propfind xmlns:d="DAV:">
              <d:prop>
                <d:displayname/>
                <d:getcontentlength/>
                <d:getcontenttype/>
                <d:resourcetype/>
              </d:prop>
            </d:propfind>""".trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

        val req = Request.Builder()
            .url(safeUrl)
            .method("PROPFIND", propfindBody)
            .header("Depth", "1")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

        val xml = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 207) {
                throw IllegalStateException("WebDAV HTTP ${resp.code}")
            }
            resp.body?.string().orEmpty()
        }

        val baseUri = URI(safeUrl)
        val items = mutableListOf<MediaItem>()
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = true }
        val parser = factory.newPullParser().apply { setInput(StringReader(xml)) }

        var href = ""
        var displayName = ""
        var contentLength = 0L
        var contentType = ""
        var currentTag = ""

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> currentTag = parser.name.lowercase(Locale.US)
                XmlPullParser.TEXT -> {
                    val t = parser.text?.trim().orEmpty()
                    when (currentTag) {
                        "href" -> if (t.isNotBlank()) href = t
                        "displayname" -> if (t.isNotBlank()) displayName = t
                        "getcontentlength" -> contentLength = t.toLongOrNull() ?: contentLength
                        "getcontenttype" -> if (t.isNotBlank()) contentType = t
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name.equals("response", ignoreCase = true)) {
                        if (href.isNotBlank() && !href.endsWith("/")) {
                            val resolved = runCatching { baseUri.resolve(href).toString() }.getOrDefault(href)
                            val rawName = displayName.ifBlank {
                                runCatching { URLDecoder.decode(href.substringAfterLast('/'), "UTF-8") }.getOrDefault(href.substringAfterLast('/'))
                            }
                            buildCloudMediaItem(account, resolved, rawName, contentLength, contentType)?.let { items.add(it) }
                        }
                        href = ""
                        displayName = ""
                        contentLength = 0L
                        contentType = ""
                    }
                    currentTag = ""
                }
            }
            event = parser.next()
        }
        return items
    }

    private fun indexGoogleDrive(account: CloudAccountConfig): List<MediaItem> {
        val rawEndpoint = account.endpointUrl.trim()
        val folderId = extractGoogleDriveFolderId(rawEndpoint)
        val token = account.secretToken.trim()
        val query = buildString {
            append("trashed = false and (mimeType contains 'video/' or mimeType contains 'audio/')")
            if (!folderId.isNullOrBlank()) {
                append(" and '$folderId' in parents")
            }
        }
        val encodedQ = Uri.encode(query)
        val fields = Uri.encode("files(id,name,mimeType,size,thumbnailLink)")
        val urlBuilder = StringBuilder("https://www.googleapis.com/drive/v3/files?q=$encodedQ&fields=$fields&pageSize=100")
        val headers = mutableMapOf<String, String>()
        if (token.startsWith("AIza")) {
            urlBuilder.append("&key=").append(Uri.encode(token))
        } else if (token.isNotBlank()) {
            headers["Authorization"] = if (token.startsWith("Bearer ", true)) token else "Bearer $token"
        }

        val req = Request.Builder()
            .url(urlBuilder.toString())
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Google Drive API HTTP ${resp.code} — verify OAuth token or API key")
            }
            resp.body?.string().orEmpty()
        }

        val root = JSONObject(body)
        val files = root.optJSONArray("files") ?: return emptyList()
        val items = mutableListOf<MediaItem>()
        for (i in 0 until files.length()) {
            val f = files.getJSONObject(i)
            val id = f.optString("id")
            val name = f.optString("name")
            val mime = f.optString("mimeType")
            val size = f.optString("size").toLongOrNull() ?: 0L
            val thumb = f.optString("thumbnailLink", "")
            if (id.isBlank() || name.isBlank()) continue

            val streamUrl = if (token.startsWith("AIza")) {
                "https://www.googleapis.com/drive/v3/files/$id?alt=media&key=${Uri.encode(token)}"
            } else {
                "https://www.googleapis.com/drive/v3/files/$id?alt=media"
            }
            buildCloudMediaItem(account, streamUrl, name, size, mime, thumb)?.let { items.add(it) }
        }
        return items
    }

    private fun indexDirectCloudFolder(account: CloudAccountConfig): List<MediaItem> {
        val safeUrl = ProMediaParser.validateHttpUrl(account.endpointUrl)
            ?: throw IllegalArgumentException("Invalid Cloud Folder URL")
        val headers = buildAuthHeaders(account)
        val req = Request.Builder()
            .url(safeUrl)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) KCPlayer/1.0")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()

        val content = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("Cloud folder HTTP ${resp.code}")
            resp.body?.string().orEmpty()
        }

        val baseUri = URI(safeUrl)
        val items = mutableListOf<MediaItem>()
        val seen = mutableSetOf<String>()
        val trimmed = content.trim()

        // 1. JSON array or { items/files: [...] } catalog
        if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            runCatching {
                val arr = if (trimmed.startsWith("[")) JSONArray(trimmed)
                else JSONObject(trimmed).optJSONArray("files")
                    ?: JSONObject(trimmed).optJSONArray("items")
                    ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val u = o.optString("url").ifBlank { o.optString("uri") }
                    if (u.isBlank()) continue
                    val resolved = runCatching { baseUri.resolve(u).toString() }.getOrDefault(u)
                    val name = o.optString("title").ifBlank { o.optString("name") }.ifBlank { resolved.substringAfterLast('/') }
                    if (seen.add(resolved)) {
                        buildCloudMediaItem(
                            account,
                            resolved,
                            name,
                            o.optLong("size", 0L),
                            o.optString("mimeType", ""),
                            o.optString("thumbnail", "")
                        )?.let { items.add(it) }
                    }
                }
            }
            if (items.isNotEmpty()) return items
        }

        // 2. M3U / M3U8 cloud playlist
        if (trimmed.startsWith("#EXTM3U", ignoreCase = true) || safeUrl.lowercase(Locale.US).endsWith(".m3u") || safeUrl.lowercase(Locale.US).endsWith(".m3u8")) {
            var pendingTitle: String? = null
            trimmed.lines().map { it.trim() }.filter { it.isNotBlank() }.forEach { line ->
                if (line.startsWith("#EXTINF:", true)) {
                    pendingTitle = line.substringAfter(',', "").trim().takeIf { it.isNotBlank() }
                } else if (!line.startsWith("#")) {
                    val resolved = runCatching { baseUri.resolve(line).toString() }.getOrDefault(line)
                    if (ProMediaParser.validateHttpUrl(resolved) != null && seen.add(resolved)) {
                        val name = pendingTitle ?: resolved.substringAfterLast('/').substringBefore('?')
                        buildCloudMediaItem(account, resolved, name, 0L, "")?.let { items.add(it) }
                    }
                    pendingTitle = null
                }
            }
            if (items.isNotEmpty()) return items
        }

        // 3. S3 / R2 XML Bucket listing (<Key>...</Key>)
        if (trimmed.contains("<ListBucketResult", ignoreCase = true)) {
            val keyRegex = Regex("""<Key>([^<]+)</Key>""", RegexOption.IGNORE_CASE)
            keyRegex.findAll(trimmed).forEach { m ->
                val key = m.groupValues[1].trim()
                val resolved = runCatching { baseUri.resolve(key).toString() }.getOrDefault(key)
                if (seen.add(resolved)) {
                    buildCloudMediaItem(account, resolved, key.substringAfterLast('/'), 0L, "")?.let { items.add(it) }
                }
            }
            if (items.isNotEmpty()) return items
        }

        // 4. Apache / Nginx / rclone HTML Open Directory (<a href="...">)
        val hrefRegex = Regex("""href=["']([^"'#?]+)["']""", RegexOption.IGNORE_CASE)
        hrefRegex.findAll(trimmed).forEach { m ->
            val rawHref = m.groupValues[1].trim()
            if (rawHref.startsWith("..") || rawHref.endsWith("/")) return@forEach
            val resolved = runCatching { baseUri.resolve(rawHref).toString() }.getOrDefault(rawHref)
            if (ProMediaParser.validateHttpUrl(resolved) != null && seen.add(resolved)) {
                val decoded = runCatching { URLDecoder.decode(rawHref.substringAfterLast('/'), "UTF-8") }
                    .getOrDefault(rawHref.substringAfterLast('/'))
                buildCloudMediaItem(account, resolved, decoded, 0L, "")?.let { items.add(it) }
            }
        }
        return items
    }

    private fun buildCloudMediaItem(
        account: CloudAccountConfig,
        streamUrl: String,
        rawName: String,
        sizeBytes: Long,
        mimeType: String,
        artworkUri: String = ""
    ): MediaItem? {
        val ext = rawName.substringAfterLast('.', "").lowercase(Locale.US).ifBlank {
            streamUrl.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.US)
        }
        val lowerMime = mimeType.lowercase(Locale.US)
        val isAudio = lowerMime.startsWith("audio/") || ext in AUDIO_EXTS
        val isVideo = lowerMime.startsWith("video/") || ext in VIDEO_EXTS
        if (!isAudio && !isVideo) return null

        val cleanTitle = rawName.substringBeforeLast('.').ifBlank { rawName }
        val resolvedMime = mimeType.ifBlank { if (isAudio) "audio/*" else "video/*" }
        return MediaItem(
            id = "cloud_${account.id}_${streamUrl.hashCode()}",
            title = cleanTitle,
            fileName = rawName,
            filePath = "cloud://${account.provider.name.lowercase(Locale.US)}/${account.id}/$rawName",
            folderName = "Cloud • ${account.name}",
            uri = streamUrl,
            mediaType = if (isAudio) MediaType.AUDIO else MediaType.VIDEO,
            durationMs = 0L,
            sizeBytes = sizeBytes,
            format = ext.uppercase(Locale.US).ifBlank { if (isAudio) "AUDIO" else "VIDEO" },
            mimeType = resolvedMime,
            artist = if (isAudio) "Cloud • ${account.name}" else "",
            album = "Cloud • ${account.name}",
            artworkUri = artworkUri
        )
    }

    private fun extractGoogleDriveFolderId(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return null
        val match = Regex("""folders/([a-zA-Z0-9_-]{10,})""").find(trimmed)
        if (match != null) return match.groupValues[1]
        if (!trimmed.contains("/") && trimmed.length >= 10) return trimmed
        return null
    }

    // -------------------------------------------------------------
    // BACKUP & RESTORE ALL KC PLAYER SETTINGS (Cloud + Local JSON)
    // -------------------------------------------------------------
    fun buildSettingsBackupJson(context: Context, includeCloudAccounts: Boolean = true): String {
        val prefs = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        val prefsObj = JSONObject()
        val typesObj = JSONObject()

        prefs.all.forEach { (key, value) ->
            // Never export raw encrypted blobs or transient caches
            if (key == PREF_CLOUD_ACCOUNTS || key == PREF_CLOUD_INDEXED_MEDIA) return@forEach
            when (value) {
                is Boolean -> {
                    prefsObj.put(key, value)
                    typesObj.put(key, "boolean")
                }
                is Int -> {
                    prefsObj.put(key, value)
                    typesObj.put(key, "int")
                }
                is Long -> {
                    prefsObj.put(key, value)
                    typesObj.put(key, "long")
                }
                is Float -> {
                    prefsObj.put(key, value.toDouble())
                    typesObj.put(key, "float")
                }
                is String -> {
                    prefsObj.put(key, value)
                    typesObj.put(key, "string")
                }
                is Set<*> -> {
                    val arr = JSONArray()
                    value.filterIsInstance<String>().forEach { arr.put(it) }
                    prefsObj.put(key, arr)
                    typesObj.put(key, "stringSet")
                }
            }
        }

        val cloudArr = JSONArray()
        if (includeCloudAccounts) {
            loadAccounts(context).forEach { acc ->
                cloudArr.put(JSONObject().apply {
                    put("id", acc.id)
                    put("name", acc.name)
                    put("provider", acc.provider.name)
                    put("endpointUrl", acc.endpointUrl)
                    put("username", acc.username)
                })
            }
        }

        return JSONObject().apply {
            put("app", "KC Player")
            put("backupVersion", 1)
            put("exportedAtMs", System.currentTimeMillis())
            put("prefs", prefsObj)
            put("prefTypes", typesObj)
            put("cloudAccounts", cloudArr)
        }.toString(2)
    }

    fun restoreSettingsFromJson(context: Context, rawJson: String): Result<Int> {
        return runCatching {
            val root = JSONObject(rawJson)
            if (root.optString("app") != "KC Player") {
                throw IllegalArgumentException("File is not a valid KC Player backup")
            }
            val prefsObj = root.getJSONObject("prefs")
            val typesObj = root.optJSONObject("prefTypes") ?: JSONObject()
            val prefs = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            val editor = prefs.edit()
            var restoredKeys = 0

            val keys = prefsObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (!isSafeBackupPrefKey(key)) continue
                when (typesObj.optString(key)) {
                    "boolean" -> editor.putBoolean(key, prefsObj.getBoolean(key))
                    "int" -> editor.putInt(key, prefsObj.getInt(key))
                    "long" -> editor.putLong(key, prefsObj.getLong(key))
                    "float" -> editor.putFloat(key, prefsObj.getDouble(key).toFloat())
                    "string" -> editor.putString(key, prefsObj.getString(key))
                    "stringSet" -> {
                        val arr = prefsObj.getJSONArray(key)
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) set.add(arr.getString(i))
                        editor.putStringSet(key, set)
                    }
                    else -> {
                        val v = prefsObj.get(key)
                        when (v) {
                            is Boolean -> editor.putBoolean(key, v)
                            is Int -> editor.putInt(key, v)
                            is Long -> editor.putLong(key, v)
                            is Double -> editor.putFloat(key, v.toFloat())
                            is String -> editor.putString(key, v)
                        }
                    }
                }
                restoredKeys++
            }
            editor.apply()

            // Merge non-sensitive cloud account definitions (only preserving existing secrets if origin is unchanged)
            val cloudArr = root.optJSONArray("cloudAccounts")
            if (cloudArr != null && cloudArr.length() > 0) {
                val existingById = loadAccounts(context).associateBy { it.id }.toMutableMap()
                for (i in 0 until cloudArr.length()) {
                    val o = cloudArr.getJSONObject(i)
                    val id = o.optString("id").ifBlank { "cloud_${System.currentTimeMillis()}_$i" }
                    val provider = runCatching { CloudProviderType.valueOf(o.optString("provider")) }
                        .getOrDefault(CloudProviderType.DIRECT_CLOUD)
                    val importedEndpoint = o.optString("endpointUrl", "").trim()
                    if (provider != CloudProviderType.GOOGLE_DRIVE && normalizeOriginKey(importedEndpoint) == null) {
                        continue
                    }
                    val existing = existingById[id]
                    val sameOrigin = existing != null &&
                        existing.provider == provider &&
                        (provider == CloudProviderType.GOOGLE_DRIVE ||
                            normalizeOriginKey(existing.endpointUrl) == normalizeOriginKey(importedEndpoint))
                    val prevSecret = if (sameOrigin) existing?.secretToken.orEmpty() else ""
                    existingById[id] = CloudAccountConfig(
                        id = id,
                        name = o.optString("name", "Cloud Account"),
                        provider = provider,
                        endpointUrl = importedEndpoint,
                        username = o.optString("username", ""),
                        secretToken = prevSecret
                    )
                }
                saveAccounts(context, existingById.values.toList())
            }
            restoredKeys
        }
    }

    fun getLastBackupTimestamp(context: Context): Long =
        context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE).getLong(PREF_LAST_BACKUP_MS, 0L)

    /**
     * 1-Tap Cloud Backup over internet to the user's connected WebDAV / Direct Cloud endpoint
     * (HTTP PUT) or Google Drive multipart upload.
     */
    suspend fun uploadSettingsCloudBackup(context: Context, account: CloudAccountConfig): Result<Long> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!isInternetAvailable(context)) {
                    throw IllegalStateException("Internet connection required for Cloud Backup")
                }
                val jsonPayload = buildSettingsBackupJson(context)
                val headers = buildAuthHeaders(account)

                when (account.provider) {
                    CloudProviderType.WEBDAV, CloudProviderType.DIRECT_CLOUD -> {
                        val base = ProMediaParser.validateHttpUrl(account.endpointUrl)
                            ?: throw IllegalArgumentException("Invalid cloud endpoint URL")
                        val targetUrl = if (base.endsWith("/")) "$base$BACKUP_FILENAME" else "$base/$BACKUP_FILENAME"
                        val req = Request.Builder()
                            .url(targetUrl)
                            .put(jsonPayload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Cloud upload HTTP ${resp.code}")
                        }
                    }
                    CloudProviderType.GOOGLE_DRIVE -> {
                        if (headers["Authorization"].isNullOrBlank()) {
                            throw IllegalStateException("Google Drive OAuth access token required for upload")
                        }
                        val boundary = "kc_backup_${System.currentTimeMillis()}"
                        val meta = JSONObject().apply {
                            put("name", BACKUP_FILENAME)
                            put("mimeType", "application/json")
                            extractGoogleDriveFolderId(account.endpointUrl)?.let { fid ->
                                put("parents", JSONArray().put(fid))
                            }
                        }.toString()
                        val multipart = buildString {
                            append("--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n")
                            append(meta)
                            append("\r\n--$boundary\r\nContent-Type: application/json\r\n\r\n")
                            append(jsonPayload)
                            append("\r\n--$boundary--")
                        }
                        val req = Request.Builder()
                            .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
                            .post(multipart.toRequestBody("multipart/related; boundary=$boundary".toMediaType()))
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Drive upload HTTP ${resp.code}")
                        }
                    }
                }
                val now = System.currentTimeMillis()
                context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
                    .edit().putLong(PREF_LAST_BACKUP_MS, now).apply()
                now
            }
        }

    /**
     * 1-Tap Cloud Restore over internet from connected WebDAV / Direct Cloud or Google Drive.
     */
    suspend fun downloadAndRestoreCloudBackup(context: Context, account: CloudAccountConfig): Result<Int> =
        withContext(Dispatchers.IO) {
            runCatching {
                if (!isInternetAvailable(context)) {
                    throw IllegalStateException("Internet connection required for Cloud Restore")
                }
                val headers = buildAuthHeaders(account)
                val jsonText = when (account.provider) {
                    CloudProviderType.WEBDAV, CloudProviderType.DIRECT_CLOUD -> {
                        val base = ProMediaParser.validateHttpUrl(account.endpointUrl)
                            ?: throw IllegalArgumentException("Invalid cloud endpoint URL")
                        val targetUrl = if (base.endsWith("/")) "$base$BACKUP_FILENAME" else "$base/$BACKUP_FILENAME"
                        val req = Request.Builder()
                            .url(targetUrl)
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("No cloud backup found (HTTP ${resp.code})")
                            resp.body?.string().orEmpty()
                        }
                    }
                    CloudProviderType.GOOGLE_DRIVE -> {
                        val q = Uri.encode("name = '$BACKUP_FILENAME' and trashed = false")
                        val listReq = Request.Builder()
                            .url("https://www.googleapis.com/drive/v3/files?q=$q&orderBy=modifiedTime%20desc&pageSize=1&fields=files(id)")
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        val fileId = httpClient.newCall(listReq).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Drive search HTTP ${resp.code}")
                            val files = JSONObject(resp.body?.string().orEmpty()).optJSONArray("files")
                            files?.optJSONObject(0)?.optString("id").orEmpty()
                        }
                        if (fileId.isBlank()) throw IllegalStateException("No KC Player backup found on Google Drive")
                        val dlReq = Request.Builder()
                            .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                            .apply { headers.forEach { (k, v) -> header(k, v) } }
                            .build()
                        httpClient.newCall(dlReq).execute().use { resp ->
                            if (!resp.isSuccessful) throw IllegalStateException("Drive download HTTP ${resp.code}")
                            resp.body?.string().orEmpty()
                        }
                    }
                }
                restoreSettingsFromJson(context, jsonText).getOrThrow()
            }
        }
}
