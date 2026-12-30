# Android → 鸿蒙逐文件迁移映射与 FFI 契约

源文件基准：`MySubtracks/app/src/main/kotlin/com/subtracks`（3.14 万行 Kotlin + Jetpack Compose）。目标工程：`SubtracksOHOS/composeApp/src`。

## 1. 分层复用账与移植方式

| Android 层 | 行数 | 移植方式 | 目标 |
|---|---:|---|---|
| `ui/`（Compose + Material3） | 15,029 | 当前仅按 MVP 主链路重写 5 页 CMP 骨架，尚未逐屏迁移 Android 完整界面（待办） | `commonMain/ui/` |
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
| `ui/library/AlbumCover.kt` | 新增 | 专辑封面缩略图组件，加载失败回退占位 |
| `ui/library/ArtistDetailScreen.kt` | 新增 | 艺术家详情页（专辑列表，可进入专辑详情） |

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
7. **系统返回**：`Index.ets` 的 `onBackPress` 优先调用 `kn.handleBackNavigation()`（命中 1 返回 true 自行处理，否则回落 CPF 控制器）；Kotlin 侧 `App.kt` 用 `SideEffect` 把 `navigateBack` 注册进 `BackNavigation.handler`，避免跨层闭包陈旧；路由用 `previousRoute`（NowPlaying 返回来源页，自环时回 Library）与 `albumBackRoute`（AlbumDetail 返回 Library 或 ArtistDetail）；Compose `BackHandler` 保留作为页内补充。真机上侧滑手势仅在屏幕边缘（如 x≤2）快速滑动才触发 `onBackPress`，慢滑/内缩起滑会被应用手势吞掉。
8. **后台长时任务**：`playing` 时申请 `AUDIO_PLAYBACK`，`paused/stopped/completed/error` 及音频打断时取消；`requestBackgroundTask` 串行化请求，`continuousTaskCancel` 监听同步本地标志；`module.json5` 已声明 `backgroundModes: ["audioPlayback"]` 与 `KEEP_BACKGROUND_RUNNING` 权限。
9. **明文 HTTP**：内网 Subsonic 常为 `http://`，`module.json5` 通过 `network_security_config` 指向 `network_config.json` 放行明文。

## 6. 仍待补

| 项 | 说明 |
|---|---|
| 完整 UI 迁移 | 以 Android `app/src/main/kotlin/com/subtracks/ui`（约 50 文件 / 62 万字符）为基准替换 5 页 MVP 骨架：主题、字符串、Home/Library/Search/Downloads/Settings/Artist/Album/Playlist/Queue/NowPlaying，以及 Room/Paging、Media3、Coil 等 Android 专属层 |
| `platformLog` → `@hilog` | 当前 println（K/N stdout 由 HiLog 捕获） |
| `isMeteredNetwork()` | 当前 false，待接 `@ohos.net.connection` |
| `SyncManager` 全量替换 | 当前整表 replace，待换为 diff upsert+prune |
| `entry/libs/libkn.so` 分发 | 当前为本地构建产物（约 75 MB，已 gitignore）；接入 CI 或在文档中约定构建步骤 |
| 签名配置 | `harmonyApp/build-profile.json5` 的签名路径/口令为本机 DevEco 自动签名配置，不应提交；换机需重新自动签名 |
