package com.mygal.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import com.mygal.app.data.MediaStoreRepository
import com.mygal.app.model.ExportMode
import com.mygal.app.model.MediaItem
import com.mygal.app.model.PhotoEditState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import kotlin.math.roundToInt

class PhotoEditorEngine(
    private val context: Context,
    private val repository: MediaStoreRepository
) {

    suspend fun loadEditableBitmap(uri: Uri, maxPreviewSize: Int = 1440): Bitmap =
        withContext(Dispatchers.IO) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val maxSide = maxOf(w, h)
                if (maxSide > maxPreviewSize) {
                    val scale = maxPreviewSize.toFloat() / maxSide.toFloat()
                    decoder.setTargetSize(
                        (w * scale).roundToInt().coerceAtLeast(1),
                        (h * scale).roundToInt().coerceAtLeast(1)
                    )
                }
            }
        }

    suspend fun saveAsNew(
        item: MediaItem,
        editState: PhotoEditState,
        exportMode: ExportMode
    ): Uri? = withContext(Dispatchers.IO) {
        val baseName = item.displayName.substringBeforeLast('.')
        val outName = "${baseName}_edit_${System.currentTimeMillis()}.jpg"
        repository.saveNewImage(outName) { outputStream ->
            renderAndWrite(item.uri, editState, exportMode, outputStream)
        }
    }

    suspend fun overwriteExisting(
        item: MediaItem,
        editState: PhotoEditState,
        exportMode: ExportMode
    ) = withContext(Dispatchers.IO) {
        repository.overwriteExistingBytes(item.uri) { outputStream ->
            renderAndWrite(item.uri, editState, exportMode, outputStream)
        }
    }

    private fun renderAndWrite(
        uri: Uri,
        editState: PhotoEditState,
        exportMode: ExportMode,
        outputStream: OutputStream
    ) {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val maxDecodeCap = if (exportMode == ExportMode.LIGHT) 2560 else 4096

        val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val maxSide = maxOf(info.size.width, info.size.height)
            if (maxSide > maxDecodeCap) {
                val scale = maxDecodeCap.toFloat() / maxSide.toFloat()
                decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1)
                )
            }
        }

        var rotated: Bitmap? = null
        var cropped: Bitmap? = null
        var finalBitmap: Bitmap? = null

        try {
            val matrix = Matrix().apply { postRotate(editState.totalDegrees) }
            rotated = if (editState.totalDegrees != 0f) {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            } else {
                decoded
            }

            val cropPx = PhotoTransformMath.mapNormalizedCrop(
                rotatedWidth = rotated.width,
                rotatedHeight = rotated.height,
                crop = editState.cropRect
            )

            cropped = if (!editState.cropRect.isFull()) {
                Bitmap.createBitmap(
                    rotated,
                    cropPx.left,
                    cropPx.top,
                    cropPx.width,
                    cropPx.height
                )
            } else {
                rotated
            }

            val targetSize = PhotoTransformMath.targetOutputSize(
                croppedWidth = cropped.width,
                croppedHeight = cropped.height,
                exportMode = exportMode
            )

            finalBitmap = if (targetSize.width != cropped.width || targetSize.height != cropped.height) {
                Bitmap.createScaledBitmap(cropped, targetSize.width, targetSize.height, true)
            } else {
                cropped
            }

            val quality = if (exportMode == ExportMode.ORIGINAL) 95 else 80
            finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
        } finally {
            if (finalBitmap != null && finalBitmap !== cropped && finalBitmap !== rotated && finalBitmap !== decoded) {
                finalBitmap.recycle()
            }
            if (cropped != null && cropped !== rotated && cropped !== decoded) {
                cropped.recycle()
            }
            if (rotated != null && rotated !== decoded) {
                rotated.recycle()
            }
            decoded.recycle()
        }
    }
}
