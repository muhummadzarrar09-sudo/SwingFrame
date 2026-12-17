# Add project specific ProGuard rules here.
# ML Kit and Media3 ship their own consumer rules; nothing extra required.

# Keep ML Kit pose detection (bundled model entry points)
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# Keep Media3
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
