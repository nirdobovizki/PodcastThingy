package com.nbdtech.podcastthingy.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.nbdtech.podcastthingy.PodcastThingyApp
import com.nbdtech.podcastthingy.playback.PlaybackService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume

// The 4x1 home screen widget. Its buttons act on the Player's episode (the queue's top) through the playback
// service, with the same rules as the Player's buttons.
class PlayerWidget : AppWidgetProvider() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.nbdtech.podcastthingy.widget.PLAY_PAUSE"
        const val ACTION_PREVIOUS = "com.nbdtech.podcastthingy.widget.PREVIOUS"
        const val ACTION_NEXT = "com.nbdtech.podcastthingy.widget.NEXT"
        const val ACTION_NOT_INTERESTED = "com.nbdtech.podcastthingy.widget.NOT_INTERESTED"

        // How long a button's broadcast may stay open: under the 10 s Android allows a receiver.
        private const val MAX_BROADCAST_MILLIS = 9_000L
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val app = context.applicationContext as PodcastThingyApp
        val pending = goAsync()
        app.appScope.launch {
            try {
                val episode = app.repository.playerEpisode.first()
                val nowPlaying = app.nowPlaying.state.value
                val isPlaying = nowPlaying.isPlaying && nowPlaying.episodeId == episode?.episode?.id
                WidgetUpdater.update(app, episode, isPlaying)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action != ACTION_PLAY_PAUSE && action != ACTION_PREVIOUS && action != ACTION_NEXT &&
            action != ACTION_NOT_INTERESTED
        ) {
            super.onReceive(context, intent)
            return
        }
        val app = context.applicationContext as PodcastThingyApp
        val pending = goAsync()
        // The broadcast ends when the action is done, or before Android's time limit while the action goes on:
        // getting an episode not measured yet ready can take longer.
        val work = app.appScope.launch { perform(app, action) }
        app.appScope.launch {
            try {
                withTimeoutOrNull(MAX_BROADCAST_MILLIS) { work.join() }
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun perform(app: PodcastThingyApp, action: String) {
        val episodeId = app.repository.playerEpisode.first()?.episode?.id ?: return
        val controller = connect(app) ?: return
        try {
            when (action) {
                ACTION_PLAY_PAUSE -> {
                    val loaded = controller.currentMediaItem?.mediaId == episodeId.toString()
                    if (loaded && controller.isPlaying) {
                        controller.pause()
                    } else {
                        app.queuePlayer.play(controller, episodeId)
                    }
                }
                ACTION_PREVIOUS -> app.queuePlayer.previous(controller)
                ACTION_NEXT -> app.queuePlayer.next(controller, episodeId)
                ACTION_NOT_INTERESTED -> app.queuePlayer.finish(controller, episodeId, playedToEnd = false)
            }
        } finally {
            controller.release()
        }
    }

    // A media controller for the playback service, or null when it can't connect.
    private suspend fun connect(context: Context): MediaController? = suspendCancellableCoroutine { continuation ->
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                val controller = try {
                    future.get()
                } catch (e: ExecutionException) {
                    null
                }
                continuation.resume(controller)
            },
            ContextCompat.getMainExecutor(context),
        )
        continuation.invokeOnCancellation { MediaController.releaseFuture(future) }
    }
}
