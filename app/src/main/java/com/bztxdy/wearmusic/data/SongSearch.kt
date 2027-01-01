package com.bztxdy.wearmusic.data

import com.bztxdy.wearmusic.util.PinyinInitials

/** 搜索范围：全部字段 / 只看歌名 / 只看歌手 / 只看专辑。 */
enum class SearchField(val label: String) {
    ALL("全部"),
    TITLE("歌名"),
    ARTIST("歌手"),
    ALBUM("专辑"),
}

/**
 * 本地歌曲搜索：
 * - 按歌名 / 歌手 / 专辑 / 文件名做大小写不敏感的子串匹配
 * - 支持拼音首字母：「zjl」→ 周杰伦，「qt」→ 晴天；也支持首字母子序列（「zl」→ zjl）
 * - 查询里多个词（空格分隔）时，每个词都要能匹配上（AND）
 * - 可选限定搜索范围（[SearchField]）
 */
object SongSearch {

    fun tokens(query: String): List<String> =
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun fieldsOf(
        title: String,
        artist: String,
        album: String,
        fileName: String,
        field: SearchField,
    ): List<String> = when (field) {
        SearchField.ALL -> listOf(title, artist, album, fileName)
        SearchField.TITLE -> listOf(title, fileName)
        SearchField.ARTIST -> listOf(artist)
        SearchField.ALBUM -> listOf(album)
    }

    /** 一首歌在某个搜索范围下的拼音首字母串（各字段首字母用空格隔开）。 */
    fun initialsOf(
        title: String,
        artist: String,
        album: String,
        fileName: String,
        field: SearchField = SearchField.ALL,
    ): String = fieldsOf(title, artist, album, fileName, field)
        .joinToString(" ") { PinyinInitials.of(it) }
        .trim()

    fun matches(
        title: String,
        artist: String,
        album: String,
        fileName: String,
        query: String,
        field: SearchField = SearchField.ALL,
    ): Boolean {
        val tokens = tokens(query)
        if (tokens.isEmpty()) return true
        val haystack = fieldsOf(title, artist, album, fileName, field).joinToString(" ").lowercase()
        val initials = initialsOf(title, artist, album, fileName, field)
        return tokens.all { token ->
            haystack.contains(token) ||
                (initials.isNotEmpty() && (initials.contains(token) || isAsciiSubsequence(token, initials)))
        }
    }

    fun filter(songs: List<Song>, query: String, field: SearchField = SearchField.ALL): List<Song> {
        if (tokens(query).isEmpty()) return songs
        return songs.filter { matches(it.title, it.artist, it.album, it.fileName, query, field) }
    }

    /** 纯英文/数字的缩写（如 "zl"）按顺序出现在首字母串里也算命中（忽略空格）。 */
    private fun isAsciiSubsequence(token: String, initials: String): Boolean {
        if (token.length < 2 || !token.all { it in 'a'..'z' || it in '0'..'9' }) return false
        var i = 0
        for (c in initials) {
            if (c == ' ') continue
            if (i < token.length && c == token[i]) i++
        }
        return i == token.length
    }
}
