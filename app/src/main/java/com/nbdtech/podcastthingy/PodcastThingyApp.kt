package com.nbdtech.podcastthingy

import android.app.Application
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.AppDatabase
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

class PodcastThingyApp : Application() {

    // Work that should outlive any one screen.
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val repository: PodcastRepository by lazy {
        PodcastRepository(AppDatabase.create(this).podcastDao(), OkHttpClient())
    }

    val opmlImporter: OpmlImporter by lazy { OpmlImporter(repository, contentResolver, appScope) }
}
