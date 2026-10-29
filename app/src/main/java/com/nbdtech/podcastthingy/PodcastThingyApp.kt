package com.nbdtech.podcastthingy

import android.app.Application
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.AppDatabase
import com.nbdtech.podcastthingy.data.download.DownloadScheduler
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File

class PodcastThingyApp : Application() {

    private companion object {
        const val EPISODES_DIRECTORY = "episodes"
    }

    // Work that should outlive any one screen.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val downloadScheduler: DownloadScheduler by lazy { DownloadScheduler(this) }

    val repository: PodcastRepository by lazy {
        PodcastRepository(
            AppDatabase.create(this).podcastDao(),
            OkHttpClient(),
            File(filesDir, EPISODES_DIRECTORY),
            downloadScheduler,
        )
    }

    val opmlImporter: OpmlImporter by lazy { OpmlImporter(repository, contentResolver, appScope) }
}
