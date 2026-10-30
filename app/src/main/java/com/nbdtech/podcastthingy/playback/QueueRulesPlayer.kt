package com.nbdtech.podcastthingy.playback

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.nbdtech.podcastthingy.data.PodcastRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * The player as the media session shows it: previous and next (from the car, the notification, the lock screen or a
 * headset) follow the Player's rules (step 9) instead of moving within a playlist, and are always offered.
 */
@OptIn(UnstableApi::class)
class QueueRulesPlayer(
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
}
