package com.nbdtech.podcastthingy.ui.common

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.icons.AppIcons

/** An episode's download button, or a spinner in its place while the episode waits for or is downloading. */
@Composable
fun EpisodeDownloadButton(title: String, downloading: Boolean, onDownload: () -> Unit) {
    if (downloading) {
        val label = stringResource(R.string.downloading)
        Box(
            modifier = Modifier
                .size(48.dp)
                .semantics { contentDescription = label },
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
            )
        }
    } else {
        IconButton(onClick = onDownload) {
            Icon(AppIcons.DownloadNow, stringResource(R.string.download_episode, title), Modifier.size(22.dp))
        }
    }
}
