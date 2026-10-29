package com.nbdtech.podcastthingy.ui.opml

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
import com.nbdtech.podcastthingy.data.opml.OpmlImportState
import com.nbdtech.podcastthingy.data.opml.OpmlImporter

// Shows the OPML import from wherever it started: confirmation, progress and the result.
@Composable
fun OpmlImportDialog(importer: OpmlImporter) {
    val state by importer.state.collectAsState()
    when (val current = state) {
        OpmlImportState.Idle -> {}
        OpmlImportState.Reading -> ImportDialog(
            title = stringResource(R.string.import_opml),
            onDismiss = importer::dismiss,
            confirmButton = {},
        ) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        OpmlImportState.Unreadable -> ImportDialog(
            title = stringResource(R.string.import_opml),
            onDismiss = importer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.ok), importer::dismiss) },
        ) {
            Text(stringResource(R.string.opml_unreadable))
        }
        is OpmlImportState.Confirm -> ImportDialog(
            title = stringResource(R.string.opml_confirm_title),
            onDismiss = importer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.opml_import_button), importer::confirm) },
            dismissButton = { DialogButton(stringResource(R.string.cancel), importer::dismiss) },
        ) {
            val newCount = current.plan.newFeeds.size
            val alreadyCount = current.plan.alreadySubscribed
            Column {
                Text(pluralStringResource(R.plurals.opml_confirm_new, newCount, newCount))
                if (alreadyCount > 0) {
                    Text(
                        pluralStringResource(R.plurals.opml_confirm_already, alreadyCount, alreadyCount),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        is OpmlImportState.Running -> ImportDialog(
            title = stringResource(R.string.opml_running_title),
            // An import can't be cancelled halfway.
            onDismiss = {},
            confirmButton = {},
        ) {
            Column {
                Text(stringResource(R.string.opml_running_progress, current.done + 1, current.total))
                LinearProgressIndicator(
                    progress = { current.done.toFloat() / current.total },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }
        is OpmlImportState.Finished -> ImportDialog(
            title = stringResource(R.string.opml_finished_title),
            onDismiss = importer::dismiss,
            confirmButton = { DialogButton(stringResource(R.string.ok), importer::dismiss) },
        ) {
            FinishedMessage(current)
        }
    }
}

@Composable
private fun FinishedMessage(result: OpmlImportState.Finished) {
    val failedCount = result.failed.size
    Column {
        if (result.added == 0 && result.alreadySubscribed == 0 && failedCount == 0) {
            Text(stringResource(R.string.opml_finished_empty))
            return@Column
        }
        Text(pluralStringResource(R.plurals.opml_finished_added, result.added, result.added))
        if (result.alreadySubscribed > 0) {
            Text(
                pluralStringResource(R.plurals.opml_finished_already, result.alreadySubscribed, result.alreadySubscribed),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (failedCount > 0) {
            Text(
                pluralStringResource(R.plurals.opml_finished_failed, failedCount, failedCount) + "\n" +
                    result.failed.joinToString("\n"),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun ImportDialog(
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
