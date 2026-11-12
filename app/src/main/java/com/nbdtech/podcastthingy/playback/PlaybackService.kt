package com.nbdtech.podcastthingy.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.car.app.connection.CarConnection
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.nbdtech.podcastthingy.MainActivity
import com.nbdtech.podcastthingy.PodcastThingyApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Plays episodes. The media session gives the notification, lock-screen, headset and Android Auto controls; audio
// focus pauses playback during phone calls. The playback position is saved regularly so a killed app resumes where it
// stopped. As a media library service it also gives Android Auto the Queue to browse.
class PlaybackService : MediaLibraryService() {

    private companion object {
        const val SEEK_BACK_MILLIS = 10_000L
        const val SEEK_FORWARD_MILLIS = 30_000L
        const val SAVE_POSITION_EVERY_MILLIS = 5_000L

        // Saved covers are often thousands of pixels wide; the session's cover image doesn't need more than this.
        const val COVER_IMAGE_MAX_PIXELS = 1024
    }

    private val scope = MainScope()
    private var session: MediaLibrarySession? = null
    private var savePositionJob: Job? = null
    private val normalizer = NormalizingAudioProcessor()
    private var normalizeVolume = false

    // Android Auto's connection, observed while the service runs, and the type it last reported.
    private var carConnection: LiveData<Int>? = null
    private var carConnectionObserver: Observer<Int>? = null
    private var carConnectionType: Int? = null

    // Whether the episode before this one was skipped because its file couldn't be played (see onPlayerError).
    private var skippedAfterError = false

    // Adding the normalizer to the player's audio pipeline uses Media3's unstable API.
    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val app = application as PodcastThingyApp
        val speechAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val player = ExoPlayer.Builder(this, NormalizingRenderersFactory(this, normalizer))
            // Handling audio focus pauses playback for phone calls and other apps' audio.
            .setAudioAttributes(speechAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            // Keeps the phone awake while playing with the screen off, so the next episode starts when one ends.
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setSeekBackIncrementMs(SEEK_BACK_MILLIS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MILLIS)
            .build()
        // Follows the saved speed, which also changes without the player (restoring a backup).
        scope.launch { app.playbackPrefs.speed.collect { player.setPlaybackSpeed(it) } }
        scope.launch {
            app.settingsPrefs.settings.collect { settings ->
                normalizeVolume = settings.normalizeVolume
                updateGain(player.currentMediaItem)
            }
        }
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                publishNowPlaying(player)
                updateGain(mediaItem)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                publishNowPlaying(player)
                savePosition(player)
                if (isPlaying) startSavingPosition(player) else savePositionJob?.cancel()
                if (isPlaying) skippedAfterError = false
            }

            // In the car nobody can use the Player's Download again and Next: an episode whose file can't be played
            // is skipped like Next, once.
            override fun onPlayerError(error: PlaybackException) {
                val inCar = carConnectionType == CarConnection.CONNECTION_TYPE_PROJECTION
                val skips =
                    PlaybackRules.skipsAfterError(error.errorCode, inCar, player.playWhenReady, skippedAfterError)
                if (!skips) return
                skippedAfterError = true
                scope.launch { app.queuePlayer.nextFromSession(player) }
            }

            // An episode that plays to the end is marked played and the next one in the queue plays.
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                val episodeId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
                scope.launch { app.queuePlayer.finish(player, episodeId, playedToEnd = true) }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                savePosition(player)
            }
        })
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val coverUris = CoverUris(this)
        val library = CarLibrary(
            this,
            player,
            app.queuePlayer,
            app.repository,
            app.settingsPrefs,
            app.playbackPrefs,
            coverUris,
            scope,
        )
        val queueRulesPlayer =
            QueueRulesPlayer(
                this,
                player,
                app.queuePlayer,
                app.repository,
                app.settingsPrefs,
                scope,
                library::sessionQueueItem,
            )
        // As Media3 would make it, with the app's own cover and a size limit.
        val coverLoader = CacheBitmapLoader(
            CoverBitmapLoader(
                DataSourceBitmapLoader(
                    DataSourceBitmapLoader.DEFAULT_EXECUTOR_SERVICE.get(),
                    DefaultDataSource.Factory(this),
                    null,
                    COVER_IMAGE_MAX_PIXELS,
                ),
            ),
        )
        // No position updates every few seconds while playing: Android Auto takes each one as a new playback state and
        // scrolls its queue back to the top. Controllers work out the position from the last state anyway.
        val librarySession = MediaLibrarySession.Builder(this, queueRulesPlayer, library)
            .setSessionActivity(openApp)
            .setBitmapLoader(coverLoader)
            .setPeriodicPositionUpdateEnabled(false)
            .build()
        session = librarySession
        library.start(librarySession)
        queueRulesPlayer.attach(librarySession)
        // The car's Queue list follows the queue.
        scope.launch {
            app.repository.queue.distinctUntilChanged(CarActions::sameCarQueue).collect {
                library.saveMissingCovers(it)
                librarySession.notifyChildrenChanged(CarLibrary.QUEUE_ID, it.size, null)
            }
        }
        // Leaving the car pauses playback, so it doesn't go on from the phone's speaker; an episode getting ready to
        // play stays paused too.
        val connection = CarConnection(this).type
        val observer = Observer<Int> { type ->
            if (CarActions.carLeft(carConnectionType, type)) {
                app.queuePlayer.cancelStart()
                player.pause()
            }
            carConnectionType = type
        }
        connection.observeForever(observer)
        carConnection = connection
        carConnectionObserver = observer
        // The episode in the player leaving the queue another way (deleted from the Queue, marked played,
        // unsubscribed) works like Not interested: the queue's top takes its place.
        scope.launch {
            app.repository.queue.collect { queue ->
                val update = PlaybackRules.afterQueueChange(
                    player.currentMediaItem?.mediaId?.toLongOrNull(),
                    queue.map { it.episode.id },
                    // An episode that failed to play isn't playing, whatever it was asked to do.
                    playing = player.playWhenReady && player.playerError == null,
                )
                when (update) {
                    is PlayerUpdate.Replace -> if (update.play) {
                        app.queuePlayer.play(player, update.episodeId)
                    } else {
                        app.queuePlayer.load(player, update.episodeId)
                    }
                    PlayerUpdate.Stop -> {
                        player.stop()
                        player.clearMediaItems()
                    }
                    null -> {}
                }
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session

    // Swiping the app away stops the service unless something is playing or getting ready to play.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        val loading = (application as PodcastThingyApp).queuePlayer.loadingEpisodeId.value != null
        val keep = player != null &&
            PlaybackRules.keepServiceWhenAppRemoved(player.playWhenReady, player.mediaItemCount > 0, loading)
        if (!keep) stopSelf()
    }

    override fun onDestroy() {
        carConnectionObserver?.let { observer -> carConnection?.removeObserver(observer) }
        session?.let { session ->
            savePosition(session.player)
            session.player.release()
            session.release()
        }
        session = null
        (application as PodcastThingyApp).nowPlaying.update(NowPlayingState(episodeId = null, isPlaying = false))
        scope.cancel()
        super.onDestroy()
    }

    private fun publishNowPlaying(player: Player) {
        val app = application as PodcastThingyApp
        app.nowPlaying.update(NowPlayingState(player.currentMediaItem?.mediaId?.toLongOrNull(), player.isPlaying))
    }

    // The episode's measured loudness comes with it from QueuePlayer.
    private fun updateGain(mediaItem: MediaItem?) {
        val extras = mediaItem?.mediaMetadata?.extras
        val loudness = if (extras != null && extras.containsKey(Normalization.LOUDNESS_EXTRA)) {
            extras.getDouble(Normalization.LOUDNESS_EXTRA)
        } else {
            null
        }
        normalizer.gain = Normalization.gain(loudness, normalizeVolume)
    }

    private fun startSavingPosition(player: Player) {
        savePositionJob?.cancel()
        savePositionJob = scope.launch {
            while (isActive) {
                delay(SAVE_POSITION_EVERY_MILLIS)
                savePosition(player)
            }
        }
    }

    // Saved in the app's scope so the write finishes even while the service is being destroyed.
    private fun savePosition(player: Player) {
        // A finished episode starts from the beginning next time; finishing it resets the position.
        if (player.playbackState == Player.STATE_ENDED) return
        val episodeId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
        val positionMs = player.currentPosition
        val app = application as PodcastThingyApp
        app.appScope.launch { app.repository.savePosition(episodeId, positionMs) }
    }
}
