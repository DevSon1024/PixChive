package com.devson.pixchive.navigation

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.devson.pixchive.core.designsystem.component.CapsuleBottomBar
import com.devson.pixchive.core.designsystem.component.LocalBackdropContainerOffset
import com.devson.pixchive.core.designsystem.component.LocalBackdropGraphicsLayer
import com.devson.pixchive.core.designsystem.component.LocalLiquidGlassEnabled
import com.devson.pixchive.core.designsystem.component.NavTabItem
import com.devson.pixchive.feature.gallery.viewmodel.AllImagesViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ImageListViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageViewerViewModel

/**
 * Root App Shell for PixChive with responsive Scaffold and floating 4-tab capsule navigation.
 */
@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun PixChiveApp(
    navController: NavHostController = rememberNavController()
) {
    val context = LocalContext.current
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val destination = navBackStackEntry?.destination

    val allImagesViewModel: AllImagesViewModel = viewModel()
    val imageListViewModel: ImageListViewModel = viewModel()
    val externalViewerViewModel: ExternalImageViewerViewModel = viewModel()

    val isExternalLaunch = remember {
        externalViewerViewModel.uiState.value !is com.devson.pixchive.feature.gallery.viewmodel.ExternalViewerUiState.Idle
    }
    val initialStartDestination: PixChiveDestination = remember(isExternalLaunch) {
        if (isExternalLaunch) {
            GalleryImageViewerDestination(bucketId = "external", initialIndex = 0)
        } else {
            HomeDestination
        }
    }

    LaunchedEffect(Unit) {
        externalViewerViewModel.navigationEvent.collect { initialIndex ->
            if (navController.currentDestination?.hasRoute<GalleryImageViewerDestination>() != true) {
                navController.navigate(GalleryImageViewerDestination(bucketId = "external", initialIndex = initialIndex)) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        inclusive = true
                    }
                    launchSingleTop = true
                }
            }
        }
    }

    val allImagesSelection by allImagesViewModel.selectedIds.collectAsState()
    val imageListSelection by imageListViewModel.selectedIds.collectAsState()

    val isSelectionActive = allImagesSelection.isNotEmpty() || imageListSelection.isNotEmpty()

    // Top-Level 4 Tabs definition
    val tabItems = remember {
        listOf(
            NavTabItem("Home", Icons.Filled.Home, Icons.Outlined.Home),
            NavTabItem("Gallery", Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
            NavTabItem("Library", Icons.Filled.CollectionsBookmark, Icons.Outlined.CollectionsBookmark),
            NavTabItem("Settings", Icons.Filled.Settings, Icons.Outlined.Settings)
        )
    }

    // Determine if current screen is a top-level screen using type-safe route matching
    val selectedTabIndex = when {
        destination?.hasRoute<HomeDestination>() == true -> 0
        destination?.hasRoute<GalleryDestination>() == true -> 1
        destination?.hasRoute<LibraryDestination>() == true -> 2
        destination?.hasRoute<SettingsDestination>() == true -> 3
        else -> -1
    }

    // Capsule bottom bar is visible on root tabs when not in selection mode
    val showBottomBar = selectedTabIndex != -1 && !isSelectionActive
    val isLiquidGlassEnabled = LocalLiquidGlassEnabled.current
    val shouldRecordBackdrop = isLiquidGlassEnabled && showBottomBar
    val backdropLayer = rememberGraphicsLayer()
    var containerOffsetInRoot by remember { mutableStateOf(Offset.Zero) }

    CompositionLocalProvider(
        LocalBackdropGraphicsLayer provides if (shouldRecordBackdrop) backdropLayer else null,
        LocalBackdropContainerOffset provides containerOffsetInRoot
    ) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                AnimatedVisibility(
                    visible = showBottomBar,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        CapsuleBottomBar(
                            items = tabItems,
                            selectedTabIndex = if (selectedTabIndex >= 0) selectedTabIndex else 0,
                            onTabSelected = { index ->
                                val targetDestination: PixChiveDestination = when (index) {
                                    0 -> HomeDestination
                                    1 -> GalleryDestination
                                    2 -> LibraryDestination
                                    3 -> SettingsDestination
                                    else -> HomeDestination
                                }

                                if (selectedTabIndex != index) {
                                    if (targetDestination == HomeDestination) {
                                        navController.popBackStack(
                                            navController.graph.findStartDestination().id,
                                            inclusive = false
                                        )
                                    } else {
                                        navController.navigate(targetDestination) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = false
                                            }
                                            launchSingleTop = true
                                            restoreState = false
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        ) { _ ->
            // Record backdrop layer behind the floating Liquid Glass capsule bar
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { coords ->
                        containerOffsetInRoot = coords.positionInRoot()
                    }
                    .then(
                        if (shouldRecordBackdrop) {
                            Modifier.drawWithContent {
                                backdropLayer.record {
                                    this@drawWithContent.drawContent()
                                }
                                drawLayer(backdropLayer)
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                NavGraph(
                    navController = navController,
                    startDestination = initialStartDestination,
                    allImagesViewModel = allImagesViewModel,
                    imageListViewModel = imageListViewModel,
                    externalImageViewerViewModel = externalViewerViewModel,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
