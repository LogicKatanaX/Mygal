package com.mygal.app.data

import android.content.ContentResolver
import android.graphics.Bitmap
import android.util.LruCache
import android.util.Size
import com.mygal.app.model.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Zero-dependency thumbnail loader backed by Android's ContentResolver.loadThumbnail (API 29+)
 * and a bounded in-memory LruCache. Checks CustomThumbnailStore first for videos with
 * a user-picked thumbnail frame.
 */
class ThumbnailManager(
    private val contentResolver: ContentResolver,
    private val customThumbnailStore: CustomThumbnailStore
) {
    private val maxCacheKb = (Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(8192, 32768)

    private val cache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.allocationByteCount / 1024).coerceAtLeast(1)
        }
    }

    private fun cacheKey(item: MediaItem): String = "${item.id}_${item.dateModifiedSec}"

    fun getCached(item: MediaItem): Bitmap? = cache.get(cacheKey(item))

    suspend fun loadThumbnail(item: MediaItem, targetSizePx: Int = 360): Bitmap? {
        val key = cacheKey(item)
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            val bitmap = try {
                if (item.isVideo) {
                    customThumbnailStore.getCustomThumbnailBitmap(item.id)
                        ?: contentResolver.loadThumbnail(item.uri, Size(targetSizePx, targetSizePx), null)
                } else {
                    contentResolver.loadThumbnail(item.uri, Size(targetSizePx, targetSizePx), null)
                }
            } catch (_: Exception) {
                null
            }
            if (bitmap != null) {
                cache.put(key, bitmap)
            }
            bitmap
        }
    }

    fun invalidate(mediaId: Long) {
        val prefix = "${mediaId}_"
        val keys = cache.snapshot().keys.filter { it.startsWith(prefix) }
        keys.forEach { cache.remove(it) }
    }

    fun clearAll() {
        cache.evictAll()
    }
}
