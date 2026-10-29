package com.nbdtech.podcastthingy.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.nbdtech.podcastthingy.MainActivity
import com.nbdtech.podcastthingy.PodcastThingyApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Plays episodes. The media session gives the notification, lock-screen and headset controls; audio focus pauses
// playback during phone calls. The playback position is saved regularly so a killed app resumes where it stopped.
class PlaybackService : MediaSessionService() {

    private companion object {
        const val SEEK_BACK_MILLIS = 10_000L
        const val SEEK_FORWARD_MILLIS = 30_000L
        const val SAVE_POSITION_EVERY_MILLIS = 5_000L
    }

    private val scope = MainScope()
    private var session: MediaSession? = null
    private var savePositionJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as PodcastThingyApp
        val speechAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .build()
        val player = ExoPlayer.Builder(this)
            // Handling audio focus pauses playback for phone calls and other apps' audio.
            .setAudioAttributes(speechAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setSeekBackIncrementMs(SEEK_BACK_MILLIS)
            .setSeekForwardIncrementMs(SEEK_FORWARD_MILLIS)
            .build()
        scope.launch { player.setPlaybackSpeed(app.playbackPrefs.speed.first()) }
        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                savePosition(player)
                if (isPlaying) startSavingPosition(player) else savePositionJob?.cancel()
            }

            // An episode that plays to the end is marked played and the next one in the queue plays.
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState != Player.STATE_ENDED) return
                val episodeId = player.currentMediaItem?.mediaId?.toLongOrNull() ?: return
                scope.launch { app.queuePlayer.finish(player, episodeId) }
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
        session = MediaSession.Builder(this, player).setSessionActivity(openApp).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    // Swiping the app away stops the service unless something is playing.
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.let { session ->
            savePosition(session.player)
            session.player.release()
            session.release()
        }
        session = null
        scope.cancel()
        super.onDestroy()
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
