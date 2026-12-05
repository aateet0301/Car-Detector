# Car 360 ProGuard / R8 Rules
-keepattributes Signature
-keepattributes *Annotation*

# Retrofit & OkHttp
-dontwarn retrofit2.**
-keep class retrofit2.** { *; }
-keepattributes Exceptions

# Moshi DTOs & Kotlin Reflection
-keepclassmembers class com.example.data.remote.** { *; }
-keep class com.example.data.remote.** { *; }

# Room Entities & Database
-keep class com.example.data.local.** { *; }

# Strip debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
