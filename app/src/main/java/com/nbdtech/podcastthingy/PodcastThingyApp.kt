package com.nbdtech.podcastthingy

import android.app.Application
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.AppDatabase
import okhttp3.OkHttpClient

class PodcastThingyApp : Application() {

    val repository: PodcastRepository by lazy {
        PodcastRepository(AppDatabase.create(this).podcastDao(), OkHttpClient())
    }
}
