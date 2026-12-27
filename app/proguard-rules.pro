# The source is open: names are kept, so that the details of a crash can be read.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
# kotlinx.serialization keeps what it needs through its own rules; keep the API models' serializers.
-keepclassmembers class email.dakiya.android.api.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class email.dakiya.android.api.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
# Optional parts of jsoup, not on the phone.
-dontwarn com.google.re2j.**
-dontwarn org.jspecify.annotations.**
