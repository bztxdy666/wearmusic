package com.bztxdy.wearmusic.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.lyrics.PublicLyricsAccess
import com.bztxdy.wearmusic.transfer.TransferState
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.components.PillButton
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnPrimary
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.PanelHigh
import com.bztxdy.wearmusic.ui.theme.Primary

/**
 * 无线传歌：手表上开一个局域网网页上传服务，手机浏览器打开手表显示的地址即可上传歌曲/歌词。
 * 保存到共享存储 /sdcard/Music/ 需要「所有文件访问权限」（与读取音乐文件夹歌词同一权限）。
 */
@Composable
fun TransferScreen(
    state: TransferState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onRestart: () -> Unit,
) {
    val context = LocalContext.current
    val listState = rememberScalingLazyListState()
    var hasAccess by remember { mutableStateOf(PublicLyricsAccess.hasAccess(context)) }

    BackHandler(onBack = onBack)

    // 从系统设置授权返回后自动重新检查并启动服务
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccess = PublicLyricsAccess.hasAccess(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(hasAccess) {
        if (hasAccess) onStart() else onStop()
    }
    DisposableEffect(Unit) {
        onDispose { onStop() }
    }

    val requestAccess: () -> Unit = {
        val opened = PublicLyricsAccess.openSettings(context)
        if (!opened) {
            Toast.makeText(
                context,
                "请用电脑执行 adb shell appops set com.bztxdy.wearmusic MANAGE_EXTERNAL_STORAGE allow",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "返回歌曲列表",
                        onClick = onBack,
                        size = 30.dp,
                        containerColor = Panel,
                        contentColor = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "无线传歌",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                        Text(
                            text = "手机浏览器传歌到手表",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (!hasAccess) {
                item(key = "need-access") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Wifi,
                            contentDescription = null,
                            tint = Primary,
                            modifier = Modifier.size(26.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "传歌前需要开启「所有文件访问权限」，才能把歌曲存进手表的 Music 文件夹。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        PillButton(
                            text = "授权所有文件访问权限",
                            onClick = requestAccess,
                            containerColor = Primary,
                            contentColor = OnPrimary,
                        )
                    }
                }
            } else if (!state.running) {
                item(key = "starting") {
                    Text(
                        text = state.lastMessage ?: "正在启动传歌服务…",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp),
                    )
                }
            } else if (state.addresses.isEmpty()) {
                item(key = "no-wifi") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        Text(
                            text = "手表还没有连上 Wi-Fi。请先在手表设置里连接和手机相同的 Wi-Fi 网络，然后点下面重试。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Muted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        PillButton(
                            text = "重试",
                            onClick = onRestart,
                            containerColor = PanelHigh,
                            contentColor = Primary,
                        )
                    }
                }
            } else {
                item(key = "addresses") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp),
                    ) {
                        Text(
                            text = "手机浏览器打开（和手表同一个 Wi-Fi）",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        for (ip in state.addresses) {
                            Text(
                                text = "http://$ip:${state.port}",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = Primary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                }
                item(key = "tips") {
                    Text(
                        text = "① 手机和手表连同一个 Wi-Fi\n② 手机浏览器输入上面地址\n③ 选择歌曲或同名 .lrc 歌词上传",
                        style = MaterialTheme.typography.labelSmall,
                        color = Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
                if (state.savedFiles.isNotEmpty()) {
                    item(key = "saved") {
                        Text(
                            text = "已接收 ${state.savedFiles.size} 个文件\n${state.savedFiles.takeLast(3).joinToString("\n")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Primary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp),
                        )
                    }
                }
                item(key = "restart") {
                    PillButton(
                        text = "刷新地址",
                        onClick = onRestart,
                        containerColor = Panel,
                        contentColor = Primary,
                    )
                }
            }
        }
    }
}
