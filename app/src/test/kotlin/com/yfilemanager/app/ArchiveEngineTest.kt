package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.core.model.StorageInfo
import com.yfilemanager.app.data.archive.ArchiveEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ArchiveEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun createListAndExtractZipRoundTrip() = runTest {
        val srcDir = tempFolder.newFolder("src")
        val fileA = File(srcDir, "notes.txt").apply { writeText("Hello YFileManager") }
        val subDir = File(srcDir, "nested").apply { mkdirs() }
        val fileB = File(subDir, "data.bin").apply { writeBytes(ByteArray(4096) { (it % 127).toByte() }) }

        val zipFile = File(tempFolder.root, "bundle.zip")
        val engine = ArchiveEngine()

        val items = listOf(
            FileItem(id = fileA.absolutePath, name = fileA.name, path = fileA.absolutePath, size = fileA.length()),
            FileItem(id = subDir.absolutePath, name = subDir.name, path = subDir.absolutePath, isDirectory = true)
        )

        val created = engine.createZip(items, zipFile) {}
        assertTrue(created.isSuccess)
        assertTrue(zipFile.exists() && zipFile.length() > 0)

        val listed = engine.listZipEntries(zipFile)
        assertTrue(listed.isSuccess)
        val entryNames = listed.getOrThrow().map { it.name }
        assertTrue(entryNames.contains("notes.txt"))
        assertTrue(entryNames.contains("nested/data.bin"))

        val outDir = tempFolder.newFolder("extracted")
        val extracted = engine.extractZip(zipFile, outDir) {}
        assertTrue(extracted.isSuccess)
        assertEquals("Hello YFileManager", File(outDir, "notes.txt").readText())
        assertEquals(fileB.length(), File(outDir, "nested/data.bin").length())
    }

    @Test
    fun extractZipBlocksZipSlipTraversal() = runTest {
        val maliciousZip = File(tempFolder.root, "evil.zip")
        ZipOutputStream(FileOutputStream(maliciousZip)).use { zos ->
            zos.putNextEntry(ZipEntry("../evil.txt"))
            zos.write("pwned".toByteArray())
            zos.closeEntry()
        }

        val targetDir = tempFolder.newFolder("safe_dest")
        val engine = ArchiveEngine()
        val result = engine.extractZip(maliciousZip, targetDir) {}

        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is SecurityException)
        assertTrue(!File(tempFolder.root, "evil.txt").exists())
    }

    @Test
    fun storageInfoFormatsCleanly() {
        assertEquals("0 B", StorageInfo.formatBytes(0L))
        assertEquals("512 B", StorageInfo.formatBytes(512L))
        assertEquals("1.0 KB", StorageInfo.formatBytes(1024L))
        assertEquals("1.0 MB", StorageInfo.formatBytes(1024L * 1024L))
    }
}
