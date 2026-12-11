package com.mygal.app.model

import android.net.Uri

enum class MediaFilter(val label: String) {
    ALL("All"),
    PHOTOS("Photos"),
    VIDEOS("Videos"),
    FAVORITES("Favorites"),
    BIN("Bin")
}

enum class ExportMode(val label: String, val subtitle: String) {
    ORIGINAL("Original", "Full quality / fast lossless trim when supported"),
    LIGHT("Light", "Compact file size (smart resize & efficient bitrate)")
}

enum class FeasibilityStatus {
    FEASIBLE,
    LOW_STORAGE,
    REENCODE_REQUIRED,
    BLOCKED
}

data class MediaItem(
    val id: Long,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateModifiedSec: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val isVideo: Boolean,
    val isTrashed: Boolean,
    val relativePath: String
)

data class FeasibilityReport(
    val isFeasible: Boolean,
    val status: FeasibilityStatus,
    val estimatedOutputBytes: Long,
    val availableStorageBytes: Long,
    val canFastLosslessTrim: Boolean,
    val codecSummary: String,
    val resolutionSummary: String,
    val warnings: List<String>
)

data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val width: Float get() = (right - left).coerceAtLeast(0.05f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.05f)

    fun isFull(): Boolean = left <= 0.001f && top <= 0.001f && right >= 0.999f && bottom >= 0.999f
}

data class PhotoEditState(
    val rotation90: Int = 0,
    val degreeAngle: Float = 0f,
    val cropRect: NormalizedCropRect = NormalizedCropRect()
) {
    val totalDegrees: Float get() = rotation90 + degreeAngle
    val hasChanges: Boolean
        get() = (rotation90 % 360) != 0 || kotlin.math.abs(degreeAngle) > 0.05f || !cropRect.isFull()
}
