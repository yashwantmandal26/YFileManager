package com.yfilemanager.app.data.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

internal data class AppUpdate(
    val version: String,
    val name: String,
    val notes: String,
    val url: String,
    val size: Long,
    val sha256: String?
)

internal object GitHubUpdates {
    private const val Repository = "yashwantmandal26/YFileManager"
    private const val MaxApkBytes = 128L * 1024 * 1024
    private val versionPattern = Regex("""v?(\d+)\.(\d+)\.(\d+)""", RegexOption.IGNORE_CASE)

    internal fun isNewer(tag: String, installed: String): Boolean {
        fun numbers(version: String): List<Int>? {
            val groups = versionPattern.matchEntire(version)?.groupValues?.drop(1) ?: return null
            return groups.map { it.toIntOrNull() ?: return null }
        }
        val candidate = numbers(tag) ?: return false
        val current = numbers(installed) ?: return false
        val firstDifference = candidate.indices.firstOrNull { candidate[it] != current[it] } ?: return false
        return candidate[firstDifference] > current[firstDifference]
    }

    internal fun matchesAsset(tag: String, fileName: String, url: String): Boolean =
        versionPattern.matches(tag) &&
            fileName.equals("YFileManager-v${tag.removePrefix("v").removePrefix("V")}.apk", ignoreCase = true) &&
            url == "https://github.com/$Repository/releases/download/$tag/$fileName"

    suspend fun latest(installedVersion: String): AppUpdate? = withContext(Dispatchers.IO) {
        val connection = connect("https://api.github.com/repos/$Repository/releases/latest")
        try {
            if (connection.responseCode != 200) throw IOException("GitHub is unavailable. Try again later.")
            val release = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
            val tag = release.getString("tag_name")
            if (release.optBoolean("draft") || release.optBoolean("prerelease") || !isNewer(tag, installedVersion)) {
                return@withContext null
            }
            val assets = release.getJSONArray("assets")
            val asset = (0 until assets.length()).mapNotNull(assets::optJSONObject)
                .firstOrNull {
                    matchesAsset(tag, it.optString("name"), it.optString("browser_download_url")) &&
                        it.optLong("size") in 1..MaxApkBytes
                } ?: throw IOException("The release APK is not available yet. Try again later.")
            AppUpdate(
                version = tag,
                name = release.optString("name").takeUnless { it.isBlank() || it == "null" } ?: "YFileManager $tag",
                notes = release.optString("body").takeUnless { it.isBlank() || it == "null" }
                    ?: "The developer did not include release notes.",
                url = asset.getString("browser_download_url"),
                size = asset.getLong("size"),
                sha256 = asset.optString("digest").removePrefix("sha256:")
                    .takeIf { it.matches(Regex("[0-9a-fA-F]{64}")) }
            )
        } finally {
            connection.disconnect()
        }
    }

    suspend fun download(context: Context, update: AppUpdate, progress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "updates")
            if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Update storage is unavailable.")
            val apk = File(directory, "YFileManager-update.apk")
            val temp = File(directory, "pending-update.apk")
            val connection = connect(update.url)
            try {
                if (connection.responseCode != 200) throw IOException("Download failed. Try again.")
                val digest = MessageDigest.getInstance("SHA-256")
                var bytes = 0L
                var latestPercent = -1
                connection.inputStream.buffered().use { input ->
                    temp.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytes += count
                            if (bytes > update.size) throw IOException("The download size did not match the release.")
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            val percent = (bytes * 100 / update.size).toInt()
                            if (percent != latestPercent) {
                                latestPercent = percent
                                withContext(Dispatchers.Main) { progress(percent / 100f) }
                            }
                        }
                    }
                }
                val checksum = digest.digest().joinToString("") { "%02x".format(it) }
                if (bytes != update.size || update.sha256?.equals(checksum, ignoreCase = true) == false) {
                    throw IOException("The download could not be verified. Try again.")
                }
                coroutineContext.ensureActive()
                verifyApk(context, temp, update)
                if (!temp.renameTo(apk)) throw IOException("Couldn't prepare the update for installation.")
                apk
            } finally {
                temp.delete()
                connection.disconnect()
            }
        }

    @Suppress("DEPRECATION")
    private fun verifyApk(context: Context, file: File, update: AppUpdate) {
        val manager = context.packageManager
        val modern = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
        val flags = if (modern) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate = manager.getPackageArchiveInfo(file.absolutePath, flags)
            ?: throw IOException("Android could not read the update APK.")
        val installed = manager.getPackageInfo(context.packageName, flags)
        fun version(info: PackageInfo): Long =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
        fun signers(info: PackageInfo) =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners.orEmpty().toSet()
            else info.signatures.orEmpty().toSet()
        if (candidate.packageName != installed.packageName || version(candidate) <= version(installed) ||
            candidate.versionName != update.version.dropWhile { it == 'v' || it == 'V' }) {
            throw IOException("This APK is not a newer version of the installed app.")
        }
        val installedSigners = signers(installed)
        if (installedSigners.isEmpty() || signers(candidate) != installedSigners) {
            throw IOException("This update uses a different signing key.")
        }
    }

    private fun connect(url: String): HttpURLConnection = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 20_000
        setRequestProperty("Accept", if (url.startsWith("https://api.github.com/")) "application/vnd.github+json" else "*/*")
        setRequestProperty("User-Agent", "YFileManager")
    }
}
