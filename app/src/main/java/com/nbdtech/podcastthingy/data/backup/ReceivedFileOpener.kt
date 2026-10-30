package com.nbdtech.podcastthingy.data.backup

import android.content.ContentResolver
import android.net.Uri
import com.nbdtech.podcastthingy.data.opml.OpmlImporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

// A file opened or shared from another app is either a backup or an OPML file. Mail and messaging apps often don't
// say which, so the start of the file decides.
class ReceivedFileOpener(
    private val contentResolver: ContentResolver,
    private val scope: CoroutineScope,
    private val opmlImporter: OpmlImporter,
    private val backupRestorer: BackupRestorer,
) {
    private companion object {
        const val PEEK_BYTES = 256
    }

    fun open(uri: Uri) {
        scope.launch {
            // A file that can't be read goes to the OPML import, which says so.
            if (isBackup(uri)) backupRestorer.open(uri) else opmlImporter.open(uri)
        }
    }

    private suspend fun isBackup(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        try {
            val input = contentResolver.openInputStream(uri) ?: return@withContext false
            val start = input.use { stream ->
                val bytes = ByteArray(PEEK_BYTES)
                val count = stream.read(bytes)
                if (count <= 0) "" else String(bytes, 0, count, Charsets.UTF_8)
            }
            BackupFormat.looksLikeBackup(start)
        } catch (e: IOException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }
}
