package com.yfilemanager.app.data.cleaner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.compose.runtime.Immutable
import androidx.exifinterface.media.ExifInterface
import com.yfilemanager.app.core.model.FileItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import org.json.JSONObject
import java.io.File
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

enum class SimilaritySensitivity(val label: String, val maxHammingDistance: Int) {
    STRICT("Strict", 6),
    BALANCED("Balanced", 10),
    BROAD("Broad", 14)
}

@Immutable
data class SimilarImageGroup(
    val id: String,
    val files: List<FileItem>,
    val suggestedKeepPath: String
)

data class CachedImageSignature(
    val hash: Long,
    val width: Int,
    val height: Int
)

class ImageSimilarityEngine(private val context: Context? = null) {

    suspend fun findSimilarImages(
        images: List<FileItem>,
        sensitivity: SimilaritySensitivity = SimilaritySensitivity.BALANCED
    ): List<SimilarImageGroup> = withContext(Dispatchers.IO) {
        if (images.size < 2) return@withContext emptyList()

        val cacheFile = context?.let { File(it.filesDir, CACHE_FILE_NAME) }
        val cache = loadCache(cacheFile)
        var cacheDirty = false

        val signatures = mutableListOf<ImageWithSignature>()
        val targetImages = images.take(MAX_SIMILARITY_SCAN_IMAGES)
        targetImages.forEachIndexed { idx, item ->
            coroutineContext.ensureActive()
            if (idx % 12 == 0) yield()
            val file = File(item.path)
            if (!file.exists() || !file.isFile || file.length() <= 0L) return@forEachIndexed
            // Skip animated GIFs
            if (item.extension.equals("gif", ignoreCase = true)) return@forEachIndexed

            val key = buildCacheKey(item)
            val cached = cache[key]
            val sig = if (cached != null) {
                cached
            } else {
                val computed = computeSignatureForFile(file) ?: return@forEachIndexed
                cache[key] = computed
                cacheDirty = true
                computed
            }
            signatures.add(ImageWithSignature(item = item, sig = sig))
        }

        if (cacheDirty && cacheFile != null) {
            saveCache(cacheFile, cache)
        }

        clusterSignatures(signatures, sensitivity.maxHammingDistance)
    }

    private fun computeSignatureForFile(file: File): CachedImageSignature? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, 64, 64)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val rawBitmap = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return null

            val orientation = runCatching {
                ExifInterface(file).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

            val normalized = applyExifOrientation(rawBitmap, orientation)
            if (normalized !== rawBitmap) rawBitmap.recycle()

            val scaled = Bitmap.createScaledBitmap(normalized, 9, 8, true)
            val normWidth = normalized.width
            val normHeight = normalized.height
            if (scaled !== normalized) normalized.recycle()

            val pixels = IntArray(9 * 8)
            scaled.getPixels(pixels, 0, 9, 0, 0, 9, 8)
            scaled.recycle()

            val luminance = IntArray(9 * 8) { idx ->
                val c = pixels[idx]
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                (r * 299 + g * 587 + b * 114) / 1000
            }

            val dHash = computeDHashFromLuminance(luminance)
            val origW = if (orientation == ExifInterface.ORIENTATION_ROTATE_90 || orientation == ExifInterface.ORIENTATION_ROTATE_270) {
                bounds.outHeight
            } else bounds.outWidth
            val origH = if (orientation == ExifInterface.ORIENTATION_ROTATE_90 || orientation == ExifInterface.ORIENTATION_ROTATE_270) {
                bounds.outWidth
            } else bounds.outHeight

            CachedImageSignature(
                hash = dHash,
                width = max(origW, normWidth),
                height = max(origH, normHeight)
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(270f)
            else -> return bitmap
        }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        } catch (_: Exception) {
            bitmap
        }
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int, reqHeight: Int): Int {
        var inSampleSize = 1
        if (height > reqHeight || width > reqWidth) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while (halfHeight / inSampleSize >= reqHeight && halfWidth / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    private fun loadCache(file: File?): MutableMap<String, CachedImageSignature> {
        val map = mutableMapOf<String, CachedImageSignature>()
        if (file == null || !file.exists()) return map
        try {
            val obj = JSONObject(file.readText())
            if (obj.optInt("version", 0) != ALGORITHM_VERSION) return map
            val entries = obj.optJSONObject("entries") ?: return map
            val keys = entries.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val entry = entries.optJSONObject(k) ?: continue
                map[k] = CachedImageSignature(
                    hash = entry.getLong("h"),
                    width = entry.getInt("w"),
                    height = entry.getInt("ht")
                )
            }
        } catch (_: Exception) {}
        return map
    }

    private fun saveCache(file: File, map: Map<String, CachedImageSignature>) {
        try {
            val entries = JSONObject()
            // Keep cache bounded to most recent 5000 entries
            map.entries.take(5000).forEach { (k, v) ->
                entries.put(
                    k,
                    JSONObject().apply {
                        put("h", v.hash)
                        put("w", v.width)
                        put("ht", v.height)
                    }
                )
            }
            val root = JSONObject().apply {
                put("version", ALGORITHM_VERSION)
                put("entries", entries)
            }
            file.writeText(root.toString())
        } catch (_: Exception) {}
    }

    data class ImageWithSignature(
        val item: FileItem,
        val sig: CachedImageSignature
    )

    companion object {
        const val ALGORITHM_VERSION = 1
        private const val MAX_SIMILARITY_SCAN_IMAGES = 600
        private const val CACHE_FILE_NAME = "yfilemanager_dhash_cache.json"

        fun buildCacheKey(item: FileItem): String {
            val contentId = item.uri?.toString() ?: item.path
            return "$contentId|${item.size}|${item.lastModified}|v$ALGORITHM_VERSION"
        }

        /**
         * Computes a 64-bit Difference Hash (dHash) from a 9x8 row-major grayscale luminance array.
         */
        fun computeDHashFromLuminance(gray9x8: IntArray): Long {
            require(gray9x8.size == 72) { "Expected 9x8 (72) luminance samples" }
            var hash = 0L
            var bitIndex = 0
            for (y in 0 until 8) {
                val rowOffset = y * 9
                for (x in 0 until 8) {
                    if (gray9x8[rowOffset + x] < gray9x8[rowOffset + x + 1]) {
                        hash = hash or (1L shl bitIndex)
                    }
                    bitIndex++
                }
            }
            return hash
        }

        fun hammingDistance(a: Long, b: Long): Int = java.lang.Long.bitCount(a xor b)

        fun areAspectAndResolutionCompatible(a: CachedImageSignature, b: CachedImageSignature): Boolean {
            if (a.width <= 0 || a.height <= 0 || b.width <= 0 || b.height <= 0) return false
            val ratioA = a.width.toFloat() / a.height.toFloat()
            val ratioB = b.width.toFloat() / b.height.toFloat()
            if (abs(ratioA - ratioB) > 0.18f) return false

            val areaA = a.width.toLong() * a.height.toLong()
            val areaB = b.width.toLong() * b.height.toLong()
            val minArea = min(areaA, areaB).toFloat()
            val maxArea = max(areaA, areaB).toFloat()
            return (minArea / maxArea) >= 0.25f
        }

        fun clusterSignatures(
            signatures: List<ImageWithSignature>,
            maxHammingDistance: Int
        ): List<SimilarImageGroup> {
            val visited = BooleanArray(signatures.size)
            val groups = mutableListOf<SimilarImageGroup>()

            for (i in signatures.indices) {
                if (visited[i]) continue
                val seed = signatures[i]
                val cluster = mutableListOf(seed)
                visited[i] = true

                for (j in i + 1 until signatures.size) {
                    if (visited[j]) continue
                    val candidate = signatures[j]
                    if (
                        areAspectAndResolutionCompatible(seed.sig, candidate.sig) &&
                        hammingDistance(seed.sig.hash, candidate.sig.hash) <= maxHammingDistance
                    ) {
                        cluster.add(candidate)
                        visited[j] = true
                    }
                }

                if (cluster.size > 1) {
                    val sorted = cluster.sortedWith(
                        compareByDescending<ImageWithSignature> { it.sig.width.toLong() * it.sig.height.toLong() }
                            .thenByDescending { it.item.size }
                            .thenBy { it.item.lastModified }
                    )
                    val files = sorted.map { it.item }
                    groups.add(
                        SimilarImageGroup(
                            id = "sim_${seed.sig.hash}_${files.first().path.hashCode()}",
                            files = files,
                            suggestedKeepPath = files.first().path
                        )
                    )
                }
            }

            return groups.sortedByDescending { it.files.sumOf { f -> f.size } }
        }
    }
}
