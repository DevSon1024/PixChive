package com.devson.pixchive.feature.gallery.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.devson.pixchive.core.data.MediaStoreRepository
import com.devson.pixchive.core.data.PreferencesManager
import com.devson.pixchive.core.data.models.GalleryImage
import com.devson.pixchive.core.utils.ImageMimeTypeResolver
import com.devson.pixchive.core.utils.ImageMimeTypeResolver.ValidationResult
import com.devson.pixchive.core.utils.PermissionHelper
import com.devson.pixchive.core.utils.ViewerImagePipeline
import com.devson.pixchive.core.utils.ViewerPerformanceTracker
import com.devson.pixchive.feature.gallery.intent.ExternalImageIntentProcessor
import com.devson.pixchive.feature.gallery.model.ExternalImageSession
import com.devson.pixchive.feature.gallery.model.ExternalSessionSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Represents error types that can occur when processing or displaying external images.
 */
@Immutable
sealed interface ExternalImageError {
    @Immutable
    object NoUriProvided : ExternalImageError
    @Immutable
    data class PermissionDenied(val message: String = "Permission was not granted to access this image.") : ExternalImageError
    @Immutable
    data class FileNotFound(val message: String = "The image file could not be found or has been moved/deleted.") : ExternalImageError
    @Immutable
    data class NotAnImage(val detectedMimeType: String? = null) : ExternalImageError
    @Immutable
    data class UnsupportedFormat(val mimeType: String, val reason: String) : ExternalImageError
    @Immutable
    data class DecoderFailure(val message: String = "Failed to decode the image.") : ExternalImageError
}

/**
 * Resolved metadata for an external image item.
 */
@Immutable
data class ExternalImageItem(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val size: Long = 0L,
    val width: Int = 0,
    val height: Int = 0,
    val dateModified: Long = 0L,
    val error: ExternalImageError? = null
)

/**
 * Converts a GalleryImage from MediaStore into an ExternalImageItem for viewer display.
 */
fun GalleryImage.toExternalImageItem(): ExternalImageItem {
    val name = realPath.substringAfterLast('/').ifEmpty {
        uri.lastPathSegment ?: "Image $id"
    }
    return ExternalImageItem(
        id = "media_$id",
        uri = uri,
        displayName = name,
        mimeType = mimeType.ifEmpty { "image/*" },
        size = size,
        width = width,
        height = height,
        dateModified = dateModified,
        error = null
    )
}

/**
 * UI State for the External Image Viewer.
 */
@Stable
sealed interface ExternalViewerUiState {
    @Immutable
    object Idle : ExternalViewerUiState
    @Immutable
    object Loading : ExternalViewerUiState
    @Immutable
    data class Content(
        val session: ExternalImageSession,
        val initialIndex: Int = 0
    ) : ExternalViewerUiState {
        val items: List<ExternalImageItem> get() = session.items
    }
    @Immutable
    data class GlobalError(
        val error: ExternalImageError,
        val rawUri: Uri? = null
    ) : ExternalViewerUiState
}

/**
 * ViewModel responsible for managing incoming external image intents, creating external image
 * sessions, and discovering neighbouring images via MediaStore when authorized.
 */
class ExternalImageViewerViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : AndroidViewModel(application) {

    companion object {
        const val KEY_SAVED_PAGE = "external_viewer_saved_page"
        const val KEY_SAVED_URI = "external_viewer_saved_uri"
        const val KEY_SAVED_SIGNATURE = "external_viewer_saved_signature"
    }

    private val repository = MediaStoreRepository(application)
    private val preferencesManager = PreferencesManager(application)

    private val _uiState = MutableStateFlow<ExternalViewerUiState>(ExternalViewerUiState.Idle)
    val uiState: StateFlow<ExternalViewerUiState> = _uiState.asStateFlow()

    val favorites: StateFlow<Set<String>> = preferencesManager.favoritesFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, emptySet())

    val isBackgroundBlurEnabled: StateFlow<Boolean> = preferencesManager.isBackgroundBlurEnabledFlow
        .stateIn(viewModelScope, SharingStarted.Lazily, true)

    // Conflated navigation channel ensures navigation triggers once per intent
    private val _navigationChannel = Channel<Int>(Channel.CONFLATED)
    val navigationEvent = _navigationChannel.receiveAsFlow()

    // Tracks signature of last processed intent to prevent reprocessing on config changes
    private var lastProcessedSignature: String? = null

    fun getSavedPageIndex(): Int? = savedStateHandle[KEY_SAVED_PAGE]
    fun getSavedActiveUri(): String? = savedStateHandle[KEY_SAVED_URI]
    fun getSavedSignature(): String? = savedStateHandle[KEY_SAVED_SIGNATURE]

    fun toggleFavorite(uri: Uri) {
        viewModelScope.launch {
            preferencesManager.toggleFavorite(uri.toString())
        }
    }

    /**
     * Removes an image from the current viewer session when deleted.
     * Returns true if all items were deleted and the viewer should close.
     */
    fun onImageDeleted(deletedUri: Uri): Boolean {
        // Evict from Coil memory and disk caches
        ViewerImagePipeline.evictFromCache(getApplication(), deletedUri)

        val current = _uiState.value
        if (current is ExternalViewerUiState.Content) {
            val updatedItems = current.session.items.filter { it.uri != deletedUri }
            if (updatedItems.isEmpty()) {
                _uiState.value = ExternalViewerUiState.GlobalError(
                    ExternalImageError.FileNotFound("The image was deleted.")
                )
                return true
            } else {
                val newIndex = current.initialIndex.coerceAtMost(updatedItems.lastIndex)
                val updatedSession = current.session.copy(
                    uris = updatedItems.map { it.uri },
                    items = updatedItems,
                    currentUri = updatedItems[newIndex].uri
                )
                _uiState.value = ExternalViewerUiState.Content(
                    session = updatedSession,
                    initialIndex = newIndex
                )
                return false
            }
        }
        return true
    }

    override fun onCleared() {
        super.onCleared()
        ViewerPerformanceTracker.logMemorySnapshot("ExternalViewer:onCleared")
        lastProcessedSignature = null
    }

    /**
     * Handles an incoming image intent from onCreate or onNewIntent.
     */
    fun handleIntent(context: Context, intent: Intent) {
        ViewerPerformanceTracker.onIntentReceived()
        val processed = ExternalImageIntentProcessor.process(intent)
        if (!processed.isExplicitImageIntent) {
            return
        }

        val signature = "${processed.action}_${processed.uris.size}_${processed.uris.joinToString(";")}"
        if (signature == lastProcessedSignature && _uiState.value !is ExternalViewerUiState.Idle) {
            // Already processed this exact intent payload
            return
        }
        lastProcessedSignature = signature

        val savedSignature: String? = savedStateHandle[KEY_SAVED_SIGNATURE]
        val savedPage: Int? = savedStateHandle[KEY_SAVED_PAGE]
        val savedUriStr: String? = savedStateHandle[KEY_SAVED_URI]
        val isRestoringFromDeath = savedSignature == signature

        // Store active signature in savedStateHandle
        savedStateHandle[KEY_SAVED_SIGNATURE] = signature
        if (!isRestoringFromDeath) {
            savedStateHandle[KEY_SAVED_PAGE] = 0
            savedStateHandle[KEY_SAVED_URI] = processed.uris.firstOrNull()?.toString()
        }

        if (processed.uris.isEmpty()) {
            _uiState.value = ExternalViewerUiState.GlobalError(ExternalImageError.NoUriProvided)
            _navigationChannel.trySend(0)
            return
        }

        // Attempt taking persistable permissions if provided
        ExternalImageIntentProcessor.tryTakePersistableUriPermissions(
            context,
            processed.uris,
            processed.permissionFlags
        )

        viewModelScope.launch {
            _uiState.value = ExternalViewerUiState.Loading

            if (processed.uris.size == 1) {
                // Single image flow: render immediately, discover neighbouring images asynchronously
                val singleUri = processed.uris.first()
                val singleItem = withContext(Dispatchers.IO) {
                    resolveImageItem(context, singleUri, 0)
                }

                if (singleItem.error != null) {
                    _uiState.value = ExternalViewerUiState.GlobalError(singleItem.error, singleUri)
                    _navigationChannel.send(0)
                    return@launch
                }

                val singleSession = ExternalImageSession(
                    uris = listOf(singleItem.uri),
                    items = listOf(singleItem),
                    initialUri = singleItem.uri,
                    currentUri = singleItem.uri,
                    source = ExternalSessionSource.SINGLE_EXTERNAL_IMAGE,
                    mediaStoreId = null,
                    folderIdentity = null,
                    grantedUriPermissions = processed.permissionFlags,
                    isFolderNavigationAvailable = false
                )

                _uiState.value = ExternalViewerUiState.Content(singleSession, initialIndex = 0)
                _navigationChannel.send(0)

                // Launch folder discovery asynchronously off the main thread
                discoverNeighbouringImages(
                    context = context,
                    openedItem = singleItem,
                    permissionFlags = processed.permissionFlags,
                    isRestoringFromDeath = isRestoringFromDeath,
                    savedPage = savedPage,
                    savedUriStr = savedUriStr
                )
            } else {
                // Multi-selection flow: display received images in exact order without silently expanding
                val resolvedItems = withContext(Dispatchers.IO) {
                    processed.uris.mapIndexed { index, uri ->
                        resolveImageItem(context, uri, index)
                    }
                }

                val allFailed = resolvedItems.all { it.error != null }
                if (allFailed) {
                    val firstError = resolvedItems.first().error ?: ExternalImageError.NoUriProvided
                    _uiState.value = ExternalViewerUiState.GlobalError(firstError, resolvedItems.first().uri)
                    _navigationChannel.send(0)
                    return@launch
                }

                val initialMultiIndex = if (isRestoringFromDeath && savedPage != null) {
                    savedPage.coerceIn(0, (resolvedItems.size - 1).coerceAtLeast(0))
                } else {
                    0
                }
                val initialActiveUri = resolvedItems.getOrNull(initialMultiIndex)?.uri ?: resolvedItems.first().uri

                val multiSession = ExternalImageSession(
                    uris = resolvedItems.map { it.uri },
                    items = resolvedItems,
                    initialUri = resolvedItems.first().uri,
                    currentUri = initialActiveUri,
                    source = ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES,
                    mediaStoreId = null,
                    folderIdentity = null,
                    grantedUriPermissions = processed.permissionFlags,
                    isFolderNavigationAvailable = false
                )

                _uiState.value = ExternalViewerUiState.Content(multiSession, initialIndex = initialMultiIndex)
                _navigationChannel.send(initialMultiIndex)

                // Check if folder navigation can be made available for this multi-selection
                checkFolderAvailableForMulti(context, resolvedItems.first().uri)
            }
        }
    }

    /**
     * Discovers neighbouring images for a single opened image using reliable MediaStore metadata.
     * Runs off the main thread and updates session without altering the currently displayed image.
     */
    private fun discoverNeighbouringImages(
        context: Context,
        openedItem: ExternalImageItem,
        permissionFlags: Int,
        isRestoringFromDeath: Boolean = false,
        savedPage: Int? = null,
        savedUriStr: String? = null
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            // Check storage / media read permission before querying MediaStore
            if (!PermissionHelper.hasImageReadPermission(context)) {
                return@launch
            }

            val metadata = repository.resolveSharedUriToMediaStore(openedItem.uri) ?: return@launch
            val folderIdentity = repository.lookupFolderIdentity(metadata.bucketId, metadata.volumeName) ?: return@launch

            val sortPref = preferencesManager.gallerySortOptionFlow.first()
            val msSortOrder = when (sortPref) {
                "name_asc" -> "${MediaStore.Images.Media.DISPLAY_NAME} ASC"
                "name_desc" -> "${MediaStore.Images.Media.DISPLAY_NAME} DESC"
                "date_oldest" -> "${MediaStore.Images.Media.DATE_MODIFIED} ASC"
                "size_asc" -> "${MediaStore.Images.Media.SIZE} ASC"
                "size_desc" -> "${MediaStore.Images.Media.SIZE} DESC"
                else -> "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
            }

            val folderImages = repository.getFolderImagesStable(
                bucketId = metadata.bucketId,
                volumeName = metadata.volumeName,
                sortOrder = msSortOrder
            )
            if (folderImages.isEmpty()) return@launch

            val targetIndex = if (isRestoringFromDeath) {
                val restoredPos = MediaStoreRepository.findImagePosition(
                    images = folderImages,
                    targetUriString = savedUriStr
                )
                if (restoredPos != -1) {
                    restoredPos
                } else if (savedPage != null && savedPage in folderImages.indices) {
                    savedPage
                } else {
                    MediaStoreRepository.findImagePosition(
                        images = folderImages,
                        targetId = metadata.id,
                        targetUri = openedItem.uri,
                        targetDisplayName = openedItem.displayName,
                        targetSize = openedItem.size
                    )
                }
            } else {
                MediaStoreRepository.findImagePosition(
                    images = folderImages,
                    targetId = metadata.id,
                    targetUri = openedItem.uri,
                    targetDisplayName = openedItem.displayName,
                    targetSize = openedItem.size
                )
            }
            if (targetIndex < 0) return@launch

            val activeTargetItem = folderImages[targetIndex]

            // Convert folder images to ExternalImageItem list, preserving openedItem's decoded dimensions
            val folderItems = folderImages.mapIndexed { index, img ->
                if (img.id == metadata.id) {
                    openedItem.copy(
                        id = "media_${img.id}",
                        uri = img.uri
                    )
                } else {
                    img.toExternalImageItem()
                }
            }

            val updatedSession = ExternalImageSession(
                uris = folderItems.map { it.uri },
                items = folderItems,
                initialUri = openedItem.uri,
                currentUri = activeTargetItem.uri,
                source = ExternalSessionSource.FOLDER_BROWSING,
                mediaStoreId = metadata.id,
                folderIdentity = folderIdentity,
                grantedUriPermissions = permissionFlags,
                isFolderNavigationAvailable = true
            )

            _uiState.value = ExternalViewerUiState.Content(
                session = updatedSession,
                initialIndex = targetIndex
            )
        }
    }

    /**
     * Checks if parent-folder browsing can be made available for a multi-selection.
     */
    private fun checkFolderAvailableForMulti(context: Context, firstUri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            if (!PermissionHelper.hasImageReadPermission(context)) return@launch

            val metadata = repository.resolveSharedUriToMediaStore(firstUri) ?: return@launch
            val folderIdentity = repository.lookupFolderIdentity(metadata.bucketId, metadata.volumeName) ?: return@launch

            val current = _uiState.value
            if (current is ExternalViewerUiState.Content &&
                current.session.source == ExternalSessionSource.MULTIPLE_EXTERNAL_IMAGES
            ) {
                _uiState.value = current.copy(
                    session = current.session.copy(
                        mediaStoreId = metadata.id,
                        folderIdentity = folderIdentity,
                        isFolderNavigationAvailable = true
                    )
                )
            }
        }
    }

    /**
     * Explicit user action to transition from multi-selection to full parent-folder browsing.
     */
    fun enterFolderBrowsing() {
        val current = _uiState.value
        if (current is ExternalViewerUiState.Content && current.session.isFolderNavigationAvailable) {
            val folderIdentity = current.session.folderIdentity ?: return
            val activeUri = current.session.currentUri

            viewModelScope.launch(Dispatchers.IO) {
                val sortPref = preferencesManager.gallerySortOptionFlow.first()
                val msSortOrder = when (sortPref) {
                    "name_asc" -> "${MediaStore.Images.Media.DISPLAY_NAME} ASC"
                    "name_desc" -> "${MediaStore.Images.Media.DISPLAY_NAME} DESC"
                    "date_oldest" -> "${MediaStore.Images.Media.DATE_MODIFIED} ASC"
                    "size_asc" -> "${MediaStore.Images.Media.SIZE} ASC"
                    "size_desc" -> "${MediaStore.Images.Media.SIZE} DESC"
                    else -> "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
                }

                val folderImages = repository.getFolderImagesStable(
                    bucketId = folderIdentity.bucketId,
                    volumeName = folderIdentity.volumeName,
                    sortOrder = msSortOrder
                )
                if (folderImages.isNotEmpty()) {
                    val targetIndex = MediaStoreRepository.findImagePosition(
                        images = folderImages,
                        targetId = current.session.mediaStoreId,
                        targetUri = activeUri
                    ).coerceAtLeast(0)

                    val folderItems = folderImages.map { it.toExternalImageItem() }
                    val updatedSession = current.session.copy(
                        uris = folderItems.map { it.uri },
                        items = folderItems,
                        source = ExternalSessionSource.FOLDER_BROWSING,
                        initialUri = activeUri
                    )

                    _uiState.value = ExternalViewerUiState.Content(
                        session = updatedSession,
                        initialIndex = targetIndex
                    )
                }
            }
        }
    }

    /**
     * Updates currentUri when the user scrolls to a different image page.
     * Persists current page index and active URI in SavedStateHandle for process death restoration.
     */
    fun onPageChanged(pageIndex: Int) {
        val current = _uiState.value
        if (current is ExternalViewerUiState.Content) {
            val items = current.session.items
            if (pageIndex in items.indices) {
                val currentItem = items[pageIndex]
                if (current.session.currentUri != currentItem.uri) {
                    _uiState.value = current.copy(
                        session = current.session.copy(
                            currentUri = currentItem.uri
                        )
                    )
                }
                // Persist active position and URI in SavedStateHandle for process death restoration
                savedStateHandle[KEY_SAVED_PAGE] = pageIndex
                savedStateHandle[KEY_SAVED_URI] = currentItem.uri.toString()
                lastProcessedSignature?.let { signature ->
                    savedStateHandle[KEY_SAVED_SIGNATURE] = signature
                }
            }
        }
    }

    private fun resolveImageItem(context: Context, uri: Uri, index: Int): ExternalImageItem {
        val validation = ImageMimeTypeResolver.validateImageUri(context, uri)

        var displayName = uri.lastPathSegment ?: "Image $index"
        var size = 0L
        var dateModified = System.currentTimeMillis() / 1000L
        var mimeType = "image/*"

        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameCol != -1) {
                            displayName = cursor.getString(nameCol) ?: displayName
                        }
                        val sizeCol = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeCol != -1) {
                            size = cursor.getLong(sizeCol)
                        }
                    }
                }
            } catch (_: Exception) {}
        } else if (uri.scheme == ContentResolver.SCHEME_FILE) {
            try {
                val file = File(uri.path ?: "")
                if (file.exists()) {
                    displayName = file.name
                    size = file.length()
                    dateModified = file.lastModified() / 1000L
                }
            } catch (_: Exception) {}
        }

        var itemError: ExternalImageError? = when (validation) {
            is ValidationResult.Valid -> {
                mimeType = validation.mimeType
                null
            }
            is ValidationResult.PermissionDenied -> ExternalImageError.PermissionDenied(validation.message)
            is ValidationResult.FileNotFound -> ExternalImageError.FileNotFound(validation.message)
            is ValidationResult.NotAnImage -> ExternalImageError.NotAnImage(validation.detectedMimeType)
            is ValidationResult.UnsupportedPlatformFormat -> ExternalImageError.UnsupportedFormat(validation.mimeType, validation.reason)
            is ValidationResult.Unreadable -> ExternalImageError.FileNotFound(validation.message)
        }

        var width = 0
        var height = 0
        if (itemError == null) {
            try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeStream(stream, null, options)
                    width = options.outWidth
                    height = options.outHeight
                    if (options.outMimeType != null) {
                        mimeType = ImageMimeTypeResolver.normalizeMimeType(options.outMimeType) ?: mimeType
                    }
                    if (options.outWidth == -1 && options.outHeight == -1) {
                        itemError = ExternalImageError.DecoderFailure("The image data is corrupted or incomplete.")
                    }
                }
            } catch (_: Exception) {}
        }

        return ExternalImageItem(
            id = "${uri}_$index",
            uri = uri,
            displayName = displayName,
            mimeType = mimeType,
            size = size,
            width = width,
            height = height,
            dateModified = dateModified,
            error = itemError
        )
    }

    /**
     * Handles decoder failures reported by Coil or the image viewer.
     */
    fun onDecoderFailure(uri: Uri, errorMsg: String) {
        val current = _uiState.value
        if (current is ExternalViewerUiState.Content) {
            val updated = current.session.items.map { item ->
                if (item.uri == uri && item.error == null) {
                    item.copy(error = ExternalImageError.DecoderFailure(errorMsg))
                } else {
                    item
                }
            }
            _uiState.value = current.copy(
                session = current.session.copy(items = updated)
            )
        }
    }
}
