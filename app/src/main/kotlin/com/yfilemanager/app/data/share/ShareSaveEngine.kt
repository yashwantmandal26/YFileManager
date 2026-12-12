package com.yfilemanager.app.data.share

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import kotlin.coroutines.coroutineContext

internal data class IncomingShare(
    val uris: Set<Uri>,
    val text: String?,
    val sourcePackage: String?,
    val mimeType: String?
)

internal data class ShareSaveResult(val savedFiles: List<File>, val failedCount: Int, val destination: File)

internal object ShareSaveEngine {
    const val ROOT_FOLDER_NAME = "Shared with YFileManager"
    const val UNKNOWN_SOURCE = "Unknown app"
    private val saveLock = Mutex()
    private val invalidNameChars = Regex("""[\\/:*?"<>|\p{Cntrl}]""")
    private val packagePattern = Regex("""[\w]+(\.[\w]+)+""")

    fun readShare(intent: Intent, sourcePackage: String?): IncomingShare? {
        val uris = linkedSetOf<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                runCatching { IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) }
                    .getOrNull()?.let { uris.add(it) }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                runCatching { IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) }
                    .getOrNull()?.filterIsInstance<Uri>()?.let { uris.addAll(it) }
            }
            else -> return null
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }
        if (uris.isEmpty()) intent.data?.takeIf { it.scheme == ContentResolver.SCHEME_CONTENT }?.let { uris.add(it) }
        val text = if (uris.isEmpty()) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString() else null
        if (uris.isEmpty() && text.isNullOrBlank()) return null
        return IncomingShare(uris, text, sourcePackage, intent.type)
    }

    @Suppress("DEPRECATION")
    suspend fun save(context: Context, share: IncomingShare): ShareSaveResult = withContext(Dispatchers.IO) {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val root = sharedDownloadsFolder(downloads)
        val resolver = context.contentResolver
        val saved = mutableListOf<File>()
        val count = share.uris.size.coerceAtLeast(1)
        saveLock.withLock {
            for (uri in share.uris) {
                coroutineContext.ensureActive()
                try {
                    if (uri.scheme != ContentResolver.SCHEME_CONTENT) continue
                    val folder = sourceFolder(context, root, share.sourcePackage, uri)
                    val name = fileName(resolver, uri, share.mimeType)
                    resolver.openInputStream(uri)?.use { input ->
                        saved += copySharedContent(folder, name, input) { coroutineContext.ensureActive() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Keep the attachments already saved if another attachment is unavailable.
                }
            }
            if (share.uris.isEmpty() && share.text != null) {
                try {
                    val folder = sourceFolder(context, root, share.sourcePackage, null)
                    share.text.byteInputStream().use { input ->
                        saved += copySharedContent(folder, "Shared text.txt", input) { coroutineContext.ensureActive() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
        if (saved.isNotEmpty()) {
            runCatching {
                MediaScannerConnection.scanFile(context, saved.map { it.absolutePath }.toTypedArray(), null, null)
            }
        }
        val destination = saved.mapNotNull { it.parentFile }.distinct().singleOrNull() ?: root
        ShareSaveResult(saved, count - saved.size, destination)
    }

    internal fun sharedDownloadsFolder(downloads: File): File = File(downloads, ROOT_FOLDER_NAME)

    @Suppress("DEPRECATION")
    private fun sourceFolder(context: Context, root: File, hintedPackage: String?, uri: Uri?): File {
        val manager = context.packageManager
        val sender = hintedPackage?.takeIf(::isSourceApp)
            ?: uri?.authority?.let { manager.resolveContentProvider(it, 0)?.packageName }?.takeIf(::isSourceApp)
        val label = if (sender == null) UNKNOWN_SOURCE else try {
            manager.getApplicationLabel(manager.getApplicationInfo(sender, 0)).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            sender
        }
        val safeLabel = safeShareName(label, UNKNOWN_SOURCE)
        val folder = File(root, if (sender == null) UNKNOWN_SOURCE else appFolderName(context, sender, safeLabel))
        val expectedRoot = sharedDownloadsFolder(requireNotNull(root.parentFile).canonicalFile)
        if (root.canonicalFile != expectedRoot || folder.canonicalFile != File(expectedRoot, folder.name)) {
            throw IOException("Share folder is outside its expected location")
        }
        return folder
    }

    private fun appFolderName(context: Context, sender: String, label: String): String {
        val folders = context.getSharedPreferences("share_source_folders", Context.MODE_PRIVATE)
        folders.getString(sender, null)?.let { return it }
        val usedNames = folders.all.values.filterIsInstance<String>() + UNKNOWN_SOURCE
        val folderName = if (usedNames.any { it.equals(label, ignoreCase = true) }) {
            "${label.take(40)} ($sender)"
        } else {
            label
        }
        folders.edit().putString(sender, folderName).apply()
        return folderName
    }

    fun firstSourcePackage(vararg packages: String?): String? =
        packages.firstOrNull { it != null && isSourceApp(it) }

    private fun isSourceApp(candidate: String): Boolean =
        candidate.matches(packagePattern) && candidate != "com.android.systemui" &&
            !candidate.contains(".intentresolver") && !candidate.startsWith("com.android.providers.") &&
            !candidate.startsWith("com.google.android.providers.")

    private fun fileName(resolver: ContentResolver, uri: Uri, intentType: String?): String {
        val reported = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
        val segment = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { '.' in it }
        val usableName = safeShareName(reported?.takeIf { it.isNotBlank() } ?: segment.orEmpty(), "")
        if (usableName.isNotEmpty()) return usableName

        val mimeTypes = MimeTypeMap.getSingleton()
        val providerType = runCatching { resolver.getType(uri) }.getOrNull()
        val extension = sequenceOf(providerType, intentType).filterNotNull()
            .firstNotNullOfOrNull { mimeTypes.getExtensionFromMimeType(it) } ?: "bin"
        return "Shared file.$extension"
    }

    internal fun safeShareName(name: String, fallback: String): String {
        val clean = name.replace(invalidNameChars, "_").trim().trim('.').ifBlank { fallback }
        if (clean.toByteArray().size <= 200) return clean
        val extension = clean.substringAfterLast('.', "").takeIf { it.length in 1..12 } ?: return clean.take(60)
        return clean.substringBeforeLast('.').take(54) + "." + extension
    }

    internal fun copySharedContent(folder: File, name: String, input: InputStream, checkActive: () -> Unit): File {
        if (!folder.isDirectory && !folder.mkdirs()) throw IOException("Could not create the share folder")
        val temporary = File.createTempFile(".pending-share-", ".tmp", folder)
        try {
            temporary.outputStream().buffered().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
            val extension = if ('.' in name) "." + name.substringAfterLast('.') else ""
            val stem = name.removeSuffix(extension)
            var index = 1
            while (true) {
                checkActive()
                val destination = File(folder, if (index == 1) name else "${stem}_$index$extension")
                try {
                    Files.move(temporary.toPath(), destination.toPath())
                    return destination
                } catch (_: FileAlreadyExistsException) {
                    index++
                }
            }
        } finally {
            temporary.delete()
        }
    }
}
