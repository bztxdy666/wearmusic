package com.bztxdy.wearmusic.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.util.Size
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 负责扫描手表上的本地音频（MediaStore）以及加载专辑封面。
 */
class MusicRepository(context: Context) {

    private val appContext = context.applicationContext
    private val resolver: ContentResolver get() = appContext.contentResolver
    // 封面内存缓存放大一些：列表快速滚动时尽量命中缓存，避免反复解码缩略图造成掉帧
    private val artCache = LruCache<String, ImageBitmap>(96)

    /**
     * 查询设备上所有可播放的音乐文件，按标题排序。
     * 需要在已授予音频读取权限的前提下调用。
     */
    suspend fun loadSongs(): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND " +
            "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        resolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            sortOrder,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val displayName = cursor.getString(displayNameCol).orEmpty()
                val title = cursor.getString(titleCol)
                    ?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                    ?: displayName.substringBeforeLast('.')
                val artist = cursor.getString(artistCol)
                    ?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                    ?: "未知艺术家"
                val album = cursor.getString(albumCol)
                    ?.takeIf { it.isNotBlank() && it != MediaStore.UNKNOWN_STRING }
                    ?: "未知专辑"

                songs += Song(
                    id = id,
                    title = title.ifBlank { "未知歌曲" },
                    artist = artist,
                    album = album,
                    albumId = cursor.getLong(albumIdCol),
                    durationMs = cursor.getLong(durationCol).coerceAtLeast(0L),
                    uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI.buildUpon()
                        .appendPath(id.toString())
                        .build(),
                    fileName = displayName,
                )
            }
        }
        songs
    }

    /**
     * 加载专辑封面，失败时返回 null（界面会显示默认音符图标）。
     */
    suspend fun loadAlbumArt(albumId: Long, sizePx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        if (albumId <= 0L || sizePx <= 0) return@withContext null
        val key = "$albumId:$sizePx"
        artCache.get(key)?.let { return@withContext it }

        val bitmap = runCatching {
            val uri = AlbumArt.uriFor(albumId) ?: return@runCatching null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(resolver, uri)
            }
        }.getOrNull()

        val image = bitmap?.asImageBitmap()
        if (image != null) artCache.put(key, image)
        image
    }

    companion object {
        /** 过滤掉不足 10 秒的提示音/铃声。 */
        private const val MIN_DURATION_MS = 10_000L

        fun requiredAudioPermission(): String =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

        fun hasAudioPermission(context: Context): Boolean =
            ContextCompat.checkSelfPermission(
                context,
                requiredAudioPermission(),
            ) == PackageManager.PERMISSION_GRANTED
    }
}
