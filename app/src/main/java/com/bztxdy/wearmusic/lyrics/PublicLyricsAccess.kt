package com.bztxdy.wearmusic.lyrics

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/**
 * 与音频同目录的 .lrc（如 /storage/emulated/0/Music/歌名.lrc）属于共享存储里的非媒体文件，
 * Android 11+ 只有拿到「所有文件访问权限」才能直接读取。用户在歌词页点按钮去系统设置里开启，
 * 或电脑执行：adb shell appops set com.bztxdy.wearmusic MANAGE_EXTERNAL_STORAGE allow
 */
object PublicLyricsAccess {

    fun hasAccess(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()

    /** 打开系统「所有文件访问权限」页面；返回是否成功打开（手表的系统设置可能没有这个页面）。 */
    fun openSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        val pkgUri = Uri.parse("package:${context.packageName}")
        val intents = listOf(
            Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
        )
        for (intent in intents) {
            try {
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }
}
