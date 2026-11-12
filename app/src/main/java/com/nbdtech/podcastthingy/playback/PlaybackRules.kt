package com.nbdtech.podcastthingy.playback

import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import java.util.Locale

/** Why the Player shows an error in place of its controls. */
enum class PlayerProblem { MISSING_FILE, CANT_PLAY }

/** What the player does when the episode in it left the queue. */
sealed interface PlayerUpdate {
    /** Another episode goes into the player, and plays if [play]. */
    data class Replace(val episodeId: Long, val play: Boolean) : PlayerUpdate

    /** The queue is empty: the player stops and empties. */
    data object Stop : PlayerUpdate
}

/** Which cover the media session sends as an image with the episode. */
enum class SessionCover { APP_COVER, EMBEDDED_COVER, NONE }

/** What choosing an item in the media session's playlist (the car's queue) does. */
enum class PlaylistChoice {
    /** The loaded episode, the playlist's first item: it plays from where it is, not from its start. */
    PLAY_LOADED,

    /** A queued episode: it plays like choosing it on the phone. */
    PLAY_QUEUED,

    /** Not in the playlist: left to the player. */
    NONE,
}

/** The playback state of a player, as the media session reports it. */
data class SessionPlayback(val playWhenReady: Boolean, @Player.State val playbackState: Int, val isPlaying: Boolean)

object PlaybackRules {

    /** The speed button cycles through these; the speed is global, not per podcast. */
    val SPEEDS = listOf(1f, 1.5f, 2f, 2.5f, 3f)

    const val NORMAL_SPEED = 1f

    private const val MILLIS_PER_SECOND = 1000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val SECONDS_PER_HOUR = 3600L

    // The errors that say the episode's file itself can't be played: it's gone, or it isn't audio the player reads.
    private val FILE_ERRORS = setOf(
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
    )

    /** The speed after [speed]; after the fastest it goes back to normal, as does a speed not in the list. */
    fun nextSpeed(speed: Float): Float {
        val index = SPEEDS.indexOf(speed)
        if (index < 0) return NORMAL_SPEED
        return SPEEDS[(index + 1) % SPEEDS.size]
    }

    /** "1", "1.25", "1.5": the speed without a trailing ".0". */
    fun speedLabel(speed: Float): String =
        if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()

    /** "m:ss" under an hour, "h:mm:ss" from an hour. */
    fun formatTime(millis: Long): String {
        val totalSeconds = maxOf(millis, 0L) / MILLIS_PER_SECOND
        val hours = totalSeconds / SECONDS_PER_HOUR
        val minutes = totalSeconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
        val seconds = totalSeconds % SECONDS_PER_MINUTE
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    fun remaining(positionMs: Long, durationMs: Long): Long = maxOf(durationMs - positionMs, 0L)

    /**
     * The error the Player shows for its episode, or null when it can play. A missing file is the likelier cause when
     * playing failed too, and its message says what to do.
     */
    fun problem(fileMissing: Boolean, playFailed: Boolean): PlayerProblem? = when {
        fileMissing -> PlayerProblem.MISSING_FILE
        playFailed -> PlayerProblem.CANT_PLAY
        else -> null
    }

    /**
     * The episode in the player left the queue without finishing (deleted from the Queue, skipped with its podcast,
     * marked played, unsubscribed): like Not interested, the queue's top takes its place, playing if it was [playing].
     * Null while the loaded episode is still queued, or nothing is loaded.
     */
    fun afterQueueChange(loadedEpisodeId: Long?, queue: List<Long>, playing: Boolean): PlayerUpdate? {
        if (loadedEpisodeId == null || loadedEpisodeId in queue) return null
        val top = queue.firstOrNull() ?: return PlayerUpdate.Stop
        return PlayerUpdate.Replace(top, playing)
    }

    /**
     * Whether an episode that failed to play with [errorCode] (a [PlaybackException] error code) is skipped like
     * Next (spec: Missing episode file). Only [inCar], where the driver can't use the Player's error actions; only
     * for an episode asked to play ([playing]), since the car connecting loads one without playing it; only when the
     * file itself is the problem; and not when the episode before was skipped the same way ([skippedLast]), so a
     * queue of files that can't play stops instead of going round.
     */
    fun skipsAfterError(errorCode: Int, inCar: Boolean, playing: Boolean, skippedLast: Boolean): Boolean =
        inCar && playing && !skippedLast && errorCode in FILE_ERRORS

    /**
     * Undo put [restoredEpisodeId] back in the queue at [position] (spec: Queue, Actions). Back on top, it's the
     * current episode again, so it takes the place of the episode that went into the player when it was removed,
     * playing if that one is [playing]. Null when it went back further down, when nothing is loaded, or when it's
     * still the loaded episode.
     */
    fun afterUndoRemove(
        restoredEpisodeId: Long,
        position: Int,
        loadedEpisodeId: Long?,
        playing: Boolean,
    ): PlayerUpdate.Replace? {
        if (position != 0 || loadedEpisodeId == null || loadedEpisodeId == restoredEpisodeId) return null
        return PlayerUpdate.Replace(restoredEpisodeId, playing)
    }

    /**
     * Whether the playback service keeps running when the app is swiped away: while an episode plays, or while one
     * is [loading] (it pauses the episode before it, and plays once it's ready).
     */
    fun keepServiceWhenAppRemoved(playWhenReady: Boolean, hasEpisode: Boolean, loading: Boolean): Boolean =
        loading || (playWhenReady && hasEpisode)

    /**
     * The episodes the media session lists as its playlist, which the car shows as its queue: the loaded episode
     * first, as the Player shows it, then the rest of the queue in order.
     */
    fun sessionQueue(loadedEpisodeId: Long, queue: List<Long>): List<Long> =
        listOf(loadedEpisodeId) + queue.filter { it != loadedEpisodeId }

    /**
     * What choosing the item at [mediaItemIndex] in the media session's playlist of [playlistSize] items does (spec:
     * Queue, Android Auto: tapping an episode in the car's queue plays it). The car asks to play the chosen item from
     * its default position, which for the loaded episode would be its start.
     */
    fun playlistChoice(mediaItemIndex: Int, playlistSize: Int): PlaylistChoice = when {
        mediaItemIndex !in 0 until playlistSize -> PlaylistChoice.NONE
        mediaItemIndex == 0 -> PlaylistChoice.PLAY_LOADED
        else -> PlaylistChoice.PLAY_QUEUED
    }

    /**
     * The cover the media session sends as an image: the app's own, the one the car also loads from the link it
     * gets, else one embedded in the episode's audio file. An embedded cover can differ from the app's, or fail to
     * load, which left some cars' small side window gray.
     */
    fun sessionCover(hasAppCover: Boolean, hasEmbeddedCover: Boolean): SessionCover = when {
        hasAppCover -> SessionCover.APP_COVER
        hasEmbeddedCover -> SessionCover.EMBEDDED_COVER
        else -> SessionCover.NONE
    }

    /**
     * What the media session reports for [player]. While an episode gets ready to play ([starting]), it's buffering
     * and about to play, so Media3 keeps the playback service in the foreground: the app may be in the background by
     * the time it plays, when Android no longer lets it start a foreground service. An episode shown in the player
     * only while it's measured ([placeholder]) is buffering too: it can't play as it is.
     */
    fun sessionPlayback(player: SessionPlayback, starting: Boolean, placeholder: Boolean): SessionPlayback = when {
        starting -> SessionPlayback(playWhenReady = true, playbackState = Player.STATE_BUFFERING, isPlaying = false)
        placeholder -> player.copy(playbackState = Player.STATE_BUFFERING, isPlaying = false)
        else -> player
    }
}
