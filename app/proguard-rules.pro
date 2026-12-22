# Add project specific ProGuard / R8 rules here.

# Shizuku Binder & Provider
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
-keep class moe.shizuku.** { *; }
-dontwarn moe.shizuku.**

# Accessibility Service & WorkManager Workers
-keep class com.example.service.CacheCleanerAccessibilityService { *; }
-keep class com.example.service.ScheduledCleanWorker { *; }

# Room entities, DAOs & Database
-keep class com.example.data.db.** { *; }

# Media3 Transformer & ExifInterface
-keep class androidx.media3.transformer.** { *; }
-keep class androidx.exifinterface.media.ExifInterface { *; }

# Kotlin Coroutines
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-dontwarn kotlinx.coroutines.**
