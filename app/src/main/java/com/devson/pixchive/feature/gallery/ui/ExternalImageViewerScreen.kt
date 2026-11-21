package com.devson.pixchive.feature.gallery.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.devson.pixchive.core.designsystem.component.PixChiveEmptyState
import com.devson.pixchive.core.utils.PermissionHelper
import com.devson.pixchive.feature.gallery.model.ExternalImageSession
import com.devson.pixchive.feature.gallery.model.ExternalSessionSource
import com.devson.pixchive.feature.gallery.ui.components.ExternalImageDetailsDialog
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageError
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageItem
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageViewerViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ExternalViewerUiState
import com.github.panpf.zoomimage.CoilZoomAsyncImage
import com.github.panpf.zoomimage.rememberCoilZoomState

@Composable
fun ExternalImageViewerScreen(
    initialIndex: Int = 0,
    onNavigateBack: () -> Unit,
    viewModel: ExternalImageViewerViewModel
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current

    // Immersive Mode System Bars Control
    var controlsVisible by remember { mutableStateOf(true) }
    val view = LocalView.current
    val window = (context as? Activity)?.window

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
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }

        is ExternalViewerUiState.GlobalError -> {
            ExternalViewerErrorState(
                error = state.error,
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
                    onToggleControls = { controlsVisible = !controlsVisible },
                    onNavigateBack = onNavigateBack,
                    onPageChanged = { viewModel.onPageChanged(it) },
                    onEnterFolderBrowsing = { viewModel.enterFolderBrowsing() },
                    onDecoderFailure = { uri, msg -> viewModel.onDecoderFailure(uri, msg) },
                    context = context
                )
            }
        }
    }
}

@Composable
private fun ExternalViewerContent(
    session: ExternalImageSession,
    initialIndex: Int,
    controlsVisible: Boolean,
    onToggleControls: () -> Unit,
    onNavigateBack: () -> Unit,
    onPageChanged: (Int) -> Unit,
    onEnterFolderBrowsing: () -> Unit,
    onDecoderFailure: (android.net.Uri, String) -> Unit,
    context: Context
) {
    val items = session.items
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size }
    )

    // Notify ViewModel when user swipes to a different page
    LaunchedEffect(pagerState.currentPage) {
        onPageChanged(pagerState.currentPage)
    }

    // When session transitions (e.g. from single item to folder browsing), reposition pager without unintended jumps
    LaunchedEffect(session.source, initialIndex) {
        if (pagerState.currentPage != initialIndex && initialIndex in items.indices) {
            pagerState.scrollToPage(initialIndex)
        }
    }

    val currentItem = items.getOrElse(pagerState.currentPage) { items.first() }
    var showInfoDialog by remember { mutableStateOf<ExternalImageItem?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onToggleControls() }
    ) {
        // Subtle Background Ambient Blur
        Crossfade(
            targetState = currentItem,
            label = "AmbientBlur"
        ) { item ->
            if (item.error == null) {
                val blurRequest = remember(item.id) {
                    ImageRequest.Builder(context)
                        .data(item.uri)
                        .size(128)
                        .allowHardware(true)
                        .crossfade(false)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build()
                }
                AsyncImage(
                    model = blurRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(radius = 32.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.65f))
                )
            }
        }

        // Pager for single or multiple images
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            key = { items[it].id }
        ) { page ->
            val item = items[page]
            if (item.error != null) {
                ExternalViewerErrorState(
                    error = item.error,
                    onDismiss = onNavigateBack,
                    context = context,
                    isItemError = true
                )
            } else {
                val zoomState = rememberCoilZoomState()
                CoilZoomAsyncImage(
                    model = item.uri,
                    contentDescription = item.displayName,
                    scrollBar = null,
                    zoomState = zoomState,
                    modifier = Modifier.fillMaxSize(),
                    onTap = { onToggleControls() }
                )
            }
        }

        // Top App Bar
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp)
            ) {
                IconButton(
                    onClick = onNavigateBack,
                    modifier = Modifier.align(Alignment.TopStart)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White
                    )
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 80.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = currentItem.displayName,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    when (session.source) {
                        ExternalSessionSource.FOLDER_BROWSING -> {
                            val folderTitle = session.folderIdentity?.folderName ?: "Folder"
                            Text(
                                text = "$folderTitle • ${pagerState.currentPage + 1} / ${items.size}",
                                color = Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES -> {
                            Text(
                                text = "${pagerState.currentPage + 1} / ${items.size}",
                                color = Color.White.copy(alpha = 0.75f),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        ExternalSessionSource.SINGLE_EXTERNAL_IMAGE -> {
                            // Single image without folder expansion
                        }
                    }
                }

                Row(
                    modifier = Modifier.align(Alignment.TopEnd),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Explicit action to browse parent folder when available for multi-selection
                    if (session.isFolderNavigationAvailable &&
                        session.source == ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES
                    ) {
                        IconButton(
                            onClick = onEnterFolderBrowsing,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.15f))
                        ) {
                            Icon(
                                Icons.Default.FolderOpen,
                                contentDescription = "Browse Folder",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = { showInfoDialog = currentItem },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.15f))
                    ) {
                        Icon(
                            Icons.Default.Info,
                            contentDescription = "Info",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Action Bar
        AnimatedVisibility(
            visible = controlsVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = Color.Transparent,
                shadowElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .background(
                            color = Color(0xFF1C1C1E).copy(alpha = 0.85f),
                            shape = RoundedCornerShape(32.dp)
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                val sendIntent = Intent().apply {
                                    action = Intent.ACTION_SEND
                                    putExtra(Intent.EXTRA_STREAM, currentItem.uri)
                                    type = currentItem.mimeType.ifEmpty { "image/*" }
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "Share Image"))
                            }
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = "Share",
                                tint = Color.White
                            )
                        }

                        if (session.isFolderNavigationAvailable &&
                            session.source == ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES
                        ) {
                            IconButton(onClick = onEnterFolderBrowsing) {
                                Icon(
                                    Icons.Default.FolderOpen,
                                    contentDescription = "Browse Folder",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        IconButton(
                            onClick = { showInfoDialog = currentItem }
                        ) {
                            Icon(
                                Icons.Default.Info,
                                contentDescription = "Details",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }

    showInfoDialog?.let { item ->
        ExternalImageDetailsDialog(
            item = item,
            session = session,
            onDismiss = { showInfoDialog = null }
        )
    }
}

@Composable
private fun ExternalViewerErrorState(
    error: ExternalImageError,
    onDismiss: () -> Unit,
    context: Context,
    isItemError: Boolean = false
) {
    val icon: ImageVector
    val title: String
    val message: String
    var actionText: String? = "Close"
    var actionIcon: ImageVector? = Icons.Default.Close
    var onAction: (() -> Unit)? = onDismiss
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
        }

        is ExternalImageError.NotAnImage -> {
            icon = Icons.Default.InsertDriveFile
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
            secondaryText = "Close"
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
            actionButtonText = if (isItemError) null else actionText,
            actionButtonIcon = if (isItemError) null else actionIcon,
            onActionClick = if (isItemError) null else onAction,
            secondaryButtonText = if (isItemError) null else secondaryText,
            onSecondaryActionClick = if (isItemError) null else onSecondaryAction
        )
    }
}
