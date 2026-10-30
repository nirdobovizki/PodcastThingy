package com.nbdtech.podcastthingy.ui.debug

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.PodcastRepository
import com.nbdtech.podcastthingy.data.download.DebugOverrides
import com.nbdtech.podcastthingy.data.download.DownloadScheduler
import com.nbdtech.podcastthingy.widget.PlayerWidget
import kotlinx.coroutines.launch

// Debug builds only: forces conditions that are hard to reach by hand. Kept past step 15 for testing.
@Composable
fun DebugMenuDialog(repository: PodcastRepository, downloadScheduler: DownloadScheduler, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val run = { action: suspend () -> Unit ->
        scope.launch {
            action()
            onClose()
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.debug_menu)) },
        text = {
            Column {
                DebugAction(stringResource(R.string.debug_add_broken_feed)) { run { repository.addBrokenFeedPodcast() } }
                DebugAction(stringResource(R.string.debug_fail_downloads)) { run { repository.markAllDownloadsFailed() } }
                DebugAction(stringResource(R.string.debug_clear_errors)) { run { repository.clearAllErrors() } }
                DebugAction(stringResource(R.string.debug_run_nightly)) { run { downloadScheduler.runNightly() } }
                DebugAction(
                    stringResource(if (DebugOverrides.noWifi) R.string.debug_no_wifi_off else R.string.debug_no_wifi_on),
                ) { run { DebugOverrides.noWifi = !DebugOverrides.noWifi } }
                DebugAction(
                    stringResource(
                        if (DebugOverrides.lowSpace) R.string.debug_low_space_off else R.string.debug_low_space_on,
                    ),
                ) { run { DebugOverrides.lowSpace = !DebugOverrides.lowSpace } }
                DebugAction(stringResource(R.string.debug_fail_next_feed)) { run { DebugOverrides.failNextFeed = true } }
                DebugAction(stringResource(R.string.debug_fail_next_episode)) {
                    run { DebugOverrides.failNextEpisode = true }
                }
                // The launcher asks the user to confirm.
                DebugAction(stringResource(R.string.debug_add_widget)) {
                    run {
                        AppWidgetManager.getInstance(context)
                            .requestPinAppWidget(ComponentName(context, PlayerWidget::class.java), null, null)
                    }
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
