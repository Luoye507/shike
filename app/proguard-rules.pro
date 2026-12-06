# Keep kotlinx.serialization models
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.ddlradar.app.**$$serializer { *; }
-keepclassmembers class com.ddlradar.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.ddlradar.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
