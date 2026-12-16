package com.yfilemanager.app.core.model

import android.net.Uri
import androidx.compose.runtime.Immutable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

@Immutable
data class FileItem(
    val id: String,
    val name: String,
    val path: String,
    val uri: Uri? = null,
    val size: Long = 0L,
    val lastModified: Long = 0L,
    val isDirectory: Boolean = false,
    val mimeType: String? = null,
    val childCount: Int? = null,
    val isHidden: Boolean = name.startsWith("."),
    val dateAdded: Long = 0L
) {
    val extension: String
        get() = if (isDirectory) "" else name.substringAfterLast('.', "").lowercase()

    val category: FileCategory
        get() = if (isDirectory) FileCategory.DOCUMENTS else FileCategory.fromExtension(extension)

    val formattedSize: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (isDirectory) {
            when (childCount) {
                null -> "Folder"
                1 -> "1 item"
                else -> "$childCount items"
            }
        } else {
            formatSizeBytes(size)
        }
    }

    val formattedDate: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (lastModified <= 0L) "" else formatTimestamp(lastModified)
    }

    companion object {
        private val UNITS = arrayOf("B", "KB", "MB", "GB", "TB")

        private val DATE_FORMATTER: ThreadLocal<SimpleDateFormat> =
            object : ThreadLocal<SimpleDateFormat>() {
                override fun initialValue(): SimpleDateFormat {
                    return SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
                }
            }

        fun formatSizeBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 B"
            if (bytes < 1024L) return "$bytes B"
            val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, UNITS.size - 1)
            val value = bytes / 1024.0.pow(digitGroups.toDouble())
            return String.format(Locale.US, "%.1f %s", value, UNITS[digitGroups])
        }

        fun formatTimestamp(epochMillis: Long): String {
            if (epochMillis <= 0L) return ""
            return DATE_FORMATTER.get()?.format(Date(epochMillis)).orEmpty()
        }
    }
}
