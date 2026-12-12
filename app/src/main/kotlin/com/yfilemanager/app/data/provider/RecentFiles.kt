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
    root: Path,
    limit: Int,
    includeHidden: Boolean,
    indexedDates: Map<String, Long>,
    onVisit: () -> Unit
): List<FileItem> {
    if (limit <= 0) return emptyList()
    val latest = PriorityQueue(limit, recentFilesOrder.reversed())

    try {
        Files.walkFileTree(root, object : SimpleFileVisitor<Path>() {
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
                    val added = indexedDates[path] ?: attrs.creationTime().toMillis().takeIf { it > 0L } ?: modified
                    val oldest = latest.peek()
                    if (oldest == null || latest.size < limit || added > oldest.dateAdded ||
                        (added == oldest.dateAdded && path < oldest.path)
                    ) {
                        if (latest.size == limit) latest.poll()
                        latest.add(
                            FileItem(
                                id = path,
                                name = file.fileName.toString(),
                                path = path,
                                size = attrs.size(),
                                lastModified = modified,
                                dateAdded = added
                            )
                        )
                    }
                }
                return FileVisitResult.CONTINUE
            }

            override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                onVisit()
                return FileVisitResult.CONTINUE
            }

            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult =
                FileVisitResult.CONTINUE
        })
    } catch (_: IOException) {
        // Keep the results from readable directories.
    } catch (_: SecurityException) {
        // Android can restrict access to parts of shared storage.
    }
    return latest.sortedWith(recentFilesOrder)
}

private fun isRecentPath(root: Path, path: Path, includeHidden: Boolean): Boolean {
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
