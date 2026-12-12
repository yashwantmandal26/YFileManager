package com.yfilemanager.app

import com.yfilemanager.app.data.provider.RECYCLE_BIN_DIRECTORY
import com.yfilemanager.app.data.provider.scanRecentFiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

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
            root = root.toPath(),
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

        val visible = scanRecentFiles(root.toPath(), 2, false, dates) {}
        val includingHidden = scanRecentFiles(root.toPath(), 60, true, dates) {}

        assertEquals(listOf("notes.txt", "new.zip"), visible.map { it.name })
        assertEquals(listOf("hidden.txt", "notes.txt", "new.zip", "old.pdf"), includingHidden.map { it.name })
        assertFalse(includingHidden.any { it.isDirectory })
    }
}
