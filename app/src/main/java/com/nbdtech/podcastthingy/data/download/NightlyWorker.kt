package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nbdtech.podcastthingy.PodcastThingyApp

// Fires at the nightly download time: starts the nightly download run, then schedules the next night. In that order:
// scheduling replaces this job, which stops it, so anything after it may not run.
class NightlyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val scheduler = (applicationContext as PodcastThingyApp).downloadScheduler
        scheduler.runNightly()
        scheduler.scheduleNightly(replace = true)
        return Result.success()
    }
}
