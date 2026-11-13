package com.nbdtech.podcastthingy.data.opml

import android.content.ContentResolver
import android.net.Uri
import android.util.Xml
import com.nbdtech.podcastthingy.data.PodcastRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException

sealed interface OpmlImportState {
    data object Idle : OpmlImportState
    data object Reading : OpmlImportState

    /** The file couldn't be opened or isn't OPML. */
    data object Unreadable : OpmlImportState
    data class Confirm(val plan: OpmlImportPlan) : OpmlImportState
    data class Running(val done: Int, val total: Int) : OpmlImportState

    /** [failed] holds the names of the podcasts whose feeds couldn't be loaded. */
    data class Finished(val added: Int, val alreadySubscribed: Int, val failed: List<String>) : OpmlImportState
}

/** Always asks for confirmation, unless the file has no feeds at all. */
internal fun stateAfterReading(plan: OpmlImportPlan): OpmlImportState =
    if (plan.totalInFile == 0) {
        OpmlImportState.Finished(added = 0, alreadySubscribed = plan.alreadySubscribed, failed = emptyList())
    } else {
        OpmlImportState.Confirm(plan)
    }

// Imports an OPML file: read it, ask for confirmation, then subscribe to each new feed the same way Search does.
// Runs in the app scope so leaving the screen doesn't stop an import.
class OpmlImporter(
    private val repository: PodcastRepository,
    private val contentResolver: ContentResolver,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow<OpmlImportState>(OpmlImportState.Idle)
    val state: StateFlow<OpmlImportState> = mutableState.asStateFlow()

    private var job: Job? = null

    /** Ignored while an import is running. */
    fun open(uri: Uri) {
        if (mutableState.value is OpmlImportState.Running) return
        job?.cancel()
        mutableState.value = OpmlImportState.Reading
        job = scope.launch {
            mutableState.value = try {
                stateAfterReading(OpmlImportPlan.create(readFeeds(uri), repository.subscribedFeedUrls.first()))
            } catch (e: IOException) {
                OpmlImportState.Unreadable
            } catch (e: XmlPullParserException) {
                OpmlImportState.Unreadable
            } catch (e: SecurityException) {
                OpmlImportState.Unreadable
            }
        }
    }

    fun confirm() {
        val plan = (mutableState.value as? OpmlImportState.Confirm)?.plan ?: return
        job = scope.launch { subscribeAll(plan) }
    }

    /** Ignored while an import is running. */
    fun dismiss() {
        if (mutableState.value is OpmlImportState.Running) return
        job?.cancel()
        mutableState.value = OpmlImportState.Idle
    }

    private suspend fun readFeeds(uri: Uri): List<OpmlFeed> = withContext(Dispatchers.IO) {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("Can't open $uri")
        input.use { OpmlParser.parse(Xml.newPullParser(), it) }
    }

    private suspend fun subscribeAll(plan: OpmlImportPlan) {
        var added = 0
        // Feeds of podcasts already subscribed under another URL are only found once their feed is loaded.
        var alreadySubscribed = plan.alreadySubscribed
        val failed = mutableListOf<String>()
        plan.newFeeds.forEachIndexed { index, feed ->
            mutableState.value = OpmlImportState.Running(done = index, total = plan.newFeeds.size)
            try {
                if (repository.subscribe(feed.feedUrl, repository.fetchFeed(feed.feedUrl), fallbackArtworkUrl = null)) {
                    added++
                } else {
                    alreadySubscribed++
                }
            } catch (e: IOException) {
                failed.add(feed.title)
            } catch (e: XmlPullParserException) {
                failed.add(feed.title)
            } catch (e: IllegalArgumentException) {
                // OkHttp rejects URLs that aren't http or https.
                failed.add(feed.title)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Anything else that goes wrong with one podcast: it's reported as failed and the others are still
                // imported, instead of the import ending part way without saying so.
                failed.add(feed.title)
            }
        }
        mutableState.value = OpmlImportState.Finished(added, alreadySubscribed, failed)
    }
}
