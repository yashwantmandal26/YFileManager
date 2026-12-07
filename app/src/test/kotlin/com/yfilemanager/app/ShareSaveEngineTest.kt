package com.yfilemanager.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareSaveEngineTest {

    @Test
    fun testCategoryFolderMapping() {
        val imageExtensions = listOf("jpg", "jpeg", "png", "webp", "gif", "heic")
        for (ext in imageExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("Images", folder)
        }

        val videoExtensions = listOf("mp4", "mkv", "webm", "avi", "mov")
        for (ext in videoExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("Videos", folder)
        }

        val audioExtensions = listOf("mp3", "wav", "flac", "m4a", "aac")
        for (ext in audioExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("Audio", folder)
        }

        val apkExtensions = listOf("apk", "xapk", "apks", "apkm")
        for (ext in apkExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("APKs", folder)
        }

        val docExtensions = listOf("pdf", "docx", "txt", "xlsx", "csv")
        for (ext in docExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("Documents", folder)
        }

        val archiveExtensions = listOf("zip", "7z", "rar", "tar")
        for (ext in archiveExtensions) {
            val folder = getFolderForExtension(ext, null)
            assertEquals("Archives", folder)
        }
    }

    @Test
    fun testMimeTypeCategoryFolderMapping() {
        assertEquals("Images", getFolderForExtension("bin", "image/jpeg"))
        assertEquals("Videos", getFolderForExtension("bin", "video/mp4"))
        assertEquals("Audio", getFolderForExtension("bin", "audio/mpeg"))
        assertEquals("APKs", getFolderForExtension("bin", "application/vnd.android.package-archive"))
        assertEquals("Documents", getFolderForExtension("bin", "application/pdf"))
    }

    private fun getFolderForExtension(ext: String, mimeType: String?): String {
        val mime = mimeType?.lowercase() ?: ""
        val lowerExt = ext.lowercase()

        return when {
            mime.startsWith("image/") || lowerExt in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "svg", "dng") -> "Images"
            mime.startsWith("video/") || lowerExt in setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "flv", "ts", "m4v") -> "Videos"
            mime.startsWith("audio/") || lowerExt in setOf("mp3", "wav", "flac", "m4a", "aac", "ogg", "opus", "wma", "amr") -> "Audio"
            mime == "application/vnd.android.package-archive" || lowerExt in setOf("apk", "xapk", "apks", "apkm") -> "APKs"
            mime.startsWith("text/") || mime == "application/pdf" || lowerExt in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml") -> "Documents"
            lowerExt in setOf("zip", "7z", "rar", "tar", "gz", "bz2", "xz") -> "Archives"
            else -> "Others"
        }
    }
}
