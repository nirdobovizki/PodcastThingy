package com.nbdtech.podcastthingy.playback

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import kotlinx.coroutines.flow.first
import java.io.File

/**
 * Plays episodes on a [Player] following the queue rules. Used by the UI (through a media controller) and by the
 * playback service itself (when an episode finishes in the background).
 */
class QueuePlayer(private val repository: PodcastRepository, private val prefs: PlaybackPrefs) {

    /** Plays the episode, from where it last stopped, and makes it the current episode. */
    suspend fun play(player: Player, episodeId: Long, recordHistory: Boolean = true) {
        if (load(player, episodeId, recordHistory)) player.play()
    }

    /**
     * Puts the episode in the player, paused at its saved position, unless it's already there. The episode it
     * replaces goes into the history Previous uses, unless [recordHistory] is false. Returns false when the episode
     * can't be played (it doesn't exist or isn't downloaded).
     */
    suspend fun load(player: Player, episodeId: Long, recordHistory: Boolean = true): Boolean {
        if (player.currentMediaItem?.mediaId == episodeId.toString()) return true
        val episode = repository.episodeWithPodcast(episodeId) ?: return false
        // Not measured yet: a quick estimate from its start, so it doesn't play at its own level.
        val loudness = episode.episode.loudnessLufs ?: repository.estimateLoudness(episode.episode)
        val item = mediaItem(episode, loudness) ?: return false
        val replaced = player.currentMediaItem?.mediaId?.toLongOrNull() ?: prefs.currentEpisodeId.first()
        if (recordHistory && replaced != null && replaced != episodeId) repository.addToHistory(replaced)
        player.setMediaItem(item, episode.episode.positionMs)
        player.prepare()
        prefs.setCurrentEpisodeId(episodeId)
        return true
    }

    /** Next: the current episode stays queued, pushed down, and the next one plays. */
    suspend fun next(player: Player, currentEpisodeId: Long) {
        val nextEpisodeId = repository.skipToNext(currentEpisodeId) ?: return
        play(player, nextEpisodeId)
    }

    /** The episode finished, or not interested: it's marked played and the next one plays. */
    suspend fun finish(player: Player, episodeId: Long) {
        val nextEpisodeId = repository.finishEpisode(episodeId)
        if (nextEpisodeId != null) {
            play(player, nextEpisodeId)
        } else {
            // The queue is empty.
            repository.addToHistory(episodeId)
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
            .setArtworkUri(coverUri(item))
            .setExtras(extras)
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
}
