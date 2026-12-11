# Keep Media3 Transformer / ExoPlayer reflection targets intact while shrinking everything else
-keepclassmembers class androidx.media3.** { *; }
-dontwarn androidx.media3.**
