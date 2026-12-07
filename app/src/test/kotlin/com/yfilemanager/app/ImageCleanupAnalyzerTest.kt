package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.cleaner.ImageCleanupAnalyzer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ImageCleanupAnalyzerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun detectsScreenshotsByPathAndFilename() {
        val byFolder = FileItem(
            id = "1",
            name = "IMG_102.png",
            path = "/storage/emulated/0/Pictures/Screenshots/IMG_102.png"
        )
        val byName = FileItem(
            id = "2",
            name = "Screenshot_20250101-120000.png",
            path = "/storage/emulated/0/DCIM/Camera/Screenshot_20250101-120000.png"
        )
        val normalPhoto = FileItem(
            id = "3",
            name = "IMG_20250101.jpg",
            path = "/storage/emulated/0/DCIM/Camera/IMG_20250101.jpg"
        )

        assertTrue(ImageCleanupAnalyzer.isScreenshot(byFolder))
        assertTrue(ImageCleanupAnalyzer.isScreenshot(byName))
        assertFalse(ImageCleanupAnalyzer.isScreenshot(normalPhoto))
    }

    @Test
    fun filtersOldScreenshotsBeyondAgeThreshold() {
        val now = 1_700_000_000_000L
        val seventyDaysAgo = now - (70L * 24L * 60L * 60L * 1000L)
        val tenDaysAgo = now - (10L * 24L * 60L * 60L * 1000L)

        val oldShot = FileItem(
            id = "old",
            name = "Screenshot_old.png",
            path = "/Pictures/Screenshots/Screenshot_old.png",
            size = 120_000L,
            lastModified = seventyDaysAgo
        )
        val recentShot = FileItem(
            id = "new",
            name = "Screenshot_new.png",
            path = "/Pictures/Screenshots/Screenshot_new.png",
            size = 120_000L,
            lastModified = tenDaysAgo
        )
        val oldCameraPhoto = FileItem(
            id = "cam",
            name = "IMG_old.jpg",
            path = "/DCIM/Camera/IMG_old.jpg",
            size = 500_000L,
            lastModified = seventyDaysAgo
        )

        val oldList = ImageCleanupAnalyzer.findOldScreenshots(
            images = listOf(oldShot, recentShot, oldCameraPhoto),
            ageDays = 60,
            nowMillis = now
        )

        assertEquals(listOf("old"), oldList.map { it.id })
    }

    @Test
    fun findsExactDuplicateImagesAndSkipsDifferentContentOfSameSize() = runTest {
        val payloadA = ByteArray(256 * 1024) { (it % 97).toByte() }
        val payloadB = ByteArray(256 * 1024) { ((it + 31) % 97).toByte() }

        val f1 = File(tempFolder.root, "photo1.jpg").apply { writeBytes(payloadA) }
        val f2 = File(tempFolder.root, "photo1_copy.jpg").apply { writeBytes(payloadA) }
        val f3SameSizeDifferentBytes = File(tempFolder.root, "photo2.jpg").apply { writeBytes(payloadB) }

        val items = listOf(
            FileItem(id = f1.absolutePath, name = f1.name, path = f1.absolutePath, size = f1.length(), lastModified = 1000L),
            FileItem(id = f2.absolutePath, name = f2.name, path = f2.absolutePath, size = f2.length(), lastModified = 2000L),
            FileItem(
                id = f3SameSizeDifferentBytes.absolutePath,
                name = f3SameSizeDifferentBytes.name,
                path = f3SameSizeDifferentBytes.absolutePath,
                size = f3SameSizeDifferentBytes.length(),
                lastModified = 3000L
            )
        )

        val groups = ImageCleanupAnalyzer.findExactDuplicateImages(items)

        assertEquals(1, groups.size)
        assertEquals(2, groups.first().files.size)
        assertEquals(listOf("photo1.jpg", "photo1_copy.jpg"), groups.first().files.map { it.name })
    }
}
