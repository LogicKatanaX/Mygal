package com.mygal.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mygal.app.R
import com.mygal.app.data.CustomThumbnailStore
import com.mygal.app.data.ThumbnailManager
import com.mygal.app.engine.TrimRangeValidator
import com.mygal.app.model.MediaFilter
import com.mygal.app.model.MediaItem

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    items: List<MediaItem>,
    trashedCount: Int,
    favoriteIds: Set<Long>,
    activeFilter: MediaFilter,
    selectedIds: Set<Long>,
    thumbnailManager: ThumbnailManager,
    customThumbnailStore: CustomThumbnailStore,
    onSelectFilter: (MediaFilter) -> Unit,
    onOpenItem: (MediaItem) -> Unit,
    onToggleSelect: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onSelectAll: () -> Unit,
    onToggleFavoriteSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
    onRestoreSelected: () -> Unit,
    onQuickClearBin: () -> Unit
) {
    val isSelectionMode = selectedIds.isNotEmpty()

    Scaffold(
        topBar = {
            if (isSelectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = onClearSelection) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        TextButton(onClick = onSelectAll) {
                            Text("All")
                        }
                        if (activeFilter != MediaFilter.BIN) {
                            val allFav = selectedIds.isNotEmpty() && selectedIds.all { it in favoriteIds }
                            IconButton(onClick = onToggleFavoriteSelected) {
                                Icon(
                                    painter = painterResource(
                                        if (allFav) R.drawable.ic_favorite else R.drawable.ic_favorite_border
                                    ),
                                    contentDescription = "Favorite",
                                    tint = if (allFav) Color(0xFFE91E63) else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        if (activeFilter == MediaFilter.BIN) {
                            IconButton(onClick = onRestoreSelected) {
                                Icon(painterResource(R.drawable.ic_restore), contentDescription = "Restore")
                            }
                        }
                        IconButton(onClick = onDeleteSelected) {
                            Icon(
                                painter = painterResource(
                                    if (activeFilter == MediaFilter.BIN) R.drawable.ic_delete_forever
                                    else R.drawable.ic_delete
                                ),
                                contentDescription = "Delete"
                            )
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = "Mygal",
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        if (trashedCount > 0) {
                            TextButton(onClick = onQuickClearBin) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete_forever),
                                    contentDescription = "Quick Clear Bin",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Clear Bin ($trashedCount)",
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(MediaFilter.entries) { filter ->
                    val label = when {
                        filter == MediaFilter.BIN && trashedCount > 0 -> "${filter.label} ($trashedCount)"
                        filter == MediaFilter.FAVORITES && favoriteIds.isNotEmpty() -> "${filter.label} (${favoriteIds.size})"
                        else -> filter.label
                    }
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { onSelectFilter(filter) },
                        label = { Text(label) }
                    )
                }
            }

            if (activeFilter == MediaFilter.BIN && items.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${items.size} item(s) in Bin",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            fontWeight = FontWeight.Medium
                        )
                        Button(
                            onClick = onQuickClearBin,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Empty Bin Now")
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = when (activeFilter) {
                            MediaFilter.BIN -> "Bin is empty"
                            MediaFilter.FAVORITES -> "No favorites yet — tap the heart icon on any photo or video"
                            else -> "No photos or videos found"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    contentPadding = PaddingValues(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(items, key = { it.id }) { item ->
                        MediaGridTile(
                            item = item,
                            isSelected = item.id in selectedIds,
                            isFavorite = item.id in favoriteIds,
                            isSelectionMode = isSelectionMode,
                            thumbnailManager = thumbnailManager,
                            hasCustomThumb = item.isVideo && customThumbnailStore.hasCustomThumbnail(item.id),
                            onClick = {
                                if (isSelectionMode) onToggleSelect(item.id)
                                else onOpenItem(item)
                            },
                            onLongClick = { onToggleSelect(item.id) }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MediaGridTile(
    item: MediaItem,
    isSelected: Boolean,
    isFavorite: Boolean,
    isSelectionMode: Boolean,
    thumbnailManager: ThumbnailManager,
    hasCustomThumb: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    var bitmap by remember(item.id, item.dateModifiedSec, hasCustomThumb) {
        mutableStateOf<Bitmap?>(thumbnailManager.getCached(item))
    }

    LaunchedEffect(item.id, item.dateModifiedSec, hasCustomThumb) {
        if (bitmap == null) {
            bitmap = thumbnailManager.loadThumbnail(item)
        }
    }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (isSelected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        val currentBitmap = bitmap
        if (currentBitmap != null) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = item.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (item.isVideo) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_video),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(3.dp))
                Text(
                    text = TrimRangeValidator.formatDuration(item.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White
                )
            }

            if (hasCustomThumb) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "Thumb",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        }

        if (isFavorite && !isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(4.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_favorite),
                    contentDescription = "Favorite",
                    tint = Color(0xFFFF4D6D),
                    modifier = Modifier.size(12.dp)
                )
            }
        }

        if (isSelectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.5f),
                        CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}
