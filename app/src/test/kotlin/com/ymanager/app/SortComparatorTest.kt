package com.ymanager.app

import com.ymanager.app.core.model.FileItem
import com.ymanager.app.core.model.SortDirection
import com.ymanager.app.core.model.SortField
import com.ymanager.app.core.model.SortOption
import org.junit.Assert.assertEquals
import org.junit.Test

class SortComparatorTest {

    @Test
    fun testFoldersFirstSorting() {
        val file1 = FileItem(id = "1", name = "zebra.txt", path = "/zebra.txt", isDirectory = false)
        val file2 = FileItem(id = "2", name = "apple.txt", path = "/apple.txt", isDirectory = false)
        val folder1 = FileItem(id = "3", name = "banana", path = "/banana", isDirectory = true)

        val sortOption = SortOption(field = SortField.NAME, direction = SortDirection.ASCENDING, foldersFirst = true)
        val sorted = sortOption.sort(listOf(file1, file2, folder1))

        // Folder must come first
        assertEquals("banana", sorted[0].name)
        assertEquals("apple.txt", sorted[1].name)
        assertEquals("zebra.txt", sorted[2].name)
    }

    @Test
    fun testSortBySizeDescending() {
        val fileSmall = FileItem(id = "1", name = "small.txt", path = "/small.txt", size = 100L)
        val fileLarge = FileItem(id = "2", name = "large.txt", path = "/large.txt", size = 10000L)
        val fileMedium = FileItem(id = "3", name = "med.txt", path = "/med.txt", size = 2000L)

        val sortOption = SortOption(field = SortField.SIZE, direction = SortDirection.DESCENDING)
        val sorted = sortOption.sort(listOf(fileSmall, fileLarge, fileMedium))

        assertEquals("large.txt", sorted[0].name)
        assertEquals("med.txt", sorted[1].name)
        assertEquals("small.txt", sorted[2].name)
    }
}
