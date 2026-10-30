package com.ymanager.app.core.model

enum class SortField {
    NAME,
    DATE,
    SIZE,
    TYPE
}

enum class SortDirection {
    ASCENDING,
    DESCENDING
}

data class SortOption(
    val field: SortField = SortField.NAME,
    val direction: SortDirection = SortDirection.ASCENDING,
    val foldersFirst: Boolean = true
) {
    fun sort(items: List<FileItem>): List<FileItem> {
        val comparator = Comparator<FileItem> { a, b ->
            if (foldersFirst && a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }

            val comparison = when (field) {
                SortField.NAME -> a.name.compareTo(b.name, ignoreCase = true)
                SortField.DATE -> a.lastModified.compareTo(b.lastModified)
                SortField.SIZE -> a.size.compareTo(b.size)
                SortField.TYPE -> a.extension.compareTo(b.extension, ignoreCase = true)
            }

            if (direction == SortDirection.ASCENDING) comparison else -comparison
        }

        return items.sortedWith(comparator)
    }
}
