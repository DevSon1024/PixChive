package com.devson.pixchive.feature.gallery.viewmodel

import android.app.Application
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.devson.pixchive.core.utils.ImageMimeTypeResolver
import com.devson.pixchive.core.utils.ImageMimeTypeResolver.ValidationResult
import com.devson.pixchive.feature.gallery.intent.ExternalImageIntentProcessor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Represents error types that can occur when processing or displaying external images.
 */
sealed interface ExternalImageError {
    object NoUriProvided : ExternalImageError
    data class PermissionDenied(val message: String = "Permission was not granted to access this image.") : ExternalImageError
    data class FileNotFound(val message: String = "The image file could not be found or has been moved/deleted.") : ExternalImageError
    data class NotAnImage(val detectedMimeType: String? = null) : ExternalImageError
    data class UnsupportedFormat(val mimeType: String, val reason: String) : ExternalImageError
    data class DecoderFailure(val message: String = "Failed to decode the image.") : ExternalImageError
}

/**
 * Resolved metadata for an external image item.
 */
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
 * UI State for the External Image Viewer.
 */
sealed interface ExternalViewerUiState {
    object Idle : ExternalViewerUiState
    object Loading : ExternalViewerUiState
    data class Content(
        val items: List<ExternalImageItem>,
        val initialIndex: Int = 0
    ) : ExternalViewerUiState
    data class GlobalError(
        val error: ExternalImageError,
        val rawUri: Uri? = null
    ) : ExternalViewerUiState
}

/**
 * ViewModel responsible for managing incoming external image intents and preparing
 * them for display in the gallery viewer.
 */
class ExternalImageViewerViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow<ExternalViewerUiState>(ExternalViewerUiState.Idle)
    val uiState: StateFlow<ExternalViewerUiState> = _uiState.asStateFlow()

    // Conflated navigation channel ensures navigation triggers once per intent
    private val _navigationChannel = Channel<Int>(Channel.CONFLATED)
    val navigationEvent = _navigationChannel.receiveAsFlow()

    // Tracks signature of last processed intent to prevent reprocessing on config changes
    private var lastProcessedSignature: String? = null

    /**
     * Handles an incoming image intent from onCreate or onNewIntent.
     */
    fun handleIntent(context: Context, intent: Intent) {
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

            val resolvedItems = withContext(Dispatchers.IO) {
                processed.uris.mapIndexed { index, uri ->
                    resolveImageItem(context, uri, index)
                }
            }

            val allFailed = resolvedItems.all { it.error != null }
            if (allFailed && resolvedItems.size == 1) {
                val singleError = resolvedItems.first().error ?: ExternalImageError.NoUriProvided
                _uiState.value = ExternalViewerUiState.GlobalError(singleError, resolvedItems.first().uri)
            } else {
                _uiState.value = ExternalViewerUiState.Content(resolvedItems, initialIndex = 0)
            }

            _navigationChannel.send(0)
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

        val itemError = when (validation) {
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
            val updated = current.items.map { item ->
                if (item.uri == uri && item.error == null) {
                    item.copy(error = ExternalImageError.DecoderFailure(errorMsg))
                } else {
                    item
                }
            }
            _uiState.value = current.copy(items = updated)
        }
    }
}
