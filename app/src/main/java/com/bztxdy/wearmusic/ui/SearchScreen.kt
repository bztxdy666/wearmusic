package com.bztxdy.wearmusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material3.Icon
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.data.SearchField
import com.bztxdy.wearmusic.data.Song
import com.bztxdy.wearmusic.data.SongSearch
import com.bztxdy.wearmusic.playback.PlayerUiState
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.components.PillButton
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.OnPrimary
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.PanelHigh
import com.bztxdy.wearmusic.ui.theme.Primary

/**
 * 搜索本地歌曲：
 * - 顶部输入框（自动弹出键盘），按歌名 / 歌手 / 专辑 / 文件名实时过滤，支持拼音首字母（zjl → 周杰伦）
 * - 搜索范围切换：全部 / 歌名 / 歌手 / 专辑
 * - 输入框为空时显示最近搜索（点一下直接搜）；点结果直接播放并进入播放页
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun SearchScreen(
    songs: List<Song>,
    playerState: PlayerUiState,
    favorites: Set<String>,
    recentSearches: List<String>,
    onAddRecentSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onBack: () -> Unit,
    onSongClick: (Song) -> Unit,
    loadAlbumArt: suspend (Long, Int) -> ImageBitmap?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var field by remember { mutableStateOf(SearchField.ALL) }
    val results = remember(songs, query, field) { SongSearch.filter(songs, query, field) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler(onBack = onBack)
    // 进入搜索页自动聚焦输入框，弹出系统键盘
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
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
            Spacer(Modifier.width(6.dp))
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(PanelHigh)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = Muted,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(5.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = "歌名 / 歌手 / 拼音",
                            style = MaterialTheme.typography.labelSmall,
                            color = Muted,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelMedium.copy(color = Color.White),
                        cursorBrush = SolidColor(Primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (query.isNotBlank()) onAddRecentSearch(query)
                            keyboard?.hide()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )
                }
                if (query.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "清空搜索词",
                        tint = Muted,
                        modifier = Modifier
                            .size(18.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button) { query = "" }
                            .padding(1.dp),
                    )
                }
            }
        }

        // 搜索范围：全部 / 歌名 / 歌手 / 专辑
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            for (f in SearchField.entries) {
                if (f != SearchField.ALL) Spacer(Modifier.width(3.dp))
                PillButton(
                    text = f.label,
                    onClick = { field = f },
                    containerColor = if (field == f) Primary else Panel,
                    contentColor = if (field == f) OnPrimary else Primary,
                    horizontalPadding = 7.dp,
                    verticalPadding = 3.dp,
                )
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(
            text = when {
                songs.isEmpty() -> "手表上还没有音乐"
                query.isBlank() -> "共 ${songs.size} 首 · 支持拼音首字母搜索"
                results.isEmpty() -> "没有匹配「${query.trim()}」的歌曲"
                else -> "找到 ${results.size} 首"
            },
            style = MaterialTheme.typography.labelSmall,
            color = Muted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
        )

        if (query.isBlank() && recentSearches.isNotEmpty()) {
            // 最近搜索：最多显示 3 个，点一下直接填入搜索
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (item in recentSearches.take(3)) {
                    if (item != recentSearches.first()) Spacer(Modifier.width(4.dp))
                    PillButton(
                        text = item,
                        onClick = {
                            query = item
                            onAddRecentSearch(item)
                        },
                        containerColor = PanelHigh,
                        contentColor = Primary,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp,
                    )
                }
            }
            Text(
                text = "清空最近搜索",
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(role = Role.Button, onClick = onClearRecentSearches)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }

        if (results.isEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                text = when {
                    songs.isEmpty() -> ""
                    query.isNotBlank() -> "换个关键词试试；支持拼音首字母，如 zjl 搜周杰伦、qt 搜晴天"
                    else -> ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = Muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(items = results, key = { it.id }) { song ->
                    SongItem(
                        song = song,
                        isCurrent = song.mediaId == playerState.currentMediaId,
                        isPlaying = playerState.isPlaying,
                        onClick = {
                            if (query.isNotBlank()) onAddRecentSearch(query)
                            keyboard?.hide()
                            onSongClick(song)
                        },
                        loadAlbumArt = loadAlbumArt,
                        isFavorite = song.mediaId in favorites,
                    )
                }
                item(key = "search-bottom-space") {
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }
}
