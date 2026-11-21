package com.devson.pixchive.feature.gallery.model

import android.net.Uri
import androidx.compose.runtime.Immutable
import com.devson.pixchive.feature.gallery.viewmodel.ExternalImageItem

/**
 * Indicates how the external image session was initiated or expanded.
 */
enum class ExternalSessionSource {
    SINGLE_EXTERNAL_IMAGE,
    MULTIPLE_EXTERNAL_IMAGES,
    FOLDER_BROWSING
}

/**
 * Encapsulates reliable parent folder identity discovered through MediaStore.
 */
@Immutable
data class ExternalFolderIdentity(
    val bucketId: String,
    val folderName: String,
    val volumeName: String? = null,
    val folderPath: String = ""
)

/**
 * Immutable session model representing an active external image viewer state.
 *
 * @property uris Ordered list of image URIs.
 * @property items Ordered list of resolved image items.
 * @property initialUri The URI originally requested or designated as initial.
 * @property currentUri The active URI currently displayed to the user.
 * @property source The origin or current mode of this session.
 * @property mediaStoreId Optional MediaStore row ID for the active item.
 * @property folderIdentity Optional parent folder identity discovered via MediaStore.
 * @property grantedUriPermissions Bitwise flags representing permissions granted by the incoming intent.
 * @property isFolderNavigationAvailable Indicates whether legitimate access exists to browse the parent folder.
 */
@Immutable
data class ExternalImageSession(
    val uris: List<Uri>,
    val items: List<ExternalImageItem>,
    val initialUri: Uri,
    val currentUri: Uri,
    val source: ExternalSessionSource,
    val mediaStoreId: Long? = null,
    val folderIdentity: ExternalFolderIdentity? = null,
    val grantedUriPermissions: Int = 0,
    val isFolderNavigationAvailable: Boolean = false
) {
    val size: Int get() = items.size
    val isEmpty: Boolean get() = items.isEmpty()
}
