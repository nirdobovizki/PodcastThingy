package com.nbdtech.podcastthingy.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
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
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.settings.AppSettings
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/**
 * The player as the media session shows it: previous and next (from the car, the notification, the lock screen or a
 * headset) follow the Player's rules (step 9) instead of moving within a playlist, and are always offered. While an
 * episode gets ready to play it shows as buffering and about to play (see [PlaybackRules.sessionPlayback]), so the
 * playback service stays in the foreground. Its playlist is the whole queue, which the car shows as its queue, though
 * the player itself only ever holds the loaded episode: choosing another episode there plays it like choosing it on
 * the phone.
 */
private const val MILLIS_PER_SECOND = 1000L

@OptIn(UnstableApi::class)
class QueueRulesPlayer(
    private val context: Context,
    private val player: Player,
    private val queuePlayer: QueuePlayer,
    private val repository: PodcastRepository,
    private val settingsPrefs: SettingsPrefs,
    private val scope: CoroutineScope,
    private val queueItem: (QueueEpisode) -> MediaItem,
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

    // The queue, and the playlist last made from it.
    private var queue: List<QueueEpisode> = emptyList()
    private var queueTimeline: QueueTimeline? = null

    // The Skip forward and Skip backward settings, for rewind and fast forward.
    private var settings = AppSettings()

    init {
        scope.launch { settingsPrefs.settings.collect { settings = it } }
        scope.launch { queuePlayer.startingEpisodeId.collect { report(fromPlayer = false) } }
        scope.launch {
            repository.queue.distinctUntilChanged(CarActions::sameCarQueue).collect {
                queue = it
                reportTimeline()
            }
        }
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

    /** The loaded episode, then the rest of the queue; empty while nothing is loaded. */
    override fun getCurrentTimeline(): Timeline {
        val loaded = super.getCurrentTimeline()
        val loadedEpisodeId = player.currentMediaItem?.mediaId?.toLongOrNull()
        if (loaded.isEmpty || loadedEpisodeId == null) return loaded
        val cached = queueTimeline
        if (cached != null && cached.loaded === loaded && cached.queue === queue) return cached
        val byId = queue.associateBy { it.episode.id }
        val queued = PlaybackRules.sessionQueue(loadedEpisodeId, queue.map { it.episode.id })
            .drop(1)
            .mapNotNull { byId[it] }
            .map(queueItem)
        return QueueTimeline(loaded, queue, queued).also { queueTimeline = it }
    }

    override fun getMediaItemCount(): Int = currentTimeline.windowCount

    override fun getMediaItemAt(index: Int): MediaItem = currentTimeline.getWindow(index, Timeline.Window()).mediaItem

    // Choosing an episode in the car's queue plays it. The loaded episode is the playlist's first item: it plays from
    // where it is, instead of going back to its start.
    override fun seekToDefaultPosition(mediaItemIndex: Int) {
        when (PlaybackRules.playlistChoice(mediaItemIndex, mediaItemCount)) {
            PlaylistChoice.PLAY_LOADED -> play()
            PlaylistChoice.PLAY_QUEUED -> if (!playQueued(mediaItemIndex)) super.seekToDefaultPosition(mediaItemIndex)
            PlaylistChoice.NONE -> super.seekToDefaultPosition(mediaItemIndex)
        }
    }

    // A position in the loaded episode is sought there.
    override fun seekTo(mediaItemIndex: Int, positionMs: Long) {
        val queued = PlaybackRules.playlistChoice(mediaItemIndex, mediaItemCount) == PlaylistChoice.PLAY_QUEUED
        if (!queued || !playQueued(mediaItemIndex)) super.seekTo(mediaItemIndex, positionMs)
    }

    // A queued episode in the playlist; false when the item isn't an episode.
    private fun playQueued(mediaItemIndex: Int): Boolean {
        val episodeId = currentTimeline.getWindow(mediaItemIndex, Timeline.Window()).mediaItem.mediaId.toLongOrNull()
            ?: return false
        scope.launch { queuePlayer.play(player, episodeId) }
        return true
    }

    // Rewind and fast forward from a headset or media keys skip by the Skip settings, like the Player's buttons and
    // the car's custom actions, instead of the player's fixed amounts.
    override fun getSeekBackIncrement(): Long = settings.skipBackSeconds * MILLIS_PER_SECOND

    override fun getSeekForwardIncrement(): Long = settings.skipForwardSeconds * MILLIS_PER_SECOND

    override fun seekBack() {
        if (player.mediaItemCount > 0) player.seekTo((player.currentPosition - seekBackIncrement).coerceAtLeast(0))
    }

    // Past the end, the episode ends.
    override fun seekForward() {
        if (player.mediaItemCount > 0) player.seekTo(player.currentPosition + seekForwardIncrement)
    }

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
        scope.launch { queuePlayer.nextFromSession(player) }
    }

    private fun previous() {
        scope.launch { queuePlayer.previousFromSession(player) }
    }

    // Paused from the notification, a headset or the car while an episode gets ready to play: it stays paused once
    // it's ready. Not the app's own pause, which stops the episode being replaced.
    private fun stopStartingIfFromOutside() {
        val session = session ?: return
        val controller = session.controllerForCurrentRequest ?: return
        if (controller.packageName != context.packageName || session.isMediaNotificationController(controller)) {
            queuePlayer.cancelStart()
        }
    }

    // The queue changed: the listeners get the new playlist. The player's own changes come with its events.
    private fun reportTimeline() {
        if (super.getCurrentTimeline().isEmpty) return
        val timeline = currentTimeline
        val changed = Player.Events(FlagSet.Builder().add(EVENT_TIMELINE_CHANGED).build())
        // A copy: a listener may remove itself.
        for (listener in listeners.keys.toList()) {
            listener.onTimelineChanged(timeline, TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
            listener.onEvents(this, changed)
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

        // The playlist is the queue, not the player's own.
        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            listener.onTimelineChanged(currentTimeline, reason)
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

/**
 * The session's playlist: [loaded], the player's own timeline with the loaded episode, then the [queued] episodes,
 * which aren't in the player, so their duration isn't known. [queue] is what it was made from.
 */
@OptIn(UnstableApi::class)
private class QueueTimeline(
    val loaded: Timeline,
    val queue: List<QueueEpisode>,
    private val queued: List<MediaItem>,
) : Timeline() {

    private companion object {
        // Periods of the queued episodes; the loaded episode's come from the player.
        const val QUEUED_PERIOD_UID_PREFIX = "queued:"
    }

    override fun getWindowCount(): Int = 1 + queued.size

    override fun getWindow(windowIndex: Int, window: Window, defaultPositionProjectionUs: Long): Window {
        if (windowIndex == 0) return loaded.getWindow(0, window, defaultPositionProjectionUs)
        val periodIndex = loaded.periodCount + windowIndex - 1
        return window.set(
            periodUid(windowIndex - 1),
            queued[windowIndex - 1],
            null,
            C.TIME_UNSET,
            C.TIME_UNSET,
            C.TIME_UNSET,
            false,
            false,
            null,
            0,
            C.TIME_UNSET,
            periodIndex,
            periodIndex,
            0,
        )
    }

    override fun getPeriodCount(): Int = loaded.periodCount + queued.size

    override fun getPeriod(periodIndex: Int, period: Period, setIds: Boolean): Period {
        if (periodIndex < loaded.periodCount) return loaded.getPeriod(periodIndex, period, setIds)
        val queuedIndex = periodIndex - loaded.periodCount
        val uid = periodUid(queuedIndex)
        return period.set(uid, uid, queuedIndex + 1, C.TIME_UNSET, 0)
    }

    override fun getIndexOfPeriod(uid: Any): Int {
        val index = loaded.getIndexOfPeriod(uid)
        if (index != C.INDEX_UNSET) return index
        val queuedIndex = queued.indices.firstOrNull { periodUid(it) == uid } ?: return C.INDEX_UNSET
        return loaded.periodCount + queuedIndex
    }

    override fun getUidOfPeriod(periodIndex: Int): Any =
        if (periodIndex < loaded.periodCount) loaded.getUidOfPeriod(periodIndex)
        else periodUid(periodIndex - loaded.periodCount)

    private fun periodUid(queuedIndex: Int): String = QUEUED_PERIOD_UID_PREFIX + queued[queuedIndex].mediaId
}
