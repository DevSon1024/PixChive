package com.devson.pixchive.feature.gallery.ui

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size as ComposeSize
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.Coil
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.Disposable
import coil.request.ImageRequest
import com.devson.pixchive.core.data.FileOperationsViewModel
import com.devson.pixchive.core.designsystem.component.PixChiveEmptyState
import com.devson.pixchive.core.format.ImageFormatRegistry
import com.devson.pixchive.core.utils.PermissionHelper
import com.devson.pixchive.core.utils.ViewerImagePipeline
import com.devson.pixchive.core.utils.ViewerPerformanceTracker
import com.devson.pixchive.feature.gallery.model.ExternalImageSession
import com.devson.pixchive.feature.gallery.model.ExternalSessionSource
import com.devson.pixchive.feature.gallery.ui.components.*
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageError
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageItem
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageViewerViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ExternalViewerUiState
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.rememberCoilZoomState
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ExternalImageViewerScreen(
    initialIndex: Int = 0,
    onNavigateBack: () -> Unit,
    viewModel: ExternalImageViewerViewModel,
    fileOpsViewModel: FileOperationsViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val favorites by viewModel.favorites.collectAsState()
    val isBackgroundBlurEnabled by viewModel.isBackgroundBlurEnabled.collectAsState()

    // Immersive Mode System Bars Control
    var controlsVisible by remember { mutableStateOf(true) }
    var lastInteractionTime by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val view = LocalView.current
    val window = (context as? Activity)?.window

    fun registerUserInteraction() {
        lastInteractionTime = System.currentTimeMillis()
    }

    // Auto-hide controls after 4 seconds of inactivity
    LaunchedEffect(controlsVisible, lastInteractionTime) {
        if (controlsVisible) {
            delay(4000L)
            controlsVisible = false
        }
    }

    if (window != null) {
        val insetsController = remember { WindowCompat.getInsetsController(window, view) }
        DisposableEffect(window, view) {
            val originalLightStatus = insetsController.isAppearanceLightStatusBars
            val originalLightNav = insetsController.isAppearanceLightNavigationBars
            val originalBehavior = insetsController.systemBarsBehavior

            insetsController.isAppearanceLightStatusBars = false
            insetsController.isAppearanceLightNavigationBars = false

            onDispose {
                insetsController.isAppearanceLightStatusBars = originalLightStatus
                insetsController.isAppearanceLightNavigationBars = originalLightNav
                insetsController.systemBarsBehavior = originalBehavior
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }

        LaunchedEffect(controlsVisible) {
            if (controlsVisible) {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_DEFAULT
            } else {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
                insetsController.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }

    when (val state = uiState) {
        is ExternalViewerUiState.Idle, is ExternalViewerUiState.Loading -> {
            ImageViewerLoadingState(message = "Opening image...")
        }

        is ExternalViewerUiState.GlobalError -> {
            ExternalViewerErrorState(
                error = state.error,
                rawUri = state.rawUri,
                onDismiss = onNavigateBack,
                context = context
            )
        }

        is ExternalViewerUiState.Content -> {
            if (state.session.items.isEmpty()) {
                ExternalViewerErrorState(
                    error = ExternalImageError.NoUriProvided,
                    onDismiss = onNavigateBack,
                    context = context
                )
            } else {
                ExternalViewerContent(
                    session = state.session,
                    initialIndex = state.initialIndex,
                    controlsVisible = controlsVisible,
                    favorites = favorites,
                    isBackgroundBlurEnabled = isBackgroundBlurEnabled,
                    onToggleControls = {
                        controlsVisible = !controlsVisible
                        if (controlsVisible) registerUserInteraction()
                    },
                    onUserInteraction = { registerUserInteraction() },
                    onNavigateBack = onNavigateBack,
                    onPageChanged = { viewModel.onPageChanged(it) },
                    onEnterFolderBrowsing = {
                        registerUserInteraction()
                        viewModel.enterFolderBrowsing()
                    },
                    onToggleFavorite = { uri ->
                        registerUserInteraction()
                        viewModel.toggleFavorite(uri)
                    },
                    onImageDeleted = { uri ->
                        val allDeleted = viewModel.onImageDeleted(uri)
                        if (allDeleted) onNavigateBack()
                    },
                    onDecoderFailure = { uri, msg -> viewModel.onDecoderFailure(uri, msg) },
                    fileOpsViewModel = fileOpsViewModel,
                    context = context
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExternalViewerContent(
    session: ExternalImageSession,
    initialIndex: Int,
    controlsVisible: Boolean,
    favorites: Set<String>,
    isBackgroundBlurEnabled: Boolean,
    onToggleControls: () -> Unit,
    onUserInteraction: () -> Unit,
    onNavigateBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onEnterFolderBrowsing: () -> Unit,
    onToggleFavorite: (android.net.Uri) -> Unit,
    onImageDeleted: (android.net.Uri) -> Unit,
    onDecoderFailure: (android.net.Uri, String) -> Unit,
    fileOpsViewModel: FileOperationsViewModel,
    context: Context
) {
    val items = session.items
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size }
    )

    // Tracks if current active image is zoomed in to prevent conflict with HorizontalPager swipe
    var isCurrentPageZoomed by remember { mutableStateOf(false) }
    var isThumbnailStripVisible by remember { mutableStateOf(items.size > 1) }
    var showInfoDialog by remember { mutableStateOf<ExternalImageItem?>(null) }
    var showDeleteSheet by remember { mutableStateOf(false) }
    var previousPage by remember { mutableIntStateOf(initialIndex) }

    val pendingIntentSender by fileOpsViewModel.pendingIntentSender.collectAsState()
    val intentSenderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            fileOpsViewModel.onPermissionGranted(context)
            val currentUri = items.getOrNull(pagerState.currentPage)?.uri
            if (currentUri != null) {
                onImageDeleted(currentUri)
            }
        }
    }

    LaunchedEffect(pendingIntentSender) {
        pendingIntentSender?.let { intentSender ->
            val request = IntentSenderRequest.Builder(intentSender).build()
            intentSenderLauncher.launch(request)
            fileOpsViewModel.clearPendingIntentSender()
        }
    }

    // Page navigation latency & diagnostics, viewmodel notification, and touch reset
    LaunchedEffect(pagerState.currentPage) {
        val newPage = pagerState.currentPage
        if (newPage != previousPage) {
            ViewerPerformanceTracker.onPageNavigationStarted(previousPage, newPage)
            ViewerPerformanceTracker.onPageNavigationCompleted(newPage)
            previousPage = newPage
        }
        if (newPage % 10 == 0) {
            ViewerPerformanceTracker.logMemorySnapshot("Page_$newPage")
        }
        onPageChanged(newPage)
        onUserInteraction()
        isCurrentPageZoomed = false
    }

    // Bounded adjacent image preloading (1 forward, 1 backward, debounced to cancel rapid swiping)
    LaunchedEffect(pagerState.currentPage, items) {
        val currentIndex = pagerState.currentPage
        if (items.isEmpty()) return@LaunchedEffect

        // Debounce rapid swiping before kicking off adjacent image decodes
        delay(150L)

        val imageLoader = Coil.imageLoader(context)
        val disposables = mutableListOf<Disposable>()

        try {
            // Next image (priority in typical forward navigation)
            if (currentIndex + 1 in items.indices) {
                val nextItem = items[currentIndex + 1]
                val nextReq = ViewerImagePipeline.buildPreloadRequest(context, nextItem.uri, nextItem.mimeType)
                disposables += imageLoader.enqueue(nextReq)
            }

            // Previous image
            if (currentIndex - 1 in items.indices) {
                val prevItem = items[currentIndex - 1]
                val prevReq = ViewerImagePipeline.buildPreloadRequest(context, prevItem.uri, prevItem.mimeType)
                disposables += imageLoader.enqueue(prevReq)
            }

            // Keep preloading active until page changes or composable unmounts
            awaitCancellation()
        } finally {
            disposables.forEach { it.dispose() }
        }
    }

    // When session transitions (e.g. from single item to folder browsing) or a new external intent arrives,
    // reposition pager to initialIndex without unintended jumps
    LaunchedEffect(session.source, initialIndex, session.initialUri) {
        if (initialIndex in items.indices && pagerState.currentPage != initialIndex) {
            pagerState.scrollToPage(initialIndex)
        }
    }

    val currentItem = items.getOrElse(pagerState.currentPage) { items.first() }
    val isFavorite = favorites.contains(currentItem.uri.toString())

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onToggleControls() }
    ) {
        // Ambient Background Blur
        if (isBackgroundBlurEnabled && currentItem.error == null) {
            Crossfade(
                targetState = currentItem,
                animationSpec = tween(durationMillis = 400),
                label = "AmbientBlur"
            ) { item ->
                val blurRequest = remember(item.uri) {
                    ViewerImagePipeline.buildThumbnailRequest(context, item.uri, 192)
                }
                AsyncImage(
                    model = blurRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(radius = 32.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.60f))
                )
            }
        }

        // Main HorizontalPager with nested Zoom gesture isolation
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = !isCurrentPageZoomed, // No page turn while zooming/panning
            key = { items[it].id }
        ) { page ->
            val item = items[page]
            if (item.error != null) {
                ExternalViewerErrorState(
                    error = item.error,
                    rawUri = item.uri,
                    onDismiss = onNavigateBack,
                    context = context,
                    isItemError = true
                )
            } else {
                val zoomState = rememberCoilZoomState()

                // Observe zoom state for the active page
                if (page == pagerState.currentPage) {
                    val isZoomed = zoomState.zoomable.transform.scaleX > (zoomState.zoomable.baseTransform.scaleX + 0.02f)
                    LaunchedEffect(isZoomed) {
                        isCurrentPageZoomed = isZoomed
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    if (ImageFormatRegistry.supportsTransparency(item.mimeType)) {
                        TransparencyCheckerboard(modifier = Modifier.fillMaxSize())
                    }

                    val viewerRequest = remember(item.uri, item.mimeType) {
                        ViewerImagePipeline.buildViewerRequest(
                            context = context,
                            uri = item.uri,
                            mimeType = item.mimeType,
                            onError = { errorMsg ->
                                onDecoderFailure(item.uri, errorMsg)
                            }
                        )
                    }

                    CoilZoomAsyncImage(
                        model = viewerRequest,
                        contentDescription = item.displayName,
                        scrollBar = null,
                        zoomState = zoomState,
                        modifier = Modifier.fillMaxSize(),
                        onTap = { onToggleControls() }
                    )
                }
            }
        }

        // Top App Bar
        val topSubtitle = when (session.source) {
            ExternalSessionSource.FOLDER_BROWSING -> {
                val folderName = session.folderIdentity?.folderName ?: "Folder"
                "$folderName • ${pagerState.currentPage + 1} / ${items.size}"
            }
            ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES -> {
                "${pagerState.currentPage + 1} / ${items.size}"
            }
            ExternalSessionSource.SINGLE_EXTERNAL_IMAGE -> null
        }

        ImageViewerTopBar(
            visible = controlsVisible,
            title = currentItem.displayName,
            subtitle = topSubtitle,
            onBackClick = onNavigateBack,
            onInfoClick = {
                onUserInteraction()
                showInfoDialog = currentItem
            },
            onBrowseFolderClick = if (session.isFolderNavigationAvailable &&
                session.source == ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES
            ) onEnterFolderBrowsing else null,
            onToggleThumbnailStrip = if (items.size > 1) {
                {
                    onUserInteraction()
                    isThumbnailStripVisible = !isThumbnailStripVisible
                }
            } else null,
            isThumbnailStripVisible = isThumbnailStripVisible,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Floating Counter (visible when controls are shown and thumbnail strip is hidden)
        if (items.size > 1 && !isThumbnailStripVisible && controlsVisible) {
            ImageViewerCounter(
                currentIndex = pagerState.currentPage,
                totalCount = items.size,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp)
            )
        }

        // Filmstrip Thumbnail Bar
        if (items.size > 1) {
            ImageThumbnailStrip(
                visible = controlsVisible && isThumbnailStripVisible,
                items = items,
                currentIndex = pagerState.currentPage,
                onThumbnailClick = { targetIndex ->
                    onUserInteraction()
                    coroutineScope.launch {
                        pagerState.animateScrollToPage(targetIndex)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 88.dp)
            )
        }

        // Bottom Action Bar
        ImageViewerBottomBar(
            visible = controlsVisible,
            isFavorite = isFavorite,
            onShareClick = {
                onUserInteraction()
                val sendIntent = Intent().apply {
                    action = Intent.ACTION_SEND
                    putExtra(Intent.EXTRA_STREAM, currentItem.uri)
                    type = currentItem.mimeType.ifEmpty { "image/*" }
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Share Image"))
            },
            onCopyClick = {
                onUserInteraction()
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = ClipData.newUri(context.contentResolver, "Image", currentItem.uri)
                clipboard.setPrimaryClip(clip)
                Toast.makeText(context, "Image copied to clipboard", Toast.LENGTH_SHORT).show()
            },
            onFavoriteClick = { onToggleFavorite(currentItem.uri) },
            onEditClick = {
                onUserInteraction()
                val editIntent = Intent(Intent.ACTION_EDIT).apply {
                    setDataAndType(currentItem.uri, currentItem.mimeType.ifEmpty { "image/*" })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(Intent.createChooser(editIntent, "Edit image with"))
                } catch (_: Exception) {
                    Toast.makeText(context, "No editor app available", Toast.LENGTH_SHORT).show()
                }
            },
            onDeleteClick = {
                onUserInteraction()
                showDeleteSheet = true
            },
            onBrowseFolderClick = if (session.isFolderNavigationAvailable &&
                session.source == ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES
            ) onEnterFolderBrowsing else null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp)
        )
    }

    // Delete Confirmation Sheet
    if (showDeleteSheet) {
        ModalBottomSheet(
            onDismissRequest = { showDeleteSheet = false },
            dragHandle = {
                BottomSheetDefaults.DragHandle(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                )
            },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
                    .navigationBarsPadding(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Delete photo",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.align(Alignment.CenterStart)
                    )

                    IconButton(
                        onClick = { showDeleteSheet = false },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Text(
                    text = "Choose what to do with this image.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 2.dp,
                    tonalElevation = 1.dp,
                    modifier = Modifier.size(96.dp)
                ) {
                    val deleteThumbRequest = remember(currentItem.uri) {
                        ViewerImagePipeline.buildThumbnailRequest(context, currentItem.uri, 128)
                    }
                    AsyncImage(
                        model = deleteThumbRequest,
                        contentDescription = "Image preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeleteActionOptionItem(
                        icon = Icons.Default.DeleteOutline,
                        title = "Move to Recycle Bin",
                        subtitle = "Restore later from trash",
                        iconTint = MaterialTheme.colorScheme.primary,
                        onClick = {
                            fileOpsViewModel.deleteImages(
                                context,
                                listOf(currentItem.uri),
                                trash = true
                            )
                            showDeleteSheet = false
                            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                                onImageDeleted(currentItem.uri)
                            }
                        }
                    )

                    DeleteActionOptionItem(
                        icon = Icons.Default.Delete,
                        title = "Delete Permanently",
                        subtitle = "This cannot be undone",
                        iconTint = MaterialTheme.colorScheme.error,
                        onClick = {
                            fileOpsViewModel.deleteImages(
                                context,
                                listOf(currentItem.uri),
                                trash = false
                            )
                            showDeleteSheet = false
                            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
                                onImageDeleted(currentItem.uri)
                            }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }

    // Image Details Dialog
    showInfoDialog?.let { item ->
        ExternalImageDetailsDialog(
            item = item,
            session = session,
            onDismiss = { showInfoDialog = null }
        )
    }
}

@Composable
private fun DeleteActionOptionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        tonalElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { contentDescription = "$title: $subtitle" }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconTint.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TransparencyCheckerboard(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val tileSize = 20.dp.toPx()
        val numCols = (size.width / tileSize).toInt() + 1
        val numRows = (size.height / tileSize).toInt() + 1
        val darkTile = Color(0xFF141416)
        val lightTile = Color(0xFF222226)

        for (r in 0 until numRows) {
            for (c in 0 until numCols) {
                val color = if ((r + c) % 2 == 0) darkTile else lightTile
                drawRect(
                    color = color,
                    topLeft = Offset(c * tileSize, r * tileSize),
                    size = ComposeSize(tileSize, tileSize)
                )
            }
        }
    }
}

@Composable
private fun ExternalViewerErrorState(
    error: ExternalImageError,
    onDismiss: () -> Unit,
    context: Context,
    rawUri: android.net.Uri? = null,
    isItemError: Boolean = false
) {
    val icon: ImageVector
    val title: String
    val message: String
    var actionText: String? = if (isItemError) null else "Close"
    var actionIcon: ImageVector? = if (isItemError) null else Icons.Default.Close
    var onAction: (() -> Unit)? = if (isItemError) null else onDismiss
    var secondaryText: String? = null
    var onSecondaryAction: (() -> Unit)? = null

    when (error) {
        is ExternalImageError.NoUriProvided -> {
            icon = Icons.Default.ImageNotSupported
            title = "No Image Found"
            message = "The incoming intent did not provide a valid image URI."
        }

        is ExternalImageError.UnsupportedFormat -> {
            icon = Icons.Default.BrokenImage
            title = "Unsupported Format"
            message = "This image format (${error.mimeType}) cannot be displayed: ${error.reason}"
            if (rawUri != null) {
                actionText = "Open with Another App"
                actionIcon = Icons.AutoMirrored.Filled.OpenInNew
                onAction = {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(rawUri, error.mimeType.ifEmpty { "image/*" })
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(Intent.createChooser(viewIntent, "Open format with"))
                    } catch (_: Exception) {
                        Toast.makeText(context, "No app available to open this format", Toast.LENGTH_SHORT).show()
                    }
                }
                secondaryText = if (isItemError) null else "Close"
                onSecondaryAction = onDismiss
            }
        }

        is ExternalImageError.NotAnImage -> {
            icon = Icons.AutoMirrored.Filled.InsertDriveFile
            title = "Unsupported File"
            message = if (error.detectedMimeType != null) {
                "The requested file type (${error.detectedMimeType}) is not a supported image."
            } else {
                "The requested file is not a supported image."
            }
        }

        is ExternalImageError.PermissionDenied -> {
            icon = Icons.Default.Lock
            title = "Permission Denied"
            message = "PixChive cannot access this image because permission was denied. You can grant access in device settings."
            actionText = "Open Settings"
            actionIcon = Icons.Default.Settings
            onAction = {
                try {
                    context.startActivity(PermissionHelper.getStoragePermissionSettingsIntent(context))
                } catch (_: Exception) {}
            }
            secondaryText = if (isItemError) null else "Close"
            onSecondaryAction = onDismiss
        }

        is ExternalImageError.FileNotFound -> {
            icon = Icons.Default.SearchOff
            title = "Image Not Found"
            message = "The image file could not be found. It may have been moved, deleted, or expired."
        }

        is ExternalImageError.DecoderFailure -> {
            icon = Icons.Default.BrokenImage
            title = "Decoder Error"
            message = "The image could not be decoded. The file may be damaged or incomplete."
            if (rawUri != null) {
                actionText = "Open with Another App"
                actionIcon = Icons.AutoMirrored.Filled.OpenInNew
                onAction = {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(rawUri, "image/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(Intent.createChooser(viewIntent, "Open image with"))
                    } catch (_: Exception) {
                        Toast.makeText(context, "No app available to open this image", Toast.LENGTH_SHORT).show()
                    }
                }
                secondaryText = if (isItemError) null else "Close"
                onSecondaryAction = onDismiss
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
        contentAlignment = Alignment.Center
    ) {
        PixChiveEmptyState(
            icon = icon,
            title = title,
            message = message,
            actionButtonText = actionText,
            actionButtonIcon = actionIcon,
            onActionClick = onAction,
            secondaryButtonText = secondaryText,
            onSecondaryActionClick = onSecondaryAction
        )
    }
}
