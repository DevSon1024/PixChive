package com.devson.pixchive.core.data

import android.content.Context
import android.net.Uri
import com.devson.pixchive.core.data.models.GalleryFolder
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class FolderCache(private val context: Context) {

    private data class CachedGalleryFolderDto(
        val bucketId: String,
        val folderName: String,
        val folderPath: String,
        val thumbnailUri: String,
        val imageCount: Int,
        val size: Long,
        val dateModified: Long
    )

    private val gson = Gson()
    private val cacheDir: File by lazy {
        File(context.externalCacheDir ?: context.cacheDir, "folder_cache").apply {
            if (!exists()) {
                mkdirs()
            }
        }
    }

    // Thread-safe in-memory cache
    private val memoryCache = ConcurrentHashMap<String, CachedFolderData>()
    @Volatile
    private var galleryFoldersMemoryCache: List<GalleryFolder>? = null

    /**
     * Get cached device gallery folders for instant cold-start display.
     */
    fun getCachedGalleryFolders(): List<GalleryFolder>? {
        galleryFoldersMemoryCache?.let { return it }
        val cacheFile = File(cacheDir, "gallery_folders_index.json")
        if (cacheFile.exists()) {
            try {
                val json = cacheFile.readText()
                val type = object : TypeToken<List<CachedGalleryFolderDto>>() {}.type
                val dtos: List<CachedGalleryFolderDto> = gson.fromJson(json, type) ?: return null
                val folders = dtos.map { dto ->
                    GalleryFolder(
                        bucketId = dto.bucketId,
                        folderName = dto.folderName,
                        folderPath = dto.folderPath,
                        thumbnailUri = Uri.parse(dto.thumbnailUri),
                        imageCount = dto.imageCount,
                        size = dto.size,
                        dateModified = dto.dateModified
                    )
                }
                galleryFoldersMemoryCache = folders
                return folders
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        return null
    }

    /**
     * Persist device gallery folders to memory and disk cache.
     */
    fun saveGalleryFolders(folders: List<GalleryFolder>) {
        galleryFoldersMemoryCache = folders
        try {
            val dtos = folders.map { folder ->
                CachedGalleryFolderDto(
                    bucketId = folder.bucketId,
                    folderName = folder.folderName,
                    folderPath = folder.folderPath,
                    thumbnailUri = folder.thumbnailUri.toString(),
                    imageCount = folder.imageCount,
                    size = folder.size,
                    dateModified = folder.dateModified
                )
            }
            val cacheFile = File(cacheDir, "gallery_folders_index.json")
            cacheFile.writeText(gson.toJson(dtos))
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Get cached folder data (checks memory first, then disk)
     */
    fun getCachedData(folderId: String): CachedFolderData? {
        // Check memory cache first
        memoryCache[folderId]?.let { return it }

        // Check disk cache
        val cacheFile = File(cacheDir, "$folderId.json")
        if (cacheFile.exists()) {
            try {
                val json = cacheFile.readText()
                val data = gson.fromJson<CachedFolderData>(
                    json,
                    object : TypeToken<CachedFolderData>() {}.type
                )
                memoryCache[folderId] = data
                return data
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        return null
    }

    /**
     * Save folder data to cache (memory + disk)
     */
    fun saveToCache(folderId: String, data: CachedFolderData) {
        // Save to memory
        memoryCache[folderId] = data

        // Save to disk
        try {
            val cacheFile = File(cacheDir, "$folderId.json")
            val json = gson.toJson(data)
            cacheFile.writeText(json)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    /**
     * Clear cache for specific folder
     */
    fun clearCache(folderId: String) {
        memoryCache.remove(folderId)
        val cacheFile = File(cacheDir, "$folderId.json")
        if (cacheFile.exists()) {
            cacheFile.delete()
        }
    }

    /**
     * Clear all cache
     */
    fun clearAllCache() {
        memoryCache.clear()
        cacheDir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Check if cache is valid (within 24 hours)
     */
    fun isCacheValid(folderId: String): Boolean {
        val data = getCachedData(folderId) ?: return false
        val ageInHours = (System.currentTimeMillis() - data.lastScanned) / (1000 * 60 * 60)
        return ageInHours < 24 // Cache valid for 24 hours
    }
}