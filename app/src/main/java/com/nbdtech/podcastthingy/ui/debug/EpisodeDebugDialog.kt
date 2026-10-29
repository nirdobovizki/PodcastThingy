package com.nbdtech.podcastthingy.ui.debug

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import kotlinx.coroutines.launch

// Debug builds only: long-press an episode in the Episode List to fake states the app can't reach yet
// (played needs the player, step 8; on device needs downloading, step 6) or that are hard to cause (a downloaded
// file deleted from outside the app, step 9). Removed after step 15.
@Composable
fun EpisodeDebugDialog(repository: PodcastRepository, episode: EpisodeEntity, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val run = { action: suspend () -> Unit ->
        scope.launch {
            action()
            onClose()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(episode.title) },
        text = {
            Column {
                DebugAction(stringResource(R.string.debug_mark_played)) { run { repository.setPlayed(episode.id, true) } }
                DebugAction(stringResource(R.string.debug_fake_download)) {
                    run { repository.setFakeDownloaded(episode.id, true) }
                }
                DebugAction(stringResource(R.string.debug_remove_fake_download)) {
                    run { repository.setFakeDownloaded(episode.id, false) }
                }
                DebugAction(stringResource(R.string.debug_delete_file)) {
                    run { repository.deleteFileForTesting(episode.id) }
                }
            }
        },
        confirmButton = { DebugAction(stringResource(R.string.cancel), onClose) },
    )
}

@Composable
private fun DebugAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = MaterialTheme.colorScheme.primary)
    }
}
