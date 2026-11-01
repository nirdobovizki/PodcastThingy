package com.nbdtech.podcastthingy.playback

import android.content.Context
import android.os.Bundle
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.settings.AppSettings
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * What the car browses and plays (spec: Queue, Android Auto): a single Queue list, in playback order, read-only.
 * Choosing an episode plays it with the Player's rules; resuming playback (the car connecting, a headset's play
 * button) plays the Player's episode. The Player's extra buttons are custom actions, in the order the Android Auto
 * priority setting gives them.
 */
@OptIn(UnstableApi::class)
class CarLibrary(
    private val context: Context,
    private val player: Player,
    private val queuePlayer: QueuePlayer,
    private val repository: PodcastRepository,
    private val settingsPrefs: SettingsPrefs,
    private val playbackPrefs: PlaybackPrefs,
    private val coverUris: CoverUris,
    private val scope: CoroutineScope,
) : MediaLibrarySession.Callback {

    companion object {
        const val ROOT_ID = "root"
        const val QUEUE_ID = "queue"
        private const val COMMAND_PREFIX = "com.nbdtech.podcastthingy.car."
        private const val MILLIS_PER_SECOND = 1000L
    }

    private val commands = CarAction.entries.associateWith { SessionCommand(COMMAND_PREFIX + it.name, Bundle.EMPTY) }

    // The custom action buttons as they are now; they change with the settings and the speed.
    private var buttons: List<CommandButton> = emptyList()
    private var settings = AppSettings()

    // When the car last connected, and whether its resume request since then was ignored, for telling its own resume
    // request from the driver's.
    private var carConnectedAt = 0L
    private var carPlayIgnored = false

    // The car's connections now, and when one last ended, for telling the car connecting from it reconnecting.
    private val carControllers = mutableSetOf<MediaSession.ControllerInfo>()
    private var carLeftAt: Long? = null

    // Podcasts whose cover was asked to be saved (see saveMissingCovers).
    private val coversRequested = mutableSetOf<Long>()

    /** Keeps the custom actions up to date with the settings and the playback speed. */
    fun start(session: MediaLibrarySession) {
        scope.launch {
            combine(settingsPrefs.settings, playbackPrefs.speed) { settings, speed -> settings to speed }
                .collect { (newSettings, speed) ->
                    settings = newSettings
                    buttons = buttonsFor(newSettings, speed)
                    session.setMediaButtonPreferences(buttons)
                }
        }
    }

    override fun onConnect(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): MediaSession.ConnectionResult {
        val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
        commands.values.forEach { sessionCommands.add(it) }
        return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
            .setAvailableSessionCommands(sessionCommands.build())
            .setMediaButtonPreferences(buttons)
            .build()
    }

    /**
     * The car connected (spec: Android Auto): the Player's episode is loaded where it stopped, and plays when
     * Auto-play on Android Auto is on, or stays paused when it's off, whatever was playing when the car disconnected.
     * Not when the car, already connected, connects again (see [CarActions.carConnecting]).
     */
    override fun onPostConnect(session: MediaSession, controller: MediaSession.ControllerInfo) {
        if (!CarActions.isCar(controller.packageName)) return
        val otherCarControllers = carControllers.size
        carControllers.add(controller)
        val now = SystemClock.elapsedRealtime()
        if (!CarActions.carConnecting(otherCarControllers, carLeftAt?.let { now - it })) return
        carConnectedAt = now
        carPlayIgnored = false
        scope.launch {
            val episodeId = repository.playerEpisode.first()?.episode?.id ?: return@launch
            if (!queuePlayer.load(player, episodeId, recordHistory = false)) return@launch
            coverUris.grantTo(controller.packageName, player.currentMediaItem?.mediaMetadata?.artworkUri)
            if (settingsPrefs.settings.first().autoPlayOnAndroidAuto) player.play() else player.pause()
        }
    }

    override fun onDisconnected(session: MediaSession, controller: MediaSession.ControllerInfo) {
        if (carControllers.remove(controller)) carLeftAt = SystemClock.elapsedRealtime()
    }

    // With Auto-play on Android Auto off, the car's own attempt to resume right after connecting is ignored.
    override fun onPlayerCommandRequest(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        playerCommand: Int,
    ): Int {
        val ignore = CarActions.isCar(controller.packageName) &&
            playerCommand == Player.COMMAND_PLAY_PAUSE &&
            CarActions.ignorePlay(
                settings.autoPlayOnAndroidAuto,
                SystemClock.elapsedRealtime() - carConnectedAt,
                player.isPlaying,
                carPlayIgnored,
            )
        if (ignore) carPlayIgnored = true
        return if (ignore) SessionError.ERROR_NOT_SUPPORTED else SessionResult.RESULT_SUCCESS
    }

    override fun onCustomCommand(
        session: MediaSession,
        controller: MediaSession.ControllerInfo,
        customCommand: SessionCommand,
        args: Bundle,
    ): ListenableFuture<SessionResult> {
        val action = commands.entries.firstOrNull { it.value == customCommand }?.key
            ?: return Futures.immediateFuture(SessionResult(SessionError.ERROR_NOT_SUPPORTED))
        when (action) {
            CarAction.SKIP_BACK -> {
                if (player.mediaItemCount > 0) {
                    val back = settings.skipBackSeconds * MILLIS_PER_SECOND
                    player.seekTo((player.currentPosition - back).coerceAtLeast(0))
                }
            }
            CarAction.SKIP_FORWARD -> {
                if (player.mediaItemCount > 0) {
                    player.seekTo(player.currentPosition + settings.skipForwardSeconds * MILLIS_PER_SECOND)
                }
            }
            CarAction.SPEED -> scope.launch {
                val speed = PlaybackRules.nextSpeed(playbackPrefs.speed.first())
                player.setPlaybackSpeed(speed)
                playbackPrefs.setSpeed(speed)
            }
            CarAction.NOT_INTERESTED -> scope.launch { queuePlayer.notInterestedFromSession(player) }
        }
        return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
    }

    // In the overflow slots, so the car keeps its own previous and next buttons.
    private fun buttonsFor(settings: AppSettings, speed: Float): List<CommandButton> =
        CarActions.order(settings.androidAutoPriority).map { action ->
            val builder = when (action) {
                CarAction.SKIP_BACK -> CommandButton.Builder(CommandButton.ICON_SKIP_BACK)
                    .setDisplayName(context.getString(R.string.skip_back, settings.skipBackSeconds))
                CarAction.SKIP_FORWARD -> CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD)
                    .setDisplayName(context.getString(R.string.skip_forward, settings.skipForwardSeconds))
                CarAction.SPEED -> speedButton(speed)
                    .setDisplayName(context.getString(R.string.playback_speed, PlaybackRules.speedLabel(speed)))
                CarAction.NOT_INTERESTED -> CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                    .setCustomIconResId(R.drawable.ic_car_not_interested)
                    .setDisplayName(context.getString(R.string.not_interested))
            }
            builder.setSessionCommand(commands.getValue(action)).setSlots(CommandButton.SLOT_OVERFLOW).build()
        }

    private fun speedButton(speed: Float): CommandButton.Builder {
        val icon = CarActions.speedIcon(speed) ?: return CommandButton.Builder(CommandButton.ICON_PLAYBACK_SPEED)
        return CommandButton.Builder(CommandButton.ICON_UNDEFINED).setCustomIconResId(icon)
    }

    override fun onGetLibraryRoot(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<MediaItem>> = Futures.immediateFuture(LibraryResult.ofItem(rootItem(), params))

    override fun onGetChildren(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        parentId: String,
        page: Int,
        pageSize: Int,
        params: LibraryParams?,
    ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> = future {
        when (parentId) {
            ROOT_ID -> LibraryResult.ofItemList(listOf(queueFolder()), params)
            QUEUE_ID -> {
                val items = repository.queue.first().map { episodeItem(it, browser.packageName) }
                LibraryResult.ofItemList(items, params)
            }
            else -> LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }
    }

    override fun onGetItem(
        session: MediaLibrarySession,
        browser: MediaSession.ControllerInfo,
        mediaId: String,
    ): ListenableFuture<LibraryResult<MediaItem>> = future {
        val episodeId = mediaId.toLongOrNull()
        val episode = episodeId?.let { id -> repository.queue.first().firstOrNull { it.episode.id == id } }
        when {
            mediaId == ROOT_ID -> LibraryResult.ofItem(rootItem(), null)
            mediaId == QUEUE_ID -> LibraryResult.ofItem(queueFolder(), null)
            episode != null -> LibraryResult.ofItem(episodeItem(episode, browser.packageName), null)
            else -> LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }
    }

    /**
     * The phone's own player sets complete media items, which pass through. The car sends only the chosen
     * episode's id: it plays like choosing it on the phone.
     */
    override fun onSetMediaItems(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
        mediaItems: MutableList<MediaItem>,
        startIndex: Int,
        startPositionMs: Long,
    ): ListenableFuture<MediaItemsWithStartPosition> {
        if (mediaItems.all { it.localConfiguration != null }) {
            return Futures.immediateFuture(MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs))
        }
        val chosen = mediaItems.getOrNull(startIndex.coerceAtLeast(0))
        val episodeId = chosen?.mediaId?.toLongOrNull()
            ?: return Futures.immediateFailedFuture(UnsupportedOperationException("No episode to play"))
        return future {
            playable(queuePlayer.prepareForSession(player, episodeId, recordHistory = true), controller.packageName)
        }
    }

    /** The car or a headset asks to play with nothing loaded: the Player's episode, where it stopped. */
    override fun onPlaybackResumption(
        mediaSession: MediaSession,
        controller: MediaSession.ControllerInfo,
    ): ListenableFuture<MediaItemsWithStartPosition> = future {
        val episodeId = repository.playerEpisode.first()?.episode?.id
            ?: throw UnsupportedOperationException("Nothing to play")
        playable(queuePlayer.prepareForSession(player, episodeId, recordHistory = false), controller.packageName)
    }

    private fun playable(playable: PlayableEpisode?, packageName: String): MediaItemsWithStartPosition {
        if (playable == null) throw UnsupportedOperationException("The episode can't be played")
        coverUris.grantTo(packageName, playable.item.mediaMetadata.artworkUri)
        return MediaItemsWithStartPosition(listOf(playable.item), 0, playable.positionMs)
    }

    private fun rootItem(): MediaItem = folder(ROOT_ID, context.getString(R.string.app_name))

    private fun queueFolder(): MediaItem = folder(QUEUE_ID, context.getString(R.string.queue))

    private fun folder(id: String, title: String): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                .build(),
        )
        .build()

    /**
     * Saves the covers the car can't show yet (see [CarActions.coversToSave]), each once while the service runs. A
     * saved cover changes the queue, which the car then gets again.
     */
    fun saveMissingCovers(queue: List<QueueEpisode>) {
        for (podcastId in CarActions.coversToSave(queue)) {
            if (coversRequested.add(podcastId)) scope.launch { repository.refreshPodcastCover(podcastId) }
        }
    }

    /** A row of the session's playlist, which the car shows as its queue: like a row of the Queue list. */
    fun sessionQueueItem(item: QueueEpisode): MediaItem = episodeItem(item, CarActions.ANDROID_AUTO_PACKAGE)

    // A queue row in the car: cover, episode and podcast.
    private fun episodeItem(item: QueueEpisode, packageName: String): MediaItem {
        val cover = coverUris.of(item)
        coverUris.grantTo(packageName, cover)
        return MediaItem.Builder()
            .setMediaId(item.episode.id.toString())
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(item.episode.title)
                    .setArtist(item.podcastTitle)
                    .setArtworkUri(cover)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                    .build(),
            )
            .build()
    }

    // Runs [block] in the service's scope and hands Media3 its result, or its failure.
    private fun <T> future(block: suspend () -> T): ListenableFuture<T> {
        val result = SettableFuture.create<T>()
        scope.launch {
            try {
                result.set(block())
            } catch (e: CancellationException) {
                result.cancel(false)
                throw e
            } catch (e: Exception) {
                result.setException(e)
            }
        }
        return result
    }
}
