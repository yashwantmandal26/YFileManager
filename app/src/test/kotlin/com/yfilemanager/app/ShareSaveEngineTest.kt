package com.yfilemanager.app

import com.yfilemanager.app.data.share.ShareSaveEngine
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.io.InputStream

class ShareSaveEngineTest {
    @get:Rule val temporary = TemporaryFolder()

    @Test
    fun savesMixedBinaryFilesWithoutChangingTheirNamesOrBytes() {
        val downloads = temporary.newFolder("Download")
        val shared = ShareSaveEngine.sharedDownloadsFolder(downloads)
        assertEquals(File(downloads, "Shared with YFileManager"), shared)
        val destination = File(shared, "Files by Google")
        val attachments = mapOf(
            "Document.pdf" to "%PDF-1.7\n".toByteArray(),
            "Photo.webp" to "RIFF\u0000\u0000\u0000\u0000WEBP".toByteArray(),
            "original-data" to byteArrayOf(0, -1, 40, 2)
        )
        attachments.forEach { (name, bytes) ->
            val file = bytes.inputStream().use { ShareSaveEngine.copySharedContent(destination, name, it) {} }
            assertEquals(File(destination, name), file)
            assertArrayEquals(bytes, file.readBytes())
        }
    }

    @Test
    fun sharesWithDuplicateNamesKeepBothFiles() {
        val destination = temporary.newFolder("WhatsApp")
        val first = "first".byteInputStream().use {
            ShareSaveEngine.copySharedContent(destination, "Photo.jpg", it) {}
        }
        val second = "second".byteInputStream().use {
            ShareSaveEngine.copySharedContent(destination, "Photo.jpg", it) {}
        }
        assertEquals("Photo.jpg", first.name)
        assertEquals("Photo_2.jpg", second.name)
        assertEquals("first", first.readText())
        assertEquals("second", second.readText())
    }

    @Test
    fun interruptedCopyLeavesNoPartialFile() {
        val destination = temporary.newFolder("Gallery")
        val stream = object : InputStream() {
            override fun read(): Int = throw IOException("Share expired")
        }
        val result = runCatching { ShareSaveEngine.copySharedContent(destination, "Photo.jpg", stream) {} }
        assertTrue(result.isFailure)
        assertTrue(destination.list().orEmpty().isEmpty())
    }

    @Test
    fun ignoresPlatformSendersAndSanitizesFolderNames() {
        assertEquals(
            "com.whatsapp",
            ShareSaveEngine.firstSourcePackage("android", "com.android.systemui", "com.whatsapp")
        )
        assertEquals("Shared file.bin", ShareSaveEngine.safeShareName("..", "Shared file.bin"))
        assertEquals("Gallery_Photos", ShareSaveEngine.safeShareName("Gallery/Photos", "Unknown app"))
    }
}
