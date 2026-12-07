package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.cleaner.ExifMetadataAdapter
import com.yfilemanager.app.data.cleaner.ImageCompressionEngine
import com.yfilemanager.app.data.cleaner.CompressionMode
import com.yfilemanager.app.data.cleaner.PreservedExifMetadata
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File

class ImageCompressionEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private class FakeExifAdapter(
        private val initial: PreservedExifMetadata = PreservedExifMetadata()
    ) : ExifMetadataAdapter {
        var lastWrittenTags: Map<String, String> = emptyMap()
        var writeCount: Int = 0

        override fun readPreserved(file: File): PreservedExifMetadata = initial

        override fun writePreserved(file: File, metadata: PreservedExifMetadata): Boolean {
            lastWrittenTags = metadata.tags
            writeCount++
            return true
        }
    }

    @Test
    fun stripsBloatSegmentsWhilePreservingDateGpsOrientationAndMtime() = runTest {
        val bloatPayload = ByteArray(16 * 1024) { 0x41 }
        val jpegBytes = buildSyntheticJpeg(
            comPayload = bloatPayload,
            isCmyk = false
        )
        val photo = File(tempFolder.root, "camera_shot.jpg").apply {
            writeBytes(jpegBytes)
        }

        val targetMtime = 1_723_712_422_000L
        photo.setLastModified(targetMtime)

        val fakeAdapter = FakeExifAdapter(
            PreservedExifMetadata(
                tags = mapOf(
                    "DateTimeOriginal" to "2024:08:15 14:30:22",
                    "Orientation" to "6",
                    "GPSLatitude" to "19/1,4/1,336/10",
                    "GPSLongitude" to "72/1,52/1,397/10"
                ),
                hasDate = true,
                hasLocation = true
            )
        )

        val engine = ImageCompressionEngine(exifAdapter = fakeAdapter)
        val item = FileItem(
            id = photo.absolutePath,
            name = photo.name,
            path = photo.absolutePath,
            size = photo.length(),
            lastModified = targetMtime
        )

        val candidate = engine.inspectCandidate(item, photo)
        assertTrue(candidate.isSupported)
        assertTrue(candidate.hasDateMetadata)
        assertTrue(candidate.hasLocationMetadata)
        assertTrue(candidate.estimatedSavedBytes > 0L)

        val dryRun = engine.dryRunMeasure(candidate)
        assertTrue(dryRun.isWorthwhile)
        assertTrue(dryRun.measuredSize < photo.length())

        val outcome = engine.compressLosslessJpeg(
            item = item,
            trashManager = null,
            validateBitmapDecode = false // JVM unit test environment lacks native Skia bitmap decoder
        )
        assertTrue(outcome.success)
        assertTrue(outcome.finalSize < outcome.originalSize)
        assertEquals(targetMtime, photo.lastModified())
        assertEquals("2024:08:15 14:30:22", fakeAdapter.lastWrittenTags["DateTimeOriginal"])
        assertEquals("6", fakeAdapter.lastWrittenTags["Orientation"])
        assertTrue(fakeAdapter.lastWrittenTags.containsKey("GPSLatitude"))
        assertTrue(fakeAdapter.writeCount >= 2) // Dry run + actual write
    }

    @Test
    fun skipsUnsupportedCmykAndMalformedFilesSafely() = runTest {
        val engine = ImageCompressionEngine(exifAdapter = FakeExifAdapter())

        // 1. CMYK JPEG
        val cmykFile = File(tempFolder.root, "print_cmyk.jpg").apply {
            writeBytes(buildSyntheticJpeg(comPayload = ByteArray(10 * 1024), isCmyk = true))
        }
        val cmykCandidate = engine.inspectCandidate(
            FileItem(id = cmykFile.absolutePath, name = cmykFile.name, path = cmykFile.absolutePath, size = cmykFile.length()),
            cmykFile
        )
        assertFalse(cmykCandidate.isSupported)
        assertTrue(cmykCandidate.skipReason?.contains("CMYK", ignoreCase = true) == true)

        // 2. Malformed / truncated JPEG
        val corruptFile = File(tempFolder.root, "corrupt.jpg").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        }
        val corruptItem = FileItem(id = corruptFile.absolutePath, name = corruptFile.name, path = corruptFile.absolutePath, size = 4L)
        val corruptCandidate = engine.inspectCandidate(corruptItem, corruptFile)
        assertFalse(corruptCandidate.isSupported)
        val corruptOutcome = engine.compressLosslessJpeg(corruptItem, validateBitmapDecode = false)
        assertFalse(corruptOutcome.success)

        // 3. Unsupported HEIC
        val heicFile = File(tempFolder.root, "photo.heic").apply { writeBytes(ByteArray(8192)) }
        val heicCandidate = engine.inspectCandidate(
            FileItem(id = heicFile.absolutePath, name = heicFile.name, path = heicFile.absolutePath, size = heicFile.length()),
            heicFile
        )
        assertFalse(heicCandidate.isSupported)
        assertTrue(heicCandidate.skipReason?.contains("HEIC", ignoreCase = true) == true)
    }

    @Test
    fun returnsNoWorthwhileSavingWhenJpegAlreadyClean() = runTest {
        val cleanFile = File(tempFolder.root, "already_clean.jpg").apply {
            writeBytes(buildSyntheticJpeg(comPayload = null, isCmyk = false))
        }
        val engine = ImageCompressionEngine(exifAdapter = FakeExifAdapter())
        val item = FileItem(id = cleanFile.absolutePath, name = cleanFile.name, path = cleanFile.absolutePath, size = cleanFile.length())

        val candidate = engine.inspectCandidate(item, cleanFile)
        assertFalse(candidate.isSupported)
        assertEquals("No worthwhile saving", candidate.skipReason)
    }

    @Test
    fun visuallyLosslessCandidateUsesConfiguredQualityAndMeaningfulEstimate() = runTest {
        val photo = File(tempFolder.root, "camera_visual.jpg").apply {
            writeBytes(buildSyntheticJpeg(comPayload = ByteArray(32 * 1024) { 0x41 }, isCmyk = false))
        }
        val item = FileItem(
            id = photo.absolutePath,
            name = photo.name,
            path = photo.absolutePath,
            size = photo.length()
        )
        val engine = ImageCompressionEngine(exifAdapter = FakeExifAdapter())

        val candidate = engine.inspectCandidate(
            item = item,
            file = photo,
            mode = CompressionMode.VISUALLY_LOSSLESS,
            quality = 84
        )

        assertEquals(CompressionMode.VISUALLY_LOSSLESS, candidate.compressionMode)
        assertEquals(84, candidate.quality)
        assertTrue(candidate.estimatedCompressedSize < candidate.originalSize)
        assertTrue(candidate.estimatedSavedPercent >= 15)
    }

    private fun buildSyntheticJpeg(comPayload: ByteArray?, isCmyk: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(0xFF)
        out.write(0xD8)

        if (comPayload != null) {
            val len = comPayload.size + 2
            out.write(0xFF)
            out.write(0xFE)
            out.write((len shr 8) and 0xFF)
            out.write(len and 0xFF)
            out.write(comPayload)
        }

        val components = if (isCmyk) 4 else 3
        val sofLen = 8 + (components * 3)
        out.write(0xFF)
        out.write(0xC0)
        out.write((sofLen shr 8) and 0xFF)
        out.write(sofLen and 0xFF)
        out.write(8)
        out.write(0); out.write(1)
        out.write(0); out.write(1)
        out.write(components)
        for (c in 1..components) {
            out.write(c)
            out.write(0x11)
            out.write(0)
        }

        out.write(0xFF)
        out.write(0xDA)
        out.write(0x00); out.write(0x06)
        out.write(1); out.write(1); out.write(0x00)
        out.write(0x00); out.write(0x3F); out.write(0x00)
        out.write(0xFF); out.write(0xD9)

        return out.toByteArray()
    }
}
