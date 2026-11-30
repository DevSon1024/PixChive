package com.devson.pixchive

import android.app.Application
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PixChiveApplication : Application(), ImageLoaderFactory {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Lazily initialize database to avoid blocking Application.onCreate() on the main thread
    val database: AppDatabase by lazy { AppDatabase.getDatabase(this) }

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        ViewerPerformanceTracker.init(this)
        // Warm up Room database on a background thread so cold start stays non-blocking
        appScope.launch {
            database
        }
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
                    // 25% of available app heap — keeps decoded thumbnails warm
                    // without causing GC pressure or cold-start heap contention
                    .maxSizePercent(0.25)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    // 200 MB disk cache for fast thumbnail reuse across restarts
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .respectCacheHeaders(false)
            .crossfade(false)
            .allowRgb565(true)
            .allowHardware(true)
            .build()
    }
}