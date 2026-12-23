# Keep JNI bridge class and native method names intact for Rust FFI
-keep class io.github.baynobu.assignmentlog.core.RustCoreBridge {
    native <methods>;
}

# Keep kotlinx.serialization DTOs, enums, and serializers intact under R8
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class io.github.baynobu.assignmentlog.core.** { *; }
-keep,includedescriptorclasses class io.github.baynobu.assignmentlog.core.**$$serializer { *; }

# pdfbox-android references optional JPEG2000 decoder not used for text extraction
-dontwarn com.gemalto.jp2.JP2Decoder

# Remove verbose logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
