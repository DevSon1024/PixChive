package com.devson.pixchive.core.utils

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import java.io.InputStream
import java.util.Locale

/**
 * Central MIME type and image format resolver for PixChive.
 *
 * Implements strict format verification, extension fallback, magic bytes sniffing,
 * normalization, and platform-specific decoder capability checks.
 */
object ImageMimeTypeResolver {

    /**
     * Map of common non-standard or legacy MIME aliases to standard MIME types.
     */
    private val MIME_TYPE_NORMALIZATION_MAP = mapOf(
        "image/jpg" to "image/jpeg",
        "image/pjpeg" to "image/jpeg",
        "image/x-png" to "image/png",
        "image/x-bmp" to "image/bmp",
        "image/x-ms-bmp" to "image/bmp",
        "image/vnd.wap.wbmp" to "image/vnd.wap.wbmp",
        "image/heic-sequence" to "image/heic",
        "image/heif-sequence" to "image/heif",
        "image/x-icon" to "image/x-icon",
        "image/vnd.microsoft.icon" to "image/x-icon",
        "image/x-adobe-dng" to "image/x-adobe-dng"
    )

    /**
     * High-reliability extension-to-MIME fallback mapping for image types.
     */
    private val EXTENSION_TO_MIME_MAP = mapOf(
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "jpe" to "image/jpeg",
        "jif" to "image/jpeg",
        "jfif" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "bmp" to "image/bmp",
        "dib" to "image/bmp",
        "wbmp" to "image/vnd.wap.wbmp",
        "heic" to "image/heic",
        "heif" to "image/heif",
        "avif" to "image/avif",
        "avis" to "image/avif",
        "ico" to "image/x-icon",
        "cur" to "image/x-icon",
        "tif" to "image/tiff",
        "tiff" to "image/tiff",
        "svg" to "image/svg+xml",
        "svgz" to "image/svg+xml",
        "dng" to "image/x-adobe-dng",
        "cr2" to "image/x-canon-cr2",
        "cr3" to "image/x-canon-cr3",
        "nef" to "image/x-nikon-nef",
        "arw" to "image/x-sony-arw",
        "rw2" to "image/x-panasonic-rw2",
        "orf" to "image/x-olympus-orf",
        "pef" to "image/x-pentax-pef",
        "raf" to "image/x-fuji-raf"
    )

    /**
     * Normalizes a raw MIME type string by trimming whitespace, lowercasing,
     * stripping parameters (e.g., charset), and resolving known aliases.
     */
    fun normalizeMimeType(mimeType: String?): String? {
        if (mimeType.isNullOrBlank()) return null
        val cleaned = mimeType.trim().lowercase(Locale.ROOT).substringBefore(';').trim()
        if (cleaned.isEmpty()) return null
        return MIME_TYPE_NORMALIZATION_MAP[cleaned] ?: cleaned
    }

    /**
     * Checks if the given MIME type represents an image.
     */
    fun isImageMimeType(mimeType: String?): Boolean {
        val normalized = normalizeMimeType(mimeType) ?: return false
        return normalized.startsWith("image/")
    }

    /**
     * Looks up the MIME type for a given file extension.
     */
    fun getMimeTypeFromExtension(extension: String?): String? {
        if (extension.isNullOrBlank()) return null
        val cleanExt = extension.trim().removePrefix(".").lowercase(Locale.ROOT)
        if (cleanExt.isEmpty()) return null

        val mapped = EXTENSION_TO_MIME_MAP[cleanExt]
        if (mapped != null) return mapped

        val systemMime = try {
            MimeTypeMap.getSingleton()?.getMimeTypeFromExtension(cleanExt)
        } catch (_: Exception) {
            null
        }
        return normalizeMimeType(systemMime)
    }

    /**
     * Extracts the extension from a file name or path.
     */
    fun extractExtension(fileNameOrPath: String?): String? {
        if (fileNameOrPath.isNullOrBlank()) return null
        val clean = fileNameOrPath.substringBefore('?').substringBefore('#')
        val lastSegment = clean.substringAfterLast('/', clean)
        val ext = lastSegment.substringAfterLast('.', "")
        return if (ext.isNotEmpty() && ext != lastSegment) ext.lowercase(Locale.ROOT) else null
    }

    /**
     * Sniffs the image format from an InputStream by inspecting magic bytes.
     * Reads up to 32 bytes from the stream.
     */
    fun sniffImageMimeType(inputStream: InputStream): String? {
        val header = ByteArray(32)
        val bytesRead = try {
            inputStream.read(header, 0, header.size)
        } catch (_: Exception) {
            return null
        }
        if (bytesRead < 3) return null

        // JPEG: FF D8 FF
        if (header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()) {
            return "image/jpeg"
        }

        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (bytesRead >= 8 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte() &&
            header[4] == 0x0D.toByte() && header[5] == 0x0A.toByte() &&
            header[6] == 0x1A.toByte() && header[7] == 0x0A.toByte()
        ) {
            return "image/png"
        }

        // GIF: GIF87a or GIF89a ("GIF8")
        if (bytesRead >= 6 &&
            header[0] == 0x47.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x38.toByte()
        ) {
            return "image/gif"
        }

        // BMP: "BM" (0x42, 0x4D)
        if (header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()) {
            return "image/bmp"
        }

        // WebP: RIFF [4 bytes size] WEBP
        if (bytesRead >= 12 &&
            header[0] == 0x52.toByte() && header[1] == 0x49.toByte() &&
            header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
            header[8] == 0x57.toByte() && header[9] == 0x45.toByte() &&
            header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
        ) {
            return "image/webp"
        }

        // HEIF / AVIF: [bytes 4..7] == "ftyp"
        if (bytesRead >= 12 &&
            header[4] == 0x66.toByte() && header[5] == 0x74.toByte() &&
            header[6] == 0x79.toByte() && header[7] == 0x70.toByte()
        ) {
            val brand = String(header, 8, 4, Charsets.US_ASCII).lowercase(Locale.ROOT)
            return when {
                brand.startsWith("avif") || brand.startsWith("avis") -> "image/avif"
                brand.startsWith("heic") || brand.startsWith("heix") ||
                    brand.startsWith("mif1") || brand.startsWith("msf1") -> "image/heic"
                else -> "image/heif"
            }
        }

        // TIFF: "II*\0" (little-endian) or "MM\0*" (big-endian)
        if (bytesRead >= 4 && (
            (header[0] == 0x49.toByte() && header[1] == 0x49.toByte() && header[2] == 0x2A.toByte() && header[3] == 0x00.toByte()) ||
            (header[0] == 0x4D.toByte() && header[1] == 0x4D.toByte() && header[2] == 0x00.toByte() && header[3] == 0x2A.toByte())
        )) {
            return "image/tiff"
        }

        // ICO: 00 00 01 00
        if (bytesRead >= 4 &&
            header[0] == 0x00.toByte() && header[1] == 0x00.toByte() &&
            header[2] == 0x01.toByte() && header[3] == 0x00.toByte()
        ) {
            return "image/x-icon"
        }

        return null
    }

    /**
     * Resolves the MIME type of a URI by querying ContentResolver.getType,
     * falling back to extension matching, and sniffing stream magic bytes if accessible.
     */
    fun resolveMimeType(context: Context, uri: Uri): String? {
        val resolver = context.contentResolver

        // 1. ContentResolver.getType(uri)
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                val type = resolver.getType(uri)
                val normalized = normalizeMimeType(type)
                if (normalized != null && normalized != "application/octet-stream" && normalized != "*/*") {
                    return normalized
                }
            } catch (_: Exception) {
                // Ignore permission or remote provider exceptions at this stage
            }
        }

        // 2. Query DISPLAY_NAME for extension lookup (if content:// URI)
        if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
            try {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIndex != -1) {
                            val displayName = cursor.getString(nameIndex)
                            val ext = extractExtension(displayName)
                            val mime = getMimeTypeFromExtension(ext)
                            if (mime != null) return mime
                        }
                    }
                }
            } catch (_: Exception) {
                // Fall through to path resolution
            }
        }

        // 3. Extension from URI path or segment
        val pathExt = extractExtension(uri.lastPathSegment ?: uri.path)
        val extMime = getMimeTypeFromExtension(pathExt)
        if (extMime != null) {
            return extMime
        }

        // 4. Fallback to stream header sniffing
        try {
            resolver.openInputStream(uri)?.use { stream ->
                val sniffed = sniffImageMimeType(stream)
                if (sniffed != null) return sniffed
            }
        } catch (_: Exception) {
            // Cannot read stream
        }

        return null
    }

    /**
     * Checks if the device's Android OS version has native decoder support for the format.
     * Prevents falsely promising decoder support for newer formats on older Android versions.
     */
    fun isPlatformDecoderSupported(mimeType: String?): Boolean {
        val normalized = normalizeMimeType(mimeType) ?: return false
        return when (normalized) {
            "image/jpeg", "image/png", "image/gif", "image/bmp", "image/vnd.wap.wbmp" -> true
            "image/webp" -> true
            "image/heic", "image/heif" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            "image/avif" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            "image/x-adobe-dng" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
            "image/x-icon" -> true
            "image/tiff" -> false // BitmapFactory does not natively decode TIFF without external library
            "image/svg+xml" -> false // Standard Android BitmapFactory does not decode SVG without SVG library
            else -> false
        }
    }

    /**
     * Result of validating an image URI.
     */
    sealed interface ValidationResult {
        data class Valid(val mimeType: String) : ValidationResult
        data class UnsupportedPlatformFormat(val mimeType: String, val reason: String) : ValidationResult
        data class NotAnImage(val detectedMimeType: String?) : ValidationResult
        data class PermissionDenied(val message: String) : ValidationResult
        data class FileNotFound(val message: String) : ValidationResult
        data class Unreadable(val message: String) : ValidationResult
    }

    /**
     * Validates whether a URI is a readable, decodable image.
     */
    fun validateImageUri(context: Context, uri: Uri): ValidationResult {
        val resolver = context.contentResolver

        // 1. Check readability & test opening input stream
        val stream = try {
            resolver.openInputStream(uri)
        } catch (e: SecurityException) {
            return ValidationResult.PermissionDenied(e.message ?: "Permission denied")
        } catch (e: java.io.FileNotFoundException) {
            return ValidationResult.FileNotFound(e.message ?: "File not found")
        } catch (e: Exception) {
            return ValidationResult.Unreadable(e.message ?: "Failed to open stream")
        }

        if (stream == null) {
            return ValidationResult.FileNotFound("Stream is null")
        }

        // 2. Sniff stream header or resolve MIME type
        val sniffedMime = try {
            stream.use { sniffImageMimeType(it) }
        } catch (_: Exception) {
            null
        }

        val resolvedMime = sniffedMime ?: resolveMimeType(context, uri)

        if (resolvedMime == null || !isImageMimeType(resolvedMime)) {
            return ValidationResult.NotAnImage(resolvedMime)
        }

        if (!isPlatformDecoderSupported(resolvedMime)) {
            val minVersion = when (resolvedMime) {
                "image/avif" -> "Android 12 (API 31)"
                "image/heic", "image/heif" -> "Android 9 (API 28)"
                else -> "a newer Android version"
            }
            return ValidationResult.UnsupportedPlatformFormat(
                resolvedMime,
                "Format '$resolvedMime' requires $minVersion. Current version is Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})."
            )
        }

        return ValidationResult.Valid(resolvedMime)
    }
}
