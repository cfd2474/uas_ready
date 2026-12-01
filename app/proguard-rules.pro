# R8 keep rules for UASReady release builds.
# OkHttp, AndroidX, Compose, coroutines and kotlinx.serialization ship their own consumer rules;
# only what they do not cover belongs here. Prefer narrow rules over blanket -keep / -dontwarn.

# Readable crash stacks in Play Console (mapping.txt is embedded in the AAB).
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# kotlinx.serialization: the library's rules keep generated serializers, but a @Serializable
# class's companion is looked up by name in R8 full mode. Keep serializer accessors for our models.
-keepattributes *Annotation*, InnerClasses
-keepclassmembers @kotlinx.serialization.Serializable class com.taksolutions.uasready.** {
    *** Companion;
    *** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.taksolutions.uasready.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-if @kotlinx.serialization.Serializable class com.taksolutions.uasready.**
-keepclassmembers class <1>$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}

# osmdroid: tile providers and modules are loaded reflectively; it ships no consumer rules.
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
