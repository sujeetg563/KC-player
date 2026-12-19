package com.kclab.kcplayer.util

import android.content.Context
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Cryptographic PIN/Password storage for KC Player Private Vault & Video Lock.
 *
 * - Stores ONLY a salted PBKDF2 key derivation hash (never plaintext PINs).
 * - Uses PBKDF2WithHmacSHA256 on API 26+ (and PBKDF2WithHmacSHA1 fallback on API 23-25).
 * - Uses constant-time comparison (MessageDigest.isEqual) to avoid timing side-channels.
 * - Transparently migrates legacy plaintext `private_vault_pin` and legacy unsalted SHA-256
 *   video-lock hashes without disrupting existing users.
 */
object VaultPinSecurity {
    private const val SECURITY_PREFS_NAME = "kc_vault_security"
    private const val KEY_PBKDF2_HASH = "vault_pin_pbkdf2_v1"

    private const val LEGACY_PLAYER_PREFS = "kc_player_prefs"
    private const val LEGACY_PLAINTEXT_PIN_KEY = "private_vault_pin"

    private const val LEGACY_LOCK_PREFS = "kc_video_lock_prefs"
    private const val LEGACY_SHA256_KEY = "video_lock_password_sha256"

    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256
    private const val ITERATIONS = 100_000

    private const val ALGO_SHA256 = "PBKDF2WithHmacSHA256"
    private const val ALGO_SHA1 = "PBKDF2WithHmacSHA1"
    private const val PREFIX_SHA256 = "pbkdf2_sha256"
    private const val PREFIX_SHA1 = "pbkdf2_sha1"

    /**
     * Non-sensitive UI sentinel stored in UiState.privateVaultPin so composables can check
     * `.isNotBlank()` / `.isBlank()` without ever holding the real PIN in Compose state memory.
     */
    const val UI_SENTINEL_CONFIGURED = "CONFIGURED"

    private fun securityPrefs(context: Context) =
        context.applicationContext.getSharedPreferences(SECURITY_PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Migrates any legacy plaintext `private_vault_pin` from `kc_player_prefs` into the salted
     * PBKDF2 store and removes the plaintext entry immediately.
     */
    fun migrateLegacyPlaintextPinIfNeeded(context: Context) {
        val playerPrefs = context.applicationContext.getSharedPreferences(LEGACY_PLAYER_PREFS, Context.MODE_PRIVATE)
        val legacyPin = playerPrefs.getString(LEGACY_PLAINTEXT_PIN_KEY, "").orEmpty().trim()
        if (legacyPin.isNotEmpty()) {
            val secPrefs = securityPrefs(context)
            if (secPrefs.getString(KEY_PBKDF2_HASH, "").isNullOrBlank()) {
                val hashed = hashPin(legacyPin)
                secPrefs.edit().putString(KEY_PBKDF2_HASH, hashed).apply()
            }
            // Scrub legacy plaintext PIN from SharedPreferences
            playerPrefs.edit().remove(LEGACY_PLAINTEXT_PIN_KEY).apply()
        }
    }

    fun hasPinConfigured(context: Context): Boolean {
        migrateLegacyPlaintextPinIfNeeded(context)
        if (!securityPrefs(context).getString(KEY_PBKDF2_HASH, "").isNullOrBlank()) {
            return true
        }
        val legacyLockHash = context.applicationContext
            .getSharedPreferences(LEGACY_LOCK_PREFS, Context.MODE_PRIVATE)
            .getString(LEGACY_SHA256_KEY, "")
            .orEmpty()
        return legacyLockHash.isNotBlank()
    }

    fun uiSentinelIfConfigured(context: Context): String {
        return if (hasPinConfigured(context)) UI_SENTINEL_CONFIGURED else ""
    }

    fun setPin(context: Context, rawPin: String) {
        val clean = rawPin.trim()
        if (clean.isEmpty()) return
        val hashed = hashPin(clean)
        securityPrefs(context).edit()
            .putString(KEY_PBKDF2_HASH, hashed)
            .apply()
        // Scrub any legacy plaintext PIN or unsalted SHA-256 copy so only the salted hash exists
        context.applicationContext.getSharedPreferences(LEGACY_PLAYER_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_PLAINTEXT_PIN_KEY).apply()
        context.applicationContext.getSharedPreferences(LEGACY_LOCK_PREFS, Context.MODE_PRIVATE)
            .edit().remove(LEGACY_SHA256_KEY).apply()
    }

    fun verifyPin(context: Context, enteredPin: String): Boolean {
        val clean = enteredPin.trim()
        if (clean.isEmpty()) return false

        migrateLegacyPlaintextPinIfNeeded(context)

        val storedPbkdf2 = securityPrefs(context).getString(KEY_PBKDF2_HASH, "").orEmpty()
        if (storedPbkdf2.isNotBlank()) {
            return verifyPbkdf2Hash(clean, storedPbkdf2)
        }

        // Seamless upgrade path for existing users who only had a legacy unsalted SHA-256 VideoLock hash
        val lockPrefs = context.applicationContext.getSharedPreferences(LEGACY_LOCK_PREFS, Context.MODE_PRIVATE)
        val legacySha256 = lockPrefs.getString(LEGACY_SHA256_KEY, "").orEmpty()
        if (legacySha256.isNotBlank()) {
            val expectedBytes = legacySha256.lowercase().toByteArray(StandardCharsets.UTF_8)
            val actualBytes = legacyUnsaltedSha256(clean).lowercase().toByteArray(StandardCharsets.UTF_8)
            if (MessageDigest.isEqual(expectedBytes, actualBytes)) {
                // Upgrade immediately to salted PBKDF2 and remove legacy unsalted hash
                setPin(context, clean)
                return true
            }
        }
        return false
    }

    private fun hashPin(pin: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)

        val (prefix, algorithm) = selectAlgorithm()
        val derived = deriveKey(pin.toCharArray(), salt, ITERATIONS, algorithm)
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
        return "$prefix$$ITERATIONS$$saltB64$$hashB64"
    }

    private fun verifyPbkdf2Hash(pin: String, encoded: String): Boolean {
        val parts = encoded.split('$')
        if (parts.size != 4) return false
        val algorithm = when (parts[0]) {
            PREFIX_SHA256 -> ALGO_SHA256
            PREFIX_SHA1 -> ALGO_SHA1
            else -> return false
        }
        val iterations = parts[1].toIntOrNull()?.takeIf { it in 10_000..500_000 } ?: return false
        val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
        val expectedHash = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return false

        val actualHash = runCatching {
            deriveKey(pin.toCharArray(), salt, iterations, algorithm)
        }.getOrNull() ?: return false

        return MessageDigest.isEqual(expectedHash, actualHash)
    }

    private fun selectAlgorithm(): Pair<String, String> {
        return try {
            SecretKeyFactory.getInstance(ALGO_SHA256)
            PREFIX_SHA256 to ALGO_SHA256
        } catch (_: Exception) {
            PREFIX_SHA1 to ALGO_SHA1
        }
    }

    private fun deriveKey(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int,
        algorithm: String
    ): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun legacyUnsaltedSha256(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
