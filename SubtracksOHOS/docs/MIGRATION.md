# Android → 鸿蒙逐文件迁移映射与 FFI 契约

源文件基准：`MySubtracks/app/src/main/kotlin/com/subtracks`（3.14 万行 Kotlin + Jetpack Compose）。目标工程：`SubtracksOHOS/composeApp/src`。

## 1. 分层复用账与移植方式

| Android 层 | 行数 | 移植方式 | 目标 |
|---|---:|---|---|
| `ui/`（Compose + Material3） | 15,029 | 按 MVP 主链路重写为 CMP 骨架，组件与导航对齐原结构 | `commonMain/ui/` |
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

## 3. `expect/actual` 平台契约（8 对，全部配对）

| 契约 | commonMain | ohosMain | androidMain |
|---|---|---|---|
| `createHttpTransport()` | `Platform.kt` | `OhosHttpTransport`（httpGet/httpGetBytes） | `JvmHttpTransport` |
| `createXmlParser()` | `Platform.kt` | `StreamingXmlParser` | SAX / StreamingXmlParser |
| `createKeyValueStore()` | `Platform.kt` | `OhosKeyValueStore`（preferences） | `InMemoryKeyValueStore` |
| `createLibraryStore()` | `Platform.kt` | `OhosLibraryStore`（relationalStore） | `InMemoryLibraryStore` |
| `createPlayerSink()` | `Platform.kt` | `OhosPlayerSink`（AVPlayer + AVSession） | 日志占位 |
| `decodeImageBitmap()` | `ImageCodec.kt` | Skiko `Image.makeFromEncoded` | `BitmapFactory` |
| `platformLog()` | `Platform.kt` | println → 待绑 `@hilog` | println |
| `epochSeconds()` | `Platform.kt` | 鸿蒙时间 API | `System.currentTimeMillis()` |

## 4. AKInterop 双向 FFI 契约

方向：ArkTS `EntryAbility.onCreate` 创建 `OhosPlatformBridgeImpl` 并调用 `installOhosPlatformServices`；Kotlin 经注解生成的 NAPI 桥调用服务，ArkTS 异步完成后回调 Sink 恢复协程。所有跨界载荷为 JSON 字符串或 base64。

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

## 5. 关键实现约束

1. **不阻塞 ArkTS 线程**：所有平台能力为 `suspend` + 回调；每个 ArkTS 方法在任何路径都必调 Sink 一次，防协程悬挂。
2. **SQLite 写串行**：`withOhosSqlite` 用独立 `Mutex` 串行化批量写入；`replace*` 先 `INSERT OR IGNORE INTO sources` 满足外键，再 `DELETE + 500 行 INSERT OR REPLACE`，每批一个事务；FTS5 trigram 表建表失败仅告警降级，MVP 搜索走基表内存过滤。
3. **AVPlayer 状态机**：`idle` 下先注册 `stateChange`/`error` 再赋 `url`；`initialized→prepare()`、`prepared→play()`、`error/stopped→reset()`；`generation` 计数防快速切歌竞态；`audioRendererInfo` MUSIC 流 + `audioInterrupt` 焦点处理。
4. **后台长时任务**：`playing` 时申请 `AUDIO_PLAYBACK`，`paused/stopped/completed/error` 及音频打断时取消；`requestBackgroundTask` 串行化请求，`continuousTaskCancel` 监听同步本地标志；`module.json5` 已声明 `backgroundModes: ["audioPlayback"]` 与 `KEEP_BACKGROUND_RUNNING` 权限。
5. **明文 HTTP**：内网 Subsonic 常为 `http://`，`module.json5` 通过 `network_security_config` 指向 `network_config.json` 放行明文。

## 6. 仍待补 / 编译期核对

| 项 | 说明 |
|---|---|
| `Index.ets` 占位壳 | 需在 CMP 宿主组件生成后替换 |
| `EntryAbility` 生命周期转发 | `onPageShow/onPageHide` 需向 fusion-renderer 透传 |
| `platformLog` → `@hilog` | 当前 println（K/N stdout 由 HiLog 捕获） |
| `isMeteredNetwork()` | 当前 false，待接 `@ohos.net.connection` |
| `SyncManager` 全量替换 | 当前整表 replace，待换为 diff upsert+prune |
| AKInterop 版本配对 | `akinterop = "0.3.0"` 与 `-0.3.0` 工具链；`initMainHandler`/`OhosFFIContext` 包名以生成的 runtime 为准 |
| Skiko 符号 | `ImageCodec.ohos.kt` 依赖 `org.jetbrains.skia.Image` 与 `toComposeImageBitmap`，需确认 `ohosSkikoVersion` 对应 klib 导出 |
