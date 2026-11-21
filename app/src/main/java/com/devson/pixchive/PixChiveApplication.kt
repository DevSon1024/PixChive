package com.devson.pixchive

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.devson.pixchive.core.data.local.AppDatabase
import com.devson.pixchive.core.utils.AppLogger
import com.devson.pixchive.core.data.MediaStoreImageThumbnailFetcher
import com.devson.pixchive.core.utils.ViewerPerformanceTracker

class PixChiveApplication : Application(), ImageLoaderFactory {

    // Expose database instance
    lateinit var database: AppDatabase
        private set

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        ViewerPerformanceTracker.init(this)
        database = AppDatabase.getDatabase(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        try {
            val loader = Coil.imageLoader(this)
            if (level >= TRIM_MEMORY_BACKGROUND) {
                loader.memoryCache?.clear()
                ViewerPerformanceTracker.logMemorySnapshot("onTrimMemory:Clear")
            } else if (level >= TRIM_MEMORY_UI_HIDDEN || level >= TRIM_MEMORY_RUNNING_CRITICAL) {
                loader.memoryCache?.trimMemory(level)
                ViewerPerformanceTracker.logMemorySnapshot("onTrimMemory:Trim")
            }
        } catch (_: Exception) {}
    }

    override fun onLowMemory() {
        super.onLowMemory()
        try {
            Coil.imageLoader(this).memoryCache?.clear()
            ViewerPerformanceTracker.logMemorySnapshot("onLowMemory:Clear")
        } catch (_: Exception) {}
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(MediaStoreImageThumbnailFetcher.Factory())
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    // 35% of available app heap — keeps decoded bitmaps warm
                    // without causing GC pressure or low-memory thrashing
                    .maxSizePercent(0.35)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    // 15% of free disk — large enough to keep tens of thousands
                    // of thumbnails cached across app restarts.
                    .maxSizePercent(0.15)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .crossfade(false)
            .allowHardware(true)
            .build()
    }
}