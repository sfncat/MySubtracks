package com.subtracks.playback

import com.subtracks.data.model.Song
import com.subtracks.data.prefs.SongTapBehavior
import com.subtracks.data.repo.DownloadRepository
import com.subtracks.data.repo.LibraryRepository
import com.subtracks.data.repo.SourceRepository
import com.subtracks.platform.epochSeconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

enum class PlayerStatus {
    Idle,
    Preparing,
    Playing,
    Paused,
    Completed,
    Error,
}

enum class RepeatMode { Off, All, One }

data class PlayerProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

/** Platform playback sink; ohosMain binds @ohos.multimedia.media.AVPlayer + AVSession. */
interface PlayerSink {
    fun play(
        streamUrl: String,
        title: String,
        artist: String?,
        coverUrl: String?,
    )

    fun pause()
    fun resume()
    fun stop()
    fun seek(positionMs: Long) = Unit
    fun setListener(listener: PlayerStatusListener?) = Unit
    fun release() = Unit
}

/** Events pushed from the platform player (state machine, progress, AVSession control commands). */
interface PlayerStatusListener {
    fun onState(state: PlayerStatus)
    fun onProgress(progress: PlayerProgress)
    fun onError(message: String)
    fun onCommand(command: PlayerCommand) = Unit
}

enum class PlayerCommand {
    Play,
    Pause,
    Stop,
    Previous,
    Next,
}

/**
 * In-memory playback coordinator for the first UI port. Queue entries are plain songs; the
 * persisted QueueEntry/UpNext model, Feistel shuffle, ReplayGain and scrobbler come later.
 */
class PlaybackController(
    private val sources: SourceRepository,
    private val library: LibraryRepository,
    private val downloads: DownloadRepository? = null,
) : PlayerStatusListener {
    data class State(
        val queue: List<Song> = emptyList(),
        val index: Int = -1,
        val isPlaying: Boolean = false,
        val shuffleEnabled: Boolean = false,
        val repeatMode: RepeatMode = RepeatMode.Off,
    ) {
        val current: Song? get() = queue.getOrNull(index)
        val hasNext: Boolean get() = index in 0 until queue.lastIndex
        val hasPrevious: Boolean get() = index > 0
    }

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _playerStatus = MutableStateFlow(PlayerStatus.Idle)
    val playerStatus: StateFlow<PlayerStatus> = _playerStatus.asStateFlow()

    private val _progress = MutableStateFlow(PlayerProgress())
    val progress: StateFlow<PlayerProgress> = _progress.asStateFlow()

    private val _coverArt = MutableStateFlow<String?>(null)
    val coverArt: StateFlow<String?> = _coverArt.asStateFlow()

    private val commandScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var sink: PlayerSink? = null
    private var unshuffledQueue: List<Song>? = null

    fun attach(sink: PlayerSink) {
        this.sink = sink
        sink.setListener(this)
    }

    suspend fun playAlbum(
        sourceId: Long,
        albumId: String,
        startAt: Int = 0,
        shuffle: Boolean = false,
    ) {
        val songs = library.albumSongs(sourceId, albumId)
        playQueue(songs, startAt, shuffle)
    }

    suspend fun playPlaylist(
        sourceId: Long,
        playlistId: String,
        startAt: Int = 0,
        shuffle: Boolean = false,
    ) {
        val songs = library.playlistSongs(sourceId, playlistId)
        playQueue(songs, startAt, shuffle)
    }

    suspend fun playArtist(
        sourceId: Long,
        artistId: String,
        shuffle: Boolean = false,
    ) {
        val songs = library.artistSongs(sourceId, artistId)
        playQueue(songs, 0, shuffle)
    }

    suspend fun playSingle(song: Song) {
        playQueue(listOf(song), 0, false)
    }

    suspend fun playListForTap(
        songs: List<Song>,
        startAt: Int = 0,
    ) {
        if (songs.isEmpty()) return
        val shuffle =
            when (sources.preferences.value.songTapBehavior) {
                SongTapBehavior.InOrder -> false
                SongTapBehavior.Shuffle -> true
                SongTapBehavior.KeepShuffle -> _state.value.shuffleEnabled
            }
        playQueue(songs, startAt, shuffle)
    }

    suspend fun playQueue(
        songs: List<Song>,
        startAt: Int = 0,
        shuffle: Boolean = false,
    ) {
        if (songs.isEmpty()) return
        val start = startAt.coerceIn(0, songs.lastIndex)
        unshuffledQueue = if (shuffle) songs else null
        val queue = if (shuffle) shuffledWithCurrentFirst(songs, start) else songs
        val index = if (shuffle) 0 else start
        _state.value = State(
            queue = queue,
            index = index,
            isPlaying = true,
            shuffleEnabled = shuffle,
            repeatMode = _state.value.repeatMode,
        )
        startCurrent()
    }

    fun pause() {
        sink?.pause()
        _state.value = _state.value.copy(isPlaying = false)
    }

    fun resume() {
        sink?.resume()
        _state.value = _state.value.copy(isPlaying = true)
    }

    suspend fun next() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val nextIndex = when {
            current.hasNext -> current.index + 1
            current.repeatMode == RepeatMode.All -> 0
            else -> return
        }
        _state.value = current.copy(index = nextIndex, isPlaying = true)
        startCurrent()
    }

    suspend fun previous() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        val previousIndex = when {
            current.hasPrevious -> current.index - 1
            current.repeatMode == RepeatMode.All -> current.queue.lastIndex
            else -> return
        }
        _state.value = current.copy(index = previousIndex, isPlaying = true)
        startCurrent()
    }

    suspend fun jumpTo(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        _state.value = current.copy(index = index, isPlaying = true)
        startCurrent()
    }

    suspend fun removeAt(index: Int) {
        val current = _state.value
        if (index !in current.queue.indices) return
        val remaining = current.queue.toMutableList().also { it.removeAt(index) }
        unshuffledQueue = null
        if (remaining.isEmpty()) {
            stop()
            return
        }
        val newIndex = when {
            index < current.index -> current.index - 1
            index == current.index -> index.coerceAtMost(remaining.lastIndex)
            else -> current.index
        }
        _state.value = current.copy(queue = remaining, index = newIndex)
        if (index == current.index) startCurrent()
    }

    fun move(from: Int, to: Int) {
        val current = _state.value
        if (from !in current.queue.indices || to !in current.queue.indices || from == to) return
        val queue = current.queue.toMutableList()
        val moved = queue.removeAt(from)
        queue.add(to, moved)
        val newIndex = when {
            current.index == from -> to
            from < current.index && to >= current.index -> current.index - 1
            from > current.index && to <= current.index -> current.index + 1
            else -> current.index
        }
        unshuffledQueue = null
        _state.value = current.copy(queue = queue, index = newIndex)
    }

    fun playNext(song: Song) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            _state.value = State(queue = listOf(song), index = 0, isPlaying = true, repeatMode = current.repeatMode)
            commandScope.launch { startCurrent() }
            return
        }
        val insertAt = (current.index + 1).coerceIn(0, current.queue.size)
        val queue = current.queue.toMutableList().also { it.add(insertAt, song) }
        unshuffledQueue = null
        _state.value = current.copy(queue = queue)
    }

    suspend fun addToQueue(song: Song) {
        val current = _state.value
        if (current.queue.isEmpty()) {
            playSingle(song)
            return
        }
        val queue = current.queue + song
        unshuffledQueue = null
        _state.value = current.copy(queue = queue)
    }

    fun toggleShuffle() {
        val current = _state.value
        if (current.queue.isEmpty()) return
        if (current.shuffleEnabled) {
            val original = unshuffledQueue ?: current.queue
            val currentSongId = current.current?.id
            val restoredIndex = original.indexOfFirst { it.id == currentSongId }.takeIf { it >= 0 } ?: 0
            unshuffledQueue = null
            _state.value = current.copy(
                queue = original,
                index = restoredIndex,
                shuffleEnabled = false,
            )
        } else {
            val currentSong = current.current
            unshuffledQueue = current.queue
            val shuffled = if (currentSong != null) {
                shuffledWithCurrentFirst(current.queue, current.index)
            } else {
                current.queue.shuffled(Random.Default)
            }
            _state.value = current.copy(queue = shuffled, index = 0, shuffleEnabled = true)
        }
    }

    fun cycleRepeat() {
        val next = when (_state.value.repeatMode) {
            RepeatMode.Off -> RepeatMode.All
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        }
        _state.value = _state.value.copy(repeatMode = next)
    }

    fun seek(positionMs: Long) = sink?.seek(positionMs)

    fun clearQueue() {
        stop()
    }

    fun stop() {
        sink?.stop()
        _playerStatus.value = PlayerStatus.Idle
        _progress.value = PlayerProgress()
        _coverArt.value = null
        unshuffledQueue = null
        _state.value = State(repeatMode = _state.value.repeatMode)
    }

    override fun onState(state: PlayerStatus) {
        _playerStatus.value = state
        when (state) {
            PlayerStatus.Playing, PlayerStatus.Paused -> {
                _state.value = _state.value.copy(isPlaying = state == PlayerStatus.Playing)
            }
            PlayerStatus.Completed -> {
                val current = _state.value
                if (current.queue.isEmpty()) return
                val finished = current.current
                if (finished != null && sources.preferences.value.scrobbling && !sources.preferences.value.offlineMode) {
                    commandScope.launch {
                        runCatching {
                            val config = sources.activeConfig()
                            if (config != null) {
                                val (source, _) = sources.buildSource(config)
                                source.scrobble(finished.id, submission = true, time = epochSeconds())
                            }
                        }
                    }
                }
                when {
                    current.repeatMode == RepeatMode.One -> commandScope.launch { startCurrent() }
                    current.hasNext || current.repeatMode == RepeatMode.All -> commandScope.launch { next() }
                    else -> _state.value = current.copy(isPlaying = false)
                }
            }
            else -> Unit
        }
    }

    override fun onProgress(progress: PlayerProgress) {
        _progress.value = progress
    }

    override fun onError(message: String) {
        _playerStatus.value = PlayerStatus.Error
        _state.value = _state.value.copy(isPlaying = false)
    }

    override fun onCommand(command: PlayerCommand) {
        when (command) {
            PlayerCommand.Play -> resume()
            PlayerCommand.Pause -> pause()
            PlayerCommand.Stop -> stop()
            PlayerCommand.Previous -> commandScope.launch { previous() }
            PlayerCommand.Next -> commandScope.launch { next() }
        }
    }

    private fun shuffledWithCurrentFirst(
        songs: List<Song>,
        startAt: Int,
    ): List<Song> {
        val current = songs.getOrNull(startAt) ?: return songs.shuffled(Random.Default)
        val rest = songs.filterIndexed { index, _ -> index != startAt }.shuffled(Random.Default)
        return listOf(current) + rest
    }

    private suspend fun startCurrent() {
        val song = _state.value.current ?: return
        val config = sources.activeConfig() ?: return
        val (source, _) = sources.buildSource(config)
        val coverId = if (song.albumId != null) library.album(config.id, song.albumId)?.coverArt else null
        val localPath = downloads?.localPath(config.id, song.id)
        _coverArt.value = coverId
        _progress.value = PlayerProgress()
        if (localPath == null && sources.preferences.value.offlineMode) {
            onError("Offline mode is on")
            return
        }
        sink?.play(
            streamUrl = localPath ?: source.streamUri(song.id),
            title = song.title,
            artist = song.artist,
            coverUrl = source.coverArtUri(coverId, thumbnail = false),
        )
        if (sources.preferences.value.scrobbling && !sources.preferences.value.offlineMode) {
            commandScope.launch {
                runCatching { source.scrobble(song.id, submission = false) }
            }
        }
    }
}
