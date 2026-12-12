# MirrorStore ProGuard / R8 configuration

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.mirrorstore.app.**$$serializer { *; }
-keepclassmembers class com.mirrorstore.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.mirrorstore.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit & OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-keepattributes Signature, InnerClasses, EnclosingMethod
-keepattributes RuntimeVisibleAnnotations, RuntimeVisibleParameterAnnotations
-keepclassmembers,allowshrinking,allowobfuscation interface * {
    @retrofit2.http.* <methods>;
}

# Jsoup HTML Parser
-keeppackagenames org.jsoup.nodes
-dontwarn org.jsoup.**

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Shizuku optional runtime integration
-dontwarn rikka.shizuku.**
-keep class rikka.shizuku.** { *; }

# Keep BroadcastReceivers used by PackageInstaller PendingIntent callbacks
-keep class com.mirrorstore.app.installer.InstallResultReceiver { *; }
-keep class com.mirrorstore.app.download.DownloadActionReceiver { *; }
