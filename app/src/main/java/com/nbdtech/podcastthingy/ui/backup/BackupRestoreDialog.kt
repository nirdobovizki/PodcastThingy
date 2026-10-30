package com.nbdtech.podcastthingy.ui.backup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.backup.BackupRestoreState
import com.nbdtech.podcastthingy.data.backup.BackupRestorer

// Shows a backup restore from wherever it started: confirmation, progress and the result.
@Composable
fun BackupRestoreDialog(restorer: BackupRestorer) {
    val state by restorer.state.collectAsState()
    when (val current = state) {
        BackupRestoreState.Idle -> {}
        BackupRestoreState.Reading -> RestoreDialog(
            title = stringResource(R.string.settings_restore_backup),
            onDismiss = restorer::dismiss,
            confirmButton = {},
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        BackupRestoreState.Unreadable -> RestoreDialog(
            title = stringResource(R.string.settings_restore_backup),
            onDismiss = restorer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.ok), restorer::dismiss) },
        ) {
            Text(stringResource(R.string.backup_unreadable))
        }
        is BackupRestoreState.Confirm -> RestoreDialog(
            title = stringResource(R.string.backup_confirm_title),
            onDismiss = restorer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.backup_restore_button), restorer::confirm) },
            dismissButton = { DialogButton(stringResource(R.string.cancel), restorer::dismiss) },
        ) {
            val podcastCount = current.backup.podcasts.size
            val episodeCount = current.backup.episodes.size
            Text(
                stringResource(R.string.backup_confirm_settings) + " " +
                    pluralStringResource(R.plurals.backup_confirm_podcasts, podcastCount, podcastCount) + " " +
                    pluralStringResource(R.plurals.backup_confirm_episodes, episodeCount, episodeCount),
            )
        }
        is BackupRestoreState.Running -> RestoreDialog(
            title = stringResource(R.string.backup_running_title),
            // A restore can't be cancelled halfway.
            onDismiss = {},
            confirmButton = {},
        ) {
            Column {
                if (current.total > 0) {
                    Text(stringResource(R.string.opml_running_progress, current.done + 1, current.total))
                }
                LinearProgressIndicator(
                    progress = { if (current.total == 0) 0f else current.done.toFloat() / current.total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }
        is BackupRestoreState.Finished -> RestoreDialog(
            title = stringResource(R.string.backup_finished_title),
            onDismiss = restorer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.ok), restorer::dismiss) },
        ) {
            val failedCount = current.failed.size
            Column {
                Text(pluralStringResource(R.plurals.backup_finished_restored, current.restored, current.restored))
                if (failedCount > 0) {
                    Text(
                        pluralStringResource(R.plurals.opml_finished_failed, failedCount, failedCount) + "\n" +
                            current.failed.joinToString("\n"),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RestoreDialog(
    title: String,
    onDismiss: () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        title = { Text(title) },
        text = content,
    )
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = MaterialTheme.colorScheme.primary)
    }
}
