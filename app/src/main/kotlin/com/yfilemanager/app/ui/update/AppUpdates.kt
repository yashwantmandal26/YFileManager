package com.yfilemanager.app.ui.update

import android.content.Intent
import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.yfilemanager.app.BuildConfig
import com.yfilemanager.app.core.designsystem.GlassCard
import com.yfilemanager.app.core.designsystem.LocalGlassPalette
import com.yfilemanager.app.core.designsystem.MotionTokens
import com.yfilemanager.app.core.model.FileItem
import com.yfilemanager.app.data.update.AppUpdate
import com.yfilemanager.app.data.update.GitHubUpdates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

internal class AppUpdateController(private val activity: ComponentActivity) {
    var update by mutableStateOf<AppUpdate?>(null)
        private set
    var showBanner by mutableStateOf(false)
        private set
    var showDetails by mutableStateOf(false)
        private set
    var checking by mutableStateOf(false)
        private set
    var progress by mutableStateOf<Float?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    private var downloaded: File? = null
    private var downloadJob: Job? = null
    private val permission = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (activity.packageManager.canRequestPackageInstalls()) install()
        else message = "Allow installs from YFileManager to finish the update."
    }

    fun check(manual: Boolean) {
        if (manual) showDetails = true
        if (checking || progress != null) return
        if (BuildConfig.DEBUG) {
            if (manual) message = "GitHub updates are available in the signed release build."
            return
        }
        checking = true
        message = null
        activity.lifecycleScope.launch {
            try {
                val prefs = activity.getSharedPreferences("update_checks", Context.MODE_PRIVATE)
                val now = System.currentTimeMillis()
                val elapsed = now - prefs.getLong("last_check", 0L)
                if (!manual && elapsed in 0 until 6 * 60 * 60 * 1000L) return@launch
                val latest = GitHubUpdates.latest(BuildConfig.VERSION_NAME)
                prefs.edit().putLong("last_check", now).apply()
                if (latest?.version != update?.version) downloaded = null
                update = latest
                showBanner = latest != null
                if (latest == null) message = "YFileManager is up to date."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = (e as? IOException)?.message ?: "Couldn't check for updates. Try again."
            } finally {
                checking = false
            }
        }
    }

    fun review() {
        message = null
        showDetails = true
    }

    fun dismissBanner() { showBanner = false }

    fun dismissDetails() {
        showDetails = false
        showBanner = false
    }

    fun downloadAndInstall() {
        val release = update ?: return
        if (progress != null || checking) return
        message = null
        if (downloaded?.isFile == true) {
            install()
            return
        }
        progress = 0f
        downloadJob = activity.lifecycleScope.launch {
            try {
                downloaded = GitHubUpdates.download(activity.applicationContext, release) { progress = it }
                install()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = (e as? IOException)?.message ?: "Couldn't download the update. Try again."
            } finally {
                progress = null
            }
        }
    }

    fun cancelDownload() { downloadJob?.cancel() }

    private fun install() {
        val file = downloaded?.takeIf { it.isFile } ?: return
        showDetails = true
        try {
            if (!activity.packageManager.canRequestPackageInstalls()) {
                permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
                return
            }
            val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
            activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            })
        } catch (_: Exception) {
            message = "Couldn't open Android's installer. Check your installation settings and try again."
        }
    }
}

@Composable
internal fun UpdateBanner(controller: AppUpdateController) {
    val update = controller.update
    val palette = LocalGlassPalette.current
    AnimatedVisibility(
        visible = controller.showBanner && update != null,
        enter = MotionTokens.panelEnter(fromTop = true),
        exit = MotionTokens.panelExit(toTop = true),
        modifier = Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        GlassCard(modifier = Modifier.fillMaxWidth(), customSurfaceColor = palette.surfaceElevated) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("New update available", color = palette.textPrimary, fontWeight = FontWeight.Bold)
                    update?.let { Text("${it.version} · ${FileItem.formatSizeBytes(it.size)}", color = palette.textSecondary) }
                }
                TextButton(onClick = controller::review) { Text("What's new") }
                TextButton(onClick = controller::dismissBanner) { Text("Later") }
            }
        }
    }
}

@Composable
internal fun UpdateDetails(controller: AppUpdateController) {
    if (!controller.showDetails) return
    val update = controller.update
    val progress = controller.progress
    AlertDialog(
        onDismissRequest = { if (progress == null) controller.dismissDetails() },
        containerColor = LocalGlassPalette.current.surfaceElevated,
        title = { Text(update?.name ?: "App updates") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (controller.checking) {
                    Text("Checking GitHub…")
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                } else if (update != null) {
                    Text("${update.version} · ${FileItem.formatSizeBytes(update.size)} download", fontWeight = FontWeight.SemiBold)
                    Text(
                        update.notes,
                        Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState())
                    )
                    if (progress != null) {
                        Text("Downloading ${(progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
                controller.message?.let { Text(it) }
            }
        },
        confirmButton = {
            if (update != null) {
                TextButton(onClick = controller::downloadAndInstall, enabled = progress == null && !controller.checking) {
                    Text("Install update")
                }
            }
        },
        dismissButton = {
            if (progress == null) {
                TextButton(onClick = controller::dismissDetails) { Text("Close") }
            } else {
                TextButton(onClick = controller::cancelDownload) { Text("Cancel download") }
            }
        }
    )
}
