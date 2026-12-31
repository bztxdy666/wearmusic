package com.bztxdy.wearmusic.data

import android.content.ContentUris
import android.net.Uri

/**
 * 一首本地歌曲，数据来自 MediaStore。
 */
data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val uri: Uri,
    /** 音频文件名（如「晴天.flac」），用于匹配同名的本地歌词文件。 */
    val fileName: String = "",
) {
    /** 在播放队列中唯一标识一首歌，直接用 content Uri 字符串。 */
    val mediaId: String get() = uri.toString()
}

object AlbumArt {
    private val ALBUM_ART_BASE: Uri = Uri.parse("content://media/external/audio/albumart")

    /** 系统媒体库的专辑封面 Uri，可用于 MediaMetadata.artworkUri。 */
    fun uriFor(albumId: Long): Uri? =
        if (albumId > 0L) ContentUris.withAppendedId(ALBUM_ART_BASE, albumId) else null
}
