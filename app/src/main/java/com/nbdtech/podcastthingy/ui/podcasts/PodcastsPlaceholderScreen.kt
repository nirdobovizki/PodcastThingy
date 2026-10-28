package com.nbdtech.podcastthingy.ui.podcasts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.ui.common.PlaceholderMessage
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons

// Temporary Podcasts screen: a "+" to Search and one fake row to the Episode List.
@Composable
fun PodcastsPlaceholderScreen(
    onBack: () -> Unit,
    onDownloadNow: () -> Unit,
    onAddPodcast: () -> Unit,
    onOpenEpisodeList: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.podcasts), onBack = onBack) {
            IconButton(onClick = onDownloadNow) {
                Icon(AppIcons.DownloadNow, stringResource(R.string.download_now), Modifier.size(26.dp))
            }
            IconButton(onClick = onAddPodcast) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        AppIcons.Add,
                        stringResource(R.string.add_podcast),
                        Modifier.size(18.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenEpisodeList)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(colors.surfaceVariant, RoundedCornerShape(12.dp)),
            )
            Column(modifier = Modifier.padding(start = 14.dp)) {
                Text(
                    text = stringResource(R.string.example_podcast),
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = stringResource(R.string.example_podcast_subtitle),
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            }
        }
        HorizontalDivider(color = colors.surfaceVariant)
        PlaceholderMessage(stringResource(R.string.placeholder_podcasts))
    }
}
