package com.subtracks.di

import com.subtracks.data.repo.CoverArtLoader
import com.subtracks.data.repo.DownloadRepository
import com.subtracks.data.repo.LibraryRepository
import com.subtracks.data.repo.SourceRepository
import com.subtracks.data.sync.SyncManager
import com.subtracks.platform.createHttpTransport
import com.subtracks.platform.createKeyValueStore
import com.subtracks.platform.createLibraryStore
import com.subtracks.platform.createLocalFileStore
import com.subtracks.platform.createPlayerSink
import com.subtracks.platform.createXmlParser
import com.subtracks.playback.PlaybackController

/** Single composition root shared by the CMP UI and the HarmonyOS ArkTS host. */
class AppContainer {
    private val store by lazy { createLibraryStore() }
    private val prefs by lazy { createKeyValueStore() }
    private val http by lazy { createHttpTransport() }

    val sourceRepository by lazy {
        SourceRepository(
            prefs = prefs,
            http = http,
            xmlParser = createXmlParser(),
        )
    }
    val libraryRepository by lazy { LibraryRepository(store) }
    val downloadRepository by lazy {
        DownloadRepository(prefs, http, libraryRepository, sourceRepository, createLocalFileStore())
    }
    val coverArtLoader by lazy { CoverArtLoader(sourceRepository, http) }
    val syncManager by lazy { SyncManager(sourceRepository, store) }
    val playbackController by lazy {
        PlaybackController(sourceRepository, libraryRepository, downloadRepository).also { it.attach(createPlayerSink()) }
    }
}
