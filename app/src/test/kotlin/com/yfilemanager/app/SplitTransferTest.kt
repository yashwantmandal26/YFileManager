package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.ui.browse.canTransferTo
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitTransferTest {
    @Test
    fun rejectsSourceFoldersAndTheirDescendantsButAcceptsSiblingFolders() {
        val root = File("storage").absoluteFile
        val source = root.resolve("Camera")
        val item = FileItem(id = source.path, name = source.name, path = source.path, isDirectory = true)

        assertFalse(canTransferTo(setOf(item), root.path))
        assertFalse(canTransferTo(setOf(item), source.path))
        assertFalse(canTransferTo(setOf(item), source.resolve("Vacation").path))
        assertTrue(canTransferTo(setOf(item), root.resolve("Camera backup").path))
    }

    @Test
    fun rejectsBatchIfItContainsAnItemAlreadyInTheDestination() {
        val root = File("storage").absoluteFile
        val download = root.resolve("Download")
        val items = listOf(download.resolve("book.pdf"), root.resolve("notes.txt")).map { file ->
            FileItem(id = file.path, name = file.name, path = file.path)
        }.toSet()

        assertFalse(canTransferTo(items, download.path))
        assertTrue(canTransferTo(items, root.resolve("Documents").path))
    }
}
