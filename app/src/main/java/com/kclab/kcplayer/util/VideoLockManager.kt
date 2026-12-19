package com.kclab.kcplayer.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.kclab.kcplayer.data.model.MediaItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.CipherOutputStream
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

data class VideoLockRule(
    val videoId: String,
    val maxPlays: Int = 0,          // 0 = unlimited
    val remainingPlays: Int = 0,
    val expiresAtMs: Long = 0L,     // 0 = never expires
    val lockedAtMs: Long = System.currentTimeMillis()
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (expiresAtMs > 0L && nowMs >= expiresAtMs) return true
        if (maxPlays > 0 && remainingPlays <= 0) return true
        return false
    }
}

/**
 * Complete AES-256-CTR Video Lock & Private Vault Encryption Manager:
 *
 * 1. Locked Videos remain visible in the normal Video list without a thumbnail (Lock format).
 * 2. The original video file is AES-256-CTR encrypted into private app storage (`.kcenc`) and
 *    replaced on disk with a playable 4-second H.264 MP4 instruction notice video (stamped with
 *    `KC_PLAYER_PROTECTED_VIDEO` trailer) so ANY external video player (VLC, Gallery,
 *    Google Photos) plays the visual instruction screen telling the user:
 *    "THIS VIDEO IS PASSWORD PROTECTED. Open it in KC Player and provide a correct password to play."
 * 3. Any external thumbnailer only sees the password-protected notice frame, and KC Player blocks
 *    all thumbnails for locked videos.
 * 4. Syncs with Self-Destruct features (optional expiry timer and play-count limit on locked videos,
 *    shared password verification, and default `.kcsecure` encryption when sharing any locked file).
 * 5. Provides full AES-256-CTR file encryption and decryption for Private Vault (`hideVideo` / `unhideVideo`).
 */
object VideoLockManager {

    private const val PREFS_NAME = "kc_video_lock_prefs"
    private const val KEY_PASSWORD_HASH = "video_lock_password_sha256"
    private const val KEY_LOCKED_IDS_JSON = "locked_video_ids_json"
    private const val KEY_LOCK_RULES_JSON = "locked_video_rules_json"
    private const val HEADER_BACKUP_DIR = "video_lock_headers"
    private const val VAULT_TEMP_PLAY_DIR = "vault_playback_cache"
    private const val HEADER_LOCK_SIZE = 65536 // 64 KB fallback

    private const val TRAILER_MAGIC = "KC_PLAYER_PROTECTED_VIDEO_V2"
    private val PROTECTION_MAGIC_HEADER: ByteArray =
        ("KC_PLAYER_PROTECTED_VIDEO\n" +
            "ERROR: This video is password protected. Open it in KC Player and provide a correct password.\n" +
            "Kripya please ise KC Player mein open karein aur sahi password dalein.\n")
            .toByteArray(StandardCharsets.UTF_8)

    private val VAULT_ENCRYPTED_MAGIC: ByteArray =
        "KCVAULT_AES256_V1".toByteArray(StandardCharsets.UTF_8)
    private val VAULT_ENCRYPTED_MAGIC_V2: ByteArray =
        "KCVAULT_AES256_V2".toByteArray(StandardCharsets.UTF_8)
    private const val VAULT_KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val VAULT_KEYSTORE_ALIAS = "kc_player_video_vault_aes_v2"
    private const val VAULT_IV_BYTES = 16

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun headerDir(context: Context): File =
        File(context.filesDir, HEADER_BACKUP_DIR).apply { if (!exists()) mkdirs() }

    private fun safeIdFor(videoId: String): String =
        videoId.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun headerBackupFile(context: Context, videoId: String): File =
        File(headerDir(context), "${safeIdFor(videoId)}.hdr")

    private fun encryptedPayloadFile(context: Context, videoId: String): File =
        File(headerDir(context), "${safeIdFor(videoId)}.kcenc")

    private fun metaFileFor(context: Context, videoId: String): File =
        File(headerDir(context), "${safeIdFor(videoId)}.json")

    fun hasPasswordSet(context: Context): Boolean {
        return VaultPinSecurity.hasPinConfigured(context)
    }

    fun setPassword(context: Context, rawPassword: String) {
        val clean = rawPassword.trim()
        if (clean.isEmpty()) return
        VaultPinSecurity.setPin(context, clean)
    }

    fun verifyPassword(context: Context, inputPassword: String): Boolean {
        return VaultPinSecurity.verifyPin(context, inputPassword)
    }

    @Volatile
    private var cachedLockedIds: Set<String>? = null

    fun getLockedVideoIds(context: Context): Set<String> {
        cachedLockedIds?.let { return it }
        val raw = prefs(context).getString(KEY_LOCKED_IDS_JSON, "").orEmpty()
        if (raw.isBlank()) {
            cachedLockedIds = emptySet()
            return emptySet()
        }
        val parsed = runCatching {
            val arr = JSONArray(raw)
            val set = mutableSetOf<String>()
            for (i in 0 until arr.length()) {
                val id = arr.optString(i, "")
                if (id.isNotBlank()) set.add(id)
            }
            set.toSet()
        }.getOrDefault(emptySet())
        cachedLockedIds = parsed
        return parsed
    }

    private fun saveLockedVideoIds(context: Context, ids: Set<String>) {
        cachedLockedIds = ids.toSet()
        val arr = JSONArray()
        ids.forEach { arr.put(it) }
        prefs(context).edit()
            .putString(KEY_LOCKED_IDS_JSON, arr.toString())
            .apply()
    }

    fun getLockRules(context: Context): Map<String, VideoLockRule> {
        val raw = prefs(context).getString(KEY_LOCK_RULES_JSON, "").orEmpty()
        if (raw.isBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, VideoLockRule>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val item = obj.optJSONObject(k) ?: continue
                map[k] = VideoLockRule(
                    videoId = k,
                    maxPlays = item.optInt("maxPlays", 0),
                    remainingPlays = item.optInt("remainingPlays", 0),
                    expiresAtMs = item.optLong("expiresAtMs", 0L),
                    lockedAtMs = item.optLong("lockedAtMs", 0L)
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun saveLockRules(context: Context, rules: Map<String, VideoLockRule>) {
        val obj = JSONObject()
        rules.forEach { (k, rule) ->
            obj.put(
                k,
                JSONObject().apply {
                    put("maxPlays", rule.maxPlays)
                    put("remainingPlays", rule.remainingPlays)
                    put("expiresAtMs", rule.expiresAtMs)
                    put("lockedAtMs", rule.lockedAtMs)
                }
            )
        }
        prefs(context).edit().putString(KEY_LOCK_RULES_JSON, obj.toString()).apply()
    }

    fun getLockRuleForVideo(context: Context, videoId: String): VideoLockRule? {
        return getLockRules(context)[videoId]
    }

    /**
     * Checks and consumes 1 play if a synced Self-Destruct rule is configured on this locked video.
     * Returns pair(allowedToPlay, statusMessage).
     */
    fun checkAndConsumePlayRule(context: Context, videoId: String): Pair<Boolean, String?> {
        val rules = getLockRules(context).toMutableMap()
        val rule = rules[videoId] ?: return true to null
        val now = System.currentTimeMillis()
        if (rule.expiresAtMs > 0L && now >= rule.expiresAtMs) {
            return false to "This locked video's self-destruct timer has expired."
        }
        if (rule.maxPlays > 0) {
            if (rule.remainingPlays <= 0) {
                return false to "Play limit reached (0/${rule.maxPlays} plays left)."
            }
            val nextRemaining = (rule.remainingPlays - 1).coerceAtLeast(0)
            rules[videoId] = rule.copy(remainingPlays = nextRemaining)
            saveLockRules(context, rules)
            return true to "$nextRemaining/${rule.maxPlays} plays remaining"
        }
        return true to null
    }

    /**
     * Zero-disk-I/O lock check safe for UI composition and fast LazyColumn/LazyGrid scrolling.
     */
    fun isVideoIdLockedFast(context: Context, videoId: String): Boolean {
        return videoId in getLockedVideoIds(context)
    }

    fun isVideoLocked(context: Context, videoId: String, filePath: String = ""): Boolean {
        if (videoId in getLockedVideoIds(context)) return true
        if (filePath.isNotBlank()) {
            val f = File(filePath)
            if (f.exists() && isFileHeaderScrambled(f)) return true
        }
        return false
    }

    fun isFileHeaderScrambled(file: File): Boolean {
        if (!file.exists() || !file.canRead() || file.length() < 32L) return false
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                val prefix = ByteArray(25)
                val read = raf.read(prefix)
                if (read >= 25) {
                    val str = String(prefix, StandardCharsets.UTF_8)
                    if (str.startsWith("KC_PLAYER_PROTECTED_VIDEO")) return@use true
                }
                val len = raf.length()
                val trailerBytes = TRAILER_MAGIC.toByteArray(StandardCharsets.UTF_8)
                if (len >= trailerBytes.size + 16) {
                    raf.seek(len - trailerBytes.size)
                    val tail = ByteArray(trailerBytes.size)
                    raf.readFully(tail)
                    if (String(tail, StandardCharsets.UTF_8) == TRAILER_MAGIC) return@use true
                }
                false
            }
        }.getOrDefault(false)
    }

    /**
     * Locks a video in-place:
     * 1. Marks its ID in lockedVideoIds and stores optional synced Self-Destruct expiry/play-count rules.
     * 2. AES-256-CTR encrypts the original video into private storage (`.kcenc`) and replaces the
     *    public file on disk with a playable 4-second instruction MP4 video so external apps display
     *    the instruction to open in KC Player and provide the password.
     */
    fun lockVideo(
        context: Context,
        video: MediaItem,
        expiryDurationMs: Long = 0L,
        maxPlays: Int = 0
    ): Boolean {
        val protectedOk = protectFileOnDisk(context, video.id, video.filePath)
        if (!protectedOk) {
            return false
        }
        val current = getLockedVideoIds(context).toMutableSet()
        current.add(video.id)
        saveLockedVideoIds(context, current)

        val rules = getLockRules(context).toMutableMap()
        if (expiryDurationMs > 0L || maxPlays > 0) {
            val now = System.currentTimeMillis()
            rules[video.id] = VideoLockRule(
                videoId = video.id,
                maxPlays = maxPlays.coerceAtLeast(0),
                remainingPlays = maxPlays.coerceAtLeast(0),
                expiresAtMs = if (expiryDurationMs > 0L) now + expiryDurationMs else 0L,
                lockedAtMs = now
            )
        } else {
            rules.remove(video.id)
        }
        saveLockRules(context, rules)
        return true
    }

    /**
     * Permanently unlocks a video and decrypts/restores its original video file on disk.
     * Returns false without clearing lock state or deleting backups if restoration fails.
     */
    fun unlockVideo(context: Context, video: MediaItem): Boolean {
        val restoredOk = restoreFileOnDisk(context, video.id, video.filePath, deleteBackup = true)
        if (!restoredOk) {
            return false
        }
        val current = getLockedVideoIds(context).toMutableSet()
        current.remove(video.id)
        saveLockedVideoIds(context, current)

        val rules = getLockRules(context).toMutableMap()
        rules.remove(video.id)
        saveLockRules(context, rules)
        return true
    }

    /**
     * Temporarily decrypts/restores the original video on disk so KC Player's ExoPlayer can
     * play the locked video seamlessly after password/biometric authentication.
     */
    fun temporarilyRestoreForKcPlayback(context: Context, video: MediaItem) {
        restoreFileOnDisk(context, video.id, video.filePath, deleteBackup = false)
    }

    /**
     * Re-applies the playable password-protection notice video on disk when playback of a locked
     * video finishes or closes, ensuring external players always display the instruction screen.
     */
    fun reengageDiskLockIfNeeded(context: Context, videoId: String, filePath: String) {
        if (videoId in getLockedVideoIds(context)) {
            protectFileOnDisk(context, videoId, filePath)
        }
    }

    /**
     * Hardware-backed AndroidKeyStore AES-256-CTR key for Private Vault files (V2).
     * Each encrypted file receives a unique cryptographically random 16-byte IV.
     */
    private fun getOrCreateVaultKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance(VAULT_KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(VAULT_KEYSTORE_ALIAS, null) as? SecretKey)?.let { return it }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, VAULT_KEYSTORE_PROVIDER)
        keyGen.init(
            KeyGenParameterSpec.Builder(
                VAULT_KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_CTR)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return keyGen.generateKey()
    }

    /**
     * Legacy V1 decoder retained solely so vault files encrypted before V2 remain readable.
     * Never used for encrypting new files.
     */
    private fun deriveLegacyV1DecryptCipher(context: Context): Cipher {
        val secretSeed = "KC_PLAYER_AES256_MASTER_VAULT_KEY_2026_${context.packageName}"
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest(secretSeed.toByteArray(StandardCharsets.UTF_8))
        val ivBytes = MessageDigest.getInstance("MD5")
            .digest("KC_IV_$secretSeed".toByteArray(StandardCharsets.UTF_8))
        val keySpec = SecretKeySpec(keyBytes, "AES")
        val ivSpec = IvParameterSpec(ivBytes)
        return Cipher.getInstance("AES/CTR/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, keySpec, ivSpec)
        }
    }

    private fun readFully(input: InputStream, dest: ByteArray): Boolean {
        var offset = 0
        while (offset < dest.size) {
            val r = input.read(dest, offset, dest.size - offset)
            if (r <= 0) return false
            offset += r
        }
        return true
    }

    fun encryptStreamToFile(context: Context, input: InputStream, destFile: File): Boolean {
        return runCatching {
            val cipher = Cipher.getInstance("AES/CTR/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, getOrCreateVaultKeystoreKey())
            }
            val iv = cipher.iv
            if (iv == null || iv.size != VAULT_IV_BYTES) {
                throw IllegalStateException("Keystore returned invalid IV length")
            }
            FileOutputStream(destFile).use { fos ->
                fos.write(VAULT_ENCRYPTED_MAGIC_V2)
                fos.write(iv)
                CipherOutputStream(fos, cipher).use { cos ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        cos.write(buf, 0, read)
                    }
                    cos.flush()
                }
            }
            destFile.exists() && destFile.length() > (VAULT_ENCRYPTED_MAGIC_V2.size + VAULT_IV_BYTES)
        }.onFailure { err ->
            AppLogger.log("ERROR", "VideoLockManager", "Vault V2 encrypt failed: ${err.message}")
            runCatching { if (destFile.exists()) destFile.delete() }
        }.getOrDefault(false)
    }

    fun encryptFileToFile(context: Context, srcFile: File, destFile: File): Boolean {
        if (!srcFile.exists() || !srcFile.canRead()) return false
        if (isVaultFileEncrypted(srcFile)) {
            return runCatching {
                srcFile.copyTo(destFile, overwrite = true)
                true
            }.getOrDefault(false)
        }
        return runCatching {
            FileInputStream(srcFile).use { fis ->
                encryptStreamToFile(context, fis, destFile)
            }
        }.getOrDefault(false)
    }

    fun isVaultFileEncrypted(file: File): Boolean {
        if (!file.exists() || !file.canRead() || file.length() <= VAULT_ENCRYPTED_MAGIC.size) return false
        return runCatching {
            FileInputStream(file).use { fis ->
                val header = ByteArray(VAULT_ENCRYPTED_MAGIC.size)
                if (!readFully(fis, header)) return@use false
                header.contentEquals(VAULT_ENCRYPTED_MAGIC_V2) || header.contentEquals(VAULT_ENCRYPTED_MAGIC)
            }
        }.getOrDefault(false)
    }

    fun decryptFileToFile(context: Context, encryptedFile: File, destFile: File): Boolean {
        if (!encryptedFile.exists() || !encryptedFile.canRead()) return false
        if (!isVaultFileEncrypted(encryptedFile)) {
            return runCatching {
                encryptedFile.copyTo(destFile, overwrite = true)
                true
            }.getOrDefault(false)
        }
        return runCatching {
            FileInputStream(encryptedFile).use { fis ->
                val header = ByteArray(VAULT_ENCRYPTED_MAGIC.size)
                if (!readFully(fis, header)) return@use false
                val cipher = when {
                    header.contentEquals(VAULT_ENCRYPTED_MAGIC_V2) -> {
                        val iv = ByteArray(VAULT_IV_BYTES)
                        if (!readFully(fis, iv)) return@use false
                        Cipher.getInstance("AES/CTR/NoPadding").apply {
                            init(Cipher.DECRYPT_MODE, getOrCreateVaultKeystoreKey(), IvParameterSpec(iv))
                        }
                    }
                    header.contentEquals(VAULT_ENCRYPTED_MAGIC) -> {
                        deriveLegacyV1DecryptCipher(context)
                    }
                    else -> return@use false
                }
                CipherInputStream(fis, cipher).use { cis ->
                    FileOutputStream(destFile).use { fos ->
                        val buf = ByteArray(64 * 1024)
                        var read: Int
                        while (cis.read(buf).also { read = it } != -1) {
                            fos.write(buf, 0, read)
                        }
                        fos.flush()
                    }
                }
            }
            destFile.exists() && destFile.length() > 0L
        }.onFailure { err ->
            AppLogger.log("ERROR", "VideoLockManager", "Vault decrypt failed: ${err.message}")
            runCatching { if (destFile.exists()) destFile.delete() }
        }.getOrDefault(false)
    }

    /**
     * Decrypts an encrypted Private Vault file into a private cache file for playback inside KC Player.
     */
    fun prepareVaultVideoForPlayback(context: Context, video: MediaItem): MediaItem {
        val src = if (video.filePath.isNotBlank()) File(video.filePath) else null
        if (src == null || !src.exists() || !isVaultFileEncrypted(src)) return video
        val cacheDir = File(context.cacheDir, VAULT_TEMP_PLAY_DIR).apply { if (!exists()) mkdirs() }
        // Clean older temp files
        runCatching {
            cacheDir.listFiles()?.forEach { f ->
                if (System.currentTimeMillis() - f.lastModified() > 2 * 3600_000L) f.delete()
            }
        }
        val outFile = File(cacheDir, "play_${safeIdFor(video.id)}.mp4")
        val ok = decryptFileToFile(context, src, outFile)
        return if (ok && outFile.exists()) {
            video.copy(
                uri = android.net.Uri.fromFile(outFile).toString(),
                filePath = outFile.absolutePath
            )
        } else {
            video
        }
    }

    private fun protectFileOnDisk(context: Context, videoId: String, filePath: String): Boolean {
        if (filePath.isBlank()) return true
        val file = File(filePath)
        if (!file.exists() || !file.canRead() || file.length() <= 64L) return true

        return runCatching {
            val encFile = encryptedPayloadFile(context, videoId)
            val hdrFile = headerBackupFile(context, videoId)
            val metaFile = metaFileFor(context, videoId)

            val alreadyScrambled = isFileHeaderScrambled(file)
            if (!alreadyScrambled) {
                // Encrypt the entire real video into encFile (for files up to 350 MB), or encrypt 64 KB header for massive files
                val useFullEncryption = file.length() <= 350L * 1024L * 1024L
                if (useFullEncryption) {
                    val encryptedOk = encryptFileToFile(context, file, encFile)
                    if (encryptedOk) {
                        metaFile.writeText(
                            JSONObject().apply {
                                put("videoId", videoId)
                                put("filePath", filePath)
                                put("mode", "FULL_AES_NOTICE_MP4")
                                put("originalLength", file.length())
                            }.toString()
                        )
                        val noticeMp4 = getOrCreateProtectedNoticeMp4(context)
                        if (noticeMp4 != null && noticeMp4.exists() && noticeMp4.length() > 256L) {
                            FileInputStream(noticeMp4).use { input ->
                                FileOutputStream(file, false).use { output ->
                                    input.copyTo(output)
                                    output.write(TRAILER_MAGIC.toByteArray(StandardCharsets.UTF_8))
                                    output.flush()
                                }
                            }
                            return@runCatching true
                        }
                    }
                }

                // Fallback for very large files or if hardware H.264 encoder is unavailable
                val blockLen = minOf(HEADER_LOCK_SIZE.toLong(), file.length()).toInt()
                RandomAccessFile(file, "rw").use { raf ->
                    val currentHeader = ByteArray(blockLen)
                    raf.seek(0L)
                    raf.readFully(currentHeader)
                    metaFile.writeText(
                        JSONObject().apply {
                            put("videoId", videoId)
                            put("filePath", filePath)
                            put("mode", "HEADER_64K")
                            put("blockLen", blockLen)
                        }.toString()
                    )
                    hdrFile.writeBytes(currentHeader)

                    val scrambled = ByteArray(blockLen)
                    val magicLen = minOf(PROTECTION_MAGIC_HEADER.size, blockLen)
                    System.arraycopy(PROTECTION_MAGIC_HEADER, 0, scrambled, 0, magicLen)
                    for (i in magicLen until blockLen) {
                        scrambled[i] = (currentHeader[i].toInt() xor 0xA7).toByte()
                    }
                    raf.seek(0L)
                    raf.write(scrambled)
                    raf.fd.sync()
                }
                true
            } else if (encFile.exists() && isVaultFileEncrypted(encFile)) {
                val noticeMp4 = getOrCreateProtectedNoticeMp4(context)
                if (noticeMp4 != null && noticeMp4.exists() && noticeMp4.length() > 256L) {
                    FileInputStream(noticeMp4).use { input ->
                        FileOutputStream(file, false).use { output ->
                            input.copyTo(output)
                            output.write(TRAILER_MAGIC.toByteArray(StandardCharsets.UTF_8))
                            output.flush()
                        }
                    }
                }
                true
            } else {
                true
            }
        }.getOrDefault(false)
    }

    private fun restoreFileOnDisk(
        context: Context,
        videoId: String,
        filePath: String,
        deleteBackup: Boolean
    ): Boolean {
        val encFile = encryptedPayloadFile(context, videoId)
        val hdrFile = headerBackupFile(context, videoId)
        val metaFile = metaFileFor(context, videoId)

        val resolvedPath = filePath.ifBlank {
            if (metaFile.exists()) {
                runCatching { JSONObject(metaFile.readText()).optString("filePath", "") }.getOrDefault("")
            } else ""
        }
        val hasBackup = (encFile.exists() && isVaultFileEncrypted(encFile)) || hdrFile.exists()
        if (resolvedPath.isBlank()) return !hasBackup
        val file = File(resolvedPath)

        return runCatching {
            if (encFile.exists() && isVaultFileEncrypted(encFile)) {
                val decryptedOk = decryptFileToFile(context, encFile, file)
                if (decryptedOk && file.exists() && file.length() > 0L) {
                    if (deleteBackup) {
                        encFile.delete()
                        hdrFile.delete()
                        metaFile.delete()
                    }
                    return@runCatching true
                }
                return@runCatching false
            }

            if (hdrFile.exists()) {
                if (!file.exists()) return@runCatching false
                val originalHeader = hdrFile.readBytes()
                if (originalHeader.isNotEmpty() && file.length() >= originalHeader.size) {
                    RandomAccessFile(file, "rw").use { raf ->
                        raf.seek(0L)
                        raf.write(originalHeader)
                        raf.fd.sync()
                    }
                } else {
                    return@runCatching false
                }
                if (deleteBackup) {
                    hdrFile.delete()
                    encFile.delete()
                    metaFile.delete()
                }
                return@runCatching true
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Generates a valid, playable 4-second H.264 MP4 notice video (`kc_protected_notice_v2.mp4`)
     * that plays in ANY external video player (Gallery, VLC, Files) and clearly displays:
     * "THIS VIDEO IS PASSWORD PROTECTED — Open it in KC Player and provide a correct password to play."
     */
    @Synchronized
    fun getOrCreateProtectedNoticeMp4(context: Context): File? {
        val noticeFile = File(context.filesDir, "kc_protected_notice_v2.mp4")
        if (noticeFile.exists() && noticeFile.length() > 1024L) {
            return noticeFile
        }
        return runCatching {
            val width = 640
            val height = 360
            val fps = 10
            val totalFrames = 40 // 4 seconds
            val bitRate = 420_000

            val bmp = renderNoticeFrameBitmap(width, height)
            val nv12 = bitmapToNv12(bmp, width, height)
            val i420 = bitmapToI420(bmp, width, height)
            bmp.recycle()

            val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
                setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
            }

            val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            encoder.start()

            val tempOut = File(context.filesDir, "kc_protected_notice_tmp.mp4")
            if (tempOut.exists()) tempOut.delete()
            val muxer = MediaMuxer(tempOut.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val bufferInfo = MediaCodec.BufferInfo()
            var trackIndex = -1
            var muxerStarted = false
            var submittedFrames = 0
            var encodeDone = false

            while (!encodeDone) {
                if (submittedFrames <= totalFrames) {
                    val inIdx = encoder.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)
                        inBuf?.clear()
                        if (submittedFrames == totalFrames) {
                            encoder.queueInputBuffer(
                                inIdx,
                                0,
                                0,
                                (submittedFrames * 1_000_000L) / fps,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                        } else {
                            val payload = if (inBuf != null && inBuf.remaining() >= nv12.size) nv12 else i420
                            inBuf?.put(payload, 0, minOf(payload.size, inBuf.remaining()))
                            val ptsUs = (submittedFrames * 1_000_000L) / fps
                            encoder.queueInputBuffer(inIdx, 0, payload.size, ptsUs, 0)
                        }
                        submittedFrames++
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (submittedFrames > totalFrames) break
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val encodedData = encoder.getOutputBuffer(outIdx)
                        if (encodedData != null && bufferInfo.size > 0 && muxerStarted &&
                            (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                        ) {
                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, encodedData, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            encodeDone = true
                        }
                    }
                }
            }

            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) {
                runCatching { muxer.stop() }
            }
            runCatching { muxer.release() }

            if (tempOut.exists() && tempOut.length() > 1024L) {
                tempOut.copyTo(noticeFile, overwrite = true)
                tempOut.delete()
                noticeFile
            } else {
                null
            }
        }.getOrNull()
    }

    private fun renderNoticeFrameBitmap(width: Int, height: Int): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#0D0B18"))

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#18152B")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7C4DFF")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val rect = RectF(32f, 28f, width - 32f, height - 28f)
        canvas.drawRoundRect(rect, 24f, 24f, cardPaint)
        canvas.drawRoundRect(rect, 24f, 24f, borderPaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#7C4DFF")
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("KC PLAYER SECURITY LOCK", width / 2f, 88f, badgePaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("THIS VIDEO IS PASSWORD PROTECTED", width / 2f, 145f, titlePaint)

        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E4F0")
            textSize = 17.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Open it in KC Player and provide a", width / 2f, 200f, subPaint)
        canvas.drawText("correct password to play this video.", width / 2f, 228f, subPaint)

        val hiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A78BFA")
            textSize = 15.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Kripya ise KC Player mein open karein aur sahi password dalein.", width / 2f, 282f, hiPaint)

        return bmp
    }

    private fun bitmapToNv12(bmp: Bitmap, width: Int, height: Int): ByteArray {
        val argb = IntArray(width * height)
        bmp.getPixels(argb, 0, width, 0, 0, width, height)
        val yuv = ByteArray(width * height * 3 / 2)
        var yIndex = 0
        var uvIndex = width * height
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[j * width + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0 && uvIndex + 1 < yuv.size) {
                    yuv[uvIndex++] = u.coerceIn(0, 255).toByte()
                    yuv[uvIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }

    private fun bitmapToI420(bmp: Bitmap, width: Int, height: Int): ByteArray {
        val argb = IntArray(width * height)
        bmp.getPixels(argb, 0, width, 0, 0, width, height)
        val yuv = ByteArray(width * height * 3 / 2)
        var yIndex = 0
        var uIndex = width * height
        var vIndex = uIndex + (width * height / 4)
        for (j in 0 until height) {
            for (i in 0 until width) {
                val c = argb[j * width + i]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                val y = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                yuv[yIndex++] = y.coerceIn(0, 255).toByte()
                if (j % 2 == 0 && i % 2 == 0) {
                    if (uIndex < width * height * 5 / 4) yuv[uIndex++] = u.coerceIn(0, 255).toByte()
                    if (vIndex < yuv.size) yuv[vIndex++] = v.coerceIn(0, 255).toByte()
                }
            }
        }
        return yuv
    }

    /**
     * Creates an encrypted `.kcsecure` file for sharing a locked video by default,
     * so when a user shares a locked video anywhere, the recipient receives an encrypted
     * `.kcsecure` file that can only be decrypted in KC Player!
     */
    suspend fun createEncryptedShareFileForLockedVideo(
        context: Context,
        videoId: String,
        filePath: String,
        title: String
    ): File? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        runCatching {
            val shareDir = File(context.cacheDir, "locked_encrypted_shares").apply { if (!exists()) mkdirs() }
            val cleanTitle = title.ifBlank { "Locked_Video" }.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(36)
            val outFile = File(shareDir, "${cleanTitle}_locked.kcsecure")
            val encSource = encryptedPayloadFile(context, videoId)
            val tempDecrypted = File(shareDir, "tmp_dec_${safeIdFor(videoId)}.mp4")

            val sourceToPackage = when {
                encSource.exists() && isVaultFileEncrypted(encSource) -> {
                    decryptFileToFile(context, encSource, tempDecrypted)
                    tempDecrypted
                }
                filePath.isNotBlank() && File(filePath).exists() -> {
                    restoreFileOnDisk(context, videoId, filePath, deleteBackup = false)
                    File(filePath)
                }
                else -> null
            } ?: return@withContext null

            val mediaItem = MediaItem(
                id = videoId,
                title = title.ifBlank { sourceToPackage.nameWithoutExtension },
                uri = android.net.Uri.fromFile(sourceToPackage).toString(),
                filePath = sourceToPackage.absolutePath,
                sizeBytes = sourceToPackage.length()
            )
            val pkgRes = MediaToolsEngine.createSelfDestructPackage(
                context = context,
                media = mediaItem,
                expiryDurationMs = 7L * 24L * 3600_000L,
                maxPlays = 5,
                optionalPin = ""
            )
            if (tempDecrypted.exists()) tempDecrypted.delete()
            if (filePath.isNotBlank()) {
                reengageDiskLockIfNeeded(context, videoId, filePath)
            }
            val pkg = pkgRes.getOrNull()
            if (pkg != null) {
                val pkgFile = File(pkg.encryptedFilePath)
                if (pkgFile.exists()) {
                    pkgFile.copyTo(outFile, overwrite = true)
                    return@withContext outFile
                }
            }
            null
        }.getOrNull()
    }

    private fun sha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
