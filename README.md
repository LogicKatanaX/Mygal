<div align="center">

# Mygal

**A sleek, ~4 MB offline gallery & focused photo/video editor for Android 11–16+.**

*No ads. No cloud upsells. No internet permission. Just fast browsing, clean edits, and instant cleanup.*

[![Release](https://img.shields.io/badge/Release-v1.0.0-1A73E8?style=flat-square)](https://github.com/LogicKatanaX/Mygal/releases/tag/v1.0.0)
[![Android](https://img.shields.io/badge/Android-11%2B%20(API%2030--35)-3DDC84?style=flat-square)](https://github.com/LogicKatanaX/Mygal/releases/tag/v1.0.0)
[![APK Size](https://img.shields.io/badge/Universal%20APK-~4.05%20MB-informational?style=flat-square)](https://github.com/LogicKatanaX/Mygal/releases/tag/v1.0.0)
[![Offline](https://img.shields.io/badge/Network-100%25%20Offline-success?style=flat-square)](#privacy--lightweight-by-design)

[Download APK (v1.0.0)](https://github.com/LogicKatanaX/Mygal/releases/tag/v1.0.0) · [Why Mygal?](#why-use-mygal-instead-of-your-default-gallery) · [Features](#features) · [Build From Source](#build-from-source)

</div>

---

## Why Use Mygal Instead of Your Default Gallery?

Most stock galleries and Play Store "lightweight" editors force you to choose between **two bad extremes**:
1. **OEM / Cloud Galleries** — bloated with AI upsells, account prompts, cloud sync nags, background telemetry, and multi-step menus just to straighten a photo or trim a clip.
2. **Third-Party Video/Photo Editors** — 60–150+ MB downloads packed with bundled FFmpeg binaries, ads, watermarks, filters you never asked for, and aggressive tracking.

**Mygal takes the opposite approach:** it strips away everything you don't need and perfects the essentials you actually use every day.

| What Matters | Typical Gallery / Editor Apps | **Mygal** |
| :--- | :--- | :--- |
| **APK Size** | 40 – 150+ MB | **~4.05 MB** (R8 minified, universal ABIs) |
| **Privacy & Network** | Analytics, ads, cloud sync prompts | **Zero `INTERNET` permission** — 100% offline |
| **Photo Editing** | Dozens of cluttered filters, stickers, AI tabs | **Crop, ±90° Rotate, and ±45° Degree** — nothing else |
| **Video Trimming** | Slow full re-encode or watermarked exports | **Fast Lossless Mux** (from `00:00`) + **Frame-Accurate Media3** |
| **Pre-Save Clarity** | Surprise failures or huge output files | **Feasibility Check**: free space, codec check & **Original vs. Light** size |
| **Trash / Cleanup** | Buried in settings; takes 4–5 taps to empty | **Quick Clear Bin** right on the snackbar & top bar |
| **OEM Compatibility** | Quirks with duration refresh or popups | Tested & hardened for **Samsung, Poco (MIUI/HyperOS), Realme & Pixel** |

---

## Features

### 1. Fast, Clutter-Free Gallery & Favorites
- **Native System Thumbnail Engine**: Uses Android's hardware-cached `ContentResolver.loadThumbnail()` paired with a bounded in-memory `LruCache` (zero heavy third-party image libraries).
- **Focused Tabs**: Switch cleanly between **All**, **Photos**, **Videos**, **Favorites**, and **Bin**.
- **Instant Favorites**: Tap the heart icon in the viewer or multi-select in the grid for zero-popup favoriting across any Android skin.

### 2. Focused Photo Editor *(Crop · Rotate · Degree)*
No bloated filter carousels—only the three precision adjustments that actually matter:
- **Interactive Crop**: Drag corners or reposition the crop box with live rule-of-thirds guides.
- **Quick Rotate**: One-tap `-90°` and `+90°` turns.
- **Degree Straighten**: Smooth `-45°` to `+45°` tilt slider (`0.5°` steps + `0°` snap reset) with exact WYSIWYG bounding-box math.
- **Save & Save As**: Overwrite the original photo in place (`MediaStore.createWriteRequest`) or save a fresh copy to `Pictures/Mygal`.

### 3. Simple Video Editor *(Trim · Frame Thumbnail Picker)*
- **Dual-Mode Trim Engine**:
  - **Fast Lossless Trim (`MediaExtractor` + `MediaMuxer`)**: Instant, zero-quality-loss trimming when starting from `00:00` in **Original** mode.
  - **Frame-Accurate Trim (`Media3 Transformer`)**: Hardware-accelerated trimming when starting mid-video (`start > 0`) or exporting in **Light** mode (`720p` compact MP4), verifying exact output duration (`30s → 12s` reports `12s` cleanly).
- **Thumbnail Frame Picker**: Scrub an 8-frame filmstrip and slider to pick any frame, export it as a JPEG to `Pictures/Mygal/Thumbnails`, and apply it directly as that video's thumbnail inside Mygal.
- **Save & Save As**: In-place truncation (`truncate(0)`) with `MediaScannerConnection` rescanning so system galleries reflect the updated clip and duration immediately—or **Save As** into `Movies/Mygal`.

### 4. Export Feasibility Check & Size Profiles
Before saving any photo or video, tap the **Feasibility** pill to inspect:
- **Storage Headroom (`StatFs`)**: Confirms enough free space exists (and warns when storage is tight).
- **Codec & Hardware Check (`MediaCodecList`)**: Shows whether fast lossless muxing or hardware H.264 re-encoding will be used.
- **Original vs. Light Toggle**: Compare estimated output sizes side by side and switch between full-resolution **Original** and space-saving **Light** compression (`1920px` @ `80%` for photos, `720p` compact bitrate for videos).

### 5. Delete with Quick Bin Clear
- Moving items to Trash (`Bin`) keeps a 30-day safety net while giving you an immediate **Clear Bin** button right on the snackbar and top bar.
- Inside the **Bin** tab, **Restore** individual items or wipe everything permanently in one tap with **Empty Bin Now** (automatically cleaning up orphaned custom video thumbnails too).

---

## Privacy & Lightweight by Design

Inspect [`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) yourself:
- **No `INTERNET` permission** — Mygal cannot phone home, serve ads, or upload your photos/videos.
- **No bundled FFmpeg, Glide, Coil, Hilt, or `material-icons-extended`** — only 19 tiny XML vector drawables, `ImageDecoder`, `MediaStore`, `MediaExtractor`/`MediaMuxer`, and Jetpack `Media3`.
- **Universal Android 11–16+ Support (`minSdk = 30`, `targetSdk = 35`)** — one `~4.05 MB` APK supports `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`.

---

## Install on Any Android Phone

1. Download **`app-release.apk`** from the [**Latest Release (v1.0.0)**](https://github.com/LogicKatanaX/Mygal/releases/tag/v1.0.0).
2. Open the APK on your phone (Samsung, Poco/Xiaomi, Realme, Pixel, etc.) and allow installation from your browser or file manager if prompted.
3. Grant photo/video access when Mygal opens.

---

## Build From Source

```bash
# Run JVM unit tests (geometry, feasibility, trim validation)
./gradlew testDebugUnitTest

# Build R8-shrunk universal release APK
./gradlew assembleRelease
```

> **Signing Note**: `buildTypes.release` in [`app/build.gradle.kts`](app/build.gradle.kts) uses the local debug signing key so sideloading and local builds work out of the box. Replace it with your own private release keystore before publishing to a public app store.
