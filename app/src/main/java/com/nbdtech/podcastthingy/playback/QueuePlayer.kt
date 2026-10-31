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

    // One episode loads at a time: loading can take seconds (estimating the loudness), and a second request for the
    // same episode meanwhile (Play tapped again) would load it again, jumping back to where it started. A request for
    // another episode stops the one getting ready, so it never plays.
    private val loads = EpisodeLoads()

    private val mutableLoadingEpisodeId = MutableStateFlow<Long?>(null)

    /** The episode being put in the player, while that takes a moment (estimating its loudness); else null. */
    val loadingEpisodeId: StateFlow<Long?> = mutableLoadingEpisodeId.asStateFlow()

    /** Plays the episode, from where it last stopped, and makes it the current episode. */
    suspend fun play(player: Player, episodeId: Long, recordHistory: Boolean = true) {
        // Not when another episode was chosen while this one was getting ready.
        if (load(player, episodeId, recordHistory) && loads.isLatest(episodeId)) player.play()
    }

    /**
     * Puts the episode in the player, paused at its saved position, unless it's already there. The episode it
     * replaces goes into the history Previous uses, unless [recordHistory] is false. Returns false when the episode
     * can't be played (it doesn't exist or isn't downloaded).
     */
    suspend fun load(player: Player, episodeId: Long, recordHistory: Boolean = true): Boolean {
        if (player.currentMediaItem?.mediaId == episodeId.toString()) {
            // An episode getting ready meanwhile stops, and this one, still in the player, is the current one again.
            loads.request(episodeId)
            if (prefs.currentEpisodeId.first() != episodeId) prefs.setCurrentEpisodeId(episodeId)
            // Playing it failed (or it was stopped): it's tried again.
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            return true
        }
        // The episode being replaced stops at once; the new one gets ready in silence, with the spinner showing, even
        // while it waits for an earlier one to finish loading.
        player.pause()
        mutableLoadingEpisodeId.value = episodeId
        try {
            return loads.run(episodeId) {
                // Loaded by an earlier request meanwhile.
                if (player.currentMediaItem?.mediaId == episodeId.toString()) return@run true
                val playable = prepare(player.currentMediaItem?.mediaId?.toLongOrNull(), episodeId, recordHistory)
                    ?: return@run false
                player.setMediaItem(playable.item, playable.positionMs)
                player.prepare()
                true
            } ?: false
        } finally {
            // A newer request keeps its spinner.
            mutableLoadingEpisodeId.compareAndSet(episodeId, null)
        }
    }

    /**
     * The episode as a media item at its saved position, made the current episode, for when Media3 puts it in
     * [player] itself (the car choosing an episode, or resuming playback). Like [load], the episode in the player
     * stops at once and the spinner shows while it gets ready, one load at a time. The episode it replaces goes into
     * the history Previous uses unless [recordHistory] is false. Null when the episode can't be played, or another
     * episode was asked for meanwhile.
     */
    suspend fun prepareForSession(player: Player, episodeId: Long, recordHistory: Boolean): PlayableEpisode? {
        player.pause()
        mutableLoadingEpisodeId.value = episodeId
        try {
            return loads.run(episodeId) {
                prepare(player.currentMediaItem?.mediaId?.toLongOrNull(), episodeId, recordHistory)
            }
        } finally {
            // A newer request keeps its spinner.
            mutableLoadingEpisodeId.compareAndSet(episodeId, null)
        }
    }

    /**
     * The episode as a media item at its saved position, made the current episode. [currentEpisodeId] is the
     * episode it replaces, which goes into the history Previous uses unless [recordHistory] is false. Null when the
     * episode can't be played.
     */
    private suspend fun prepare(currentEpisodeId: Long?, episodeId: Long, recordHistory: Boolean): PlayableEpisode? {
        val episode = repository.episodeWithPodcast(episodeId) ?: return null
        if (episode.episode.filePath == null) return null
        // Made the current episode first, so the Player shows it while its loudness is measured.
        val replaced = currentEpisodeId ?: prefs.currentEpisodeId.first()
        if (recordHistory && replaced != null && replaced != episodeId) repository.addToHistory(replaced)
        prefs.setCurrentEpisodeId(episodeId)
        // Not measured yet: measured now, from its start, so it doesn't play at its own level.
        val loudness = episode.episode.loudnessLufs ?: repository.estimateLoudness(episode.episode)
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
        // The next episode is already the current one, so the Player goes straight to it.
        val nextEpisodeId = repository.finishEpisode(episodeId)
        repository.addToHistory(episodeId)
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

    private fun mediaItem(item: QueueEpisode, loudnessLufs: Double?): MediaItem? {
        val episode = item.episode
        val filePath = episode.filePath ?: return null
        // The playback service sets the volume from it, for Normalize volume.
        val extras = Bundle()
        loudnessLufs?.let { extras.putDouble(Normalization.LOUDNESS_EXTRA, it) }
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
