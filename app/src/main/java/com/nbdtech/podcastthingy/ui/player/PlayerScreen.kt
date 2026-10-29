package com.nbdtech.podcastthingy.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.playback.PlaybackRules
import com.nbdtech.podcastthingy.playback.PlaybackState
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import com.nbdtech.podcastthingy.ui.icons.QueueCountIcon

private const val SKIP_BACK_SECONDS = 10
private const val SKIP_FORWARD_SECONDS = 30
private const val MILLIS_PER_SECOND = 1000L

private val publishDateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/**
 * The main screen. [episode] is the episode it shows (the queue's top, which is the current episode while it's
 * queued), or null when nothing is downloaded. [playback] is what the player is doing; when another episode (or none)
 * is loaded, the screen shows [episode] paused at its saved position. [downloadBanner] draws the download banner, if
 * one is showing, with the modifier it's given.
 */
@Composable
fun PlayerScreen(
    queueCount: Int,
    episode: QueueEpisode?,
    playback: PlaybackState,
    speed: Float,
    downloadBanner: @Composable (Modifier) -> Unit,
    onOpenPodcasts: () -> Unit,
    onDownloadNow: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSettings: () -> Unit,
    onPlayPause: (episodeId: Long) -> Unit,
    onSeekBack: (episodeId: Long) -> Unit,
    onSeekForward: (episodeId: Long) -> Unit,
    onSeekTo: (episodeId: Long, positionMs: Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PlayerTopBar(queueCount, onOpenPodcasts, onDownloadNow, onOpenQueue, onOpenSettings)
        // The cover fills the space left above the controls; the banner sits over its top.
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                val cover = episode?.let {
                    coverModel(it.episode.coverPath, artworkUrl = null)
                        ?: coverModel(it.podcastCoverPath, it.podcastArtworkUrl)
                }
                CoverArt(cover, size = minOf(maxWidth, maxHeight), cornerRadius = 24.dp)
            }
            downloadBanner(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp),
            )
        }
        if (episode == null) {
            Text(
                text = stringResource(R.string.queue_empty_title),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 96.dp),
            )
        } else {
            PlayerControls(episode, playback, speed, onPlayPause, onSeekBack, onSeekForward, onSeekTo, onCycleSpeed)
        }
    }
}

// Everything below the cover, aligned to the bottom.
@Composable
private fun PlayerControls(
    item: QueueEpisode,
    playback: PlaybackState,
    speed: Float,
    onPlayPause: (episodeId: Long) -> Unit,
    onSeekBack: (episodeId: Long) -> Unit,
    onSeekForward: (episodeId: Long) -> Unit,
    onSeekTo: (episodeId: Long, positionMs: Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val episode = item.episode
    val loaded = playback.episodeId == episode.id
    val isPlaying = loaded && playback.isPlaying
    val positionMs = if (loaded) playback.positionMs else episode.positionMs
    val feedDurationMs = (episode.durationSeconds ?: 0) * MILLIS_PER_SECOND
    val durationMs = if (loaded && playback.durationMs > 0) playback.durationMs else feedDurationMs
    val fraction = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f

    Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
        Text(
            text = item.podcastTitle.uppercase(),
            color = colors.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = episode.title,
            color = colors.onBackground,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 27.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        )
        // The publish date, styled like the podcast name.
        val publishedAt = episode.publishedAt
        if (publishedAt != null) {
            Text(
                text = publishDateFormatter.format(Instant.ofEpochMilli(publishedAt).atZone(ZoneId.systemDefault()))
                    .uppercase(),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            )
        }
        SeekBar(
            fraction = fraction,
            onSeek = { newFraction -> onSeekTo(episode.id, (newFraction * durationMs).toLong()) },
            modifier = Modifier.padding(top = 12.dp),
        )
        Row {
            Text(PlaybackRules.formatTime(positionMs), color = colors.onSurfaceVariant, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(
                text = "-" + PlaybackRules.formatTime(PlaybackRules.remaining(positionMs, durationMs)),
                color = colors.onSurfaceVariant,
                fontSize = 12.sp,
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Previous, next and not interested arrive with the queue-driven playback rules in step 9.
            IconButton(onClick = {}) {
                Icon(AppIcons.PreviousEpisode, stringResource(R.string.previous_episode), Modifier.size(26.dp))
            }
            SkipButton(AppIcons.SkipBack, SKIP_BACK_SECONDS, stringResource(R.string.skip_back, SKIP_BACK_SECONDS)) {
                onSeekBack(episode.id)
            }
            IconButton(
                onClick = { onPlayPause(episode.id) },
                modifier = Modifier
                    .size(68.dp)
                    .background(colors.primary, CircleShape),
            ) {
                Icon(
                    if (isPlaying) AppIcons.Pause else AppIcons.Play,
                    stringResource(if (isPlaying) R.string.pause else R.string.play),
                    Modifier.size(26.dp),
                    tint = colors.onPrimary,
                )
            }
            SkipButton(
                AppIcons.SkipForward,
                SKIP_FORWARD_SECONDS,
                stringResource(R.string.skip_forward, SKIP_FORWARD_SECONDS),
            ) {
                onSeekForward(episode.id)
            }
            IconButton(onClick = {}) {
                Icon(AppIcons.NextEpisode, stringResource(R.string.next_episode), Modifier.size(26.dp))
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PillButton(onClick = onCycleSpeed, label = stringResource(R.string.playback_speed, PlaybackRules.speedLabel(speed))) {
                Text(
                    stringResource(R.string.speed_value, PlaybackRules.speedLabel(speed)),
                    color = colors.onBackground,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            PillButton(onClick = {}, label = stringResource(R.string.not_interested)) {
                Icon(AppIcons.NotInterested, contentDescription = null, Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                Text(
                    stringResource(R.string.not_interested),
                    color = colors.onSurfaceVariant,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 6.dp),
                )
            }
        }
    }
}

// The −10 s / +30 s buttons: the arrow with the number of seconds under it.
@Composable
private fun SkipButton(icon: ImageVector, seconds: Int, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .size(width = 48.dp, height = 56.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, contentDescription = null, Modifier.size(30.dp))
        Text(
            seconds.toString(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun PillButton(onClick: () -> Unit, label: String, content: @Composable () -> Unit) {
    Row(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .clearAndSetSemantics { contentDescription = label }
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        content()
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
