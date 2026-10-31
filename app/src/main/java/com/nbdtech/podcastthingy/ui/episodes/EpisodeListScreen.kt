package com.nbdtech.podcastthingy.ui.episodes

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.EpisodeEntity
import com.nbdtech.podcastthingy.data.db.PodcastEntity
import com.nbdtech.podcastthingy.ui.common.BackButton
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.common.EpisodeDownloadButton
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.AccentTagBackground
import com.nbdtech.podcastthingy.ui.theme.TagBackground
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val episodeDateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/**
 * All episodes of one podcast, including played ones no longer on the device. [podcast] is null while loading or
 * after the podcast was removed. [onDebugEpisode] is set in debug builds only; long-pressing an episode calls it.
 */
@Composable
fun EpisodeListScreen(
    podcast: PodcastEntity?,
    episodes: List<EpisodeEntity>,
    onBack: () -> Unit,
    onPlay: (episodeId: Long) -> Unit,
    onMarkNotPlayed: (episodeId: Long) -> Unit,
    onSkip: (episodeId: Long) -> Unit,
    onDownload: (episodeId: Long) -> Unit,
    onDebugEpisode: ((EpisodeEntity) -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxSize()) {
        BackButton(stringResource(R.string.back), onBack, Modifier.padding(top = 14.dp, bottom = 4.dp))
        if (podcast != null) {
            Header(podcast, episodes)
        }
        // A visible gray line, unlike the faint dividers between the rows.
        HorizontalDivider(color = colors.outline)
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(episodes, key = { it.id }) { episode ->
                EpisodeRow(
                    episode = episode,
                    onPlay = { onPlay(episode.id) },
                    onMarkNotPlayed = { onMarkNotPlayed(episode.id) },
                    onSkip = { onSkip(episode.id) },
                    onDownload = { onDownload(episode.id) },
                    onLongClick = onDebugEpisode?.let { { it(episode) } },
                )
            }
        }
    }
}

@Composable
private fun Header(podcast: PodcastEntity, episodes: List<EpisodeEntity>) {
    val colors = MaterialTheme.colorScheme
    val onDeviceCount = episodes.count { it.filePath != null }
    Row(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(coverModel(podcast.coverPath, podcast.artworkUrl), size = 72.dp, cornerRadius = 14.dp)
        Column(modifier = Modifier.padding(start = 16.dp)) {
            Text(podcast.title, color = colors.onBackground, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                text = pluralStringResource(R.plurals.episode_count, episodes.size, episodes.size) + " · " +
                    stringResource(R.string.episodes_on_device, onDeviceCount),
                color = colors.onSurfaceVariant,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: EpisodeEntity,
    onPlay: () -> Unit,
    onMarkNotPlayed: () -> Unit,
    onSkip: () -> Unit,
    onDownload: () -> Unit,
    onLongClick: (() -> Unit)?,
) {
    val colors = MaterialTheme.colorScheme
    val onDevice = episode.filePath != null
    var rowModifier = Modifier.fillMaxWidth()
    if (onLongClick != null) rowModifier = rowModifier.combinedClickable(onClick = {}, onLongClick = onLongClick)
    Row(
        modifier = rowModifier.padding(start = 20.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 6.dp),
        ) {
            Text(
                text = episode.title,
                color = if (episode.played) colors.onSurfaceVariant else colors.onBackground,
                fontSize = 15.sp,
                fontWeight = if (episode.played) FontWeight.Medium else FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val details = listOfNotNull(episodeDate(episode.publishedAt), episodeDuration(episode.durationSeconds))
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · "), color = colors.onSurfaceVariant, fontSize = 12.sp)
                }
                if (episode.played) Tag(stringResource(R.string.tag_played), colors.onSurfaceVariant, TagBackground)
                if (onDevice) Tag(stringResource(R.string.tag_on_device), colors.primary, AccentTagBackground)
            }
        }
        if (onDevice) {
            IconButton(onClick = onPlay) {
                Icon(AppIcons.Play, stringResource(R.string.play_episode, episode.title), Modifier.size(22.dp))
            }
        }
        if (episode.played && onDevice) {
            IconButton(onClick = onMarkNotPlayed) {
                Icon(
                    AppIcons.MarkNotPlayed,
                    stringResource(R.string.mark_not_played, episode.title),
                    Modifier.size(22.dp),
                )
            }
        }
        // Skipping marks it as played, so Mark not played then undoes it.
        if (!episode.played && onDevice) {
            IconButton(onClick = onSkip) {
                Icon(AppIcons.NextEpisode, stringResource(R.string.skip_episode, episode.title), Modifier.size(22.dp))
            }
        }
        if (!onDevice) {
            EpisodeDownloadButton(
                title = episode.title,
                downloading = episode.downloadRequested && !episode.downloadFailed,
                onDownload = onDownload,
            )
        }
    }
    HorizontalDivider(color = colors.surfaceVariant)
}

@Composable
private fun Tag(label: String, textColor: Color, background: Color) {
    Text(
        text = label,
        color = textColor,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .background(background, RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

private fun episodeDate(publishedAt: Long?): String? =
    publishedAt?.let { episodeDateFormatter.format(Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault())) }

@Composable
private fun episodeDuration(seconds: Long?): String? {
    if (seconds == null) return null
    val duration = EpisodeDuration.of(seconds)
    return when {
        duration.hours == 0L -> stringResource(R.string.duration_minutes, duration.minutes)
        duration.minutes == 0L -> stringResource(R.string.duration_hours, duration.hours)
        else -> stringResource(R.string.duration_hours_minutes, duration.hours, duration.minutes)
    }
}
