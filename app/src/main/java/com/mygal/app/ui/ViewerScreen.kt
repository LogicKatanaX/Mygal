package com.mygal.app.ui

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mygal.app.R
import com.mygal.app.engine.PhotoEditorEngine
import com.mygal.app.engine.TrimRangeValidator
import com.mygal.app.model.MediaItem
import com.mygal.app.ui.components.FormatUtils
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    item: MediaItem,
    trashedCount: Int,
    isFavorite: Boolean,
    photoEngine: PhotoEditorEngine,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit,
    onRestore: () -> Unit,
    onQuickClearBin: () -> Unit
) {
    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = item.displayName,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "${FormatUtils.formatBytes(item.sizeBytes)} · ${item.width}x${item.height}",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    if (trashedCount > 0) {
                        TextButton(onClick = onQuickClearBin) {
                            Text("Clear Bin ($trashedCount)", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black.copy(alpha = 0.7f))
            )
        },
        bottomBar = {
            BottomAppBar(containerColor = Color.Black.copy(alpha = 0.85f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.isTrashed) {
                        TextButton(onClick = onRestore) {
                            Icon(painterResource(R.drawable.ic_restore), contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Restore", color = Color.White)
                        }
                        TextButton(onClick = onDelete) {
                            Icon(
                                painterResource(R.drawable.ic_delete_forever),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Forever", color = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        TextButton(onClick = onEdit) {
                            Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Edit", color = Color.White)
                        }
                        TextButton(onClick = onToggleFavorite) {
                            Icon(
                                painterResource(
                                    if (isFavorite) R.drawable.ic_favorite else R.drawable.ic_favorite_border
                                ),
                                contentDescription = "Favorite",
                                tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFavorite) "Favorited" else "Favorite",
                                color = if (isFavorite) Color(0xFFFF4D6D) else Color.White
                            )
                        }
                        TextButton(onClick = onDelete) {
                            Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(6.dp))
                            Text("Delete", color = Color.White)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.Center
        ) {
            if (item.isVideo) {
                LightweightVideoPlayer(item = item)
            } else {
                var bitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
                LaunchedEffect(item.uri) {
                    bitmap = runCatching { photoEngine.loadEditableBitmap(item.uri, 2048) }.getOrNull()
                }
                val loaded = bitmap
                if (loaded != null) {
                    Image(
                        bitmap = loaded.asImageBitmap(),
                        contentDescription = item.displayName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun LightweightVideoPlayer(item: MediaItem) {
    val context = LocalContext.current
    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(Media3Item.fromUri(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember { mutableStateOf(true) }
    var posMs by remember { mutableLongStateOf(0L) }
    var totalMs by remember(item.uri) { mutableLongStateOf(item.durationMs.coerceAtLeast(1L)) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = player.duration
                if (dur > 0L) {
                    totalMs = dur
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player) {
        while (true) {
            isPlaying = player.isPlaying
            posMs = player.currentPosition.coerceIn(0L, totalMs)
            delay(150L)
        }
    }

    val aspect = if (item.width > 0 && item.height > 0) {
        item.width.toFloat() / item.height.toFloat()
    } else {
        16f / 9f
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { player.setVideoTextureView(it) }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .aspectRatio(aspect.coerceIn(0.4f, 2.5f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = {
                if (player.isPlaying) player.pause() else player.play()
            }) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Slider(
                value = posMs.toFloat(),
                onValueChange = { player.seekTo(it.toLong()) },
                valueRange = 0f..totalMs.toFloat(),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${TrimRangeValidator.formatDuration(posMs)} / ${TrimRangeValidator.formatDuration(totalMs)}",
                color = Color.White,
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}
