package com.ymanager.app.data.network

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors

/**
 * Native Android HTTP server using standard java.net.ServerSocket.
 * 100% compatible with Android Runtime (ART) from Android 8 to Android 17+.
 * Completely eliminates NoClassDefFoundError from desktop OpenJDK packages.
 */
class WebShareServer(private val context: Context) {

    private var serverSocket: ServerSocket? = null
    private val executor = Executors.newFixedThreadPool(4)
    var isRunning: Boolean = false
        private set

    val port: Int = 8080

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (!addr.isLoopbackAddress && addr.hostAddress?.indexOf(':') == -1) {
                        return addr.hostAddress ?: "127.0.0.1"
                    }
                }
            }
        } catch (_: Exception) {}
        return "127.0.0.1"
    }

    suspend fun startServer(): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (isRunning) return@withContext Result.success("http://${getLocalIpAddress()}:$port")

            val sSocket = ServerSocket(port)
            serverSocket = sSocket
            isRunning = true

            executor.execute {
                while (isRunning && !sSocket.isClosed) {
                    try {
                        val client = sSocket.accept()
                        executor.execute { handleClient(client) }
                    } catch (_: Exception) {
                        break
                    }
                }
            }

            val ip = getLocalIpAddress()
            Result.success("http://$ip:$port")
        } catch (e: Exception) {
            isRunning = false
            Result.failure(e)
        }
    }

    fun stopServer() {
        isRunning = false
        try {
            serverSocket?.close()
        } catch (_: Exception) {}
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.use { client ->
                val reader = BufferedReader(InputStreamReader(client.getInputStream()))
                val requestLine = reader.readLine() ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return

                val method = parts[0]
                val pathAndQuery = parts[1]
                val path = pathAndQuery.substringBefore('?')
                val query = pathAndQuery.substringAfter('?', "")

                val output = client.getOutputStream()

                when {
                    path == "/" || path == "/index.html" -> serveHtmlPage(output)
                    path == "/download" -> {
                        val filePath = URLDecoder.decode(query.removePrefix("path="), "UTF-8")
                        serveDownload(filePath, output)
                    }
                    path == "/upload" && method == "POST" -> {
                        // Skip headers
                        var line: String?
                        var contentLength = 0
                        while (reader.readLine().also { line = it } != null) {
                            if (line.isNullOrEmpty()) break
                            if (line!!.startsWith("Content-Length:", ignoreCase = true)) {
                                contentLength = line!!.substringAfter(':').trim().toIntOrNull() ?: 0
                            }
                        }
                        serveUpload(client.getInputStream(), contentLength, output)
                    }
                    else -> {
                        val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n"
                        output.write(notFound.toByteArray())
                    }
                }
            }
        } catch (_: Exception) {}
    }

    private fun serveHtmlPage(output: OutputStream) {
        val root = Environment.getExternalStorageDirectory()
        val files = root.listFiles() ?: emptyArray()

        val rowsHtml = StringBuilder()
        files.sortedByDescending { it.isDirectory }.forEach { f ->
            val sizeStr = if (f.isDirectory) "Folder" else "%.1f MB".format(f.length() / (1024.0 * 1024.0))
            rowsHtml.append(
                """
                <tr>
                    <td>${if (f.isDirectory) "📁" else "📄"} ${f.name}</td>
                    <td>$sizeStr</td>
                    <td>${if (!f.isDirectory) "<a class='btn' href='/download?path=${f.absolutePath}'>Download</a>" else ""}</td>
                </tr>
                """.trimIndent()
            )
        }

        val html = """
            <!DOCTYPE html>
            <html>
            <head>
                <meta charset="utf-8">
                <title>YManager - Wireless PC Share</title>
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <style>
                    body {
                        background: #090D16;
                        color: #F8FAFC;
                        font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
                        margin: 0;
                        padding: 32px;
                        display: flex;
                        justify-content: center;
                    }
                    .container {
                        max-width: 860px;
                        width: 100%;
                        background: rgba(255, 255, 255, 0.05);
                        border: 1px solid rgba(255, 255, 255, 0.15);
                        border-radius: 24px;
                        padding: 32px;
                    }
                    h1 { color: #818CF8; margin-top: 0; }
                    table { width: 100%; border-collapse: collapse; margin-top: 24px; }
                    th, td { text-align: left; padding: 12px; border-bottom: 1px solid rgba(255,255,255,0.08); }
                    th { color: #94A3B8; font-size: 13px; text-transform: uppercase; }
                    .btn {
                        background: rgba(129, 140, 248, 0.2);
                        color: #818CF8;
                        border: 1px solid #818CF8;
                        padding: 6px 12px;
                        border-radius: 8px;
                        text-decoration: none;
                        font-weight: bold;
                        font-size: 12px;
                    }
                    .btn:hover { background: #818CF8; color: #090D16; }
                    .upload-box {
                        margin-top: 24px;
                        padding: 20px;
                        border: 2px dashed rgba(129, 140, 248, 0.4);
                        border-radius: 16px;
                        text-align: center;
                    }
                </style>
            </head>
            <body>
                <div class="container">
                    <h1>📱 YManager PC Web Share</h1>
                    <p style="color:#94A3B8;">Wirelessly access and transfer files between your PC and Android phone with zero cables.</p>
                    <table>
                        <thead>
                            <tr><th>File Name</th><th>Size</th><th>Action</th></tr>
                        </thead>
                        <tbody>
                            $rowsHtml
                        </tbody>
                    </table>
                </div>
            </body>
            </html>
        """.trimIndent()

        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=UTF-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(header.toByteArray())
        output.write(bytes)
        output.flush()
    }

    private fun serveDownload(filePath: String, output: OutputStream) {
        val file = File(filePath)
        if (file.exists() && file.isFile) {
            val header = "HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Disposition: attachment; filename=\"${file.name}\"\r\nContent-Length: ${file.length()}\r\nConnection: close\r\n\r\n"
            output.write(header.toByteArray())
            FileInputStream(file).use { fis ->
                val buffer = ByteArray(64 * 1024)
                var bytesRead: Int
                while (fis.read(buffer).also { bytesRead = it } != -1) {
                    output.write(buffer, 0, bytesRead)
                }
            }
            output.flush()
        } else {
            val response = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n"
            output.write(response.toByteArray())
            output.flush()
        }
    }

    private fun serveUpload(input: java.io.InputStream, contentLength: Int, output: OutputStream) {
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        if (!downloadDir.exists()) downloadDir.mkdirs()

        val dest = File(downloadDir, "uploaded_${System.currentTimeMillis()}.bin")
        FileOutputStream(dest).use { fos ->
            val buffer = ByteArray(32 * 1024)
            var remaining = contentLength
            while (remaining > 0) {
                val read = input.read(buffer, 0, minOf(buffer.size, remaining))
                if (read == -1) break
                fos.write(buffer, 0, read)
                remaining -= read
            }
        }

        val html = "HTTP/1.1 200 OK\r\nContent-Type: text/html\r\nConnection: close\r\n\r\n<h3>Uploaded successfully! <a href='/'>Back</a></h3>"
        output.write(html.toByteArray())
        output.flush()
    }
}
