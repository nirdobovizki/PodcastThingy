package com.nbdtech.podcastthingy.data.backup

import android.content.ContentResolver
import android.net.Uri
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.download.DownloadScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

sealed interface BackupRestoreState {
    data object Idle : BackupRestoreState
    data object Reading : BackupRestoreState

    /** The file couldn't be opened or isn't a backup this version can read. */
    data object Unreadable : BackupRestoreState
    data class Confirm(val backup: Backup) : BackupRestoreState
    data class Running(val done: Int, val total: Int) : BackupRestoreState

    /** [failed] holds the names of the podcasts whose feeds couldn't be loaded. */
    data class Finished(val restored: Int, val failed: List<String>) : BackupRestoreState
}

// Restores a backup: read it, ask for confirmation, then replace the settings, subscribe to each podcast and
// download its episodes again. Runs in the app scope so leaving the screen doesn't stop a restore.
class BackupRestorer(
    private val repository: PodcastRepository,
    private val downloadScheduler: DownloadScheduler,
    private val contentResolver: ContentResolver,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<BackupRestoreState>(BackupRestoreState.Idle)
    val state: StateFlow<BackupRestoreState> = mutableState.asStateFlow()

    private var job: Job? = null

    /** Ignored while a restore is running. */
    fun open(uri: Uri) {
        if (mutableState.value is BackupRestoreState.Running) return
        job?.cancel()
        mutableState.value = BackupRestoreState.Reading
        job = scope.launch {
            mutableState.value = try {
                BackupRestoreState.Confirm(BackupFormat.read(readText(uri)))
            } catch (e: IOException) {
                BackupRestoreState.Unreadable
            } catch (e: BackupFormatException) {
                BackupRestoreState.Unreadable
            } catch (e: SecurityException) {
                BackupRestoreState.Unreadable
            }
        }
    }

    fun confirm() {
        val backup = (mutableState.value as? BackupRestoreState.Confirm)?.backup ?: return
        job = scope.launch { restore(backup) }
    }

    /** Ignored while a restore is running. */
    fun dismiss() {
        if (mutableState.value is BackupRestoreState.Running) return
        job?.cancel()
        mutableState.value = BackupRestoreState.Idle
    }

    private suspend fun readText(uri: Uri): String = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        input.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    private suspend fun restore(backup: Backup) {
        mutableState.value = BackupRestoreState.Running(done = 0, total = backup.podcasts.size)
        repository.restoreSettings(backup)
        // The nightly download moves to the backup's time.
        downloadScheduler.scheduleNightly(replace = true)
        var restored = 0
        val failed = mutableListOf<String>()
        backup.podcasts.forEachIndexed { index, podcast ->
            mutableState.value = BackupRestoreState.Running(done = index, total = backup.podcasts.size)
            val onDevice = backup.episodes.filter { it.feedUrl == podcast.feedUrl }
            try {
                repository.restorePodcast(podcast, repository.fetchFeed(podcast.feedUrl), onDevice)
                restored++
            } catch (e: IOException) {
                failed.add(podcast.title)
            } catch (e: XmlPullParserException) {
                failed.add(podcast.title)
            } catch (e: IllegalArgumentException) {
                // OkHttp rejects URLs that aren't http or https.
                failed.add(podcast.title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything else that goes wrong with one podcast: it's reported as failed and the others still
                // restore, instead of the restore ending part way without saying so.
                failed.add(podcast.title)
            }
        }
        mutableState.value = BackupRestoreState.Finished(restored, failed)
    }
}
