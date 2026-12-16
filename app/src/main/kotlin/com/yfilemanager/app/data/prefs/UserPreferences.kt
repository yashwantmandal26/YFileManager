package com.yfilemanager.app.data.prefs

import android.content.Context
import com.yfilemanager.app.core.designsystem.GlassThemeMode
import com.yfilemanager.app.core.model.SortDirection
import com.yfilemanager.app.core.model.SortField
import com.yfilemanager.app.core.model.SortOption

class UserPreferences(context: Context) {

    private val prefs = context.getSharedPreferences("yfilemanager_prefs", Context.MODE_PRIVATE)

    fun getThemeMode(): GlassThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, GlassThemeMode.DARK_GLASS.name)
        return runCatching { GlassThemeMode.valueOf(raw ?: "") }.getOrDefault(GlassThemeMode.DARK_GLASS)
    }

    fun setThemeMode(mode: GlassThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun isGridView(): Boolean = prefs.getBoolean(KEY_GRID_VIEW, false)

    fun setGridView(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GRID_VIEW, enabled).apply()
    }

    fun showHiddenFiles(): Boolean = prefs.getBoolean(KEY_SHOW_HIDDEN, false)

    fun setShowHiddenFiles(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, enabled).apply()
    }

    fun getSortOption(): SortOption {
        val fieldName = prefs.getString(KEY_SORT_FIELD, SortField.NAME.name)
        val dirName = prefs.getString(KEY_SORT_DIRECTION, SortDirection.ASCENDING.name)
        val foldersFirst = prefs.getBoolean(KEY_SORT_FOLDERS_FIRST, true)

        val field = runCatching { SortField.valueOf(fieldName ?: "") }.getOrDefault(SortField.NAME)
        val dir = runCatching { SortDirection.valueOf(dirName ?: "") }.getOrDefault(SortDirection.ASCENDING)
        return SortOption(field = field, direction = dir, foldersFirst = foldersFirst)
    }

    fun setSortOption(option: SortOption) {
        prefs.edit()
            .putString(KEY_SORT_FIELD, option.field.name)
            .putString(KEY_SORT_DIRECTION, option.direction.name)
            .putBoolean(KEY_SORT_FOLDERS_FIRST, option.foldersFirst)
            .apply()
    }

    internal fun getDefaultFileOpener(type: String): String? =
        prefs.getString(KEY_DEFAULT_FILE_OPENER_PREFIX + type, null)

    internal fun setDefaultFileOpener(type: String, opener: String) {
        prefs.edit().putString(KEY_DEFAULT_FILE_OPENER_PREFIX + type, opener).apply()
    }

    internal fun getLegacyFileOpener(path: String): String? =
        prefs.getString(KEY_FILE_OPENER_PREFIX + path, null)

    internal fun legacyFileOpeners(): Sequence<Pair<String, String>> =
        prefs.all.asSequence().mapNotNull { (key, value) ->
            if (key.startsWith(KEY_FILE_OPENER_PREFIX) && value is String) {
                key.removePrefix(KEY_FILE_OPENER_PREFIX) to value
            } else null
        }

    fun moveFileOpeners(oldPath: String, newPath: String, isDirectory: Boolean) {
        if (oldPath == newPath) return
        synchronized(prefs) {
            val oldKey = KEY_FILE_OPENER_PREFIX + oldPath
            val newKey = KEY_FILE_OPENER_PREFIX + newPath
            if (isDirectory) {
                val editor = prefs.edit()
                prefs.all.forEach { (key, value) ->
                    if (key.startsWith("$oldKey/") && value is String) {
                        editor.remove(key).putString(newKey + key.removePrefix(oldKey), value)
                    }
                }
                editor.apply()
            } else {
                prefs.edit().remove(oldKey).putString(newKey, prefs.getString(oldKey, null)).apply()
            }
        }
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_GRID_VIEW = "grid_view"
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val KEY_SORT_FIELD = "sort_field"
        private const val KEY_SORT_DIRECTION = "sort_direction"
        private const val KEY_SORT_FOLDERS_FIRST = "sort_folders_first"
        private const val KEY_FILE_OPENER_PREFIX = "file_opener:"
        private const val KEY_DEFAULT_FILE_OPENER_PREFIX = "default_file_opener:"
    }
}
