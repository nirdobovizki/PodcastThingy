package com.nbdtech.podcastthingy.data.loudness

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.nbdtech.podcastthingy.PodcastThingyApp

// Measures the loudness of downloaded episodes, after a download run. Not shown to the user: an episode not measured
// yet plays at its own level.
class LoudnessWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        (applicationContext as PodcastThingyApp).repository.measureLoudness()
        return Result.success()
    }
}
