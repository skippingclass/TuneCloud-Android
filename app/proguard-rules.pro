# Keep Kotlinx Serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.tunecloud.app.data.api.dto.**$$serializer { *; }
-keepclassmembers class com.tunecloud.app.data.api.dto.** {
    *** Companion;
}
-keepclasseswithmembers class com.tunecloud.app.data.api.dto.** {
    kotlinx.serialization.KSerializer serializer(...);
}
