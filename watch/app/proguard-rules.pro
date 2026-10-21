# kotlinx.serialization (release builds only; debug is not minified)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.anasivs.opengymwatch.**$$serializer { *; }
-keepclassmembers class com.anasivs.opengymwatch.** { *** Companion; }
-keepclasseswithmembers class com.anasivs.opengymwatch.** { kotlinx.serialization.KSerializer serializer(...); }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
