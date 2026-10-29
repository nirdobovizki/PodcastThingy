package com.nbdtech.podcastthingy.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Xml
import androidx.core.content.FileProvider
import com.nbdtech.podcastthingy.MainActivity
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.opml.OpmlFeed
import com.nbdtech.podcastthingy.data.opml.OpmlWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

private const val EXPORT_DIRECTORY = "exports"
private const val EXPORT_FILE_NAME = "podcast-thingy-subscriptions.opml"
private const val OPML_MIME_TYPE = "text/x-opml"
private const val FILE_PROVIDER_SUFFIX = ".files"

/** Writes the subscriptions as OPML and opens the Android share sheet with the file. */
suspend fun shareOpml(context: Context, repository: PodcastRepository) {
    val feeds = repository.podcasts.first().map { OpmlFeed(it.feedUrl, it.title) }
    val file = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, EXPORT_DIRECTORY)
        directory.mkdirs()
        val file = File(directory, EXPORT_FILE_NAME)
        file.outputStream().use { OpmlWriter.write(Xml.newSerializer(), it, feeds) }
        file
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(OPML_MIME_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.opml_export_subject))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Podcast Thingy accepts shared OPML files, so it would otherwise offer to share the file with itself.
    val chooser = Intent.createChooser(send, context.getString(R.string.export_opml))
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    context.startActivity(chooser)
}
