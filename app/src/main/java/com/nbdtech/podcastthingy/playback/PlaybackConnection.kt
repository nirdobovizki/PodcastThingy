package com.nbdtech.podcastthingy.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.ExecutionException

/** What the player is doing. [episodeId] is null when no episode is loaded in the player. */
data class PlaybackState(
    val episodeId: Long?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
)

// The UI's link to PlaybackService, through a media controller. Connect while the app is visible.
class PlaybackConnection(
    private val context: Context,
    private val repository: PodcastRepository,
    private val prefs: PlaybackPrefs,
    private val scope: CoroutineScope,
) {
    private companion object {
        const val POSITION_UPDATE_MILLIS = 500L
        val NOTHING_LOADED = PlaybackState(episodeId = null, isPlaying = false, positionMs = 0, durationMs = 0)
    }

    private val mutableState = MutableStateFlow(NOTHING_LOADED)
    val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateState()
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                val connected = try {
                    future.get()
                } catch (e: ExecutionException) {
                    null
                }
                if (connected != null && controllerFuture == future) {
                    controller = connected
                    connected.addListener(listener)
                    updateState()
                    startPositionUpdates()
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun disconnect() {
        positionJob?.cancel()
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    /** Plays the episode, from where it last stopped, and makes it the current episode. */
    fun play(episodeId: Long) {
        scope.launch {
            val player = load(episodeId) ?: return@launch
            player.play()
        }
    }

    /** Pauses, or plays [episodeId] (the episode the Player shows). */
    fun playPause(episodeId: Long) {
        val player = controller ?: return
        if (player.isPlaying) player.pause() else play(episodeId)
    }

    fun seekBack(episodeId: Long) {
        scope.launch { load(episodeId)?.seekBack() }
    }

    fun seekForward(episodeId: Long) {
        scope.launch { load(episodeId)?.seekForward() }
    }

    fun seekTo(episodeId: Long, positionMs: Long) {
        scope.launch { load(episodeId)?.seekTo(positionMs) }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        scope.launch { prefs.setSpeed(speed) }
    }

    // Puts the episode in the player (paused, at its saved position) unless it's already there.
    private suspend fun load(episodeId: Long): Player? {
        val player = controller ?: return null
        if (player.currentMediaItem?.mediaId == episodeId.toString()) return player
        val episode = repository.episodeWithPodcast(episodeId) ?: return null
        val item = mediaItem(episode) ?: return null
        player.setMediaItem(item, episode.episode.positionMs)
        player.prepare()
        prefs.setCurrentEpisodeId(episodeId)
        return player
    }

    private fun mediaItem(item: QueueEpisode): MediaItem? {
        val episode = item.episode
        val filePath = episode.filePath ?: return null
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(item.podcastTitle)
            .setArtworkUri(coverUri(item))
            .build()
        return MediaItem.Builder()
            .setMediaId(episode.id.toString())
            .setUri(File(filePath).toUri())
            .setMediaMetadata(metadata)
            .build()
    }

    // The episode's saved cover, else the podcast's saved cover, else the podcast's cover online.
    private fun coverUri(item: QueueEpisode): Uri? {
        val savedCover = item.episode.coverPath ?: item.podcastCoverPath
        if (savedCover != null) return File(savedCover).toUri()
        return item.podcastArtworkUrl?.toUri()
    }

    private fun startPositionUpdates() {
        positionJob?.cancel()
        positionJob = scope.launch {
            while (isActive) {
                delay(POSITION_UPDATE_MILLIS)
                if (controller?.isPlaying == true) updateState()
            }
        }
    }

    private fun updateState() {
        val player = controller ?: return
        val duration = player.duration
        mutableState.value = PlaybackState(
            episodeId = player.currentMediaItem?.mediaId?.toLongOrNull(),
            isPlaying = player.isPlaying,
            positionMs = player.currentPosition,
            durationMs = if (duration == C.TIME_UNSET) 0 else duration,
        )
    }
}
