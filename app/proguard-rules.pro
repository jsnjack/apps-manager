# kotlinx.serialization keep rules
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keep,includedescriptorclasses class io.github.jsnjack.apps.**$$serializer { *; }
-keepclassmembers class io.github.jsnjack.apps.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.jsnjack.apps.** {
    kotlinx.serialization.KSerializer serializer(...);
}
