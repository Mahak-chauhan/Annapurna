# ProGuard / R8 Rules for Annapurna Production Builds

# Keep Room Entities, DAOs, and Database
-keep class com.example.annapurna.*Entity { *; }
-keep interface com.example.annapurna.*Dao { *; }
-keep class * extends androidx.room.RoomDatabase

# Keep ViewModels and Data Models
-keep class com.example.annapurna.*ViewModel { *; }
-keep class com.example.annapurna.WebRecipeParserUtil$ParsedWebRecipe { *; }
-keep class com.example.annapurna.BackupHelper$** { *; }

# Keep Media3 ExoPlayer Components
-keep class androidx.media3.** { *; }

# Keep Android AppWidgetProvider & Receivers
-keep class com.example.annapurna.TodayMealWidgetProvider { *; }
-keep class com.example.annapurna.BackupReminderReceiver { *; }

# Protect internal business logic while allowing R8 optimizations
-repackageclasses 'com.example.annapurna.a'
-allowaccessmodification
