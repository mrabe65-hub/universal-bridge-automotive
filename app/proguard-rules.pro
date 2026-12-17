# Keep Universal Bridge core model classes for reflection/serialization if minified
-keep class com.universalbridge.automotive.core.model.** { *; }

# Keep osmdroid classes used via reflection / XML inflation
-keep class org.osmdroid.** { *; }
-dontwarn org.osmdroid.**
