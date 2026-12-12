package com.yfilemanager.app.data.cleaner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.provider.TrashManager
import com.yfilemanager.app.data.provider.TrashItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import kotlin.coroutines.coroutineContext

enum class CompressionMode(val label: String) {
    PIXEL_LOSSLESS("Pixel-lossless"),
    VISUALLY_LOSSLESS("Visually-lossless")
}

@Immutable
data class CompressibleImageCandidate(
    val file: FileItem,
    val formatLabel: String,
    val originalSize: Long,
    val estimatedCompressedSize: Long,
    val hasDateMetadata: Boolean,
    val hasLocationMetadata: Boolean,
    val compressionMode: CompressionMode = CompressionMode.PIXEL_LOSSLESS,
    val quality: Int = ImageCompressionEngine.DEFAULT_VISUAL_QUALITY,
    val skipReason: String? = null
) {
    val isSupported: Boolean get() = skipReason == null
    val estimatedSavedBytes: Long get() = (originalSize - estimatedCompressedSize).coerceAtLeast(0L)
    val estimatedSavedPercent: Int
        get() = if (originalSize > 0L && isSupported) {
            ((estimatedSavedBytes * 100L) / originalSize).toInt().coerceIn(0, 99)
        } else 0
}

@Immutable
data class DryRunResult(
    val path: String,
    val originalSize: Long,
    val measuredSize: Long,
    val isWorthwhile: Boolean,
    val hasDateMetadata: Boolean,
    val hasLocationMetadata: Boolean,
    val skipReason: String? = null
) {
    val measuredSavedBytes: Long get() = (originalSize - measuredSize).coerceAtLeast(0L)
    val measuredSavedPercent: Int
        get() = if (originalSize > 0L && isWorthwhile) {
            ((measuredSavedBytes * 100L) / originalSize).toInt().coerceIn(0, 99)
        } else 0
}

data class CompressionOutcome(
    val success: Boolean,
    val originalSize: Long,
    val finalSize: Long,
    val skippedReason: String? = null
)

data class PreservedExifMetadata(
    val tags: Map<String, String> = emptyMap(),
    val hasDate: Boolean = false,
    val hasLocation: Boolean = false
)

interface ExifMetadataAdapter {
    fun readPreserved(file: File): PreservedExifMetadata
    fun writePreserved(file: File, metadata: PreservedExifMetadata): Boolean
}

class AndroidExifMetadataAdapter : ExifMetadataAdapter {
    override fun readPreserved(file: File): PreservedExifMetadata {
        val exif = runCatching { ExifInterface(file) }.getOrNull() ?: return PreservedExifMetadata()
        val tags = mutableMapOf<String, String>()
        for (tag in PRESERVED_EXIF_TAGS) {
            val value = exif.getAttribute(tag)
            if (!value.isNullOrBlank()) {
                tags[tag] = value
            }
        }
        val hasDate = DATE_TAGS.any { tags.containsKey(it) }
        val hasLocation = tags.containsKey(ExifInterface.TAG_GPS_LATITUDE) &&
            tags.containsKey(ExifInterface.TAG_GPS_LONGITUDE)
        return PreservedExifMetadata(tags = tags, hasDate = hasDate, hasLocation = hasLocation)
    }

    override fun writePreserved(file: File, metadata: PreservedExifMetadata): Boolean {
        if (metadata.tags.isEmpty()) return true
        return try {
            val outExif = ExifInterface(file)
            metadata.tags.forEach { (tag, value) ->
                outExif.setAttribute(tag, value)
            }
            outExif.saveAttributes()
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        val DATE_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME
        )

        val PRESERVED_EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_COLOR_SPACE
        )
    }
}

class ImageCompressionEngine(
    private val context: Context? = null,
    private val exifAdapter: ExifMetadataAdapter = AndroidExifMetadataAdapter()
) {

    suspend fun scanCandidates(
        images: List<FileItem>,
        mode: CompressionMode = CompressionMode.PIXEL_LOSSLESS,
        quality: Int = DEFAULT_VISUAL_QUALITY
    ): List<CompressibleImageCandidate> = withContext(Dispatchers.IO) {
        val candidates = ArrayList<CompressibleImageCandidate>(images.size)
        for (item in images) {
            coroutineContext.ensureActive()
            val file = File(item.path)
            if (!file.exists() || !file.isFile || file.length() <= 0L) continue
            candidates.add(inspectCandidate(item, file, mode, quality))
        }
        candidates.sortedWith(
            compareByDescending<CompressibleImageCandidate> { it.isSupported }
                .thenByDescending { it.estimatedSavedBytes }
        )
    }

    fun inspectCandidate(
        item: FileItem,
        file: File = File(item.path),
        mode: CompressionMode = CompressionMode.PIXEL_LOSSLESS,
        quality: Int = DEFAULT_VISUAL_QUALITY
    ): CompressibleImageCandidate {
        val ext = item.extension.lowercase()
        val originalSize = file.length().coerceAtLeast(item.size)
        val formatLabel = ext.uppercase().ifEmpty { "IMAGE" }

        val unsupportedReason = when (ext) {
            "jpg", "jpeg", "png" -> null
            "heic", "heif" -> "HEIC metadata editing is read-only on Android"
            "avif" -> "AVIF optimization is not supported in V1"
            "gif" -> "Animated/GIF images are skipped to preserve frames"
            "dng", "raw", "cr2", "nef", "arw" -> "RAW camera files are preserved untouched"
            "webp", "bmp" -> "WebP/BMP optimization is not enabled in lossless mode"
            else -> "Unsupported image format"
        }

        if (unsupportedReason != null) {
            return CompressibleImageCandidate(
                file = item,
                formatLabel = formatLabel,
                originalSize = originalSize,
                estimatedCompressedSize = originalSize,
                hasDateMetadata = false,
                hasLocationMetadata = false,
                compressionMode = mode,
                quality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY),
                skipReason = unsupportedReason
            )
        }

        if (ext == "png") {
            val pngInspection = inspectPngFile(file)
            if (pngInspection.errorReason != null) {
                return CompressibleImageCandidate(
                    file = item,
                    formatLabel = "PNG",
                    originalSize = originalSize,
                    estimatedCompressedSize = originalSize,
                    hasDateMetadata = false,
                    hasLocationMetadata = false,
                    compressionMode = mode,
                    quality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY),
                    skipReason = pngInspection.errorReason
                )
            }
            val estSize = (originalSize - pngInspection.removableBytes).coerceIn(1L, originalSize)
            val estSaved = originalSize - estSize
            val worthReason = if (estSaved < MIN_WORTHWHILE_SAVING_BYTES) "No worthwhile saving" else null
            return CompressibleImageCandidate(
                file = item,
                formatLabel = "PNG",
                originalSize = originalSize,
                estimatedCompressedSize = if (worthReason == null) estSize else originalSize,
                hasDateMetadata = pngInspection.hasDate,
                hasLocationMetadata = pngInspection.hasLocation,
                compressionMode = mode,
                quality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY),
                skipReason = worthReason
            )
        }

        val inspection = inspectJpegFile(file)
        if (inspection.errorReason != null) {
            return CompressibleImageCandidate(
                file = item,
                formatLabel = "JPEG",
                originalSize = originalSize,
                estimatedCompressedSize = originalSize,
                hasDateMetadata = false,
                hasLocationMetadata = false,
                compressionMode = mode,
                quality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY),
                skipReason = inspection.errorReason
            )
        }

        val estimatedSize = if (mode == CompressionMode.VISUALLY_LOSSLESS) {
            // This is only a pre-dry-run estimate. JPEG content determines the actual size.
            (originalSize * visualSizeRatio(quality)).toLong().coerceIn(1L, originalSize)
        } else {
            val preservedExifOverhead = if (inspection.hasDate || inspection.hasLocation) 768L else 256L
            (originalSize - inspection.removableBytes + preservedExifOverhead)
                .coerceIn(1L, originalSize)
        }
        val estSavings = originalSize - estimatedSize

        val worthReason = if (estSavings < MIN_WORTHWHILE_SAVING_BYTES) {
            "No worthwhile saving"
        } else null

        return CompressibleImageCandidate(
            file = item,
            formatLabel = "JPEG",
            originalSize = originalSize,
            estimatedCompressedSize = if (worthReason == null) estimatedSize else originalSize,
            hasDateMetadata = inspection.hasDate,
            hasLocationMetadata = inspection.hasLocation,
            compressionMode = mode,
            quality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY),
            skipReason = worthReason
        )
    }

    suspend fun dryRunMeasure(candidate: CompressibleImageCandidate): DryRunResult = withContext(Dispatchers.IO) {
        val file = File(candidate.file.path)
        if (!file.exists() || !file.isFile) {
            return@withContext DryRunResult(
                path = candidate.file.path,
                originalSize = candidate.originalSize,
                measuredSize = candidate.originalSize,
                isWorthwhile = false,
                hasDateMetadata = false,
                hasLocationMetadata = false,
                skipReason = "File no longer exists"
            )
        }
        if (!candidate.isSupported) {
            return@withContext DryRunResult(
                path = candidate.file.path,
                originalSize = candidate.originalSize,
                measuredSize = candidate.originalSize,
                isWorthwhile = false,
                hasDateMetadata = candidate.hasDateMetadata,
                hasLocationMetadata = candidate.hasLocationMetadata,
                skipReason = candidate.skipReason
            )
        }

        val isPng = candidate.file.extension.equals("png", ignoreCase = true)
        val originalSize = file.length()
        val tempDir = context?.cacheDir ?: file.parentFile ?: File(".")
        val tempFile = File(tempDir, ".dryrun_${UUID.randomUUID()}.${if (isPng) "png" else "jpg"}")
        try {
            val prep = if (isPng) {
                prepareOptimizedTempPng(file, tempFile)
            } else if (candidate.compressionMode == CompressionMode.VISUALLY_LOSSLESS) {
                prepareVisuallyLosslessTempJpeg(file, tempFile, candidate.quality)
            } else {
                prepareOptimizedTempJpeg(file, tempFile)
            }
            if (prep.errorReason != null) {
                return@withContext DryRunResult(
                    path = candidate.file.path,
                    originalSize = candidate.originalSize,
                    measuredSize = candidate.originalSize,
                    isWorthwhile = false,
                    hasDateMetadata = prep.hasDate,
                    hasLocationMetadata = prep.hasLocation,
                    skipReason = prep.errorReason
                )
            }
            val measured = tempFile.length()
            val worthwhile = isWorthwhileSaving(originalSize, measured)
            DryRunResult(
                path = candidate.file.path,
                originalSize = originalSize,
                measuredSize = measured,
                isWorthwhile = worthwhile,
                hasDateMetadata = prep.hasDate,
                hasLocationMetadata = prep.hasLocation,
                skipReason = if (worthwhile) null else "No worthwhile saving"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DryRunResult(
                path = candidate.file.path,
                originalSize = originalSize,
                measuredSize = originalSize,
                isWorthwhile = false,
                hasDateMetadata = false,
                hasLocationMetadata = false,
                skipReason = "Couldn't measure this image"
            )
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    /**
     * 7-step atomic compression:
     * 1. Check free space & permissions
     * 2. Write the selected optimized representation to temp file
     * 3. Validate temp JPEG decodes cleanly
     * 4. Restore preserved EXIF (date/time, GPS, orientation, color space)
     * 5. Preserve filesystem lastModified
     * 6. Move original to TrashManager (if available)
     * 7. Atomically promote temp file & update MediaStore
     */
    suspend fun compressLosslessJpeg(
        item: FileItem,
        trashManager: TrashManager? = null,
        validateBitmapDecode: Boolean = true
    ): CompressionOutcome = compressImage(item, CompressionMode.PIXEL_LOSSLESS, DEFAULT_VISUAL_QUALITY, trashManager, validateBitmapDecode)

    suspend fun compressImage(
        item: FileItem,
        mode: CompressionMode,
        quality: Int = DEFAULT_VISUAL_QUALITY,
        trashManager: TrashManager? = null,
        validateBitmapDecode: Boolean = true
    ): CompressionOutcome = withContext(Dispatchers.IO) {
        val sourceFile = File(item.path)
        if (!sourceFile.exists() || !sourceFile.isFile) {
            return@withContext CompressionOutcome(false, item.size, item.size, "File not found")
        }
        val parentDir = sourceFile.parentFile
            ?: return@withContext CompressionOutcome(false, item.size, item.size, "Invalid parent directory")

        val originalSize = sourceFile.length()
        val originalMtime = sourceFile.lastModified()

        // Step 1: Free space & writeability check
        if (!parentDir.canWrite()) {
            return@withContext CompressionOutcome(false, originalSize, originalSize, "Write permission denied")
        }
        if (parentDir.usableSpace < originalSize + 1024L * 1024L) {
            return@withContext CompressionOutcome(false, originalSize, originalSize, "Insufficient free storage")
        }

        val isPng = sourceFile.extension.equals("png", ignoreCase = true)
        val tempFile = File(parentDir, ".ym_tmp_${UUID.randomUUID()}.${if (isPng) "png" else "jpg"}")
        var trashBackup: TrashItem? = null
        try {
            // Step 2 & 4: Strip bloat segments + restore EXIF Date/Time, GPS, Orientation
            val prep = if (isPng) {
                prepareOptimizedTempPng(sourceFile, tempFile)
            } else if (mode == CompressionMode.VISUALLY_LOSSLESS) {
                prepareVisuallyLosslessTempJpeg(sourceFile, tempFile, quality)
            } else {
                prepareOptimizedTempJpeg(sourceFile, tempFile)
            }
            if (prep.errorReason != null) {
                return@withContext CompressionOutcome(false, originalSize, originalSize, prep.errorReason)
            }

            // Step 3: Validate decode integrity + worthwhile savings
            if (validateBitmapDecode && !isDecodableImage(tempFile)) {
                return@withContext CompressionOutcome(false, originalSize, originalSize, "Output validation failed")
            }

            val finalSize = tempFile.length()
            if (!isWorthwhileSaving(originalSize, finalSize)) {
                return@withContext CompressionOutcome(false, originalSize, originalSize, "No worthwhile saving")
            }

            // Step 5: Preserve filesystem timestamp
            if (originalMtime > 0L) {
                tempFile.setLastModified(originalMtime)
            }

            // Step 6: Backup original to Recycle Bin
            if (trashManager != null) {
                val trashed = trashManager.moveToTrash(item)
                if (trashed.isFailure) {
                    return@withContext CompressionOutcome(false, originalSize, originalSize, "Backup to Recycle Bin failed")
                }
                trashBackup = trashed.getOrNull()
            } else {
                if (!sourceFile.delete()) {
                    return@withContext CompressionOutcome(false, originalSize, originalSize, "Unable to replace original")
                }
            }

            // Step 7: Promote temp file atomically & re-apply mtime + MediaStore scan
            val promoted = tempFile.renameTo(sourceFile)
            if (!promoted) {
                tempFile.copyTo(sourceFile, overwrite = true)
                tempFile.delete()
            }
            if (originalMtime > 0L) {
                sourceFile.setLastModified(originalMtime)
            }

            context?.let { ctx ->
                val mime = if (isPng) "image/png" else "image/jpeg"
                try {
                    MediaScannerConnection.scanFile(ctx, arrayOf(sourceFile.absolutePath), arrayOf(mime), null)
                } catch (_: Exception) {}
            }

            CompressionOutcome(success = true, originalSize = originalSize, finalSize = sourceFile.length())
        } catch (e: Exception) {
            if (trashManager != null && trashBackup != null && !sourceFile.exists()) {
                trashManager.restore(trashBackup!!)
            }
            CompressionOutcome(false, originalSize, originalSize, e.message ?: "Compression failed")
        } finally {
            if (tempFile.exists()) tempFile.delete()
        }
    }

    private data class JpegInspection(
        val removableBytes: Long = 0L,
        val hasDate: Boolean = false,
        val hasLocation: Boolean = false,
        val errorReason: String? = null
    )

    private fun inspectJpegFile(file: File): JpegInspection {
        return try {
            val bytes = FileInputStream(file).use { input ->
                val header = ByteArray(minOf(input.channel.size(), MAX_HEADER_INSPECT_BYTES.toLong()).toInt())
                var length = 0
                while (length < header.size) {
                    val count = input.read(header, length, header.size - length)
                    if (count < 0) break
                    length += count
                }
                if (length == header.size) header else header.copyOf(length)
            }
            if (bytes.size < 4 || bytes[0] != 0xFF.toByte() || bytes[1] != 0xD8.toByte()) {
                return JpegInspection(errorReason = "Malformed or unreadable JPEG")
            }

            var pos = 2
            var removable = 0L
            var sawSof = false

            while (pos + 1 < bytes.size) {
                if (bytes[pos] != 0xFF.toByte()) {
                    return JpegInspection(errorReason = "Malformed JPEG marker stream")
                }
                while (pos < bytes.size && bytes[pos] == 0xFF.toByte()) pos++
                if (pos >= bytes.size) break
                val marker = bytes[pos].toInt() and 0xFF
                pos++

                if (marker == 0xD9 || marker == 0xDA) break // EOI or SOS
                if (marker == 0x00 || (marker in 0xD0..0xD7) || marker == 0x01) continue

                if (pos + 1 >= bytes.size) break
                val segLen = ((bytes[pos].toInt() and 0xFF) shl 8) or (bytes[pos + 1].toInt() and 0xFF)
                if (segLen < 2) return JpegInspection(errorReason = "Corrupt JPEG segment length")

                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    sawSof = true
                    if (pos + 7 < bytes.size) {
                        val precision = bytes[pos + 2].toInt() and 0xFF
                        val components = bytes[pos + 7].toInt() and 0xFF
                        if (precision > 8) {
                            return JpegInspection(errorReason = "HDR / >8-bit JPEGs are skipped")
                        }
                        if (components == 4) {
                            return JpegInspection(errorReason = "CMYK JPEGs are skipped to preserve color")
                        }
                    }
                }

                val isIccProfile = marker == 0xE2 && pos + 13 < bytes.size &&
                    String(bytes, pos + 2, 11, Charsets.US_ASCII) == "ICC_PROFILE"

                val isRemovable = when {
                    marker == 0xE1 -> true // APP1 (EXIF w/ thumbnail + XMP)
                    marker == 0xFE -> true // COM comment
                    marker == 0xED || marker == 0xEC || marker == 0xEE -> true // Photoshop/Ducky/Adobe APP12-14
                    marker == 0xE2 && !isIccProfile -> true // Non-ICC APP2 (e.g., MPF preview)
                    else -> false
                }
                if (isRemovable) {
                    removable += (segLen + 2).toLong()
                }

                pos += segLen
            }

            if (!sawSof && bytes.size < MAX_HEADER_INSPECT_BYTES) {
                return JpegInspection(errorReason = "Incomplete JPEG frame header")
            }

            val meta = exifAdapter.readPreserved(file)

            JpegInspection(
                removableBytes = removable,
                hasDate = meta.hasDate,
                hasLocation = meta.hasLocation
            )
        } catch (_: Exception) {
            JpegInspection(errorReason = "Malformed or unreadable JPEG")
        }
    }

    private fun prepareOptimizedTempJpeg(sourceFile: File, tempFile: File): JpegInspection {
        val raw = sourceFile.readBytes()
        if (raw.size < 4 || raw[0] != 0xFF.toByte() || raw[1] != 0xD8.toByte()) {
            return JpegInspection(errorReason = "Malformed or unreadable JPEG")
        }

        // Read preserved EXIF tags before stripping
        val preservedMeta = exifAdapter.readPreserved(sourceFile)
        val hasDate = preservedMeta.hasDate
        val hasLocation = preservedMeta.hasLocation

        val out = ByteArrayOutputStream(raw.size)
        out.write(0xFF)
        out.write(0xD8)

        var pos = 2
        var sawSos = false
        var sawSof = false

        while (pos + 1 < raw.size) {
            if (raw[pos] != 0xFF.toByte()) {
                return JpegInspection(errorReason = "Malformed JPEG marker stream")
            }
            while (pos < raw.size && raw[pos] == 0xFF.toByte()) pos++
            if (pos >= raw.size) break
            val marker = raw[pos].toInt() and 0xFF
            pos++

            if (marker == 0xDA) {
                // Start of Scan: copy verbatim through EOI
                out.write(0xFF)
                out.write(0xDA)
                out.write(raw, pos, raw.size - pos)
                sawSos = true
                break
            }

            if (marker == 0xD9) {
                out.write(0xFF)
                out.write(0xD9)
                break
            }

            if (marker == 0x00 || (marker in 0xD0..0xD7) || marker == 0x01) {
                out.write(0xFF)
                out.write(marker)
                continue
            }

            if (pos + 1 >= raw.size) {
                return JpegInspection(errorReason = "Truncated JPEG segment")
            }
            val segLen = ((raw[pos].toInt() and 0xFF) shl 8) or (raw[pos + 1].toInt() and 0xFF)
            if (segLen < 2 || pos + segLen > raw.size) {
                return JpegInspection(errorReason = "Corrupt JPEG segment length")
            }

            if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                sawSof = true
                if (pos + 7 < raw.size) {
                    val precision = raw[pos + 2].toInt() and 0xFF
                    val components = raw[pos + 7].toInt() and 0xFF
                    if (precision > 8) return JpegInspection(errorReason = "HDR / >8-bit JPEGs are skipped")
                    if (components == 4) return JpegInspection(errorReason = "CMYK JPEGs are skipped to preserve color")
                }
            }

            val isIccProfile = marker == 0xE2 && pos + 13 < raw.size &&
                String(raw, pos + 2, 11, Charsets.US_ASCII) == "ICC_PROFILE"

            val stripSegment = when {
                marker == 0xE1 -> true // APP1 (EXIF thumbnail bloat & XMP)
                marker == 0xFE -> true // COM comments
                marker == 0xED || marker == 0xEC || marker == 0xEE -> true
                marker == 0xE2 && !isIccProfile -> true
                else -> false
            }

            if (!stripSegment) {
                out.write(0xFF)
                out.write(marker)
                out.write(raw, pos, segLen)
            }
            pos += segLen
        }

        if (!sawSos || !sawSof) {
            return JpegInspection(errorReason = "Malformed or incomplete JPEG image")
        }

        FileOutputStream(tempFile).use { fos ->
            fos.write(out.toByteArray())
        }

        if (preservedMeta.tags.isNotEmpty()) {
            if (!exifAdapter.writePreserved(tempFile, preservedMeta)) {
                return JpegInspection(errorReason = "Failed to preserve EXIF metadata")
            }
        }

        return JpegInspection(hasDate = hasDate, hasLocation = hasLocation)
    }

    private fun prepareVisuallyLosslessTempJpeg(
        sourceFile: File,
        tempFile: File,
        quality: Int
    ): JpegInspection {
        val preservedMeta = exifAdapter.readPreserved(sourceFile)
        val iccProfiles = extractIccProfileSegments(sourceFile)
        val bitmap = try {
            BitmapFactory.decodeFile(sourceFile.absolutePath)
        } catch (_: OutOfMemoryError) {
            null
        } ?: return JpegInspection(errorReason = "JPEG is too large to process safely")

        return try {
            val safeQuality = quality.coerceIn(MIN_VISUAL_QUALITY, MAX_VISUAL_QUALITY)
            val encoded = FileOutputStream(tempFile).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, safeQuality, output)
            }
            if (!encoded || !tempFile.exists() || tempFile.length() == 0L) {
                JpegInspection(errorReason = "JPEG re-encoding failed")
            } else {
                if (preservedMeta.tags.isNotEmpty() && !exifAdapter.writePreserved(tempFile, preservedMeta)) {
                    JpegInspection(errorReason = "Failed to preserve EXIF metadata")
                } else if (iccProfiles.isNotEmpty() && !preserveIccProfileSegments(tempFile, iccProfiles)) {
                    JpegInspection(errorReason = "Failed to preserve color profile")
                } else {
                    JpegInspection(hasDate = preservedMeta.hasDate, hasLocation = preservedMeta.hasLocation)
                }
            }
        } catch (_: OutOfMemoryError) {
            JpegInspection(errorReason = "JPEG is too large to process safely")
        } catch (_: Exception) {
            JpegInspection(errorReason = "JPEG re-encoding failed")
        } finally {
            bitmap.recycle()
        }
    }

    private fun extractIccProfileSegments(sourceFile: File): List<ByteArray> {
        return runCatching {
            val raw = sourceFile.readBytes()
            if (raw.size < 4 || raw[0] != 0xFF.toByte() || raw[1] != 0xD8.toByte()) return@runCatching emptyList()
            val segments = mutableListOf<ByteArray>()
            var pos = 2
            while (pos + 3 < raw.size) {
                if (raw[pos] != 0xFF.toByte()) break
                val markerStart = pos
                while (pos < raw.size && raw[pos] == 0xFF.toByte()) pos++
                if (pos >= raw.size) break
                val marker = raw[pos].toInt() and 0xFF
                pos++
                if (marker == 0xDA || marker == 0xD9) break
                if (marker == 0x00 || marker in 0xD0..0xD7 || marker == 0x01) continue
                if (pos + 1 >= raw.size) break
                val length = ((raw[pos].toInt() and 0xFF) shl 8) or (raw[pos + 1].toInt() and 0xFF)
                if (length < 2 || pos + length > raw.size) break
                val isIcc = marker == 0xE2 && pos + 13 < raw.size &&
                    String(raw, pos + 2, 11, Charsets.US_ASCII) == "ICC_PROFILE"
                if (isIcc) {
                    segments += raw.copyOfRange(markerStart, pos + length)
                }
                pos += length
            }
            segments
        }.getOrDefault(emptyList())
    }

    private fun preserveIccProfileSegments(file: File, profiles: List<ByteArray>): Boolean {
        if (profiles.isEmpty() || extractIccProfileSegments(file).isNotEmpty()) return true
        return runCatching {
            val raw = file.readBytes()
            if (raw.size < 2 || raw[0] != 0xFF.toByte() || raw[1] != 0xD8.toByte()) return@runCatching false
            val out = ByteArrayOutputStream(raw.size + profiles.sumOf { it.size })
            out.write(raw, 0, 2)
            profiles.forEach { out.write(it) }
            out.write(raw, 2, raw.size - 2)
            FileOutputStream(file).use { it.write(out.toByteArray()) }
            extractIccProfileSegments(file).size == profiles.size
        }.getOrDefault(false)
    }

    private fun inspectPngFile(file: File): JpegInspection {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 33 || !isPngSignature(bytes)) {
                return JpegInspection(errorReason = "Malformed or unreadable PNG")
            }
            var pos = 8
            var removable = 0L
            var sawIhdr = false
            var sawIend = false
            while (pos + 12 <= bytes.size) {
                val len = ((bytes[pos].toInt() and 0xFF) shl 24) or
                    ((bytes[pos + 1].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 2].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 3].toInt() and 0xFF)
                val type = String(bytes, pos + 4, 4, Charsets.US_ASCII)
                val totalChunk = 12L + len.toLong()
                if (len < 0 || pos + totalChunk > bytes.size) {
                    return JpegInspection(errorReason = "Corrupt PNG chunk")
                }
                when (type) {
                    "IHDR" -> sawIhdr = true
                    "acTL" -> return JpegInspection(errorReason = "Animated PNGs are skipped to preserve frames")
                    "IEND" -> {
                        sawIend = true
                        break
                    }
                    "tEXt", "zTXt", "iTXt", "tIME" -> removable += totalChunk
                }
                pos += totalChunk.toInt()
            }
            if (!sawIhdr || !sawIend) return JpegInspection(errorReason = "Incomplete PNG stream")
            val meta = exifAdapter.readPreserved(file)
            JpegInspection(removableBytes = removable, hasDate = meta.hasDate, hasLocation = meta.hasLocation)
        } catch (_: Exception) {
            JpegInspection(errorReason = "Malformed or unreadable PNG")
        }
    }

    private fun prepareOptimizedTempPng(sourceFile: File, tempFile: File): JpegInspection {
        val raw = sourceFile.readBytes()
        if (raw.size < 33 || !isPngSignature(raw)) {
            return JpegInspection(errorReason = "Malformed or unreadable PNG")
        }
        val meta = exifAdapter.readPreserved(sourceFile)
        val out = ByteArrayOutputStream(raw.size)
        out.write(raw, 0, 8)
        var pos = 8
        var sawIhdr = false
        var sawIend = false
        while (pos + 12 <= raw.size) {
            val len = ((raw[pos].toInt() and 0xFF) shl 24) or
                ((raw[pos + 1].toInt() and 0xFF) shl 16) or
                ((raw[pos + 2].toInt() and 0xFF) shl 8) or
                (raw[pos + 3].toInt() and 0xFF)
            val type = String(raw, pos + 4, 4, Charsets.US_ASCII)
            val totalChunk = 12L + len.toLong()
            if (len < 0 || pos + totalChunk > raw.size) {
                return JpegInspection(errorReason = "Corrupt PNG chunk")
            }
            if (type == "IHDR") sawIhdr = true
            if (type == "acTL") return JpegInspection(errorReason = "Animated PNGs are skipped to preserve frames")

            val strip = type in setOf("tEXt", "zTXt", "iTXt", "tIME")
            if (!strip) {
                out.write(raw, pos, totalChunk.toInt())
            }
            pos += totalChunk.toInt()
            if (type == "IEND") {
                sawIend = true
                break
            }
        }
        if (!sawIhdr || !sawIend) return JpegInspection(errorReason = "Incomplete PNG stream")
        FileOutputStream(tempFile).use { it.write(out.toByteArray()) }
        return JpegInspection(hasDate = meta.hasDate, hasLocation = meta.hasLocation)
    }

    private fun isPngSignature(bytes: ByteArray): Boolean {
        val sig = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47,
            0x0D, 0x0A, 0x1A, 0x0A
        )
        for (i in sig.indices) {
            if (bytes[i] != sig[i]) return false
        }
        return true
    }

    private fun isDecodableImage(file: File): Boolean {
        return try {
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, opts)
            opts.outWidth > 0 && opts.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val MIN_WORTHWHILE_SAVING_BYTES = 4 * 1024L
        const val MIN_WORTHWHILE_SAVING_PERCENT = 15
        const val DEFAULT_VISUAL_QUALITY = 84
        const val MIN_VISUAL_QUALITY = 72
        const val MAX_VISUAL_QUALITY = 92
        private const val MAX_HEADER_INSPECT_BYTES = 512 * 1024

        private fun visualSizeRatio(quality: Int): Double {
            return when {
                quality >= 90 -> 0.68
                quality >= 84 -> 0.55
                quality >= 78 -> 0.47
                else -> 0.40
            }
        }

        private fun isWorthwhileSaving(originalSize: Long, outputSize: Long): Boolean {
            if (originalSize <= outputSize) return false
            val saved = originalSize - outputSize
            val percent = (saved * 100L) / originalSize.coerceAtLeast(1L)
            return saved >= MIN_WORTHWHILE_SAVING_BYTES && percent >= MIN_WORTHWHILE_SAVING_PERCENT
        }

        private val DATE_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME
        )

        private val PRESERVED_EXIF_TAGS = listOf(
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_GPS_ALTITUDE_REF,
            ExifInterface.TAG_GPS_TIMESTAMP,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_PROCESSING_METHOD,
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.TAG_COLOR_SPACE
        )
    }
}
