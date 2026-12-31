package com.bztxdy.wearmusic.lyrics

import kotlin.math.abs

/**
 * 在线歌词候选排序（纯 Kotlin，可单测）。
 *
 * 关键点：手表里侧载的音频经常没有歌手标签（MediaStore 里是「未知艺术家 / 未命名艺术家」等占位值），
 * 这时只按「歌名 + 时长」匹配：歌名必须对得上，时长越接近得分越高，时长差太多的翻唱/伴奏直接淘汰。
 */
object LyricsCandidateRanker {

    data class Candidate(
        val trackName: String,
        val artistName: String,
        val durationMs: Long,
        val hasSynced: Boolean,
        val hasPlain: Boolean,
    ) {
        val hasLyrics: Boolean get() = hasSynced || hasPlain
    }

    /** 低于这个分数认为不是同一首歌，宁可不显示也不贴错词。 */
    const val MIN_SCORE = 110

    /** score() 返回该值表示歌名完全对不上（不是同一首歌）。 */
    const val NO_MATCH = -1_000_000

    private val PLACEHOLDER_ARTISTS: Set<String> = listOf(
        "未知艺术家", "未命名艺术家", "未知歌手", "未知", "未知艺人", "歌手", "艺术家",
        "unknown", "unknown artist", "unknownartist", "<unknown>", "artist",
    ).map { LyricsMatcher.normalize(it) }.toSet()

    /** 歌手是否等于「没填」：空、或 MediaStore/文件标签常见的占位名。 */
    fun isUnknownArtist(artist: String?): Boolean {
        if (artist.isNullOrBlank()) return true
        val normalized = LyricsMatcher.normalize(artist)
        return normalized.isEmpty() || normalized in PLACEHOLDER_ARTISTS
    }

    /** 给候选打分；歌名完全对不上返回 [NO_MATCH]。 */
    fun score(candidate: Candidate, title: String, artist: String, durationMs: Long): Int {
        if (!candidate.hasLyrics) return NO_MATCH
        val wantTitle = LyricsMatcher.normalize(title)
        val candTitle = LyricsMatcher.normalize(candidate.trackName)
        if (wantTitle.isEmpty() || candTitle.isEmpty()) return NO_MATCH

        val titleScore = when {
            candTitle == wantTitle -> 100
            wantTitle.length >= 2 && candTitle.contains(wantTitle) -> 55
            candTitle.length >= 2 && wantTitle.contains(candTitle) -> 50
            else -> return NO_MATCH
        }
        var total = titleScore
        val artistUnknown = isUnknownArtist(artist)

        if (!artistUnknown && !isUnknownArtist(candidate.artistName)) {
            val wantArtist = LyricsMatcher.normalize(artist)
            val candArtist = LyricsMatcher.normalize(candidate.artistName)
            total += when {
                candArtist == wantArtist -> 60
                candArtist.contains(wantArtist) || wantArtist.contains(candArtist) -> 25
                else -> -30
            }
        }

        if (durationMs > 0 && candidate.durationMs > 0) {
            val diff = abs(candidate.durationMs - durationMs)
            total += when {
                diff <= 1_500 -> 55
                diff <= 4_000 -> 35
                diff <= 10_000 -> 15
                diff <= 20_000 -> 0
                else -> if (artistUnknown) -80 else -40
            }
        } else if (artistUnknown && titleScore == 100) {
            // 没有时长就无法区分原唱和翻唱，只按歌名完全一致给机会但压低分数
            total -= 20
        }

        total += if (candidate.hasSynced) 5 else -10
        return total
    }

    /** 从候选里挑出最可信的一首，没有达到可信门槛则返回 null。 */
    fun pickBest(
        candidates: List<Candidate>,
        title: String,
        artist: String,
        durationMs: Long,
    ): Candidate? = candidates
        .map { it to score(it, title, artist, durationMs) }
        .filter { it.second >= MIN_SCORE }
        .maxByOrNull { it.second }
        ?.first
}
