package com.devson.pixchive.core.utils

import android.content.Context
import android.net.Uri
import android.os.Build
import coil.Coil
import coil.memory.MemoryCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.size.Precision
import coil.size.Scale
import coil.size.Size

/**
 * Centralized, optimized image loading pipeline configuration for native image viewing.
 * Provides decoder downsampling, separate cache strategies, hardware bitmap compatibility,
 * and memory-safe adjacent preloading.
 */
object ViewerImagePipeline {

    /**
     * Calculates the display-bounded target dimensions for full-screen image decoding.
     * Prevents decoding full 48MP+ bitmaps while retaining razor-sharp display quality.
     */
    fun getTargetDisplaySize(context: Context): Size {
        val dm = context.resources.displayMetrics
        val maxDim = maxOf(dm.widthPixels, dm.heightPixels).coerceIn(1080, 2560)
        return Size(maxDim, maxDim)
    }

    /**
     * Builds an optimized ImageRequest for the main full-screen image viewer.
     */
    fun buildViewerRequest(
        context: Context,
        uri: Uri,
        mimeType: String? = null,
        onSuccess: (() -> Unit)? = null,
        onError: ((String) -> Unit)? = null
    ): ImageRequest {
        val targetSize = getTargetDisplaySize(context)
        val startTime = System.currentTimeMillis()

        // GIF drawables on API < 28 (MovieDrawable) require software canvas rendering
        val isAnimatedGifOnOlderAndroid = Build.VERSION.SDK_INT < Build.VERSION_CODES.P &&
            (mimeType == "image/gif" || uri.path?.endsWith(".gif", ignoreCase = true) == true)
        val allowHardware = !isAnimatedGifOnOlderAndroid

        return ImageRequest.Builder(context)
            .data(uri)
            .size(targetSize)
            .precision(Precision.INEXACT) // Enables inSampleSize power-of-2 downsampling
            .scale(Scale.FIT)
            .allowHardware(allowHardware)
            .setParameter("full_res", true) // Bypasses low-res 512px OS thumbnail fetcher
            .memoryCacheKey("viewer_${uri}")
            .diskCacheKey("viewer_${uri}")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .listener(
                onSuccess = { _, _ ->
                    val duration = System.currentTimeMillis() - startTime
                    ViewerPerformanceTracker.recordDecodeDuration(uri, duration)
                    ViewerPerformanceTracker.onFirstImageVisible(uri)
                    onSuccess?.invoke()
                },
                onError = { _, result ->
                    val msg = result.throwable.message ?: "Failed to decode image"
                    onError?.invoke(msg)
                }
            )
            .build()
    }

    /**
     * Builds a low-priority preloading ImageRequest for adjacent images.
     */
    fun buildPreloadRequest(
        context: Context,
        uri: Uri,
        mimeType: String? = null
    ): ImageRequest {
        val targetSize = getTargetDisplaySize(context)

        val isAnimatedGifOnOlderAndroid = Build.VERSION.SDK_INT < Build.VERSION_CODES.P &&
            (mimeType == "image/gif" || uri.path?.endsWith(".gif", ignoreCase = true) == true)
        val allowHardware = !isAnimatedGifOnOlderAndroid

        return ImageRequest.Builder(context)
            .data(uri)
            .size(targetSize)
            .precision(Precision.INEXACT)
            .scale(Scale.FIT)
            .allowHardware(allowHardware)
            .setParameter("full_res", true)
            .memoryCacheKey("viewer_${uri}")
            .diskCacheKey("viewer_${uri}")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    /**
     * Builds an optimized thumbnail request for filmstrip, ambient blur, or grid display.
     */
    fun buildThumbnailRequest(
        context: Context,
        uri: Uri,
        targetSizePx: Int = 128
    ): ImageRequest {
        val startTime = System.currentTimeMillis()

        return ImageRequest.Builder(context)
            .data(uri)
            .size(targetSizePx, targetSizePx)
            .precision(Precision.INEXACT)
            .scale(Scale.FILL)
            .allowHardware(true)
            .memoryCacheKey("thumb_${uri}_${targetSizePx}")
            .diskCacheKey("thumb_${uri}_${targetSizePx}")
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .listener(
                onSuccess = { _, _ ->
                    val duration = System.currentTimeMillis() - startTime
                    ViewerPerformanceTracker.recordThumbnailAvailability(uri, duration)
                }
            )
            .build()
    }

    /**
     * Evicts cached representations of an image when it is deleted, moved, or edited.
     */
    @OptIn(coil.annotation.ExperimentalCoilApi::class)
    fun evictFromCache(context: Context, uri: Uri) {
        val imageLoader = Coil.imageLoader(context)
        imageLoader.memoryCache?.remove(MemoryCache.Key("viewer_${uri}"))
        imageLoader.memoryCache?.remove(MemoryCache.Key("thumb_${uri}_128"))
        imageLoader.memoryCache?.remove(MemoryCache.Key("thumb_${uri}_192"))
        imageLoader.memoryCache?.remove(MemoryCache.Key(uri.toString()))
        imageLoader.diskCache?.remove("viewer_${uri}")
        imageLoader.diskCache?.remove("thumb_${uri}_128")
        imageLoader.diskCache?.remove("thumb_${uri}_192")
        imageLoader.diskCache?.remove(uri.toString())
    }
}
