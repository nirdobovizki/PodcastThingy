package com.nbdtech.podcastthingy.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.widget.RemoteViews
import com.nbdtech.podcastthingy.MainActivity
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Draws every home screen widget: the Player's episode (the queue's top) with its cover, and play or pause.
object WidgetUpdater {

    private const val COVER_SIZE_DP = 56
    private const val COVER_CORNER_DP = 14
    private const val REQUEST_OPEN = 0
    private const val REQUEST_PREVIOUS = 1
    private const val REQUEST_PLAY_PAUSE = 2
    private const val REQUEST_NEXT = 3
    private const val REQUEST_NOT_INTERESTED = 4

    // The play button's progress ring is in thousandths of the episode.
    private const val PROGRESS_MAX = 1_000
    private const val MILLIS_PER_SECOND = 1_000L

    // The cover last drawn, with the file it was made from. The widget is drawn again every few seconds while
    // playing, nearly always with the same cover; a changed cover is saved under a new file name. Used on the main
    // thread only.
    private var drawnCover: Pair<String, Bitmap>? = null

    /**
     * How much smaller to read a cover of [width] by [height] pixels that shows [size] pixels wide and high: the
     * largest power of 2 that leaves it at least that big. Saved covers are often thousands of pixels wide.
     */
    internal fun coverSampleSize(width: Int, height: Int, size: Int): Int {
        var sampleSize = 1
        while (width / (sampleSize * 2) >= size && height / (sampleSize * 2) >= size) sampleSize *= 2
        return sampleSize
    }

    /** [isPlaying] is whether [episode] itself is playing. */
    suspend fun update(context: Context, episode: QueueEpisode?, isPlaying: Boolean) {
        val manager = AppWidgetManager.getInstance(context)
        val widget = ComponentName(context, PlayerWidget::class.java)
        if (manager.getAppWidgetIds(widget).isEmpty()) return
        val views = RemoteViews(context.packageName, R.layout.widget_player)
        views.setTextViewText(R.id.widget_podcast, episode?.podcastTitle ?: "")
        views.setTextViewText(R.id.widget_episode, episode?.episode?.title ?: "")
        val cover = episode?.let { loadCover(context, it) }
        if (cover != null) {
            views.setImageViewBitmap(R.id.widget_cover, cover)
        } else {
            views.setImageViewResource(R.id.widget_cover, R.drawable.widget_cover_empty)
        }
        views.setImageViewResource(
            R.id.widget_play_pause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
        views.setContentDescription(
            R.id.widget_play_pause,
            context.getString(if (isPlaying) R.string.pause else R.string.play),
        )
        views.setProgressBar(R.id.widget_progress, PROGRESS_MAX, progress(episode), false)
        views.setOnClickPendingIntent(R.id.widget_open, openPlayer(context))
        views.setOnClickPendingIntent(
            R.id.widget_previous,
            action(context, PlayerWidget.ACTION_PREVIOUS, REQUEST_PREVIOUS),
        )
        views.setOnClickPendingIntent(
            R.id.widget_play_pause,
            action(context, PlayerWidget.ACTION_PLAY_PAUSE, REQUEST_PLAY_PAUSE),
        )
        views.setOnClickPendingIntent(R.id.widget_next, action(context, PlayerWidget.ACTION_NEXT, REQUEST_NEXT))
        views.setOnClickPendingIntent(
            R.id.widget_not_interested,
            action(context, PlayerWidget.ACTION_NOT_INTERESTED, REQUEST_NOT_INTERESTED),
        )
        manager.updateAppWidget(widget, views)
    }

    // How far into the episode its saved position is, out of PROGRESS_MAX; an empty ring when the feed gave no
    // duration. The position is saved every few seconds while playing, which redraws the widget.
    private fun progress(episode: QueueEpisode?): Int {
        val durationSeconds = episode?.episode?.durationSeconds ?: return 0
        if (durationSeconds <= 0) return 0
        val durationMs = durationSeconds * MILLIS_PER_SECOND
        return (episode.episode.positionMs * PROGRESS_MAX / durationMs).toInt().coerceIn(0, PROGRESS_MAX)
    }

    private fun openPlayer(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_PLAYER, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            context,
            REQUEST_OPEN,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun action(context: Context, action: String, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, PlayerWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    // The episode's saved cover, else the podcast's, rounded; null (the black box) when neither is saved.
    private suspend fun loadCover(context: Context, item: QueueEpisode): Bitmap? {
        val path = item.episode.coverPath ?: item.podcastCoverPath ?: return null
        val drawn = drawnCover
        if (drawn != null && drawn.first == path) return drawn.second
        val cover = readCover(context, path) ?: return null
        drawnCover = path to cover
        return cover
    }

    private suspend fun readCover(context: Context, path: String): Bitmap? = withContext(Dispatchers.IO) {
        val density = context.resources.displayMetrics.density
        val size = (COVER_SIZE_DP * density).toInt()
        val bounds = BitmapFactory.Options()
        bounds.inJustDecodeBounds = true
        BitmapFactory.decodeFile(path, bounds)
        val options = BitmapFactory.Options()
        options.inSampleSize = coverSampleSize(bounds.outWidth, bounds.outHeight, size)
        val decoded = BitmapFactory.decodeFile(path, options) ?: return@withContext null
        val scaled = Bitmap.createScaledBitmap(decoded, size, size, true)
        val rounded = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val corner = COVER_CORNER_DP * density
        Canvas(rounded).drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), corner, corner, paint)
        rounded
    }
}
