# Keep kotlinx.serialization serializers & companions under R8 full mode
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.kmab.upstream.engine.**$$serializer { *; }
-keepclassmembers class com.kmab.upstream.engine.** {
    *** Companion;
}
-keepclasseswithmembers class com.kmab.upstream.engine.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room entities and DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep @androidx.room.Dao interface *
