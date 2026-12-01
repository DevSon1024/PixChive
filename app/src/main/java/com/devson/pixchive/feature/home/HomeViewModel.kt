package com.devson.pixchive.feature.home

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asFlow
import androidx.lifecycle.viewModelScope
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.devson.pixchive.PixChiveApplication
import com.devson.pixchive.core.data.ComicFolder
import com.devson.pixchive.core.data.FolderWithCover
import com.devson.pixchive.core.data.PreferencesManager
import com.devson.pixchive.core.data.local.HistoryEntity
import com.devson.pixchive.core.data.local.ImageEntity
import com.devson.pixchive.core.utils.FolderScanner
import com.devson.pixchive.core.workers.FolderSyncWorker
import com.devson.pixchive.core.workers.FolderValidationWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.TimeUnit

@Immutable
data class FolderImportProgress(
    val folderName: String,
    val scannedImages: Int = 0,
    val scannedFolders: Int = 0,
    val isPreparing: Boolean = true,
    val isFinalizing: Boolean = false,
    val statusText: String? = null
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        private val scanMutex = Mutex()
        private val _sharedImportProgress = MutableStateFlow<FolderImportProgress?>(null)
        @Volatile
        private var lastHandledShowHidden: Boolean? = null
    }

    private val preferencesManager = PreferencesManager(application)
    private val app = getApplication<PixChiveApplication>()
    private val imageDao = app.database.imageDao()
    private val historyDao = app.database.historyDao()
    private val favoriteDao = app.database.favoriteDao()

    /** Last 10 chapters the user has read, ordered by last accessed. */
    val recentHistory: StateFlow<List<HistoryEntity>> = historyDao.getRecentHistory()
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Total count of favorited images. */
    val favoriteCount: StateFlow<Int> = favoriteDao.getAllFavoriteUrisFlow()
        .map { it.size }
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _layoutMode = MutableStateFlow("list")
    val layoutMode: StateFlow<String> = _layoutMode.asStateFlow()

    private val _gridColumns = MutableStateFlow(2)
    val gridColumns: StateFlow<Int> = _gridColumns.asStateFlow()

    private val _sortOption = MutableStateFlow("date_newest")
    val sortOption: StateFlow<String> = _sortOption.asStateFlow()

    val coverAspectRatio: StateFlow<Float> = preferencesManager.coverAspectRatioFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0.7f)

    val showUnreadBadges: StateFlow<Boolean> = preferencesManager.showUnreadBadgesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val showProgressBars: StateFlow<Boolean> = preferencesManager.showProgressBarsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val folders: StateFlow<List<FolderWithCover>> = combine(
        preferencesManager.foldersFlow,
        imageDao.getAllFolderCoversFlow(),
        imageDao.getAllFolderStatsFlow(),
        historyDao.getRecentHistory(),
        _sortOption
    ) { folderList, covers, statsList, history, sortOption ->
        val coverMap = covers.associate { it.folderId to it.coverUri }
        val statsMap = statsList.associateBy { it.folderId }
        val historyMap = history.groupBy { it.folderId }
        val withCovers = folderList.map { folder ->
            val folderStats = statsMap[folder.id]
            val updatedFolder = if (folderStats != null) {
                folder.copy(
                    chapterCount = folderStats.chapterCount,
                    imageCount = folderStats.imageCount
                )
            } else {
                folder
            }
            val folderHistory = historyMap[folder.id]?.firstOrNull()
            val progress = if (folderHistory != null && folderHistory.totalPages > 0) {
                (folderHistory.currentPage + 1f) / folderHistory.totalPages.toFloat()
            } else 0f
            FolderWithCover(
                folder = updatedFolder,
                coverUri = coverMap[folder.id],
                readProgress = progress
            )
        }
        sortFolders(withCovers, sortOption)
    }.flowOn(Dispatchers.Default)
     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    val importProgress: StateFlow<FolderImportProgress?> = _sharedImportProgress.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    val isSyncing: StateFlow<Boolean> = WorkManager.getInstance(application)
        .getWorkInfosByTagLiveData(FolderSyncWorker::class.java.name)
        .asFlow()
        .map { workInfos ->
            workInfos.any { it.state == WorkInfo.State.RUNNING || it.state == WorkInfo.State.ENQUEUED }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    val galleryViewMode: StateFlow<String> = preferencesManager.galleryViewModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "albums")

    init {
        loadPreferences()
        observeShowHiddenChanges()
    }

    private fun observeShowHiddenChanges() {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesManager.showHiddenFilesFlow.collect { showHidden ->
                val previous = lastHandledShowHidden
                lastHandledShowHidden = showHidden
                if (previous != null && previous != showHidden) {
                    rescanFoldersForHiddenSetting(showHidden)
                }
            }
        }
    }

    private suspend fun rescanFoldersForHiddenSetting(showHidden: Boolean) {
        scanMutex.withLock {
            val currentFolders = preferencesManager.foldersFlow.first()
            if (currentFolders.isEmpty()) return

            _isLoading.value = true
            val actionLabel = if (showHidden) {
                "Adding hidden files and chapters..."
            } else {
                "Removing hidden files and chapters..."
            }

            try {
                val updatedFolders = mutableListOf<ComicFolder>()
                for (folder in currentFolders) {
                    _sharedImportProgress.value = FolderImportProgress(
                        folderName = folder.displayName,
                        isPreparing = true,
                        statusText = actionLabel
                    )
                    FolderScanner.scanAndInsert(
                        context = getApplication(),
                        folderUri = Uri.parse(folder.uri),
                        folderId = folder.id,
                        imageDao = imageDao,
                        showHidden = showHidden,
                        lastScanTime = 0L,
                        onProgress = { images, scannedFolders ->
                            _sharedImportProgress.value = FolderImportProgress(
                                folderName = folder.displayName,
                                scannedImages = images,
                                scannedFolders = scannedFolders,
                                isPreparing = false,
                                statusText = actionLabel
                            )
                        }
                    )
                    val chapterCount = imageDao.getChapterCount(folder.id)
                    val imageCount = imageDao.getImageCount(folder.id)
                    updatedFolders.add(folder.copy(chapterCount = chapterCount, imageCount = imageCount))
                }
                preferencesManager.saveFolders(updatedFolders)
            } catch (e: Exception) {
                _errorMessage.value = "Failed to refresh folders: ${e.message}"
            } finally {
                _sharedImportProgress.value = null
                _isLoading.value = false
            }
        }
    }

    private fun loadPreferences() {
        viewModelScope.launch {
            _layoutMode.value = preferencesManager.homeLayoutModeFlow.first()
            _sortOption.value = preferencesManager.homeSortOptionFlow.first()
            _gridColumns.value = preferencesManager.homeGridColumnsFlow.first()

            validateFolders()
        }
    }

    private fun sortFolders(folders: List<FolderWithCover>, option: String): List<FolderWithCover> {
        return when (option) {
            "name_asc" -> folders.sortedBy { it.displayName.lowercase() }
            "name_desc" -> folders.sortedByDescending { it.displayName.lowercase() }
            "date_newest" -> folders.sortedByDescending { it.folder.dateAdded }
            "date_oldest" -> folders.sortedBy { it.folder.dateAdded }
            else -> folders.sortedByDescending { it.folder.dateAdded }
        }
    }

    private fun validateFolders() {
        val workManager = WorkManager.getInstance(getApplication())
        // Defer folder validation briefly so it does not compete with cold-start UI rendering
        val workRequest = OneTimeWorkRequestBuilder<FolderValidationWorker>()
            .setInitialDelay(5, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(
            "validate_folders",
            androidx.work.ExistingWorkPolicy.KEEP,
            workRequest
        )
    }

    fun refreshFolders() {
        viewModelScope.launch {
            if (_isRefreshing.value) return@launch
            _isRefreshing.value = true

            validateFolders()
            val currentFolders = preferencesManager.foldersFlow.first()
            val workManager = WorkManager.getInstance(getApplication())

            currentFolders.forEach { folder ->
                val showHidden = preferencesManager.showHiddenFilesFlow.first()
                val workRequest = OneTimeWorkRequestBuilder<FolderSyncWorker>()
                    .setInputData(
                        workDataOf(
                            FolderSyncWorker.KEY_FOLDER_ID to folder.id,
                            FolderSyncWorker.KEY_FOLDER_URI to folder.uri,
                            FolderSyncWorker.KEY_SHOW_HIDDEN to showHidden
                        )
                    )
                    .build()

                workManager.enqueueUniqueWork(
                    "sync_folder_${folder.id}",
                    androidx.work.ExistingWorkPolicy.REPLACE,
                    workRequest
                )
            }

            kotlinx.coroutines.delay(800)
            _isRefreshing.value = false
        }
    }

    fun getLatestImageFlow(folderId: String): Flow<ImageEntity?> {
        return imageDao.getLatestImageFlow(folderId)
    }

    fun addFolder(uri: Uri, name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scanMutex.withLock {
                _isLoading.value = true
                _errorMessage.value = null
                _sharedImportProgress.value = FolderImportProgress(folderName = name, isPreparing = true)

                try {
                    val folderId = UUID.randomUUID().toString()
                    val showHidden = preferencesManager.showHiddenFilesFlow.first()

                    FolderScanner.scanAndInsert(
                        context = getApplication(),
                        folderUri = uri,
                        folderId = folderId,
                        imageDao = imageDao,
                        showHidden = showHidden,
                        onProgress = { images, folders ->
                            _sharedImportProgress.value = FolderImportProgress(
                                folderName = name,
                                scannedImages = images,
                                scannedFolders = folders,
                                isPreparing = false
                            )
                        }
                    )

                    _sharedImportProgress.value = (_sharedImportProgress.value ?: FolderImportProgress(folderName = name))
                        .copy(isPreparing = false, isFinalizing = true)

                    val chapterCount = imageDao.getChapterCount(folderId)
                    val imageCount = imageDao.getImageCount(folderId)

                    val newFolder = ComicFolder(
                        id = folderId,
                        name = name,
                        uri = uri.toString(),
                        path = uri.path ?: "",
                        chapterCount = chapterCount,
                        imageCount = imageCount,
                        dateAdded = System.currentTimeMillis()
                    )

                    val currentFolders = preferencesManager.foldersFlow.first()
                    val updatedFolders = currentFolders + newFolder
                    preferencesManager.saveFolders(updatedFolders)

                } catch (e: Exception) {
                    _errorMessage.value = "Failed to add folder: ${e.message}"
                } finally {
                    _sharedImportProgress.value = null
                    _isLoading.value = false
                }
            }
        }
    }

    fun removeFolder(folderId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            imageDao.deleteFolderContent(folderId)
            historyDao.deleteHistoryForFolder(folderId)

            val currentFolders = preferencesManager.foldersFlow.first()
            val updatedFolders = currentFolders.filter { it.id != folderId }
            preferencesManager.saveFolders(updatedFolders)
        }
    }

    fun removeHistoryItem(folderId: String, chapterPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.deleteHistory(folderId, chapterPath)
        }
    }

    fun setLayoutMode(mode: String) {
        viewModelScope.launch {
            _layoutMode.value = mode
            preferencesManager.saveHomeLayoutMode(mode)
        }
    }

    fun setSortOption(option: String) {
        viewModelScope.launch {
            _sortOption.value = option
            preferencesManager.saveHomeSortOption(option)
        }
    }

    fun setGridColumns(columns: Int) {
        viewModelScope.launch {
            _gridColumns.value = columns
            preferencesManager.saveHomeGridColumns(columns)
        }
    }

    fun setCoverAspectRatio(ratio: Float) {
        viewModelScope.launch {
            preferencesManager.setCoverAspectRatio(ratio)
        }
    }

    fun setShowUnreadBadges(show: Boolean) {
        viewModelScope.launch {
            preferencesManager.setShowUnreadBadges(show)
        }
    }

    fun setShowProgressBars(show: Boolean) {
        viewModelScope.launch {
            preferencesManager.setShowProgressBars(show)
        }
    }

    fun clearError() {
        _errorMessage.value = null
    }
}