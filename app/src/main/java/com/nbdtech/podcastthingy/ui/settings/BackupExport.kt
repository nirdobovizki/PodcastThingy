package com.nbdtech.podcastthingy.ui.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.nbdtech.podcastthingy.MainActivity
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.backup.BackupFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

private const val EXPORT_DIRECTORY = "exports"
private const val BACKUP_FILE_PREFIX = "podcast-thingy-backup-"
private const val BACKUP_FILE_EXTENSION = ".json"
private const val BACKUP_MIME_TYPE = "application/json"
private const val FILE_PROVIDER_SUFFIX = ".files"

/** Writes a backup, named with today's date, and opens the Android share sheet with it. */
suspend fun shareBackup(context: Context, repository: PodcastRepository) {
    val text = BackupFormat.write(repository.backup())
    val file = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, EXPORT_DIRECTORY)
        directory.mkdirs()
        val file = File(directory, BACKUP_FILE_PREFIX + LocalDate.now() + BACKUP_FILE_EXTENSION)
        file.writeText(text)
        file
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
    val send = Intent(Intent.ACTION_SEND)
        .setType(BACKUP_MIME_TYPE)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, context.getString(R.string.backup_share_subject))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // Podcast Thingy accepts shared backup files, so it would otherwise offer to share the file with itself.
    val chooser = Intent.createChooser(send, context.getString(R.string.settings_create_backup))
        .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    context.startActivity(chooser)
}
