package com.subtracks.platform

/** HarmonyOS platform seam. Each factory is the single place where a HarmonyOS API replaces Android. */
actual fun createHttpTransport(): HttpTransport = OhosHttpTransport()

actual fun createXmlParser(): XmlParser = StreamingXmlParser()

actual fun createKeyValueStore(): KeyValueStore = OhosKeyValueStore()

actual fun createLibraryStore(): LibraryStore = OhosLibraryStore()

actual fun createPlayerSink(): PlayerSink = OhosPlayerSink()

actual fun epochSeconds(): Long = kotlin.system.getTimeMillis() / 1000L

actual fun platformLog(
    level: LogLevel,
    tag: String,
    message: String,
) {
    // Kotlin/Native stdout is captured by HiLog; bind @hilog via AKInterop if tagged levels are needed.
    println("[${level.name}][$tag] $message")
}
