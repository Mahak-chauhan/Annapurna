# ProGuard / R8 Rules for Annapurna Production Builds

# Keep Room Entities, DAOs, and Database
-keep class com.example.annapurna.*Entity { *; }
-keep interface com.example.annapurna.*Dao { *; }
-keep class * extends androidx.room.RoomDatabase

# Keep Media3 ExoPlayer Components
-keep class androidx.media3.** { *; }

# Keep Android AppWidgetProvider
-keep class com.example.annapurna.TodayMealWidgetProvider { *; }

# Baseline Profile: androidx.profileinstaller ships its own consumer rules,
# and R8 rewrites the rules in src/release/generated/baselineProfiles to
# match the obfuscated release build, so no extra keep rules are needed here.
