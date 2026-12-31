# 腕上音乐 · Wear OS 本地音乐播放器

一个纯本地、离线可用的 Wear OS 音乐播放器：扫描手表里的音频文件，在手表上直接浏览、播放、切歌，支持后台播放与系统媒体控制。

使用 **Kotlin + Jetpack Compose for Wear OS (Material 3) + Media3 (ExoPlayer)** 编写，界面针对圆形手表屏幕设计。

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
- **后台播放**：`MediaSessionService` + ExoPlayer，退出界面后继续播放，并在系统媒体通知 / 媒体面板 / 蓝牙耳机上可控制。
- **音频焦点**：来电或其他应用播放时自动暂停；耳机拔出自动暂停。
- **权限引导**：首次进入引导授权；被拒绝后可重新授权，或去系统设置开启后返回自动刷新。
- **空状态引导**：没有歌曲时给出导入歌曲的步骤。

## 界面

| 页面 | 说明 |
| --- | --- |
| 权限引导页 | 申请读取音频权限（Android 13+ 为 `READ_MEDIA_AUDIO`，Android 11/12 为 `READ_EXTERNAL_STORAGE`） |
| 歌曲列表页 | 本地音乐列表、正在播放条、重新扫描 |
| 播放页 | 封面 + 环形进度、可拖动进度条、播放控制、随机/循环 |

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
│       │   │   │   └── MusicRepository.kt      # MediaStore 扫描、封面加载、权限判断
│       │   │   ├── playback/
│       │   │   │   ├── PlaybackService.kt      # MediaSessionService + ExoPlayer
│       │   │   │   ├── PlayerConnection.kt     # MediaController 封装，输出 StateFlow 状态
│       │   │   │   ├── PlaybackState.kt        # PlayerUiState
│       │   │   │   └── SongMediaItem.kt        # Song -> MediaItem 映射
│       │   │   ├── ui/
│       │   │   │   ├── MusicApp.kt             # 权限门禁 + 页面切换
│       │   │   │   ├── PermissionScreen.kt
│       │   │   │   ├── SongListScreen.kt
│       │   │   │   ├── PlayerScreen.kt
│       │   │   │   ├── components/             # AlbumArt、圆形/胶囊按钮
│       │   │   │   └── theme/Theme.kt          # 配色
│       │   │   └── util/TimeFormat.kt          # 时长格式化
│       │   └── res/                            # 图标、主题、字符串
│       └── test/java/.../TimeFormatTest.kt     # 单元测试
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

## 使用说明

- **歌曲列表**：上下滑动（或旋转表冠）浏览，点按任意歌曲即从该曲开始按列表顺序播放，并自动进入播放页。
- **正在播放条**：列表顶部薄荷绿条显示当前歌曲，点击回到播放页。
- **播放页**：
  - 点按「上一首」：播放超过 3 秒时回到本曲开头，否则切到上一首
  - 「上一首 / 下一首」在单曲循环模式下也会切歌；自然播完时仍按循环模式执行
  - 进度条可**左右拖动**，松手后跳转到对应位置
  - 随机、循环按钮点亮（薄荷绿）表示已开启
- **返回**：播放页左上角向下箭头或系统返回手势回到列表；退出界面后音乐继续在后台播放。
- **系统媒体控制**：下拉快捷面板的媒体卡片 / 蓝牙耳机按键均可控制播放。

## 权限说明

| 权限 | 用途 |
| --- | --- |
| `READ_MEDIA_AUDIO`（Android 13+）/ `READ_EXTERNAL_STORAGE`（Android 11–12） | 扫描本地音频文件 |
| `FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_MEDIA_PLAYBACK` | 后台播放的前台服务 |
| `WAKE_LOCK` | 息屏时保持播放 |
| `POST_NOTIFICATIONS`（Android 13+） | 显示媒体播放通知（系统媒体卡片），授权页会与音频权限一并申请 |

应用不联网、不上传任何数据。

## 已知限制与后续可做

- 目前按「全部歌曲」平铺展示，后续可加专辑 / 艺术家分组、搜索、收藏与歌单。
- 目前仅支持 MediaStore 中已索引的音频；如果设备上缺少媒体扫描服务，可再补充 SAF 文件选择导入。
- 手表性能有限，封面加载使用 `ContentResolver.loadThumbnail` + 内存 LRU 缓存，避免占用过多内存。
