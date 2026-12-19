package com.kclab.kcplayer.util

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import java.io.File

data class SystemPermissionsStatus(
    val hasMediaRead: Boolean,
    val hasAllFilesAccess: Boolean,
    val canWriteSystemSettings: Boolean,
    val canDrawOverlays: Boolean,
    val canManageMedia: Boolean,
    val hasNotifications: Boolean
) {
    val allSpecialGranted: Boolean
        get() = hasMediaRead && hasAllFilesAccess && canWriteSystemSettings && canDrawOverlays && canManageMedia && hasNotifications

    val missingSpecialCount: Int
        get() = listOf(hasAllFilesAccess, canWriteSystemSettings, canDrawOverlays, canManageMedia).count { !it }
}

object SystemPermissionHelper {

    fun requiredRuntimePermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.POST_NOTIFICATIONS
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    fun legacyStoragePermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }
    }

    fun hasLegacyStoragePermission(context: Context): Boolean {
        val hasRead = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            hasRead
        } else {
            val hasWrite = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            hasRead && hasWrite
        }
    }

    fun hasDefaultFileAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasLegacyStoragePermission(context)
        }
    }

    fun hasMediaReadPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasLegacyStoragePermission(context)
        }
    }

    fun hasAllFilesAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            hasLegacyStoragePermission(context)
        }
    }

    fun hasBroadStorageAccess(context: Context): Boolean = hasAllFilesAccess(context)

    fun canWriteSystemSettings(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }
    }

    fun canDrawOverlays(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(context)
        } else {
            true
        }
    }

    fun canManageMedia(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { MediaStore.canManageMedia(context) }.getOrDefault(false)
        } else {
            true
        }
    }

    fun hasNotificationsPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getStatus(context: Context): SystemPermissionsStatus {
        return SystemPermissionsStatus(
            hasMediaRead = hasMediaReadPermission(context),
            hasAllFilesAccess = hasAllFilesAccess(context),
            canWriteSystemSettings = canWriteSystemSettings(context),
            canDrawOverlays = canDrawOverlays(context),
            canManageMedia = canManageMedia(context),
            hasNotifications = hasNotificationsPermission(context)
        )
    }

    fun buildAllFilesAccessIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        }
    }

    fun openAllFilesAccessSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = buildAllFilesAccessIntent(context).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            runCatching { context.startActivity(intent) }.onFailure {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                            if (context !is android.app.Activity) {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        }
                    )
                }
            }
        } else {
            openAppDetailsSettings(context)
        }
    }

    /**
     * Checks one-time broad storage access (`Environment.isExternalStorageManager()` on Android 11+ / API 30+,
     * or legacy storage permissions on Android 10 and below) and requests it cleanly when needed.
     */
    fun requestBroadStorageAccess(
        context: Context,
        legacyPermissionLauncher: ((Array<String>) -> Unit)? = null
    ): Boolean {
        if (hasBroadStorageAccess(context)) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            openAllFilesAccessSettings(context)
        } else {
            if (legacyPermissionLauncher != null) {
                legacyPermissionLauncher.invoke(legacyStoragePermissions())
            } else {
                openAppDetailsSettings(context)
            }
        }
        return false
    }

    fun shouldPromptOneTimeBroadStorageAccess(context: Context): Boolean {
        if (hasBroadStorageAccess(context)) return false
        val prefs = context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
        return !prefs.getBoolean("has_prompted_manage_all_files_once", false)
    }

    fun markOneTimeBroadStorageAccessPrompted(context: Context) {
        context.getSharedPreferences("kc_player_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("has_prompted_manage_all_files_once", true)
            .apply()
    }

    fun openWriteSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_WRITE_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun openOverlaySettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun openManageMediaSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val intent = Intent(
                Settings.ACTION_REQUEST_MANAGE_MEDIA,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }.onFailure {
                openAppDetailsSettings(context)
            }
        }
    }

    fun openAppDetailsSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun toShareableUri(context: Context, rawUri: String, filePath: String = ""): Uri? {
        if (filePath.isNotBlank()) {
            val file = File(filePath)
            if (file.exists()) {
                return runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrElse { Uri.fromFile(file) }
            }
        }
        val parsed = runCatching { Uri.parse(rawUri) }.getOrNull() ?: return null
        val parsedPath = parsed.path
        if (parsed.scheme == "file" && !parsedPath.isNullOrBlank()) {
            val file = File(parsedPath)
            if (file.exists()) {
                return runCatching {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }.getOrElse { parsed }
            }
        }
        return parsed
    }

    fun shareMediaFile(
        context: Context,
        rawUri: String,
        filePath: String = "",
        title: String = "Share Media",
        mimeType: String = "video/*",
        mediaId: String = ""
    ) {
        try {
            val inferredId = mediaId.ifBlank {
                rawUri.substringAfterLast("/").toLongOrNull()?.let { "local_video_$it" }.orEmpty()
            }
            val isLockedFile = (inferredId.isNotBlank() && VideoLockManager.isVideoLocked(context, inferredId, filePath)) ||
                (filePath.isNotBlank() && VideoLockManager.isFileHeaderScrambled(File(filePath)))

            if (isLockedFile) {
                val appContext = context.applicationContext
                android.widget.Toast.makeText(
                    context,
                    "Preparing encrypted .kcsecure share...",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
                    val encShareFile = VideoLockManager.createEncryptedShareFileForLockedVideo(
                        context = appContext,
                        videoId = inferredId.ifBlank { filePath.hashCode().toString() },
                        filePath = filePath,
                        title = title
                    )
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                        if (encShareFile != null && encShareFile.exists()) {
                            val encUri = runCatching {
                                FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", encShareFile)
                            }.getOrElse { Uri.fromFile(encShareFile) }
                            val encIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, encUri)
                                putExtra(Intent.EXTRA_SUBJECT, "${title.ifBlank { "Locked Video" }} (Encrypted for KC Player)")
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "This file is encrypted (.kcsecure). Open it in KC Player and provide the password to decrypt and play."
                                )
                                clipData = android.content.ClipData.newRawUri(encShareFile.name, encUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            val chooser = Intent.createChooser(encIntent, "Share Encrypted KC Player File (.kcsecure)").apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            android.widget.Toast.makeText(
                                appContext,
                                "Locked video encrypted as .kcsecure (decrypts only in KC Player)",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                            runCatching { appContext.startActivity(chooser) }
                        } else {
                            android.widget.Toast.makeText(
                                appContext,
                                "Unable to prepare encrypted share file",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
                return
            }

            val shareUri = toShareableUri(context, rawUri, filePath)
            if (shareUri == null) {
                android.widget.Toast.makeText(context, "Unable to locate media file to share", android.widget.Toast.LENGTH_SHORT).show()
                return
            }
            val effectiveMime = mimeType.ifBlank {
                if (filePath.endsWith(".mp3", true) || filePath.endsWith(".m4a", true) || filePath.endsWith(".flac", true) || filePath.endsWith(".wav", true)) {
                    "audio/*"
                } else {
                    "video/*"
                }
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = effectiveMime
                putExtra(Intent.EXTRA_STREAM, shareUri)
                if (title.isNotBlank()) {
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    putExtra(Intent.EXTRA_TITLE, title)
                }
                clipData = android.content.ClipData.newRawUri(title.ifBlank { "Media" }, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, title.ifBlank { "Share Media" }).apply {
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            android.widget.Toast.makeText(context, "Unable to share file: ${e.message ?: "No app available"}", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    const val WHATSAPP_STATUS_INITIAL_URI =
        "content://com.android.externalstorage.documents/tree/primary%3AAndroid%2Fmedia%2Fcom.whatsapp%2FWhatsApp%2FMedia%2F.Statuses/document/primary%3AAndroid%2Fmedia%2Fcom.whatsapp%2FWhatsApp%2FMedia%2F.Statuses"

    const val GENERAL_STORAGE_INITIAL_URI =
        "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload"

    const val GENERAL_DOWNLOAD_INITIAL_URI =
        "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/primary%3ADownload"

    const val GENERAL_MOVIES_INITIAL_URI =
        "content://com.android.externalstorage.documents/tree/primary%3AMovies/document/primary%3AMovies"

    const val GENERAL_MUSIC_INITIAL_URI =
        "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic"

    class OpenDocumentFromGeneralStorage(
        private val initialUriStr: String = GENERAL_STORAGE_INITIAL_URI
    ) : ActivityResultContracts.OpenDocument() {
        override fun createIntent(context: Context, input: Array<String>): Intent {
            return super.createIntent(context, input).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    putExtra(DocumentsContract.EXTRA_INITIAL_URI, Uri.parse(initialUriStr))
                }
            }
        }
    }

    class OpenDocumentTreeFromGeneralStorage(
        private val initialUriStr: String = GENERAL_STORAGE_INITIAL_URI
    ) : ActivityResultContracts.OpenDocumentTree() {
        override fun createIntent(context: Context, input: Uri?): Intent {
            return super.createIntent(context, input).apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    putExtra(
                        DocumentsContract.EXTRA_INITIAL_URI,
                        input ?: Uri.parse(initialUriStr)
                    )
                }
            }
        }
    }

    fun resolveTreeUriToPath(treeUri: Uri): String? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val split = docId.split(":", limit = 2)
            val volume = split.getOrNull(0).orEmpty()
            val relPath = split.getOrNull(1).orEmpty().trim('/')
            if (volume.equals("primary", ignoreCase = true)) {
                val root = Environment.getExternalStorageDirectory().absolutePath
                if (relPath.isEmpty()) root else "$root/$relPath"
            } else if (volume.isNotBlank()) {
                if (relPath.isEmpty()) "/storage/$volume" else "/storage/$volume/$relPath"
            } else null
        } catch (_: Exception) {
            null
        }
    }
}
