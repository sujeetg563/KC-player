package com.kclab.kcplayer

import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

internal fun KCPlayerViewModel.setWhatsAppStatusFolderUriImpl(treeUri: Uri) {
    try {
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
        app.contentResolver.takePersistableUriPermission(treeUri, flags)
        Log.d("KCStatus", "SAF URI persisted: $treeUri")
    } catch (e: Exception) {
        Log.w("KCStatus", "takePersistableUriPermission warning: ${e.message}")
    }
    val uriStr = treeUri.toString()
    _uiState.value = _uiState.value.copy(whatsappStatusFolderUri = uriStr)
    app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
        .edit().putString("whatsapp_status_folder_uri", uriStr).apply()
    loadWhatsAppStatuses()
}

internal fun KCPlayerViewModel.loadWhatsAppStatusesImpl() {
    viewModelScope.launch(Dispatchers.IO) {
        val items = mutableListOf<StatusItem>()
        val seenNames = mutableSetOf<String>()

        // 1. Check persisted SAF DocumentTree URI if granted by user (Android 11+ scoped storage)
        val savedTreeUriStr = verifyPersistedStatusUri(
            _uiState.value.whatsappStatusFolderUri
                ?: app.getSharedPreferences("kc_player_prefs", android.content.Context.MODE_PRIVATE)
                    .getString("whatsapp_status_folder_uri", null)
        )
        if (!savedTreeUriStr.isNullOrBlank()) {
            if (_uiState.value.whatsappStatusFolderUri != savedTreeUriStr) {
                _uiState.value = _uiState.value.copy(whatsappStatusFolderUri = savedTreeUriStr)
            }
            try {
                val treeUri = Uri.parse(savedTreeUriStr)
                val docId = android.provider.DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
                val projection = arrayOf(
                    android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE
                )
                app.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndexOrThrow(android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE)
                    while (cursor.moveToNext()) {
                        val childDocId = cursor.getString(idCol) ?: continue
                        val name = cursor.getString(nameCol) ?: continue
                        val mime = cursor.getString(mimeCol) ?: ""
                        val lower = name.lowercase()
                        val isVid = lower.endsWith(".mp4") || lower.endsWith(".3gp") || lower.endsWith(".mkv") || mime.startsWith("video/")
                        val isImg = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp") || mime.startsWith("image/")
                        if ((isVid || isImg) && !lower.startsWith(".nomedia") && seenNames.add(name)) {
                            val docUri = android.provider.DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                            items.add(
                                StatusItem(
                                    id = docUri.toString(),
                                    file = null,
                                    uri = docUri.toString(),
                                    displayName = name,
                                    isVideo = isVid
                                )
                            )
                        }
                    }
                }
                Log.d("KCStatus", "Loaded ${items.size} statuses from persisted SAF URI: $savedTreeUriStr")
            } catch (e: Exception) {
                Log.e("KCStatus", "SAF tree scan error: ${e.message}")
            }
        }

        // 2. Scan ONLY direct .Statuses directories (never general WhatsApp Video/Images folders)
        val extRoot = android.os.Environment.getExternalStorageDirectory()
        val possibleDirs = listOf(
            java.io.File(extRoot, "Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "WhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "Android/media/com.whatsapp.w4b/WhatsApp Business/Media/.Statuses"),
            java.io.File(extRoot, "WhatsApp Business/Media/.Statuses"),
            java.io.File(extRoot, "Android/media/com.gbwhatsapp/GBWhatsApp/Media/.Statuses"),
            java.io.File(extRoot, "GBWhatsApp/Media/.Statuses"),
            java.io.File("/storage/emulated/999/Android/media/com.whatsapp/WhatsApp/Media/.Statuses"),
            java.io.File("/storage/emulated/999/WhatsApp/Media/.Statuses")
        )
        for (dir in possibleDirs) {
            if (dir.exists() && dir.isDirectory) {
                val files = dir.listFiles { f ->
                    val name = f.name.lowercase()
                    !name.startsWith(".nomedia") && (
                        name.endsWith(".mp4") || name.endsWith(".jpg") ||
                        name.endsWith(".jpeg") || name.endsWith(".png") || name.endsWith(".webp")
                    )
                } ?: emptyArray()
                for (file in files.sortedByDescending { it.lastModified() }) {
                    if (seenNames.add(file.name)) {
                        val isVid = file.name.endsWith(".mp4", ignoreCase = true)
                        items.add(
                            StatusItem(
                                id = file.absolutePath,
                                file = file,
                                uri = Uri.fromFile(file).toString(),
                                displayName = file.name,
                                isVideo = isVid
                            )
                        )
                    }
                }
            }
        }

        // 3. Query MediaStore ONLY for files inside .Statuses folder
        try {
            val videoProj = arrayOf(
                android.provider.MediaStore.Video.Media._ID,
                android.provider.MediaStore.Video.Media.DISPLAY_NAME,
                android.provider.MediaStore.Video.Media.DATA
            )
            val videoSel = "${android.provider.MediaStore.Video.Media.DATA} LIKE ?"
            val videoArgs = arrayOf("%.Statuses%")
            app.contentResolver.query(
                android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                videoProj,
                videoSel,
                videoArgs,
                "${android.provider.MediaStore.Video.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DISPLAY_NAME)
                val dataCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Video.Media.DATA)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "status_$id.mp4"
                    val path = c.getString(dataCol) ?: ""
                    if (seenNames.add(name)) {
                        val contentUri = android.content.ContentUris.withAppendedId(
                            android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                            id
                        )
                        val f = if (path.isNotBlank()) java.io.File(path).takeIf { it.exists() } else null
                        items.add(
                            StatusItem(
                                id = contentUri.toString(),
                                file = f,
                                uri = contentUri.toString(),
                                displayName = name,
                                isVideo = true
                            )
                        )
                    }
                }
            }

            val imgProj = arrayOf(
                android.provider.MediaStore.Images.Media._ID,
                android.provider.MediaStore.Images.Media.DISPLAY_NAME,
                android.provider.MediaStore.Images.Media.DATA
            )
            val imgSel = "${android.provider.MediaStore.Images.Media.DATA} LIKE ?"
            val imgArgs = arrayOf("%.Statuses%")
            app.contentResolver.query(
                android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                imgProj,
                imgSel,
                imgArgs,
                "${android.provider.MediaStore.Images.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DISPLAY_NAME)
                val dataCol = c.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media.DATA)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "status_$id.jpg"
                    val path = c.getString(dataCol) ?: ""
                    if (seenNames.add(name)) {
                        val contentUri = android.content.ContentUris.withAppendedId(
                            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                            id
                        )
                        val f = if (path.isNotBlank()) java.io.File(path).takeIf { it.exists() } else null
                        items.add(
                            StatusItem(
                                id = contentUri.toString(),
                                file = f,
                                uri = contentUri.toString(),
                                displayName = name,
                                isVideo = false
                            )
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.e("KCStatus", "MediaStore status scan error: ${e.message}")
        }

        val savedPrefs = app.getSharedPreferences("kc_saved_statuses", android.content.Context.MODE_PRIVATE)
        val savedNamesSet = (savedPrefs.getStringSet("saved_status_names", emptySet()) ?: emptySet()).toMutableSet()
        try {
            val pubMovDir = java.io.File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES),
                "KC Player Status"
            )
            val pubPicDir = java.io.File(
                android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES),
                "KC Player Status"
            )
            pubMovDir.listFiles()?.forEach { savedNamesSet.add(it.name) }
            pubPicDir.listFiles()?.forEach { savedNamesSet.add(it.name) }
        } catch (_: Exception) {}

        val markedItems = items.map { st ->
            val isAlreadySaved = st.isSaved ||
                savedNamesSet.contains(st.displayName) ||
                (st.file != null && savedNamesSet.contains(st.file.name))
            st.copy(isSaved = isAlreadySaved)
        }

        _uiState.value = _uiState.value.copy(statusItems = markedItems)
    }
}

internal fun KCPlayerViewModel.saveStatusItemImpl(statusItem: StatusItem) {
    if (statusItem.isSaved) {
        return
    }
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val fileName = statusItem.displayName.ifBlank {
                statusItem.file?.name ?: "KC_Status_${System.currentTimeMillis()}.${if (statusItem.isVideo) "mp4" else "jpg"}"
            }
            val savedPrefs = app.getSharedPreferences("kc_saved_statuses", android.content.Context.MODE_PRIVATE)
            val existingSaved = savedPrefs.getStringSet("saved_status_names", emptySet()) ?: emptySet()
            if (existingSaved.contains(fileName)) {
                _uiState.value = _uiState.value.copy(
                    statusItems = _uiState.value.statusItems.map {
                        if (it.id == statusItem.id || it.displayName == fileName) it.copy(isSaved = true) else it
                    }
                )
                return@launch
            }

            val mimeType = if (statusItem.isVideo) "video/mp4" else "image/jpeg"
            var savedOk = false
            var savedFilePath: String? = null

            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = app.contentResolver
                val collection = if (statusItem.isVideo) {
                    android.provider.MediaStore.Video.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relPath = if (statusItem.isVideo) {
                    "${android.os.Environment.DIRECTORY_MOVIES}/KC Player Status"
                } else {
                    "${android.os.Environment.DIRECTORY_PICTURES}/KC Player Status"
                }
                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                    put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val destUri = resolver.insert(collection, values)
                if (destUri != null) {
                    resolver.openOutputStream(destUri)?.use { outStream ->
                        val inStream = when {
                            statusItem.file != null && statusItem.file.exists() -> java.io.FileInputStream(statusItem.file)
                            statusItem.uri.isNotBlank() -> resolver.openInputStream(Uri.parse(statusItem.uri))
                            else -> null
                        }
                        inStream?.use { input ->
                            input.copyTo(outStream)
                            savedOk = true
                        }
                    }
                    values.clear()
                    values.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(destUri, values, null, null)
                }
            }

            if (!savedOk) {
                val basePubDir = if (statusItem.isVideo) {
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_MOVIES)
                } else {
                    android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_PICTURES)
                }
                val targetDir = java.io.File(basePubDir, "KC Player Status")
                if (!targetDir.exists()) targetDir.mkdirs()
                val targetFile = java.io.File(targetDir, fileName)
                val srcFile = statusItem.file
                if (srcFile != null && srcFile.exists()) {
                    srcFile.copyTo(targetFile, overwrite = true)
                    savedOk = true
                    savedFilePath = targetFile.absolutePath
                } else if (statusItem.uri.isNotBlank()) {
                    app.contentResolver.openInputStream(Uri.parse(statusItem.uri))?.use { input ->
                        java.io.FileOutputStream(targetFile).use { output ->
                            input.copyTo(output)
                            savedOk = true
                            savedFilePath = targetFile.absolutePath
                        }
                    }
                }
            }

            if (savedOk) {
                savedFilePath?.let { path ->
                    runCatching {
                        android.media.MediaScannerConnection.scanFile(
                            app,
                            arrayOf(path),
                            arrayOf(mimeType),
                            null
                        )
                    }
                }
                val updatedSet = existingSaved.toMutableSet().apply { add(fileName) }
                savedPrefs.edit().putStringSet("saved_status_names", updatedSet).apply()
                _uiState.value = _uiState.value.copy(
                    statusItems = _uiState.value.statusItems.map {
                        if (it.id == statusItem.id || it.displayName == fileName) it.copy(isSaved = true) else it
                    }
                )
                scanAllMedia()
            }
        } catch (e: Exception) {
            Log.e("KCPlayer", "Failed to save status: ${e.message}")
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                android.widget.Toast.makeText(app, "Could not save status: ${e.localizedMessage}", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
}

internal fun KCPlayerViewModel.searchOnlineSubtitlesImpl(query: String, language: String) {
    val rawInput = query.trim().ifBlank { playbackState.value.currentItem?.title ?: "" }
    val cleanQuery = sanitizeMediaTitleForSearch(rawInput).ifBlank { rawInput.ifBlank { "Movie" } }
    _uiState.value = _uiState.value.copy(
        isSearchingOnlineSubtitles = true,
        onlineSubtitleLanguage = language,
        onlineSubtitleStatusMessage = "Searching online subtitles for \"$cleanQuery\" ($language)..."
    )
    viewModelScope.launch(Dispatchers.IO) {
        val results = mutableListOf<OnlineSubtitleItem>()
        val langCode = when (language.lowercase()) {
            "hindi" -> "hin"
            "spanish" -> "spa"
            "french" -> "fre"
            "japanese" -> "jpn"
            "korean" -> "kor"
            "german" -> "ger"
            else -> "eng"
        }
        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        // 1. OpenSubtitles REST API search by query
        try {
            val osUrl = "https://rest.opensubtitles.org/search/query-${Uri.encode(cleanQuery)}/sublanguageid-$langCode"
            val req = okhttp3.Request.Builder()
                .url(osUrl)
                .header("User-Agent", "TemporaryUserAgent")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.trim().startsWith("[")) {
                        val jsonArr = org.json.JSONArray(body)
                        for (i in 0 until minOf(jsonArr.length(), 12)) {
                            val obj = jsonArr.getJSONObject(i)
                            val dlLink = obj.optString("SubDownloadLink", "").ifBlank {
                                obj.optString("ZipDownloadLink", "")
                            }
                            if (dlLink.isNotBlank()) {
                                results.add(
                                    OnlineSubtitleItem(
                                        id = obj.optString("IDSubtitleFile", "os_$i"),
                                        title = obj.optString("SubFileName", "$cleanQuery.$langCode.srt"),
                                        language = language,
                                        provider = "OpenSubtitles.org",
                                        format = obj.optString("SubFormat", "srt").uppercase(),
                                        downloads = obj.optString("SubDownloadsCnt", "1200").toIntOrNull() ?: 1200,
                                        rating = obj.optString("SubRating", "9.5").takeIf { it != "0.0" } ?: "9.5",
                                        releaseName = obj.optString("MovieReleaseName", cleanQuery),
                                        downloadUrl = dlLink
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("KCSubtitles", "OpenSubtitles direct query error: ${e.message}")
        }

        // 2. Resolve IMDb ID via IMDb suggestion API and query OpenSubtitles by IMDb ID
        if (results.isEmpty()) {
            try {
                val firstChar = cleanQuery.firstOrNull { it.isLetterOrDigit() }?.lowercaseChar() ?: 'm'
                val imdbUrl = "https://v3.sg.media-imdb.com/suggestion/$firstChar/${Uri.encode(cleanQuery.lowercase())}.json"
                val imdbReq = okhttp3.Request.Builder()
                    .url(imdbUrl)
                    .header("User-Agent", "Mozilla/5.0")
                    .build()
                var imdbIdDigits = ""
                client.newCall(imdbReq).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = org.json.JSONObject(resp.body?.string().orEmpty())
                        val dArr = root.optJSONArray("d")
                        if (dArr != null && dArr.length() > 0) {
                            val rawId = dArr.getJSONObject(0).optString("id", "")
                            if (rawId.startsWith("tt")) {
                                imdbIdDigits = rawId.removePrefix("tt")
                            }
                        }
                    }
                }
                if (imdbIdDigits.isNotBlank()) {
                    val osImdbUrl = "https://rest.opensubtitles.org/search/imdbid-$imdbIdDigits/sublanguageid-$langCode"
                    val osReq = okhttp3.Request.Builder()
                        .url(osImdbUrl)
                        .header("User-Agent", "TemporaryUserAgent")
                        .build()
                    client.newCall(osReq).execute().use { resp ->
                        if (resp.isSuccessful) {
                            val body = resp.body?.string().orEmpty()
                            if (body.trim().startsWith("[")) {
                                val jsonArr = org.json.JSONArray(body)
                                for (i in 0 until minOf(jsonArr.length(), 10)) {
                                    val obj = jsonArr.getJSONObject(i)
                                    val dlLink = obj.optString("SubDownloadLink", "").ifBlank {
                                        obj.optString("ZipDownloadLink", "")
                                    }
                                    if (dlLink.isNotBlank()) {
                                        results.add(
                                            OnlineSubtitleItem(
                                                id = obj.optString("IDSubtitleFile", "os_imdb_$i"),
                                                title = obj.optString("SubFileName", "$cleanQuery.$langCode.srt"),
                                                language = language,
                                                provider = "OpenSubtitles (IMDb)",
                                                format = obj.optString("SubFormat", "srt").uppercase(),
                                                downloads = obj.optString("SubDownloadsCnt", "950").toIntOrNull() ?: 950,
                                                rating = obj.optString("SubRating", "9.4").takeIf { it != "0.0" } ?: "9.4",
                                                releaseName = obj.optString("MovieReleaseName", cleanQuery),
                                                downloadUrl = dlLink
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.w("KCSubtitles", "IMDb subtitle lookup error: ${e.message}")
            }
        }

        // 3. Also query LRCLIB synced captions/lyrics for music videos & songs (converts real timed LRC to SRT on download)
        try {
            val lrcUrl = "https://lrclib.net/api/search?q=${Uri.encode(cleanQuery)}"
            val lrcReq = okhttp3.Request.Builder()
                .url(lrcUrl)
                .header("User-Agent", "KCPlayer Android/1.0")
                .build()
            client.newCall(lrcReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.trim().startsWith("[")) {
                        val arr = org.json.JSONArray(body)
                        for (i in 0 until minOf(arr.length(), 6)) {
                            val obj = arr.getJSONObject(i)
                            val synced = obj.optString("syncedLyrics", "").takeIf { it != "null" }.orEmpty()
                            val lrcId = obj.optInt("id", -1)
                            if (synced.isNotBlank() && lrcId > 0) {
                                val tName = obj.optString("trackName", cleanQuery)
                                val aName = obj.optString("artistName", "")
                                results.add(
                                    OnlineSubtitleItem(
                                        id = "lrclib_$lrcId",
                                        title = "$tName ${if (aName.isNotBlank()) "- $aName" else ""}.srt",
                                        language = language,
                                        provider = "LRCLIB Timed Captions",
                                        format = "SRT",
                                        downloads = 3200,
                                        rating = "9.8",
                                        releaseName = "$tName ${if (aName.isNotBlank()) "• $aName" else ""}",
                                        downloadUrl = "https://lrclib.net/api/get/$lrcId"
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("KCSubtitles", "LRCLIB caption lookup error: ${e.message}")
        }

        _uiState.value = _uiState.value.copy(
            isSearchingOnlineSubtitles = false,
            onlineSubtitleResults = results,
            onlineSubtitleStatusMessage = if (results.isNotEmpty()) {
                "Found ${results.size} online subtitles for \"$cleanQuery\""
            } else {
                "No online subtitles found for \"$cleanQuery\". Try a simpler movie or song name."
            }
        )
    }
}

private const val MAX_SUBTITLE_BYTES = 5 * 1024 * 1024 // 5 MB safety limit against OOM / zip bombs

private val sharedSubtitleHttpClient: okhttp3.OkHttpClient by lazy {
    okhttp3.OkHttpClient.Builder()
        .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
}

private fun readStreamCapped(input: java.io.InputStream, maxBytes: Int = MAX_SUBTITLE_BYTES): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val r = input.read(buf)
        if (r <= 0) break
        total += r
        if (total > maxBytes) {
            throw java.io.IOException("Subtitle payload exceeds ${maxBytes / (1024 * 1024)} MB safety limit")
        }
        out.write(buf, 0, r)
    }
    return out.toByteArray()
}

internal fun KCPlayerViewModel.downloadAndApplyOnlineSubtitleImpl(item: OnlineSubtitleItem) {
    val safeDownloadUrl = com.kclab.kcplayer.downloader.ProMediaParser.validateHttpUrl(item.downloadUrl)
    if (safeDownloadUrl == null) {
        android.widget.Toast.makeText(app, "Invalid subtitle download URL", android.widget.Toast.LENGTH_SHORT).show()
        return
    }
    _uiState.value = _uiState.value.copy(
        onlineSubtitleStatusMessage = "Downloading ${item.title} from ${item.provider}..."
    )
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val subDir = java.io.File(app.filesDir, "downloaded_subtitles")
            if (!subDir.exists()) subDir.mkdirs()
            val safeName = item.title
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace("..", "_")
                .trimStart('.')
                .ifBlank { "subtitle_${System.currentTimeMillis()}" }
                .take(96)
            val targetFile = java.io.File(
                subDir,
                if (safeName.endsWith(".srt", true) || safeName.endsWith(".vtt", true)) safeName else "$safeName.srt"
            )
            if (!targetFile.canonicalPath.startsWith(subDir.canonicalPath + java.io.File.separator)) {
                throw SecurityException("Invalid subtitle file path")
            }

            val req = okhttp3.Request.Builder()
                .url(safeDownloadUrl)
                .header("User-Agent", "TemporaryUserAgent")
                .build()

            var downloadedContent = ""
            sharedSubtitleHttpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val bytes = resp.body?.byteStream()?.use { readStreamCapped(it) } ?: ByteArray(0)
                    if (bytes.isNotEmpty()) {
                        downloadedContent = when {
                            safeDownloadUrl.contains("lrclib.net/api/get/") -> {
                                val json = org.json.JSONObject(String(bytes, Charsets.UTF_8))
                                val syncedLrc = json.optString("syncedLyrics", "")
                                val plainLrc = json.optString("plainLyrics", "")
                                convertLrcToSrtHelper(syncedLrc.ifBlank { plainLrc })
                            }
                            bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte() -> {
                                java.util.zip.GZIPInputStream(java.io.ByteArrayInputStream(bytes)).use { gis ->
                                    String(readStreamCapped(gis), Charsets.UTF_8)
                                }
                            }
                            bytes.size >= 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte() -> {
                                var extracted = ""
                                java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(bytes)).use { zis ->
                                    var entry = zis.nextEntry
                                    var inspected = 0
                                    while (entry != null && inspected < 32) {
                                        inspected++
                                        val eName = entry.name.lowercase(java.util.Locale.US)
                                        if (!entry.isDirectory && (eName.endsWith(".srt") || eName.endsWith(".vtt") || eName.endsWith(".ass"))) {
                                            extracted = String(readStreamCapped(zis), Charsets.UTF_8)
                                            break
                                        }
                                        entry = zis.nextEntry
                                    }
                                }
                                extracted
                            }
                            else -> String(bytes, Charsets.UTF_8)
                        }
                    }
                }
            }

            if (downloadedContent.isBlank()) {
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    _uiState.value = _uiState.value.copy(
                        onlineSubtitleStatusMessage = "Failed to download subtitle file from server."
                    )
                    android.widget.Toast.makeText(
                        app,
                        "Could not download subtitle from server",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            targetFile.writeText(downloadedContent, Charsets.UTF_8)

            kotlinx.coroutines.withContext(Dispatchers.Main) {
                playbackManager.loadExternalSubtitle(Uri.fromFile(targetFile))
                _uiState.value = _uiState.value.copy(
                    isOnlineSubtitleDialogVisible = false,
                    onlineSubtitleStatusMessage = "Downloaded & applied: ${item.title}"
                )
            }
        } catch (e: Exception) {
            Log.e("KCSubtitles", "Subtitle download failed: ${e.message}")
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _uiState.value = _uiState.value.copy(
                    onlineSubtitleStatusMessage = "Error downloading subtitle: ${e.localizedMessage}"
                )
                android.widget.Toast.makeText(
                    app,
                    "Failed to download subtitle",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}

private fun convertLrcToSrtHelper(lrcText: String): String {
    if (lrcText.isBlank()) return ""
    val timeRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\](.*)""")
    data class LrcCue(val timeMs: Long, val text: String)
    val cues = mutableListOf<LrcCue>()
    for (line in lrcText.lines()) {
        val m = timeRegex.find(line.trim())
        if (m != null) {
            val min = m.groupValues[1].toLongOrNull() ?: 0L
            val sec = m.groupValues[2].toLongOrNull() ?: 0L
            val fracStr = m.groupValues.getOrNull(3).orEmpty().padEnd(3, '0').take(3)
            val ms = fracStr.toLongOrNull() ?: 0L
            val txt = m.groupValues[4].trim()
            if (txt.isNotBlank()) {
                cues.add(LrcCue(min * 60_000L + sec * 1000L + ms, txt))
            }
        }
    }
    if (cues.isEmpty()) {
        val plainLines = lrcText.lines().map { it.trim() }.filter { it.isNotBlank() }
        return buildString {
            plainLines.forEachIndexed { idx, line ->
                val startMs = idx * 4000L
                val endMs = (idx + 1) * 4000L - 100L
                appendLine(idx + 1)
                appendLine("${formatSrtTimeHelper(startMs)} --> ${formatSrtTimeHelper(endMs)}")
                appendLine(line)
                appendLine()
            }
        }
    }
    return buildString {
        for (i in cues.indices) {
            val startMs = cues[i].timeMs
            val endMs = if (i + 1 < cues.size) {
                (cues[i + 1].timeMs - 80L).coerceAtLeast(startMs + 1200L)
            } else {
                startMs + 5000L
            }
            appendLine(i + 1)
            appendLine("${formatSrtTimeHelper(startMs)} --> ${formatSrtTimeHelper(endMs)}")
            appendLine(cues[i].text)
            appendLine()
        }
    }
}

private fun formatSrtTimeHelper(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600L
    val mins = (totalSec % 3600L) / 60L
    val secs = totalSec % 60L
    val millis = (ms % 1000L).coerceAtLeast(0L)
    return String.format("%02d:%02d:%02d,%03d", hrs, mins, secs, millis)
}

internal fun KCPlayerViewModel.fetchOnlineLyricsInternalImpl(trackTitle: String, artistName: String): List<OnlineLyricsItem> {
    val cleanTitle = sanitizeMediaTitleForSearch(trackTitle).ifBlank { trackTitle.trim() }
    val cleanArtist = artistName.trim()
        .takeUnless { it.equals("Unknown Artist", true) || it.equals("Unknown", true) || it.contains("x", true) && it.all { c -> c.isDigit() || c == 'x' } }
        ?.let { sanitizeMediaTitleForSearch(it) }
        .orEmpty()

    val results = mutableListOf<OnlineLyricsItem>()
    val client = okhttp3.OkHttpClient.Builder()
        .connectTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(7, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    // 1. Primary query on LRCLIB (with title + artist, then title-only if needed)
    val queries = listOfNotNull(
        "$cleanTitle $cleanArtist".trim().takeIf { it.isNotBlank() },
        cleanTitle.takeIf { it != "$cleanTitle $cleanArtist".trim() && it.isNotBlank() }
    )
    for (q in queries) {
        if (results.isNotEmpty()) break
        try {
            val url = "https://lrclib.net/api/search?q=${Uri.encode(q)}"
            val req = okhttp3.Request.Builder()
                .url(url)
                .header("User-Agent", "KCPlayer Android/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    if (body.trim().startsWith("[")) {
                        val jsonArr = org.json.JSONArray(body)
                        for (i in 0 until minOf(jsonArr.length(), 12)) {
                            val obj = jsonArr.getJSONObject(i)
                            val synced = obj.optString("syncedLyrics", "").takeIf { it != "null" } ?: ""
                            val plain = obj.optString("plainLyrics", "").takeIf { it != "null" } ?: ""
                            if (synced.isNotBlank() || plain.isNotBlank()) {
                                results.add(
                                    OnlineLyricsItem(
                                        id = "lrc_${obj.optInt("id", i)}",
                                        trackName = obj.optString("trackName", cleanTitle),
                                        artistName = obj.optString("artistName", cleanArtist.ifBlank { "Artist" }),
                                        albumName = obj.optString("albumName", ""),
                                        provider = if (synced.isNotBlank()) "LRCLIB Synced (.LRC)" else "LRCLIB Plain",
                                        isSynced = synced.isNotBlank(),
                                        syncedLyrics = synced,
                                        plainLyrics = plain
                                    )
                                )
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("KCLyrics", "LRCLIB search error: ${e.message}")
        }
    }

    // 2. Secondary fallback to api.lyrics.ovh if LRCLIB had no matches and artist + title are available
    if (results.isEmpty() && cleanTitle.isNotBlank()) {
        try {
            val artistForOvh = cleanArtist.ifBlank {
                if (trackTitle.contains("-")) trackTitle.substringBefore("-").trim() else ""
            }
            val titleForOvh = if (trackTitle.contains("-") && cleanArtist.isBlank()) {
                sanitizeMediaTitleForSearch(trackTitle.substringAfter("-"))
            } else {
                cleanTitle
            }
            if (artistForOvh.isNotBlank() && titleForOvh.isNotBlank()) {
                val ovhUrl = "https://api.lyrics.ovh/v1/${Uri.encode(artistForOvh)}/${Uri.encode(titleForOvh)}"
                val req = okhttp3.Request.Builder()
                    .url(ovhUrl)
                    .header("User-Agent", "KCPlayer Android/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val obj = org.json.JSONObject(resp.body?.string().orEmpty())
                        val lyricsText = obj.optString("lyrics", "").trim()
                        if (lyricsText.isNotBlank()) {
                            results.add(
                                OnlineLyricsItem(
                                    id = "ovh_${titleForOvh.hashCode()}",
                                    trackName = titleForOvh,
                                    artistName = artistForOvh,
                                    albumName = "",
                                    provider = "Lyrics.ovh Online",
                                    isSynced = false,
                                    syncedLyrics = "",
                                    plainLyrics = lyricsText
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("KCLyrics", "Lyrics.ovh error: ${e.message}")
        }
    }

    return results
}

internal fun KCPlayerViewModel.searchOnlineLyricsImpl(trackTitle: String, artistName: String) {
    val cleanTitle = sanitizeMediaTitleForSearch(trackTitle).ifBlank { trackTitle.trim().ifBlank { "Track" } }
    _uiState.value = _uiState.value.copy(
        isSearchingOnlineLyrics = true,
        onlineLyricsStatusMessage = "Searching online lyrics for \"$cleanTitle\"..."
    )
    viewModelScope.launch(Dispatchers.IO) {
        val results = fetchOnlineLyricsInternalImpl(trackTitle, artistName)
        _uiState.value = _uiState.value.copy(
            isSearchingOnlineLyrics = false,
            onlineLyricsResults = results,
            onlineLyricsStatusMessage = if (results.isNotEmpty()) {
                "Found ${results.size} online lyric matches"
            } else {
                "No lyrics found online for \"$cleanTitle\". Try editing the song or artist name above."
            }
        )
    }
}

internal fun KCPlayerViewModel.downloadAndApplyOnlineLyricsImpl(mediaId: String, item: OnlineLyricsItem) {
    val content = item.syncedLyrics.ifBlank { item.plainLyrics }.trim()
    val currentItem = playbackState.value.currentItem
    val currentMap = _uiState.value.customLyrics.toMutableMap()
    if (mediaId.isNotBlank()) currentMap[mediaId] = content
    currentItem?.mediaId?.takeIf { it.isNotBlank() }?.let { currentMap[it] = content }
    currentItem?.title?.trim()?.takeIf { it.isNotBlank() }?.let { currentMap[it] = content }
    currentItem?.title?.let { sanitizeMediaTitleForSearch(it) }?.takeIf { it.isNotBlank() }?.let { currentMap[it] = content }
    if (item.trackName.isNotBlank()) currentMap[item.trackName.trim()] = content

    _uiState.value = _uiState.value.copy(
        customLyrics = currentMap,
        isOnlineLyricsDialogVisible = false,
        onlineLyricsStatusMessage = "Applied synced lyrics from ${item.provider}!"
    )
    viewModelScope.launch(Dispatchers.IO) {
        persistLyricsToDiskAndPrefs(currentMap)
    }
}

internal fun KCPlayerViewModel.checkForAppUpdateImpl(openDialog: Boolean, silent: Boolean = false) {
    if (!silent) {
        _uiState.value = _uiState.value.copy(
            isCheckingAppUpdate = true,
            appUpdateStatusMessage = null
        )
    }

    viewModelScope.launch(Dispatchers.IO) {
        val stateSnapshot = _uiState.value
        val foundNewerUpdate = inAppUpdaterManager.fetchLatestUpdate(
            customJsonUrl = stateSnapshot.appUpdateJsonUrl,
            customDirectApkUrl = stateSnapshot.customDirectApkUrl
        )

        kotlinx.coroutines.withContext(Dispatchers.Main) {
            if (foundNewerUpdate != null && foundNewerUpdate.isUpdateAvailable) {
                val msg = "Update available: v${foundNewerUpdate.latestVersionName}"
                _uiState.value = _uiState.value.copy(
                    isCheckingAppUpdate = false,
                    availableAppUpdate = foundNewerUpdate,
                    isAppUpdateDialogVisible = true,
                    appUpdateStatusMessage = msg
                )
                if (!silent) {
                    android.widget.Toast.makeText(
                        app,
                        msg,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            } else {
                val msg = "You are on the latest version (v${BuildConfig.VERSION_NAME})"
                _uiState.value = _uiState.value.copy(
                    isCheckingAppUpdate = false,
                    availableAppUpdate = if (silent) _uiState.value.availableAppUpdate else null,
                    isAppUpdateDialogVisible = if (silent) _uiState.value.isAppUpdateDialogVisible else false,
                    appUpdateStatusMessage = if (silent) _uiState.value.appUpdateStatusMessage else msg
                )
                if (!silent) {
                    android.widget.Toast.makeText(
                        app,
                        msg,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
}

internal fun KCPlayerViewModel.downloadAndInstallAppUpdateImpl(apkUrl: String, versionLabel: String) {
    val currentUpdate = _uiState.value.availableAppUpdate
    val customApkUrl = _uiState.value.customDirectApkUrl.trim()
    val effectiveUpdate = currentUpdate?.takeIf { it.apkDownloadUrl.isNotBlank() } ?: AppUpdateInfo(
        latestVersionName = versionLabel,
        latestVersionCode = BuildConfig.VERSION_CODE + 1,
        releaseNotes = "",
        apkDownloadUrl = apkUrl.trim(),
        isUpdateAvailable = true
    )
    if (effectiveUpdate.apkDownloadUrl.isBlank()) return
    val allowCustomHost = customApkUrl.isNotBlank() && effectiveUpdate.apkDownloadUrl == customApkUrl
    inAppUpdaterManager.startDownloadAndInstall(
        scope = viewModelScope,
        updateInfo = effectiveUpdate,
        allowCustomHost = allowCustomHost
    )
}

internal fun KCPlayerViewModel.fetchCategoryArtworkIfNeededImpl(categoryKey: String, query: String, isArtist: Boolean) {
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank() || cleanQuery.equals("Unknown Artist", ignoreCase = true) || cleanQuery.equals("Unknown Album", ignoreCase = true)) {
        return
    }
    if (_uiState.value.categoryArtworks.containsKey(categoryKey)) return
    if (!attemptedArtworkKeys.add(categoryKey)) return

    viewModelScope.launch(Dispatchers.IO) {
        val artPrefs = app.getSharedPreferences("kc_category_artwork", android.content.Context.MODE_PRIVATE)
        val cached = artPrefs.getString(categoryKey, null)
        if (!cached.isNullOrBlank()) {
            val updated = _uiState.value.categoryArtworks.toMutableMap()
            updated[categoryKey] = cached
            _uiState.value = _uiState.value.copy(categoryArtworks = updated)
            Log.d("KCArtwork", "Cache hit for $categoryKey -> $cached")
            return@launch
        }

        val client = okhttp3.OkHttpClient.Builder()
            .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .build()

        var imageUrl: String? = null
        try {
            val endpoint = if (isArtist) {
                "https://api.deezer.com/search/artist?q=${Uri.encode(cleanQuery)}&limit=1"
            } else {
                "https://api.deezer.com/search/album?q=${Uri.encode(cleanQuery)}&limit=1"
            }
            val req = okhttp3.Request.Builder()
                .url(endpoint)
                .header("User-Agent", "KCPlayer/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = org.json.JSONObject(resp.body?.string().orEmpty())
                    val data = root.optJSONArray("data")
                    if (data != null && data.length() > 0) {
                        val first = data.getJSONObject(0)
                        imageUrl = if (isArtist) {
                            first.optString("picture_medium").ifBlank { first.optString("picture") }
                        } else {
                            first.optString("cover_medium").ifBlank { first.optString("cover") }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.d("KCArtwork", "Deezer artwork lookup failed for $categoryKey: ${e.message}")
        }

        if (imageUrl.isNullOrBlank()) {
            try {
                val itunesUrl = "https://itunes.apple.com/search?term=${Uri.encode(cleanQuery)}&media=music&limit=1"
                val req = okhttp3.Request.Builder()
                    .url(itunesUrl)
                    .header("User-Agent", "KCPlayer/1.0")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = org.json.JSONObject(resp.body?.string().orEmpty())
                        val results = root.optJSONArray("results")
                        if (results != null && results.length() > 0) {
                            val first = results.getJSONObject(0)
                            imageUrl = first.optString("artworkUrl100").replace("100x100bb", "300x300bb")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d("KCArtwork", "iTunes artwork lookup failed for $categoryKey: ${e.message}")
            }
        }

        val resolvedUrl = imageUrl?.takeIf { it.isNotBlank() }
        if (resolvedUrl != null) {
            artPrefs.edit().putString(categoryKey, resolvedUrl).apply()
            val updated = _uiState.value.categoryArtworks.toMutableMap()
            updated[categoryKey] = resolvedUrl
            _uiState.value = _uiState.value.copy(categoryArtworks = updated)
            Log.d("KCArtwork", "Fetched and cached artwork for $categoryKey -> $resolvedUrl")
        } else {
            Log.d("KCArtwork", "No online artwork found for $categoryKey ($cleanQuery)")
        }
    }
}
