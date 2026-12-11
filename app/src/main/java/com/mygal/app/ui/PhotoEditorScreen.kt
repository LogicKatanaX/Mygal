package com.mygal.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mygal.app.R
import com.mygal.app.engine.FeasibilityChecker
import com.mygal.app.engine.PhotoEditorEngine
import com.mygal.app.engine.PhotoTransformMath
import com.mygal.app.model.ExportMode
import com.mygal.app.model.FeasibilityReport
import com.mygal.app.model.MediaItem
import com.mygal.app.model.NormalizedCropRect
import com.mygal.app.model.PhotoEditState
import com.mygal.app.ui.components.FeasibilityPill
import com.mygal.app.ui.components.FeasibilitySheet
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class PhotoTool(val label: String, val iconRes: Int) {
    CROP("Crop", R.drawable.ic_crop),
    ROTATE("Rotate", R.drawable.ic_rotate),
    DEGREE("Degree", R.drawable.ic_degree)
}

private enum class DragHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE, NONE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(
    item: MediaItem,
    photoEngine: PhotoEditorEngine,
    feasibilityChecker: FeasibilityChecker,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveOverwrite: (PhotoEditState, ExportMode) -> Unit,
    onSaveAsNew: (PhotoEditState, ExportMode) -> Unit
) {
    var previewBitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    var editState by remember(item.uri) { mutableStateOf(PhotoEditState()) }
    var activeTool by remember { mutableStateOf(PhotoTool.CROP) }
    var exportMode by remember { mutableStateOf(ExportMode.ORIGINAL) }
    var feasibilityReport by remember { mutableStateOf<FeasibilityReport?>(null) }
    var showFeasibilitySheet by remember { mutableStateOf(false) }

    LaunchedEffect(item.uri) {
        previewBitmap = runCatching { photoEngine.loadEditableBitmap(item.uri, 1440) }.getOrNull()
    }

    LaunchedEffect(item.id, editState, exportMode) {
        feasibilityReport = feasibilityChecker.checkPhoto(item, editState, exportMode)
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
                    TextButton(
                        onClick = { onSaveAsNew(editState, exportMode) },
                        enabled = !isSaving && (feasibilityReport?.isFeasible != false)
                    ) {
                        Text("Save As", color = Color.White)
                    }
                    TextButton(
                        onClick = { onSaveOverwrite(editState, exportMode) },
                        enabled = !isSaving && (feasibilityReport?.isFeasible != false)
                    ) {
                        Text("Save", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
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
                    when (activeTool) {
                        PhotoTool.CROP -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Drag corners or inside box to crop",
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = {
                                    editState = editState.copy(cropRect = NormalizedCropRect())
                                }) {
                                    Text("Reset Crop")
                                }
                            }
                        }

                        PhotoTool.ROTATE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = {
                                    editState = editState.copy(rotation90 = (editState.rotation90 + 270) % 360)
                                }) {
                                    Text("-90°", color = Color.White)
                                }
                                Text(
                                    text = "${editState.rotation90}°",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                TextButton(onClick = {
                                    editState = editState.copy(rotation90 = (editState.rotation90 + 90) % 360)
                                }) {
                                    Text("+90°", color = Color.White)
                                }
                            }
                        }

                        PhotoTool.DEGREE -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = String.format(Locale.US, "Degree: %+.1f°", editState.degreeAngle),
                                    color = Color.White,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(onClick = { editState = editState.copy(degreeAngle = 0f) }) {
                                    Text("0° Reset")
                                }
                            }
                            Slider(
                                value = editState.degreeAngle,
                                onValueChange = { raw ->
                                    val snapped = if (abs(raw) < 0.4f) 0f else (raw * 2f).roundToInt() / 2f
                                    editState = editState.copy(degreeAngle = snapped)
                                },
                                valueRange = -45f..45f
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        PhotoTool.entries.forEach { tool ->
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
                .padding(padding)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap
            if (bmp == null) {
                CircularProgressIndicator(color = Color.White)
            } else {
                PhotoTransformCanvas(
                    bitmap = bmp,
                    editState = editState,
                    showGrid = activeTool == PhotoTool.CROP || activeTool == PhotoTool.DEGREE,
                    cropInteractive = activeTool == PhotoTool.CROP,
                    onCropChange = { newCrop ->
                        editState = editState.copy(cropRect = newCrop)
                    }
                )
            }

            if (isSaving) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White)
                        Spacer(Modifier.height(10.dp))
                        Text("Saving photo...", color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoTransformCanvas(
    bitmap: Bitmap,
    editState: PhotoEditState,
    showGrid: Boolean,
    cropInteractive: Boolean,
    onCropChange: (NormalizedCropRect) -> Unit
) {
    val rotBounds = PhotoTransformMath.rotatedBoundingSize(
        bitmap.width,
        bitmap.height,
        editState.totalDegrees
    )

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val scale = minOf(maxW / rotBounds.width.toFloat(), maxH / rotBounds.height.toFloat())

        val boxW = rotBounds.width * scale
        val boxH = rotBounds.height * scale
        val imgW = bitmap.width * scale
        val imgH = bitmap.height * scale

        val density = LocalDensity.current
        val boxWDp = with(density) { boxW.toDp() }
        val boxHDp = with(density) { boxH.toDp() }
        val imgWDp = with(density) { imgW.toDp() }
        val imgHDp = with(density) { imgH.toDp() }

        val currentCrop by rememberUpdatedState(editState.cropRect)
        val currentOnCropChange by rememberUpdatedState(onCropChange)
        var activeHandle by remember { mutableStateOf(DragHandle.NONE) }

        Box(
            modifier = Modifier
                .size(boxWDp, boxHDp)
                .clipToBounds(),
            contentAlignment = Alignment.Center
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "Editable photo",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier
                    .size(imgWDp, imgHDp)
                    .graphicsLayer(rotationZ = editState.totalDegrees)
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (cropInteractive) {
                            Modifier.pointerInput(boxW, boxH) {
                                val hitRadiusPx = 48f
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val c = currentCrop
                                        val l = c.left * boxW
                                        val t = c.top * boxH
                                        val r = c.right * boxW
                                        val b = c.bottom * boxH

                                        activeHandle = when {
                                            hypot(start.x - l, start.y - t) <= hitRadiusPx -> DragHandle.TOP_LEFT
                                            hypot(start.x - r, start.y - t) <= hitRadiusPx -> DragHandle.TOP_RIGHT
                                            hypot(start.x - l, start.y - b) <= hitRadiusPx -> DragHandle.BOTTOM_LEFT
                                            hypot(start.x - r, start.y - b) <= hitRadiusPx -> DragHandle.BOTTOM_RIGHT
                                            start.x in l..r && start.y in t..b -> DragHandle.MOVE
                                            else -> DragHandle.NONE
                                        }
                                    },
                                    onDragEnd = { activeHandle = DragHandle.NONE },
                                    onDragCancel = { activeHandle = DragHandle.NONE },
                                    onDrag = { change, dragAmount ->
                                        if (activeHandle == DragHandle.NONE) return@detectDragGestures
                                        change.consume()
                                        val dx = dragAmount.x / boxW
                                        val dy = dragAmount.y / boxH
                                        val c = currentCrop
                                        val minSpan = 0.08f

                                        val updated = when (activeHandle) {
                                            DragHandle.TOP_LEFT -> c.copy(
                                                left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                                top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                                            )
                                            DragHandle.TOP_RIGHT -> c.copy(
                                                right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                                top = (c.top + dy).coerceIn(0f, c.bottom - minSpan)
                                            )
                                            DragHandle.BOTTOM_LEFT -> c.copy(
                                                left = (c.left + dx).coerceIn(0f, c.right - minSpan),
                                                bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                                            )
                                            DragHandle.BOTTOM_RIGHT -> c.copy(
                                                right = (c.right + dx).coerceIn(c.left + minSpan, 1f),
                                                bottom = (c.bottom + dy).coerceIn(c.top + minSpan, 1f)
                                            )
                                            DragHandle.MOVE -> {
                                                val w = c.right - c.left
                                                val h = c.bottom - c.top
                                                val newL = (c.left + dx).coerceIn(0f, 1f - w)
                                                val newT = (c.top + dy).coerceIn(0f, 1f - h)
                                                NormalizedCropRect(newL, newT, newL + w, newT + h)
                                            }
                                            DragHandle.NONE -> c
                                        }
                                        currentOnCropChange(updated)
                                    }
                                )
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                val c = currentCrop
                val l = c.left * size.width
                val t = c.top * size.height
                val r = c.right * size.width
                val b = c.bottom * size.height
                val w = r - l
                val h = b - t

                val scrim = Color.Black.copy(alpha = 0.55f)
                drawRect(scrim, Offset.Zero, Size(size.width, t))
                drawRect(scrim, Offset(0f, b), Size(size.width, size.height - b))
                drawRect(scrim, Offset(0f, t), Size(l, h))
                drawRect(scrim, Offset(r, t), Size(size.width - r, h))

                drawRect(
                    color = Color.White,
                    topLeft = Offset(l, t),
                    size = Size(w, h),
                    style = Stroke(width = 2.dp.toPx())
                )

                if (showGrid) {
                    val gridColor = Color.White.copy(alpha = 0.35f)
                    val stroke = 1.dp.toPx()
                    drawLine(gridColor, Offset(l + w / 3f, t), Offset(l + w / 3f, b), stroke)
                    drawLine(gridColor, Offset(l + 2f * w / 3f, t), Offset(l + 2f * w / 3f, b), stroke)
                    drawLine(gridColor, Offset(l, t + h / 3f), Offset(r, t + h / 3f), stroke)
                    drawLine(gridColor, Offset(l, t + 2f * h / 3f), Offset(r, t + 2f * h / 3f), stroke)
                }

                if (cropInteractive) {
                    val handleRadius = 7.dp.toPx()
                    val corners = listOf(Offset(l, t), Offset(r, t), Offset(l, b), Offset(r, b))
                    corners.forEach { corner ->
                        drawCircle(color = Color.White, radius = handleRadius, center = corner)
                    }
                }
            }
        }
    }
}
