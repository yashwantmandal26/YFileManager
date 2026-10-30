package com.ymanager.app.data.network

import android.content.Context
import android.net.wifi.WifiManager
import android.os.Environment
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpHandler
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.util.concurrent.Executors

class WebShareServer(private val context: Context) {

    private var server: HttpServer? = null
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

            val ip = getLocalIpAddress()
            server = HttpServer.create(InetSocketAddress(port), 0).apply {
                executor = Executors.newFixedThreadPool(4)

                // Root UI handler
                createContext("/", RootHandler())
                // Download handler
                createContext("/download", DownloadHandler())
                // Upload handler
                createContext("/upload", UploadHandler())

                start()
            }
            isRunning = true
            Result.success("http://$ip:$port")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun stopServer() {
        server?.stop(0)
        server = null
        isRunning = false
    }

    private class RootHandler : HttpHandler {
        override fun handle(exchange: HttpExchange) {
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
                            backdrop-filter: blur(20px);
                            border: 1px solid rgba(255, 255, 255, 0.15);
                            border-radius: 24px;
                            padding: 32px;
                            box-shadow: 0 20px 40px rgba(0,0,0,0.5);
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
                        
                        <div class="upload-box">
                            <h3>Upload file to Phone Downloads</h3>
                            <form action="/upload" method="post" enctype="multipart/form-data">
                                <input type="file" name="file" required style="color:#94A3B8;">
                                <input type="submit" value="Upload to Phone" class="btn">
                            </form>
                        </div>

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
            exchange.responseHeaders.set("Content-Type", "text/html; charset=UTF-8")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
    }

    private class DownloadHandler : HttpHandler {
        override fun handle(exchange: HttpExchange) {
            val query = exchange.requestURI.query ?: ""
            val path = query.removePrefix("path=")
            val file = File(path)
            if (file.exists() && file.isFile) {
                exchange.responseHeaders.set("Content-Type", "application/octet-stream")
                exchange.responseHeaders.set("Content-Disposition", "attachment; filename=\"${file.name}\"")
                exchange.sendResponseHeaders(200, file.length())
                FileInputStream(file).use { input ->
                    exchange.responseBody.use { output ->
                        input.copyTo(output)
                    }
                }
            } else {
                val notFound = "File not found".toByteArray()
                exchange.sendResponseHeaders(404, notFound.size.toLong())
                exchange.responseBody.use { it.write(notFound) }
            }
        }
    }

    private class UploadHandler : HttpHandler {
        override fun handle(exchange: HttpExchange) {
            val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadDir.exists()) downloadDir.mkdirs()

            val dest = File(downloadDir, "uploaded_file_${System.currentTimeMillis()}.bin")
            FileOutputStream(dest).use { fos ->
                exchange.requestBody.use { it.copyTo(fos) }
            }

            val response = "Uploaded successfully to phone Downloads folder! <a href='/'>Go Back</a>".toByteArray()
            exchange.responseHeaders.set("Content-Type", "text/html; charset=UTF-8")
            exchange.sendResponseHeaders(200, response.size.toLong())
            exchange.responseBody.use { it.write(response) }
        }
    }
}
