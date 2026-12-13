# Annotations module consumer ProGuard rules
# These rules are applied to consumers of this library

# Keep public API classes
-keep public class com.reader.app.features.annotations.model.** { public *; }
-keep public class com.reader.app.features.annotations.manager.** { public *; }
-keep public class com.reader.app.features.annotations.service.** { public *; }
-keep public class com.reader.app.features.annotations.mapper.** { public *; }
-keep public class com.reader.app.features.annotations.renderer.** { public *; }
-keep public class com.reader.app.features.annotations.export.** { public *; }
-keep public class com.reader.app.features.annotations.sync.** { public *; }
-keep public class com.reader.app.features.annotations.viewmodel.** { public *; }

# Keep annotations for public API
-keep @interface com.reader.app.features.annotations.** { *; }