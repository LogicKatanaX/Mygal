package com.mygal.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Instant, zero-popup favorites store backed by SharedPreferences.
 * Works identically on Samsung One UI, Poco MIUI/HyperOS, Realme, and stock Android.
 */
class FavoritesStore(context: Context) {

    private val prefs = context.getSharedPreferences("mygal_favorites", Context.MODE_PRIVATE)
    private val _favoriteIds = MutableStateFlow(readSavedIds())
    val favoriteIds: StateFlow<Set<Long>> = _favoriteIds

    fun toggle(mediaId: Long): Boolean {
        val current = _favoriteIds.value
        val nowFavorite = mediaId !in current
        val updated = if (nowFavorite) current + mediaId else current - mediaId
        persist(updated)
        return nowFavorite
    }

    fun setFavorite(mediaIds: Collection<Long>, favorite: Boolean) {
        if (mediaIds.isEmpty()) return
        val current = _favoriteIds.value
        val updated = if (favorite) current + mediaIds else current - mediaIds.toSet()
        persist(updated)
    }

    fun pruneMissing(activeMediaIds: Set<Long>) {
        val current = _favoriteIds.value
        val pruned = current.intersect(activeMediaIds)
        if (pruned.size != current.size) {
            persist(pruned)
        }
    }

    private fun readSavedIds(): Set<Long> {
        val raw = prefs.getStringSet(KEY_IDS, emptySet()) ?: emptySet()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    private fun persist(ids: Set<Long>) {
        _favoriteIds.value = ids
        prefs.edit().putStringSet(KEY_IDS, ids.map { it.toString() }.toSet()).apply()
    }

    companion object {
        private const val KEY_IDS = "favorite_media_ids"
    }
}
