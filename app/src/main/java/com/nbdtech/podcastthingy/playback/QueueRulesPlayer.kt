package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.DeviceInfo
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import com.nbdtech.podcastthingy.data.PodcastRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The player as the media session shows it: previous and next (from the car, the notification, the lock screen or a
 * headset) follow the Player's rules (step 9) instead of moving within a playlist, and are always offered. While an
 * episode gets ready to play it shows as buffering and about to play (see [PlaybackRules.sessionPlayback]), so the
 * playback service stays in the foreground.
 */
@OptIn(UnstableApi::class)
class QueueRulesPlayer(
    private val context: Context,
    private val player: Player,
    private val queuePlayer: QueuePlayer,
    private val repository: PodcastRepository,
    private val scope: CoroutineScope,
) : ForwardingPlayer(player) {

    private val queueCommands = listOf(
        COMMAND_SEEK_TO_NEXT,
        COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
        COMMAND_SEEK_TO_PREVIOUS,
        COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
    )

    private var session: MediaSession? = null

    // The session's listeners, each with the listener that reports the state to it in place of the player's own.
    private val listeners = mutableMapOf<Player.Listener, Player.Listener>()

    // The state last reported to the listeners.
    private var reported = playback()

    init {
        scope.launch { queuePlayer.startingEpisodeId.collect { report(fromPlayer = false) } }
    }

    /** Starts telling apart the app's own play and pause from everyone else's. */
    fun attach(session: MediaSession) {
        this.session = session
    }

    override fun addListener(listener: Player.Listener) {
        val reporting = ReportingListener(listener)
        listeners[listener] = reporting
        super.addListener(reporting)
    }

    override fun removeListener(listener: Player.Listener) {
        listeners.remove(listener)?.let { super.removeListener(it) }
    }

    override fun getPlayWhenReady(): Boolean = playback().playWhenReady

    override fun getPlaybackState(): Int = playback().playbackState

    override fun isPlaying(): Boolean = playback().isPlaying

    // Played from outside the app while an episode gets ready: it plays once it's ready instead of the episode it
    // replaces playing meanwhile.
    override fun play() {
        if (!queuePlayer.startLoading()) super.play()
    }

    override fun pause() {
        stopStartingIfFromOutside()
        super.pause()
    }

    override fun setPlayWhenReady(playWhenReady: Boolean) {
        if (playWhenReady) {
            if (!queuePlayer.startLoading()) super.setPlayWhenReady(true)
        } else {
            stopStartingIfFromOutside()
            super.setPlayWhenReady(false)
        }
    }

    // An episode shown only while it's measured can't be played as it is.
    override fun prepare() {
        if (!QueuePlayer.isPlaceholder(player.currentMediaItem)) super.prepare()
    }

    override fun getAvailableCommands(): Player.Commands =
        super.getAvailableCommands().buildUpon()
            .add(COMMAND_SEEK_TO_NEXT)
            .add(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(COMMAND_SEEK_TO_PREVIOUS)
            .add(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .build()

    override fun isCommandAvailable(@Player.Command command: Int): Boolean =
        command in queueCommands || super.isCommandAvailable(command)

    override fun seekToNext() {
        next()
    }

    override fun seekToNextMediaItem() {
        next()
    }

    override fun seekToPrevious() {
        previous()
    }

    override fun seekToPreviousMediaItem() {
        previous()
    }

    private fun next() {
        scope.launch { currentEpisodeId()?.let { queuePlayer.next(player, it) } }
    }

    private fun previous() {
        scope.launch { queuePlayer.previous(player, currentEpisodeId()) }
    }

    // The loaded episode, else the one the Player shows.
    private suspend fun currentEpisodeId(): Long? =
        player.currentMediaItem?.mediaId?.toLongOrNull() ?: repository.playerEpisode.first()?.episode?.id

    // Paused from the notification, a headset or the car while an episode gets ready to play: it stays paused once
    // it's ready. Not the app's own pause, which stops the episode being replaced.
    private fun stopStartingIfFromOutside() {
        val session = session ?: return
        val controller = session.controllerForCurrentRequest ?: return
        if (controller.packageName != context.packageName || session.isMediaNotificationController(controller)) {
            queuePlayer.cancelStart()
        }
    }

    private fun playback(): SessionPlayback = PlaybackRules.sessionPlayback(
        SessionPlayback(super.getPlayWhenReady(), super.getPlaybackState(), super.isPlaying()),
        starting = queuePlayer.startingEpisodeId.value != null,
        placeholder = QueuePlayer.isPlaceholder(player.currentMediaItem),
    )

    // Tells the listeners what changed in the reported state. A change from the player comes with the player's own
    // events; a change from the episode getting ready to play needs them sent here.
    private fun report(
        fromPlayer: Boolean,
        @Player.PlayWhenReadyChangeReason reason: Int = PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST,
    ) {
        val old = reported
        val new = playback()
        if (old == new) return
        reported = new
        val events = FlagSet.Builder()
        if (old.playWhenReady != new.playWhenReady) events.add(EVENT_PLAY_WHEN_READY_CHANGED)
        if (old.playbackState != new.playbackState) events.add(EVENT_PLAYBACK_STATE_CHANGED)
        if (old.isPlaying != new.isPlaying) events.add(EVENT_IS_PLAYING_CHANGED)
        val changed = Player.Events(events.build())
        // A copy: a listener may remove itself.
        for (listener in listeners.keys.toList()) {
            if (changed.contains(EVENT_PLAY_WHEN_READY_CHANGED)) listener.onPlayWhenReadyChanged(new.playWhenReady, reason)
            if (changed.contains(EVENT_PLAYBACK_STATE_CHANGED)) listener.onPlaybackStateChanged(new.playbackState)
            if (changed.contains(EVENT_IS_PLAYING_CHANGED)) listener.onIsPlayingChanged(new.isPlaying)
            if (!fromPlayer) listener.onEvents(this, changed)
        }
    }

    // Passes on the player's events, except its playback state, which is reported as the session shows it. Every
    // callback is passed on by hand: Kotlin doesn't delegate Java's default methods. The deprecated ones aren't.
    private inner class ReportingListener(private val listener: Player.Listener) : Player.Listener {

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            report(fromPlayer = true, reason)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            report(fromPlayer = true)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            report(fromPlayer = true)
        }

        // An episode shown only while it's measured changes the reported state without the player's changing.
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            listener.onMediaItemTransition(mediaItem, reason)
            report(fromPlayer = true)
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            listener.onTimelineChanged(timeline, reason)
            report(fromPlayer = true)
        }

        override fun onEvents(player: Player, events: Player.Events) = listener.onEvents(player, events)

        override fun onTracksChanged(tracks: Tracks) = listener.onTracksChanged(tracks)

        override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) =
            listener.onMediaMetadataChanged(mediaMetadata)

        override fun onPlaylistMetadataChanged(mediaMetadata: MediaMetadata) =
            listener.onPlaylistMetadataChanged(mediaMetadata)

        override fun onIsLoadingChanged(isLoading: Boolean) = listener.onIsLoadingChanged(isLoading)

        override fun onAvailableCommandsChanged(availableCommands: Player.Commands) =
            listener.onAvailableCommandsChanged(availableCommands)

        override fun onTrackSelectionParametersChanged(parameters: TrackSelectionParameters) =
            listener.onTrackSelectionParametersChanged(parameters)

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) =
            listener.onPlaybackSuppressionReasonChanged(playbackSuppressionReason)

        override fun onRepeatModeChanged(repeatMode: Int) = listener.onRepeatModeChanged(repeatMode)

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) =
            listener.onShuffleModeEnabledChanged(shuffleModeEnabled)

        override fun onPlayerError(error: PlaybackException) = listener.onPlayerError(error)

        override fun onPlayerErrorChanged(error: PlaybackException?) = listener.onPlayerErrorChanged(error)

        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) = listener.onPositionDiscontinuity(oldPosition, newPosition, reason)

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) =
            listener.onPlaybackParametersChanged(playbackParameters)

        override fun onSeekBackIncrementChanged(seekBackIncrementMs: Long) =
            listener.onSeekBackIncrementChanged(seekBackIncrementMs)

        override fun onSeekForwardIncrementChanged(seekForwardIncrementMs: Long) =
            listener.onSeekForwardIncrementChanged(seekForwardIncrementMs)

        override fun onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs: Long) =
            listener.onMaxSeekToPreviousPositionChanged(maxSeekToPreviousPositionMs)

        override fun onAudioSessionIdChanged(audioSessionId: Int) = listener.onAudioSessionIdChanged(audioSessionId)

        override fun onAudioAttributesChanged(audioAttributes: AudioAttributes) =
            listener.onAudioAttributesChanged(audioAttributes)

        override fun onVolumeChanged(volume: Float) = listener.onVolumeChanged(volume)

        override fun onSkipSilenceEnabledChanged(skipSilenceEnabled: Boolean) =
            listener.onSkipSilenceEnabledChanged(skipSilenceEnabled)

        override fun onDeviceInfoChanged(deviceInfo: DeviceInfo) = listener.onDeviceInfoChanged(deviceInfo)

        override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) = listener.onDeviceVolumeChanged(volume, muted)

        override fun onVideoSizeChanged(videoSize: VideoSize) = listener.onVideoSizeChanged(videoSize)

        override fun onSurfaceSizeChanged(width: Int, height: Int) = listener.onSurfaceSizeChanged(width, height)

        override fun onRenderedFirstFrame() = listener.onRenderedFirstFrame()

        override fun onCues(cueGroup: CueGroup) = listener.onCues(cueGroup)

        override fun onMetadata(metadata: Metadata) = listener.onMetadata(metadata)
    }
}
