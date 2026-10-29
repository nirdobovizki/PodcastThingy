package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Starts the download run for episodes marked as requested. */
fun interface DownloadStarter {
    fun startDownloads()
}

// All downloading goes through one unique WorkManager job. A request while a run is going is appended, so it runs
// right after and picks up anything the current run missed.
class DownloadScheduler(context: Context) : DownloadStarter {

    private companion object {
        const val WORK_NAME = "downloads"
    }

    private val workManager = WorkManager.getInstance(context)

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
        enqueue(refreshFeeds = false)
    }

    /** Download now: checks every subscribed feed for new episodes, then downloads them and anything requested. */
    fun refreshAndDownload() {
        enqueue(refreshFeeds = true)
    }

    /** Stops the running download run and any queued after it. */
    fun cancel() {
        workManager.cancelUniqueWork(WORK_NAME)
    }

    private fun enqueue(refreshFeeds: Boolean) {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf(DownloadWorker.KEY_REFRESH_FEEDS to refreshFeeds))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }
}
