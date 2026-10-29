package com.nbdtech.podcastthingy.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.nbdtech.podcastthingy.PodcastThingyApp
import com.nbdtech.podcastthingy.R

// Runs one download pass: optionally refresh every subscribed feed, then download requested episodes one at a time
// until none are left. Runs as a foreground service so it finishes after the user leaves the app.
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_REFRESH_FEEDS = "refreshFeeds"
        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 1
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as PodcastThingyApp
        val repository = app.repository
        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // Android may refuse a foreground service started from the background; download anyway.
        }

        // A full download updates every feed first, then downloads.
        if (inputData.getBoolean(KEY_REFRESH_FEEDS, false)) {
            repository.clearEpisodeDownloadFailures()
            val podcasts = repository.subscribedPodcasts()
            var failedFeeds = 0
            podcasts.forEachIndexed { index, podcast ->
                setProgress(DownloadProgress(true, index + 1, podcasts.size, podcast.title, "", null).toData())
                if (!repository.refreshFeed(podcast)) failedFeeds++
            }
            val result = DownloadResult.afterFeedUpdate(
                feedCount = podcasts.size,
                failedFeeds = failedFeeds,
                pendingDownloads = repository.pendingDownloadCount(),
                now = System.currentTimeMillis(),
            )
            if (result != null) return Result.success(result.toData())
        }

        var done = 0
        while (true) {
            val episode = repository.nextPendingDownload() ?: break
            val podcastTitle = repository.podcastTitle(episode.podcastId)
            var shownPercent: Int? = null
            val startTotal = done + repository.pendingDownloadCount()
            setProgress(DownloadProgress(false, done + 1, startTotal, podcastTitle, episode.title, null).toData())
            repository.download(episode) { percent ->
                if (percent != shownPercent) {
                    shownPercent = percent
                    // Counted again on every update so episodes requested meanwhile show up in the total.
                    val total = done + repository.pendingDownloadCount()
                    setProgress(DownloadProgress(false, done + 1, total, podcastTitle, episode.title, percent).toData())
                }
            }
            done++
        }
        return Result.success()
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                applicationContext.getString(R.string.download_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_download)
            .setContentTitle(applicationContext.getString(R.string.download_notification_title))
            .setOngoing(true)
            .setSilent(true)
            .build()
        return ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }
}
