# Nocturne R8 rules.
# Guard reflection-heavy entry points used by libraries.

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Kotlin metadata used by reflection-based serializers
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepclassmembers class kotlinx.serialization.json.** { *; }

# Keep the playback service reachable from the manifest
-keep class id.nocturne.music.playback.PlaybackService { *; }
