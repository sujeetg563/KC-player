package com.kclab.kcplayer.updater

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.kclab.kcplayer.AppUpdateInfo
import com.kclab.kcplayer.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

@Immutable
sealed class InAppUpdateTransferState {
    data object Idle : InAppUpdateTransferState()

    @Immutable
    data class Downloading(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val progress: Float,
        val speedBytesPerSec: Long
    ) : InAppUpdateTransferState()

    data object Verifying : InAppUpdateTransferState()

    @Immutable
    data class ReadyToInstall(
        val apkFilePath: String,
        val versionLabel: String,
        val sha256Verified: Boolean
    ) : InAppUpdateTransferState()

    @Immutable
    data class NeedsInstallPermission(
        val apkFilePath: String,
        val versionLabel: String,
        val sha256Verified: Boolean
    ) : InAppUpdateTransferState()

    @Immutable
    data class Error(
        val message: String
    ) : InAppUpdateTransferState()
}

/**
 * Self-contained GitHub APK In-App Updater for KC Player.
 * - Compares remote releases against real BuildConfig.VERSION_NAME / VERSION_CODE
 * - Picks the best matching APK for the device ABI (arm64-v8a / armeabi-v7a / universal)
 * - Streams APK downloads inside app cacheDir/app_updates with live progress & cancel support
 * - Verifies APK header, package name match, and optional SHA-256 digest before installing
 * - Launches the Android package installer directly via FileProvider (handling API 26+ permission)
 */
class InAppUpdaterManager(
    private val app: Application
) {
    companion object {
        private const val TAG = "KCInAppUpdater"
        private const val PREFS_NAME = "kc_player_prefs"
        private const val KEY_LAST_CHECK_MS = "last_app_update_check_ms"
        private const val AUTO_CHECK_INTERVAL_MS = 24L * 60L * 60L * 1000L
        private const val UPDATES_DIR_NAME = "app_updates"
        private const val GITHUB_LATEST_RELEASE_URL =
            "https://api.github.com/repos/sujeetg563/KC-Player/releases/latest"
        private val DEFAULT_VERSION_JSON_URLS = listOf(
            "https://raw.githubusercontent.com/sujeetg563/KC-Player/main/version.json",
            "https://raw.githubusercontent.com/sujeetg563/KC-Player/master/version.json"
        )
        private val TRUSTED_GITHUB_HOSTS = setOf(
            "github.com",
            "api.github.com",
            "raw.githubusercontent.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )
        private val SHA256_REGEX = Regex(
            pattern = """(?:sha[-_]?256\s*[:=]\s*)([a-fA-F0-9]{64})""",
            option = RegexOption.IGNORE_CASE
        )
    }

    private val _transferState = MutableStateFlow<InAppUpdateTransferState>(InAppUpdateTransferState.Idle)
    val transferState: StateFlow<InAppUpdateTransferState> = _transferState.asStateFlow()

    @Volatile
    private var downloadJob: Job? = null

    private val metadataClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val downloadClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun shouldRunAutoCheckNow(): Boolean {
        if (!hasActiveNetwork()) return false
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
        return System.currentTimeMillis() - lastCheck >= AUTO_CHECK_INTERVAL_MS
    }

    fun markCheckedNow() {
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK_MS, System.currentTimeMillis())
            .apply()
    }

    suspend fun fetchLatestUpdate(
        customJsonUrl: String = "",
        customDirectApkUrl: String = ""
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        val currentVersionName = BuildConfig.VERSION_NAME
        val currentVersionCode = BuildConfig.VERSION_CODE
        val userAgent = "KCPlayer/$currentVersionName (KC STUDIO LABS)"

        // 1. Check official GitHub Releases API
        val githubUpdate = fetchFromGitHubRelease(
            userAgent = userAgent,
            currentVersionName = currentVersionName,
            currentVersionCode = currentVersionCode,
            overrideApkUrl = customDirectApkUrl
        )
        if (githubUpdate != null) {
            markCheckedNow()
            return@withContext githubUpdate
        }

        // 2. Fallback to version.json (custom URL first if valid HTTPS, then default GitHub branches)
        val candidateUrls = buildList {
            val trimmedCustom = customJsonUrl.trim()
            if (trimmedCustom.isNotBlank() && isHttpsUrl(trimmedCustom)) {
                add(trimmedCustom)
            }
            DEFAULT_VERSION_JSON_URLS.forEach { url ->
                if (!contains(url)) add(url)
            }
        }

        for (manifestUrl in candidateUrls) {
            val jsonUpdate = fetchFromVersionJson(
                manifestUrl = manifestUrl,
                userAgent = userAgent,
                currentVersionName = currentVersionName,
                currentVersionCode = currentVersionCode,
                overrideApkUrl = customDirectApkUrl
            )
            if (jsonUpdate != null) {
                markCheckedNow()
                return@withContext jsonUpdate
            }
        }

        markCheckedNow()
        null
    }

    private fun fetchFromGitHubRelease(
        userAgent: String,
        currentVersionName: String,
        currentVersionCode: Int,
        overrideApkUrl: String
    ): AppUpdateInfo? {
        return try {
            val req = Request.Builder()
                .url(GITHUB_LATEST_RELEASE_URL)
                .header("User-Agent", userAgent)
                .header("Accept", "application/vnd.github+json")
                .build()

            metadataClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bodyStr = resp.body?.string().orEmpty()
                if (bodyStr.isBlank()) return null
                val json = JSONObject(bodyStr)
                if (json.optBoolean("draft", false)) return null

                val rawTag = json.optString("tag_name", "")
                    .removePrefix("v")
                    .removePrefix("V")
                    .trim()
                if (rawTag.isBlank()) return null

                val releaseNotes = json.optString("body", "").trim().ifBlank {
                    "• Performance improvements & stability fixes."
                }
                val expectedSha256 = extractSha256FromText(releaseNotes)

                val selectedAsset = selectBestApkAsset(json.optJSONArray("assets"))
                val finalApkUrl = overrideApkUrl.trim()
                    .takeIf { it.isNotBlank() && isHttpsUrl(it) }
                    ?: selectedAsset?.downloadUrl.orEmpty()

                if (finalApkUrl.isBlank() || !isHttpsUrl(finalApkUrl)) return null

                // GitHub Releases doesn't carry Android versionCode; compare by semantic version name
                if (!isRemoteVersionNewer(rawTag, 0, currentVersionName, currentVersionCode)) {
                    return null
                }

                AppUpdateInfo(
                    latestVersionName = rawTag,
                    latestVersionCode = currentVersionCode + 1,
                    releaseNotes = releaseNotes,
                    apkDownloadUrl = finalApkUrl,
                    companyName = "KC STUDIO LABS",
                    isUpdateAvailable = true,
                    expectedSha256 = expectedSha256,
                    apkSizeBytes = selectedAsset?.sizeBytes ?: 0L,
                    matchedAbi = selectedAsset?.abiLabel.orEmpty()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "GitHub release check skipped: ${e.message}")
            null
        }
    }

    private fun fetchFromVersionJson(
        manifestUrl: String,
        userAgent: String,
        currentVersionName: String,
        currentVersionCode: Int,
        overrideApkUrl: String
    ): AppUpdateInfo? {
        return try {
            val req = Request.Builder()
                .url(manifestUrl)
                .header("User-Agent", userAgent)
                .build()

            metadataClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)

                val remoteVersionName = json.optString("versionName", "")
                    .removePrefix("v")
                    .removePrefix("V")
                    .trim()
                val remoteVersionCode = json.optInt("versionCode", 0)
                if (!isRemoteVersionNewer(
                        remoteVersionName = remoteVersionName,
                        remoteVersionCode = remoteVersionCode,
                        currentVersionName = currentVersionName,
                        currentVersionCode = currentVersionCode
                    )
                ) {
                    return null
                }

                val abiUrls = json.optJSONObject("abiUrls")
                val pickedAbiPair = pickAbiUrlFromMap(abiUrls)
                val remoteApkUrl = overrideApkUrl.trim()
                    .takeIf { it.isNotBlank() && isHttpsUrl(it) }
                    ?: pickedAbiPair?.second
                    ?: json.optString("apkUrl", "").trim()

                if (remoteApkUrl.isBlank() || !isHttpsUrl(remoteApkUrl)) return null

                val remoteNotes = json.optString(
                    "releaseNotes",
                    "• Performance improvements & stability fixes."
                ).trim()
                val jsonSha = json.optString("sha256", "").trim()
                    .takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' } }
                    ?: extractSha256FromText(remoteNotes)

                AppUpdateInfo(
                    latestVersionName = remoteVersionName.ifBlank { "Build $remoteVersionCode" },
                    latestVersionCode = remoteVersionCode.coerceAtLeast(currentVersionCode + 1),
                    releaseNotes = remoteNotes,
                    apkDownloadUrl = remoteApkUrl,
                    companyName = "KC STUDIO LABS",
                    isUpdateAvailable = true,
                    expectedSha256 = jsonSha,
                    apkSizeBytes = json.optLong("apkSizeBytes", 0L).coerceAtLeast(0L),
                    matchedAbi = pickedAbiPair?.first.orEmpty()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "version.json check failed for $manifestUrl: ${e.message}")
            null
        }
    }

    private data class SelectedApkAsset(
        val downloadUrl: String,
        val sizeBytes: Long,
        val abiLabel: String
    )

    private fun selectBestApkAsset(assets: JSONArray?): SelectedApkAsset? {
        if (assets == null || assets.length() == 0) return null
        val supportedAbis = Build.SUPPORTED_ABIS.map { it.lowercase(Locale.US) }
        val primaryAbi = supportedAbis.firstOrNull().orEmpty()

        var best: SelectedApkAsset? = null
        var bestScore = Int.MIN_VALUE

        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val url = obj.optString("browser_download_url", "").trim()
            val size = obj.optLong("size", 0L).coerceAtLeast(0L)
            if (!name.endsWith(".apk", ignoreCase = true) || !isHttpsUrl(url)) continue

            val lowerName = name.lowercase(Locale.US)
            val (score, abiLabel) = scoreApkNameForDevice(lowerName, primaryAbi, supportedAbis)
            if (score > bestScore) {
                bestScore = score
                best = SelectedApkAsset(
                    downloadUrl = url,
                    sizeBytes = size,
                    abiLabel = abiLabel
                )
            }
        }
        return best
    }

    private fun scoreApkNameForDevice(
        lowerName: String,
        primaryAbi: String,
        supportedAbis: List<String>
    ): Pair<Int, String> {
        val mentionsArm64 = lowerName.contains("arm64") || lowerName.contains("v8a")
        val mentionsArmV7 = lowerName.contains("armeabi") || lowerName.contains("v7a")
        val mentionsX8664 = lowerName.contains("x86_64")
        val mentionsX86 = !mentionsX8664 && lowerName.contains("x86")
        val mentionsUniversal = lowerName.contains("universal")

        if (primaryAbi == "arm64-v8a" && mentionsArm64) return 100 to "arm64-v8a"
        if (primaryAbi == "armeabi-v7a" && mentionsArmV7) return 100 to "armeabi-v7a"
        if (primaryAbi == "x86_64" && mentionsX8664) return 100 to "x86_64"
        if (primaryAbi == "x86" && mentionsX86) return 100 to "x86"

        if (mentionsUniversal) return 80 to "universal"

        if ("arm64-v8a" in supportedAbis && mentionsArm64) return 70 to "arm64-v8a"
        if ("armeabi-v7a" in supportedAbis && mentionsArmV7) return 65 to "armeabi-v7a"
        if ("x86_64" in supportedAbis && mentionsX8664) return 60 to "x86_64"
        if ("x86" in supportedAbis && mentionsX86) return 55 to "x86"

        val hasAnyAbiTag = mentionsArm64 || mentionsArmV7 || mentionsX8664 || mentionsX86
        if (!hasAnyAbiTag) return 50 to "universal"

        // Mismatched ABI (e.g., x86 apk on arm64 phone) — deprioritize strongly
        return 5 to ""
    }

    private fun pickAbiUrlFromMap(abiUrls: JSONObject?): Pair<String, String>? {
        if (abiUrls == null) return null
        for (abi in Build.SUPPORTED_ABIS) {
            val candidate = abiUrls.optString(abi, "").trim()
            if (candidate.isNotBlank() && isHttpsUrl(candidate)) {
                return abi to candidate
            }
        }
        val universal = abiUrls.optString("universal", "").trim()
        if (universal.isNotBlank() && isHttpsUrl(universal)) {
            return "universal" to universal
        }
        return null
    }

    fun startDownloadAndInstall(
        scope: CoroutineScope,
        updateInfo: AppUpdateInfo,
        allowCustomHost: Boolean = false
    ) {
        val url = updateInfo.apkDownloadUrl.trim()
        if (!isHttpsUrl(url)) {
            _transferState.value = InAppUpdateTransferState.Error("Only secure HTTPS update links are allowed.")
            return
        }
        if (!allowCustomHost && !isTrustedGitHubHost(url)) {
            _transferState.value = InAppUpdateTransferState.Error("Untrusted update host blocked for security.")
            return
        }

        // If already downloaded & verified for this version, go straight to install
        val currentState = _transferState.value
        if (currentState is InAppUpdateTransferState.ReadyToInstall &&
            currentState.versionLabel == updateInfo.latestVersionName &&
            File(currentState.apkFilePath).exists()
        ) {
            triggerSystemInstaller(currentState.apkFilePath, currentState.versionLabel, currentState.sha256Verified)
            return
        }

        downloadJob?.cancel()
        downloadJob = scope.launch(Dispatchers.IO) {
            var tempFile: File? = null
            try {
                val updatesDir = getConfinedUpdatesDir()
                cleanupOldApks(updatesDir)

                val safeVersion = sanitizeVersionForFilename(updateInfo.latestVersionName)
                val targetFile = resolveConfinedFile(updatesDir, "kc_player_update_$safeVersion.apk")
                tempFile = resolveConfinedFile(updatesDir, "kc_player_update_$safeVersion.apk.tmp")

                _transferState.value = InAppUpdateTransferState.Downloading(
                    bytesDownloaded = 0L,
                    totalBytes = updateInfo.apkSizeBytes,
                    progress = 0f,
                    speedBytesPerSec = 0L
                )

                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "KCPlayer/${BuildConfig.VERSION_NAME} (KC STUDIO LABS)")
                    .build()

                downloadClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("Download failed (HTTP ${response.code})")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty update response")
                    val contentLength = body.contentLength().takeIf { it > 0L } ?: updateInfo.apkSizeBytes

                    val digest = if (updateInfo.expectedSha256.isNotBlank()) {
                        MessageDigest.getInstance("SHA-256")
                    } else null

                    var downloaded = 0L
                    var lastEmitMs = System.currentTimeMillis()
                    var lastSpeedCheckMs = lastEmitMs
                    var lastSpeedBytes = 0L
                    var currentSpeed = 0L
                    val buffer = ByteArray(32 * 1024)

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            while (true) {
                                if (!isActive) throw CancellationException("Download cancelled")
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                digest?.update(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                val speedElapsed = now - lastSpeedCheckMs
                                if (speedElapsed >= 500L) {
                                    currentSpeed = ((downloaded - lastSpeedBytes) * 1000L) / speedElapsed.coerceAtLeast(1L)
                                    lastSpeedCheckMs = now
                                    lastSpeedBytes = downloaded
                                }
                                if (now - lastEmitMs >= 120L) {
                                    val progress = if (contentLength > 0L) {
                                        (downloaded.toFloat() / contentLength.toFloat()).coerceIn(0f, 1f)
                                    } else -1f
                                    _transferState.value = InAppUpdateTransferState.Downloading(
                                        bytesDownloaded = downloaded,
                                        totalBytes = contentLength,
                                        progress = progress,
                                        speedBytesPerSec = currentSpeed
                                    )
                                    lastEmitMs = now
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded <= 0L) {
                        throw IllegalStateException("Downloaded file is empty")
                    }

                    _transferState.value = InAppUpdateTransferState.Verifying

                    // 1. Verify ZIP/APK magic bytes ("PK\u0003\u0004")
                    if (!hasValidApkHeader(tempFile)) {
                        throw IllegalStateException("Downloaded file is not a valid APK package")
                    }

                    // 2. Verify SHA-256 checksum if published by release
                    var shaVerified = false
                    if (digest != null && updateInfo.expectedSha256.isNotBlank()) {
                        val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                        if (!actualHash.equals(updateInfo.expectedSha256, ignoreCase = true)) {
                            throw IllegalStateException("Security check failed: APK checksum mismatch")
                        }
                        shaVerified = true
                    }

                    // 3. Verify package name matches KC Player
                    val archiveInfo = getArchivePackageInfo(tempFile.absolutePath)
                    if (archiveInfo == null || archiveInfo.packageName != app.packageName) {
                        throw IllegalStateException("Invalid APK package for KC Player")
                    }

                    // 4. Verify signing certificate matches currently installed KC Player build
                    if (!verifyApkSignerMatchesInstalled(tempFile.absolutePath)) {
                        throw IllegalStateException("Security check failed: APK signature does not match installed app")
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!tempFile.renameTo(targetFile)) {
                        tempFile.copyTo(targetFile, overwrite = true)
                        tempFile.delete()
                    }
                    tempFile = null

                    withContext(Dispatchers.Main) {
                        triggerSystemInstaller(
                            apkFilePath = targetFile.absolutePath,
                            versionLabel = updateInfo.latestVersionName,
                            sha256Verified = shaVerified
                        )
                    }
                }
            } catch (ce: CancellationException) {
                runCatching { tempFile?.delete() }
                _transferState.value = InAppUpdateTransferState.Idle
            } catch (e: Exception) {
                runCatching { tempFile?.delete() }
                Log.e(TAG, "In-app update download failed", e)
                _transferState.value = InAppUpdateTransferState.Error(
                    e.message?.take(140) ?: "Unable to download update. Please check your internet connection."
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _transferState.value = InAppUpdateTransferState.Idle
    }

    fun resetTransferState() {
        if (downloadJob?.isActive != true) {
            _transferState.value = InAppUpdateTransferState.Idle
        }
    }

    fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { app.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
        } else {
            true
        }
    }

    fun openUnknownSourcesSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${app.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                app.startActivity(intent)
            }.onFailure {
                Log.e(TAG, "Unable to open install unknown apps settings", it)
            }
        }
    }

    /**
     * Called on Activity resume so if the user just granted "Allow from this source",
     * we automatically transition from NeedsInstallPermission -> ReadyToInstall and launch installer.
     */
    fun onHostResumed() {
        val state = _transferState.value
        if (state is InAppUpdateTransferState.NeedsInstallPermission && canRequestPackageInstalls()) {
            triggerSystemInstaller(state.apkFilePath, state.versionLabel, state.sha256Verified)
        }
    }

    fun installDownloadedApkIfReady() {
        when (val state = _transferState.value) {
            is InAppUpdateTransferState.ReadyToInstall -> {
                triggerSystemInstaller(state.apkFilePath, state.versionLabel, state.sha256Verified)
            }
            is InAppUpdateTransferState.NeedsInstallPermission -> {
                if (canRequestPackageInstalls()) {
                    triggerSystemInstaller(state.apkFilePath, state.versionLabel, state.sha256Verified)
                } else {
                    openUnknownSourcesSettings()
                }
            }
            else -> Unit
        }
    }

    private fun triggerSystemInstaller(
        apkFilePath: String,
        versionLabel: String,
        sha256Verified: Boolean
    ) {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || !apkFile.isFile) {
            _transferState.value = InAppUpdateTransferState.Error("Update file missing. Please download again.")
            return
        }

        // Verify file remains confined inside our app_updates cache directory
        val updatesDir = getConfinedUpdatesDir()
        val canonicalDir = updatesDir.canonicalPath + File.separator
        if (!apkFile.canonicalPath.startsWith(canonicalDir)) {
            _transferState.value = InAppUpdateTransferState.Error("Invalid update file path.")
            return
        }

        if (!canRequestPackageInstalls()) {
            _transferState.value = InAppUpdateTransferState.NeedsInstallPermission(
                apkFilePath = apkFile.absolutePath,
                versionLabel = versionLabel,
                sha256Verified = sha256Verified
            )
            return
        }

        _transferState.value = InAppUpdateTransferState.ReadyToInstall(
            apkFilePath = apkFile.absolutePath,
            versionLabel = versionLabel,
            sha256Verified = sha256Verified
        )

        try {
            val contentUri = FileProvider.getUriForFile(
                app,
                "${app.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(installIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch system package installer", e)
            _transferState.value = InAppUpdateTransferState.Error(
                "Unable to open Android installer: ${e.message ?: "Unknown error"}"
            )
        }
    }

    private fun getConfinedUpdatesDir(): File {
        val dir = File(app.cacheDir, UPDATES_DIR_NAME)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    private fun resolveConfinedFile(baseDir: File, fileName: String): File {
        val candidate = File(baseDir, fileName).canonicalFile
        val baseCanonical = baseDir.canonicalPath + File.separator
        if (!candidate.path.startsWith(baseCanonical)) {
            throw SecurityException("Update file escaped updates directory")
        }
        return candidate
    }

    private fun cleanupOldApks(updatesDir: File) {
        runCatching {
            updatesDir.listFiles()?.forEach { file ->
                if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".tmp"))) {
                    file.delete()
                }
            }
        }
    }

    private fun sanitizeVersionForFilename(version: String): String {
        val cleaned = version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        return cleaned.ifBlank { "latest" }.take(32)
    }

    private fun hasValidApkHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 4) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(4)
                fis.read(header) == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    private fun getArchivePackageInfo(apkPath: String) = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.packageManager.getPackageArchiveInfo(
                apkPath,
                PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            app.packageManager.getPackageArchiveInfo(apkPath, 0)
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun getSigningCertDigests(pkgInfo: android.content.pm.PackageInfo?): Set<String> {
        if (pkgInfo == null) return emptySet()
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners else signingInfo.signingCertificateHistory
        } else {
            pkgInfo.signatures
        } ?: return emptySet()
        return sigs.mapNotNull { sig ->
            runCatching {
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                    .joinToString("") { "%02x".format(it) }
            }.getOrNull()
        }.toSet()
    }

    @Suppress("DEPRECATION")
    private fun verifyApkSignerMatchesInstalled(apkPath: String): Boolean {
        val pm = app.packageManager
        val installedInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    app.packageName,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(app.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageInfo(app.packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                )
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()

        val installedCerts = getSigningCertDigests(installedInfo)
        val archiveCerts = getSigningCertDigests(archiveInfo)
        // If the platform returned signing certs for both packages, require at least one shared signer
        if (installedCerts.isNotEmpty() && archiveCerts.isNotEmpty()) {
            return installedCerts.intersect(archiveCerts).isNotEmpty()
        }
        return true
    }

    private fun hasActiveNetwork(): Boolean {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    internal fun isHttpsUrl(url: String): Boolean {
        val parsed = runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return parsed.scheme.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
    }

    internal fun isTrustedGitHubHost(url: String): Boolean {
        val host = runCatching { Uri.parse(url).host?.lowercase(Locale.US) }.getOrNull() ?: return false
        return host in TRUSTED_GITHUB_HOSTS ||
            host.endsWith(".githubusercontent.com") ||
            host.endsWith(".github.com")
    }

    private fun extractSha256FromText(text: String): String {
        val match = SHA256_REGEX.find(text) ?: return ""
        return match.groupValues.getOrNull(1)?.lowercase(Locale.US).orEmpty()
    }

    internal fun isRemoteVersionNewer(
        remoteVersionName: String,
        remoteVersionCode: Int,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): Boolean {
        if (remoteVersionCode > 0 && remoteVersionCode > currentVersionCode) {
            return true
        }
        val remoteParts = parseSemanticParts(remoteVersionName)
        val currentParts = parseSemanticParts(currentVersionName)
        if (remoteParts.isEmpty()) return false
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    private fun parseSemanticParts(version: String): List<Int> {
        val cleaned = version
            .removePrefix("v")
            .removePrefix("V")
            .trim()
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.').mapNotNull { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull()
        }
    }
}
