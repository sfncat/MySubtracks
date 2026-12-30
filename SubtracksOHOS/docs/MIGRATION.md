# Android → 鸿蒙逐文件迁移映射与 FFI 契约

源文件基准：`MySubtracks/app/src/main/kotlin/com/subtracks`（3.14 万行 Kotlin + Jetpack Compose）。目标工程：`SubtracksOHOS/composeApp/src`。

## 1. 分层复用账与移植方式

| Android 层 | 行数 | 移植方式 | 目标 |
|---|---:|---|---|
| `ui/`（Compose + Material3） | 15,029 | 主体已移植：主题/排版、Compose Resources、通用组件、Library 四分类与搜索排序、Home 推荐流与 More 列表、独立 Search、Album/Artist/Playlist 详情、MiniPlayer/NowPlaying/Queue、完整 Settings 与 Add/Edit Server、Downloads 与歌曲更多操作、动态封面配色与艺术家 bio/图片 | `commonMain/ui/` + `composeResources/` |
| `data/repo/` | 3,872 | 剥离 Room Flow/Paging，保留队列/同步编排语义 | `commonMain/data/repo/` |
| `playback/`（Media3 等） | 3,450 | 保留 `ReplayGain` 算法；播放器换成 `PlayerSink` + AVPlayer | `commonMain/playback/` + `ohosMain` |
| `data/db/`（Room 3 + FTS5） | 3,313 | 仅取 Room schema v9 的 DDL 为 `Schema.kt`；DAO 换成 `LibraryStore` | `commonMain/data/db/Schema.kt` |
| `data/sync/` | 1,456 | 保留 `Id3v1Genres` 与运行中请求合并语义；前台服务换长时任务 | `commonMain/data/sync/` |
| `data/source/`（Subsonic 协议） | 1,182 | **逐段高保真移植**，MD5 改纯 Kotlin、XML 改纯 Kotlin 流式 | `commonMain/data/source/` |
| `data/model/` + 其余 | 3,092 | 剥离 Room 注解，字段级一致 | `commonMain/data/model/` |

## 2. 直接移植 / 新增的纯 Kotlin 资产

| 文件（commonMain） | 来源 | 改动 |
|---|---|---|
| `data/model/Models.kt` | Android `Models.kt` | 去 Room 注解；分隔符改 `\u001F` |
| `data/model/CoverArtRef.kt` / `AudioEncoding.kt` / `SubsonicConfig.kt` | 同名 | 原样 |
| `data/source/MusicSource.kt` / `ServerActionSink.kt` / `StreamLength.kt` | 同名 | 原样 |
| `data/source/subsonic/SubsonicClient.kt` | 同名 | 新增 `suspend getBytes`；MD5 改纯 Kotlin；回退回调改 suspend |
| `data/source/subsonic/SubsonicXml.kt` + `SubsonicXmlMapper.kt` | 同名 | 纯 Kotlin `IsoDate`；OpenSubsonic artist 回退、ReplayGain 解析保留 |
| `data/source/subsonic/SubsonicSource.kt` | 同名 | 500 行流式 batch、20,000 页上限、`search3` 空查询探测保留 |
| `data/source/subsonic/UrlEncoding.kt` | 新增 | RFC3986 urlencode |
| `data/repo/Shuffle.kt` | 同名 | 仅 1 处 `java.lang.Long.numberOfLeadingZeros` 替换 |
| `playback/ReplayGain.kt`、`data/sync/Id3v1Genres.kt` | 同名 | 原样 |
| `crypto/Md5.kt` | 新增 | 纯 Kotlin MD5 |
| `platform/StreamingXmlParser.kt` | 新增 | 纯 Kotlin 流式 XML，禁 DOCTYPE，双端共享，省掉鸿蒙侧 SAX |
| `data/db/Schema.kt` | 新增 | Room v9 DDL + FTS5 trigram 表，作为唯一 DDL 源 |
| `data/repo/CoverArtLoader.kt` | 新增 | 内存 LRU（96）+ `coverArtKey` 缓存键 |
| `ui/BackNavigation.kt` | 新增 | ArkTS → Compose 返回处理器桥接（`handler: (() -> Boolean)?`） |
| `ui/theme/Theme.kt` | Android `Theme.kt`/`Type.kt` | 静态深色 Material3 配色 + `SubtracksTypography`；动态取色待后续 |
| `composeResources/values/strings.xml` | Android `strings.xml` | 第一批页面用到的英文文案，生成 `com.subtracks.resources.Res` |
| `ui/components/AppIcons.kt` | 新增 | 本地自绘 `ImageVector` 图标（Search/Play/Pause/Shuffle/Repeat/Queue 等），不依赖 material-icons-extended |
| `ui/components/Components.kt` | Android `Components.kt` | `CoverArt`（改用 `CoverArtLoader` 异步加载）、`LoadingState`、`EmptyState`、`FilteredEmptyState`、`ShuffleFab` |
| `ui/components/SongRow.kt` | Android `SongsContent.kt`/`PlaylistsContent.kt` | `SongRow`、`PlaylistRow`，去掉下载指示与 Android context menu |
| `ui/components/SearchField.kt`、`SongArtist.kt` | 同名 | 纯 CMP 实现 |
| `ui/library/LibraryScreen.kt` | Android `LibraryScreen.kt` + Contents | 四分类 Tab、搜索、排序、同步状态、空态、FAB 随机播放、MiniPlayer |
| `ui/library/LibrarySorting.kt` | 新增 | 专辑/艺术家/歌曲/歌单排序枚举与比较器 |
| `ui/library/AlbumDetailScreen.kt`、`ArtistDetailScreen.kt`、`PlaylistDetailScreen.kt` | Android 同名 | 头部封面/信息、播放全部/随机、多碟分组与歌曲列表 |
| `ui/playback/MiniPlayer.kt`、`NowPlayingScreen.kt`、`QueueScreen.kt` | Android 同名 | 基于 `PlaybackController` 状态流；队列支持跳转/移动/移除/清空；不含动态配色与持久化 UpNext |
| `ui/App.kt` | Android `AppRoot.kt` | 显式 `Route` 状态机，接入 PlaylistDetail/Queue/Search/HomeList，`detailBackRoute`/`artistBackRoute`/`playlistBackRoute`/`nowPlayingBackRoute` 返回语义 |
| `data/model/HomeFeed.kt` + `LibraryRepository.homeFeed/genreSongs/decadeAlbums` | Android `HomeViewModel` + `LibraryDao` 首页查询 | 内存聚合最近添加/最近播放/最近收藏/最多播放/流派/年代/重温，`genreSongs` 按歌曲流派过滤，`decadeAlbums` 按年代过滤 |
| `ui/home/HomeScreen.kt` | Android `HomeScreen.kt` | 首页横向卡片流（专辑/艺术家/收藏歌曲/流派砖块/年代），More 入口，点击回调到详情/HomeList |
| `ui/home/HomeListScreen.kt` | Android `HomeListScreen.kt` + `HomeListViewModel.kt` | More/流派/年代完整列表，支持专辑/艺术家/歌曲列表与随机播放 FAB |
| `ui/search/SearchScreen.kt` | Android `SearchScreen.kt` + `SearchViewModel.kt` | 独立搜索页：≥3 字符触发、250ms 防抖、Songs/Albums/Artists/Playlists 过滤、四类结果分区展示 |
| `ui/settings/SettingsScreen.kt` | Android `SettingsScreen.kt` + `SettingsViewModel.kt` + `ReplayGainControls.kt` | 服务器/网络/同步/曲库/播放/下载/故障排查/关于分区；质量、同步模式/间隔/并发、ReplayGain 模式与 preamp、排序名、Song tap 等选择对话框；开关与持久化 |
| `ui/settings/AddServerScreen.kt` | Android `AddSourceScreen.kt` + `AddSourceViewModel.kt` | 新增/编辑服务器表单、测试连接（token 回退提示）、保存、删除确认、活动服务器保护；`App.kt` 增加编辑路由与返回 Settings |
| `ui/settings/LicensesScreen.kt` | Android `LicensesScreen.kt` | 简化静态许可说明页（未引入 aboutlibraries） |
| `data/prefs/PreferencesModel.kt` + `SourceRepository` | Android `UserPreferences.kt` + `SourceRepository.kt` | 补齐设置字段与持久化键；新增 `sourceConfigOnce`/`updateServer`/`deleteSource`/`ping`/`setStar`/`artistBiography`；服务器地址规范化、活动服务器保护 |
| `data/model/Download.kt` + `data/repo/DownloadRepository.kt` | Android `Download.kt` + `DownloadRepository.kt`/`DownloadEngine` | 简化实现：整首 HTTP 下载到应用沙箱 `downloads/<sourceId>/`，元数据持久化到 Preferences，支持进度/完成/失败、删除、重试、按列表批量下载；不保留断点续传/Work 通知 |
| `platform/LocalFileStore` + `OhosFileStore` + ArkTS `fileWriteBase64`/`fileDelete` | Android 文件存储 | 新增 AKInterop 文件桥；`OhosPlayerBridge` 识别本地路径并用 `fileIo.openSync` + `fd://` 播放下载文件；Android 参考实现为内存 store |
| `ui/downloads/DownloadsScreen.kt` | Android `DownloadsScreen.kt` + `DownloadsViewModel.kt` | 下载中/失败/已完成分区，艺术家/专辑可折叠树、字节汇总、单曲/专辑删除、失败重试、点击播放本地歌曲 |
| `ui/components/ItemActionsDialog.kt` | Android `ItemContextMenu.kt` + `SongInfoDialog.kt` | 歌曲更多操作对话框：Play next、Add to queue、Download/Delete/Retry、Star/Unstar、Open album/artist、Info；SongRow 右侧更多按钮与下载状态徽标 |
| `ui/theme/ArtworkTheme.kt` | Android `ArtworkTheme.kt`/`ArtworkSeedCache.kt` | 从封面 `ImageBitmap.toPixelMap()` 采样生成深色配色，NowPlaying 背景与主按钮使用动态色；不持久化 seed |
| `ui/library/ArtistDetailScreen.kt`（更新） | Android 同名 | 加载并折叠展示 artist bio；`CoverArtLoader.loadUrl` 支持 `Artist.artistImageUrl` 头像 |
| 播放/同步设置生效 | Android `SyncManager`/`PlaybackController` | 自动同步协程按 `syncMode`/`syncIntervalMinutes` 定时触发；离线模式阻止同步/在线播放/下载；`songTapBehavior` 影响列表点歌；`sortNameMode` 影响 Library 排序；`scrobbling` 在开始/完成时上报 now playing/submission；`keepScreenOn` 经 `window.setWindowKeepScreenOn` 生效 |

## 3. `expect/actual` 平台契约（8 对，全部配对）

> 鸿蒙侧 `actual` 按依赖拆到两个源集：`ohosMain`（不依赖 cinterop）与 `ohosArm64Main`（依赖 FFI/NAPI/posix）。

| 契约 | commonMain | 鸿蒙实现 | androidMain |
|---|---|---|---|
| `createHttpTransport()` | `Platform.kt` | `OhosHttpTransport`（`ohosMain`，httpGet/httpGetBytes） | `JvmHttpTransport` |
| `createXmlParser()` | `Platform.kt` | `StreamingXmlParser`（`commonMain`） | SAX / StreamingXmlParser |
| `createKeyValueStore()` | `Platform.kt` | `OhosKeyValueStore`（`ohosMain`，preferences） | `InMemoryKeyValueStore` |
| `createLibraryStore()` | `Platform.kt` | `OhosLibraryStore` + `OhosSqliteDirect`（`ohosArm64Main`，relationalStore） | `InMemoryLibraryStore` |
| `createPlayerSink()` | `Platform.kt` | `OhosPlayerSink`（`ohosMain`，AVPlayer + AVSession） | 日志占位 |
| `decodeImageBitmap()` | `ImageCodec.kt` | Skiko `Image.makeFromEncoded`（`ohosMain`） | `BitmapFactory` |
| `platformLog()` | `Platform.kt` | println（由 HiLog 捕获，待绑 `@hilog`） | println |
| `epochSeconds()` | `Platform.kt` | `platform.posix.time(null)`（`ohosArm64Main`） | `System.currentTimeMillis()` |

## 4. AKInterop 双向 FFI 契约

方向：ArkTS `EntryAbility.onCreate` 创建 `OhosPlatformBridgeImpl` 并调用 `installOhosPlatformServices`；Kotlin 经注解生成的 NAPI 桥调用服务，ArkTS 异步完成后回调 Sink 恢复协程。所有跨界载荷为 JSON 字符串或 base64。

另有 ArkTS → Kotlin 的同步导出：`@KNExportFunction fun handleBackNavigation(): Int`（`OhosBridge.kt`，返回 1 表示已消费返回），`Index.ets` 的 `onBackPress()` 先调用它、返回 true 阻止系统继续处理，未消费再回落 CPF 控制器。ArkTS 调用导出函数需显式类型标注（如 `const handled: number = kn.handleBackNavigation();`）。

### 服务方法（13 个，两端签名逐一核对一致）

| Kotlin `OhosPlatformServices` | ArkTS `OhosPlatformBridgeImpl` | Sink |
|---|---|---|
| `httpGet(url, timeoutMs, sink)` | `httpGet` STRING | `OhosHttpSink` |
| `httpGetBytes(url, timeoutMs, sink)` | `httpGetBytes` ARRAY_BUFFER → base64 | `OhosBinarySink` |
| `sqliteExecBatch(statementsJson, sink)` | `sqliteExecBatch` 事务 | `OhosSqliteSink` |
| `sqliteQuery(sql, argsJson, columnsJson, sink)` | `sqliteQuery` 列投影 | `OhosSqliteSink` |
| `prefsLoadAll` / `prefsPut` / `prefsRemove` | 同名，`getAll`/`put`+`flush`/`delete`+`flush` | `OhosPrefsSink` |
| `playerPlay` / `playerPause` / `playerResume` / `playerStop` / `playerSeek` / `playerRelease` | 委托 `OhosPlayerBridge` | `OhosPlayerEventSink`（持久回调） |

### 载荷约定

- `statementsJson`: `[{"sql":"INSERT ...","args":[1,"foo"]}, ...]`
- `argsJson`: `[1,"foo"]`
- `columnsJson`: `[{"name":"id","type":"text"}, ...]`，type ∈ {text,int,real,bool}
- `rowsJson`: `[{"id":"...","songCount":12}, ...]`
- `entriesJson`: `{"sources_json":"...","scrobbling":true,...}`
- `valueJson`: `"text" | 123 | true | null`
- `eventJson`: `{"type":"state"|"progress"|"error"|"command", ...}`
- `bodyBase64`: 封面二进制响应的 base64

**大载荷 UTF-8 直调**：SQLite 批次等大 JSON 不能走默认的 UTF-16 `toArkString` 路径（真机会崩溃），`OhosSqliteDirect.kt` 通过 `FFIProxy_OhosPlatformServices.jsObject` + `tsfnRegister.callSyncSafe` 直接调用 `napi_create_string_utf8`。

## 5. 关键实现约束（含真机修复）

1. **不阻塞 ArkTS 线程**：所有平台能力为 `suspend` + 回调；每个 ArkTS 方法在任何路径都必调 Sink 一次，防协程悬挂。
2. **主线程 Handler**：`registerAkInterop` 必须调用 `kotlinx.coroutines.initMainHandler(env)`，否则点击输入框会因 `CheckThread: ecma_vm cannot run in multi-thread` 闪退。
3. **SQLite 写串行**：`withOhosSqlite` 用独立 `Mutex` 串行化批量写入；`replace*` 先 `INSERT OR IGNORE INTO sources` 满足外键，再 `DELETE + 500 行 INSERT OR REPLACE`，每批一个事务；FTS5 trigram 表建表失败仅告警降级，MVP 搜索走基表内存过滤。`albumSongs` 直接按 albumId SQL 查询，不再全表拉歌曲后过滤。
4. **UTF-8 全链路**：`StreamingXmlParser` 按字节解码 UTF-8（`consumeUtf8` + `appendCodePoint`）、支持数字实体、自闭合根标签与闭合标签深度正确；`MiniJson` 将 `>= 0x7F` 转义为 `\uXXXX`。
5. **AVPlayer 状态机**：`idle` 下先注册 `stateChange`/`error` 再赋 `url`；`initialized` 状态回调内设置 `audioRendererInfo`（过早设置报 5400102）后再 `prepare()`；`prepared→play()`、`error/stopped→reset()`；`generation` 计数防快速切歌竞态；`audioInterrupt` 焦点处理。
6. **流地址解析**：URL 前缀规范为小写 `http`/`https`；播放前用 HEAD 请求检查 `X-Accel-Redirect`（MusicTagWeb 等返回空包体 + 该头），存在时拼接 origin + 头路径得到可直接播放的媒体地址，否则沿用原 URL。
7. **系统返回**：`Index.ets` 的 `onBackPress` 优先调用 `kn.handleBackNavigation()`（命中 1 返回 true 自行处理，否则回落 CPF 控制器）；Kotlin 侧 `App.kt` 用 `SideEffect` 把 `navigateBack` 注册进 `BackNavigation.handler`，避免跨层闭包陈旧；路由用 `detailBackRoute`（AlbumDetail 返回 Library 或 ArtistDetail）、`nowPlayingBackRoute`（NowPlaying 返回来源页）与 Queue 返回 NowPlaying 的语义；Compose `BackHandler` 保留作为页内补充。真机上侧滑手势仅在屏幕边缘（如 x≤2）快速滑动才触发 `onBackPress`，慢滑/内缩起滑会被应用手势吞掉。
8. **后台长时任务**：`playing` 时申请 `AUDIO_PLAYBACK`，`paused/stopped/completed/error` 及音频打断时取消；`requestBackgroundTask` 串行化请求，`continuousTaskCancel` 监听同步本地标志；`module.json5` 已声明 `backgroundModes: ["audioPlayback"]` 与 `KEEP_BACKGROUND_RUNNING` 权限。
9. **明文 HTTP**：内网 Subsonic 常为 `http://`，`module.json5` 通过 `network_security_config` 指向 `network_config.json` 放行明文。
10. **Compose Resources 鸿蒙打包**：`build.gradle.kts` 配置 `compose.resources { publicResClass = true; packageOfResClass = "com.subtracks.resources" }`；`copyOhosComposeResources` 把 `preparedResources/*/composeResources/**`（去掉源集前缀）复制到 `harmonyApp/entry/src/main/resources/rawfile/composeResources/com.subtracks.resources/`，并挂到 `copyFfiSoDebug`/`copyFfiSoEts` 依赖上。鸿蒙运行期由 `OhosAssetReader` 经 ResourceManager rawfile 读取，路径与生成 `Res` 中的 `composeResources/com.subtracks.resources/...` 对应。
11. **播放队列（第一批）**：`PlaybackController` 为内存 `List<Song>` + index，扩展 `shuffleEnabled`/`RepeatMode`/`playSingle`/`playSongs`/`playPlaylist`/`playArtist`/`jumpTo`/`removeAt`/`move`/`playNext`/`addToQueue`/`clearQueue`；`PlayerSink` 契约不变。完整 DB 队列（`queue_entries`/`playback_cursor`/UpNext）、Feistel 洗牌、ReplayGain 与 scrobble 后续迁移。

## 6. 仍待补

| 项 | 说明 |
|---|---|
| UI 细节补齐 | 尚缺 Library/Home 的下载/收藏过滤芯片与离线 Home 专用下载分区、专辑/艺术家/歌单更多菜单（目前歌曲级菜单已移植）、扫描封面主色持久化；Room/Paging、Media3、Coil 等 Android 专属层不引入 |
| 下载增强 | 当前整首下载不支持取消/断点续传/文件大小 HEAD 预检与多并发；下载质量/蜂窝开关已持久化但未约束下载请求（`isMeteredNetwork()` 仍为 false） |
| 播放增强 | 内存队列改为持久化 `queue_entries`/`playback_cursor`/UpNext、Feistel 洗牌；ReplayGain preamp/mode 已持久化但尚未应用到 AVPlayer 音量；离线队列/待同步 star 队列未移植 |
| 同步增强 | `SyncManager` 仍整表 replace，待换 diff upsert+prune；自动同步为进程内协程，无前台服务通知 |
| 大库搜索/排序下推 | 当前 Library 搜索排序在前端内存过滤（3.4 万歌曲仅在 Songs Tab/搜索时加载）；后续下推到 `OhosLibraryStore` SQL/FTS |
| `platformLog` → `@hilog` | 当前 println（K/N stdout 由 HiLog 捕获） |
| `isMeteredNetwork()` | 当前 false，待接 `@ohos.net.connection` |
| `entry/libs/libkn.so` 分发 | 当前为本地构建产物（约 75 MB，已 gitignore）；接入 CI 或在文档中约定构建步骤（需 Gradle 8.11.1） |
| Compose 资源同步 | `rawfile/composeResources` 为生成产物并已入库；修改 `strings.xml` 后需重跑 `copyFfiSoDebug` 或 `:composeApp:copyOhosComposeResources` |
| 签名配置 | `harmonyApp/build-profile.json5` 的签名路径/口令为本机 DevEco 自动签名配置，不应提交；换机需重新自动签名 |
