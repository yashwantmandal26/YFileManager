package com.yfilemanager.app.core.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

enum class FileCategory(
    val title: String,
    val icon: ImageVector,
    val accentColor: Color,
    val extensions: Set<String>
) {
    IMAGES(
        title = "Images",
        icon = Icons.Rounded.Image,
        accentColor = Color(0xFFA855F7), // Violet
        extensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "svg")
    ),
    VIDEOS(
        title = "Videos",
        icon = Icons.Rounded.Videocam,
        accentColor = Color(0xFFF43F5E), // Rose
        extensions = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv")
    ),
    AUDIO(
        title = "Audio",
        icon = Icons.Rounded.MusicNote,
        accentColor = Color(0xFFF59E0B), // Amber
        extensions = setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus")
    ),
    DOCUMENTS(
        title = "Documents",
        icon = Icons.Rounded.Description,
        accentColor = Color(0xFF3B82F6), // Blue
        extensions = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv")
    ),
    DOWNLOADS(
        title = "Downloads",
        icon = Icons.Rounded.Download,
        accentColor = Color(0xFF10B981), // Emerald
        extensions = emptySet()
    ),
    APKS(
        title = "APKs",
        icon = Icons.Rounded.Android,
        accentColor = Color(0xFF22C55E), // Green
        extensions = setOf("apk", "apks", "xapk", "apkm")
    ),
    ARCHIVES(
        title = "Archives",
        icon = Icons.Rounded.FolderZip,
        accentColor = Color(0xFFF97316), // Orange
        extensions = setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz")
    ),
    RECENT(
        title = "Recent",
        icon = Icons.Rounded.Schedule,
        accentColor = Color(0xFF06B6D4), // Cyan
        extensions = emptySet()
    );

    companion object {
        fun fromExtension(ext: String): FileCategory {
            val lower = ext.lowercase()
            return values().firstOrNull { it.extensions.contains(lower) } ?: DOCUMENTS
        }
    }
}
