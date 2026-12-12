package com.yfilemanager.app

import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.cleaner.CachedImageSignature
import com.yfilemanager.app.data.cleaner.CategoryAnalyzers
import com.yfilemanager.app.data.cleaner.ExifMetadataAdapter
import com.yfilemanager.app.data.cleaner.ImageCompressionEngine
import com.yfilemanager.app.data.cleaner.ImageSimilarityEngine
import com.yfilemanager.app.data.cleaner.ImageSimilarityEngine.Companion.PREVIEW_SIDE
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

class SimilarityAndCategoryAnalyzersTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun dHashClustersSimilarLuminanceGradientsAndFiltersAspectRatio() {
        // Ascending luminance gradient across 9x8
        val gradientA = IntArray(72) { idx -> (idx % 9) * 25 }
        val gradientB = IntArray(72) { idx -> (idx % 9) * 25 + 2 } // Identical slope
        val inverted = IntArray(72) { idx -> (8 - (idx % 9)) * 25 } // Opposite slope

        val hashA = ImageSimilarityEngine.computeDHashFromLuminance(gradientA)
        val hashB = ImageSimilarityEngine.computeDHashFromLuminance(gradientB)
        val hashInv = ImageSimilarityEngine.computeDHashFromLuminance(inverted)

        assertEquals(0, ImageSimilarityEngine.hammingDistance(hashA, hashB))
        assertTrue(ImageSimilarityEngine.hammingDistance(hashA, hashInv) > 30)

        val f1 = FileItem(id = "1", name = "shot1.jpg", path = "/shot1.jpg", size = 2_000_000L, lastModified = 1000L)
        val f2 = FileItem(id = "2", name = "shot2.jpg", path = "/shot2.jpg", size = 1_500_000L, lastModified = 2000L)
        val f3Wide = FileItem(id = "3", name = "pano.jpg", path = "/pano.jpg", size = 2_000_000L, lastModified = 3000L)

        val preview = IntArray(PREVIEW_SIDE * PREVIEW_SIDE)
        val groups = ImageSimilarityEngine.clusterSignatures(
            signatures = listOf(
                ImageSimilarityEngine.ImageWithSignature(f1, CachedImageSignature(hashA, 4000, 3000)),
                ImageSimilarityEngine.ImageWithSignature(f2, CachedImageSignature(hashB, 2000, 1500)),
                // Same hash, but incompatible 16:4 panorama aspect ratio
                ImageSimilarityEngine.ImageWithSignature(f3Wide, CachedImageSignature(hashB, 4000, 1000))
            ),
            maxHammingDistance = 6
        ) { preview }

        assertEquals(1, groups.size)
        assertEquals(2, groups.first().files.size)
        assertEquals("/shot1.jpg", groups.first().suggestedKeepPath)
    }

    @Test
    fun rejectsSameHashWhenTheContentInsideSharedBordersChanges() {
        val original = grayPanel(80)
        val nearCopy = grayPanel(83)
        val differentContent = grayPanel(160)
        val previews = mapOf("original" to original, "copy" to nearCopy, "different" to differentContent)
        val groups = ImageSimilarityEngine.clusterSignatures(
            listOf("original", "copy", "different", "unreadable").map(::sameHashImage),
            maxHammingDistance = 10
        ) { previews[it.id] }

        assertEquals(listOf("original", "copy"), groups.single().files.map { it.id })
    }

    @Test
    fun eachGroupMemberMustMatchEveryOtherMember() {
        val previews = mapOf("middle" to grayPanel(80), "dark" to grayPanel(57), "light" to grayPanel(103))
        val groups = ImageSimilarityEngine.clusterSignatures(
            listOf("middle", "dark", "light").map(::sameHashImage),
            maxHammingDistance = 10
        ) { previews[it.id] }

        assertEquals(listOf("middle", "dark"), groups.single().files.map { it.id })
    }

    private fun grayPanel(shade: Int): IntArray = IntArray(PREVIEW_SIDE * PREVIEW_SIDE) { index ->
        val x = index % PREVIEW_SIDE
        val y = index / PREVIEW_SIDE
        val value = if (x in 24..31 && y in 24..31) shade else 0
        0xFF000000.toInt() or (value * 0x010101)
    }

    private fun sameHashImage(id: String): ImageSimilarityEngine.ImageWithSignature {
        val item = FileItem(id = id, name = "$id.jpg", path = "/$id.jpg")
        return ImageSimilarityEngine.ImageWithSignature(item, CachedImageSignature(0, 1080, 2400))
    }

    @Test
    fun stripsPngTextBloatWhileSkippingAnimatedAndCorruptPng() = runTest {
        val noOpExif = object : ExifMetadataAdapter {
            override fun readPreserved(file: File) = PreservedExifMetadata()
            override fun writePreserved(file: File, metadata: PreservedExifMetadata) = true
        }
        val engine = ImageCompressionEngine(exifAdapter = noOpExif)

        val bloatedPng = File(tempFolder.root, "ui_shot.png").apply {
            writeBytes(buildSyntheticPng(textPayload = ByteArray(10 * 1024) { 0x42 }, animated = false))
        }
        val item = FileItem(id = bloatedPng.absolutePath, name = bloatedPng.name, path = bloatedPng.absolutePath, size = bloatedPng.length())

        val candidate = engine.inspectCandidate(item, bloatedPng)
        assertTrue(candidate.isSupported)
        assertEquals("PNG", candidate.formatLabel)

        val outcome = engine.compressLosslessJpeg(item, validateBitmapDecode = false)
        assertTrue(outcome.success)
        assertTrue(outcome.finalSize < outcome.originalSize)

        val animatedPng = File(tempFolder.root, "anim.png").apply {
            writeBytes(buildSyntheticPng(textPayload = ByteArray(8 * 1024), animated = true))
        }
        val animCandidate = engine.inspectCandidate(
            FileItem(id = animatedPng.absolutePath, name = animatedPng.name, path = animatedPng.absolutePath, size = animatedPng.length()),
            animatedPng
        )
        assertFalse(animCandidate.isSupported)
        assertTrue(animCandidate.skipReason?.contains("Animated", ignoreCase = true) == true)
    }

    @Test
    fun categoryAnalyzersDetectEmptyHeavyDocsExtractedZipsAndResidualJunk() {
        val extractedDir = tempFolder.newFolder("archive_bundle").apply {
            File(this, "readme.txt").writeText("extracted")
        }
        val zipFile = File(tempFolder.root, "archive_bundle.zip").apply { writeBytes(ByteArray(1024)) }
        val tmpFile = File(tempFolder.root, "cache.tmp").apply { writeBytes(ByteArray(512)) }
        val emptyPdf = File(tempFolder.root, "broken.pdf")

        val items = listOf(
            FileItem(id = zipFile.absolutePath, name = zipFile.name, path = zipFile.absolutePath, size = zipFile.length()),
            FileItem(id = tmpFile.absolutePath, name = tmpFile.name, path = tmpFile.absolutePath, size = tmpFile.length()),
            FileItem(id = emptyPdf.absolutePath, name = emptyPdf.name, path = emptyPdf.absolutePath, size = 0L),
            FileItem(id = "big_pdf", name = "manual.pdf", path = "/manual.pdf", size = 30L * 1024L * 1024L)
        )

        val docs = CategoryAnalyzers.analyzeDocumentFiles(items)
        assertEquals(listOf("broken.pdf"), docs.emptyDocuments.map { it.name })
        assertEquals(listOf("manual.pdf"), docs.heavyDocuments.map { it.name })

        val misc = CategoryAnalyzers.analyzeMiscFiles(items, context = null)
        assertEquals(listOf("archive_bundle.zip"), misc.extractedArchives.map { it.name })
        assertEquals(listOf("cache.tmp"), misc.residualJunk.map { it.name })
    }

    private fun buildSyntheticPng(textPayload: ByteArray?, animated: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        writePngChunk(out, "IHDR", ByteArray(13))
        if (animated) {
            writePngChunk(out, "acTL", ByteArray(8))
        }
        if (textPayload != null) {
            writePngChunk(out, "tEXt", textPayload)
        }
        writePngChunk(out, "IDAT", ByteArray(16))
        writePngChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun writePngChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val len = data.size
        out.write((len shr 24) and 0xFF)
        out.write((len shr 16) and 0xFF)
        out.write((len shr 8) and 0xFF)
        out.write(len and 0xFF)
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(data)
        out.write(ByteArray(4)) // CRC placeholder
    }
}
