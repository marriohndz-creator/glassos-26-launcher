-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.glassos.launcher.data.**$$serializer { *; }
-keep,includedescriptorclasses class com.glassos.launcher.system.**$$serializer { *; }
-keepclassmembers class com.glassos.launcher.data.** {
    *** Companion;
}
-keepclassmembers class com.glassos.launcher.system.** {
    *** Companion;
}
-keepclasseswithmembers class com.glassos.launcher.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.glassos.launcher.system.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# Must stay a separate class: phones before Android 13 never load it
-keep class com.glassos.launcher.ui.theme.GlassProgram { *; }
