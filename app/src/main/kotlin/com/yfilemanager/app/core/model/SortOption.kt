package com.yfilemanager.app.core.model

import androidx.compose.runtime.Immutable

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

@Immutable
data class SortOption(
    val field: SortField = SortField.NAME,
    val direction: SortDirection = SortDirection.ASCENDING,
    val foldersFirst: Boolean = true
) {
    fun sort(items: List<FileItem>, useDateAdded: Boolean = false): List<FileItem> {
        if (items.size <= 1) return items
        val comparator = Comparator<FileItem> { a, b ->
            if (foldersFirst && a.isDirectory != b.isDirectory) {
                return@Comparator if (a.isDirectory) -1 else 1
            }

            val primary = when (field) {
                SortField.NAME -> compareNatural(a.name, b.name)
                SortField.DATE -> if (useDateAdded) {
                    a.dateAdded.compareTo(b.dateAdded)
                } else {
                    a.lastModified.compareTo(b.lastModified)
                }
                SortField.SIZE -> a.size.compareTo(b.size)
                SortField.TYPE -> {
                    val extCmp = a.extension.compareTo(b.extension, ignoreCase = true)
                    if (extCmp != 0) extCmp else compareNatural(a.name, b.name)
                }
            }

            val directed = if (direction == SortDirection.ASCENDING) primary else -primary
            if (directed != 0) directed else compareNatural(a.name, b.name)
        }

        return items.sortedWith(comparator)
    }

    companion object {
        /**
         * Natural alphanumeric comparison (e.g., "photo_2.jpg" < "photo_10.jpg")
         * without regex or list allocations for fast sorting of large directories.
         */
        fun compareNatural(a: String, b: String): Int {
            var ia = 0
            var ib = 0
            val la = a.length
            val lb = b.length

            while (ia < la && ib < lb) {
                val ca = a[ia]
                val cb = b[ib]

                if (ca.isDigit() && cb.isDigit()) {
                    var za = ia
                    while (za < la && a[za] == '0') za++
                    var zb = ib
                    while (zb < lb && b[zb] == '0') zb++

                    var ea = za
                    while (ea < la && a[ea].isDigit()) ea++
                    var eb = zb
                    while (eb < lb && b[eb].isDigit()) eb++

                    val lenA = ea - za
                    val lenB = eb - zb
                    if (lenA != lenB) return lenA.compareTo(lenB)

                    for (k in 0 until lenA) {
                        val diff = a[za + k].compareTo(b[zb + k])
                        if (diff != 0) return diff
                    }

                    // Equal numeric values: prefer fewer leading zeros
                    val zeroDiff = (za - ia).compareTo(zb - ib)
                    if (zeroDiff != 0) return zeroDiff

                    ia = ea
                    ib = eb
                } else {
                    val lca = ca.lowercaseChar()
                    val lcb = cb.lowercaseChar()
                    if (lca != lcb) return lca.compareTo(lcb)
                    ia++
                    ib++
                }
            }

            return (la - ia).compareTo(lb - ib)
        }
    }
}
