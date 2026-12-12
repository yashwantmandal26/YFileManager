package com.yfilemanager.app

import com.yfilemanager.app.ui.browse.folderBreadcrumbs
import org.junit.Assert.assertEquals
import org.junit.Test

class BreadcrumbNavigationTest {
    private val root = "/storage/emulated/0"

    @Test
    fun nestedFolderRetainsFullNamesAndDirectParentDestinations() {
        val downloads = "$root/Download"
        val shared = "$downloads/A folder with a longer name"
        val current = "$shared/Photos"
        val path = folderBreadcrumbs(current, root)

        assertEquals(listOf("Internal", "Download", "A folder with a longer name", "Photos"), path.map { it.name })
        assertEquals(listOf(root, downloads, shared, current), path.map { it.path })
        assertEquals(path.take(2), folderBreadcrumbs(path[1].path, root))
    }

    @Test
    fun sharedPrefixDoesNotTurnAnotherStorageRootIntoAnInternalFolder() {
        val otherStorage = "/storage/emulated/01/Download"
        val path = folderBreadcrumbs(otherStorage, root)

        assertEquals(listOf(root, otherStorage), path.map { it.path })
        assertEquals("Download", path.last().name)
    }
}
