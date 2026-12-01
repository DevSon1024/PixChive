package com.devson.pixchive.core.utils

import android.content.Context
import android.content.pm.ApplicationInfo
import android.net.Uri
import android.util.Log

/**
 * Lightweight performance instrumentation and timing diagnostics for image viewing.
 * Logs are enabled exclusively in debug builds with zero overhead in release.
 */
object ViewerPerformanceTracker {
    private const val TAG = "ViewerPerf"

    @Volatile
    var isDebugEnabled: Boolean = true

    private var intentReceptionTimestamp: Long = 0L
    private var isFirstImageRendered: Boolean = false
    private var lastPageChangeTimestamp: Long = 0L

    /**
     * Initializes debug logging state from application context.
     */
    fun init(context: Context) {
        isDebugEnabled = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
    }

    /**
     * Records the start of an external image intent handling flow.
     */
    fun onIntentReceived(timestamp: Long = System.currentTimeMillis()) {
        intentReceptionTimestamp = timestamp
        isFirstImageRendered = false
        if (isDebugEnabled) {
            Log.d(TAG, "External intent received at $timestamp")
        }
    }

    /**
     * Records the moment the first requested image has finished decoding and becomes visible.
     */
    fun onFirstImageVisible(uri: Uri) {
        if (!isFirstImageRendered && intentReceptionTimestamp > 0L) {
            val totalLatency = System.currentTimeMillis() - intentReceptionTimestamp
            isFirstImageRendered = true
            if (isDebugEnabled) {
                Log.d(TAG, "TimeToFirstImageVisible: ${totalLatency}ms for $uri")
            }
        }
    }

    /**
     * Records the decode latency for an individual image request.
     */
    fun recordDecodeDuration(uri: Uri, durationMs: Long) {
        if (isDebugEnabled) {
            Log.d(TAG, "ImageDecodeDuration: ${durationMs}ms for $uri")
        }
    }

    /**
     * Records the start of a page-to-page navigation transition.
     */
    fun onPageNavigationStarted(fromPage: Int, toPage: Int) {
        lastPageChangeTimestamp = System.currentTimeMillis()
    }

    /**
     * Records the completion of a page navigation transition.
     */
    fun onPageNavigationCompleted(toPage: Int) {
        if (lastPageChangeTimestamp > 0L) {
            val latency = System.currentTimeMillis() - lastPageChangeTimestamp
            lastPageChangeTimestamp = 0L
            if (isDebugEnabled) {
                Log.d(TAG, "PageNavigationLatency: ${latency}ms to page $toPage")
            }
        }
    }

    /**
     * Records thumbnail loading latency for the filmstrip or grid.
     */
    fun recordThumbnailAvailability(uri: Uri, durationMs: Long) {
        if (isDebugEnabled) {
            Log.d(TAG, "ThumbnailAvailability: ${durationMs}ms for $uri")
        }
    }

    /**
     * Logs current heap memory utilization under repeated navigation.
     */
    fun logMemorySnapshot(contextTag: String = "Viewer") {
        if (isDebugEnabled) {
            val runtime = Runtime.getRuntime()
            val usedMemMb = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024)
            val maxMemMb = runtime.maxMemory() / (1024 * 1024)
            Log.d(TAG, "[$contextTag] Memory: ${usedMemMb}MB used / ${maxMemMb}MB max")
        }
    }

    internal fun resetForTesting() {
        intentReceptionTimestamp = 0L
        isFirstImageRendered = false
        lastPageChangeTimestamp = 0L
        isDebugEnabled = true
    }

    internal fun isFirstImageRenderedForTesting(): Boolean = isFirstImageRendered
    internal fun getIntentReceptionTimestampForTesting(): Long = intentReceptionTimestamp
}
