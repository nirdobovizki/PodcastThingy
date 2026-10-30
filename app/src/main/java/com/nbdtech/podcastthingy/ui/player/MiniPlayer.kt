package com.nbdtech.podcastthingy.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.playback.PlaybackState
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.Divider
import com.nbdtech.podcastthingy.ui.theme.Surface

// The bar at the bottom of every screen except the Player: the current episode and play/pause. Tapping it opens the
// Player.
@Composable
fun MiniPlayer(
    item: QueueEpisode,
    playback: PlaybackState,
    loadingEpisodeId: Long?,
    onOpenPlayer: () -> Unit,
    onPlayPause: (episodeId: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val episode = item.episode
    val isPlaying = playback.episodeId == episode.id && playback.isPlaying
    val loading = loadingEpisodeId == episode.id
    Column(modifier = modifier.background(Surface)) {
        HorizontalDivider(thickness = 1.dp, color = Divider)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.open_player), onClick = onOpenPlayer)
                .padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The episode's own cover when it has one, else the podcast's.
            val cover = coverModel(episode.coverPath, artworkUrl = null)
                ?: coverModel(item.podcastCoverPath, item.podcastArtworkUrl)
            CoverArt(cover, size = 40.dp, cornerRadius = 8.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 12.dp),
            ) {
                Text(
                    text = episode.title,
                    color = colors.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.podcastTitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // While the episode loads (estimating its loudness can take seconds), a spinner shows instead of Play.
            IconButton(
                onClick = { onPlayPause(episode.id) },
                enabled = !loading,
                modifier = Modifier
                    .size(48.dp)
                    .background(colors.primary, CircleShape),
            ) {
                if (loading) {
                    val label = stringResource(R.string.loading_episode)
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(17.dp)
                            .semantics { contentDescription = label },
                        color = colors.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Icon(
                        if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        stringResource(if (isPlaying) R.string.pause else R.string.play),
                        Modifier.size(17.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
        }
    }
}
