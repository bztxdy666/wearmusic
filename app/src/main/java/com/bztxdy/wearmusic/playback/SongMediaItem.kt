package com.bztxdy.wearmusic.playback

import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.bztxdy.wearmusic.data.AlbumArt
import com.bztxdy.wearmusic.data.Song

/** 把 [Song] 转成 Media3 的 MediaItem，带上通知栏/系统媒体面板所需的元数据。 */
fun Song.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putLong(EXTRA_DURATION_MS, durationMs)
        putLong(EXTRA_ALBUM_ID, albumId)
    }
    return MediaItem.Builder()
        .setMediaId(mediaId)
        .setUri(uri)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album)
                .setArtworkUri(AlbumArt.uriFor(albumId))
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setExtras(extras)
                .build(),
        )
        .build()
}
