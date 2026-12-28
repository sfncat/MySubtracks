package com.subtracks.platform

import com.subtracks.playback.PlayerCommand
import com.subtracks.playback.PlayerProgress
import com.subtracks.playback.PlayerSink
import com.subtracks.playback.PlayerStatus
import com.subtracks.playback.PlayerStatusListener

/**
 * HarmonyOS playback sink backed by @ohos.multimedia.media.AVPlayer + @ohos.multimedia.avsession
 * through the AKInterop bridge. Commands are fire-and-forget; the AVPlayer state machine, progress
 * updates and AVSession control commands are pushed back via [OhosPlayerEventSink].
 */
class OhosPlayerSink : PlayerSink {
    private var listener: PlayerStatusListener? = null

    private val eventSink =
        object : OhosPlayerEventSink {
            override fun onEvent(eventJson: String) {
                val event = runCatching { MiniJson.asMap(MiniJson.parse(eventJson)) }.getOrNull() ?: return
                when (MiniJson.str(event, "type")) {
                    "state" -> {
                        val state = MiniJson.str(event, "state")?.let(::mapState) ?: return
                        listener?.onState(state)
                    }
                    "progress" -> {
                        listener?.onProgress(
                            PlayerProgress(
                                positionMs = MiniJson.lng(event, "positionMs") ?: 0L,
                                durationMs = MiniJson.lng(event, "durationMs") ?: 0L,
                            ),
                        )
                    }
                    "error" -> listener?.onError(MiniJson.str(event, "message") ?: "Playback error")
                    "command" -> {
                        val command = MiniJson.str(event, "command")?.let(::mapCommand) ?: return
                        listener?.onCommand(command)
                    }
                }
            }
        }

    override fun setListener(listener: PlayerStatusListener?) {
        this.listener = listener
    }

    override fun play(
        streamUrl: String,
        title: String,
        artist: String?,
        coverUrl: String?,
    ) {
        platformServices().playerPlay(streamUrl, title, artist, coverUrl, eventSink)
    }

    override fun pause() = platformServices().playerPause()
    override fun resume() = platformServices().playerResume()
    override fun stop() = platformServices().playerStop()
    override fun seek(positionMs: Long) = platformServices().playerSeek(positionMs.coerceIn(0, Int.MAX_VALUE.toLong()).toInt())
    override fun release() = platformServices().playerRelease()

    private fun mapState(state: String): PlayerStatus =
        when (state) {
            "playing" -> PlayerStatus.Playing
            "paused" -> PlayerStatus.Paused
            "completed" -> PlayerStatus.Completed
            "error" -> PlayerStatus.Error
            "initialized", "prepared" -> PlayerStatus.Preparing
            "idle", "stopped", "released" -> PlayerStatus.Idle
            else -> PlayerStatus.Idle
        }

    private fun mapCommand(command: String): PlayerCommand =
        when (command) {
            "play" -> PlayerCommand.Play
            "pause" -> PlayerCommand.Pause
            "stop" -> PlayerCommand.Stop
            "previous" -> PlayerCommand.Previous
            "next" -> PlayerCommand.Next
            else -> PlayerCommand.Pause
        }
}
