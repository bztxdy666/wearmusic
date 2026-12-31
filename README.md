# 腕上音乐 · Wear OS 本地音乐播放器

一个 Wear OS 音乐播放器：扫描手表里的音频文件，在手表上直接浏览、播放、切歌，支持后台播放与系统媒体控制，并带有**歌词显示与歌词识别**（本地 LRC 文件自动匹配 + 在线识别兜底）。

使用 **Kotlin + Jetpack Compose for Wear OS (Material 3 Expressive) + Media3 (ExoPlayer)** 编写，界面采用 Material 3 Expressive / Material You 紫色主题（深紫黑底 + 流动紫色方块背景 + 弹性形变动效），针对圆形手表屏幕设计。

## 功能

- **本地扫描**：通过 MediaStore 扫描手表上的音频文件（mp3 / flac / m4a / ogg / wav 等系统支持的格式），按标题排序，过滤不足 10 秒的提示音。
- **歌曲列表**：圆形封面 + 歌名 + 艺术家；当前播放曲目高亮并显示播放/暂停状态图标；顶部有「正在播放」快捷条，点击进入播放页。
- **播放页**：
  - 环形进度条围绕专辑封面，实时显示播放进度
  - 进度条支持**横向拖动**定位
  - 上一首 / 播放·暂停 / 下一首
  - 随机播放开关
  - 后退 10 秒 / 前进 10 秒
  - 循环模式：关闭 → 列表循环 → 单曲循环
- **歌词显示与识别**：
  - 播放页右上角「词」按钮进入歌词页，自动识别当前歌曲的歌词
  - 识别顺序：本地 `lyrics/` 目录下的 `.lrc` / `.txt`（按音频文件名、「歌手 - 歌名」、歌名自动匹配）→ 之前在线识别的缓存 → [LRCLIB](https://lrclib.net) 在线识别（按歌名/歌手/专辑/时长匹配），结果会缓存，之后离线也能看
  - 同步歌词（带时间戳）逐句高亮当前句、自动滚动居中，点按任意一句可跳到该时间点
  - 纯文本歌词（无时间戳）整页展示
  - 未找到或识别失败时显示原因，可点「重新识别」强制联网重新匹配
  - **歌词校正（对齐音乐）**：歌词页右上角「校正」按钮可微调歌词相对音乐的偏移，步长 0.1 秒（快捷 ±0.5 秒），实时预览当前高亮句；
    原始误差在 ±0.4 秒内时，一步到位的残差 ≤0.05 秒；偏移按歌曲持久保存，点按歌词跳转也会自动带上偏移
- **音量调节**：
  - 播放页右上角「音量」按钮打开 Expressive 方块音量面板：高低起伏的紫色方块音量条、点按/拖动音量条定位、± 按钮
  - **适配三星 Galaxy Watch 7 虚拟表圈（旋转表圈）**：音量面板打开时旋转表圈，每转过约 24dp 变化 1 档（顺时针加、逆时针减），使用标准 Wear OS Rotary 输入事件
  - 系统音量面板/硬件按键调整音量时，应用内音量状态实时同步
- **定时停止播放（睡眠定时器）**：播放页「定时停止」按钮可选 15 / 30 / 60 分钟，或「播完本曲」后暂停；已开启时按钮显示剩余倒计时，支持一键关闭。计时运行在播放服务内，退出界面、息屏后依然有效，到点自动暂停播放。
- **Material 3 Expressive 紫色主题**：深紫黑背景上多块半透明紫色圆角方块缓慢漂移、旋转、呼吸缩放渐变（Canvas 绘制，低开销）；按钮带弹簧缩放反馈，文字/容器使用 Material You 紫色系（主色 `#D0BCFF`、深紫 `#0B0712`、容器 `#241B36`）。
- **后台播放**：`MediaSessionService` + ExoPlayer，退出界面后继续播放，并在系统媒体通知 / 媒体面板 / 蓝牙耳机上可控制。
- **音频焦点**：来电或其他应用播放时自动暂停；耳机拔出自动暂停。
- **权限引导**：首次进入引导授权；被拒绝后可重新授权，或去系统设置开启后返回自动刷新。
- **空状态引导**：没有歌曲时给出导入歌曲的步骤。

## 界面

| 页面 | 说明 |
| --- | --- |
| 权限引导页 | 申请读取音频权限（Android 13+ 为 `READ_MEDIA_AUDIO`，Android 11/12 为 `READ_EXTERNAL_STORAGE`） |
| 歌曲列表页 | 本地音乐列表、正在播放条、重新扫描 |
| 播放页 | 封面 + 环形进度、可拖动进度条、播放控制、随机/循环、右上角音量与歌词入口、底部「定时停止」 |
| 歌词页 | 逐句高亮 + 自动滚动（同步歌词）/ 纯文本展示，点按歌词跳转，底部「重新识别」，右上角「校正」微调同步偏移 |

> 配色：纯黑 OLED 背景 + 薄荷绿主色（`#6FE7C8`）。

## 技术栈

| 组件 | 版本 |
| --- | --- |
| Android Gradle Plugin | 9.5.3（内置 Kotlin 支持） |
| Kotlin | 2.2.10 |
| Gradle | 9.9.4 |
| compileSdk / targetSdk | 37.2（minor 2）/ 37 |
| minSdk | 30（Wear OS 3.0+） |
| Compose BOM | 2026.12.00 |
| Compose for Wear OS (Material 3 / Foundation) | 1.7.2 |
| Media3 (ExoPlayer / Session) | 1.11.2 |
| AndroidX Activity Compose | 1.13.1 |
| AndroidX Lifecycle | 2.11.1 |

## 项目结构

```
wearmusic/
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/bztxdy/wearmusic/
│       │   │   ├── MainActivity.kt             # 入口 Activity
│       │   │   ├── MusicViewModel.kt           # 界面状态：歌曲列表 + 播放器连接
│       │   │   ├── data/
│       │   │   │   ├── Song.kt                 # 歌曲模型 + 专辑封面 Uri
│       │   │   │   ├── Lyrics.kt               # 歌词模型（行、来源、当前行计算）
│       │   │   │   └── MusicRepository.kt      # MediaStore 扫描、封面加载、权限判断
│       │   │   ├── lyrics/
│       │   │   │   ├── LrcParser.kt            # LRC / 纯文本歌词解析
│       │   │   │   ├── LyricsMatcher.kt        # 歌词文件名与歌曲自动匹配
│       │   │   │   ├── LyricsSync.kt           # 歌词偏移校正计算
│       │   │   │   ├── LyricsOffsetStore.kt    # 按歌曲保存校正偏移
│       │   │   │   └── LyricsRepository.kt     # 本地歌词 / 缓存 / LRCLIB 在线识别
│       │   │   ├── playback/
│       │   │   │   ├── PlaybackService.kt      # MediaSessionService + ExoPlayer
│       │   │   │   ├── PlayerConnection.kt     # MediaController 封装，输出 StateFlow 状态
│       │   │   │   ├── PlaybackState.kt        # PlayerUiState（含睡眠定时器状态）
│       │   │   │   ├── SleepTimer.kt           # 定时停止播放常量与计算
│       │   │   │   ├── VolumeState.kt          # 媒体音量状态与步进计算
│       │   │   │   └── SongMediaItem.kt        # Song -> MediaItem 映射
│       │   │   ├── ui/
│       │   │   │   ├── MusicApp.kt             # 权限门禁 + 页面切换
│       │   │   │   ├── PermissionScreen.kt
│       │   │   │   ├── SongListScreen.kt
│       │   │   │   ├── PlayerScreen.kt
│       │   │   │   ├── LyricsScreen.kt         # 歌词页
│       │   │   │   ├── LyricsUiState.kt
│       │   │   │   ├── components/             # AlbumArt、圆形/胶囊按钮
│       │   │   │   └── theme/Theme.kt          # 配色
│       │   │   └── util/TimeFormat.kt          # 时长格式化
│       │   └── res/                            # 图标、主题、字符串
│       └── test/java/.../                      # 单元测试（时长格式化、歌词解析/匹配/校正、音量步进、睡眠定时器）
├── gradle/libs.versions.toml                   # 版本目录
├── settings.gradle.kts
├── build.gradle.kts
└── gradlew / gradlew.bat
```

## 构建

环境要求：**JDK 17 及以上**（推荐 21）、Android SDK Platform 37.2、Build-Tools 36.0.0 及以上（推荐 37.0.0）。

### Android Studio

直接用 Android Studio 打开项目根目录，等待 Gradle Sync 完成后运行 `app` 配置即可。

### 命令行

```bash
# 首次需要指定 SDK 位置（或设置 ANDROID_HOME 环境变量）
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew assembleDebug        # Debug APK → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # 运行单元测试
./gradlew assembleRelease      # Release APK（已开启 R8 混淆与资源压缩，需自行配置签名）
```

## 安装到手表 / 模拟器

```bash
# 确认设备已连接（手表需开启开发者模式与 ADB 调试，或使用 Wi-Fi 调试）
adb devices

# 安装
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

也可以在 Android Studio 的 Device Manager 中新建一个 **Wear OS** 模拟器（建议 Wear OS 4 及以上、圆形屏幕），然后直接点 Run。

## 往手表里放音乐

应用通过系统媒体库（MediaStore）读取音乐，推荐把文件放到手表的 `/sdcard/Music/` 目录：

```bash
# 1. 推送音频文件到手表
adb push song.mp3 /sdcard/Music/

# 2. 触发媒体扫描（任选其一）
adb shell content call --uri content://media --method scan_volume --arg external_primary
# 或者直接重启手表/模拟器，开机后会重新扫描

# 3. 打开「腕上音乐」，点「重新扫描」（或重新进入应用）
```

> 提示：如果扫描不到，请确认文件不是仅带 `.mp3` 后缀的非音频文件、时长大于 10 秒，并且已在应用内授予「音乐和音频」权限。
> 也可以使用手表上的文件传输工具把音乐放到 Music 目录，再回到应用重新扫描。

## 歌词识别与本地歌词

播放页右上角的「词」按钮进入歌词页，进入时会**自动识别**当前歌曲的歌词，无需手动操作。识别顺序：

1. **本地歌词文件**（离线优先）：应用专属目录
   `/sdcard/Android/data/com.bztxdy.wearmusic/files/lyrics/` 下的 `.lrc` / `.txt`（UTF-8）。
   按以下优先级自动匹配当前歌曲：
   - 与音频文件同名的歌词文件（如 `晴天.flac` ↔ `晴天.lrc`）
   - 「歌手 - 歌名」/「歌名 - 歌手」（如 `周杰伦 - 晴天.lrc`）
   - 歌词文件名等于歌名，或包含歌名（同时包含歌手优先）
   - 歌词文件名包含于音频文件名
2. **在线缓存**：之前在线识别过的结果保存在 `files/lyrics_cache/`，离线也能显示。
3. **在线识别**：调用 [LRCLIB](https://lrclib.net) 开放接口（`/api/get` 精确匹配 → `/api/search` 模糊匹配，按时长最接近优先），
   优先取带时间轴的 `syncedLyrics`，没有则用 `plainLyrics`。识别结果会写入缓存。

```bash
# 往手表放本地歌词示例（目录不存在时先创建）
adb shell mkdir -p /sdcard/Android/data/com.bztxdy.wearmusic/files/lyrics
adb push 晴天.lrc /sdcard/Android/data/com.bztxdy.wearmusic/files/lyrics/
```

支持的 LRC 写法：`[mm:ss.xx]` / `[mm:ss.xxx]` / `[mm:ss]` 时间标签、一行多个时间标签、`[offset:±毫秒]` 全局偏移、
增强 LRC 的 `<mm:ss.xx>` 逐字标签（解析时去掉，只保留文字）；没有任何时间标签时按纯文本歌词展示。
歌词页底部有「重新识别」按钮，会忽略本地文件与缓存直接联网重新匹配。

## 使用说明

- **歌曲列表**：上下滑动（或旋转表冠）浏览，点按任意歌曲即从该曲开始按列表顺序播放，并自动进入播放页。
- **正在播放条**：列表顶部薄荷绿条显示当前歌曲，点击回到播放页。
- **播放页**：
  - 点按「上一首」：播放超过 3 秒时回到本曲开头，否则切到上一首
  - 「上一首 / 下一首」在单曲循环模式下也会切歌；自然播完时仍按循环模式执行
  - 进度条可**左右拖动**，松手后跳转到对应位置
  - 随机、循环按钮点亮（薄荷绿）表示已开启
- **音量**：播放页右上角音量图标打开面板；点按/拖动方块音量条、点 ± 按钮，或**转动表圈（三星 Watch7 虚拟表圈）**调节；点空白处或按返回键关闭。
- **定时停止**：播放页底部「定时停止」按钮 → 选 15/30/60 分或「播完本曲」；开启后按钮上显示剩余时间（如「定时 29:41」），到点自动暂停；再点按钮可「关闭定时」。
- **歌词**：播放页点右上角「词」进入歌词页；同步歌词会随播放进度逐句高亮并自动滚动居中，点按某句可跳到该时间点；底部「重新识别」可重新联网匹配。
- **歌词校正**：点歌词页右上角的滑杆图标打开校正面板：
  - 歌词比声音**快**（还没唱到就已经高亮）→ 点 **+** 延后歌词；歌词比声音**慢** → 点 **−** 提前歌词
  - `−0.1 / +0.1` 为精细步长（0.1 秒），`−0.5 / +0.5` 为快速步长；面板里实时显示当前高亮的歌词句和总偏移
  - 原始误差在 0.4 秒以内时，调到最接近的 0.1 秒档位即可把残差控制在 0.05 秒以内
  - 校正值按歌曲保存（卸载前一直有效），「重置」清零；校正后高亮、自动滚动与点按歌词跳转都会应用该偏移
- **返回**：播放页左上角向下箭头或系统返回手势回到列表；退出界面后音乐继续在后台播放。
- **系统媒体控制**：下拉快捷面板的媒体卡片 / 蓝牙耳机按键均可控制播放。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO`（Android 13+）/ `READ_EXTERNAL_STORAGE`（Android 11–12） | 扫描本地音频文件 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 后台播放的前台服务 |
| `WAKE_LOCK` | 息屏时保持播放 |
| `POST_NOTIFICATIONS`（Android 13+） | 显示媒体播放通知（系统媒体卡片），授权页会与音频权限一并申请 |
| `INTERNET` | 本地没有歌词时联网识别（LRCLIB）；本地歌词与缓存命中时不联网 |

应用不收集、不上传任何用户数据：联网仅用于向 LRCLIB 发送当前歌曲的歌名、歌手、专辑、时长以查询歌词，结果只缓存在本机应用目录。

## 已知限制与后续可做

- 目前按「全部歌曲」平铺展示，后续可加专辑 / 艺术家分组、搜索、收藏与歌单。
- 目前仅支持 MediaStore 中已索引的音频；如果设备上缺少媒体扫描服务，可再补充 SAF 文件选择导入。
- 手表性能有限，封面加载使用 `ContentResolver.loadThumbnail` + 内存 LRU 缓存，避免占用过多内存。
- 在线歌词依赖 LRCLIB 曲库，冷门歌曲或翻唱版本可能匹配不到，可手动放同名 `.lrc` 本地歌词；未做音频语音识别转写。
- 在线识别只在进入歌词页或点「重新识别」时发起；离线且无本地歌词时会提示失败，可重试。
