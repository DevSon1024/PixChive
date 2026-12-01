package com.devson.pixchive.core.data
import android.net.Uri
import androidx.compose.runtime.Immutable
import com.devson.pixchive.core.utils.PathUtils
import com.devson.pixchive.core.data.local.ImageEntity

@Immutable
data class ComicFolder(
    val id: String,
    val name: String,
    val uri: String,
    val path: String,
    val chapterCount: Int = 0,
    val imageCount: Int = 0,
    val dateAdded: Long = System.currentTimeMillis()
) {
    val displayName: String
        get() = PathUtils.extractFolderName(name)
}

@Immutable
data class FolderWithCover(
    val folder: ComicFolder,
    val coverUri: String? = null,
    val readProgress: Float = 0f
) {
    val id: String get() = folder.id
    val displayName: String get() = folder.displayName
    val chapterCount: Int get() = folder.chapterCount
    val imageCount: Int get() = folder.imageCount
}

@Immutable
data class FolderCover(
    val folderId: String,
    val coverUri: String
)

@Immutable
data class FolderStats(
    val folderId: String,
    val imageCount: Int,
    val chapterCount: Int
)

@Immutable
data class Chapter(
    val name: String,
    val path: String,
    val imageCount: Int,
    val images: List<ImageEntity> = emptyList()
) {
    val displayName: String
        get() = PathUtils.extractFolderName(name)
}

@Immutable
data class ImageFile(
    val name: String,
    val path: String,
    val uri: Uri,
    val size: Long = 0,
    val dateModified: Long = 0
)

@Immutable
data class FolderMetadata(
    val folderName: String = "",
    val coverImageUri: String = "",
    val totalImages: Int = 0,
    val totalSize: Long = 0L,
    val folderSizeFormatted: String = "0 B",
    val lastReadProgress: Float = 0f,
    val lastReadPage: Int = 0,
    val lastReadChapterPath: String? = null
)
