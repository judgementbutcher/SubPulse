# SubPulse R8 / ProGuard Rules (release shrinking & keep rules)

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class dev.subpulse.app.**$$serializer { *; }
-keepclassmembers class dev.subpulse.app.** {
    *** Companion;
}
-keepclasseswithmembers class dev.subpulse.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**

# AndroidX Security Crypto / Tink
-dontwarn com.google.crypto.tink.**

# ZXing
-dontwarn com.google.zxing.**

# AndroidSVG
-keep class com.caverock.androidsvg.** { *; }
-dontwarn com.caverock.androidsvg.**
