-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.airwise.app.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.airwise.app.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
