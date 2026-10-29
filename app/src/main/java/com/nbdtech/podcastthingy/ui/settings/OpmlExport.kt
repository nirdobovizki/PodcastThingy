package com.nbdtech.podcastthingy.ui.settings

import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Xml
import androidx.annotation.RequiresApi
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
import java.io.IOException
import java.io.OutputStream

private const val EXPORT_DIRECTORY = "exports"
private const val EXPORT_FILE_BASE_NAME = "podcast-thingy-subscriptions"
private const val EXPORT_FILE_EXTENSION = ".opml"
private const val EXPORT_FILE_NAME = EXPORT_FILE_BASE_NAME + EXPORT_FILE_EXTENSION
private const val OPML_MIME_TYPE = "text/x-opml"
private const val GENERIC_FILE_MIME_TYPE = "application/octet-stream"
private const val FILE_PROVIDER_SUFFIX = ".files"

/** Writes the subscriptions as OPML and opens the Android share sheet with the file. */
suspend fun shareOpml(context: Context, repository: PodcastRepository) {
    val feeds = subscriptionFeeds(repository)
    val file = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, EXPORT_DIRECTORY)
        directory.mkdirs()
        val file = File(directory, EXPORT_FILE_NAME)
        file.outputStream().use { writeOpml(it, feeds) }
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

/** True when saving to Downloads needs the storage permission (Android 9 and older). */
val saveOpmlNeedsStoragePermission: Boolean
    get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q

/**
 * Writes the subscriptions as OPML to the Downloads folder and returns the saved file's path. If a file with the
 * same name exists, a number is added to the name. Throws IOException when the file can't be written.
 */
suspend fun saveOpmlToDownloads(context: Context, repository: PodcastRepository): String {
    val feeds = subscriptionFeeds(repository)
    return withContext(Dispatchers.IO) {
        if (saveOpmlNeedsStoragePermission) saveToLegacyDownloads(feeds) else saveToMediaStoreDownloads(context, feeds)
    }
}

private suspend fun subscriptionFeeds(repository: PodcastRepository): List<OpmlFeed> =
    repository.podcasts.first().map { OpmlFeed(it.feedUrl, it.title) }

private fun writeOpml(output: OutputStream, feeds: List<OpmlFeed>) {
    OpmlWriter.write(Xml.newSerializer(), output, feeds)
}

@RequiresApi(Build.VERSION_CODES.Q)
private fun saveToMediaStoreDownloads(context: Context, feeds: List<OpmlFeed>): String {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Downloads.DISPLAY_NAME, EXPORT_FILE_NAME)
        // With the OPML type, which Android doesn't know, MediaStore names a second copy "x.opml (1)".
        // As a generic file it keeps the extension: "x (1).opml".
        put(MediaStore.Downloads.MIME_TYPE, GENERIC_FILE_MIME_TYPE)
        put(MediaStore.Downloads.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        ?: throw IOException("Can't create the file in Downloads")
    try {
        val output = resolver.openOutputStream(uri) ?: throw IOException("Can't write $uri")
        output.use { writeOpml(it, feeds) }
        resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
    } catch (e: IOException) {
        resolver.delete(uri, null, null)
        throw e
    }
    // MediaStore may rename the file to avoid a clash, so read back the name it chose.
    val columns = arrayOf(MediaStore.Downloads.RELATIVE_PATH, MediaStore.Downloads.DISPLAY_NAME)
    resolver.query(uri, columns, null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) return cursor.getString(0) + cursor.getString(1)
    }
    throw IOException("Can't read the saved file's name")
}

@Suppress("DEPRECATION") // The public Downloads directory is the only way to save there before Android 10.
private fun saveToLegacyDownloads(feeds: List<OpmlFeed>): String {
    val directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
    directory.mkdirs()
    var file = File(directory, EXPORT_FILE_NAME)
    var copy = 1
    while (file.exists()) {
        file = File(directory, "$EXPORT_FILE_BASE_NAME ($copy)$EXPORT_FILE_EXTENSION")
        copy++
    }
    file.outputStream().use { writeOpml(it, feeds) }
    return file.absolutePath
}
