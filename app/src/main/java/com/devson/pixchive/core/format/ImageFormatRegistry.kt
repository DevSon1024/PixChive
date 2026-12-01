package com.devson.pixchive.core.format

import android.os.Build
import java.util.Locale

/**
 * Support level of an image format within PixChive.
 */
enum class FormatSupportLevel {
    /**
     * Natively supported for static image decoding across all targeted Android versions (API 24+).
     */
    SUPPORTED_STATIC,

    /**
     * Supports animated image playback (e.g. GIF, Animated WebP, Animated HEIF/AVIF if platform permits).
     */
    SUPPORTED_ANIMATED,

    /**
     * Decoding is dependent on the device's Android OS version and system codecs (e.g. HEIC on API 28+, AVIF on API 31+).
     */
    PLATFORM_DEPENDENT,

    /**
     * Format is recognized by the application, but not natively supported by the Android platform decoder
     * without third-party native libraries (e.g. TIFF, JPEG XL).
     */
    UNSUPPORTED
}

/**
 * Capability descriptor for an individual image format.
 *
 * Documents decoding capabilities, transparency support, animation support,
 * minimum Android API level, and underlying decoder mechanisms.
 */
data class ImageFormatCapability(
    val formatName: String,
    val primaryMimeType: String,
    val recognizedMimeTypes: Set<String>,
    val fileExtensions: Set<String>,
    val supportLevel: FormatSupportLevel,
    val minApiLevel: Int = 24,
    val supportsTransparency: Boolean = false,
    val supportsAnimation: Boolean = false,
    val decoderEngine: String = "Android BitmapFactory / ImageDecoder",
    val licenseNotes: String = "Apache 2.0 / AOSP Standard"
)

/**
 * Result of evaluating format support for a specific MIME type and API level.
 */
sealed interface FormatSupportStatus {
    data class Supported(
        val capability: ImageFormatCapability,
        val isAnimated: Boolean
    ) : FormatSupportStatus

    data class RequiresNewerAndroid(
        val capability: ImageFormatCapability,
        val requiredApi: Int,
        val currentApi: Int,
        val userFriendlyMessage: String
    ) : FormatSupportStatus

    data class Unsupported(
        val capability: ImageFormatCapability?,
        val reason: String
    ) : FormatSupportStatus

    data class NotAnImage(
        val detectedMimeType: String?
    ) : FormatSupportStatus
}

/**
 * Central Format Capability Registry for PixChive.
 *
 * Provides a single source of truth for recognized image formats, static and animated
 * decoding capabilities, platform dependencies, and unsupported formats.
 */
object ImageFormatRegistry {

    val JPEG = ImageFormatCapability(
        formatName = "JPEG",
        primaryMimeType = "image/jpeg",
        recognizedMimeTypes = setOf("image/jpeg", "image/jpg", "image/pjpeg"),
        fileExtensions = setOf("jpg", "jpeg", "jpe", "jif", "jfif"),
        supportLevel = FormatSupportLevel.SUPPORTED_STATIC,
        minApiLevel = 24,
        supportsTransparency = false,
        supportsAnimation = false,
        decoderEngine = "AOSP libjpeg / BitmapFactory",
        licenseNotes = "Standard Android Platform Decoder (BSD/IJG)"
    )

    val PNG = ImageFormatCapability(
        formatName = "PNG",
        primaryMimeType = "image/png",
        recognizedMimeTypes = setOf("image/png", "image/x-png"),
        fileExtensions = setOf("png"),
        supportLevel = FormatSupportLevel.SUPPORTED_STATIC,
        minApiLevel = 24,
        supportsTransparency = true,
        supportsAnimation = false, // APNG animated decoding supported via ImageDecoder on API 28+
        decoderEngine = "AOSP libpng / BitmapFactory",
        licenseNotes = "Standard Android Platform Decoder (libpng license)"
    )

    val WEBP = ImageFormatCapability(
        formatName = "WebP",
        primaryMimeType = "image/webp",
        recognizedMimeTypes = setOf("image/webp"),
        fileExtensions = setOf("webp"),
        supportLevel = FormatSupportLevel.SUPPORTED_ANIMATED,
        minApiLevel = 24,
        supportsTransparency = true,
        supportsAnimation = true, // Animated WebP supported via ImageDecoder on API 28+
        decoderEngine = "AOSP libwebp / ImageDecoderDecoder",
        licenseNotes = "Standard Android Platform Decoder (BSD-3-Clause)"
    )

    val GIF = ImageFormatCapability(
        formatName = "GIF",
        primaryMimeType = "image/gif",
        recognizedMimeTypes = setOf("image/gif"),
        fileExtensions = setOf("gif"),
        supportLevel = FormatSupportLevel.SUPPORTED_ANIMATED,
        minApiLevel = 24,
        supportsTransparency = true,
        supportsAnimation = true,
        decoderEngine = "Coil ImageDecoderDecoder (API 28+) / GifDecoder (API 24-27)",
        licenseNotes = "Apache 2.0 (Coil gif decoder extension)"
    )

    val BMP = ImageFormatCapability(
        formatName = "BMP",
        primaryMimeType = "image/bmp",
        recognizedMimeTypes = setOf("image/bmp", "image/x-bmp", "image/x-ms-bmp"),
        fileExtensions = setOf("bmp", "dib"),
        supportLevel = FormatSupportLevel.SUPPORTED_STATIC,
        minApiLevel = 24,
        supportsTransparency = true, // 32-bit ARGB BMPs support alpha channel
        supportsAnimation = false,
        decoderEngine = "AOSP BitmapFactory",
        licenseNotes = "Standard Android Platform Decoder"
    )

    val WBMP = ImageFormatCapability(
        formatName = "WBMP",
        primaryMimeType = "image/vnd.wap.wbmp",
        recognizedMimeTypes = setOf("image/vnd.wap.wbmp"),
        fileExtensions = setOf("wbmp"),
        supportLevel = FormatSupportLevel.SUPPORTED_STATIC,
        minApiLevel = 24,
        supportsTransparency = false,
        supportsAnimation = false,
        decoderEngine = "AOSP BitmapFactory",
        licenseNotes = "Standard Android Platform Decoder"
    )

    val HEIC = ImageFormatCapability(
        formatName = "HEIF / HEIC",
        primaryMimeType = "image/heic",
        recognizedMimeTypes = setOf("image/heic", "image/heif", "image/heic-sequence", "image/heif-sequence"),
        fileExtensions = setOf("heic", "heif"),
        supportLevel = FormatSupportLevel.PLATFORM_DEPENDENT,
        minApiLevel = 28, // Android 9 (Pie) introduced native HEIC/HEIF decoding
        supportsTransparency = true,
        supportsAnimation = true, // HEIF sequence supported via ImageDecoder
        decoderEngine = "AOSP ImageDecoder / libheif codec",
        licenseNotes = "Standard Android 9+ Platform Decoder"
    )

    val AVIF = ImageFormatCapability(
        formatName = "AVIF",
        primaryMimeType = "image/avif",
        recognizedMimeTypes = setOf("image/avif"),
        fileExtensions = setOf("avif", "avis"),
        supportLevel = FormatSupportLevel.PLATFORM_DEPENDENT,
        minApiLevel = 31, // Android 12 (API 31) introduced native AVIF decoding
        supportsTransparency = true,
        supportsAnimation = true, // AV1 image sequence (avis) on API 31+
        decoderEngine = "AOSP libavif / BitmapFactory",
        licenseNotes = "Standard Android 12+ Platform Decoder"
    )

    val ICO = ImageFormatCapability(
        formatName = "ICO",
        primaryMimeType = "image/x-icon",
        recognizedMimeTypes = setOf("image/x-icon", "image/vnd.microsoft.icon"),
        fileExtensions = setOf("ico", "cur"),
        supportLevel = FormatSupportLevel.PLATFORM_DEPENDENT,
        minApiLevel = 24,
        supportsTransparency = true,
        supportsAnimation = false,
        decoderEngine = "AOSP BitmapFactory (PNG/BMP embedded frames)",
        licenseNotes = "Standard Android Platform Decoder"
    )

    val TIFF = ImageFormatCapability(
        formatName = "TIFF",
        primaryMimeType = "image/tiff",
        recognizedMimeTypes = setOf("image/tiff"),
        fileExtensions = setOf("tif", "tiff"),
        supportLevel = FormatSupportLevel.UNSUPPORTED,
        minApiLevel = Int.MAX_VALUE, // BitmapFactory does not natively decode TIFF without libtiff
        supportsTransparency = true,
        supportsAnimation = false,
        decoderEngine = "None (Requires third-party libtiff native library)",
        licenseNotes = "Not included to prevent APK bloat"
    )

    val JPEG_XL = ImageFormatCapability(
        formatName = "JPEG XL",
        primaryMimeType = "image/jxl",
        recognizedMimeTypes = setOf("image/jxl"),
        fileExtensions = setOf("jxl"),
        supportLevel = FormatSupportLevel.UNSUPPORTED,
        minApiLevel = Int.MAX_VALUE, // Neither AOSP nor Coil natively decode JPEG XL without libjxl
        supportsTransparency = true,
        supportsAnimation = true,
        decoderEngine = "None (Requires third-party libjxl native library)",
        licenseNotes = "Not included to prevent APK bloat"
    )

    val SVG = ImageFormatCapability(
        formatName = "SVG",
        primaryMimeType = "image/svg+xml",
        recognizedMimeTypes = setOf("image/svg+xml"),
        fileExtensions = setOf("svg", "svgz"),
        supportLevel = FormatSupportLevel.UNSUPPORTED,
        minApiLevel = Int.MAX_VALUE,
        supportsTransparency = true,
        supportsAnimation = false,
        decoderEngine = "None (Vector format requiring vector canvas renderer)",
        licenseNotes = "Not included in native raster viewer"
    )

    /**
     * All registered format capabilities in priority order.
     */
    val ALL_CAPABILITIES: List<ImageFormatCapability> = listOf(
        JPEG,
        PNG,
        WEBP,
        GIF,
        BMP,
        WBMP,
        HEIC,
        AVIF,
        ICO,
        TIFF,
        JPEG_XL,
        SVG
    )

    private val MIME_INDEX: Map<String, ImageFormatCapability> = buildMap {
        for (cap in ALL_CAPABILITIES) {
            for (mime in cap.recognizedMimeTypes) {
                put(mime.lowercase(Locale.ROOT), cap)
            }
        }
    }

    private val EXTENSION_INDEX: Map<String, ImageFormatCapability> = buildMap {
        for (cap in ALL_CAPABILITIES) {
            for (ext in cap.fileExtensions) {
                put(ext.lowercase(Locale.ROOT), cap)
            }
        }
    }

    /**
     * Looks up format capability for a given MIME type.
     */
    fun getCapabilityForMimeType(mimeType: String?): ImageFormatCapability? {
        if (mimeType.isNullOrBlank()) return null
        val normalized = mimeType.trim().lowercase(Locale.ROOT).substringBefore(';').trim()
        return MIME_INDEX[normalized]
    }

    /**
     * Looks up format capability for a given file extension.
     */
    fun getCapabilityForExtension(extension: String?): ImageFormatCapability? {
        if (extension.isNullOrBlank()) return null
        val cleanExt = extension.trim().removePrefix(".").lowercase(Locale.ROOT)
        return EXTENSION_INDEX[cleanExt]
    }

    /**
     * Returns all recognized image MIME types.
     */
    fun getRecognizedMimeTypes(): Set<String> = MIME_INDEX.keys

    /**
     * Checks if a MIME type is a recognized image format.
     */
    fun isMimeTypeRecognized(mimeType: String?): Boolean {
        if (mimeType.isNullOrBlank()) return false
        val normalized = mimeType.trim().lowercase(Locale.ROOT).substringBefore(';').trim()
        return MIME_INDEX.containsKey(normalized) || normalized.startsWith("image/")
    }

    /**
     * Evaluates format support status for a given MIME type on the specified Android API level.
     */
    fun getFormatStatus(
        mimeType: String?,
        currentApiLevel: Int = Build.VERSION.SDK_INT
    ): FormatSupportStatus {
        if (mimeType.isNullOrBlank()) {
            return FormatSupportStatus.NotAnImage(null)
        }

        val normalized = mimeType.trim().lowercase(Locale.ROOT).substringBefore(';').trim()
        val capability = MIME_INDEX[normalized]

        if (capability == null) {
            return if (normalized.startsWith("image/")) {
                FormatSupportStatus.Unsupported(
                    capability = null,
                    reason = "Unrecognized image format '$normalized'."
                )
            } else {
                FormatSupportStatus.NotAnImage(normalized)
            }
        }

        return when (capability.supportLevel) {
            FormatSupportLevel.SUPPORTED_STATIC -> {
                FormatSupportStatus.Supported(capability, isAnimated = false)
            }

            FormatSupportLevel.SUPPORTED_ANIMATED -> {
                val animatedSupported = isAnimationSupported(normalized, currentApiLevel)
                FormatSupportStatus.Supported(capability, isAnimated = animatedSupported)
            }

            FormatSupportLevel.PLATFORM_DEPENDENT -> {
                if (currentApiLevel >= capability.minApiLevel) {
                    val animatedSupported = capability.supportsAnimation && currentApiLevel >= 28
                    FormatSupportStatus.Supported(capability, isAnimated = animatedSupported)
                } else {
                    val requiredAndroid = when (capability.minApiLevel) {
                        28 -> "Android 9 (Pie, API 28)"
                        31 -> "Android 12 (API 31)"
                        else -> "API ${capability.minApiLevel}"
                    }
                    FormatSupportStatus.RequiresNewerAndroid(
                        capability = capability,
                        requiredApi = capability.minApiLevel,
                        currentApi = currentApiLevel,
                        userFriendlyMessage = "${capability.formatName} requires $requiredAndroid or newer. Current device is API $currentApiLevel."
                    )
                }
            }

            FormatSupportLevel.UNSUPPORTED -> {
                FormatSupportStatus.Unsupported(
                    capability = capability,
                    reason = "${capability.formatName} format is not natively supported by Android platform decoders."
                )
            }
        }
    }

    /**
     * Checks if a format is supported on the target Android API level.
     */
    fun isSupportedOnPlatform(
        mimeType: String?,
        currentApiLevel: Int = Build.VERSION.SDK_INT
    ): Boolean {
        return when (getFormatStatus(mimeType, currentApiLevel)) {
            is FormatSupportStatus.Supported -> true
            else -> false
        }
    }

    /**
     * Checks if animated playback is supported for the format on the target API level.
     */
    fun isAnimationSupported(
        mimeType: String?,
        currentApiLevel: Int = Build.VERSION.SDK_INT
    ): Boolean {
        val capability = getCapabilityForMimeType(mimeType) ?: return false
        if (!capability.supportsAnimation) return false

        return when (capability) {
            GIF -> true // Coil supports GIF across all API levels (ImageDecoder on 28+, GifDecoder on 24-27)
            WEBP -> currentApiLevel >= 28 // Animated WebP via ImageDecoder
            HEIC -> currentApiLevel >= 28
            AVIF -> currentApiLevel >= 31
            else -> false
        }
    }

    /**
     * Checks if the format natively supports an alpha/transparency channel.
     */
    fun supportsTransparency(mimeType: String?): Boolean {
        val capability = getCapabilityForMimeType(mimeType) ?: return false
        return capability.supportsTransparency
    }

    /**
     * Returns a human-readable explanation when a format is unsupported.
     */
    fun getUnsupportedReason(
        mimeType: String?,
        currentApiLevel: Int = Build.VERSION.SDK_INT
    ): String {
        return when (val status = getFormatStatus(mimeType, currentApiLevel)) {
            is FormatSupportStatus.Supported -> "Format is fully supported."
            is FormatSupportStatus.RequiresNewerAndroid -> status.userFriendlyMessage
            is FormatSupportStatus.Unsupported -> status.reason
            is FormatSupportStatus.NotAnImage -> "The file is not a supported image format."
        }
    }
}
