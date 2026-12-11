package com.mygal.app.engine

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.mygal.app.data.MediaStoreRepository
import com.mygal.app.model.ExportMode
import com.mygal.app.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class TrimmedExportResult(
    val file: File,
    val actualDurationMs: Long
)

class VideoEditorEngine(
    private val context: Context,
    private val repository: MediaStoreRepository,
    private val feasibilityChecker: FeasibilityChecker
) {

    suspend fun exportTrimmedToTemp(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        exportMode: ExportMode
    ): TrimmedExportResult {
        val report = feasibilityChecker.checkVideo(item, startMs, endMs, exportMode)
        if (!report.isFeasible) {
            throw IllegalStateException(
                report.warnings.firstOrNull() ?: "Export not feasible on this device."
            )
        }

        val requestedDurationMs = (endMs - startMs).coerceAtLeast(1L)
        val outFile = File(context.cacheDir, "mygal_trim_${System.currentTimeMillis()}.mp4")
        if (outFile.exists()) outFile.delete()

        return try {
            if (report.canFastLosslessTrim && startMs == 0L) {
                trimFastMux(item.uri, outFile, startMs, endMs)
                val fastDur = readDurationMs(outFile)
                // Safety fallback: if fast mux overshoots requested duration significantly, re-encode accurately
                if (fastDur <= 0L || fastDur > requestedDurationMs + 1500L) {
                    outFile.delete()
                    trimWithTransformer(item, outFile, startMs, endMs, exportMode)
                }
            } else {
                trimWithTransformer(item, outFile, startMs, endMs, exportMode)
            }
            val finalDuration = readDurationMs(outFile).takeIf { it > 0L } ?: requestedDurationMs
            TrimmedExportResult(outFile, finalDuration)
        } catch (t: Throwable) {
            outFile.delete()
            throw t
        }
    }

    suspend fun saveAsNewFromTemp(item: MediaItem, export: TrimmedExportResult): Uri? {
        return try {
            val baseName = item.displayName.substringBeforeLast('.')
            val outName = "${baseName}_trim_${System.currentTimeMillis()}.mp4"
            repository.saveNewVideoFromFile(outName, export.file)
        } finally {
            export.file.delete()
        }
    }

    suspend fun overwriteExistingFromTemp(item: MediaItem, export: TrimmedExportResult) {
        try {
            repository.overwriteExistingFile(
                uri = item.uri,
                sourceFile = export.file,
                isVideo = true,
                updatedDurationMs = export.actualDurationMs
            )
        } finally {
            export.file.delete()
        }
    }

    private suspend fun trimFastMux(
        inputUri: Uri,
        outputFile: File,
        startMs: Long,
        endMs: Long
    ) = withContext(Dispatchers.IO) {
        val startUs = startMs * 1000L
        val endUs = endMs * 1000L

        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null

        try {
            extractor.setDataSource(context, inputUri, null)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            val rotationDeg = readRotationDegrees(inputUri)
            if (rotationDeg != 0) {
                muxer.setOrientationHint(rotationDeg)
            }

            val indexMap = mutableMapOf<Int, Int>()
            var maxBufferSize = 1024 * 1024

            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (!mime.startsWith("video/") && !mime.startsWith("audio/")) continue

                val dstIndex = muxer.addTrack(format)
                indexMap[i] = dstIndex
                if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                }
            }

            if (indexMap.isEmpty()) {
                throw IllegalStateException("No supported video or audio tracks found.")
            }

            muxer.start()

            val buffer = ByteBuffer.allocate(maxBufferSize)
            val bufferInfo = MediaCodec.BufferInfo()

            for (srcTrack in indexMap.keys) {
                extractor.selectTrack(srcTrack)
            }
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            var baseTimeUs = -1L

            while (true) {
                bufferInfo.offset = 0
                bufferInfo.size = extractor.readSampleData(buffer, 0)
                if (bufferInfo.size < 0) {
                    bufferInfo.size = 0
                    break
                }
                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) {
                    break
                }
                if (baseTimeUs < 0L) {
                    baseTimeUs = sampleTimeUs
                }

                val trackIndex = extractor.sampleTrackIndex
                val dstTrack = indexMap[trackIndex]
                if (dstTrack != null) {
                    bufferInfo.presentationTimeUs = (sampleTimeUs - baseTimeUs).coerceAtLeast(0L)
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, bufferInfo)
                }
                extractor.advance()
            }
        } finally {
            try {
                muxer?.stop()
            } catch (_: Exception) {
            }
            try {
                muxer?.release()
            } catch (_: Exception) {
            }
            extractor.release()
        }
    }

    private suspend fun trimWithTransformer(
        item: MediaItem,
        outputFile: File,
        startMs: Long,
        endMs: Long,
        exportMode: ExportMode
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine<Unit> { cont ->
            val clipping = Media3Item.ClippingConfiguration.Builder()
                .setStartPositionMs(startMs)
                .setEndPositionMs(endMs)
                .build()

            val media3Item = Media3Item.Builder()
                .setUri(item.uri)
                .setClippingConfiguration(clipping)
                .build()

            val videoEffects = mutableListOf<Effect>()
            if (exportMode == ExportMode.LIGHT && item.height > 720) {
                videoEffects.add(Presentation.createForHeight(720))
            }

            val editedItem = EditedMediaItem.Builder(media3Item)
                .setEffects(
                    androidx.media3.transformer.Effects(
                        emptyList(),
                        videoEffects
                    )
                )
                .build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (cont.isActive) cont.resumeWithException(exportException)
                    }
                })
                .build()

            cont.invokeOnCancellation {
                transformer.cancel()
            }

            transformer.start(editedItem, outputFile.absolutePath)
        }
    }

    private fun readRotationDegrees(uri: Uri): Int {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        } finally {
            retriever.release()
        }
    }

    private fun readDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            retriever.release()
        }
    }
}
