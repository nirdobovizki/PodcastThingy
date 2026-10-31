package com.nbdtech.podcastthingy.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

/** An episode ready for the player: its media item and where to start. */
data class PlayableEpisode(val item: MediaItem, val positionMs: Long)

/**
 * Plays episodes on a [Player] following the queue rules. Used by the UI (through a media controller) and by the
 * playback service itself (when an episode finishes in the background, and for the car).
 */
class QueuePlayer(
    private val repository: PodcastRepository,
    private val prefs: PlaybackPrefs,
    private val coverUris: CoverUris,
) {

    companion object {
        // Marks the media item that shows an episode in an empty player while it's measured.
        private const val PLACEHOLDER_EXTRA = "placeholder"

        /** Whether [item] only shows its episode while it's measured, and can't be played as it is. */
        fun isPlaceholder(item: MediaItem?): Boolean =
            item?.mediaMetadata?.extras?.getBoolean(PLACEHOLDER_EXTRA) == true
    }

    // One episode loads at a time: loading can take seconds (estimating the loudness), and a second request for the
    // same episode meanwhile (Play tapped again) would load it again, jumping back to where it started. A request for
    // another episode stops the one getting ready, so it never plays.
    private val loads = EpisodeLoads()

    private val mutableLoadingEpisodeId = MutableStateFlow<Long?>(null)

    /** The episode being put in the player, while that takes a moment (estimating its loudness); else null. */
    val loadingEpisodeId: StateFlow<Long?> = mutableLoadingEpisodeId.asStateFlow()

    private val mutableStartingEpisodeId = MutableStateFlow<Long?>(null)

    /** The episode that plays as soon as it's in the player, while it gets there; else null. */
    val startingEpisodeId: StateFlow<Long?> = mutableStartingEpisodeId.asStateFlow()

    // The episode load is putting in the player, while it does.
    private var loadingForPlayerId: Long? = null

    // Next, Previous and Not interested from outside the app decide one press at a time (see sessionEpisodeId).
    private val sessionNavigation = Mutex()

    /** Plays the episode, from where it last stopped, and makes it the current episode. */
    suspend fun play(player: Player, episodeId: Long, recordHistory: Boolean = true) {
        mutableStartingEpisodeId.value = episodeId
        load(player, episodeId, recordHistory)
    }

    /** Paused from outside the app while an episode gets ready to play: it stays paused once it's ready. */
    fun cancelStart() {
        mutableStartingEpisodeId.value = null
    }

    /**
     * Played from outside the app while an episode is being put in the player: it plays once it's ready. False when
     * no episode is being put in the player.
     */
    fun startLoading(): Boolean {
        val episodeId = loadingForPlayerId ?: return false
        mutableStartingEpisodeId.value = episodeId
        return true
    }

    /**
     * Puts the episode in the player, paused at its saved position, unless it's already there. The episode it
     * replaces goes into the history Previous uses, unless [recordHistory] is false. Returns false when the episode
     * can't be played (it doesn't exist or isn't downloaded). The episode plays once it's there when it was asked to
     * play meanwhile (see [play]).
     */
    suspend fun load(player: Player, episodeId: Long, recordHistory: Boolean = true): Boolean {
        if (loadedEpisodeId(player) == episodeId.toString()) {
            // An episode getting ready meanwhile stops, and this one, still in the player, is the current one again.
            loads.request(episodeId)
            if (prefs.currentEpisodeId.first() != episodeId) prefs.setCurrentEpisodeId(episodeId)
            // Playing it failed (or it was stopped): it's tried again. While another episode got ready to play, the
            // session reported buffering, so the error is checked too.
            if (player.playbackState == Player.STATE_IDLE || player.playerError != null) player.prepare()
            playIfStarting(player, episodeId)
            return true
        }
        // The episode being replaced stops at once; the new one gets ready in silence, with the spinner showing, even
        // while it waits for an earlier one to finish loading.
        player.pause()
        mutableLoadingEpisodeId.value = episodeId
        loadingForPlayerId = episodeId
        try {
            val loaded = loads.run(episodeId) {
                // Loaded by an earlier request meanwhile.
                if (loadedEpisodeId(player) == episodeId.toString()) return@run true
                val currentEpisodeId = player.currentMediaItem?.mediaId?.toLongOrNull()
                val playable = prepare(currentEpisodeId, episodeId, recordHistory) { placeholder ->
                    showWhileMeasuring(player, placeholder)
                } ?: return@run false
                player.setMediaItem(playable.item, playable.positionMs)
                player.prepare()
                true
            } ?: false
            // Not when another episode was chosen while this one was getting ready.
            if (loaded && loads.isLatest(episodeId)) playIfStarting(player, episodeId)
            return loaded
        } finally {
            // A newer request keeps its spinner.
            mutableLoadingEpisodeId.compareAndSet(episodeId, null)
            if (loadingForPlayerId == episodeId) loadingForPlayerId = null
            mutableStartingEpisodeId.compareAndSet(episodeId, null)
            clearPlaceholder(player, episodeId)
        }
    }

    // The episode shows in the player while it's measured, in place of the episode it replaces: the car shows the
    // episode getting ready instead of the one before, and an empty player has no notification, so the playback
    // service couldn't be in the foreground meanwhile.
    private fun showWhileMeasuring(player: Player, placeholder: PlayableEpisode) {
        player.setMediaItem(placeholder.item, placeholder.positionMs)
    }

    // The episode didn't get ready (another one was chosen, or it can't be played): the player is empty.
    private fun clearPlaceholder(player: Player, episodeId: Long) {
        val item = player.currentMediaItem
        if (isPlaceholder(item) && item?.mediaId == episodeId.toString()) player.clearMediaItems()
    }

    private fun playIfStarting(player: Player, episodeId: Long) {
        if (mutableStartingEpisodeId.value != episodeId) return
        player.play()
        mutableStartingEpisodeId.compareAndSet(episodeId, null)
    }

    // The episode in the player, unless it's only shown there while it's measured.
    private fun loadedEpisodeId(player: Player): String? =
        player.currentMediaItem?.takeUnless { isPlaceholder(it) }?.mediaId

    /**
     * The episode as a media item at its saved position, made the current episode, for when Media3 puts it in
     * [player] itself (the car choosing an episode, or resuming playback). Like [load], the episode in the player
     * stops at once and the spinner shows while it gets ready, one load at a time, and a play from outside the app
     * meanwhile waits for it. The episode it replaces goes into
     * the history Previous uses unless [recordHistory] is false. Null when the episode can't be played, or another
     * episode was asked for meanwhile. The episode already in the player goes on from where it is.
     */
    suspend fun prepareForSession(player: Player, episodeId: Long, recordHistory: Boolean): PlayableEpisode? {
        val loaded = player.currentMediaItem
        if (loaded != null && loadedEpisodeId(player) == episodeId.toString()) {
            // As in [load]: an episode getting ready meanwhile stops, and this one is the current one again. Its saved
            // position can be seconds old.
            loads.request(episodeId)
            if (prefs.currentEpisodeId.first() != episodeId) prefs.setCurrentEpisodeId(episodeId)
            return PlayableEpisode(loaded, player.currentPosition)
        }
        player.pause()
        mutableLoadingEpisodeId.value = episodeId
        loadingForPlayerId = episodeId
        // The car asked to play it, which Media3 does once it's in the player: meanwhile the car shows it getting
        // ready to play.
        mutableStartingEpisodeId.value = episodeId
        var playable: PlayableEpisode? = null
        try {
            playable = loads.run(episodeId) {
                prepare(player.currentMediaItem?.mediaId?.toLongOrNull(), episodeId, recordHistory) { placeholder ->
                    showWhileMeasuring(player, placeholder)
                }
            }
            return playable
        } finally {
            // A newer request keeps its spinner.
            mutableLoadingEpisodeId.compareAndSet(episodeId, null)
            if (loadingForPlayerId == episodeId) loadingForPlayerId = null
            // Media3 plays it or not, as it was asked.
            mutableStartingEpisodeId.compareAndSet(episodeId, null)
            // Media3 replaces the placeholder with the episode it gets.
            if (playable == null) clearPlaceholder(player, episodeId)
        }
    }

    /**
     * The episode as a media item at its saved position, made the current episode. [currentEpisodeId] is the
     * episode it replaces, which goes into the history Previous uses unless [recordHistory] is false. Null when the
     * episode can't be played. An episode that isn't measured yet is given to [onMeasuring] first, as a placeholder
     * that can't be played.
     */
    private suspend fun prepare(
        currentEpisodeId: Long?,
        episodeId: Long,
        recordHistory: Boolean,
        onMeasuring: (PlayableEpisode) -> Unit = {},
    ): PlayableEpisode? {
        val episode = repository.episodeWithPodcast(episodeId) ?: return null
        if (episode.episode.filePath == null) return null
        // Made the current episode first, so the Player shows it while its loudness is measured.
        val replaced = currentEpisodeId ?: prefs.currentEpisodeId.first()
        if (recordHistory && replaced != null && replaced != episodeId) repository.addToHistory(replaced)
        prefs.setCurrentEpisodeId(episodeId)
        // Not measured yet: measured now, from its start, so it doesn't play at its own level.
        val loudness = episode.episode.loudnessLufs ?: run {
            mediaItem(episode, loudnessLufs = null, placeholder = true)
                ?.let { onMeasuring(PlayableEpisode(it, episode.episode.positionMs)) }
            repository.estimateLoudness(episode.episode)
        }
        val item = mediaItem(episode, loudness) ?: return null
        return PlayableEpisode(item, episode.episode.positionMs)
    }

    /** Next: the current episode stays queued, pushed down, and the next one plays. */
    suspend fun next(player: Player, currentEpisodeId: Long) {
        val nextEpisodeId = repository.skipToNext(currentEpisodeId) ?: return
        play(player, nextEpisodeId)
    }

    /** The episode finished, or not interested: it's marked played and the next one plays. */
    suspend fun finish(player: Player, episodeId: Long) {
        playAfterFinishing(player, markFinished(episodeId))
    }

    // Returns the episode that plays next, already the current one, so the Player goes straight to it.
    private suspend fun markFinished(episodeId: Long): Long? {
        val nextEpisodeId = repository.finishEpisode(episodeId)
        repository.addToHistory(episodeId)
        return nextEpisodeId
    }

    private suspend fun playAfterFinishing(player: Player, nextEpisodeId: Long?) {
        if (nextEpisodeId != null) {
            play(player, nextEpisodeId, recordHistory = false)
        } else {
            // The queue is empty.
            player.stop()
            player.clearMediaItems()
        }
    }

    /** Previous: the previously played episode comes back to the top of the queue and plays. */
    suspend fun previous(player: Player, currentEpisodeId: Long?) {
        val previousEpisodeId = repository.previousEpisode(currentEpisodeId) ?: return
        play(player, previousEpisodeId, recordHistory = false)
    }

    /** Next from the car, the notification or a headset, from the episode in [player] (see [sessionEpisodeId]). */
    suspend fun nextFromSession(player: Player) {
        val nextEpisodeId = sessionNavigation.withLock {
            val currentEpisodeId = sessionEpisodeId(player) ?: return
            repository.skipToNext(currentEpisodeId)
        } ?: return
        play(player, nextEpisodeId)
    }

    /** Previous from the car, the notification or a headset, from the episode in [player] (see [sessionEpisodeId]). */
    suspend fun previousFromSession(player: Player) {
        val previousEpisodeId = sessionNavigation.withLock {
            repository.previousEpisode(sessionEpisodeId(player))
        } ?: return
        play(player, previousEpisodeId, recordHistory = false)
    }

    /** Not interested from the car, for the episode in [player] (see [sessionEpisodeId]). */
    suspend fun notInterestedFromSession(player: Player) {
        val nextEpisodeId = sessionNavigation.withLock {
            markFinished(sessionEpisodeId(player) ?: return)
        }
        playAfterFinishing(player, nextEpisodeId)
    }

    // What Next, Previous and Not interested from outside the app act on: the episode being put in the player, the
    // one the press before asked for, else the episode in it, else the Player's episode. Pressed again before the
    // next episode is in the player, they go on from it instead of from the episode it replaces. Called with
    // [sessionNavigation] held: the press before starts loading its episode as soon as it lets go, before the next
    // press gets it.
    private suspend fun sessionEpisodeId(player: Player): Long? =
        loadingForPlayerId
            ?: player.currentMediaItem?.mediaId?.toLongOrNull()
            ?: repository.playerEpisode.first()?.episode?.id

    private fun mediaItem(item: QueueEpisode, loudnessLufs: Double?, placeholder: Boolean = false): MediaItem? {
        val episode = item.episode
        val filePath = episode.filePath ?: return null
        // The playback service sets the volume from it, for Normalize volume.
        val extras = Bundle()
        loudnessLufs?.let { extras.putDouble(Normalization.LOUDNESS_EXTRA, it) }
        if (placeholder) extras.putBoolean(PLACEHOLDER_EXTRA, true)
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(item.podcastTitle)
            .setArtworkUri(coverUris.of(item))
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId(episode.id.toString())
            .setUri(File(filePath).toUri())
            .setMediaMetadata(metadata)
            .build()
    }
}
