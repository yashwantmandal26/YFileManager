package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryValidationTest {

    @Test
    fun testAllCategoriesValid() {
        val allCategories = FileCategory.values()
        assertTrue(allCategories.isNotEmpty())

        for (category in allCategories) {
            assertNotNull(category.title)
            assertNotNull(category.icon)
            assertNotNull(category.accentColor)
        }
    }

    @Test
    fun testApkCategoryExtensions() {
        val apkCategory = FileCategory.APKS
        assertEquals("APKs", apkCategory.title)
        assertTrue(apkCategory.extensions.contains("apk"))
        assertTrue(apkCategory.extensions.contains("xapk"))
        assertTrue(apkCategory.extensions.contains("apks"))
        assertTrue(apkCategory.extensions.contains("apkm"))

        val resolved = FileCategory.fromExtension("apk")
        assertEquals(FileCategory.APKS, resolved)

        val resolvedCaps = FileCategory.fromExtension("APK")
        assertEquals(FileCategory.APKS, resolvedCaps)
    }

    @Test
    fun testUnknownExtensionSafeFallback() {
        val resolved = FileCategory.fromExtension("unknown_extension_xyz")
        assertEquals(FileCategory.DOCUMENTS, resolved)

        val emptyResolved = FileCategory.fromExtension("")
        assertEquals(FileCategory.DOCUMENTS, emptyResolved)
    }
}
