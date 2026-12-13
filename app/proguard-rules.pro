# Keep rules for RUNTRACK release builds (R8 full mode)

# Keep Room entities, converters, database, and status enum used by reflection/type converters
-keep class com.runtrack.app.data.model.** { *; }
-keep class com.runtrack.app.data.local.** { *; }
-keep enum com.runtrack.app.domain.model.RunStatus { *; }

# Keep Backup/GPX models and custom exception classes for clear runtime diagnostics
-keep class com.runtrack.app.export.BackupManifest { *; }
-keep class com.runtrack.app.export.BackupException { *; }
-keep class com.runtrack.app.export.BackupException$* { *; }

# Keep osmdroid classes used via reflection and tile provider factories
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**

# Preserve source file names and line numbers in stack traces
-keepattributes SourceFile,LineNumberTable
