# Annotations module ProGuard rules

# Keep model classes for serialization
-keep class com.reader.app.features.annotations.model.** { *; }

# Keep manager and service classes
-keep class com.reader.app.features.annotations.manager.** { *; }
-keep class com.reader.app.features.annotations.service.** { *; }
-keep class com.reader.app.features.annotations.mapper.** { *; }
-keep class com.reader.app.features.annotations.renderer.** { *; }
-keep class com.reader.app.features.annotations.export.** { *; }
-keep class com.reader.app.features.annotations.sync.** { *; }
-keep class com.reader.app.features.annotations.viewmodel.** { *; }

# Keep Hilt modules
-keep class com.reader.app.features.annotations.di.** { *; }

# Keep UI components
-keep class com.reader.app.features.annotations.ui.** { *; }

# Kotlinx serialization
-keep class kotlinx.serialization.** { *; }
-keep class kotlinx.serialization.json.** { *; }

# Room
-keep class androidx.room.** { *; }

# Coroutines
-keep class kotlinx.coroutines.** { *; }