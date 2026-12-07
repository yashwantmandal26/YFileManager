package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.cleaner.CategoryCleanupResult
import com.yfilemanager.app.data.cleaner.CleanupCategory
import com.yfilemanager.app.data.cleaner.CleanupScanState
import com.yfilemanager.app.data.cleaner.DuplicateGroup
import com.yfilemanager.app.data.cleaner.ScanProgress
import com.yfilemanager.app.data.cleaner.ScanStatus
import com.yfilemanager.app.data.cleaner.StorageCleanerEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CleanupScanStateTest {

    @Test
    fun mapsExtensionsToCleanupCategoriesAccurately() {
        assertEquals(
            CleanupCategory.IMAGES,
            StorageCleanerEngine.mapItemToCleanupCategory(FileItem(id = "1", name = "photo.jpg", path = "/photo.jpg"))
        )
        assertEquals(
            CleanupCategory.VIDEOS,
            StorageCleanerEngine.mapItemToCleanupCategory(FileItem(id = "2", name = "clip.mp4", path = "/clip.mp4"))
        )
        assertEquals(
            CleanupCategory.DOCUMENTS,
            StorageCleanerEngine.mapItemToCleanupCategory(FileItem(id = "3", name = "report.pdf", path = "/report.pdf"))
        )
        assertEquals(
            CleanupCategory.MISCELLANEOUS,
            StorageCleanerEngine.mapItemToCleanupCategory(FileItem(id = "4", name = "installer.apk", path = "/installer.apk"))
        )
        assertEquals(
            CleanupCategory.MISCELLANEOUS,
            StorageCleanerEngine.mapItemToCleanupCategory(FileItem(id = "5", name = "EmptyDir", path = "/EmptyDir", isDirectory = true))
        )
    }

    @Test
    fun buildsCategoryBucketsAndReclaimableTotalsCorrectly() {
        val dupA = FileItem(id = "a", name = "img1.jpg", path = "/a/img1.jpg", size = 500_000L)
        val dupB = FileItem(id = "b", name = "img1_copy.jpg", path = "/b/img1_copy.jpg", size = 500_000L)
        val dupGroup = DuplicateGroup(hash = "abc", size = 500_000L, files = listOf(dupA, dupB))

        val waImg = FileItem(id = "w", name = "sent.jpg", path = "/wa/sent.jpg", size = 200_000L)
        val largeImg = FileItem(id = "l", name = "raw_scan.png", path = "/raw_scan.png", size = 120_000_000L)

        val result = StorageCleanerEngine.buildCategoryResult(
            category = CleanupCategory.IMAGES,
            waItems = listOf(waImg),
            largeFiles = listOf(largeImg),
            oldDownloads = emptyList(),
            duplicateGroups = listOf(dupGroup),
            emptyFolders = emptyList()
        )

        assertEquals(3, result.buckets.size)
        // Reclaimable sums defaultSelected buckets (duplicates 500k + WhatsApp 200k), excluding large files (not defaultSelected)
        assertEquals(700_000L, result.totalReclaimableBytes)
        assertTrue(result.buckets.any { it.id == "IMAGES_duplicates" && it.duplicateGroups.size == 1 })
        assertTrue(result.buckets.any { it.id == "IMAGES_whatsapp" })
        assertTrue(result.buckets.any { it.id == "IMAGES_large" && !it.defaultSelected })
    }

    @Test
    fun cleanupScanStateAggregatesReclaimableBytesAcrossCategories() {
        val state = CleanupScanState(
            status = ScanStatus.PARTIAL,
            progress = ScanProgress(fraction = 0.5f, stageLabel = "Images analyzed", completedCategories = 1),
            categories = mapOf(
                CleanupCategory.IMAGES to CategoryCleanupResult(CleanupCategory.IMAGES, totalReclaimableBytes = 1_000L),
                CleanupCategory.VIDEOS to CategoryCleanupResult(CleanupCategory.VIDEOS, totalReclaimableBytes = 2_500L)
            )
        )

        assertEquals(3_500L, state.totalReclaimableBytes)
    }
}
