package com.nbdtech.podcastthingy.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.nbdtech.podcastthingy.PodcastThingyApp
import com.nbdtech.podcastthingy.R
import kotlinx.coroutines.flow.first

// Runs one download pass: delete old played episodes, optionally refresh every subscribed feed, then download
// requested episodes one at a time, measuring each one's volume right after, until none are left or free space runs
// low. Runs as a foreground service so it
// finishes after the user leaves the app.
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    companion object {
        const val KEY_REFRESH_FEEDS = "refreshFeeds"

        /** The nightly run: skipped off Wi-Fi, and reports problems as a banner on the Player. */
        const val KEY_NIGHTLY = "nightly"
        private const val CHANNEL_ID = "downloads"
        private const val NOTIFICATION_ID = 1

        // How often a nightly run on Wi-Fi only checks, while an episode downloads, that it's still on Wi-Fi.
        private const val WIFI_CHECK_MILLIS = 5_000L
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as PodcastThingyApp
        val repository = app.repository
        val nightlyPrefs = app.nightlyPrefs
        val nightly = inputData.getBoolean(KEY_NIGHTLY, false)

        // Only the nightly run keeps to Wi-Fi; Download now asked the user first.
        val wifiOnly = nightly && app.settingsPrefs.settings.first().wifiOnly

        // Any download run replaces last night's error banner.
        nightlyPrefs.setOutcome(null)
        if (nightly) {
            val skipped = NightlyOutcome.beforeRun(wifiOnly, isOnWifi())
            if (skipped != null) {
                nightlyPrefs.setOutcome(skipped)
                return Result.success()
            }
        }
        try {
            setForeground(getForegroundInfo())
        } catch (e: IllegalStateException) {
            // Android may refuse a foreground service started from the background; download anyway.
        }
        repository.deleteOldPlayedEpisodes()
        repository.deleteStalePartialFiles()

        // A full download updates every feed first, then downloads.
        var feedCount = 0
        var failedFeeds = 0
        val refreshFeeds = DownloadRules.refreshesFeeds(
            requested = inputData.getBoolean(KEY_REFRESH_FEEDS, false),
            runAttemptCount = runAttemptCount,
            refreshedByThisRun = nightlyPrefs.feedsRefreshedBy.first() == id.toString(),
        )
        if (refreshFeeds) {
            repository.clearEpisodeDownloadFailures()
            val podcasts = repository.subscribedPodcasts()
            feedCount = podcasts.size
            podcasts.forEachIndexed { index, podcast ->
                setProgress(DownloadProgress(true, index + 1, podcasts.size, podcast.title, "", null).toData())
                if (!repository.refreshFeed(podcast)) failedFeeds++
            }
            nightlyPrefs.setFeedsRefreshedBy(id.toString())
            val result = DownloadResult.afterFeedUpdate(
                feedCount = feedCount,
                failedFeeds = failedFeeds,
                pendingDownloads = repository.pendingDownloadCount(),
                now = System.currentTimeMillis(),
            )
            if (result != null) {
                // Nothing new, but episodes already on the device may not be measured yet.
                app.downloadScheduler.measureLoudness()
                if (nightly) {
                    nightlyPrefs.setOutcome(
                        NightlyOutcome.afterRun(stoppedForStorage = false, failedEpisodes = 0, feedCount, failedFeeds),
                    )
                }
                return Result.success(result.toData())
            }
        }

        var done = 0
        var failedEpisodes = 0
        var stoppedForStorage = false
        var lostWifi: NightlyOutcome? = null
        while (true) {
            val episode = repository.nextPendingDownload() ?: break
            lostWifi = NightlyOutcome.duringRun(wifiOnly, isOnWifi())
            if (lostWifi != null) break
            // Played episodes beyond the kept ones were deleted above; nothing else is deleted to make room.
            if (repository.isLowOnSpace()) {
                stoppedForStorage = true
                break
            }
            val podcastTitle = repository.podcastTitle(episode.podcastId)
            var shownPercent: Int? = null
            val startTotal = done + repository.pendingDownloadCount()
            setProgress(DownloadProgress(false, done + 1, startTotal, podcastTitle, episode.title, null).toData())
            var wifiCheckedAt = SystemClock.elapsedRealtime()
            val downloaded = try {
                repository.download(episode) { percent ->
                    val now = SystemClock.elapsedRealtime()
                    if (now - wifiCheckedAt >= WIFI_CHECK_MILLIS) {
                        wifiCheckedAt = now
                        if (NightlyOutcome.duringRun(wifiOnly, isOnWifi()) != null) throw StopDownload()
                    }
                    if (percent != shownPercent) {
                        shownPercent = percent
                        // Counted again on every update so episodes requested meanwhile show up in the total.
                        val total = done + repository.pendingDownloadCount()
                        val progress = DownloadProgress(false, done + 1, total, podcastTitle, episode.title, percent)
                        setProgress(progress.toData())
                    }
                }
            } catch (e: StopDownload) {
                // The rest of the episode, and the episodes after it, download with the next run.
                lostWifi = NightlyOutcome.WIFI_LOST
                break
            }
            if (downloaded) {
                val total = done + repository.pendingDownloadCount()
                val measuring = DownloadProgress(false, done + 1, total, podcastTitle, episode.title, null, true)
                setProgress(measuring.toData())
                repository.measureDownloadedLoudness(episode.id)
            } else {
                failedEpisodes++
            }
            done++
        }
        app.downloadScheduler.measureLoudness()
        if (nightly) {
            nightlyPrefs.setOutcome(
                lostWifi ?: NightlyOutcome.afterRun(stoppedForStorage, failedEpisodes, feedCount, failedFeeds),
            )
        }
        return Result.success()
    }

    private fun isOnWifi(): Boolean = isOnWifi(applicationContext) && !DebugOverrides.noWifi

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
