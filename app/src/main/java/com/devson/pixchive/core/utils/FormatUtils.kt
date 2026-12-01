package com.devson.pixchive.core.utils

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object FormatUtils {

    private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

    // DateTimeFormatter is immutable and thread-safe, avoiding ThreadLocal<SimpleDateFormat> and Calendar allocations
    private val dateFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM dd, yyyy", Locale.getDefault())

    private val dateTimeFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm", Locale.getDefault())

    private val monthDayFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM d", Locale.getDefault())

    private val monthYearFormatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault())

    /**
     * Formats bytes into a clean, human-readable file size string.
     * Examples: 0 B, 500 B, 145 KB, 145 MB, 1.2 GB
     */
    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        if (bytes < 1024L) return "$bytes B"

        var value = bytes.toDouble()
        var unitIndex = 0
        while (value >= 1024.0 && unitIndex < UNITS.size - 1) {
            value /= 1024.0
            unitIndex++
        }
        val formatted = String.format(Locale.US, "%.1f", value)
        val trimmed = if (formatted.endsWith(".0")) formatted.dropLast(2) else formatted
        return "$trimmed ${UNITS[unitIndex]}"
    }

    /**
     * Thread-safe date formatting using immutable DateTimeFormatter.
     * Supports both millisecond and second timestamps automatically.
     */
    fun formatDate(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val tsSeconds = if (timestamp > 100_000_000_000L) timestamp / 1000L else timestamp
        return Instant.ofEpochSecond(tsSeconds)
            .atZone(ZoneId.systemDefault())
            .format(dateFormatter)
    }

    /**
     * Thread-safe date-time formatting using immutable DateTimeFormatter.
     * Supports both millisecond and second timestamps automatically.
     */
    fun formatDateTime(timestamp: Long): String {
        if (timestamp <= 0L) return ""
        val tsSeconds = if (timestamp > 100_000_000_000L) timestamp / 1000L else timestamp
        return Instant.ofEpochSecond(tsSeconds)
            .atZone(ZoneId.systemDefault())
            .format(dateTimeFormatter)
    }

    /**
     * High performance sticky date header label computation.
     * Uses java.time.LocalDate and immutable DateTimeFormatters to avoid Calendar/Date allocations
     * inside Paging 3 separator pipelines.
     */
    fun getDateHeaderLabel(timestampSeconds: Long): String {
        if (timestampSeconds <= 0L) return "Undated"
        val tsSeconds = if (timestampSeconds > 100_000_000_000L) timestampSeconds / 1000L else timestampSeconds
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val targetDate = Instant.ofEpochSecond(tsSeconds).atZone(zone).toLocalDate()

        return when {
            targetDate == today -> "Today"
            targetDate == today.minusDays(1) -> "Yesterday"
            targetDate.year == today.year -> targetDate.format(monthDayFormatter)
            else -> targetDate.format(monthYearFormatter)
        }
    }
}
