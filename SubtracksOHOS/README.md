# SubtracksOHOS — MySubtracks 鸿蒙版（CPF-KMP-CMP）

基于 Android 版 `MySubtracks`（Subsonic 协议客户端，3.14 万行 Kotlin + Jetpack Compose）的**最大复用**移植工程：把领域层、Subsonic 协议层与 CMP UI 迁入 `commonMain`，仅将 Android 强耦合的系统能力放到 `ohosMain` 通过 AKInterop 双向 FFI 接入鸿蒙原生 API，产出原生 HAP。

> 结论：**不存在 Kotlin/Compose → ArkTS 的一键转换工具**。本工程走 CPF-KMP-CMP 的 `ohosArm64` 原生编译路线（Kotlin/Native → `libkn.so` + Skiko 渲染），是目前复用率最高、最接近「直接转换」的可行路径。

## 现状（2026-12-30）

- 已在 Windows + DevEco Studio 26 上完成 `libkn.so` 与 HAP 构建，并在 HarmonyOS 真机（HUAWEI MatePad Mini）验证通过。
- 已验证链路：自动签名安装 → Compose 界面渲染 → 添加服务器 → 同步（约 1 万专辑 / 3.4 万歌曲）→ 专辑列表与详情（封面缩略图）→ 艺术家列表与详情 → 中文显示正常 → AVPlayer 播放（含 MusicTagWeb 的 `X-Accel-Redirect` 流地址解析）→ 系统返回键/侧滑回退。
- 当前 UI 为 6 页 MVP 骨架（Library / AlbumDetail / ArtistDetail / NowPlaying / Settings / AddServer），尚未按 Android 版逐屏迁移完整界面。
- 5 个系统接入点已可运行（HTTP、SQLite、Preferences、Player、CoverArt），走 AKInterop 异步回调，不阻塞 ArkTS UI 线程。
- 关键修复：`akinterop` 升至 `0.5.0-09`；`ohosArm64Main` 源集承载 FFI/Native 实现；`initMainHandler(env)` 修复输入框崩溃；XML/JSON 全链路 UTF-8（流式解析器、MiniJson 转义、SQLite 直调 `napi_create_string_utf8`）；流式解析闭合标签深度修复；`albumSongs` 改为直接查询；AVPlayer 状态与流地址修复；系统返回改由 `handleBackNavigation()` 桥接至 Compose 路由（`Index.ets` 的 `onBackPress` 优先调用），专辑/艺术家详情可返回来源页；专辑封面抽为 `AlbumCover`（缩略图加载，失败回退占位），artist 行可点击进入 `ArtistDetailScreen`。

## 目录结构

| 路径 | 内容 |
|---|---|
| `settings.gradle.kts` / `gradle/libs.versions.toml` | CPF-KMP-CMP 适配版仓库 `maven.eazytec-cloud.com`，Kotlin `2.2.21-0.3.0`、CMP `1.9.2-0.3.0`、coroutines `1.10.2-0.3.0`、akinterop `0.5.0-09`、ui-backhandler `1.9.2-0.3.0` |
| `composeApp/build.gradle.kts` | `androidTarget` + `ohosArm64()`，产出 `libkn.so` 并导出 `libkn_api.h` / `ffi_export.d.ts`；fusion-renderer 系统库与 `skikobridge` 链接 |
| `composeApp/src/commonMain` | 领域模型、Subsonic 协议层、纯 Kotlin 流式 XML 解析器、同步/播放编排、CMP 界面、封面 LRU 缓存 |
| `composeApp/src/ohosMain` | `OhosBridge` AKInterop 契约、HTTP/Preferences/Player 实现、`MainArkUIViewController` |
| `composeApp/src/ohosArm64Main` | Native 专属实现：`AkInteropEntry`（NAPI 导出 / `initMainHandler`）、`OhosLibraryStore` + `OhosSqliteDirect`、`Platform.ohos.kt` |
| `composeApp/src/androidMain` | 同契约的 JVM 参考实现（HttpURLConnection / SAX / BitmapFactory），便于脱离 DevEco 验证协议层 |
| `harmonyApp` | DevEco Stage 壳工程：`EntryAbility.ets`、`Index.ets`、`OhosPlatformBridge.ets`、`OhosPlayerBridge.ets`、NAPI `napi_init.cpp`、权限与明文 HTTP 配置、签名配置 |

## 已实现的平台接入点

| Android 能力 | 鸿蒙对应 | 实现文件 | 状态 |
|---|---|---|---|
| OkHttp（XML） | `@ohos.net.http` STRING | `OhosHttpTransport` + `OhosPlatformBridge.httpGet` | 已实现 |
| OkHttp（封面二进制） | `@ohos.net.http` ARRAY_BUFFER + base64 | `OhosHttpTransport.getBytes` + `httpGetBytes` | 已实现 |
| SAX | 纯 Kotlin `StreamingXmlParser` | `commonMain/platform/StreamingXmlParser.kt` | 已完成，双端共享 |
| Room 3 + sqlite-bundled | `@ohos.data.relationalStore` | `OhosLibraryStore` + `sqliteExecBatch/sqliteQuery` | 已实现（DDL 源 `Schema.kt`） |
| DataStore | `@ohos.data.preferences` | `OhosKeyValueStore` + `prefs*` | 已实现 |
| Media3 ExoPlayer / MediaSession | `@ohos.multimedia.media.AVPlayer` + `@ohos.multimedia.avsession` | `OhosPlayerSink` + `OhosPlayerBridge` | 已实现 |
| 后台长时任务 | `@ohos.resourceschedule.backgroundTaskManager` AUDIO_PLAYBACK | `OhosPlayerBridge.requestBackgroundTask` + `module.json5` | 已实现 |
| 封面解码 | Skiko `org.jetbrains.skia.Image` | `ImageCodec.ohos.kt` + `CoverArtLoader`（LRU 96） | 已实现 |
| hilog / 通知 / 网络类型 | `@hilog` / `notificationManager` / `@ohos.net.connection` | `platformLog` 目前 println；`isMeteredNetwork()` 暂返回 false | 待补 |

## 构建与编译（Windows + DevEco Studio）

前置：DevEco Studio 26+、HarmonyOS SDK、JDK 21，并把 DevEco 自带 node 加入 PATH。

1. 在 `SubtracksOHOS/local.properties` 配 DevEco SDK 路径：`local.deveco.path=<DevEco Studio 安装目录>`。
2. 在 `SubtracksOHOS` 执行 `gradlew copyFfiSoDebug` —— 生成 `libkn.so`（约 75 MB）到 `harmonyApp/entry/libs/arm64-v8a` 与 `ffi_export.d.ts` 到 `cpp/types/libentry/`（`entry/libs/` 已 gitignore，不入库）。
3. 在 `harmonyApp` 用 DevEco 自动签名（`build-profile.json5` 的签名路径为本机配置，勿提交），`devecocli build` 构建 HAP。
4. `devecocli run --skip-build --device <序列号>` 安装启动真机。

**版本配对注意**：
- `akinterop = "0.5.0-09"` 与当前 `2.2.21-0.3.0` 工具链匹配；升级到 `2.2.21-1.x` 时同步调整。
- fusion-renderer 需链接 `native_drawing`、`icu`、`image_source`、`pixelmap`、`native_window`、`ace_napi.z`、`hilog_ndk.z`、`hitrace_ndk.z`、`uv`、`unwind` 与 `harmonyApp/entry/oh_modules/@cpf-kmp-cmp/compose/libs/arm64-v8a/libskikobridge.so`。
- 宿主入口 `napi_init.cpp` 通过 `dlopen(libkn.so)` 获取 `org_cpf_kotlin_akinterop_register`，并调用 `androidx_compose_ui_arkui_init` 初始化渲染。

**已测流程**：添加服务器 → 杀进程重启（配置仍在）→ 同步 → 专辑/歌曲列表（中文正常）→ 播放 → 系统返回/应用内 Back。

详细逐文件迁移映射与 FFI 契约见 [`docs/MIGRATION.md`](docs/MIGRATION.md)。
