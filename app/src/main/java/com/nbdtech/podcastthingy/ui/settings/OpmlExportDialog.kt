package com.nbdtech.podcastthingy.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import kotlinx.coroutines.launch
import java.io.IOException

private sealed interface ExportState {
    data object Choose : ExportState
    data object Saving : ExportState
    data class Saved(val path: String) : ExportState
    data object SaveFailed : ExportState
    data object PermissionDenied : ExportState
}

// Asks whether to save the OPML export to a file or share it, then does it. Calls onClose when finished.
@Composable
fun OpmlExportDialog(repository: PodcastRepository, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state: ExportState by remember { mutableStateOf(ExportState.Choose) }

    val save = {
        state = ExportState.Saving
        scope.launch {
            state = try {
                ExportState.Saved(saveOpmlToDownloads(context, repository))
            } catch (e: IOException) {
                ExportState.SaveFailed
            }
        }
    }
    val requestStoragePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) save() else state = ExportState.PermissionDenied
    }

    val okButton = @Composable { DialogButton(stringResource(R.string.ok), onClose) }
    when (val current = state) {
        ExportState.Choose -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.export_opml)) },
            text = { Text(stringResource(R.string.opml_export_choice)) },
            confirmButton = {
                Row {
                    DialogButton(stringResource(R.string.opml_export_save)) {
                        val permissionNeeded = saveOpmlNeedsStoragePermission &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                            PackageManager.PERMISSION_GRANTED
                        if (permissionNeeded) {
                            requestStoragePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                        } else {
                            save()
                        }
                    }
                    DialogButton(stringResource(R.string.opml_export_share)) {
                        scope.launch {
                            shareOpml(context, repository)
                            onClose()
                        }
                    }
                }
            },
            dismissButton = { DialogButton(stringResource(R.string.cancel), onClose) },
        )
        ExportState.Saving -> AlertDialog(
            // Saving takes a moment and can't be cancelled.
            onDismissRequest = {},
            title = { Text(stringResource(R.string.export_opml)) },
            text = { LinearProgressIndicator() },
            confirmButton = {},
        )
        is ExportState.Saved -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.export_opml)) },
            text = { Text(stringResource(R.string.opml_export_saved, current.path)) },
            confirmButton = okButton,
        )
        ExportState.SaveFailed -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.export_opml)) },
            text = { Text(stringResource(R.string.opml_export_save_failed)) },
            confirmButton = okButton,
        )
        ExportState.PermissionDenied -> AlertDialog(
            onDismissRequest = onClose,
            title = { Text(stringResource(R.string.export_opml)) },
            text = { Text(stringResource(R.string.opml_export_permission_denied)) },
            confirmButton = okButton,
        )
    }
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Text(label, color = MaterialTheme.colorScheme.primary)
    }
}
