# Keep Kotlin & Coroutines metadata
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers class * {
    @kotlin.Metadata <fields>;
    @kotlin.Metadata <methods>;
}
-dontwarn kotlin.**
-dontwarn kotlinx.coroutines.**
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# Keep App models, ViewModels, UI State, Configs, and Room entities
-keep class com.kclab.kcplayer.UiState { *; }
-keep class com.kclab.kcplayer.DownloadItem { *; }
-keep class com.kclab.kcplayer.AppUpdateInfo { *; }
-keep class com.kclab.kcplayer.*Config { *; }
-keep class com.kclab.kcplayer.VideoChapterItem { *; }
-keep class com.kclab.kcplayer.OnlineSubtitleItem { *; }
-keep class com.kclab.kcplayer.data.model.** { *; }
-keep class com.kclab.kcplayer.data.local.** { *; }
-keep class com.kclab.kcplayer.updater.** { *; }
-keep class com.kclab.kcplayer.downloader.** { *; }
-keep class com.kclab.kcplayer.widget.** { *; }
-keep class com.kclab.kcplayer.KCPlayerApplication { *; }
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Room Database & Explicit Schema Migrations
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.migration.Migration { *; }
-dontwarn androidx.room.**
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao class *

# OkHttp & Coroutines
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
-dontwarn java.lang.invoke.**

# LibVLC Native & JNI Bindings
-keep class org.videolan.libvlc.** { *; }
-keepclassmembers class org.videolan.libvlc.** { *; }
-dontwarn org.videolan.libvlc.**

-keep class com.kclab.kcplayer.player.** { *; }
-keep class com.kclab.kcplayer.util.** { *; }

# Keep enum values() and valueOf() for preference/JSON backup restoration
-keepclassmembers enum com.kclab.kcplayer.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# NewPipeExtractor, Rhino, Jsoup, Protobuf & SLF4J
-keep class org.schabi.newpipe.extractor.** { *; }
-dontwarn org.schabi.newpipe.extractor.**
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.jsoup.**
-dontwarn com.grack.nanojson.**
-dontwarn com.google.protobuf.**
-dontwarn org.slf4j.**
-dontwarn com.google.errorprone.**

# Coil Image Loader, Custom Thumbnail Fetchers, Keyers & MediaDataSource JNI callbacks
-keep class coil.** { *; }
-keep class * implements coil.decode.Decoder$Factory { *; }
-keep class * implements coil.fetch.Fetcher$Factory { *; }
-keep class * implements coil.key.Keyer { *; }
-keep class * extends android.media.MediaDataSource { *; }
-keep class com.kclab.kcplayer.ui.components.VideoThumb { *; }
-keep class com.kclab.kcplayer.ui.components.VideoThumbKeyer { *; }
-keep class com.kclab.kcplayer.ui.components.VideoThumbFetcher { *; }
-keep class com.kclab.kcplayer.ui.components.VideoThumbFetcher$Factory { *; }
-keep class com.kclab.kcplayer.ui.components.ZipThumb { *; }
-keep class com.kclab.kcplayer.ui.components.ZipThumbKeyer { *; }
-keep class com.kclab.kcplayer.ui.components.ZipThumbFetcher { *; }
-keep class com.kclab.kcplayer.ui.components.ZipThumbFetcher$Factory { *; }
-keep class com.kclab.kcplayer.ui.components.ZipEntryMediaDataSource { *; }
-dontwarn coil.**

# Android WebView JavascriptInterface if any
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Strip verbose debug/trace logs in release builds while retaining warnings & errors for diagnostics
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
