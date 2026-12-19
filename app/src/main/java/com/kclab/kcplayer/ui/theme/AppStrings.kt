package com.kclab.kcplayer.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

@Immutable
data class AppStrings(
    val videoTab: String,
    val foldersTab: String,
    val musicTab: String,
    val toolsTab: String,
    val settingTab: String,
    val videoHeader: String,
    val musicHeader: String,
    val toolsHeader: String,
    val settingsHeader: String,
    val quickClips: String,
    val videosSection: String,
    val playAll: String,
    val shuffle: String,
    val searchPlaceholder: String,
    val cancel: String,
    val done: String,
    val close: String,
    val miniPlayer: String,
    val floatingMiniPlayer: String,
    val collapseToDisc: String,
    val expandBar: String,
    val disableMiniPlayer: String,
    val musicQuickSettings: String,
    val videoQuickSettings: String,
    val toolsQuickSettings: String
)

private val EnglishStrings = AppStrings(
    videoTab = "Video",
    foldersTab = "Folders",
    musicTab = "Music",
    toolsTab = "Tools",
    settingTab = "Settings",
    videoHeader = "Video",
    musicHeader = "Music",
    toolsHeader = "Tools",
    settingsHeader = "Settings",
    quickClips = "Shorts",
    videosSection = "VIDEOS",
    playAll = "Play All",
    shuffle = "Shuffle",
    searchPlaceholder = "Search videos, music, folders...",
    cancel = "Cancel",
    done = "Done",
    close = "Close",
    miniPlayer = "Mini Player",
    floatingMiniPlayer = "Floating Mini-Player",
    collapseToDisc = "Disc",
    expandBar = "Expand Bar",
    disableMiniPlayer = "Hidden from player bar",
    musicQuickSettings = "Music Quick Settings",
    videoQuickSettings = "Quick Settings",
    toolsQuickSettings = "Tools Quick Settings"
)

private val HindiStrings = AppStrings(
    videoTab = "वीडियो",
    foldersTab = "फ़ोल्डर",
    musicTab = "संगीत",
    toolsTab = "टूल्स",
    settingTab = "सेटिंग्स",
    videoHeader = "वीडियो",
    musicHeader = "संगीत",
    toolsHeader = "टूल्स",
    settingsHeader = "सेटिंग्स",
    quickClips = "शॉर्ट्स",
    videosSection = "वीडियो",
    playAll = "सभी चलाएं",
    shuffle = "शफ़ल",
    searchPlaceholder = "वीडियो, संगीत, फ़ोल्डर खोजें...",
    cancel = "रद्द करें",
    done = "हो गया",
    close = "बंद करें",
    miniPlayer = "मिनी प्लेयर",
    floatingMiniPlayer = "फ़्लोटिंग मिनी-प्लेयर",
    collapseToDisc = "डिस्क में समेटें",
    expandBar = "बार फैलाएं",
    disableMiniPlayer = "प्लेयर बार से छुपा हुआ",
    musicQuickSettings = "संगीत क्विक सेटिंग्स",
    videoQuickSettings = "क्विक सेटिंग्स",
    toolsQuickSettings = "टूल्स क्विक सेटिंग्स"
)

private val SpanishStrings = AppStrings(
    videoTab = "Video",
    foldersTab = "Carpetas",
    musicTab = "Música",
    toolsTab = "Herram.",
    settingTab = "Ajustes",
    videoHeader = "Video",
    musicHeader = "Música",
    toolsHeader = "Herramientas",
    settingsHeader = "Ajustes",
    quickClips = "Shorts",
    videosSection = "VIDEOS",
    playAll = "Reproducir todo",
    shuffle = "Aleatorio",
    searchPlaceholder = "Buscar videos, música, carpetas...",
    cancel = "Cancelar",
    done = "Listo",
    close = "Cerrar",
    miniPlayer = "Mini Reproductor",
    floatingMiniPlayer = "Mini-Reproductor Flotante",
    collapseToDisc = "Colapsar a Disco",
    expandBar = "Expandir Barra",
    disableMiniPlayer = "Oculto de la barra",
    musicQuickSettings = "Ajustes Rápidos de Música",
    videoQuickSettings = "Ajustes Rápidos de Video",
    toolsQuickSettings = "Ajustes Rápidos de Herramientas"
)

private val ArabicStrings = AppStrings(
    videoTab = "فيديو",
    foldersTab = "المجلدات",
    musicTab = "موسيقى",
    toolsTab = "أدوات",
    settingTab = "الإعدادات",
    videoHeader = "فيديو",
    musicHeader = "موسيقى",
    toolsHeader = "الأدوات",
    settingsHeader = "الإعدادات",
    quickClips = "Shorts",
    videosSection = "الفيديوهات",
    playAll = "تشغيل الكل",
    shuffle = "عشوائي",
    searchPlaceholder = "ابحث عن فيديو أو موسيقى أو مجلد...",
    cancel = "إلغاء",
    done = "تم",
    close = "إغلاق",
    miniPlayer = "المشغل المصغر",
    floatingMiniPlayer = "المشغل المصغر العائم",
    collapseToDisc = "طي إلى قرص",
    expandBar = "توسيع الشريط",
    disableMiniPlayer = "مخفي من الشريط",
    musicQuickSettings = "إعدادات الموسيقى السريعة",
    videoQuickSettings = "إعدادات الفيديو السريعة",
    toolsQuickSettings = "إعدادات الأدوات السريعة"
)

fun resolveAppStrings(appLanguage: String): AppStrings {
    return when (appLanguage.trim().lowercase(Locale.ROOT)) {
        "hindi" -> HindiStrings
        "spanish" -> SpanishStrings
        "arabic" -> ArabicStrings
        "english" -> EnglishStrings
        else -> {
            when (Locale.getDefault().language.lowercase(Locale.ROOT)) {
                "hi" -> HindiStrings
                "es" -> SpanishStrings
                "ar" -> ArabicStrings
                else -> EnglishStrings
            }
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }

object KCStrings {
    val current: AppStrings
        @Composable
        @ReadOnlyComposable
        get() = LocalAppStrings.current
}
