# SubtracksOHOS — MySubtracks 鸿蒙版（CPF-KMP-CMP）

基于 Android 版 `MySubtracks`（Subsonic 协议客户端，3.14 万行 Kotlin + Jetpack Compose）的**最大复用**移植工程：把领域层、Subsonic 协议层与 CMP UI 迁入 `commonMain`，仅将 Android 强耦合的系统能力放到 `ohosMain` 通过 AKInterop 双向 FFI 接入鸿蒙原生 API，产出原生 HAP。

> 结论：**不存在 Kotlin/Compose → ArkTS 的一键转换工具**。本工程走 CPF-KMP-CMP 的 `ohosArm64` 原生编译路线（Kotlin/Native → `libkn.so` + Skiko 渲染），是目前复用率最高、最接近「直接转换」的可行路径。

## 现状（2026-12-28）

- 75 个文件、49 个 Kotlin 文件约 5,378 行，纯 Kotlin 协议/算法/模型高保真移植自 Android 版。
- **5 个系统接入点已写成可运行实现**（HTTP、SQLite、Preferences、Player、CoverArt），全部走 AKInterop 异步回调，不阻塞 ArkTS UI 线程。
- 已完成静态校验（括号平衡、平台隔离、8 对 `expect/actual`、13 个服务方法与 5 个 Sink 两端签名、JSON/JSON5 语法）。
- **未做编译验证**：本机仅 JDK 21，无 DevEco Studio / OHOS SDK / 鸿蒙真机。编译需在 Windows/macOS 机器上完成。

## 目录结构

| 路径 | 内容 |
|---|---|
| `settings.gradle.kts` / `gradle/libs.versions.toml` | CPF-KMP-CMP 适配版仓库 `maven.eazytec-cloud.com`，Kotlin `2.2.21-0.3.0`、CMP `1.9.2-0.3.0`、coroutines `1.10.2-0.3.0`、akinterop `0.3.0` |
| `composeApp/build.gradle.kts` | `androidTarget` + `ohosArm64()`，产出 `libkn.so` 并导出 `libkn_api.h` / `ffi_export.d.ts` |
| `composeApp/src/commonMain` | 领域模型、Subsonic 协议层、纯 Kotlin 流式 XML 解析器、同步/播放编排、CMP 界面、封面 LRU 缓存 |
| `composeApp/src/ohosMain` | 6 个平台契约的鸿蒙实现 + `OhosBridge` AKInterop 契约 + `MainArkUIViewController` / `AkInteropEntry` 宿主入口 |
| `composeApp/src/androidMain` | 同契约的 JVM 参考实现（HttpURLConnection / SAX / BitmapFactory），便于脱离 DevEco 验证协议层 |
| `harmonyApp` | DevEco Stage 壳工程：`EntryAbility.ets`、`Index.ets`、`OhosPlatformBridge.ets`、`OhosPlayerBridge.ets`、NAPI `napi_init.cpp`、权限与明文 HTTP 配置 |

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

## 构建与编译（在 Windows/macOS 执行）

前置：DevEco Studio 6.0+（API 17+）、JDK 21、Android Studio（含 KMP OHOS Support 插件）。

1. 在 `local.properties` 配 DevEco SDK 路径：`local.deveco.path=<DevEco Studio 安装目录>`。
2. `./gradlew publishDebugBinariesToHarmonyApp` —— 生成 `libkn.so` 与 `ffi_export.d.ts` 到 `harmonyApp/entry/libs/arm64-v8a` 与 `cpp/types/libentry/`。
3. DevEco 打开 **`harmonyApp`**（不是仓库根目录），对 `entry` 自动签名（同时勾选 Support HarmonyOS + Automatically generate signature）。
4. 将 `harmonyApp/entry/src/main/ets/pages/Index.ets` 的占位壳替换为生成的 CMP/ArkUI 宿主组件，构建 HAP。
5. `hdc install entry/build/default/outputs/default/entry-default-signed.hap` 安装到真机。

**版本配对重点检查（本机无法验证）**：
- `akinterop = "0.3.0"` 是否与当前 `-0.3.0` 工具链匹配；若升级到 `2.2.21-1.x`，同步把 akinterop 升到 `1.x`。
- `initMainHandler` / `OhosFFIContext` 的实际包名以生成的 `akinterop-runtime` 为准。
- `ImageCodec.ohos.kt` 依赖 `org.jetbrains.skia.Image` 与 `androidx.compose.ui.graphics.toComposeImageBitmap`，需确认 `ohosSkikoVersion` 对应 klib 已导出这两个符号。

**首测建议**：添加服务器 → 杀进程重启 → 服务器与设置仍在（验证 `flush` 落盘与 `initialize()` 时序）→ 同步 → 播放 → 熄屏后台续播 → 封面显示。

详细逐文件迁移映射与 FFI 契约见 [`docs/MIGRATION.md`](docs/MIGRATION.md)。
