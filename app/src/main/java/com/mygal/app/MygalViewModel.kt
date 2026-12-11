package com.mygal.app

import android.app.Application
import android.app.PendingIntent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mygal.app.data.CustomThumbnailStore
import com.mygal.app.data.FavoritesStore
import com.mygal.app.data.MediaStoreRepository
import com.mygal.app.data.ThumbnailManager
import com.mygal.app.engine.FeasibilityChecker
import com.mygal.app.engine.FramePickerEngine
import com.mygal.app.engine.PhotoEditorEngine
import com.mygal.app.engine.VideoEditorEngine
import com.mygal.app.model.ExportMode
import com.mygal.app.model.MediaFilter
import com.mygal.app.model.MediaItem
import com.mygal.app.model.PhotoEditState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Gallery : AppScreen
    data class Viewer(val item: MediaItem) : AppScreen
    data class PhotoEditor(val item: MediaItem) : AppScreen
    data class VideoEditor(val item: MediaItem) : AppScreen
}

class MygalViewModel(application: Application) : AndroidViewModel(application) {

    val repository = MediaStoreRepository(application)
    val customThumbnailStore = CustomThumbnailStore(application)
    val favoritesStore = FavoritesStore(application)
    val thumbnailManager = ThumbnailManager(application.contentResolver, customThumbnailStore)
    val feasibilityChecker = FeasibilityChecker(application)
    val photoEditorEngine = PhotoEditorEngine(application, repository)
    val videoEditorEngine = VideoEditorEngine(application, repository, feasibilityChecker)
    val framePickerEngine = FramePickerEngine(
        application,
        repository,
        customThumbnailStore,
        thumbnailManager
    )

    private val _normalItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _trashedItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val _activeFilter = MutableStateFlow(MediaFilter.ALL)
    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _currentScreen = MutableStateFlow<AppScreen>(AppScreen.Gallery)
    private val _isSaving = MutableStateFlow(false)
    private val _uiMessage = MutableStateFlow<String?>(null)
    private val _offerQuickBinClear = MutableStateFlow(false)

    private var pendingIntentAction: (() -> Unit)? = null
    private var pendingDeletedIds: Set<Long> = emptySet()
    private val verifiedDurationsMs = mutableMapOf<Long, Long>()

    val activeFilter: StateFlow<MediaFilter> = _activeFilter
    val selectedIds: StateFlow<Set<Long>> = _selectedIds
    val currentScreen: StateFlow<AppScreen> = _currentScreen
    val isSaving: StateFlow<Boolean> = _isSaving
    val uiMessage: StateFlow<String?> = _uiMessage
    val offerQuickBinClear: StateFlow<Boolean> = _offerQuickBinClear
    val trashedItems: StateFlow<List<MediaItem>> = _trashedItems
    val favoriteIds: StateFlow<Set<Long>> = favoritesStore.favoriteIds

    val visibleItems: StateFlow<List<MediaItem>> = combine(
        _normalItems,
        _trashedItems,
        _activeFilter,
        favoritesStore.favoriteIds
    ) { normal, trashed, filter, favs ->
        when (filter) {
            MediaFilter.ALL -> normal
            MediaFilter.PHOTOS -> normal.filter { !it.isVideo }
            MediaFilter.VIDEOS -> normal.filter { it.isVideo }
            MediaFilter.FAVORITES -> normal.filter { it.id in favs }
            MediaFilter.BIN -> trashed
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun refreshMedia() {
        viewModelScope.launch {
            val rawNormal = runCatching { repository.loadMedia(trashedOnly = false) }.getOrDefault(emptyList())
            val normal = rawNormal.map { item ->
                val verifiedDur = if (item.isVideo) verifiedDurationsMs[item.id] else null
                if (verifiedDur != null && verifiedDur > 0L) item.copy(durationMs = verifiedDur) else item
            }
            val trashed = runCatching { repository.loadMedia(trashedOnly = true) }.getOrDefault(emptyList())
            _normalItems.value = normal
            _trashedItems.value = trashed

            val activeIds = (normal + trashed).map { it.id }.toSet()
            customThumbnailStore.pruneMissing(activeIds)
            favoritesStore.pruneMissing(activeIds)

            // Sync Viewer item if open and still present
            when (val scr = _currentScreen.value) {
                is AppScreen.Viewer -> {
                    val refreshed = (normal + trashed).firstOrNull { it.id == scr.item.id }
                    if (refreshed != null) {
                        _currentScreen.value = AppScreen.Viewer(refreshed)
                    } else {
                        _currentScreen.value = AppScreen.Gallery
                    }
                }
                else -> Unit
            }
        }
    }

    fun selectFilter(filter: MediaFilter) {
        _activeFilter.value = filter
        _selectedIds.value = emptySet()
    }

    fun openViewer(item: MediaItem) {
        _currentScreen.value = AppScreen.Viewer(item)
    }

    fun openEditor(item: MediaItem) {
        _currentScreen.value = if (item.isVideo) {
            AppScreen.VideoEditor(item)
        } else {
            AppScreen.PhotoEditor(item)
        }
    }

    fun navigateBack() {
        _currentScreen.value = when (val scr = _currentScreen.value) {
            is AppScreen.PhotoEditor -> AppScreen.Viewer(scr.item)
            is AppScreen.VideoEditor -> AppScreen.Viewer(scr.item)
            is AppScreen.Viewer -> AppScreen.Gallery
            AppScreen.Gallery -> AppScreen.Gallery
        }
    }

    fun toggleSelect(id: Long) {
        val current = _selectedIds.value
        _selectedIds.value = if (id in current) current - id else current + id
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
    }

    fun selectAllVisible() {
        _selectedIds.value = visibleItems.value.map { it.id }.toSet()
    }

    fun toggleFavorite(id: Long) {
        val nowFav = favoritesStore.toggle(id)
        _uiMessage.value = if (nowFav) "Added to Favorites" else "Removed from Favorites"
    }

    fun toggleFavoriteSelected() {
        val ids = _selectedIds.value
        if (ids.isEmpty()) return
        val currentFavs = favoritesStore.favoriteIds.value
        val allFavorited = ids.all { it in currentFavs }
        favoritesStore.setFavorite(ids, favorite = !allFavorited)
        _selectedIds.value = emptySet()
        _uiMessage.value = if (!allFavorited) {
            "Added ${ids.size} item(s) to Favorites"
        } else {
            "Removed ${ids.size} item(s) from Favorites"
        }
    }

    fun consumeMessage() {
        _uiMessage.value = null
        _offerQuickBinClear.value = false
    }

    fun requestTrashSelected(launchIntent: (PendingIntent) -> Unit) {
        val ids = _selectedIds.value
        val targets = visibleItems.value.filter { it.id in ids }
        requestDeleteItems(targets, launchIntent)
    }

    fun requestDeleteItems(targets: List<MediaItem>, launchIntent: (PendingIntent) -> Unit) {
        if (targets.isEmpty()) return
        val uris = targets.map { it.uri }
        val isBinMode = targets.all { it.isTrashed }
        if (isBinMode) {
            pendingDeletedIds = targets.map { it.id }.toSet()
            pendingIntentAction = {
                customThumbnailStore.removeThumbnails(pendingDeletedIds)
                favoritesStore.setFavorite(pendingDeletedIds, false)
                pendingDeletedIds = emptySet()
                _selectedIds.value = emptySet()
                _uiMessage.value = "Permanently deleted ${targets.size} item(s)"
                _offerQuickBinClear.value = false
                refreshMedia()
            }
            launchIntent(repository.createPermanentDeleteIntent(uris))
        } else {
            val trashIntent = runCatching {
                repository.createTrashIntent(uris, moveToTrash = true)
            }.getOrNull()

            if (trashIntent != null) {
                pendingIntentAction = {
                    _selectedIds.value = emptySet()
                    _uiMessage.value = "Moved ${targets.size} item(s) to Bin"
                    _offerQuickBinClear.value = true
                    refreshMedia()
                }
                launchIntent(trashIntent)
            } else {
                // Fallback for OEM ROMs that restrict system trash on specific URIs
                pendingDeletedIds = targets.map { it.id }.toSet()
                pendingIntentAction = {
                    customThumbnailStore.removeThumbnails(pendingDeletedIds)
                    favoritesStore.setFavorite(pendingDeletedIds, false)
                    pendingDeletedIds = emptySet()
                    _selectedIds.value = emptySet()
                    _uiMessage.value = "Deleted ${targets.size} item(s)"
                    _offerQuickBinClear.value = false
                    refreshMedia()
                }
                launchIntent(repository.createPermanentDeleteIntent(uris))
            }
        }
    }

    fun requestRestoreItems(targets: List<MediaItem>, launchIntent: (PendingIntent) -> Unit) {
        if (targets.isEmpty()) return
        pendingIntentAction = {
            _selectedIds.value = emptySet()
            _uiMessage.value = "Restored ${targets.size} item(s)"
            _offerQuickBinClear.value = false
            refreshMedia()
        }
        launchIntent(repository.createTrashIntent(targets.map { it.uri }, moveToTrash = false))
    }

    fun requestRestoreSelected(launchIntent: (PendingIntent) -> Unit) {
        val ids = _selectedIds.value
        val targets = _trashedItems.value.filter { it.id in ids }
        requestRestoreItems(targets, launchIntent)
    }

    fun requestQuickClearBin(launchIntent: (PendingIntent) -> Unit) {
        val trashed = _trashedItems.value
        if (trashed.isEmpty()) {
            _uiMessage.value = "Bin is already empty"
            return
        }
        pendingDeletedIds = trashed.map { it.id }.toSet()
        pendingIntentAction = {
            customThumbnailStore.removeThumbnails(pendingDeletedIds)
            favoritesStore.setFavorite(pendingDeletedIds, false)
            pendingDeletedIds = emptySet()
            _selectedIds.value = emptySet()
            _uiMessage.value = "Bin cleared"
            _offerQuickBinClear.value = false
            refreshMedia()
        }
        launchIntent(repository.createPermanentDeleteIntent(trashed.map { it.uri }))
    }

    fun savePhotoAsNew(item: MediaItem, editState: PhotoEditState, mode: ExportMode) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                photoEditorEngine.saveAsNew(item, editState, mode)
                _uiMessage.value = "Saved copy in Pictures/Mygal"
                _currentScreen.value = AppScreen.Gallery
                refreshMedia()
            } catch (t: Throwable) {
                _uiMessage.value = "Save failed: ${t.message ?: "unknown error"}"
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun savePhotoOverwrite(
        item: MediaItem,
        editState: PhotoEditState,
        mode: ExportMode,
        launchIntent: (PendingIntent) -> Unit
    ) {
        pendingIntentAction = {
            viewModelScope.launch {
                _isSaving.value = true
                try {
                    photoEditorEngine.overwriteExisting(item, editState, mode)
                    thumbnailManager.invalidate(item.id)
                    _uiMessage.value = "Photo saved"
                    _currentScreen.value = AppScreen.Gallery
                    refreshMedia()
                } catch (t: Throwable) {
                    _uiMessage.value = "Save failed: ${t.message ?: "unknown error"}"
                } finally {
                    _isSaving.value = false
                }
            }
        }
        launchIntent(repository.createWriteIntent(listOf(item.uri)))
    }

    fun saveVideoTrimAsNew(item: MediaItem, startMs: Long, endMs: Long, mode: ExportMode) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                val temp = videoEditorEngine.exportTrimmedToTemp(item, startMs, endMs, mode)
                videoEditorEngine.saveAsNewFromTemp(item, temp)
                _uiMessage.value = "Saved trimmed video in Movies/Mygal"
                _currentScreen.value = AppScreen.Gallery
                refreshMedia()
            } catch (t: Throwable) {
                _uiMessage.value = "Trim failed: ${t.message ?: "unknown error"}"
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun saveVideoTrimOverwrite(
        item: MediaItem,
        startMs: Long,
        endMs: Long,
        mode: ExportMode,
        launchIntent: (PendingIntent) -> Unit
    ) {
        pendingIntentAction = {
            viewModelScope.launch {
                _isSaving.value = true
                var exportResult: com.mygal.app.engine.TrimmedExportResult? = null
                try {
                    exportResult = videoEditorEngine.exportTrimmedToTemp(item, startMs, endMs, mode)
                    try {
                        videoEditorEngine.overwriteExistingFromTemp(item, exportResult)
                        verifiedDurationsMs[item.id] = exportResult.actualDurationMs
                        customThumbnailStore.removeThumbnails(listOf(item.id))
                        thumbnailManager.invalidate(item.id)
                        _uiMessage.value = "Trimmed video saved"
                        _currentScreen.value = AppScreen.Gallery
                        refreshMedia()
                    } catch (_: Throwable) {
                        // Fallback if strict OEM ROM blocks in-place video truncate: save new and request delete of old
                        if (exportResult.file.exists()) {
                            videoEditorEngine.saveAsNewFromTemp(item, exportResult)
                            pendingDeletedIds = setOf(item.id)
                            pendingIntentAction = {
                                customThumbnailStore.removeThumbnails(pendingDeletedIds)
                                favoritesStore.setFavorite(pendingDeletedIds, false)
                                pendingDeletedIds = emptySet()
                                _uiMessage.value = "Saved trimmed video & removed old copy"
                                _currentScreen.value = AppScreen.Gallery
                                refreshMedia()
                            }
                            launchIntent(repository.createPermanentDeleteIntent(listOf(item.uri)))
                        } else {
                            throw IllegalStateException("Could not save trimmed video")
                        }
                    }
                } catch (t: Throwable) {
                    exportResult?.file?.delete()
                    _uiMessage.value = "Trim failed: ${t.message ?: "unknown error"}"
                } finally {
                    _isSaving.value = false
                }
            }
        }
        launchIntent(repository.createWriteIntent(listOf(item.uri)))
    }

    fun saveFrameAndSetThumbnail(item: MediaItem, positionMs: Long) {
        viewModelScope.launch {
            _isSaving.value = true
            try {
                framePickerEngine.saveFrameAndSetThumbnail(item, positionMs)
                _uiMessage.value = "Frame saved & set as gallery thumbnail"
                refreshMedia()
            } catch (t: Throwable) {
                _uiMessage.value = "Frame capture failed: ${t.message ?: "unknown error"}"
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun onIntentSenderResult(succeeded: Boolean) {
        val action = pendingIntentAction
        pendingIntentAction = null
        if (succeeded) {
            action?.invoke()
        } else {
            pendingDeletedIds = emptySet()
            _uiMessage.value = "Action cancelled"
        }
    }
}
