package com.yfilemanager.app.data.network

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Native Android HTTP server using standard java.net.ServerSocket.
 * Supports folder browsing, safe canonicalized downloads, HTTP Range partial streaming,
 * and fast raw-stream uploads from any PC/Mac browser.
 */
class WebShareServer(private val context: Context) {

    private data class SelectedDownload(val file: File, val path: String)

    private var serverSocket: ServerSocket? = null
    private var executor: ExecutorService? = null
    @Volatile private var selectedDownload: SelectedDownload? = null

    @Volatile
    var isRunning: Boolean = false
        private set

    val port: Int = 8080

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    val host = addr.hostAddress ?: continue
                    if (!addr.isLoopbackAddress && host.indexOf(':') == -1) {
                        return host
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    suspend fun startServer(download: File? = null): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (download != null && (!download.isFile || !download.canRead())) {
                return@withContext Result.failure(IllegalArgumentException("File is unavailable"))
            }
            val selected = download?.let { SelectedDownload(it, "/share/${UUID.randomUUID()}") }
            val url = "http://${getLocalIpAddress()}:$port${selected?.path.orEmpty()}"
            if (isRunning) {
                selectedDownload = selected
                return@withContext Result.success(url)
            }

            val sSocket = ServerSocket(port)
            val pool = Executors.newCachedThreadPool()
            selectedDownload = selected
            executor = pool
            serverSocket = sSocket
            isRunning = true

            pool.execute {
                while (isRunning && !sSocket.isClosed) {
                    try {
                        val client = sSocket.accept()
                        pool.execute { handleClient(client) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }

            Result.success(url)
        } catch (e: Exception) {
            stopServer()
            Result.failure(e)
        }
    }

    fun stopServer() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
        try {
            executor?.shutdownNow()
        } catch (_: Exception) {}
        executor = null
        selectedDownload = null
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { client ->
                val rawIn = BufferedInputStream(client.getInputStream(), IO_BUFFER_SIZE)
                val requestLine = readHttpLine(rawIn) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return

                val method = parts[0].uppercase()
                val pathAndQuery = parts[1]
                val path = pathAndQuery.substringBefore('?')
                val queryParams = parseQueryParams(pathAndQuery.substringAfter('?', ""))

                val headers = mutableMapOf<String, String>()
                while (true) {
                    val headerLine = readHttpLine(rawIn) ?: break
                    if (headerLine.isEmpty()) break
                    val idx = headerLine.indexOf(':')
                    if (idx > 0) {
                        val key = headerLine.substring(0, idx).trim().lowercase()
                        val value = headerLine.substring(idx + 1).trim()
                        headers[key] = value
                    }
                }

                val output = BufferedOutputStream(client.getOutputStream(), IO_BUFFER_SIZE)
                if (!isRunning) return
                val selection = selectedDownload
                if (selection != null) {
                    if (method == "GET" && path == selection.path && selection.file.isFile) {
                        serveFile(selection.file, headers["range"], output)
                    } else {
                        writeSimpleResponse(output, 404, "Not Found", "File not found")
                    }
                    return
                }

                when {
                    method == "GET" && (path == "/" || path == "/index.html") -> {
                        val requestedDir = queryParams["dir"]
                        serveHtmlPage(requestedDir, output)
                    }
                    method == "GET" && path == "/download" -> {
                        val filePath = queryParams["path"] ?: ""
                        serveDownload(filePath, headers["range"], output)
                    }
                    method == "POST" && path == "/upload" -> {
                        val contentLength = headers["content-length"]?.toLongOrNull() ?: 0L
                        val targetDir = queryParams["dir"]
                        val fileName = queryParams["name"] ?: headers["x-file-name"]
                        serveUpload(rawIn, contentLength, targetDir, fileName, output)
                    }
                    else -> {
                        writeSimpleResponse(output, 404, "Not Found", "Not Found")
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun serveHtmlPage(requestedDir: String?, output: OutputStream) {
        val root = Environment.getExternalStorageDirectory()
        val currentDir = resolveSafeDirectory(requestedDir, root) ?: root
        val rawFiles = currentDir.listFiles()?.filter { !it.name.startsWith(".") } ?: emptyList()
        val sortedFiles = rawFiles.sortedWith(
            compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase() }
        )

        val rootCanonical = root.canonicalPath
        val currentCanonical = currentDir.canonicalPath
        val canGoUp = currentCanonical != rootCanonical && currentDir.parentFile != null
        val parentUrl = if (canGoUp) {
            "/?dir=${encodeParam(currentDir.parentFile?.canonicalPath ?: rootCanonical)}"
        } else null

        val rowsHtml = StringBuilder()
        if (parentUrl != null) {
            rowsHtml.append(
                """
                <tr>
                    <td><a class="folder-link" href="$parentUrl">⬆️ .. (Parent Folder)</a></td>
                    <td>Folder</td>
                    <td></td>
                </tr>
                """.trimIndent()
            )
        }

        for (f in sortedFiles) {
            val safeName = escapeHtml(f.name)
            val encodedPath = encodeParam(f.absolutePath)
            if (f.isDirectory) {
                rowsHtml.append(
                    """
                    <tr>
                        <td><a class="folder-link" href="/?dir=$encodedPath">📁 $safeName</a></td>
                        <td>Folder</td>
                        <td></td>
                    </tr>
                    """.trimIndent()
                )
            } else {
                val sizeStr = formatSize(f.length())
                rowsHtml.append(
                    """
                    <tr>
                        <td>📄 $safeName</td>
                        <td>$sizeStr</td>
                        <td><a class="btn" href="/download?path=$encodedPath">Download</a></td>
                    </tr>
                    """.trimIndent()
                )
            }
        }

        val currentDirEncoded = encodeParam(currentCanonical)
        val displayPath = escapeHtml(
            if (currentCanonical == rootCanonical) "Internal Storage"
            else "Internal Storage" + currentCanonical.removePrefix(rootCanonical)
        )

        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="utf-8">
                <title>YFileManager - Wireless PC Share</title>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                    body {
                        background: #0B0F19;
                        color: #F8FAFC;
                        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                        margin: 0;
                        padding: 24px;
                        display: flex;
                        justify-content: center;
                    }
                    .container {
                        max-width: 900px;
                        width: 100%;
                        background: #151D2A;
                        border: 1px solid #263345;
                        border-radius: 20px;
                        padding: 28px;
                        box-sizing: border-box;
                    }
                    h1 { color: #818CF8; margin: 0 0 6px 0; font-size: 24px; }
                    .path-pill {
                        display: inline-block;
                        background: #1E2838;
                        border: 1px solid #2E3D56;
                        border-radius: 10px;
                        padding: 6px 12px;
                        color: #CBD5E1;
                        font-size: 13px;
                        margin: 12px 0;
                    }
                    .upload-box {
                        margin-top: 12px;
                        padding: 16px;
                        border: 2px dashed #4F46E5;
                        border-radius: 14px;
                        background: #111823;
                        display: flex;
                        flex-wrap: wrap;
                        gap: 12px;
                        align-items: center;
                        justify-content: space-between;
                    }
                    table { width: 100%; border-collapse: collapse; margin-top: 20px; }
                    th, td { text-align: left; padding: 12px 8px; border-bottom: 1px solid #1E2838; font-size: 14px; }
                    th { color: #94A3B8; font-size: 12px; text-transform: uppercase; letter-spacing: 0.5px; }
                    .folder-link { color: #E2E8F0; text-decoration: none; font-weight: 600; }
                    .folder-link:hover { color: #818CF8; }
                    .btn {
                        background: #312E81;
                        color: #A5B4FC;
                        border: 1px solid #6366F1;
                        padding: 6px 12px;
                        border-radius: 8px;
                        text-decoration: none;
                        font-weight: 600;
                        font-size: 12px;
                        cursor: pointer;
                    }
                    .btn:hover { background: #6366F1; color: #FFFFFF; }
                    #status { font-size: 12px; color: #94A3B8; }
                </style>
            </head>
            <body>
                <div class="container">
                    <h1>YFileManager Wi-Fi Transfer</h1>
                    <div class="path-pill">$displayPath</div>
                    <div class="upload-box">
                        <input type="file" id="fileInput" multiple style="color:#CBD5E1;" />
                        <div style="display:flex;align-items:center;gap:12px;">
                            <span id="status">Select files to upload to this folder</span>
                            <button class="btn" onclick="uploadFiles()">Upload</button>
                        </div>
                    </div>
                    <table>
                        <thead>
                            <tr><th>Name</th><th>Size</th><th>Action</th></tr>
                        </thead>
                        <tbody>
                            $rowsHtml
                        </tbody>
                    </table>
                </div>
                <script>
                    async function uploadFiles() {
                        const input = document.getElementById('fileInput');
                        const status = document.getElementById('status');
                        if (!input.files.length) return;
                        for (let i = 0; i < input.files.length; i++) {
                            const file = input.files[i];
                            status.textContent = 'Uploading ' + file.name + ' (' + (i + 1) + '/' + input.files.length + ')...';
                            await fetch('/upload?dir=$currentDirEncoded&name=' + encodeURIComponent(file.name), {
                                method: 'POST',
                                body: file
                            });
                        }
                        status.textContent = 'Done! Reloading...';
                        location.reload();
                    }
                </script>
            </body>
            </html>
        """.trimIndent()

        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=UTF-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        output.write(header.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun serveDownload(filePath: String, rangeHeader: String?, output: OutputStream) {
        val root = Environment.getExternalStorageDirectory()
        val file = resolveSafeFile(filePath, root)
        if (file == null || !file.exists() || !file.isFile) {
            writeSimpleResponse(output, 404, "Not Found", "File not found")
            return
        }
        serveFile(file, rangeHeader, output)
    }

    private fun serveFile(file: File, rangeHeader: String?, output: OutputStream) {
        val length = file.length()
        val ext = file.extension.lowercase()
        val mime = if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        } else "application/octet-stream"
        val safeFilename = file.name.replace(Regex("[^a-zA-Z0-9 ._-]"), "_")
        val filenameHeader = "Content-Disposition: attachment; filename=\"$safeFilename\"; filename*=UTF-8''${encodeParam(file.name).replace("+", "%20")}\r\n"

        val range = parseRangeHeader(rangeHeader, length)
        if (range != null) {
            val (start, end) = range
            val contentLength = (end - start) + 1L
            val header = buildString {
                append("HTTP/1.1 206 Partial Content\r\n")
                append("Content-Type: $mime\r\n")
                append("Accept-Ranges: bytes\r\n")
                append("Content-Range: bytes $start-$end/$length\r\n")
                append(filenameHeader)
                append("Cache-Control: no-store\r\n")
                append("Content-Length: $contentLength\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(header.toByteArray())
            RandomAccessFile(file, "r").use { raf ->
                raf.seek(start)
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var remaining = contentLength
                while (remaining > 0L) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val read = raf.read(buffer, 0, toRead)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    remaining -= read
                }
            }
        } else {
            val header = buildString {
                append("HTTP/1.1 200 OK\r\n")
                append("Content-Type: $mime\r\n")
                append("Accept-Ranges: bytes\r\n")
                append(filenameHeader)
                append("Cache-Control: no-store\r\n")
                append("Content-Length: $length\r\n")
                append("Connection: close\r\n\r\n")
            }
            output.write(header.toByteArray())
            BufferedInputStream(FileInputStream(file), IO_BUFFER_SIZE).use { bis ->
                val buffer = ByteArray(IO_BUFFER_SIZE)
                var bytesRead: Int
                while (bis.read(buffer).also { bytesRead = it } > 0) {
                    output.write(buffer, 0, bytesRead)
                }
            }
        }
        output.flush()
    }

    private fun serveUpload(
        input: InputStream,
        contentLength: Long,
        targetDirPath: String?,
        rawFileName: String?,
        output: OutputStream
    ) {
        val root = Environment.getExternalStorageDirectory()
        val defaultDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val targetDir = resolveSafeDirectory(targetDirPath, root) ?: defaultDir
        if (!targetDir.exists()) targetDir.mkdirs()

        val cleanName = (rawFileName ?: "uploaded_${System.currentTimeMillis()}.bin")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .ifBlank { "uploaded_${System.currentTimeMillis()}.bin" }

        var dest = File(targetDir, cleanName)
        if (dest.exists()) {
            val base = dest.nameWithoutExtension
            val ext = if (dest.extension.isNotEmpty()) ".${dest.extension}" else ""
            var index = 1
            while (dest.exists()) {
                dest = File(targetDir, "${base}_$index$ext")
                index++
            }
        }

        BufferedOutputStream(FileOutputStream(dest), IO_BUFFER_SIZE).use { bos ->
            val buffer = ByteArray(IO_BUFFER_SIZE)
            var remaining = contentLength
            while (remaining > 0L) {
                val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                val read = input.read(buffer, 0, toRead)
                if (read <= 0) break
                bos.write(buffer, 0, read)
                remaining -= read
            }
        }

        try {
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), null, null)
        } catch (_: Exception) {}

        writeSimpleResponse(output, 200, "OK", "Uploaded ${escapeHtml(dest.name)}")
    }

    private fun resolveSafeDirectory(rawPath: String?, root: File): File? {
        if (rawPath.isNullOrBlank()) return null
        return try {
            val candidate = File(rawPath)
            val rootCanonical = root.canonicalPath
            val candCanonical = candidate.canonicalPath
            val prefix = if (rootCanonical.endsWith(File.separator)) rootCanonical else "$rootCanonical${File.separator}"
            if ((candCanonical == rootCanonical || candCanonical.startsWith(prefix)) && candidate.exists() && candidate.isDirectory) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSafeFile(rawPath: String, root: File): File? {
        if (rawPath.isBlank()) return null
        return try {
            val candidate = File(rawPath)
            val rootCanonical = root.canonicalPath
            val candCanonical = candidate.canonicalPath
            val prefix = if (rootCanonical.endsWith(File.separator)) rootCanonical else "$rootCanonical${File.separator}"
            if (candCanonical.startsWith(prefix) && candidate.exists() && candidate.isFile) {
                candidate
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun parseRangeHeader(header: String?, totalLength: Long): Pair<Long, Long>? {
        if (header.isNullOrBlank() || totalLength <= 0L) return null
        if (!header.startsWith("bytes=")) return null
        val spec = header.removePrefix("bytes=").substringBefore(',').trim()
        val dash = spec.indexOf('-')
        if (dash < 0) return null
        val startStr = spec.substring(0, dash).trim()
        val endStr = spec.substring(dash + 1).trim()
        val start = startStr.toLongOrNull() ?: return null
        val end = (endStr.toLongOrNull() ?: (totalLength - 1L)).coerceAtMost(totalLength - 1L)
        if (start < 0L || start > end) return null
        return start to end
    }

    private fun parseQueryParams(query: String): Map<String, String> {
        if (query.isBlank()) return emptyMap()
        val map = mutableMapOf<String, String>()
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = decodeParam(pair.substring(0, eq))
                val value = decodeParam(pair.substring(eq + 1))
                map[key] = value
            }
        }
        return map
    }

    private fun readHttpLine(input: InputStream): String? {
        val sb = StringBuilder()
        var prev = -1
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (sb.isEmpty()) null else sb.toString()
            }
            if (b == '\n'.code) {
                if (prev == '\r'.code && sb.isNotEmpty()) {
                    sb.deleteCharAt(sb.length - 1)
                }
                return sb.toString()
            }
            sb.append(b.toChar())
            prev = b
        }
    }

    private fun writeSimpleResponse(output: OutputStream, code: Int, reason: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $code $reason\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun encodeParam(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun decodeParam(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (_: Exception) {
        value
    }

    private fun escapeHtml(text: String): String = buildString(text.length) {
        for (c in text) {
            when (c) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&#39;")
                else -> append(c)
            }
        }
    }

    private fun formatSize(bytes: Long): String {
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format("%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format("%.1f MB", mb)
        return String.format("%.2f GB", mb / 1024.0)
    }

    companion object {
        private const val IO_BUFFER_SIZE = 128 * 1024
    }
}
