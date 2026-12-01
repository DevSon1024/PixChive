package com.devson.pixchive.core.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.MediaStore
import com.devson.pixchive.core.data.models.GalleryFolder
import com.devson.pixchive.core.data.models.GalleryImage
import com.devson.pixchive.feature.gallery.model.ExternalFolderIdentity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Resolved MediaStore metadata for an externally opened image.
 */
data class MediaStoreResolvedMetadata(
    val id: Long,
    val contentUri: Uri,
    val bucketId: String,
    val bucketDisplayName: String,
    val displayName: String,
    val mimeType: String,
    val size: Long,
    val dateModified: Long,
    val dateAdded: Long,
    val width: Int,
    val height: Int,
    val volumeName: String? = null,
    val realPath: String = ""
)

class MediaStoreRepository(private val context: Context) {

    private class FolderAccumulator(
        val bucketId: String,
        val folderName: String,
        val folderPath: String,
        val thumbnailUri: Uri,
        val dateModified: Long,
        var imageCount: Int = 1,
        var size: Long = 0L
    )

    // --- PHASE 2 FUNCTION: Gets the folders in a single ultra-fast query pass ---
    suspend fun getFolders(): List<GalleryFolder> = withContext(Dispatchers.IO) {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val foldersMap = LinkedHashMap<String, FolderAccumulator>()

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME
        )
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"

        context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val bidCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val relPathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val displayNameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)

            while (cursor.moveToNext()) {
                val bucketId = cursor.getString(bidCol) ?: continue
                val size = cursor.getLong(sizeCol)

                val existing = foldersMap[bucketId]
                if (existing != null) {
                    existing.imageCount++
                    existing.size += size
                } else {
                    val id = cursor.getLong(idCol)
                    val bucketName = cursor.getString(nameCol) ?: "Unknown Folder"
                    val dateModified = cursor.getLong(dateCol)
                    var realPath = cursor.getString(dataCol) ?: ""
                    if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && displayNameCol != -1) {
                        val rel = cursor.getString(relPathCol) ?: ""
                        val name = cursor.getString(displayNameCol) ?: ""
                        if (rel.isNotBlank() && name.isNotBlank()) {
                            realPath = "/storage/emulated/0/$rel$name"
                        }
                    }
                    val folderPath = realPath.substringBeforeLast('/', "")
                    val contentUri = ContentUris.withAppendedId(uri, id)

                    foldersMap[bucketId] = FolderAccumulator(
                        bucketId = bucketId,
                        folderName = bucketName,
                        folderPath = folderPath,
                        thumbnailUri = contentUri,
                        dateModified = dateModified,
                        imageCount = 1,
                        size = size
                    )
                }
            }
        }

        val resultFolders = ArrayList<GalleryFolder>(foldersMap.size)
        for (acc in foldersMap.values) {
            resultFolders.add(
                GalleryFolder(
                    bucketId = acc.bucketId,
                    folderName = acc.folderName,
                    folderPath = acc.folderPath,
                    thumbnailUri = acc.thumbnailUri,
                    imageCount = acc.imageCount,
                    size = acc.size,
                    dateModified = acc.dateModified
                )
            )
        }
        resultFolders.sortBy { it.folderName }
        return@withContext resultFolders
    }

    suspend fun getFolderName(bucketId: String): String? = withContext(Dispatchers.IO) {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)

        context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                if (idx != -1) return@withContext cursor.getString(idx)
            }
        }
        return@withContext null
    }

    suspend fun getFolderDetails(bucketId: String): GalleryFolder? = withContext(Dispatchers.IO) {
        if (bucketId.isBlank() || bucketId == "all_images" || bucketId.startsWith("search:")) return@withContext null
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME
        )
        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"

        context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            if (!cursor.moveToFirst()) return@withContext null

            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val relPathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val displayNameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)

            val firstId = cursor.getLong(idCol)
            val folderName = cursor.getString(nameCol) ?: "Unknown Folder"
            var realPath = cursor.getString(dataCol) ?: ""
            if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && displayNameCol != -1) {
                val rel = cursor.getString(relPathCol) ?: ""
                val name = cursor.getString(displayNameCol) ?: ""
                if (rel.isNotBlank() && name.isNotBlank()) {
                    realPath = "/storage/emulated/0/$rel$name"
                }
            }
            val folderPath = realPath.substringBeforeLast('/', "")
            val thumbnailUri = ContentUris.withAppendedId(uri, firstId)
            val latestDate = cursor.getLong(dateCol)

            var count = 0
            var totalSize = 0L

            do {
                count++
                totalSize += cursor.getLong(sizeCol)
            } while (cursor.moveToNext())

            return@withContext GalleryFolder(
                bucketId = bucketId,
                folderName = folderName,
                folderPath = folderPath,
                thumbnailUri = thumbnailUri,
                imageCount = count,
                size = totalSize,
                dateModified = latestDate
            )
        }
        return@withContext null
    }

    suspend fun getImagesForFolder(
        bucketId: String,
        sortOrder: String = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val imageList = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )

        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)

        context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val relativePathColumn = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val displayNameColumn = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeTypeColumn = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                var realPath = cursor.getString(dataColumn) ?: ""
                
                if ((realPath.isBlank() || realPath.startsWith("content://")) && relativePathColumn != -1 && displayNameColumn != -1) {
                    val relPath = cursor.getString(relativePathColumn) ?: ""
                    val name = cursor.getString(displayNameColumn) ?: ""
                    if (relPath.isNotBlank() && name.isNotBlank()) {
                        realPath = "/storage/emulated/0/$relPath$name"
                    }
                }

                val dateModified = cursor.getLong(dateColumn)
                val size = cursor.getLong(sizeColumn)
                val width = cursor.getInt(widthColumn)
                val height = cursor.getInt(heightColumn)
                val mimeType = if (mimeTypeColumn != -1) cursor.getString(mimeTypeColumn) ?: "" else ""
                val contentUri = ContentUris.withAppendedId(uri, id)

                imageList.add(
                    GalleryImage(
                        id = id,
                        uri = contentUri,
                        realPath = realPath,
                        dateModified = dateModified,
                        size = size,
                        width = width,
                        height = height,
                        mimeType = mimeType
                    )
                )
            }
        }
        return@withContext imageList
    }

    suspend fun getAllImages(
        sortOrder: String = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val imageList = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )

        context.contentResolver.query(uri, projection, null, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val relPathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                var realPath = cursor.getString(dataCol) ?: ""
                if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && nameCol != -1) {
                    val rel = cursor.getString(relPathCol) ?: ""
                    val name = cursor.getString(nameCol) ?: ""
                    if (rel.isNotBlank() && name.isNotBlank()) {
                        realPath = "/storage/emulated/0/$rel$name"
                    }
                }
                val dateAdded = cursor.getLong(dateAddedCol)
                val dateModified = cursor.getLong(dateModCol)
                val size = cursor.getLong(sizeCol)
                val width = cursor.getInt(widthCol)
                val height = cursor.getInt(heightCol)
                val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""
                val contentUri = ContentUris.withAppendedId(uri, id)

                imageList.add(GalleryImage(id, contentUri, realPath, dateModified, dateAdded, size, width, height, mimeType))
            }
        }
        return@withContext imageList
    }

    private fun queryMediaStore(
        uri: Uri,
        projection: Array<String>,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String,
        limit: Int,
        offset: Int
    ): android.database.Cursor? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val queryArgs = Bundle().apply {
                putInt(ContentResolver.QUERY_ARG_LIMIT, limit)
                putInt(ContentResolver.QUERY_ARG_OFFSET, offset)
                if (selection != null) {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                }
                putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, sortOrder)
            }
            context.contentResolver.query(uri, projection, queryArgs, null)
        } else {
            val sortWithLimit = "$sortOrder LIMIT $limit OFFSET $offset"
            context.contentResolver.query(uri, projection, selection, selectionArgs, sortWithLimit)
        }
    }

    suspend fun getAllImagesPaged(
        limit: Int,
        offset: Int,
        sortOrder: String = "${MediaStore.Images.Media.DATE_ADDED} DESC, ${MediaStore.Images.Media._ID} DESC"
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val imageList = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )

        queryMediaStore(
            uri = uri,
            projection = projection,
            selection = null,
            selectionArgs = null,
            sortOrder = sortOrder,
            limit = limit,
            offset = offset
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val relPathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                var realPath = cursor.getString(dataCol) ?: ""
                if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && nameCol != -1) {
                    val rel = cursor.getString(relPathCol) ?: ""
                    val name = cursor.getString(nameCol) ?: ""
                    if (rel.isNotBlank() && name.isNotBlank()) {
                        realPath = "/storage/emulated/0/$rel$name"
                    }
                }
                val dateAdded = cursor.getLong(dateAddedCol)
                val dateModified = cursor.getLong(dateModCol)
                val size = cursor.getLong(sizeCol)
                val width = cursor.getInt(widthCol)
                val height = cursor.getInt(heightCol)
                val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""
                val contentUri = ContentUris.withAppendedId(uri, id)

                imageList.add(GalleryImage(id, contentUri, realPath, dateModified, dateAdded, size, width, height, mimeType))
            }
        }
        return@withContext imageList
    }

    suspend fun getImagesForFolderPaged(
        bucketId: String,
        limit: Int,
        offset: Int,
        sortOrder: String = "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val imageList = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )

        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)

        queryMediaStore(
            uri = uri,
            projection = projection,
            selection = selection,
            selectionArgs = selectionArgs,
            sortOrder = sortOrder,
            limit = limit,
            offset = offset
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val relativePathColumn = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val displayNameColumn = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeTypeColumn = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                var realPath = cursor.getString(dataColumn) ?: ""
                
                if ((realPath.isBlank() || realPath.startsWith("content://")) && relativePathColumn != -1 && displayNameColumn != -1) {
                    val relPath = cursor.getString(relativePathColumn) ?: ""
                    val name = cursor.getString(displayNameColumn) ?: ""
                    if (relPath.isNotBlank() && name.isNotBlank()) {
                        realPath = "/storage/emulated/0/$relPath$name"
                    }
                }

                val dateModified = cursor.getLong(dateColumn)
                val size = cursor.getLong(sizeColumn)
                val width = cursor.getInt(widthColumn)
                val height = cursor.getInt(heightColumn)
                val mimeType = if (mimeTypeColumn != -1) cursor.getString(mimeTypeColumn) ?: "" else ""
                val contentUri = ContentUris.withAppendedId(uri, id)

                imageList.add(
                    GalleryImage(
                        id = id,
                        uri = contentUri,
                        realPath = realPath,
                        dateModified = dateModified,
                        size = size,
                        width = width,
                        height = height,
                        mimeType = mimeType
                    )
                )
            }
        }
        return@withContext imageList
    }

    suspend fun searchImages(query: String): List<GalleryImage> = withContext(Dispatchers.IO) {
        val imageList = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID, MediaStore.Images.Media.DATA, MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED, MediaStore.Images.Media.SIZE, MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT, MediaStore.Images.Media.RELATIVE_PATH, MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )
        val selection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val dateModCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            val widthCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val heightCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val relPathCol = cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
            val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                var realPath = cursor.getString(dataCol) ?: ""
                if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && nameCol != -1) {
                    val rel = cursor.getString(relPathCol) ?: ""
                    val name = cursor.getString(nameCol) ?: ""
                    if (rel.isNotBlank() && name.isNotBlank()) realPath = "/storage/emulated/0/$rel$name"
                }
                val contentUri = ContentUris.withAppendedId(uri, id)
                val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""
                imageList.add(GalleryImage(id, contentUri, realPath, cursor.getLong(dateModCol), cursor.getLong(dateAddedCol), cursor.getLong(sizeCol), cursor.getInt(widthCol), cursor.getInt(heightCol), mimeType))
            }
        }
        return@withContext imageList
    }

    suspend fun getSearchSuggestions(query: String): List<GalleryImage> = withContext(Dispatchers.IO) {
        val suggestions = mutableListOf<GalleryImage>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
        val selection = "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?"
        val selectionArgs = arrayOf("%$query%")
        val sortOrder = "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        context.contentResolver.query(uri, projection, selection, selectionArgs, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            var count = 0
            while (cursor.moveToNext() && count < 5) {
                val id = cursor.getLong(idCol)
                val name = cursor.getString(nameCol) ?: ""
                val contentUri = ContentUris.withAppendedId(uri, id)
                suggestions.add(GalleryImage(id, contentUri, name, 0, 0, 0, 0, 0))
                count++
            }
        }
        return@withContext suggestions
    }

    suspend fun renameImage(id: Long, newName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, newName)
            }
            context.contentResolver.update(uri, values, null, null) > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteImage(id: Long): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
            context.contentResolver.delete(uri, null, null) > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteImages(ids: List<Long>): Boolean = withContext(Dispatchers.IO) {
        try {
            val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val selection = "${MediaStore.Images.Media._ID} IN (${ids.joinToString(",")})"
            context.contentResolver.delete(uri, selection, null) > 0
        } catch (e: Exception) {
            false
        }
    }

    suspend fun renameFolder(folderPath: String, newName: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val oldFolder = File(folderPath)
            val parent = oldFolder.parentFile
            val newFolder = File(parent, newName)
            
            if (oldFolder.renameTo(newFolder)) {
                android.media.MediaScannerConnection.scanFile(
                    context,
                    arrayOf(newFolder.absolutePath),
                    null,
                    null
                )
                true
            } else {
                false
            }
        } catch (e: Exception) {
            false
        }
    }

    fun observeMediaStoreChanges(): kotlinx.coroutines.flow.Flow<Unit> = kotlinx.coroutines.flow.callbackFlow {
        val observer = object : android.database.ContentObserver(android.os.Handler(android.os.Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        context.contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            true,
            observer
        )
        awaitClose {
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    // =========================================================================
    // Phase 2: External Image Resolution & Neighbouring Image Discovery
    // =========================================================================

    /**
     * Attempts to resolve an incoming shared or external URI to its underlying MediaStore identity.
     * Uses only sanctioned ContentResolver queries; never guesses filesystem paths or bypasses Scoped Storage.
     */
    suspend fun resolveSharedUriToMediaStore(uri: Uri): MediaStoreResolvedMetadata? = withContext(Dispatchers.IO) {
        try {
            // 1. Direct MediaStore URI: content://media/...
            if (uri.authority == "media" || uri.authority == MediaStore.AUTHORITY) {
                return@withContext queryMediaStoreRow(uri)
            }

            // 2. DocumentsProvider URI: com.android.providers.media.documents
            if (uri.authority == "com.android.providers.media.documents") {
                val docId = try {
                    if (DocumentsContract.isDocumentUri(context, uri)) {
                        DocumentsContract.getDocumentId(uri)
                    } else {
                        uri.lastPathSegment
                    }
                } catch (_: Exception) {
                    uri.lastPathSegment
                }
                val numericId = docId?.substringAfterLast(':')?.toLongOrNull()
                if (numericId != null && numericId > 0) {
                    val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, numericId)
                    return@withContext queryMediaStoreRow(contentUri)
                }
            }

            // 3. File URI: file:///storage/emulated/0/...
            if (uri.scheme == ContentResolver.SCHEME_FILE) {
                val path = uri.path
                if (!path.isNullOrBlank()) {
                    return@withContext queryMediaStoreByPath(path)
                }
            }

            // 4. Content URI from external storage provider: com.android.externalstorage.documents
            if (uri.authority == "com.android.externalstorage.documents") {
                try {
                    val docId = DocumentsContract.getDocumentId(uri)
                    val split = docId.split(":")
                    if (split.size >= 2) {
                        val type = split[0]
                        val relativePath = split[1]
                        val fullPath = if ("primary".equals(type, ignoreCase = true)) {
                            "/storage/emulated/0/$relativePath"
                        } else {
                            "/storage/$type/$relativePath"
                        }
                        val resolved = queryMediaStoreByPath(fullPath)
                        if (resolved != null) return@withContext resolved
                    }
                } catch (_: Exception) {}
            }

            // 5. Try querying the URI directly if it exposes MediaStore projection columns
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                val directResult = queryMediaStoreRow(uri)
                if (directResult != null && directResult.bucketId.isNotBlank()) {
                    return@withContext directResult
                }
            }
        } catch (_: Exception) {}

        return@withContext null
    }

    private fun queryMediaStoreRow(uri: Uri): MediaStoreResolvedMetadata? {
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATA
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.VOLUME_NAME)
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        return try {
            context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    extractResolvedMetadata(cursor, uri)
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun queryMediaStoreByPath(path: String): MediaStoreResolvedMetadata? {
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DATA
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Images.Media.VOLUME_NAME)
                add(MediaStore.Images.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Images.Media.DATA} = ?"
        val selectionArgs = arrayOf(path)

        return try {
            context.contentResolver.query(uri, projection, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    extractResolvedMetadata(cursor, uri)
                } else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractResolvedMetadata(cursor: android.database.Cursor, sourceUri: Uri): MediaStoreResolvedMetadata? {
        val idCol = cursor.getColumnIndex(MediaStore.Images.Media._ID)
        val bucketIdCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_ID)
        val bucketNameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
        val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.DISPLAY_NAME)
        val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)
        val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
        val dateModCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
        val dateAddCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
        val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
        val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
        val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
        val volCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.Images.Media.VOLUME_NAME)
        } else -1
        val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            cursor.getColumnIndex(MediaStore.Images.Media.RELATIVE_PATH)
        } else -1

        val id = if (idCol != -1) cursor.getLong(idCol) else -1L
        val bucketId = if (bucketIdCol != -1) cursor.getString(bucketIdCol) ?: "" else ""
        if (id <= 0 || bucketId.isBlank()) return null

        val bucketName = if (bucketNameCol != -1) cursor.getString(bucketNameCol) ?: "" else ""
        val displayName = if (nameCol != -1) cursor.getString(nameCol) ?: "" else ""
        val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""
        val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
        val dateMod = if (dateModCol != -1) cursor.getLong(dateModCol) else 0L
        val dateAdd = if (dateAddCol != -1) cursor.getLong(dateAddCol) else 0L
        val width = if (widthCol != -1) cursor.getInt(widthCol) else 0
        val height = if (heightCol != -1) cursor.getInt(heightCol) else 0
        var realPath = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
        if ((realPath.isBlank() || realPath.startsWith("content://")) && relPathCol != -1 && nameCol != -1) {
            val rel = cursor.getString(relPathCol) ?: ""
            val name = cursor.getString(nameCol) ?: ""
            if (rel.isNotBlank() && name.isNotBlank()) {
                realPath = "/storage/emulated/0/$rel$name"
            }
        }
        val volumeName = if (volCol != -1) cursor.getString(volCol) else null

        val baseUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !volumeName.isNullOrBlank()) {
            try {
                MediaStore.Images.Media.getContentUri(volumeName)
            } catch (_: Exception) {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }
        val resolvedContentUri = ContentUris.withAppendedId(baseUri, id)

        return MediaStoreResolvedMetadata(
            id = id,
            contentUri = resolvedContentUri,
            bucketId = bucketId,
            bucketDisplayName = bucketName.ifEmpty { "Folder" },
            displayName = displayName.ifEmpty { sourceUri.lastPathSegment ?: "Image" },
            mimeType = mimeType,
            size = size,
            dateModified = dateMod,
            dateAdded = dateAdd,
            width = width,
            height = height,
            volumeName = volumeName,
            realPath = realPath
        )
    }

    /**
     * Looks up folder identity (display name and path) for a given bucketId.
     */
    suspend fun lookupFolderIdentity(
        bucketId: String,
        volumeName: String? = null
    ): ExternalFolderIdentity? = withContext(Dispatchers.IO) {
        if (bucketId.isBlank()) return@withContext null

        val baseUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !volumeName.isNullOrBlank()) {
            try {
                MediaStore.Images.Media.getContentUri(volumeName)
            } catch (_: Exception) {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media.BUCKET_ID,
            MediaStore.Images.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Images.Media.DATA
        )
        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)

        try {
            context.contentResolver.query(baseUri, projection, selection, selectionArgs, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameCol = cursor.getColumnIndex(MediaStore.Images.Media.BUCKET_DISPLAY_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)

                    val folderName = if (nameCol != -1) cursor.getString(nameCol) ?: "Folder" else "Folder"
                    val rawPath = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val folderPath = rawPath.substringBeforeLast('/', "")

                    return@withContext ExternalFolderIdentity(
                        bucketId = bucketId,
                        folderName = folderName,
                        volumeName = volumeName,
                        folderPath = folderPath
                    )
                }
            }
        } catch (_: Exception) {}

        return@withContext null
    }

    /**
     * Queries folder images using an appropriate, deterministic sort with an ID tiebreaker.
     * Avoids loading unnecessary columns and never loads image bytes.
     */
    suspend fun getFolderImagesStable(
        bucketId: String,
        volumeName: String? = null,
        sortOrder: String? = null
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        if (bucketId.isBlank()) return@withContext emptyList()

        val baseUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !volumeName.isNullOrBlank()) {
            try {
                MediaStore.Images.Media.getContentUri(volumeName)
            } catch (_: Exception) {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val imageList = mutableListOf<GalleryImage>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DATA,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.MIME_TYPE
        )

        val selection = "${MediaStore.Images.Media.BUCKET_ID} = ?"
        val selectionArgs = arrayOf(bucketId)
        val effectiveSortOrder = if (sortOrder.isNullOrBlank()) {
            "${MediaStore.Images.Media.DATE_MODIFIED} DESC, ${MediaStore.Images.Media._ID} DESC"
        } else if (sortOrder.contains(MediaStore.Images.Media._ID)) {
            sortOrder
        } else {
            "$sortOrder, ${MediaStore.Images.Media._ID} DESC"
        }

        try {
            context.contentResolver.query(baseUri, projection, selection, selectionArgs, effectiveSortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val dataCol = cursor.getColumnIndex(MediaStore.Images.Media.DATA)
                val dateModCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_MODIFIED)
                val dateAddCol = cursor.getColumnIndex(MediaStore.Images.Media.DATE_ADDED)
                val sizeCol = cursor.getColumnIndex(MediaStore.Images.Media.SIZE)
                val widthCol = cursor.getColumnIndex(MediaStore.Images.Media.WIDTH)
                val heightCol = cursor.getColumnIndex(MediaStore.Images.Media.HEIGHT)
                val mimeCol = cursor.getColumnIndex(MediaStore.Images.Media.MIME_TYPE)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val realPath = if (dataCol != -1) cursor.getString(dataCol) ?: "" else ""
                    val dateMod = if (dateModCol != -1) cursor.getLong(dateModCol) else 0L
                    val dateAdd = if (dateAddCol != -1) cursor.getLong(dateAddCol) else 0L
                    val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                    val width = if (widthCol != -1) cursor.getInt(widthCol) else 0
                    val height = if (heightCol != -1) cursor.getInt(heightCol) else 0
                    val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) ?: "" else ""
                    val contentUri = ContentUris.withAppendedId(baseUri, id)

                    imageList.add(
                        GalleryImage(
                            id = id,
                            uri = contentUri,
                            realPath = realPath,
                            dateModified = dateMod,
                            dateAdded = dateAdd,
                            size = size,
                            width = width,
                            height = height,
                            mimeType = mimeType
                        )
                    )
                }
            }
        } catch (_: Exception) {}

        return@withContext imageList
    }

    /**
     * Efficiently loads a window of neighbouring images centered around the specified image ID.
     */
    suspend fun getNeighbouringFolderImages(
        bucketId: String,
        centerImageId: Long,
        windowSize: Int = 100,
        volumeName: String? = null,
        sortOrder: String? = null
    ): List<GalleryImage> = withContext(Dispatchers.IO) {
        val allImages = getFolderImagesStable(bucketId, volumeName, sortOrder)
        if (allImages.size <= windowSize) return@withContext allImages

        val centerIndex = allImages.indexOfFirst { it.id == centerImageId }
        if (centerIndex == -1) return@withContext allImages.take(windowSize)

        val half = windowSize / 2
        val start = (centerIndex - half).coerceAtLeast(0)
        val end = (start + windowSize).coerceAtMost(allImages.size)
        val actualStart = (end - windowSize).coerceAtLeast(0)
        return@withContext allImages.subList(actualStart, end)
    }

    companion object {
        /**
         * Finds the index of the opened image in the folder image list.
         * Tries numeric MediaStore ID, exact URI match, path matching, and display name + size.
         */
        fun findImagePosition(
            images: List<GalleryImage>,
            targetId: Long? = null,
            targetUri: Uri? = null,
            targetDisplayName: String? = null,
            targetSize: Long = 0L,
            targetUriString: String? = null
        ): Int {
            if (images.isEmpty()) return -1

            // 1. Match by MediaStore numeric ID
            if (targetId != null && targetId > 0) {
                val index = images.indexOfFirst { it.id == targetId }
                if (index != -1) return index
            }

            val uriStr = targetUriString ?: targetUri?.toString() ?: ""

            // 2. Match by exact or normalized URI string
            if (uriStr.isNotBlank()) {
                val uriIndex = images.indexOfFirst {
                    it.uri.toString() == uriStr || (targetUri != null && it.uri == targetUri)
                }
                if (uriIndex != -1) return uriIndex

                // 3. Match by ID extracted from target URI path
                val uriId = uriStr.substringAfterLast('/').substringAfterLast(':').toLongOrNull()
                if (uriId != null && uriId > 0) {
                    val idIndex = images.indexOfFirst { it.id == uriId }
                    if (idIndex != -1) return idIndex
                }

                // 4. Match by realPath for file URIs
                if (uriStr.startsWith("file://")) {
                    val path = uriStr.removePrefix("file://")
                    val pathIndex = images.indexOfFirst { it.realPath.equals(path, ignoreCase = true) }
                    if (pathIndex != -1) return pathIndex
                }
            }

            // 5. Match by Display Name and Size
            if (!targetDisplayName.isNullOrBlank() && targetSize > 0) {
                val nameMatchIndex = images.indexOfFirst {
                    it.size == targetSize && (
                        it.realPath.endsWith("/$targetDisplayName", ignoreCase = true) ||
                        it.uri.toString().endsWith("/$targetDisplayName", ignoreCase = true)
                    )
                }
                if (nameMatchIndex != -1) return nameMatchIndex
            }

            return -1
        }
    }
}