package com.subtracks.platform

import com.subtracks.playback.PlayerSink

/** HarmonyOS platform seam. Each factory is the single place where a HarmonyOS API replaces Android. */
actual fun createHttpTransport(): HttpTransport = OhosHttpTransport()

actual fun createXmlParser(): XmlParser = StreamingXmlParser()

actual fun createKeyValueStore(): KeyValueStore = OhosKeyValueStore()

actual fun createLibraryStore(): LibraryStore = OhosLibraryStore()

actual fun createPlayerSink(): PlayerSink = OhosPlayerSink()

actual fun createLocalFileStore(): LocalFileStore = OhosFileStore()

actual fun setKeepScreenOn(enabled: Boolean) {
    platformServices().setKeepScreenOn(enabled)
}

actual fun epochSeconds(): Long = platform.posix.time(null)

actual fun platformLog(
    level: LogLevel,
    tag: String,
    message: String,
) {
    // Kotlin/Native stdout is captured by HiLog; bind @hilog via AKInterop if tagged levels are needed.
    println("[${level.name}][$tag] $message")
}
