package com.nbdtech.podcastthingy

import android.app.Application
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.backup.BackupRestorer
import com.nbdtech.podcastthingy.data.backup.ReceivedFileOpener
import com.nbdtech.podcastthingy.data.covers.CoverStore
import com.nbdtech.podcastthingy.data.db.AppDatabase
import com.nbdtech.podcastthingy.data.download.DownloadScheduler
import com.nbdtech.podcastthingy.data.download.NightlyPrefs
import com.nbdtech.podcastthingy.data.settings.SettingsPrefs
import com.nbdtech.podcastthingy.data.net.HttpsFirstInterceptor
import com.nbdtech.podcastthingy.data.net.UserAgentInterceptor
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import com.nbdtech.podcastthingy.playback.CoverUris
import com.nbdtech.podcastthingy.playback.NowPlaying
import com.nbdtech.podcastthingy.playback.PlaybackConnection
import com.nbdtech.podcastthingy.playback.PlaybackPrefs
import com.nbdtech.podcastthingy.playback.QueuePlayer
import com.nbdtech.podcastthingy.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File

class PodcastThingyApp : Application() {

    private companion object {
        const val EPISODES_DIRECTORY = "episodes"
        const val COVERS_DIRECTORY = "covers"
        const val COVER_HTTP_CACHE_DIRECTORY = "cover-http"
        const val COVER_HTTP_CACHE_BYTES = 20L * 1024 * 1024
        const val USER_AGENT_PREFIX = "PodcastThingy/"
    }

    /** Work that should outlive any one screen or service. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val settingsPrefs: SettingsPrefs by lazy { SettingsPrefs(this) }

    val downloadScheduler: DownloadScheduler by lazy { DownloadScheduler(this, appScope, settingsPrefs) }

    val nightlyPrefs: NightlyPrefs by lazy { NightlyPrefs(this) }

    val playbackPrefs: PlaybackPrefs by lazy { PlaybackPrefs(this) }

    /** What the playback service is playing, for the home screen widget. */
    val nowPlaying = NowPlaying()

    val repository: PodcastRepository by lazy {
        val http = OkHttpClient.Builder()
            .addInterceptor(UserAgentInterceptor(USER_AGENT_PREFIX + BuildConfig.VERSION_NAME))
            .addInterceptor(HttpsFirstInterceptor())
            .build()
        // Covers get their own client with an HTTP cache, so refreshing a cover only downloads it if it changed.
        val coverHttp = http.newBuilder()
            .cache(Cache(File(cacheDir, COVER_HTTP_CACHE_DIRECTORY), COVER_HTTP_CACHE_BYTES))
            .build()
        PodcastRepository(
            AppDatabase.create(this).podcastDao(),
            http,
            File(filesDir, EPISODES_DIRECTORY),
            CoverStore(File(filesDir, COVERS_DIRECTORY), coverHttp),
            downloadScheduler,
            playbackPrefs,
            settingsPrefs,
            appScope,
        )
    }

    val opmlImporter: OpmlImporter by lazy { OpmlImporter(repository, contentResolver, appScope) }

    val backupRestorer: BackupRestorer by lazy {
        BackupRestorer(repository, downloadScheduler, contentResolver, appScope)
    }

    /** Files opened or shared from other apps: a backup or an OPML file. */
    val receivedFileOpener: ReceivedFileOpener by lazy {
        ReceivedFileOpener(contentResolver, appScope, opmlImporter, backupRestorer)
    }

    /** Plays episodes following the queue rules; shared by the UI and the playback service. */
    val queuePlayer: QueuePlayer by lazy { QueuePlayer(repository, CoverUris(this)) }

    val playback: PlaybackConnection by lazy { PlaybackConnection(this, queuePlayer, playbackPrefs, appScope) }

    override fun onCreate() {
        super.onCreate()
        // Keeps the nightly download scheduled; after the first night it reschedules itself.
        appScope.launch { downloadScheduler.scheduleNightly(replace = false) }
        // Episodes not measured yet (downloaded before measuring existed, or left when a run stopped) don't wait for
        // the next download run.
        appScope.launch { downloadScheduler.measureLoudness() }
        // The home screen widget follows the Player's episode and whether it's playing.
        appScope.launch {
            combine(repository.playerEpisode, nowPlaying.state) { episode, playing ->
                episode to (playing.isPlaying && playing.episodeId == episode?.episode?.id)
            }
                .distinctUntilChanged()
                .collect { (episode, isPlaying) -> WidgetUpdater.update(this@PodcastThingyApp, episode, isPlaying) }
        }
    }
}
