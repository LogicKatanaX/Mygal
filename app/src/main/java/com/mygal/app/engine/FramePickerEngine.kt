package com.mygal.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.mygal.app.data.CustomThumbnailStore
import com.mygal.app.data.MediaStoreRepository
import com.mygal.app.data.ThumbnailManager
import com.mygal.app.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class FramePickerEngine(
    private val context: Context,
    private val repository: MediaStoreRepository,
    private val customThumbnailStore: CustomThumbnailStore,
    private val thumbnailManager: ThumbnailManager
) {

    suspend fun extractFilmstrip(
        uri: Uri,
        durationMs: Long,
        count: Int = 8
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val retriever = MediaMetadataRetriever()
        val frames = mutableListOf<Bitmap>()
        try {
            retriever.setDataSource(context, uri)
            for (i in 0 until count) {
                val timeUs = ((durationMs * i) / count.coerceAtLeast(1)) * 1000L
                val frame = retriever.getScaledFrameAtTime(
                    timeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    180,
                    180
                )
                if (frame != null) frames.add(frame)
            }
        } catch (_: Exception) {
        } finally {
            retriever.release()
        }
        frames
    }

    suspend fun extractFrameAt(uri: Uri, positionMs: Long): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST
            ) ?: retriever.getFrameAtTime(
                positionMs.coerceAtLeast(0L) * 1000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            )
        } catch (_: Exception) {
            null
        } finally {
            retriever.release()
        }
    }

    /**
     * Saves the selected video frame as a JPEG in Pictures/Mygal/Thumbnails AND sets it
     * as the video's custom gallery thumbnail inside Mygal.
     */
    suspend fun saveFrameAndSetThumbnail(
        videoItem: MediaItem,
        positionMs: Long
    ): Uri? = withContext(Dispatchers.IO) {
        val frame = extractFrameAt(videoItem.uri, positionMs)
            ?: throw IllegalStateException("Could not decode frame at selected timestamp.")

        try {
            val baseName = videoItem.displayName.substringBeforeLast('.')
            val outName = "${baseName}_frame_${System.currentTimeMillis()}.jpg"
            val savedUri = repository.saveNewImage(outName, subFolder = "Mygal/Thumbnails") { out ->
                frame.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            customThumbnailStore.saveCustomThumbnail(videoItem.id, frame)
            thumbnailManager.invalidate(videoItem.id)
            savedUri
        } finally {
            frame.recycle()
        }
    }
}
