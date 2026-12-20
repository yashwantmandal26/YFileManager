package com.yfilemanager.app.data.provider

import com.yfilemanager.app.core.model.FileItem
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.PriorityQueue

private val recentFilesOrder = compareByDescending<FileItem> { it.dateAdded }.thenBy { it.path }

internal fun scanRecentFiles(
    roots: List<Path>,
    limit: Int?,
    includeHidden: Boolean,
    indexedDates: Map<String, Long>,
    statusChangeTime: (Path) -> Long = { 0L },
    onVisit: () -> Unit
): List<FileItem> {
    if (limit != null && limit <= 0) return emptyList()
    val latest = limit?.let { PriorityQueue(minOf(it, 64), recentFilesOrder.reversed()) }
    val allFiles = mutableListOf<FileItem>()

    for (root in roots.distinct()) {
        onVisit()
        val visitor = object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(dir: Path, attrs: BasicFileAttributes): FileVisitResult {
                onVisit()
                return if (dir == root || isRecentPath(root, dir, includeHidden)) {
                    FileVisitResult.CONTINUE
                } else {
                    FileVisitResult.SKIP_SUBTREE
                }
            }

            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                onVisit()
                if (attrs.isRegularFile && isRecentPath(root, file, includeHidden)) {
                    val path = file.toString()
                    val modified = attrs.lastModifiedTime().toMillis()
                    val creation = attrs.creationTime().toMillis()
                    // Android may return mtime as creationTime. A copy can preserve mtime
                    // while its filesystem status change time reflects the copy.
                    val added = indexedDates[path] ?: if (creation > 0L && creation != modified) {
                        creation
                    } else {
                        maxOf(modified, statusChangeTime(file))
                    }
                    if (latest != null && latest.size == limit) {
                        val oldest = latest.element()
                        if (added < oldest.dateAdded || (added == oldest.dateAdded && path >= oldest.path)) {
                            return FileVisitResult.CONTINUE
                        }
                        latest.poll()
                    }
                    val item = FileItem(
                        id = path,
                        name = file.fileName.toString(),
                        path = path,
                        size = attrs.size(),
                        lastModified = modified,
                        dateAdded = added
                    )
                    if (latest != null) latest.add(item) else allFiles.add(item)
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                onVisit()
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult =
                FileVisitResult.CONTINUE
        }
        try {
            Files.walkFileTree(root, visitor)
        } catch (_: IOException) {
            // A volume may be removed during the scan.
        } catch (_: SecurityException) {
            // Android can restrict access to parts of shared storage.
        }
    }
    onVisit()
    return latest?.sortedWith(recentFilesOrder) ?: allFiles.apply { sortWith(recentFilesOrder) }
}

internal fun isRecentPath(root: Path, path: Path, includeHidden: Boolean): Boolean {
    if (path == root || !path.startsWith(root)) return false
    val relative = root.relativize(path)
    val topLevel = relative.getName(0).toString()
    if (topLevel == RECYCLE_BIN_DIRECTORY) return false
    if (topLevel == "Android" && relative.nameCount >= 2) {
        val subdirectory = relative.getName(1).toString()
        if (subdirectory == "data" || subdirectory == "obb") return false
    }

    val name = path.fileName.toString()
    if (name.startsWith(".trashed-") || name.startsWith(".pending-")) return false

    return includeHidden || relative.none { it.toString().startsWith('.') }
}
