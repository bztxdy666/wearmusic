<div align="center">

# ⌚ 腕上音乐 · Wear OS 本地音乐播放器

**把手表变成一台独立的随身音乐播放器** —— 本地扫描、后台播放、逐字涂色歌词、睡眠定时、听歌统计、无线传歌，全部在一块圆形表盘上完成。

![Platform](https://img.shields.io/badge/Platform-Wear%20OS%203.0%2B-5E35B1?style=for-the-badge&logo=wearos&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Compose%20for%20Wear%20OS-M3%20Expressive-D0BCFF?style=for-the-badge&logo=jetpackcompose&logoColor=black)
![Version](https://img.shields.io/badge/Version-v1.20.0-E1BEE7?style=for-the-badge)
![APK](https://img.shields.io/badge/APK-3.9MB%20%C2%B7%20R8-311B92?style=for-the-badge)
![Min SDK](https://img.shields.io/badge/minSdk-30-8E24AA?style=for-the-badge&logo=android&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge&logo=opensourceinitiative&logoColor=black)

[**⬇️ 下载最新版 APK**](https://github.com/bztxdy666/wearmusic/releases/latest) · [**📦 所有版本**](https://github.com/bztxdy666/wearmusic/releases)

</div>

---

## ✨ 它能做什么

| | |
| --- | --- |
| 🎵 **本地音乐播放** | 通过 MediaStore 扫描手表里的 mp3 / flac / m4a / aac / ogg / wav / opus，按歌名排序（过滤不足 10 秒的提示音） |
| 💬 **卡拉OK逐字歌词** | 当前唱的那句**一个字一个字**点亮：已唱的字变紫、正在唱的字渐变、未唱的字灰色；已唱句变淡，自动滚动居中，无背景框遮挡 |
| 🔍 **歌词识别 + 缓存** | 本地 `.lrc` 文件 → 音频内嵌歌词 → 歌词缓存 → LRCLIB → 网易云；在线候选全部缓存到手表，**断网也能看、能切版本** |
| 🎚️ **歌词校正** | 「逐句对齐」：点一句 → 听到开口按「开始」一步算出偏移；或 ±0.1 / ±0.5 秒手动微调，按歌曲+版本记住 |
| 🔎 **搜索** | 歌名 / 歌手 / 专辑 / 文件名实时过滤，支持**拼音首字母**（`zjl` → 周杰伦、`qt` → 晴天），范围切换 + 最近搜索 |
| ❤️ **收藏 & 列表管理** | 播放页点 ♥ 收藏，列表「全部 / 收藏」筛选；每行 ⊖ 可把歌曲移出列表（不删文件），底部一键恢复 |
| ⏯️ **断点续播** | 退出/被系统回收后重新打开，自动回到上次那首歌的暂停位置，按播放即可继续 |
| 📶 **无线传歌** | 手表开一个局域网网页，手机同一 Wi-Fi 用浏览器打开地址，选歌和同名 `.lrc` 直接传到手表 `/sdcard/Music/` |
| 📊 **听歌统计** | 今日收听、本周日均、本周总时长、近 7 天日均、每天时长明细、每首歌听的次数排行 |
| ⏰ **睡眠定时** | 15 / 30 / 60 分钟、自定义时长（1–180 分钟，自动保留为可选项）、「播完本曲」停止；后台计时，退出界面依然有效 |
| 🔊 **音量 & 表圈** | 音量面板支持点按/拖动；**适配三星 Galaxy Watch 7 虚拟表圈**——旋转表圈每档 ±1 |
| 🎧 **后台播放** | `MediaSessionService` + ExoPlayer：退出界面继续播，系统媒体卡片 / 蓝牙耳机可控制，来电自动暂停，拔耳机自动暂停 |
| 🎨 **Material 3 Expressive** | 深紫黑底 + 流动紫色圆角方块背景（低频时钟驱动，省电不卡手）、弹性按钮、页面左右滑过渡动画 |

---

## 🕹️ 手势速查

| 页面 | 手势 | 作用 |
| --- | --- | --- |
| 歌曲列表 | 上下滑动 / 旋转表圈 | 浏览列表 |
| 歌曲列表 | **右滑** | 退出应用 |
| 播放页 | **左滑** | 进入歌词页 |
| 播放页 | **下滑** | 返回歌曲列表 |
| 歌词页 | **右滑** | 返回播放页 |
| 歌词页 | 上下滑动 / 旋转表圈 | 滚动歌词 |
| 播放页 | 横向拖动进度条 | 定位播放位置 |
| 音量面板 | 旋转表圈 / 点按拖动 | 调节媒体音量 |

> 系统默认的「右滑返回」已在应用主题里关闭（`windowSwipeToDismiss=false`），避免和播放页进度条抢手势。

---

## ⬇️ 下载与安装

**要求：Wear OS 3.0+（minSdk 30）的圆形屏幕手表**，已在三星 Galaxy Watch 7 上适配。

1. 在手表上打开 **设置 → 关于手表 → 软件信息**，连点「软件版本」开启开发者模式，再打开 **ADB 调试**（也可用 Wi-Fi 调试）。
2. 电脑连接手表后安装 Release APK：

```bash
adb install -r wearmusic-v1.20.0-release.apk
```

或者从 [Releases](https://github.com/bztxdy666/wearmusic/releases/latest) 下载最新 APK 侧载。使用 debug 签名，后续版本可直接覆盖安装，数据不丢。

### 首次使用

- 首次进入按提示授予「音乐和音频」权限（Android 13+ 为 `READ_MEDIA_AUDIO`）。
- 想读取**音乐文件夹里的同名 `.lrc` 歌词**或使用**无线传歌**，需要「所有文件访问权限」：
  - 应用内歌词页 / 版本面板 / 无线传歌页都有授权按钮，点一下去系统设置开启即可；
  - 或者用电脑执行：

```bash
adb shell appops set com.bztxdy.wearmusic MANAGE_EXTERNAL_STORAGE allow
```

---

## 🎵 往手表放音乐

**方式一：无线传歌（推荐）**

1. 手表连接 Wi-Fi（和手机同一个网络）。
2. 打开「腕上音乐」→ 列表右上角 **Wi-Fi 按钮**，屏幕会显示 `http://手表IP:8080`。
3. 手机浏览器打开这个地址，选择歌曲和同名 `.lrc` / `.txt` 歌词上传。
4. 文件保存到手表 `/sdcard/Music/`，音频自动触发媒体扫描并刷新歌曲列表，同名歌词自动匹配。

**方式二：adb**

```bash
adb push 晴天.flac /sdcard/Music/
adb push 晴天.lrc  /sdcard/Music/      # 同名歌词自动匹配
adb shell content call --uri content://media --method scan_volume --arg external_primary
```

放完后在应用列表点「重新扫描」。

---

## 💬 歌词说明

**识别顺序（本地永远优先）**

1. **本地歌词**：`lyrics/` 目录或**音乐文件夹里与音频同名的 `.lrc` / `.txt`**（如 `晴天.flac` ↔ `晴天.lrc`、`周杰伦 - 晴天.lrc`）。支持 UTF-8 / UTF-16 LE·BE / GBK 编码。
2. **音频内嵌歌词**：MP3 ID3v2 USLT、FLAC `LYRICS` 标签（离线直读）。
3. **歌词缓存**：上次在线识别拿到的全部候选版本，秒开、断网可用。
4. **在线识别**：[LRCLIB](https://lrclib.net) → 网易云音乐；保留所有可信候选（最多 6 个）作为可切换版本。
   - 歌手是「未知艺术家 / 未命名艺术家」等占位值时，只按**歌名 + 时长**匹配，避免贴错词。

**版本切换**：歌词页来源行右侧「版本 N」可查看/切换全部候选（本地排最前、缓存版本带「缓存 · 」前缀）；手动选过的版本会记住，点「重新读取」恢复自动规则。版本面板底部可查看已缓存歌曲数并一键「清除歌词缓存」。

**校正**

- **逐句对齐（推荐）**：歌词页右上角「对准」→ 点选要校准的一句（自动跳到开口前 3 秒）→ 听到开口按底部胶囊「开始」→ 系统按「此刻播放位置 − 该句时间 − 0.25 秒反应延迟」一步算出偏移并保存。
- **手动微调**：右上角「校正」图标，±0.1 / ±0.5 秒步进，实时预览当前句。
- 偏移按「歌曲 + 歌词版本」单独保存，点歌词跳转也会带上偏移。

**格式支持**：`[mm:ss.xx]` / `[mm:ss.xxx]` / `[mm:ss]`、一行多时间标签、`[offset:±毫秒]`、增强 LRC 的 `<mm:ss.xx>` 逐字标签；没有时间戳的翻译行自动归到上一句；纯文本歌词整页展示。

---

## 📊 其他功能

- **听歌统计**（列表柱状图按钮）：后台播放服务实时累计，记录每首歌播放次数与每日收听时长。今日收听 / 本周日均（本周总时长 ÷ 本周已过天数）/ 本周总时长 / 近 7 天日均 / 最近 7 天明细 / 每首歌次数排行。
- **睡眠定时**：播放页左侧定时按钮 → 15 / 30 / 60 分钟、自定义时长（±1 / ±5 分钟，1–180 分钟，确认后保留为「自定义 N 分」选项）或「播完本曲」；开启后按钮显示剩余倒计时，可一键关闭。
- **音量**：播放页左上角音量按钮打开面板；旋转表圈（每约 24dp 一档）、点按/拖动方块音量条、± 按钮均可调节，与系统音量同步。
- **断点续播**：播放中每 3 秒及暂停 / 切歌 / 服务销毁时保存歌曲和位置；距结尾 3 秒内视为已听完，下次从头播放。
- **收藏与移除**：收藏保存在 `library` 偏好设置；被移除的歌曲只是隐藏，底部「恢复已移除的 N 首」可全部恢复。
- **上一首 / 下一首**：播放超过 3 秒点「上一首」回到本曲开头；单曲循环模式下手动切歌仍会切到下一首。

---

## ⚙️ 技术栈

| 组件 | 版本 |
| --- | --- |
| 语言 | Kotlin 2.2.10 |
| UI | Jetpack Compose for Wear OS（Material 3 / Foundation 1.7.2，Compose BOM 2026.12.00） |
| 播放 | Media3 ExoPlayer / Media3 Session 1.11.2 |
| 构建 | AGP 9.5.3 · Gradle 9.9.4 |
| SDK | compileSdk 37.2 / targetSdk 37 / minSdk 30 |
| 图标 | Material Icons Extended 1.7.8 |
| 测试 | JUnit 4.13.2（79 个单元测试） |

无第三方网络库：在线歌词用 `HttpURLConnection`，无线传歌用 JDK `ServerSocket`，拼音首字母用 GBK 区位码内置实现。

---

## 📁 项目结构

```
wearmusic/
└── app/src/
    ├── main/java/com/bztxdy/wearmusic/
    │   ├── MainActivity.kt / MusicViewModel.kt      # 入口与界面状态（歌曲、歌词、收藏、传歌）
    │   ├── data/
    │   │   ├── Song.kt / Lyrics.kt                   # 歌曲、歌词模型
    │   │   ├── MusicRepository.kt                    # MediaStore 扫描、专辑封面
    │   │   ├── SongSearch.kt                         # 搜索（子串 + 拼音首字母 + 范围）
    │   │   └── LibraryStore.kt                       # 收藏 / 已移除 / 最近搜索
    │   ├── lyrics/
    │   │   ├── LrcParser.kt / LyricsText.kt          # LRC 解析、编码识别
    │   │   ├── EmbeddedLyricsReader.kt               # 音频内嵌歌词（ID3v2 USLT / FLAC）
    │   │   ├── LyricsMatcher.kt / LyricsCandidateRanker.kt
    │   │   ├── LyricsRepository.kt                   # 歌词识别调度（本地→内嵌→缓存→在线）
    │   │   ├── LyricsCacheStore.kt / LyricsCacheCodec.kt
    │   │   ├── KaraokeTiming.kt                      # 逐字涂色时间窗
    │   │   ├── LyricsSync.kt / LyricsOffsetStore.kt  # 歌词偏移校正
    │   │   └── PublicLyricsAccess.kt                 # 所有文件访问权限
    │   ├── playback/
    │   │   ├── PlaybackService.kt                    # MediaSessionService + ExoPlayer + 统计 + 断点保存
    │   │   ├── PlayerConnection.kt / PlaybackState.kt
    │   │   ├── PlaybackPositionStore.kt              # 断点续播位置
    │   │   ├── SleepTimer.kt / SleepTimerStore.kt    # 睡眠定时
    │   │   └── VolumeState.kt / SongMediaItem.kt
    │   ├── stats/StatsMath.kt / StatsStore.kt        # 听歌统计计算与持久化
    │   ├── transfer/WirelessTransferServer.kt        # 无线传歌 HTTP 服务 + 上传网页
    │   ├── ui/                                       # 各页面（列表/搜索/播放/歌词/统计/传歌/权限）
    │   │   ├── MusicApp.kt
    │   │   ├── SongListScreen.kt / SearchScreen.kt
    │   │   ├── PlayerScreen.kt / LyricsScreen.kt
    │   │   ├── StatsScreen.kt / TransferScreen.kt
    │   │   └── components/                           # 背景、按钮、封面
    │   └── util/                                     # 时长格式化、拼音首字母
    └── test/java/...                                 # 79 个单元测试
```

---

## 🛠️ 从源码构建

环境：**JDK 17+**、Android SDK Platform 37.2、Build-Tools 37.0.0。

```bash
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew assembleDebug        # Debug APK
./gradlew testDebugUnitTest    # 单元测试（79 个）
./gradlew assembleRelease      # Release APK（R8 混淆 + 资源压缩）
```

用 Android Studio 直接打开根目录也可以，Sync 后运行 `app` 配置或新建 Wear OS 圆形模拟器（Wear OS 4+）。

---

## 🔒 权限与隐私

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE`（≤ Android 12） | 扫描本地音频 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK`、`WAKE_LOCK` | 后台播放 |
| `POST_NOTIFICATIONS` | 媒体播放通知 |
| `MANAGE_EXTERNAL_STORAGE` | 可选：读取音乐文件夹里的同名 `.lrc` 歌词、无线传歌保存到 `/sdcard/Music/` |
| `INTERNET` | 在线歌词识别（LRCLIB / 网易云）与局域网网页传歌（仅本机监听） |

应用**不收集、不上传任何用户数据**：联网仅用于把当前歌曲的歌名、歌手、时长发给 LRCLIB / 网易云查询歌词，结果只缓存本机；统计、收藏、歌词偏移、播放位置全部只保存在手表本地。

---

## 📌 已知限制

- 仅支持 MediaStore 已索引的音频；无线传歌 / adb 推送后会自动触发媒体扫描。
- 在线歌词来自 LRCLIB 与网易云公开接口（非官方开放 API），可能随服务调整失效；不提供音频语音识别转写。
- 本地歌词匹配只看文件名，建议歌词与音频同名；没有歌手元数据的歌曲在线匹配依赖时长，时长缺失或版本差异过大可能匹配不到。
- 无线传歌需要手表和手机处于同一个 Wi-Fi 局域网。

## 📄 开源协议

本项目基于 [MIT License](LICENSE) 开源，你可以自由使用、修改和分发，只需保留版权声明。

## 🙏 致谢

- 在线歌词数据：[LRCLIB](https://lrclib.net)、网易云音乐公开搜索接口
- 界面风格：Material 3 Expressive / Material You

---

<div align="center">

如果这个项目对你有用，欢迎点个 ⭐ Star 支持一下～

</div>
