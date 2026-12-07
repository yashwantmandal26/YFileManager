package com.yfilemanager.app.core.model

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

@Immutable
data class StorageInfo(
    val totalBytes: Long,
    val freeBytes: Long,
    val usedBytes: Long = (totalBytes - freeBytes).coerceAtLeast(0L)
) {
    val usedPercentage: Float
        get() = if (totalBytes > 0) (usedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f

    val formattedTotal: String get() = formatBytes(totalBytes)
    val formattedUsed: String get() = formatBytes(usedBytes)
    val formattedFree: String get() = formatBytes(freeBytes)

    companion object {
        private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            if (bytes < 1024L) return "$bytes B"
            val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, UNITS.size - 1)
            val value = bytes / 1024.0.pow(digitGroups.toDouble())
            return String.format(Locale.US, "%.1f %s", value, UNITS[digitGroups])
        }
    }
}
