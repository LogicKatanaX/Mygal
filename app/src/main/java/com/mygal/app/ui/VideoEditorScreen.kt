package com.mygal.app.ui

import android.graphics.Bitmap
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as Media3Item
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.mygal.app.R
import com.mygal.app.engine.FeasibilityChecker
import com.mygal.app.engine.FramePickerEngine
import com.mygal.app.engine.TrimRangeValidator
import com.mygal.app.model.ExportMode
import com.mygal.app.model.FeasibilityReport
import com.mygal.app.model.MediaItem
import com.mygal.app.ui.components.FeasibilityPill
import com.mygal.app.ui.components.FeasibilitySheet
import kotlinx.coroutines.delay

private enum class VideoTool(val label: String, val iconRes: Int) {
    TRIM("Trim", R.drawable.ic_trim),
    FRAME("Thumbnail Frame", R.drawable.ic_frame)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoEditorScreen(
    item: MediaItem,
    feasibilityChecker: FeasibilityChecker,
    framePickerEngine: FramePickerEngine,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveTrimOverwrite: (startMs: Long, endMs: Long, ExportMode) -> Unit,
    onSaveTrimAsNew: (startMs: Long, endMs: Long, ExportMode) -> Unit,
    onSaveFrameThumbnail: (positionMs: Long) -> Unit
) {
    val context = LocalContext.current
    var totalMs by remember(item.id) {
        mutableLongStateOf(item.durationMs.coerceAtLeast(TrimRangeValidator.MIN_TRIM_DURATION_MS))
    }

    var activeTool by remember { mutableStateOf(VideoTool.TRIM) }
    var startMs by remember(item.id) { mutableLongStateOf(0L) }
    var endMs by remember(item.id) { mutableLongStateOf(totalMs) }
    var framePosMs by remember(item.id) { mutableLongStateOf(totalMs / 2L) }
    var exportMode by remember { mutableStateOf(ExportMode.ORIGINAL) }
    var feasibilityReport by remember { mutableStateOf<FeasibilityReport?>(null) }
    var showFeasibilitySheet by remember { mutableStateOf(false) }

    var filmstrip by remember(item.uri) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var selectedFrameBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }

    val player = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(Media3Item.fromUri(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                val realDur = player.duration
                if (realDur >= TrimRangeValidator.MIN_TRIM_DURATION_MS && realDur != totalMs) {
                    val wasAtEnd = endMs >= totalMs - 200L
                    totalMs = realDur
                    if (wasAtEnd || endMs > realDur) {
                        endMs = realDur
                    }
                    val (clampedS, clampedE) = TrimRangeValidator.clampRange(startMs, endMs, realDur)
                    startMs = clampedS
                    endMs = clampedE
                    framePosMs = framePosMs.coerceIn(0L, realDur)
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, startMs, endMs, activeTool) {
        while (true) {
            isPlaying = player.isPlaying
            currentPosMs = player.currentPosition
            if (activeTool == VideoTool.TRIM && player.isPlaying) {
                if (currentPosMs < startMs || currentPosMs >= endMs) {
                    player.seekTo(startMs)
                }
            }
            delay(120L)
        }
    }

    LaunchedEffect(item.id, startMs, endMs, exportMode) {
        feasibilityReport = feasibilityChecker.checkVideo(item, startMs, endMs, exportMode)
    }

    LaunchedEffect(item.uri) {
        filmstrip = framePickerEngine.extractFilmstrip(item.uri, totalMs, count = 8)
    }

    LaunchedEffect(activeTool, framePosMs) {
        if (activeTool == VideoTool.FRAME) {
            player.pause()
            delay(80L)
            selectedFrameBitmap = framePickerEngine.extractFrameAt(item.uri, framePosMs)
        }
    }

    if (showFeasibilitySheet) {
        FeasibilitySheet(
            report = feasibilityReport,
            exportMode = exportMode,
            onSelectMode = { exportMode = it },
            onDismiss = { showFeasibilitySheet = false }
        )
    }

    Scaffold(
        containerColor = Color.Black,
        topBar = {
            TopAppBar(
                title = {
                    FeasibilityPill(
                        report = feasibilityReport,
                        exportMode = exportMode,
                        onClick = { showFeasibilitySheet = true }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isSaving) {
                        Icon(painterResource(R.drawable.ic_close), contentDescription = "Close", tint = Color.White)
                    }
                },
                actions = {
                    if (activeTool == VideoTool.TRIM) {
                        TextButton(
                            onClick = { onSaveTrimAsNew(startMs, endMs, exportMode) },
                            enabled = !isSaving && (feasibilityReport?.isFeasible != false)
                        ) {
                            Text("Save As", color = Color.White)
                        }
                        TextButton(
                            onClick = { onSaveTrimOverwrite(startMs, endMs, exportMode) },
                            enabled = !isSaving && (feasibilityReport?.isFeasible != false)
                        ) {
                            Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Black)
            )
        },
        bottomBar = {
            Surface(color = Color(0xFF121212)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    if (activeTool == VideoTool.TRIM) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                if (player.isPlaying) {
                                    player.pause()
                                } else {
                                    if (player.currentPosition < startMs || player.currentPosition >= endMs) {
                                        player.seekTo(startMs)
                                    }
                                    player.play()
                                }
                            }) {
                                Icon(
                                    painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
                                    contentDescription = "Play/Pause",
                                    tint = Color.White
                                )
                            }
                            Text(
                                text = "${TrimRangeValidator.formatDuration(startMs, true)} → ${
                                    TrimRangeValidator.formatDuration(endMs, true)
                                }",
                                color = Color.White,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = "Len ${TrimRangeValidator.formatDuration(endMs - startMs, true)}",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        RangeSlider(
                            value = startMs.toFloat()..endMs.toFloat(),
                            onValueChange = { range ->
                                val (clampedS, clampedE) = TrimRangeValidator.clampRange(
                                    range.start.toLong(),
                                    range.endInclusive.toLong(),
                                    totalMs
                                )
                                startMs = clampedS
                                endMs = clampedE
                                player.seekTo(clampedS)
                            },
                            valueRange = 0f..totalMs.toFloat()
                        )
                    } else {
                        if (filmstrip.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                            ) {
                                filmstrip.forEachIndexed { idx, frame ->
                                    Image(
                                        bitmap = frame.asImageBitmap(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clickable {
                                                framePosMs = (totalMs * idx) / filmstrip.size.coerceAtLeast(1)
                                            }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = TrimRangeValidator.formatDuration(framePosMs, true),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                            Spacer(Modifier.width(8.dp))
                            Slider(
                                value = framePosMs.toFloat(),
                                onValueChange = { framePosMs = it.toLong() },
                                valueRange = 0f..totalMs.toFloat(),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = { onSaveFrameThumbnail(framePosMs) },
                            enabled = !isSaving,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save Frame & Set Thumbnail")
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        VideoTool.entries.forEach { tool ->
                            FilterChip(
                                selected = activeTool == tool,
                                onClick = { activeTool = tool },
                                label = { Text(tool.label) },
                                leadingIcon = {
                                    Icon(
                                        painter = painterResource(tool.iconRes),
                                        contentDescription = tool.label,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            )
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
            val aspect = if (item.width > 0 && item.height > 0) {
                (item.width.toFloat() / item.height.toFloat()).coerceIn(0.4f, 2.5f)
            } else {
                16f / 9f
            }

            if (activeTool == VideoTool.FRAME) {
                val frameBmp = selectedFrameBitmap
                if (frameBmp != null) {
                    Image(
                        bitmap = frameBmp.asImageBitmap(),
                        contentDescription = "Selected video frame",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            } else {
                AndroidView(
                    factory = { ctx ->
                        TextureView(ctx).also { player.setVideoTextureView(it) }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(aspect)
                )
            }

            if (isSaving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Text("Processing video...", color = Color.White)
                    }
                }
            }
        }
    }
}
