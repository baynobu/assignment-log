# Keep JNI bridge class and native method names intact for Rust FFI
-keep class io.github.baynobu.assignmentlog.core.RustCoreBridge {
    native <methods>;
}

# Keep kotlinx.serialization DTO serializers intact under R8
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class io.github.baynobu.assignmentlog.core.**$$serializer { *; }
-keepclassmembers class io.github.baynobu.assignmentlog.core.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.baynobu.assignmentlog.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Remove verbose logging calls in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}
