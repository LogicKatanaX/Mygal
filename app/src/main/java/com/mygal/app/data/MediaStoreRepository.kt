package com.mygal.app.data

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import com.mygal.app.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.coroutines.resume

class MediaStoreRepository(private val context: Context) {

    private val contentResolver: ContentResolver = context.contentResolver

    suspend fun loadMedia(trashedOnly: Boolean): List<MediaItem> = withContext(Dispatchers.IO) {
        val items = mutableListOf<MediaItem>()
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)

        val projection = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.MEDIA_TYPE,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Video.VideoColumns.DURATION,
            MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.IS_TRASHED,
            MediaStore.MediaColumns.RELATIVE_PATH
        )

        val selection = "(${MediaStore.Files.FileColumns.MEDIA_TYPE} = ? OR ${MediaStore.Files.FileColumns.MEDIA_TYPE} = ?)"
        val selectionArgs = arrayOf(
            MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE.toString(),
            MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO.toString()
        )

        val queryArgs = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
            putStringArray(
                ContentResolver.QUERY_ARG_SORT_COLUMNS,
                arrayOf(MediaStore.Files.FileColumns.DATE_MODIFIED)
            )
            putInt(
                ContentResolver.QUERY_ARG_SORT_DIRECTION,
                ContentResolver.QUERY_SORT_DIRECTION_DESCENDING
            )
            putInt(
                MediaStore.QUERY_ARG_MATCH_TRASHED,
                if (trashedOnly) MediaStore.MATCH_ONLY else MediaStore.MATCH_EXCLUDE
            )
        }

        contentResolver.query(collection, projection, queryArgs, null)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val typeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MEDIA_TYPE)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.VideoColumns.DURATION)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
            val trashCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.IS_TRASHED)
            val pathCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val mediaType = cursor.getInt(typeCol)
                val isVideo = mediaType == MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO
                val baseUri = if (isVideo) {
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                } else {
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                }
                val itemUri = ContentUris.withAppendedId(baseUri, id)
                val size = cursor.getLong(sizeCol)
                if (size <= 0L) continue

                items.add(
                    MediaItem(
                        id = id,
                        uri = itemUri,
                        displayName = cursor.getString(nameCol) ?: "media_$id",
                        mimeType = cursor.getString(mimeCol) ?: if (isVideo) "video/mp4" else "image/jpeg",
                        sizeBytes = size,
                        dateModifiedSec = cursor.getLong(dateCol),
                        durationMs = cursor.getLong(durCol),
                        width = cursor.getInt(widthCol),
                        height = cursor.getInt(heightCol),
                        isVideo = isVideo,
                        isTrashed = cursor.getInt(trashCol) == 1,
                        relativePath = cursor.getString(pathCol) ?: ""
                    )
                )
            }
        }
        items
    }

    fun createTrashIntent(uris: List<Uri>, moveToTrash: Boolean): PendingIntent {
        return MediaStore.createTrashRequest(contentResolver, uris, moveToTrash)
    }

    fun createPermanentDeleteIntent(uris: List<Uri>): PendingIntent {
        return MediaStore.createDeleteRequest(contentResolver, uris)
    }

    fun createWriteIntent(uris: List<Uri>): PendingIntent {
        return MediaStore.createWriteRequest(contentResolver, uris)
    }

    suspend fun saveNewImage(
        displayName: String,
        subFolder: String = "Mygal",
        writer: (java.io.OutputStream) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/$subFolder"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = contentResolver.insert(collection, values) ?: return@withContext null
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                writer(out)
            } ?: throw IllegalStateException("Unable to open output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            uri
        } catch (t: Throwable) {
            contentResolver.delete(uri, null, null)
            throw t
        }
    }

    suspend fun overwriteExistingFile(
        uri: Uri,
        sourceFile: File,
        isVideo: Boolean = false,
        updatedDurationMs: Long? = null
    ) = withContext(Dispatchers.IO) {
        val pfd = runCatching { contentResolver.openFileDescriptor(uri, "rw") }.getOrNull()
        if (pfd != null) {
            pfd.use { descriptor ->
                FileOutputStream(descriptor.fileDescriptor).use { fos ->
                    fos.channel.truncate(0L)
                    sourceFile.inputStream().use { input ->
                        input.copyTo(fos)
                    }
                    fos.flush()
                    runCatching { fos.fd.sync() }
                }
            }
        } else {
            val stream = runCatching { contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                ?: throw IllegalStateException("Unable to truncate target URI for overwrite")
            stream.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            }
        }

        // Update MediaStore metadata and trigger MediaScanner so Samsung/Poco/Realme update duration & size immediately
        runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
            }
            contentResolver.update(uri, values, null, null)
        }
        if (isVideo && updatedDurationMs != null && updatedDurationMs > 0L) {
            runCatching {
                val durValues = ContentValues().apply {
                    put(MediaStore.Video.VideoColumns.DURATION, updatedDurationMs)
                }
                contentResolver.update(uri, durValues, null, null)
            }
        }
        val path = queryFilePath(uri)
        if (!path.isNullOrBlank()) {
            scanFileAndAwait(path)
        }
        contentResolver.notifyChange(uri, null)
    }

    suspend fun overwriteExistingBytes(uri: Uri, writer: (java.io.OutputStream) -> Unit) =
        withContext(Dispatchers.IO) {
            val pfd = runCatching { contentResolver.openFileDescriptor(uri, "rw") }.getOrNull()
            if (pfd != null) {
                pfd.use { descriptor ->
                    FileOutputStream(descriptor.fileDescriptor).use { fos ->
                        fos.channel.truncate(0L)
                        writer(fos)
                        fos.flush()
                        runCatching { fos.fd.sync() }
                    }
                }
            } else {
                val stream = runCatching { contentResolver.openOutputStream(uri, "wt") }.getOrNull()
                    ?: throw IllegalStateException("Unable to truncate target URI for overwrite")
                stream.use { out ->
                    writer(out)
                }
            }

            runCatching {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DATE_MODIFIED, System.currentTimeMillis() / 1000L)
                }
                contentResolver.update(uri, values, null, null)
            }
            val path = queryFilePath(uri)
            if (!path.isNullOrBlank()) {
                scanFileAndAwait(path)
            }
            contentResolver.notifyChange(uri, null)
        }

    private fun queryFilePath(uri: Uri): String? {
        return runCatching {
            contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    private suspend fun scanFileAndAwait(path: String) {
        withTimeoutOrNull(2500L) {
            suspendCancellableCoroutine<Unit> { cont ->
                MediaScannerConnection.scanFile(context, arrayOf(path), null) { _, _ ->
                    if (cont.isActive) cont.resume(Unit)
                }
            }
        }
    }

    suspend fun saveNewVideoFromFile(
        displayName: String,
        sourceFile: File,
        subFolder: String = "Mygal"
    ): Uri? = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(
                MediaStore.Video.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_MOVIES}/$subFolder"
            )
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri = contentResolver.insert(collection, values) ?: return@withContext null
        try {
            contentResolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input ->
                    input.copyTo(out)
                }
            } ?: throw IllegalStateException("Unable to open video output stream")
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            contentResolver.update(uri, values, null, null)
            uri
        } catch (t: Throwable) {
            contentResolver.delete(uri, null, null)
            throw t
        }
    }

    fun openInputStream(uri: Uri): InputStream? = contentResolver.openInputStream(uri)
}
