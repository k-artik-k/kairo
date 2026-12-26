# Keep kotlinx.serialization serializers across entire app (backup, widget drafts, etc.)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.kairo.**$$serializer { *; }
-keepclassmembers class app.kairo.** {
    *** Companion;
}
-keepclasseswithmembers class app.kairo.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room generated database impl & entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Keep Glance widgets, receivers, and ActionCallbacks (including <init>() constructors)
-keep class * extends androidx.glance.appwidget.GlanceAppWidget { *; }
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver { *; }
-keep class * implements androidx.glance.appwidget.action.ActionCallback { *; }
-keepclassmembers class * implements androidx.glance.appwidget.action.ActionCallback {
    public <init>();
}
