# Keep kotlinx serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.tuneq.eq.** {
    *** Companion;
}
-keepclasseswithmembers class com.tuneq.eq.** {
    kotlinx.serialization.KSerializer serializer(...);
}
# UpdateChecker (GitHub release JSON)
-keepclassmembers class com.tuneq.app.UpdateChecker$** {
    *** Companion;
}
-keepclasseswithmembers class com.tuneq.app.UpdateChecker$** {
    kotlinx.serialization.KSerializer serializer(...);
}
