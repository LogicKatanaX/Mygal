package com.mygal.app

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mygal.app.ui.GalleryScreen
import com.mygal.app.ui.PhotoEditorScreen
import com.mygal.app.ui.VideoEditorScreen
import com.mygal.app.ui.ViewerScreen
import com.mygal.app.ui.theme.MygalTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MygalViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MygalTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    MygalRoot(viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
private fun MygalRoot(viewModel: MygalViewModel) {
    val context = LocalContext.current
    val requiredPermissions = remember {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
            else -> arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE
            )
        }
    }

    fun checkMediaAccess(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
        val fullGranted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_MEDIA_IMAGES
        ) == PackageManager.PERMISSION_GRANTED || ContextCompat.checkSelfPermission(
            context, Manifest.permission.READ_MEDIA_VIDEO
        ) == PackageManager.PERMISSION_GRANTED
        val partialGranted = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            ) == PackageManager.PERMISSION_GRANTED
        return fullGranted || partialGranted
    }

    var hasAccess by remember { mutableStateOf(checkMediaAccess()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAccess = checkMediaAccess()
        if (hasAccess) {
            viewModel.refreshMedia()
        }
    }

    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onIntentSenderResult(result.resultCode == Activity.RESULT_OK)
    }

    val launchPendingIntent: (PendingIntent) -> Unit = { pi ->
        intentSenderLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
    }

    LaunchedEffect(hasAccess) {
        if (hasAccess) {
            viewModel.refreshMedia()
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    if (!hasAccess) {
        PermissionGate(onGrantClick = { permissionLauncher.launch(requiredPermissions) })
        return
    }

    val screen by viewModel.currentScreen.collectAsState()
    val visibleItems by viewModel.visibleItems.collectAsState()
    val trashedItems by viewModel.trashedItems.collectAsState()
    val favoriteIds by viewModel.favoriteIds.collectAsState()
    val activeFilter by viewModel.activeFilter.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isSaving by viewModel.isSaving.collectAsState()
    val uiMessage by viewModel.uiMessage.collectAsState()
    val offerQuickBinClear by viewModel.offerQuickBinClear.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiMessage, offerQuickBinClear) {
        val msg = uiMessage ?: return@LaunchedEffect
        val shouldOfferBinClear = offerQuickBinClear
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (shouldOfferBinClear) "Clear Bin" else null,
            duration = if (shouldOfferBinClear) SnackbarDuration.Long else SnackbarDuration.Short
        )
        viewModel.consumeMessage()
        if (result == SnackbarResult.ActionPerformed && shouldOfferBinClear) {
            viewModel.requestQuickClearBin(launchPendingIntent)
        }
    }

    BackHandler(enabled = screen !is AppScreen.Gallery || selectedIds.isNotEmpty()) {
        if (selectedIds.isNotEmpty() && screen is AppScreen.Gallery) {
            viewModel.clearSelection()
        } else {
            viewModel.navigateBack()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        when (val current = screen) {
            AppScreen.Gallery -> {
                GalleryScreen(
                    items = visibleItems,
                    trashedCount = trashedItems.size,
                    favoriteIds = favoriteIds,
                    activeFilter = activeFilter,
                    selectedIds = selectedIds,
                    thumbnailManager = viewModel.thumbnailManager,
                    customThumbnailStore = viewModel.customThumbnailStore,
                    onSelectFilter = viewModel::selectFilter,
                    onOpenItem = viewModel::openViewer,
                    onToggleSelect = viewModel::toggleSelect,
                    onClearSelection = viewModel::clearSelection,
                    onSelectAll = viewModel::selectAllVisible,
                    onToggleFavoriteSelected = viewModel::toggleFavoriteSelected,
                    onDeleteSelected = { viewModel.requestTrashSelected(launchPendingIntent) },
                    onRestoreSelected = { viewModel.requestRestoreSelected(launchPendingIntent) },
                    onQuickClearBin = { viewModel.requestQuickClearBin(launchPendingIntent) }
                )
            }

            is AppScreen.Viewer -> {
                ViewerScreen(
                    item = current.item,
                    trashedCount = trashedItems.size,
                    isFavorite = current.item.id in favoriteIds,
                    photoEngine = viewModel.photoEditorEngine,
                    onBack = viewModel::navigateBack,
                    onEdit = { viewModel.openEditor(current.item) },
                    onToggleFavorite = { viewModel.toggleFavorite(current.item.id) },
                    onDelete = { viewModel.requestDeleteItems(listOf(current.item), launchPendingIntent) },
                    onRestore = { viewModel.requestRestoreItems(listOf(current.item), launchPendingIntent) },
                    onQuickClearBin = { viewModel.requestQuickClearBin(launchPendingIntent) }
                )
            }

            is AppScreen.PhotoEditor -> {
                PhotoEditorScreen(
                    item = current.item,
                    photoEngine = viewModel.photoEditorEngine,
                    feasibilityChecker = viewModel.feasibilityChecker,
                    isSaving = isSaving,
                    onBack = viewModel::navigateBack,
                    onSaveOverwrite = { state, mode ->
                        viewModel.savePhotoOverwrite(current.item, state, mode, launchPendingIntent)
                    },
                    onSaveAsNew = { state, mode ->
                        viewModel.savePhotoAsNew(current.item, state, mode)
                    }
                )
            }

            is AppScreen.VideoEditor -> {
                VideoEditorScreen(
                    item = current.item,
                    feasibilityChecker = viewModel.feasibilityChecker,
                    framePickerEngine = viewModel.framePickerEngine,
                    isSaving = isSaving,
                    onBack = viewModel::navigateBack,
                    onSaveTrimOverwrite = { s, e, mode ->
                        viewModel.saveVideoTrimOverwrite(current.item, s, e, mode, launchPendingIntent)
                    },
                    onSaveTrimAsNew = { s, e, mode ->
                        viewModel.saveVideoTrimAsNew(current.item, s, e, mode)
                    },
                    onSaveFrameThumbnail = { posMs ->
                        viewModel.saveFrameAndSetThumbnail(current.item, posMs)
                    }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        )
    }
}

@Composable
private fun PermissionGate(onGrantClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Mygal needs access to your photos and videos",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Allows fast browsing, photo crop/rotate/degree edits, video trimming, frame thumbnails, and quick bin clearing.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onGrantClick) {
            Text("Grant Media Access")
        }
    }
}
