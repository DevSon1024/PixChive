package com.devson.pixchive.feature.gallery.intent

import android.content.ClipData
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Parcelable
import com.devson.pixchive.core.utils.ImageMimeTypeResolver

/**
 * Robust Intent processor for incoming external image intents (VIEW, SEND, SEND_MULTIPLE).
 *
 * Extracts URIs safely, deduplicates while strictly preserving sender order,
 * reads permission flags, and handles malformed or missing URIs gracefully.
 */
object ExternalImageIntentProcessor {

    data class ProcessedIntent(
        val action: String?,
        val uris: List<Uri>,
        val permissionFlags: Int,
        val isExplicitImageIntent: Boolean
    )

    /**
     * Checks if the intent action and MIME type qualify as an image-viewing or image-sharing intent.
     */
    fun isImageIntent(action: String?, type: String?): Boolean {
        return when (action) {
            Intent.ACTION_VIEW -> {
                type == null || ImageMimeTypeResolver.isImageMimeType(type) || type == "*/*"
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                type == null || ImageMimeTypeResolver.isImageMimeType(type) || type == "*/*"
            }
            else -> false
        }
    }

    /**
     * Safely processes an incoming Intent and extracts all valid image URIs in preserved order
     * without duplicates.
     */
    fun process(intent: Intent?): ProcessedIntent {
        if (intent == null) {
            return ProcessedIntent(
                action = null,
                uris = emptyList(),
                permissionFlags = 0,
                isExplicitImageIntent = false
            )
        }

        val action = intent.action
        val flags = intent.flags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        )

        if (!isImageIntent(action, intent.type)) {
            return ProcessedIntent(
                action = action,
                uris = emptyList(),
                permissionFlags = flags,
                isExplicitImageIntent = false
            )
        }

        val rawUris = mutableListOf<Uri?>()

        when (action) {
            Intent.ACTION_VIEW -> {
                // 1. Primary: intent.data
                rawUris.add(intent.data)
                // 2. ClipData fallback
                extractUrisFromClipData(intent.clipData, rawUris)
                // 3. EXTRA_STREAM fallback
                extractExtraStreamUris(intent, rawUris)
            }
            Intent.ACTION_SEND -> {
                // 1. Primary: EXTRA_STREAM
                extractExtraStreamUris(intent, rawUris)
                // 2. ClipData fallback
                extractUrisFromClipData(intent.clipData, rawUris)
                // 3. intent.data fallback
                rawUris.add(intent.data)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                // 1. Primary: EXTRA_STREAM (ArrayList<Uri>)
                extractExtraStreamUris(intent, rawUris)
                // 2. ClipData fallback
                extractUrisFromClipData(intent.clipData, rawUris)
            }
        }

        val orderedUris = deduplicateUris(rawUris)

        return ProcessedIntent(
            action = action,
            uris = orderedUris,
            permissionFlags = flags,
            isExplicitImageIntent = true
        )
    }

    /**
     * Deduplicates a list of URIs while strictly preserving the sender's original order.
     */
    fun deduplicateUris(rawUris: List<Uri?>): List<Uri> {
        val seen = HashSet<String>()
        val orderedUris = mutableListOf<Uri>()

        for (candidate in rawUris) {
            if (candidate != null && isValidUri(candidate)) {
                val key = try { candidate.toString().trim() } catch (_: Exception) { "" }
                if (key.isNotEmpty() && seen.add(key)) {
                    orderedUris.add(candidate)
                }
            }
        }
        return orderedUris
    }

    /**
     * Deduplicates a list of URI strings while strictly preserving the sender's original order.
     */
    fun deduplicateUriStrings(rawUris: List<String?>): List<String> {
        val seen = HashSet<String>()
        val ordered = mutableListOf<String>()

        for (candidate in rawUris) {
            if (candidate != null && isValidUriString(candidate)) {
                val clean = candidate.trim()
                if (clean.isNotEmpty() && seen.add(clean)) {
                    ordered.add(clean)
                }
            }
        }
        return ordered
    }

    /**
     * Checks if a URI string is well-formed and uses a supported scheme (content, file, or android.resource).
     */
    fun isValidUriString(uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val clean = uriString.trim()
        val scheme = clean.substringBefore("://", "").lowercase()
        return scheme == "content" || scheme == "file" || scheme == "android.resource"
    }

    /**
     * Checks if a URI is well-formed and uses a supported scheme.
     */
    fun isValidUri(uri: Uri?): Boolean {
        if (uri == null || uri == Uri.EMPTY) return false
        val uriStr = try { uri.toString().trim() } catch (_: Exception) { "" }
        if (isValidUriString(uriStr)) return true

        val scheme = try { uri.scheme?.lowercase() } catch (_: Exception) { null }
        return scheme == ContentResolver.SCHEME_CONTENT ||
               scheme == ContentResolver.SCHEME_FILE ||
               scheme == ContentResolver.SCHEME_ANDROID_RESOURCE
    }

    private fun extractUrisFromClipData(clipData: ClipData?, outList: MutableList<Uri?>) {
        if (clipData == null) return
        val count = clipData.itemCount
        for (i in 0 until count) {
            val item = clipData.getItemAt(i)
            if (item != null) {
                outList.add(item.uri)
            }
        }
    }

    private fun extractExtraStreamUris(intent: Intent, outList: MutableList<Uri?>) {
        val extras: Bundle = intent.extras ?: return
        if (!extras.containsKey(Intent.EXTRA_STREAM)) return

        try {
            val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
            }
            if (list != null && list.isNotEmpty()) {
                outList.addAll(list)
                return
            }
        } catch (_: Exception) {
            // Not an ArrayList
        }

        try {
            val single = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Parcelable>(Intent.EXTRA_STREAM) as? Uri
            }
            if (single != null) {
                outList.add(single)
                return
            }
        } catch (_: Exception) {
            // Not a single Uri
        }

        try {
            val stringExtra = extras.getString(Intent.EXTRA_STREAM)
            if (!stringExtra.isNullOrBlank()) {
                outList.add(Uri.parse(stringExtra))
            }
        } catch (_: Exception) {
            // Not a string
        }
    }

    /**
     * Attempts to take persistable URI permission if offered by the sending app.
     */
    fun tryTakePersistableUriPermissions(context: Context, uris: List<Uri>, flags: Int) {
        if ((flags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION) == 0) return
        val readWriteFlags = flags and (
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        )
        val resolver = context.contentResolver
        for (uri in uris) {
            if (uri.scheme == ContentResolver.SCHEME_CONTENT) {
                try {
                    resolver.takePersistableUriPermission(uri, readWriteFlags)
                } catch (_: SecurityException) {
                    // Ignored if provider does not allow persistable grants
                }
            }
        }
    }
}
