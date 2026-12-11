# Mygal

A small, lightweight multipurpose **Gallery + Photo & Video Editor** for **Android 11+ (API 30–35+)** built with Kotlin, Jetpack Compose (Material 3), and Jetpack Media3.

## Features
- **Lightweight Gallery & Favorites**: Fast grid powered by Android's `ContentResolver.loadThumbnail` and bounded `LruCache`, with `All`, `Photos`, `Videos`, `Favorites`, and `Bin` tabs.
- **Focused Photo Editor**: Strictly **Crop** (interactive drag box), **Rotate** (`-90°` / `+90°`), and **Degree** (`-45°` to `+45°` fine tilt with alignment grid), plus **Save** and **Save As**.
- **Focused Video Editor**:
  - **Simple Trim**: Range slider with live loop preview, fast lossless `MediaMuxer` trim (when starting at `00:00` in Original mode), and frame-accurate `Media3 Transformer` trim.
  - **Thumbnail Frame Picker**: Scrub filmstrip frames, save the selected frame as a JPEG (`Pictures/Mygal/Thumbnails`), and set it as the video's thumbnail inside Mygal.
  - **Save & Save As**: In-place replacement (with `MediaScannerConnection` refresh) or save as a new MP4 in `Movies/Mygal`.
- **Feasibility Check & Output Profiles**: Pre-export storage (`StatFs`), codec (`MediaCodecList`), and size estimation check with **Original** and **Light** output options.
- **Quick Bin Clear**: Move items to system Trash (`Bin`) with an immediate **Clear Bin** snackbar/top-bar button and **Empty Bin Now** / **Restore** inside the Bin tab.

## Build
```bash
./gradlew testDebugUnitTest
./gradlew assembleRelease
```

> **Note**: `buildTypes.release` uses the local debug signing key in `app/build.gradle.kts` for convenient sideloading; replace it with a private release keystore before publishing to a store.
