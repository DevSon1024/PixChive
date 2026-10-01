package com.devson.pixchive.feature.reader.ui

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Bitmap
import android.media.AudioManager
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import com.devson.pixchive.core.data.PreferencesManager
import com.devson.pixchive.core.data.local.ImageEntity
import com.devson.pixchive.feature.reader.ui.components.ReaderBottomBar
import com.devson.pixchive.feature.reader.ui.components.ReaderTopBar
import com.devson.pixchive.feature.reader.ui.components.VerticalReaderSlider
import com.devson.pixchive.feature.reader.utils.urisMatch
import com.devson.pixchive.feature.reader.viewmodel.FolderViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import java.io.File

@Composable
fun ReaderScreen(
    folderId: String,
    chapterPath: String,
    initialIndex: Int,
    onNavigateBack: () -> Unit,
    viewModel: FolderViewModel = viewModel()
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val prefs = remember { PreferencesManager(context) }
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    val isLoading by viewModel.isLoading.collectAsState()
    val chapters by viewModel.chapters.collectAsState()
    val currentFolder by viewModel.currentFolder.collectAsState()
    val favorites by viewModel.favoriteUrisFlow.collectAsState()
    val readerScrollMode by viewModel.readerScrollMode.collectAsState()
    val mangaMode by viewModel.mangaMode.collectAsState()
    val volumeKeysNavigation by viewModel.volumeKeysNavigation.collectAsState()
    val isBackgroundBlurEnabled by prefs.isBackgroundBlurEnabledFlow.collectAsState(initial = true)

    // --- FLAT VIEW: use true DB total instead of paging snapshot ---
    val flatImageCount by viewModel.flatImageCount.collectAsState()
    val favoriteImageCount by viewModel.favoriteImageCount.collectAsState()
    val isFlatView = chapterPath == "flat_view" || chapterPath == "favorites_view"

    // For chapter view, image list comes from chapters as before
    val chapterImages = remember(chapters, chapterPath) {
        if (isFlatView) emptyList()
        else chapters.find { urisMatch(it.path, chapterPath) }?.images ?: emptyList()
    }

    val pageCount = if (folderId == "favorites") favoriteImageCount else if (isFlatView) flatImageCount else chapterImages.size

    val chapterName = remember(chapterPath, currentFolder) {
        if (isFlatView) currentFolder?.name ?: "Flat View"
        else chapterPath.substringAfterLast("/").substringAfterLast(":")
    }

    var showUI by remember { mutableStateOf(true) }
    var showBottomOptions by remember { mutableStateOf(false) }
    var readingMode by remember { mutableStateOf("fit") }

    val rotationStates = remember { mutableStateMapOf<Int, Float>() }

    // AUTO-RESUME: resolved initial page
    var resolvedInitialPage by remember { mutableStateOf(initialIndex) }

    val pagerState = rememberPagerState(
        initialPage = initialIndex,
        pageCount = { pageCount }
    )

    // Once the real page count loads AND we know the saved/target page,
    // scroll the pager to it imperatively (only on first arrival).
    var didScrollToInitial by remember { mutableStateOf(false) }
    LaunchedEffect(folderId, chapterPath) {
        val saved = viewModel.getReadProgress(chapterPath)
        // Only use saved progress if the user didn't deep-link to a specific page
        resolvedInitialPage = if (initialIndex == 0 && saved > 0) saved else initialIndex
    }
    LaunchedEffect(pageCount, resolvedInitialPage) {
        if (!didScrollToInitial && pageCount > 0 && resolvedInitialPage > 0) {
            val target = resolvedInitialPage.coerceIn(0, pageCount - 1)
            pagerState.scrollToPage(target)
            didScrollToInitial = true
        } else if (pageCount > 0 && resolvedInitialPage == 0) {
            didScrollToInitial = true // page 0 needs no scrolling
        }
    }

    // Webtoon scroll state (shared list state so we can read current position)
    val webtoonListState = rememberLazyListState(
        initialFirstVisibleItemIndex = initialIndex
    )

    // Track current page for both modes
    var webtoonCurrentPage by remember { mutableStateOf(resolvedInitialPage) }

    // Sync scroll position when switching between reading modes
    LaunchedEffect(readerScrollMode) {
        when (readerScrollMode) {
            "webtoon" -> {
                val page = pagerState.currentPage
                webtoonCurrentPage = page
                if (page > 0) webtoonListState.scrollToItem(page)
            }
            else -> { // "pager"
                pagerState.scrollToPage(webtoonCurrentPage)
            }
        }
    }

    val currentPage = if (readerScrollMode == "webtoon") webtoonCurrentPage else pagerState.currentPage

    // Local state for slider drag - decoupled from currentPage to avoid feedback loop.
    var sliderDragging by remember { mutableStateOf(false) }
    var sliderDragValue by remember { mutableStateOf(0f) }

    // Cache for on-demand loaded flat-view images (page index -> ImageEntity)
    val flatImageCache = remember { mutableStateMapOf<Int, ImageEntity?>() }

    // Current image resolved for either mode
    val currentImage: Any? = if (isFlatView) {
        flatImageCache[currentPage]
    } else {
        if (chapterImages.isNotEmpty() && currentPage < chapterImages.size)
            chapterImages[currentPage]
        else null
    }

    val isFavorite = when (currentImage) {
        is ImageEntity -> currentImage.uri in favorites
        is com.devson.pixchive.core.data.ImageFile -> currentImage.uri.toString() in favorites
        else -> false
    }

    // AGGRESSIVE BACKGROUND PRE-CACHING FOR ADJACENT PAGES
    val imageLoader = remember { context.imageLoader }
    LaunchedEffect(currentPage, pageCount, chapterImages, isFlatView) {
        if (pageCount <= 0) return@LaunchedEffect
        val pagesToPreload = listOf(
            currentPage + 1,
            currentPage + 2,
            currentPage + 3,
            currentPage - 1
        ).filter { it in 0 until pageCount }

        withContext(Dispatchers.IO) {
            for (targetPage in pagesToPreload) {
                val targetImage: Any? = if (isFlatView) {
                    flatImageCache[targetPage] ?: viewModel.getFlatImageAt(targetPage, folderId)?.also {
                        flatImageCache[targetPage] = it
                    }
                } else {
                    chapterImages.getOrNull(targetPage)
                }

                val targetModel = when (targetImage) {
                    is ImageEntity -> if (targetImage.path.isNotEmpty()) File(targetImage.path) else targetImage.uri
                    is com.devson.pixchive.core.data.ImageFile -> if (targetImage.path.isNotEmpty()) File(targetImage.path) else targetImage.uri
                    else -> null
                }

                if (targetModel != null) {
                    val preloadRequest = ImageRequest.Builder(context)
                        .data(targetModel)
                        .size(2048)
                        .scale(Scale.FIT)
                        .bitmapConfig(Bitmap.Config.RGB_565)
                        .allowHardware(true)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .crossfade(false)
                        .build()
                    imageLoader.enqueue(preloadRequest)
                }
            }
        }
    }

    // SYSTEM BARS BEHAVIOR (Jitter-free edge-to-edge full screen)
    val window = activity?.window
    val insetsController = remember(window, view) {
        window?.let { WindowCompat.getInsetsController(it, view) }
    }

    DisposableEffect(window, view) {
        window?.let { WindowCompat.setDecorFitsSystemWindows(it, false) }
        val originalLightStatus = insetsController?.isAppearanceLightStatusBars ?: true
        val originalLightNav = insetsController?.isAppearanceLightNavigationBars ?: true
        val originalBehavior = insetsController?.systemBarsBehavior ?: WindowInsetsControllerCompat.BEHAVIOR_DEFAULT

        insetsController?.isAppearanceLightStatusBars = false
        insetsController?.isAppearanceLightNavigationBars = false
        insetsController?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        onDispose {
            insetsController?.isAppearanceLightStatusBars = originalLightStatus
            insetsController?.isAppearanceLightNavigationBars = originalLightNav
            insetsController?.systemBarsBehavior = originalBehavior
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(showUI, isLandscape) {
        if (!showUI) {
            insetsController?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            if (isLandscape) {
                // In landscape, hide status bar so top bar touches the physical top edge of the display with zero gap
                insetsController?.hide(WindowInsetsCompat.Type.statusBars())
                insetsController?.show(WindowInsetsCompat.Type.navigationBars())
            } else {
                insetsController?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    // VOLUME BUTTON NAVIGATION
    val audioManager = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    val focusRequester = remember { FocusRequester() }

    // Suppress system volume overlay while in reader ONLY if navigating by volume keys
    DisposableEffect(volumeKeysNavigation) {
        if (volumeKeysNavigation) {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        onDispose {
            if (volumeKeysNavigation) {
                @Suppress("DEPRECATION")
                audioManager.abandonAudioFocus(null)
            }
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    // AUTO-SAVE READ PROGRESS
    // Pager mode: save on page settle
    LaunchedEffect(pagerState.currentPage, readerScrollMode) {
        if (readerScrollMode != "webtoon" && pageCount > 0) {
            delay(500)
            viewModel.saveReadProgress(folderId, chapterPath, pagerState.currentPage)
        }
    }
    // Webtoon mode: save on scroll stop
    LaunchedEffect(webtoonCurrentPage, readerScrollMode) {
        if (readerScrollMode == "webtoon" && pageCount > 0) {
            delay(500)
            viewModel.saveReadProgress(folderId, chapterPath, webtoonCurrentPage)
        }
    }

    LaunchedEffect(folderId) { viewModel.loadFolder(folderId) }

    // System back gesture handling
    BackHandler {
        if (showBottomOptions) {
            showBottomOptions = false
        } else {
            onNavigateBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onKeyEvent { event ->
                if (volumeKeysNavigation && event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_VOLUME_DOWN -> {
                            scope.launch {
                                if (readerScrollMode == "webtoon") {
                                    val next = (webtoonCurrentPage + 1).coerceAtMost(pageCount - 1)
                                    webtoonListState.animateScrollToItem(next)
                                } else {
                                    val next = (pagerState.currentPage + 1).coerceAtMost(pageCount - 1)
                                    pagerState.animateScrollToPage(next)
                                }
                            }
                            true
                        }
                        KeyEvent.KEYCODE_VOLUME_UP -> {
                            scope.launch {
                                if (readerScrollMode == "webtoon") {
                                    val prev = (webtoonCurrentPage - 1).coerceAtLeast(0)
                                    webtoonListState.animateScrollToItem(prev)
                                } else {
                                    val prev = (pagerState.currentPage - 1).coerceAtLeast(0)
                                    pagerState.animateScrollToPage(prev)
                                }
                            }
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startY = down.position.y
                    var currentY = startY
                    var isConsumedByChild = false

                    do {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull()
                        if (change != null) {
                            currentY = change.position.y
                            if (change.isConsumed) {
                                isConsumedByChild = true
                            }
                        }
                    } while (event.changes.any { it.pressed })

                    val deltaY = startY - currentY
                    if (!isConsumedByChild && deltaY > 100f) {
                        showUI = true
                        showBottomOptions = true
                    }
                }
            }
    ) {
        if (isBackgroundBlurEnabled && currentImage != null) {
            Crossfade(
                targetState = currentImage,
                animationSpec = tween(durationMillis = 500),
                label = "backgroundBlurCrossfade"
            ) { image ->
                val imageUri = when (image) {
                    is ImageEntity -> image.uri
                    is com.devson.pixchive.core.data.ImageFile -> image.uri
                    else -> null
                }
                if (imageUri != null) {
                    AsyncImage(
                        model = imageUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .blur(radius = 32.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                    )
                }
            }
            // Dim layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
            )
        }

        if (isLoading && pageCount == 0) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center), color = Color.White)
        } else if (pageCount > 0) {

            // WEBTOON MODE
            if (readerScrollMode == "webtoon") {
                WebtoonReader(
                    folderId = folderId,
                    chapterImages = chapterImages,
                    isFlatView = isFlatView,
                    pageCount = pageCount,
                    flatImageCache = flatImageCache,
                    listState = webtoonListState,
                    onPageChanged = { webtoonCurrentPage = it },
                    onToggleUI = {
                        showUI = !showUI
                        if (!showUI) showBottomOptions = false
                    },
                    viewModel = viewModel
                )
            } else {
                // HORIZONTAL PAGER MODE (with optional Manga RTL and 2 pages pre-rendering)
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 2,
                    reverseLayout = mangaMode
                ) { page ->
                    key(page) {
                        // For flat view: load image on-demand if not cached yet
                        if (isFlatView && !flatImageCache.containsKey(page)) {
                            LaunchedEffect(page) {
                                flatImageCache[page] = viewModel.getFlatImageAt(page, folderId)
                            }
                        }

                        val pageImage: Any? = if (isFlatView) {
                            flatImageCache[page]
                        } else {
                            chapterImages.getOrNull(page)
                        }

                        val model = when (pageImage) {
                            is ImageEntity -> if (pageImage.path.isNotEmpty()) File(pageImage.path) else pageImage.uri
                            is com.devson.pixchive.core.data.ImageFile -> if (pageImage.path.isNotEmpty()) File(pageImage.path) else pageImage.uri
                            else -> null
                        }

                        val rotation = rotationStates[page] ?: 0f
                        Box(modifier = Modifier.fillMaxSize()) {
                            val zoomableState = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 5f))
                            ZoomableAsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(model)
                                    .size(2048)
                                    .scale(Scale.FIT)
                                    .bitmapConfig(Bitmap.Config.RGB_565)
                                    .allowHardware(true)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = null,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        rotationZ = rotation
                                        clip = false
                                    },
                                state = rememberZoomableImageState(zoomableState),
                                onClick = {
                                    showUI = !showUI
                                    if (!showUI) showBottomOptions = false
                                },
                                contentScale = when (readingMode) {
                                    "fill" -> ContentScale.Crop
                                    "original" -> ContentScale.None
                                    else -> ContentScale.Fit
                                }
                            )
                        }
                    }
                }
            }
        } else if (!isLoading) {
            Text("No images", Modifier.align(Alignment.Center), color = Color.White)
        }

        // --- UI Overlay: gradient scrim + top bar ---
        AnimatedVisibility(
            visible = showUI,
            enter = fadeIn() + slideInVertically(),
            exit = fadeOut() + slideOutVertically(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.55f),
                                Color.Transparent
                            )
                        )
                    )
            ) {
                ReaderTopBar(
                    chapterFolderName = chapterName,
                    currentImageName = when (currentImage) {
                        is ImageEntity -> currentImage.name
                        else -> ""
                    },
                    showMoreMenu = false,
                    currentImage = null,
                    currentImageEntity = currentImage as? ImageEntity,
                    isFavorite = isFavorite,
                    readerScrollMode = readerScrollMode,
                    mangaMode = mangaMode,
                    isLandscape = isLandscape,
                    onNavigateBack = onNavigateBack,
                    onMoreMenuToggle = {},
                    onToggleFavorite = {
                        currentImage?.let {
                            if (it is ImageEntity) viewModel.toggleFavorite(it.uri)
                        }
                    },
                    onSetReadingMode = { newScrollMode, isManga ->
                        viewModel.setReaderScrollMode(newScrollMode)
                        viewModel.setMangaMode(isManga)
                    }
                )
            }
        }

        // --- Live Scrubbing Preview ---
        AnimatedVisibility(
            visible = showUI && sliderDragging,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 0.8f),
            modifier = Modifier
                .align(if (isLandscape) Alignment.CenterStart else Alignment.BottomCenter)
                .windowInsetsPadding(
                    if (isLandscape) {
                        WindowInsets.displayCutout.only(WindowInsetsSides.Start)
                    } else {
                        WindowInsets(0, 0, 0, 0)
                    }
                )
                .padding(
                    start = if (isLandscape) 24.dp else 0.dp,
                    bottom = if (isLandscape) 0.dp else 180.dp
                )
        ) {
            val scrubPage = sliderDragValue.toInt().coerceIn(0, pageCount - 1)

            // For flat view, load preview on-demand
            if (isFlatView && !flatImageCache.containsKey(scrubPage)) {
                LaunchedEffect(scrubPage) {
                    delay(50) // small debounce
                    flatImageCache[scrubPage] = viewModel.getFlatImageAt(scrubPage, folderId)
                }
            }

            val previewImage = if (isFlatView) {
                flatImageCache[scrubPage]
            } else {
                chapterImages.getOrNull(scrubPage)
            }

            val model = when (previewImage) {
                is ImageEntity -> previewImage.uri
                else -> null
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
                ),
                modifier = Modifier
                    .width(160.dp)
                    .height(220.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (model != null) {
                        AsyncImage(
                            model = ImageRequest.Builder(LocalContext.current)
                                .data(model)
                                .size(300, 400) // Small preview size to prevent OOM
                                .precision(Precision.INEXACT)
                                .bitmapConfig(Bitmap.Config.RGB_565)
                                .crossfade(true)
                                .build(),
                            contentDescription = "Scrub Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(36.dp)
                                .align(Alignment.Center),
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 3.dp
                        )
                    }

                    // Page indicator badge
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = "${scrubPage + 1} / $pageCount",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        // --- Bottom Floating Controls ---
        AnimatedVisibility(
            visible = showUI,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    bottom = if (isLandscape) 8.dp else 32.dp,
                    start = 16.dp,
                    end = 16.dp
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures { _, dragAmount ->
                        if (dragAmount < -10f) {
                            showBottomOptions = true
                        } else if (dragAmount > 10f) {
                            showBottomOptions = false
                        }
                    }
                }
        ) {
            ReaderBottomBar(
                pageCount = pageCount,
                currentPage = currentPage,
                sliderDragging = sliderDragging,
                sliderDragValue = sliderDragValue,
                showBottomOptions = showBottomOptions,
                readingMode = readingMode,
                readerScrollMode = readerScrollMode,
                mangaMode = mangaMode,
                volumeKeysNavigation = volumeKeysNavigation,
                isLandscape = isLandscape,
                onRotate = {
                    val currentRot = rotationStates[currentPage] ?: 0f
                    rotationStates[currentPage] = currentRot + 90f
                },
                onChangeReadingMode = {
                    readingMode = when (readingMode) {
                        "fit" -> "fill"
                        "fill" -> "original"
                        else -> "fit"
                    }
                },
                onShare = {
                    currentImage?.let { image ->
                        try {
                            val path = when (image) {
                                is ImageEntity -> image.path
                                else -> return@let
                            }
                            val file = File(path)
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                            val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "image/*"
                                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(android.content.Intent.createChooser(shareIntent, "Share"))
                        } catch (e: Exception) {
                            Toast.makeText(context, "Error sharing", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onToggleScrollMode = {
                    val newMode = if (readerScrollMode == "webtoon") "pager" else "webtoon"
                    viewModel.setReaderScrollMode(newMode)
                },
                onToggleMangaMode = {
                    viewModel.setMangaMode(!mangaMode)
                },
                onToggleVolumeNav = {
                    viewModel.setVolumeKeysNavigation(!volumeKeysNavigation)
                },
                onToggleBottomOptions = {
                    showBottomOptions = !showBottomOptions
                },
                onSliderValueChange = { target ->
                    sliderDragging = true
                    sliderDragValue = target
                    val targetInt = target.roundToInt().coerceIn(0, pageCount - 1)
                    val activePage = if (readerScrollMode == "webtoon") webtoonCurrentPage else pagerState.currentPage
                    if (targetInt != activePage) {
                        scope.launch {
                            if (readerScrollMode == "webtoon") {
                                webtoonListState.scrollToItem(targetInt)
                            } else {
                                pagerState.scrollToPage(targetInt)
                            }
                        }
                    }
                },
                onSliderValueFinished = { target ->
                    sliderDragging = false
                    val targetInt = target.roundToInt().coerceIn(0, pageCount - 1)
                    scope.launch {
                        if (readerScrollMode == "webtoon") {
                            webtoonListState.scrollToItem(targetInt)
                        } else {
                            pagerState.scrollToPage(targetInt)
                        }
                    }
                }
            )
        }

        // --- Right-Side Vertical Slider (Landscape) ---
        AnimatedVisibility(
            visible = showUI && isLandscape && pageCount > 1,
            enter = fadeIn() + slideInHorizontally { it },
            exit = fadeOut() + slideOutHorizontally { it },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.End))
                .navigationBarsPadding()
                .padding(end = 14.dp)
        ) {
            VerticalReaderSlider(
                pageCount = pageCount,
                currentPage = currentPage,
                sliderDragging = sliderDragging,
                sliderDragValue = sliderDragValue,
                onSliderValueChange = { target ->
                    sliderDragging = true
                    sliderDragValue = target
                    val targetInt = target.roundToInt().coerceIn(0, pageCount - 1)
                    val activePage = if (readerScrollMode == "webtoon") webtoonCurrentPage else pagerState.currentPage
                    if (targetInt != activePage) {
                        scope.launch {
                            if (readerScrollMode == "webtoon") {
                                webtoonListState.scrollToItem(targetInt)
                            } else {
                                pagerState.scrollToPage(targetInt)
                            }
                        }
                    }
                },
                onSliderValueFinished = { target ->
                    sliderDragging = false
                    val targetInt = target.roundToInt().coerceIn(0, pageCount - 1)
                    scope.launch {
                        if (readerScrollMode == "webtoon") {
                            webtoonListState.scrollToItem(targetInt)
                        } else {
                            pagerState.scrollToPage(targetInt)
                        }
                    }
                }
            )
        }
    }
}