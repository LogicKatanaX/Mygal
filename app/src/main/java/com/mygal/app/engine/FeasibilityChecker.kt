package com.mygal.app.engine

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Environment
import android.os.StatFs
import com.mygal.app.model.ExportMode
import com.mygal.app.model.FeasibilityReport
import com.mygal.app.model.FeasibilityStatus
import com.mygal.app.model.MediaItem
import com.mygal.app.model.PhotoEditState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

object FeasibilityLogic {

    private const val STORAGE_BUFFER_BYTES = 10L * 1024L * 1024L // 10 MB safety margin
    private const val LIGHT_VIDEO_BITRATE_BPS = 2_600_000L // ~2.6 Mbps (720p H.264 + AAC)

    fun isFastTrimContainerSupported(mimeType: String, videoMime: String?, audioMime: String?): Boolean {
        val containerOk = mimeType.equals("video/mp4", ignoreCase = true) ||
            mimeType.equals("video/3gpp", ignoreCase = true) ||
            mimeType.equals("video/quicktime", ignoreCase = true)
        if (!containerOk) return false
        val vOk = videoMime == null || videoMime.startsWith("video/avc") || videoMime.startsWith("video/hevc")
        val aOk = audioMime == null || audioMime.startsWith("audio/mp4a")
        return vOk && aOk
    }

    fun estimatePhotoOutputBytes(
        sourceBytes: Long,
        outWidth: Int,
        outHeight: Int,
        exportMode: ExportMode
    ): Long {
        val pixels = outWidth.toLong().coerceAtLeast(1L) * outHeight.toLong().coerceAtLeast(1L)
        val bpp = if (exportMode == ExportMode.ORIGINAL) 0.42 else 0.16
        val pixelEstimate = (pixels * bpp).roundToLong().coerceAtLeast(24_000L)
        return if (exportMode == ExportMode.ORIGINAL && sourceBytes > 0L) {
            minOf(maxOf(pixelEstimate, (sourceBytes * 0.65).roundToLong()), sourceBytes * 2L)
        } else {
            pixelEstimate
        }
    }

    fun estimateVideoOutputBytes(
        sourceBytes: Long,
        totalDurationMs: Long,
        trimDurationMs: Long,
        exportMode: ExportMode
    ): Long {
        val safeTotal = totalDurationMs.coerceAtLeast(1L)
        val safeTrim = trimDurationMs.coerceIn(1L, safeTotal)
        val fraction = safeTrim.toDouble() / safeTotal.toDouble()

        return if (exportMode == ExportMode.ORIGINAL && sourceBytes > 0L) {
            (sourceBytes * fraction).roundToLong().coerceAtLeast(64_000L)
        } else {
            val lightBytes = ((safeTrim / 1000.0) * (LIGHT_VIDEO_BITRATE_BPS / 8.0)).roundToLong()
            if (sourceBytes > 0L) {
                minOf(lightBytes, (sourceBytes * fraction).roundToLong()).coerceAtLeast(64_000L)
            } else {
                lightBytes.coerceAtLeast(64_000L)
            }
        }
    }

    fun evaluateStorage(estimatedBytes: Long, availableBytes: Long): Pair<Boolean, List<String>> {
        val warnings = mutableListOf<String>()
        val required = (estimatedBytes * 1.2).roundToLong() + STORAGE_BUFFER_BYTES
        if (availableBytes < estimatedBytes) {
            warnings.add("Not enough free storage for export.")
            return false to warnings
        }
        if (availableBytes < required) {
            warnings.add("Storage is very tight (<10 MB headroom after export).")
        }
        return true to warnings
    }
}

class FeasibilityChecker(private val context: Context) {

    fun getAvailableStorageBytes(): Long {
        return try {
            val stat = StatFs(Environment.getExternalStorageDirectory().path)
            stat.availableBytes
        } catch (_: Exception) {
            0L
        }
    }

    suspend fun checkPhoto(
        item: MediaItem,
        editState: PhotoEditState,
        exportMode: ExportMode
    ): FeasibilityReport = withContext(Dispatchers.IO) {
        val (srcW, srcH) = readPhotoDimensions(item)
        val rotated = PhotoTransformMath.rotatedBoundingSize(srcW, srcH, editState.totalDegrees)
        val cropped = PhotoTransformMath.mapNormalizedCrop(rotated.width, rotated.height, editState.cropRect)
        val finalSize = PhotoTransformMath.targetOutputSize(cropped.width, cropped.height, exportMode)

        val estBytes = FeasibilityLogic.estimatePhotoOutputBytes(
            sourceBytes = item.sizeBytes,
            outWidth = finalSize.width,
            outHeight = finalSize.height,
            exportMode = exportMode
        )
        val availBytes = getAvailableStorageBytes()
        val (storageOk, warnings) = FeasibilityLogic.evaluateStorage(estBytes, availBytes)

        val allWarnings = warnings.toMutableList()
        if (srcW * srcH > 36_000_000 && exportMode == ExportMode.ORIGINAL) {
            allWarnings.add("High-res image (>36 MP): Light mode uses less RAM and saves faster.")
        }

        val status = when {
            !storageOk -> FeasibilityStatus.BLOCKED
            allWarnings.isNotEmpty() -> FeasibilityStatus.LOW_STORAGE
            else -> FeasibilityStatus.FEASIBLE
        }

        FeasibilityReport(
            isFeasible = storageOk,
            status = status,
            estimatedOutputBytes = estBytes,
            availableStorageBytes = availBytes,
            canFastLosslessTrim = false,
            codecSummary = "Native ImageDecoder -> JPEG (${if (exportMode == ExportMode.ORIGINAL) "95%" else "80% Light"})",
            resolutionSummary = "${finalSize.width} x ${finalSize.height} px",
            warnings = allWarnings
        )
    }

    suspend fun checkVideo(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        exportMode: ExportMode
    ): FeasibilityReport = withContext(Dispatchers.IO) {
        val trimDurationMs = (endMs - startMs).coerceAtLeast(1L)
        val trackInfo = inspectVideoTracks(item)

        val containerFastOk = FeasibilityLogic.isFastTrimContainerSupported(
            mimeType = item.mimeType,
            videoMime = trackInfo.videoMime,
            audioMime = trackInfo.audioMime
        )
        // Fast lossless muxing is exact when trimming from start (0 ms); non-zero start uses frame-accurate re-encode
        val canFastLossless = containerFastOk && exportMode == ExportMode.ORIGINAL && startMs == 0L
        val hasAvcEncoder = hasCodecForMime("video/avc", isEncoder = true)
        val hasDecoder = trackInfo.videoMime == null || hasCodecForMime(trackInfo.videoMime, isEncoder = false)

        val estBytes = FeasibilityLogic.estimateVideoOutputBytes(
            sourceBytes = item.sizeBytes,
            totalDurationMs = item.durationMs.coerceAtLeast(trimDurationMs),
            trimDurationMs = trimDurationMs,
            exportMode = exportMode
        )
        val availBytes = getAvailableStorageBytes()
        val (storageOk, storageWarnings) = FeasibilityLogic.evaluateStorage(estBytes, availBytes)

        val warnings = storageWarnings.toMutableList()
        var hardwareFeasible = storageOk

        if (!canFastLossless) {
            if (!hasDecoder) {
                warnings.add("No hardware/system decoder found for ${trackInfo.videoMime}.")
                hardwareFeasible = false
            }
            if (!hasAvcEncoder) {
                warnings.add("No H.264 encoder available for re-encoding.")
                hardwareFeasible = false
            } else if (exportMode == ExportMode.ORIGINAL) {
                warnings.add("Container/codec requires re-encoding instead of instant lossless trim.")
            }
        }

        val status = when {
            !hardwareFeasible -> FeasibilityStatus.BLOCKED
            !storageOk -> FeasibilityStatus.BLOCKED
            warnings.isNotEmpty() -> {
                if (!canFastLossless && exportMode == ExportMode.ORIGINAL) {
                    FeasibilityStatus.REENCODE_REQUIRED
                } else {
                    FeasibilityStatus.LOW_STORAGE
                }
            }
            !canFastLossless -> FeasibilityStatus.REENCODE_REQUIRED
            else -> FeasibilityStatus.FEASIBLE
        }

        val targetRes = if (exportMode == ExportMode.LIGHT && trackInfo.height > 720) {
            val scaledW = ((trackInfo.width.toFloat() / trackInfo.height.coerceAtLeast(1)) * 720f).toInt()
            "${scaledW} x 720 (Light)"
        } else if (trackInfo.width > 0 && trackInfo.height > 0) {
            "${trackInfo.width} x ${trackInfo.height}"
        } else {
            "Original resolution"
        }

        val codecDesc = if (canFastLossless) {
            "Fast Lossless Mux (${trackInfo.videoMime ?: "video"})"
        } else {
            "Hardware Re-encode (${trackInfo.videoMime ?: "video"} -> MP4/H.264)"
        }

        FeasibilityReport(
            isFeasible = hardwareFeasible && storageOk,
            status = status,
            estimatedOutputBytes = estBytes,
            availableStorageBytes = availBytes,
            canFastLosslessTrim = canFastLossless,
            codecSummary = codecDesc,
            resolutionSummary = targetRes,
            warnings = warnings
        )
    }

    private fun readPhotoDimensions(item: MediaItem): Pair<Int, Int> {
        if (item.width > 0 && item.height > 0) return item.width to item.height
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(item.uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            }
            opts.outWidth.coerceAtLeast(1) to opts.outHeight.coerceAtLeast(1)
        } catch (_: Exception) {
            1 to 1
        }
    }

    private data class VideoTrackInfo(
        val videoMime: String? = null,
        val audioMime: String? = null,
        val width: Int = 0,
        val height: Int = 0
    )

    private fun inspectVideoTracks(item: MediaItem): VideoTrackInfo {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, item.uri, null)
            var vMime: String? = null
            var aMime: String? = null
            var w = item.width
            var h = item.height
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && vMime == null) {
                    vMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) w = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) h = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                } else if (mime.startsWith("audio/") && aMime == null) {
                    aMime = mime
                }
            }
            VideoTrackInfo(vMime, aMime, w, h)
        } catch (_: Exception) {
            VideoTrackInfo(width = item.width, height = item.height)
        } finally {
            extractor.release()
        }
    }

    private fun hasCodecForMime(mime: String, isEncoder: Boolean): Boolean {
        val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        return list.codecInfos.any { info ->
            info.isEncoder == isEncoder && info.supportedTypes.any { it.equals(mime, ignoreCase = true) }
        }
    }
}
