package com.nbdtech.podcastthingy.data.download

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nbdtech.podcastthingy.PodcastThingyApp

// Fires at the nightly download time: schedules the next night, then starts the nightly download run.
class NightlyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val scheduler = (applicationContext as PodcastThingyApp).downloadScheduler
        scheduler.scheduleNightly(replace = true)
        scheduler.runNightly()
        return Result.success()
    }
}
