package com.nbdtech.podcastthingy.ui.player

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.download.DownloadProgress
import com.nbdtech.podcastthingy.ui.common.DownloadBanner
import com.nbdtech.podcastthingy.ui.common.PlaceholderMessage
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.icons.QueueCountIcon

/** [downloadProgress] is null when nothing is downloading. */
@Composable
fun PlayerScreen(
    queueCount: Int,
    downloadProgress: DownloadProgress?,
    onCancelDownloads: () -> Unit,
    onOpenPodcasts: () -> Unit,
    onDownloadNow: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PlayerTopBar(queueCount, onOpenPodcasts, onDownloadNow, onOpenQueue, onOpenSettings)
        // On the Player the banner sits at the top, below the button bar.
        if (downloadProgress != null) {
            DownloadBanner(downloadProgress, onCancelDownloads, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
        PlaceholderMessage(stringResource(R.string.placeholder_player))
    }
}

@Composable
private fun PlayerTopBar(
    queueCount: Int,
    onOpenPodcasts: () -> Unit,
    onDownloadNow: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val iconColor = MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onOpenPodcasts) {
            Icon(AppIcons.Podcasts, stringResource(R.string.podcasts), Modifier.size(26.dp))
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDownloadNow) {
            Icon(AppIcons.DownloadNow, stringResource(R.string.download_now), Modifier.size(26.dp))
        }
        val queueLabel = stringResource(R.string.queue_with_count, queueCount)
        IconButton(onClick = onOpenQueue) {
            QueueCountIcon(
                count = queueCount,
                color = iconColor,
                modifier = Modifier.clearAndSetSemantics { contentDescription = queueLabel },
            )
        }
        IconButton(onClick = onOpenSettings) {
            Icon(AppIcons.Settings, stringResource(R.string.settings), Modifier.size(26.dp))
        }
    }
}
