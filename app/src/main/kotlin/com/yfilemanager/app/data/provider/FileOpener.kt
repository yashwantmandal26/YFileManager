package com.yfilemanager.app.data.provider

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.prefs.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException

private fun openerExtension(extension: String): String =
    when (val normalized = extension.lowercase()) {
        "jpeg" -> "jpg"
        else -> normalized
    }

internal data class FileViewer(
    val label: String,
    val component: ComponentName?
) {
    val id: String get() = component?.flattenToString() ?: "archive-preview"
}

internal data class OpenWithRequest(
    val file: FileItem,
    val intent: Intent,
    val viewers: List<FileViewer>,
    val savedViewerId: String?,
    val preferenceType: String,
    val typeLabel: String
)

internal class FileOpener(private val activity: Activity) {
    private val preferences = UserPreferences(activity.applicationContext)

    @Suppress("DEPRECATION")
    suspend fun prepare(file: FileItem): OpenWithRequest = withContext(Dispatchers.IO) {
        val localFile = File(file.path)
        if (!localFile.isFile) throw FileNotFoundException(file.path)

        val manager = activity.packageManager
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", localFile)
        val mimeType = when (file.extension) {
            "apk" -> "application/vnd.android.package-archive"
            "zip" -> "application/zip"
            else -> file.mimeType?.takeUnless { it == "application/octet-stream" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension)
                ?: file.mimeType
                ?: "*/*"
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

        val extension = openerExtension(file.extension)
        val (preferenceType, typeLabel) = when {
            extension.isNotEmpty() -> "extension:$extension" to ".${extension} files"
            mimeType != "*/*" && mimeType != "application/octet-stream" -> "mime:$mimeType" to "$mimeType files"
            else -> "path:${file.path}" to "this file"
        }
        val compatibleApps = manager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.exported && it.activityInfo.packageName != activity.packageName }
            .map {
                FileViewer(
                    label = it.loadLabel(manager).toString(),
                    component = ComponentName(it.activityInfo.packageName, it.activityInfo.name)
                )
            }
        val archiveViewer = if (file.extension == "zip") FileViewer("YFileManager archive viewer", null) else null
        val availableIds = (compatibleApps + listOfNotNull(archiveViewer)).mapTo(hashSetOf()) { it.id }
        val savedViewerId = preferences.getDefaultFileOpener(preferenceType)
            ?: preferences.getLegacyFileOpener(file.path)?.takeIf { it in availableIds }
            ?: if (extension.isNotEmpty()) {
                preferences.legacyFileOpeners()
                    .filter { (path, viewer) ->
                        viewer in availableIds && openerExtension(File(path).extension) == extension
                    }
                    .map { (_, viewer) -> viewer }
                    .distinct()
                    .take(2)
                    .singleOrNull()
            } else null
        val apps = compatibleApps.groupBy { it.component?.packageName }
            .values.map { variants -> variants.firstOrNull { it.id == savedViewerId } ?: variants.first() }
            .sortedBy { it.label.lowercase() }
        val viewers = listOfNotNull(archiveViewer) + apps
        OpenWithRequest(file, intent, viewers, savedViewerId?.takeIf { it in availableIds }, preferenceType, typeLabel)
    }

    fun open(request: OpenWithRequest, viewer: FileViewer, openArchive: (FileItem) -> Unit): Boolean {
        if (!File(request.file.path).isFile) return false
        val component = viewer.component
        if (component == null) {
            openArchive(request.file)
        } else {
            try {
                activity.startActivity(Intent(request.intent).setComponent(component))
            } catch (_: ActivityNotFoundException) {
                return false
            } catch (_: SecurityException) {
                return false
            }
        }
        preferences.setDefaultFileOpener(request.preferenceType, viewer.id)
        return true
    }
}
