package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.nbdtech.podcastthingy.data.loudness.LoudnessWorker
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalTime
import java.time.ZonedDateTime

/** Starts the download run for episodes marked as requested. */
fun interface DownloadStarter {
    fun startDownloads()
}

// All downloading goes through one unique WorkManager job, queued by the rules in DownloadRules.queueRequest.
class DownloadScheduler(
    context: Context,
    private val scope: CoroutineScope,
    private val settingsPrefs: SettingsPrefs,
) : DownloadStarter {

    private companion object {
        const val WORK_NAME = "downloads"
        const val NIGHTLY_WORK_NAME = "nightly"
        const val LOUDNESS_WORK_NAME = "loudness"

        // Marks full downloads, so a replacing request can tell it should update the feeds too.
        const val REFRESH_FEEDS_TAG = "refreshFeeds"
    }

    private val workManager = WorkManager.getInstance(context)

    // One request at a time, so each sees the queue as the previous one left it.
    private val enqueueLock = Mutex()

    /** The running download's progress, or null when nothing is downloading. */
    val progress: Flow<DownloadProgress?> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos ->
        val running = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
        running?.let { DownloadProgress.fromData(it.progress) }
    }

    /**
     * How the latest full download ended when it found nothing to download, or null. Stays until a newer run
     * replaces it; the banner decides how long to show it.
     */
    val lastResult: Flow<DownloadResult?> = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).map { infos ->
        infos.filter { it.state == WorkInfo.State.SUCCEEDED }
            .mapNotNull { DownloadResult.fromData(it.outputData) }
            .maxByOrNull { it.finishedAt }
    }

    /** Downloads the requested episodes. */
    override fun startDownloads() {
        scope.launch { enqueue(refreshFeeds = false, nightly = false) }
    }

    /** Download now: checks every subscribed feed for new episodes, then downloads them and anything requested. */
    fun refreshAndDownload() {
        scope.launch { enqueue(refreshFeeds = true, nightly = false) }
    }

    /** The nightly download: a full download that's skipped off Wi-Fi and reports problems on the Player. */
    suspend fun runNightly() {
        enqueue(refreshFeeds = true, nightly = true)
    }

    /**
     * Schedules the next nightly download at the Nightly download time setting. [replace] moves an already scheduled
     * one (after a run, or when the time changes); without it (at app start) an already scheduled one stays.
     */
    suspend fun scheduleNightly(replace: Boolean) {
        val settings = settingsPrefs.settings.first()
        val time = LocalTime.of(settings.nightlyHour, settings.nightlyMinute)
        val delay = DownloadRules.delayUntil(time, ZonedDateTime.now())
        val request = OneTimeWorkRequestBuilder<NightlyWorker>().setInitialDelay(delay).build()
        val policy = if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        workManager.enqueueUniqueWork(NIGHTLY_WORK_NAME, policy, request)
    }

    /** Measures the loudness of downloaded episodes not measured yet, queued by DownloadRules.replaceMeasuring. */
    suspend fun measureLoudness() {
        val queued = workManager.getWorkInfosForUniqueWorkFlow(LOUDNESS_WORK_NAME).first().map { info ->
            when {
                info.state == WorkInfo.State.RUNNING -> QueuedRun.Status.RUNNING
                info.state.isFinished -> QueuedRun.Status.FINISHED
                else -> QueuedRun.Status.WAITING
            }
        }
        val policy = if (DownloadRules.replaceMeasuring(queued)) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP
        val request = OneTimeWorkRequestBuilder<LoudnessWorker>().build()
        workManager.enqueueUniqueWork(LOUDNESS_WORK_NAME, policy, request).await()
    }

    /** Stops the running download run and any queued after it. */
    fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    private suspend fun enqueue(refreshFeeds: Boolean, nightly: Boolean) {
        enqueueLock.withLock {
            val queued = workManager.getWorkInfosForUniqueWorkFlow(WORK_NAME).first().map { info ->
                val status = when {
                    info.state == WorkInfo.State.RUNNING -> QueuedRun.Status.RUNNING
                    info.state.isFinished -> QueuedRun.Status.FINISHED
                    else -> QueuedRun.Status.WAITING
                }
                QueuedRun(status, REFRESH_FEEDS_TAG in info.tags)
            }
            val queueRequest = DownloadRules.queueRequest(queued, refreshFeeds)
            val builder = OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(
                    workDataOf(
                        DownloadWorker.KEY_REFRESH_FEEDS to queueRequest.refreshFeeds,
                        DownloadWorker.KEY_NIGHTLY to nightly,
                    ),
                )
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            if (queueRequest.refreshFeeds) builder.addTag(REFRESH_FEEDS_TAG)
            val policy = if (queueRequest.append) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.REPLACE
            // Waits until WorkManager stored it, so the next request sees it.
            workManager.enqueueUniqueWork(WORK_NAME, policy, builder.build()).await()
        }
    }
}
