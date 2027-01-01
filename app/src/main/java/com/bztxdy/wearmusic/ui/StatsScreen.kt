package com.bztxdy.wearmusic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import com.bztxdy.wearmusic.stats.ListenStats
import com.bztxdy.wearmusic.stats.SongListenStat
import com.bztxdy.wearmusic.stats.StatsMath
import com.bztxdy.wearmusic.ui.components.CircleIconButton
import com.bztxdy.wearmusic.ui.theme.Muted
import com.bztxdy.wearmusic.ui.theme.Panel
import com.bztxdy.wearmusic.ui.theme.Primary
import java.time.LocalDate

/**
 * 听歌统计页：今日 / 本周日均 / 近 7 天日均 / 最近 7 天每天时长 / 每首歌听的次数。
 */
@Composable
fun StatsScreen(
    stats: ListenStats,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val listState = rememberScalingLazyListState()
    val today = remember { LocalDate.now() }
    val daily = stats.dailyMs
    val songsSorted = remember(stats.songs) {
        stats.songs
            .filter { it.playCount > 0 }
            .sortedWith(compareByDescending<SongListenStat> { it.playCount }.thenByDescending { it.listenMs })
    }

    ScreenScaffold(scrollState = listState) { contentPadding ->
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircleIconButton(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "返回",
                        onClick = onBack,
                        size = 30.dp,
                        containerColor = Panel,
                        contentColor = androidx.compose.ui.graphics.Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "听歌统计",
                        style = MaterialTheme.typography.titleSmall,
                        color = androidx.compose.ui.graphics.Color.White,
                    )
                }
            }

            item(key = "today") {
                StatRow("今日收听", StatsMath.formatListenDuration(StatsMath.todayMs(daily, today)))
            }
            item(key = "week-avg") {
                StatRow("本周日均", StatsMath.formatListenDuration(StatsMath.weekDailyAverageMs(daily, today)))
            }
            item(key = "week-total") {
                StatRow("本周总时长", StatsMath.formatListenDuration(StatsMath.weekTotalMs(daily, today)))
            }
            item(key = "recent7-avg") {
                StatRow("近7天日均", StatsMath.formatListenDuration(StatsMath.recent7AverageMs(daily, today)))
            }

            item(key = "daily-title") {
                SectionTitle("最近 7 天每天时长")
            }
            item(key = "daily-list") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (i in 6 downTo 0) {
                        val d = today.minusDays(i.toLong())
                        val ms = daily[StatsMath.dateKey(d)] ?: 0L
                        val label = "${d.monthValue}-${d.dayOfMonth} ${weekdayName(d)}"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Muted,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (ms > 0L) StatsMath.formatListenDuration(ms) else "—",
                                style = MaterialTheme.typography.labelSmall,
                                color = androidx.compose.ui.graphics.Color.White,
                            )
                        }
                    }
                }
            }

            item(key = "songs-title") {
                SectionTitle("每首歌听的次数")
            }
            if (songsSorted.isEmpty()) {
                item(key = "songs-empty") {
                    Text(
                        text = "还没有听歌记录",
                        style = MaterialTheme.typography.bodySmall,
                        color = Muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 6.dp),
                    )
                }
            } else {
                items(
                    count = songsSorted.size,
                    key = { "song-stat-${songsSorted[it].mediaId}" },
                ) { index ->
                    val s = songsSorted[index]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = s.title.ifBlank { "未知歌曲" },
                                style = MaterialTheme.typography.bodySmall,
                                color = androidx.compose.ui.graphics.Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (s.artist.isNotBlank() && s.artist != "未知艺术家") {
                                Text(
                                    text = s.artist,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Muted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${s.playCount} 次",
                            style = MaterialTheme.typography.labelMedium,
                            color = Primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Muted,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = androidx.compose.ui.graphics.Color.White,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = Primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 8.dp, top = 6.dp),
    )
}

private fun weekdayName(date: LocalDate): String = when (date.dayOfWeek.value) {
    1 -> "周一"
    2 -> "周二"
    3 -> "周三"
    4 -> "周四"
    5 -> "周五"
    6 -> "周六"
    else -> "周日"
}
