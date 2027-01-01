package com.bztxdy.wearmusic.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/**
 * 本地音乐库的个性化数据（SharedPreferences 持久化）：
 * - 收藏（歌曲 mediaId 集合）
 * - 从列表移除（隐藏的歌曲 mediaId 集合，可一键恢复）
 * - 最近搜索记录（最多 8 条）
 */
class LibraryStore private constructor(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _favorites = MutableStateFlow(readSet(KEY_FAVORITES))
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    private val _hidden = MutableStateFlow(readSet(KEY_HIDDEN))
    val hidden: StateFlow<Set<String>> = _hidden.asStateFlow()

    private val _recentSearches = MutableStateFlow(readRecent())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    fun toggleFavorite(mediaId: String): Boolean = synchronized(this) {
        val next = _favorites.value.toMutableSet()
        val added = if (next.contains(mediaId)) {
            next.remove(mediaId)
            false
        } else {
            next.add(mediaId)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITES, next).apply()
        _favorites.value = next
        added
    }

    /** 把一首歌从歌曲列表里移除（只是隐藏，不删除音频文件；底部可一键恢复）。 */
    fun hideSong(mediaId: String) = synchronized(this) {
        val next = _hidden.value + mediaId
        prefs.edit().putStringSet(KEY_HIDDEN, next).apply()
        _hidden.value = next
    }

    fun restoreHidden() = synchronized(this) {
        prefs.edit().remove(KEY_HIDDEN).apply()
        _hidden.value = emptySet()
    }

    fun addRecentSearch(query: String) = synchronized(this) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val next = (listOf(trimmed) + _recentSearches.value.filterNot { it == trimmed }).take(MAX_RECENT_SEARCHES)
        saveRecent(next)
    }

    fun clearRecentSearches() = synchronized(this) {
        saveRecent(emptyList())
    }

    private fun saveRecent(list: List<String>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        prefs.edit().putString(KEY_RECENT_SEARCHES, array.toString()).apply()
        _recentSearches.value = list
    }

    private fun readSet(key: String): Set<String> =
        prefs.getStringSet(key, null)?.toSet() ?: emptySet()

    private fun readRecent(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { i -> array.optString(i).takeIf { it.isNotBlank() } }
        }.getOrDefault(emptyList())
    }

    companion object {
        @Volatile private var instance: LibraryStore? = null

        fun get(context: Context): LibraryStore =
            instance ?: synchronized(this) {
                instance ?: LibraryStore(context.applicationContext).also { instance = it }
            }

        private const val PREFS_NAME = "library"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_HIDDEN = "hidden"
        private const val KEY_RECENT_SEARCHES = "recent_searches"
        private const val MAX_RECENT_SEARCHES = 8
    }
}
