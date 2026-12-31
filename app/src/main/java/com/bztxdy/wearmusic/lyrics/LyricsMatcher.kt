package com.bztxdy.wearmusic.lyrics

/**
 * 把歌词文件名和歌曲信息做归一化匹配，自动识别哪一份歌词属于当前歌曲。
 *
 * 匹配优先级：同音频文件名 > 「歌手 - 歌名」> 歌名 > 文件名包含歌名 > 歌词文件名包含于音频名。
 */
object LyricsMatcher {

    private val PUNCTUATION = Regex("""[\s\-_.·•()（）\[\]【】「」『』《》<>"'“”‘’,，、!！?？:：;；&+]+""")
    private const val UNKNOWN_ARTIST = "未知艺术家"

    fun normalize(text: String): String {
        val withoutExt = text.substringBeforeLast('.', text)
        return PUNCTUATION.replace(withoutExt.lowercase(), "")
    }

    /**
     * 给一个候选歌词文件名打分，0 表示不匹配，分数越高越可信。
     */
    fun score(candidate: String, title: String, artist: String, fileName: String): Int {
        val cand = normalize(candidate)
        if (cand.isEmpty()) return 0
        val normTitle = normalize(title)
        val normArtist = if (artist == UNKNOWN_ARTIST) "" else normalize(artist)
        val normFile = normalize(fileName)

        if (normFile.isNotEmpty() && cand == normFile) return 120
        if (normTitle.isNotEmpty() && normArtist.isNotEmpty() &&
            (cand == normArtist + normTitle || cand == normTitle + normArtist)
        ) {
            return 110
        }
        if (normTitle.isNotEmpty() && cand == normTitle) return 100
        if (normTitle.isNotEmpty() && cand.contains(normTitle)) {
            return if (normArtist.isNotEmpty() && cand.contains(normArtist)) 85 else 70
        }
        if (normFile.isNotEmpty() && cand.length >= 2 && normFile.contains(cand)) return 50
        return 0
    }

    /** 从候选文件名中选出最匹配当前歌曲的一个，没有则返回 null。 */
    fun pickBest(fileNames: List<String>, title: String, artist: String, fileName: String): String? =
        fileNames
            .map { it to score(it, title, artist, fileName) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?.first
}
