package com.nbdtech.podcastthingy.playback

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume

/**
 * What the player is doing. [episodeId] is null when no episode is loaded in the player. [playFailed] is whether the
 * loaded episode couldn't be played (a damaged file, or audio the phone can't decode).
 */
data class PlaybackState(
    val episodeId: Long?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val playFailed: Boolean,
    // TEMP gain badge: the loaded episode's loudness as the player service got it. Remove after testing step 13.
    val loudnessLufs: Double? = null,
)

// The UI's link to PlaybackService, through a media controller. Connect while the app is visible.
class PlaybackConnection(
    private val context: Context,
    private val queuePlayer: QueuePlayer,
    private val prefs: PlaybackPrefs,
    private val scope: CoroutineScope,
) {
    private companion object {
        const val POSITION_UPDATE_MILLIS = 500L
        const val MILLIS_PER_SECOND = 1000L
        val NOTHING_LOADED =
            PlaybackState(episodeId = null, isPlaying = false, positionMs = 0, durationMs = 0, playFailed = false)
    }

    private val mutableState = MutableStateFlow(NOTHING_LOADED)
    val state: StateFlow<PlaybackState> = mutableState.asStateFlow()

    /** The episode being put in the player before it plays, else null. */
    val loadingEpisodeId: StateFlow<Long?> = queuePlayer.loadingEpisodeId

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionJob: Job? = null
    private val use = ControllerUse()
    private var visible = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateState()
        }
    }

    fun connect() {
        visible = true
        if (use.start()) {
            // Still connected, for an operation that went on while the app wasn't visible.
            controller?.addListener(listener)
            updateState()
            startPositionUpdates()
            return
        }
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
                    // Not while it only connected for an operation tapped just before the app stopped.
                    if (visible) {
                        connected.addListener(listener)
                        updateState()
                        startPositionUpdates()
                    }
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun disconnect() {
        visible = false
        positionJob?.cancel()
        controller?.removeListener(listener)
        if (use.stop()) release()
    }

    private fun release() {
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
    }

    /** Plays the episode, from where it last stopped, and makes it the current episode. */
    fun play(episodeId: Long) {
        launch { queuePlayer.play(it, episodeId) }
    }

    /** Puts the episode in the player, paused where it last stopped, unless it's already there. */
    fun load(episodeId: Long) {
        withLoaded(episodeId) {}
    }

    /** Pauses, or plays [episodeId] (the episode the Player shows). */
    fun playPause(episodeId: Long) {
        // Not connected yet: nothing can be playing, and Play waits for the connection.
        val player = controller
        if (player != null && player.isPlaying) player.pause() else play(episodeId)
    }

    fun pause() {
        controller?.pause()
    }

    /** Skips back by the Skip backward setting's [seconds]. */
    fun seekBack(episodeId: Long, seconds: Int) {
        withLoaded(episodeId) { it.seekTo((it.currentPosition - seconds * MILLIS_PER_SECOND).coerceAtLeast(0)) }
    }

    /** Skips forward by the Skip forward setting's [seconds]; past the end, the episode ends. */
    fun seekForward(episodeId: Long, seconds: Int) {
        withLoaded(episodeId) { it.seekTo(it.currentPosition + seconds * MILLIS_PER_SECOND) }
    }

    fun seekTo(episodeId: Long, positionMs: Long) {
        withLoaded(episodeId) { it.seekTo(positionMs) }
    }

    /** Next: [episodeId] stays queued, pushed down, and the next episode plays. */
    fun next(episodeId: Long) {
        launch { queuePlayer.next(it, episodeId) }
    }

    /** Previous: the previously played episode comes back to the top and plays. */
    fun previous() {
        launch { queuePlayer.previous(it) }
    }

    /** Not interested: [episodeId] is marked played, leaves the queue, and the next episode plays. */
    fun notInterested(episodeId: Long) {
        launch { queuePlayer.finish(it, episodeId, playedToEnd = false) }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed)
        scope.launch { prefs.setSpeed(speed) }
    }

    // Puts the episode in the player (paused, at its saved position) unless it's already there, then runs [action].
    private fun withLoaded(episodeId: Long, action: (Player) -> Unit) {
        launch { player -> if (queuePlayer.load(player, episodeId)) action(player) }
    }

    // Runs [operation] on the controller, which stays connected until it ends even if the app stops meanwhile:
    // loading an episode takes seconds, and a released controller would drop its play. A tap right after the app
    // opens waits for the controller to connect instead of being lost.
    private fun launch(operation: suspend (Player) -> Unit) {
        val future = controllerFuture ?: return
        use.begin()
        scope.launch {
            try {
                val player = controller ?: awaitController(future)
                if (player != null) operation(player)
            } finally {
                if (use.end()) release()
            }
        }
    }

    // The controller once it's connected, or null when it couldn't connect.
    private suspend fun awaitController(future: ListenableFuture<MediaController>): MediaController? =
        suspendCancellableCoroutine { continuation ->
            future.addListener(
                {
                    val connected = try {
                        future.get()
                    } catch (e: ExecutionException) {
                        null
                    }
                    continuation.resume(connected)
                },
                ContextCompat.getMainExecutor(context),
            )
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
            playFailed = player.playerError != null,
            // TEMP gain badge.
            loudnessLufs = player.currentMediaItem?.mediaMetadata?.extras
                ?.takeIf { it.containsKey(Normalization.LOUDNESS_EXTRA) }
                ?.getDouble(Normalization.LOUDNESS_EXTRA),
        )
    }
}
