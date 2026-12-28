package com.subtracks.playback

import com.subtracks.data.model.Song
import com.subtracks.data.repo.LibraryRepository
import com.subtracks.data.repo.SourceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PlayerStatus {
    Idle,
    Preparing,
    Playing,
    Paused,
    Completed,
    Error,
}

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
 * MVP playback coordinator. The full MySubtracks queue model (SQL queue_entries with ranges,
 * up-next block, bounded player window, Feistel shuffle, ReplayGain processor, scrobbler) is
 * ported in later stages; this keeps the common state surface stable for the UI.
 */
class PlaybackController(
    private val sources: SourceRepository,
    private val library: LibraryRepository,
) : PlayerStatusListener {
    data class State(
        val queue: List<Song> = emptyList(),
        val index: Int = -1,
        val isPlaying: Boolean = false,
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

    fun attach(sink: PlayerSink) {
        this.sink = sink
        sink.setListener(this)
    }

    suspend fun playAlbum(
        sourceId: Long,
        albumId: String,
        startAt: Int = 0,
    ) {
        val songs = library.albumSongs(sourceId, albumId)
        playQueue(songs, startAt)
    }

    suspend fun playQueue(
        songs: List<Song>,
        startAt: Int = 0,
    ) {
        if (songs.isEmpty()) return
        _state.value = State(queue = songs, index = startAt.coerceIn(0, songs.lastIndex), isPlaying = true)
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
        if (!current.hasNext) return
        _state.value = current.copy(index = current.index + 1, isPlaying = true)
        startCurrent()
    }

    suspend fun previous() {
        val current = _state.value
        if (!current.hasPrevious) return
        _state.value = current.copy(index = current.index - 1, isPlaying = true)
        startCurrent()
    }

    fun seek(positionMs: Long) = sink?.seek(positionMs)

    fun stop() {
        sink?.stop()
        _playerStatus.value = PlayerStatus.Idle
        _progress.value = PlayerProgress()
        _coverArt.value = null
        _state.value = State()
    }

    override fun onState(state: PlayerStatus) {
        _playerStatus.value = state
        if (state == PlayerStatus.Playing || state == PlayerStatus.Paused) {
            _state.value = _state.value.copy(isPlaying = state == PlayerStatus.Playing)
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

    private suspend fun startCurrent() {
        val song = _state.value.current ?: return
        val config = sources.activeConfig() ?: return
        val (source, _) = sources.buildSource(config)
        val coverId = library.albums(config.id).firstOrNull { it.id == song.albumId }?.coverArt
        _coverArt.value = coverId
        _progress.value = PlayerProgress()
        sink?.play(
            streamUrl = source.streamUri(song.id),
            title = song.title,
            artist = song.artist,
            coverUrl = source.coverArtUri(coverId, thumbnail = false),
        )
    }
}
