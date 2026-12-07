# Keep kotlinx serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.tuneq.eq.** {
    *** Companion;
}
-keepclasseswithmembers class com.tuneq.eq.** {
    kotlinx.serialization.KSerializer serializer(...);
}
