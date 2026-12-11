package com.mygal.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Lightweight local store for user-selected custom video frame thumbnails.
 * Keeps custom thumbnails inside app-private filesDir so gallery grids render immediately
 * without heavy database dependencies.
 */
class CustomThumbnailStore(context: Context) {

    private val prefs = context.getSharedPreferences("mygal_custom_thumbs", Context.MODE_PRIVATE)
    private val thumbDir = File(context.filesDir, "video_thumbs").apply { mkdirs() }

    fun hasCustomThumbnail(mediaId: Long): Boolean {
        val path = prefs.getString(mediaId.toString(), null) ?: return false
        return File(path).exists()
    }

    fun getCustomThumbnailBitmap(mediaId: Long): Bitmap? {
        val path = prefs.getString(mediaId.toString(), null) ?: return null
        val file = File(path)
        if (!file.exists()) {
            prefs.edit().remove(mediaId.toString()).apply()
            return null
        }
        return BitmapFactory.decodeFile(file.absolutePath)
    }

    suspend fun saveCustomThumbnail(mediaId: Long, bitmap: Bitmap): Unit = withContext(Dispatchers.IO) {
        val scaled = scaleForThumb(bitmap, 480)
        val outFile = File(thumbDir, "vid_$mediaId.jpg")
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        if (scaled !== bitmap) {
            scaled.recycle()
        }
        prefs.edit().putString(mediaId.toString(), outFile.absolutePath).apply()
    }

    fun removeThumbnails(mediaIds: Collection<Long>) {
        if (mediaIds.isEmpty()) return
        val editor = prefs.edit()
        for (id in mediaIds) {
            val path = prefs.getString(id.toString(), null)
            if (path != null) {
                File(path).delete()
            }
            editor.remove(id.toString())
        }
        editor.apply()
    }

    fun pruneMissing(activeMediaIds: Set<Long>) {
        val editor = prefs.edit()
        var changed = false
        for ((key, value) in prefs.all) {
            val id = key.toLongOrNull() ?: continue
            if (id !in activeMediaIds) {
                (value as? String)?.let { File(it).delete() }
                editor.remove(key)
                changed = true
            }
        }
        if (changed) editor.apply()
    }

    private fun scaleForThumb(src: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(src.width, src.height)
        if (maxSide <= maxDim) return src
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }
}
