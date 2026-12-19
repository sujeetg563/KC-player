package com.kclab.kcplayer.ui.components

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.kclab.kcplayer.ui.theme.AppIcons
import com.kclab.kcplayer.ui.theme.KCTheme
import java.util.concurrent.ConcurrentHashMap

private val folderSystemIconCache = ConcurrentHashMap<String, ImageBitmap>()
private val folderNoSystemIconSet = ConcurrentHashMap.newKeySet<String>()
@Volatile
private var installedAppLabelToPackageMap: Map<String, String>? = null

private fun resolveAppPackageCandidates(folderName: String, ownPackageName: String): List<String> {
    val lower = folderName.lowercase().trim()
    return when {
        lower.contains("kc player") || lower.contains("kcplayer") || lower.contains("kc_player") ||
            lower.contains("qshot") || lower.contains("kcstudio") || lower == "kc" ->
            listOf(ownPackageName)
        lower.contains("whatsapp business") || lower.contains("wa business") ->
            listOf("com.whatsapp.w4b", "com.whatsapp")
        lower.contains("whatsapp") || lower.contains("wa ") || lower.startsWith("wa_") ||
            lower == "statuses" || lower == ".statuses" ->
            listOf("com.whatsapp", "com.whatsapp.w4b")
        lower.contains("telegram") || lower == "tg" ->
            listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
        lower.contains("instagram") || lower.contains("insta") || lower.contains("ig ") ->
            listOf("com.instagram.android")
        lower.contains("youtube") || lower == "yt" ->
            listOf("com.google.android.youtube", "app.revanced.android.youtube")
        lower.contains("tiktok") || lower.contains("musically") ->
            listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        lower.contains("facebook") || lower == "fb" ->
            listOf("com.facebook.katana", "com.facebook.lite", "com.facebook.orca")
        lower.contains("snapchat") ->
            listOf("com.snapchat.android")
        lower.contains("twitter") || lower == "x" ->
            listOf("com.twitter.android")
        lower.contains("vidmate") ->
            listOf("com.nemo.vidmate")
        lower.contains("snaptube") ->
            listOf("com.snaptube.premium")
        lower.contains("capcut") ->
            listOf("com.lemon.lvoverseas")
        lower.contains("vlognow") || lower == "vn" ->
            listOf("com.frontrow.vlog")
        lower.contains("inshot") ->
            listOf("com.camerasideas.instashot")
        lower.contains("kinemaster") ->
            listOf("com.nexstreaming.app.kinemasterfree")
        lower.contains("xender") ->
            listOf("cn.xender")
        lower.contains("shareit") ->
            listOf("com.lenovo.anyshare.gps")
        lower.contains("mx player") || lower == "mxplayer" ->
            listOf("com.mxtech.videoplayer.ad", "com.mxtech.videoplayer.pro")
        lower.contains("vlc") ->
            listOf("org.videolan.vlc")
        lower.contains("netflix") ->
            listOf("com.netflix.mediaclient")
        lower.contains("prime") ->
            listOf("com.amazon.avod.thirdpartyclient")
        lower.contains("hotstar") ->
            listOf("in.startv.hotstar")
        lower.contains("spotify") ->
            listOf("com.spotify.music")
        lower.contains("chrome") ->
            listOf("com.android.chrome")
        lower.contains("moj") ->
            listOf("in.mohalla.video")
        lower.contains("josh") ->
            listOf("com.eterno.shortvideos")
        lower.contains("reddit") ->
            listOf("com.reddit.frontpage")
        lower.contains("discord") ->
            listOf("com.discord")
        lower.contains("zoom") ->
            listOf("us.zoom.videomeetings")
        else -> emptyList()
    }
}

private fun getInstalledLauncherAppMap(pm: PackageManager): Map<String, String> {
    installedAppLabelToPackageMap?.let { return it }
    val map = mutableMapOf<String, String>()
    runCatching {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(intent, 0)
        for (info in activities) {
            val pkg = info.activityInfo?.packageName ?: continue
            val label = info.loadLabel(pm)?.toString()?.lowercase()?.trim().orEmpty()
            if (label.length >= 2) {
                map[label] = pkg
                val compact = label.replace(" ", "").replace("_", "").replace("-", "")
                if (compact.length >= 2) {
                    map[compact] = pkg
                }
            }
        }
    }
    installedAppLabelToPackageMap = map
    return map
}

private fun loadSystemIconForFolder(context: Context, folderName: String): ImageBitmap? {
    val key = folderName.lowercase().trim()
    if (key.isEmpty()) return null
    folderSystemIconCache[key]?.let { return it }
    if (folderNoSystemIconSet.contains(key)) return null

    val pm: PackageManager = context.packageManager
    val ownPkg = context.packageName

    // 1. Direct KC Player own app icon check
    if (key.contains("kc player") || key.contains("kcplayer") || key.contains("kc_player") ||
        key.contains("qshot") || key.contains("kcstudio") || key == "kc"
    ) {
        val ownBitmap = runCatching {
            context.applicationInfo.loadIcon(pm).toBitmap(width = 128, height = 128).asImageBitmap()
        }.getOrNull()
        if (ownBitmap != null) {
            folderSystemIconCache[key] = ownBitmap
            return ownBitmap
        }
    }

    // 2. Known package candidates (WhatsApp, Instagram, Telegram, YouTube, etc.)
    val candidates = resolveAppPackageCandidates(key, ownPkg)
    for (pkg in candidates) {
        val drawable = runCatching { pm.getApplicationIcon(pkg) }.getOrNull()
        if (drawable != null) {
            val bitmap = runCatching {
                drawable.toBitmap(width = 128, height = 128).asImageBitmap()
            }.getOrNull()
            if (bitmap != null) {
                folderSystemIconCache[key] = bitmap
                return bitmap
            }
        }
    }

    // 3. System Camera app icon for Camera / DCIM folders
    if (key == "camera" || key == "dcim" || key.contains("camera")) {
        val cameraBitmap = runCatching {
            val camIntent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val resolveInfo = pm.resolveActivity(camIntent, PackageManager.MATCH_DEFAULT_ONLY)
                ?: pm.queryIntentActivities(camIntent, 0).firstOrNull()
            val drawable = resolveInfo?.activityInfo?.applicationInfo?.loadIcon(pm)
                ?: resolveInfo?.loadIcon(pm)
            drawable?.toBitmap(width = 128, height = 128)?.asImageBitmap()
        }.getOrNull()
        if (cameraBitmap != null) {
            folderSystemIconCache[key] = cameraBitmap
            return cameraBitmap
        }
    }

    // 4. Match against any installed launcher app label on the device
    val launcherMap = getInstalledLauncherAppMap(pm)
    val compactKey = key.replace(" ", "").replace("_", "").replace("-", "")
    val matchedPkg = launcherMap[key]
        ?: launcherMap[compactKey]
        ?: launcherMap.entries.firstOrNull { (label, _) ->
            label.length >= 3 && (key.contains(label) || label.contains(key))
        }?.value

    if (matchedPkg != null) {
        val bitmap = runCatching {
            pm.getApplicationIcon(matchedPkg).toBitmap(width = 128, height = 128).asImageBitmap()
        }.getOrNull()
        if (bitmap != null) {
            folderSystemIconCache[key] = bitmap
            return bitmap
        }
    }

    folderNoSystemIconSet.add(key)
    return null
}

private val subtleWatermarkFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0.35f) }
)

private fun resolveAppFolderGlyph(folderName: String): ImageVector? {
    val lower = folderName.lowercase().trim()
    return when {
        lower.contains("whatsapp") || lower.contains("wa ") || lower.startsWith("wa_") ||
            lower == "statuses" || lower == ".statuses" ->
            AppIcons.Chat
        lower.contains("telegram") || lower == "tg" ->
            AppIcons.Send
        lower.contains("snaptube") || lower.contains("vidmate") ->
            AppIcons.Download
        lower.contains("instagram") || lower.contains("insta") || lower.contains("ig ") ->
            AppIcons.PhotoCamera
        lower.contains("youtube") || lower.contains("yt") || lower.contains("tiktok") || lower.contains("musically") ->
            AppIcons.PlayCircleFilled
        lower.contains("facebook") || lower.contains("fb") || lower.contains("capcut") ||
            lower.contains("vn") || lower.contains("vlognow") || lower.contains("inshot") ->
            AppIcons.VideoLibrary
        lower.contains("xender") || lower.contains("shareit") ->
            AppIcons.Share
        lower.contains("camera") || lower == "dcim" ->
            AppIcons.CameraAlt
        lower.contains("bluetooth") ->
            AppIcons.Bluetooth
        else -> null
    }
}

/**
 * Displays ONE unified folder icon for every folder across the app.
 * When a folder corresponds to an app (e.g., WhatsApp, Telegram, Instagram, YouTube),
 * its app icon is softly watermarked in the center of the folder body.
 */
@Composable
fun FolderBrandIcon(
    folderName: String,
    size: Dp = 20.dp,
    modifier: Modifier = Modifier
) {
    val kcColors = KCTheme.colors
    val context = LocalContext.current
    val isTinyInline = size < 22.dp
    val appIconBitmap: ImageBitmap? = remember(folderName, isTinyInline) {
        if (isTinyInline) null else loadSystemIconForFolder(context, folderName)
    }
    val fallbackAppGlyph: ImageVector? = remember(folderName, isTinyInline, appIconBitmap) {
        if (isTinyInline || appIconBitmap != null) null else resolveAppFolderGlyph(folderName)
    }

    val baseBlue = kcColors.kcBrandBlue
    val folderTopBlue = remember(baseBlue, kcColors.isLight) {
        lerp(baseBlue, Color.White, if (kcColors.isLight) 0.22f else 0.18f)
    }
    val folderBottomBlue = remember(baseBlue, kcColors.isLight) {
        lerp(baseBlue, Color.Black, if (kcColors.isLight) 0.14f else 0.24f)
    }
    val folderShadowColor = remember(baseBlue, kcColors.isLight) {
        if (kcColors.isLight) {
            lerp(baseBlue, Color.Black, 0.45f).copy(alpha = 0.24f)
        } else {
            Color.Black.copy(alpha = 0.42f)
        }
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        if (isTinyInline) {
            Icon(
                imageVector = AppIcons.FolderFill,
                contentDescription = folderName,
                tint = kcColors.muted,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Soft layered drop-shadow underneath the blue folder for tactile depth
            Icon(
                imageVector = AppIcons.FolderFill,
                contentDescription = null,
                tint = folderShadowColor,
                modifier = Modifier
                    .fillMaxSize()
                    .offset(y = 2.dp)
            )
            // Blue folder body with subtle vertical top-highlight -> deep-base gradient
            Icon(
                imageVector = AppIcons.FolderFill,
                contentDescription = folderName,
                tint = baseBlue,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(folderTopBlue, baseBlue, folderBottomBlue),
                                startY = 0f,
                                endY = this.size.height
                            ),
                            blendMode = BlendMode.SrcIn
                        )
                    }
            )
        }
        if (!isTinyInline) {
            val watermarkSize = (size.value * 0.40f).dp
            val bodyCenterOffsetY = (size.value * 0.06f).dp
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = subtleWatermarkFilter,
                    modifier = Modifier
                        .offset(y = bodyCenterOffsetY)
                        .size(watermarkSize)
                        .clip(CircleShape)
                        .alpha(0.32f)
                )
            } else if (fallbackAppGlyph != null) {
                Icon(
                    imageVector = fallbackAppGlyph,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.34f),
                    modifier = Modifier
                        .offset(y = bodyCenterOffsetY)
                        .size(watermarkSize)
                )
            }
        }
    }
}
