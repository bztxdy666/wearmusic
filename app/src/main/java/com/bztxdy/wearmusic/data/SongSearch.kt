package com.bztxdy.wearmusic.data

/**
 * 本地歌曲搜索：按歌名 / 歌手 / 专辑 / 文件名做大小写不敏感的子串匹配。
 * 查询里有多个词（空格分隔）时，每个词都要能匹配上（相当于 AND）。
 */
object SongSearch {

    fun tokens(query: String): List<String> =
        query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** 单首歌是否命中查询。空查询一律命中。 */
    fun matches(title: String, artist: String, album: String, fileName: String, query: String): Boolean {
        val tokens = tokens(query)
        if (tokens.isEmpty()) return true
        val haystack = buildString {
            append(title).append(' ')
            append(artist).append(' ')
            append(album).append(' ')
            append(fileName)
        }.lowercase()
        return tokens.all { haystack.contains(it) }
    }

    fun filter(songs: List<Song>, query: String): List<Song> {
        if (tokens(query).isEmpty()) return songs
        return songs.filter { matches(it.title, it.artist, it.album, it.fileName, query) }
    }
}
