# Kitbag-Android R8 / ProGuard keep rules

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.kosuke.kitbag.**$$serializer { *; }
-keepclassmembers class dev.kosuke.kitbag.** {
    *** Companion;
}
-keepclasseswithmembers class dev.kosuke.kitbag.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class dev.kosuke.kitbag.core.** { *; }

# PDFBox-Android (suppress optional JVM AWT / BouncyCastle warnings not present on Android)
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn org.bouncycastle.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**

# OkHttp / Okio optional platform providers
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement

# WorkManager & Jetpack Glance AppWidget entrypoints
-keep public class dev.kosuke.kitbag.backup.BackupWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep public class dev.kosuke.kitbag.widgets.** { *; }
-keep public class dev.kosuke.kitbag.calendar.ReminderReceiver { *; }
