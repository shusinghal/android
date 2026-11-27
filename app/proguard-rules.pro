# Room
-keep class com.memorycurator.app.data.local.** { *; }

# ML Kit & TFLite / LiteRT
-keep class com.google.mlkit.** { *; }
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn org.tensorflow.lite.**
-keep class org.tensorflow.lite.** { *; }

# Keep data models / entities
-keep class com.memorycurator.app.data.local.MediaEntity { *; }
-keep class com.memorycurator.app.feature.albums.model.Album { *; }
-keep class com.memorycurator.app.feature.timeline.model.TimelineGroup { *; }
