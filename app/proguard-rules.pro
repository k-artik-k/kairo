# Keep kotlinx.serialization serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.kairo.core.backup.**$$serializer { *; }
-keepclassmembers class app.kairo.core.backup.** {
    *** Companion;
}
-keepclasseswithmembers class app.kairo.core.backup.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room generated database impl & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep Glance widget receivers and action callbacks
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver
-keep class * implements androidx.glance.appwidget.action.ActionCallback
