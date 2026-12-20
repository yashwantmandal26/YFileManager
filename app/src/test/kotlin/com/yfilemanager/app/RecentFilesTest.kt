package com.yfilemanager.app

import com.yfilemanager.app.data.provider.RECYCLE_BIN_DIRECTORY
import com.yfilemanager.app.data.provider.scanRecentFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes

class RecentFilesTest {
    @get:Rule
    val storage = TemporaryFolder()

    @Test
    fun includesUnindexedAndExtensionlessFilesAlongsideIndexedMedia() {
        val root = storage.root
        val downloads = storage.newFolder("Download")
        val files = listOf(
            downloads.resolve("photo.jpg"),
            downloads.resolve("package.apk"),
            downloads.resolve("archive.zip"),
            downloads.resolve("unknown.custom"),
            downloads.resolve("LICENSE")
        )
        files.forEach { it.writeText("contents") }

        val results = scanRecentFiles(
            roots = listOf(root.toPath()),
            limit = 60,
            includeHidden = false,
            indexedDates = mapOf(files.first().path to 1L),
            onVisit = {}
        )

        assertEquals(files.map { it.name }.toSet(), results.map { it.name }.toSet())
        assertEquals("photo.jpg", results.last().name)
        assertEquals(1L, results.last().dateAdded)
        assertTrue(results.last().lastModified > results.last().dateAdded)
    }

    @Test
    fun returnsNewestFirstAndAppliesTheLimitAfterSkippingPrivateAndTrashedFiles() {
        val root = storage.root
        val appData = storage.newFolder("Android", "data")
        val hidden = storage.newFolder(".secret")
        val trash = storage.newFolder(RECYCLE_BIN_DIRECTORY)
        val files = listOf(
            root.resolve("old.pdf"),
            root.resolve("new.zip"),
            root.resolve("notes.txt"),
            hidden.resolve("hidden.txt"),
            appData.resolve("private.txt"),
            trash.resolve("deleted.txt"),
            root.resolve(".trashed-123-photo.jpg")
        )
        files.forEach { it.writeText("contents") }
        val dates = files.mapIndexed { index, file -> file.path to (index + 1L) }.toMap()

        val visible = scanRecentFiles(listOf(root.toPath()), 2, false, dates) {}
        val includingHidden = scanRecentFiles(listOf(root.toPath()), 60, true, dates) {}

        assertEquals(listOf("notes.txt", "new.zip"), visible.map { it.name })
        assertEquals(listOf("hidden.txt", "notes.txt", "new.zip", "old.pdf"), includingHidden.map { it.name })
        assertFalse(includingHidden.any { it.isDirectory })
    }

    @Test
    fun fullListIncludesFilesBeyondThePreviewAndTheFormerSixtyItemLimit() {
        val phone = storage.newFolder("phone")
        val sdCard = storage.newFolder("sd")
        val files = (1..65).map { phone.resolve("photo-$it.jpg") } + sdCard.resolve("package.apk")
        files.forEach { it.writeText("contents") }
        val dates = files.mapIndexed { index, file -> file.path to (index + 1L) }.toMap()
        val roots = listOf(phone.toPath(), sdCard.toPath())

        val preview = scanRecentFiles(roots, 12, false, dates) {}
        val fullList = scanRecentFiles(roots, null, false, dates) {}

        assertEquals(12, preview.size)
        assertEquals(66, fullList.size)
        assertEquals("package.apk", preview.first().name)
        assertEquals(preview, fullList.take(12))
        assertEquals("photo-1.jpg", fullList.last().name)
    }

    @Test
    fun usesStatusChangeTimeWhenUnindexedFilesHaveNoDistinctCreationTime() {
        val root = storage.root.toPath()
        val packageFile = storage.newFile("package.apk").toPath()
        val creation = Files.readAttributes(packageFile, BasicFileAttributes::class.java).creationTime()
        Files.setLastModifiedTime(packageFile, creation)
        val changed = creation.toMillis() + 60_000L

        val result = scanRecentFiles(listOf(root), 1, false, emptyMap(), { changed }) {}.single()

        assertEquals(changed, result.dateAdded)
        assertEquals(creation.toMillis(), result.lastModified)
    }
}
