package com.devson.pixchive.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.toRoute
import com.devson.pixchive.feature.settings.ui.AboutScreen
import com.devson.pixchive.feature.settings.ui.PrivacyPolicyScreen
import com.devson.pixchive.feature.reader.ui.ChapterViewScreen
import com.devson.pixchive.feature.reader.ui.FolderViewScreen
import com.devson.pixchive.feature.home.HomeScreen
import com.devson.pixchive.feature.settings.ui.SettingsScreen
import com.devson.pixchive.feature.settings.ui.CustomHomeSettingsScreen
import com.devson.pixchive.feature.reader.ui.FavoritesScreen
import com.devson.pixchive.feature.reader.ui.ReaderScreen
import com.devson.pixchive.feature.settings.ui.DeveloperOptionsScreen
import com.devson.pixchive.feature.settings.ui.LogsScreen
import com.devson.pixchive.feature.settings.ui.AppearanceSettingsScreen
import com.devson.pixchive.feature.reader.viewmodel.FolderViewModel
import com.devson.pixchive.feature.gallery.ui.ImageViewScreen
import com.devson.pixchive.feature.gallery.ui.ImageFolderScreen
import com.devson.pixchive.feature.settings.ui.RecycleBinScreen
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier

import com.devson.pixchive.feature.gallery.viewmodel.AllImagesViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ImageListViewModel
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageViewerViewModel
import com.devson.pixchive.feature.gallery.ui.ExternalImageViewerScreen

private fun topLevelTabIndex(destination: NavDestination): Int = when {
    destination.hasRoute<HomeDestination>() -> 0
    destination.hasRoute<GalleryDestination>() -> 1
    destination.hasRoute<LibraryDestination>() -> 2
    destination.hasRoute<SettingsDestination>() -> 3
    else -> -1
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun NavGraph(
    navController: NavHostController,
    startDestination: Any = HomeDestination,
    allImagesViewModel: AllImagesViewModel = viewModel(),
    imageListViewModel: ImageListViewModel = viewModel(),
    externalImageViewerViewModel: ExternalImageViewerViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val safeNavigateBack: () -> Unit = {
        if (navController.previousBackStackEntry != null) {
            navController.popBackStack()
        }
    }
    SharedTransitionLayout(modifier = modifier) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.fillMaxSize(),
            enterTransition = {
                val initialTab = topLevelTabIndex(initialState.destination)
                val targetTab = topLevelTabIndex(targetState.destination)
                if (initialTab != -1 && targetTab != -1 && initialTab != targetTab) {
                    val direction = if (targetTab > initialTab) {
                        AnimatedContentTransitionScope.SlideDirection.Left
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.Right
                    }
                    slideIntoContainer(
                        towards = direction,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        initialOffset = { fullWidth -> fullWidth / 5 }
                    ) + fadeIn(animationSpec = tween(220))
                } else {
                    slideIntoContainer(
                        AnimatedContentTransitionScope.SlideDirection.Left,
                        animationSpec = tween(300)
                    )
                }
            },
            exitTransition = {
                val initialTab = topLevelTabIndex(initialState.destination)
                val targetTab = topLevelTabIndex(targetState.destination)
                if (initialTab != -1 && targetTab != -1 && initialTab != targetTab) {
                    val direction = if (targetTab > initialTab) {
                        AnimatedContentTransitionScope.SlideDirection.Left
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.Right
                    }
                    slideOutOfContainer(
                        towards = direction,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        targetOffset = { fullWidth -> fullWidth / 5 }
                    ) + fadeOut(animationSpec = tween(180))
                } else {
                    slideOutOfContainer(
                        AnimatedContentTransitionScope.SlideDirection.Left,
                        animationSpec = tween(300)
                    )
                }
            },
            popEnterTransition = {
                val initialTab = topLevelTabIndex(initialState.destination)
                val targetTab = topLevelTabIndex(targetState.destination)
                if (initialTab != -1 && targetTab != -1 && initialTab != targetTab) {
                    val direction = if (targetTab > initialTab) {
                        AnimatedContentTransitionScope.SlideDirection.Left
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.Right
                    }
                    slideIntoContainer(
                        towards = direction,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        initialOffset = { fullWidth -> fullWidth / 5 }
                    ) + fadeIn(animationSpec = tween(220))
                } else {
                    slideIntoContainer(
                        AnimatedContentTransitionScope.SlideDirection.Right,
                        animationSpec = tween(300)
                    )
                }
            },
            popExitTransition = {
                val initialTab = topLevelTabIndex(initialState.destination)
                val targetTab = topLevelTabIndex(targetState.destination)
                if (initialTab != -1 && targetTab != -1 && initialTab != targetTab) {
                    val direction = if (targetTab > initialTab) {
                        AnimatedContentTransitionScope.SlideDirection.Left
                    } else {
                        AnimatedContentTransitionScope.SlideDirection.Right
                    }
                    slideOutOfContainer(
                        towards = direction,
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        targetOffset = { fullWidth -> fullWidth / 5 }
                    ) + fadeOut(animationSpec = tween(180))
                } else {
                    slideOutOfContainer(
                        AnimatedContentTransitionScope.SlideDirection.Right,
                        animationSpec = tween(300)
                    )
                }
            }
        ) {
            composable<HomeDestination> {
                HomeScreen(
                    onFolderClick = { folderId ->
                        navController.navigate(FolderViewDestination(folderId))
                    },
                    onSettingsClick = {
                        navController.navigate(SettingsDestination)
                    },
                    onFavoritesClick = {
                        navController.navigate(FavoritesDestination)
                    },
                    onResumeChapter = { folderId, chapterPath, initialPage ->
                        navController.navigate(
                            ImageViewerDestination(
                                folderId,
                                chapterPath,
                                initialPage
                            )
                        )
                    },
                    onBrowseGalleryClick = { _ ->
                        navController.navigate(GalleryDestination)
                    },
                    onNavigateToLibrary = {
                        navController.navigate(LibraryDestination)
                    }
                )
            }

            composable<LibraryDestination> {
                com.devson.pixchive.feature.reader.ui.LibraryScreen(
                    onFolderClick = { folderId ->
                        navController.navigate(FolderViewDestination(folderId))
                    },
                    onSettingsClick = {
                        navController.navigate(SettingsDestination)
                    },
                    onFavoritesClick = {
                        navController.navigate(FavoritesDestination)
                    },
                    onResumeChapter = { folderId, chapterPath, initialPage ->
                        navController.navigate(
                            ImageViewerDestination(
                                folderId,
                                chapterPath,
                                initialPage
                            )
                        )
                    }
                )
            }

            composable<GalleryDestination> {
                com.devson.pixchive.feature.gallery.ui.GalleryMainScreen(
                    onNavigateBack = safeNavigateBack,
                    onSettingsClick = { navController.navigate(SettingsDestination) },
                    onFolderClick = { bucketId ->
                        navController.navigate(ImageFolderDestination(bucketId))
                    },
                    onImageClick = { bucketId, index ->
                        navController.navigate(GalleryImageViewerDestination(bucketId, index))
                    },
                    onSearch = { query ->
                        navController.navigate(SearchResultsDestination(query))
                    },
                    allImagesViewModel = allImagesViewModel,
                    imageListViewModel = imageListViewModel
                )
            }

            composable<SearchResultsDestination> { backStackEntry ->
                val destination: SearchResultsDestination = backStackEntry.toRoute()
                com.devson.pixchive.feature.gallery.ui.SearchResultsScreen(
                    query = destination.query,
                    onBack = safeNavigateBack,
                    onImageClick = { index, _ ->
                        navController.navigate(GalleryImageViewerDestination("search:${destination.query}", index))
                    }
                )
            }

            composable<RecycleBinDestination> {
                RecycleBinScreen(onBack = safeNavigateBack)
            }

            composable<ImageFolderDestination> { backStackEntry ->
                val destination: ImageFolderDestination = backStackEntry.toRoute()
                ImageFolderScreen(
                    bucketId = destination.bucketId,
                    onNavigateBack = safeNavigateBack,
                    onImageClick = { index ->
                        navController.navigate(GalleryImageViewerDestination(destination.bucketId, index))
                    },
                    onSettingsClick = { navController.navigate(SettingsDestination) },
                    onSearch = { query ->
                        navController.navigate(SearchResultsDestination(query))
                    }
                )
            }

            composable<GalleryImageViewerDestination> { backStackEntry ->
                val destination: GalleryImageViewerDestination = backStackEntry.toRoute()
                ImageViewScreen(
                    bucketId = destination.bucketId,
                    initialIndex = destination.initialIndex,
                    onNavigateBack = safeNavigateBack
                )
            }

            composable<ExternalImageViewerDestination> { backStackEntry ->
                val destination: ExternalImageViewerDestination = backStackEntry.toRoute()
                val context = androidx.compose.ui.platform.LocalContext.current
                val activity = context as? androidx.activity.ComponentActivity
                ExternalImageViewerScreen(
                    initialIndex = destination.initialIndex,
                    onNavigateBack = {
                        if (navController.previousBackStackEntry != null) {
                            navController.popBackStack()
                        } else {
                            activity?.finish()
                        }
                    },
                    viewModel = externalImageViewerViewModel
                )
            }

            composable<SettingsDestination> {
                SettingsScreen(
                    onNavigateBack = safeNavigateBack,
                    onNavigateToAbout = { navController.navigate(AboutDestination) },
                    onNavigateToPrivacyPolicy = { navController.navigate(PrivacyPolicyDestination) },
                    onNavigateToDeveloperOptions = { navController.navigate(DeveloperOptionsDestination) },
                    onNavigateToAppearance = { navController.navigate(AppearanceSettingsDestination) },
                    onNavigateToCustomHome = { navController.navigate(CustomHomeSettingsDestination) },
                    onNavigateToRecycleBin = { navController.navigate(RecycleBinDestination) }
                )
            }

            composable<CustomHomeSettingsDestination> {
                CustomHomeSettingsScreen(
                    onNavigateBack = safeNavigateBack
                )
            }

            composable<AppearanceSettingsDestination> {
                AppearanceSettingsScreen(
                    onNavigateBack = safeNavigateBack
                )
            }

            composable<DeveloperOptionsDestination> {
                DeveloperOptionsScreen(
                    onNavigateBack = safeNavigateBack,
                    onNavigateToLogs = { navController.navigate(LogsDestination) }
                )
            }

            composable<LogsDestination> {
                LogsScreen(onNavigateBack = safeNavigateBack)
            }

            composable<AboutDestination> {
                AboutScreen(
                    onNavigateBack = safeNavigateBack
                )
            }

            composable<PrivacyPolicyDestination> {
                PrivacyPolicyScreen(
                    onNavigateBack = safeNavigateBack
                )
            }

            navigation<ComicFlow>(
                startDestination = FolderViewDestination(folderId = "")
            ) {
                composable<FolderViewDestination> { backStackEntry ->
                    val destination: FolderViewDestination = backStackEntry.toRoute()
                    val parentEntry = remember(backStackEntry) {
                        navController.getBackStackEntry<ComicFlow>()
                    }
                    val folderViewModel: FolderViewModel = viewModel(parentEntry)
                    FolderViewScreen(
                        folderId = destination.folderId,
                        onNavigateBack = safeNavigateBack,
                        onChapterClick = { chapterPath ->
                            navController.navigate(
                                ChapterViewDestination(destination.folderId, chapterPath)
                            )
                        },
                        onImageClick = { imageIndex ->
                            navController.navigate(
                                ImageViewerDestination(destination.folderId, "flat_view", imageIndex)
                            )
                        },
                        viewModel = folderViewModel
                    )
                }

                composable<ChapterViewDestination> { backStackEntry ->
                    val destination: ChapterViewDestination = backStackEntry.toRoute()
                    val parentEntry = remember(backStackEntry) {
                        navController.getBackStackEntry<ComicFlow>()
                    }
                    val folderViewModel: FolderViewModel = viewModel(parentEntry)
                    ChapterViewScreen(
                        folderId = destination.folderId,
                        chapterPath = destination.chapterPath,
                        onNavigateBack = safeNavigateBack,
                        onImageClick = { imageIndex ->
                            navController.navigate(
                                ImageViewerDestination(destination.folderId, destination.chapterPath, imageIndex)
                            )
                        },
                        viewModel = folderViewModel
                    )
                }

                composable<ImageViewerDestination> { backStackEntry ->
                    val destination: ImageViewerDestination = backStackEntry.toRoute()
                    val parentEntry = remember(backStackEntry) {
                        navController.getBackStackEntry<ComicFlow>()
                    }
                    val folderViewModel: FolderViewModel = viewModel(parentEntry)
                    ReaderScreen(
                        folderId = destination.folderId,
                        chapterPath = destination.chapterPath,
                        initialIndex = destination.imageIndex,
                        onNavigateBack = safeNavigateBack,
                        viewModel = folderViewModel
                    )
                }

                composable<FavoritesDestination> { backStackEntry ->
                    val parentEntry = remember(backStackEntry) {
                        navController.getBackStackEntry<ComicFlow>()
                    }
                    val folderViewModel: FolderViewModel = viewModel(parentEntry)
                    FavoritesScreen(
                        onNavigateBack = safeNavigateBack,
                        onImageClick = { index ->
                            navController.navigate(
                                ImageViewerDestination("favorites", "favorites_view", index)
                            )
                        },
                        viewModel = folderViewModel
                    )
                }
            }
        }
    }
}