package com.nbdtech.podcastthingy.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.playback.Normalization
import com.nbdtech.podcastthingy.playback.PlaybackRules
import com.nbdtech.podcastthingy.playback.PlaybackState
import com.nbdtech.podcastthingy.playback.PlayerProblem
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.MissingFileCardBackground
import com.nbdtech.podcastthingy.ui.theme.MissingFileCardText
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.log10
import com.nbdtech.podcastthingy.ui.icons.QueueCountIcon

private const val MILLIS_PER_SECOND = 1000L
private const val MISSING_FILE_COVER_ALPHA = 0.5f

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
    loadingEpisodeId: Long?,
    speed: Float,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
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
    onPrevious: (episodeId: Long) -> Unit,
    onNext: (episodeId: Long) -> Unit,
    onNotInterested: (episodeId: Long) -> Unit,
    onDownloadAgain: (episodeId: Long) -> Unit,
    onPause: () -> Unit,
    // TEMP gain badge.
    normalizeVolume: Boolean,
) {
    // Checked again with every position update, so a file deleted while it plays is noticed; off the main thread,
    // which draws the screen. The answer is kept with the file it's about, so it's never taken for another episode's.
    val filePath = episode?.episode?.filePath
    val missingFilePath by produceState<String?>(initialValue = null, filePath, playback.positionMs) {
        value = withContext(Dispatchers.IO) { filePath?.takeUnless { File(it).exists() } }
    }
    val fileMissing = filePath != null && missingFilePath == filePath
    val isPlaying = episode != null && playback.episodeId == episode.episode.id && playback.isPlaying
    LaunchedEffect(fileMissing, isPlaying) { if (fileMissing && isPlaying) onPause() }
    val playFailed = episode != null && playback.episodeId == episode.episode.id && playback.playFailed
    val problem = PlaybackRules.problem(fileMissing, playFailed)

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
                // TEMP gain badge: the Box, the badge and coverSize go after testing step 13.
                val coverSize = minOf(maxWidth, maxHeight)
                Box {
                    CoverArt(
                        cover,
                        size = coverSize,
                        cornerRadius = 24.dp,
                        // Dimmed while the episode can't play.
                        modifier = Modifier.alpha(if (problem != null) MISSING_FILE_COVER_ALPHA else 1f),
                    )
                    if (episode != null) {
                        TempGainBadge(
                            loaded = playback.episodeId == episode.episode.id,
                            loudnessLufs = playback.loudnessLufs,
                            normalizeVolume = normalizeVolume,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        )
                    }
                }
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
        } else if (problem != null) {
            PlaybackProblem(episode, problem, onDownloadAgain, onNext)
        } else {
            PlayerControls(
                episode,
                playback,
                loadingEpisodeId,
                speed,
                skipBackSeconds,
                skipForwardSeconds,
                onPlayPause,
                onSeekBack,
                onSeekForward,
                onSeekTo,
                onCycleSpeed,
                onPrevious,
                onNext,
                onNotInterested,
            )
        }
    }
}

// Everything below the cover, aligned to the bottom.
@Composable
private fun PlayerControls(
    item: QueueEpisode,
    playback: PlaybackState,
    loadingEpisodeId: Long?,
    speed: Float,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    onPlayPause: (episodeId: Long) -> Unit,
    onSeekBack: (episodeId: Long) -> Unit,
    onSeekForward: (episodeId: Long) -> Unit,
    onSeekTo: (episodeId: Long, positionMs: Long) -> Unit,
    onCycleSpeed: () -> Unit,
    onPrevious: (episodeId: Long) -> Unit,
    onNext: (episodeId: Long) -> Unit,
    onNotInterested: (episodeId: Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val episode = item.episode
    val loaded = playback.episodeId == episode.id
    val isPlaying = loaded && playback.isPlaying
    val loading = loadingEpisodeId == episode.id
    val positionMs = if (loaded) playback.positionMs else episode.positionMs
    val feedDurationMs = (episode.durationSeconds ?: 0) * MILLIS_PER_SECOND
    val durationMs = if (loaded && playback.durationMs > 0) playback.durationMs else feedDurationMs
    val fraction = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f

    Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
        EpisodeNames(item)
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
            IconButton(onClick = { onPrevious(episode.id) }) {
                Icon(AppIcons.PreviousEpisode, stringResource(R.string.previous_episode), Modifier.size(26.dp))
            }
            SkipButton(AppIcons.SkipBack, skipBackSeconds, stringResource(R.string.skip_back, skipBackSeconds)) {
                onSeekBack(episode.id)
            }
            // While the episode loads (estimating its loudness can take seconds), a spinner shows instead of Play.
            IconButton(
                onClick = { onPlayPause(episode.id) },
                enabled = !loading,
                modifier = Modifier
                    .size(68.dp)
                    .background(colors.primary, CircleShape),
            ) {
                if (loading) {
                    val label = stringResource(R.string.loading_episode)
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(26.dp)
                            .semantics { contentDescription = label },
                        color = colors.onPrimary,
                        strokeWidth = 3.dp,
                    )
                } else {
                    Icon(
                        if (isPlaying) AppIcons.Pause else AppIcons.Play,
                        stringResource(if (isPlaying) R.string.pause else R.string.play),
                        Modifier.size(26.dp),
                        tint = colors.onPrimary,
                    )
                }
            }
            SkipButton(
                AppIcons.SkipForward,
                skipForwardSeconds,
                stringResource(R.string.skip_forward, skipForwardSeconds),
            ) {
                onSeekForward(episode.id)
            }
            IconButton(onClick = { onNext(episode.id) }) {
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
            PillButton(onClick = { onNotInterested(episode.id) }, label = stringResource(R.string.not_interested)) {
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

// Shown instead of the controls when the episode can't play (its file is gone, or playing it failed): what happened,
// then Download again and Next.
@Composable
private fun PlaybackProblem(
    item: QueueEpisode,
    problem: PlayerProblem,
    onDownloadAgain: (episodeId: Long) -> Unit,
    onNext: (episodeId: Long) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val episodeId = item.episode.id
    Column(modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 48.dp)) {
        EpisodeNames(item)
        Row(
            modifier = Modifier
                .padding(top = 20.dp)
                .fillMaxWidth()
                .background(MissingFileCardBackground, RoundedCornerShape(14.dp))
                .padding(16.dp),
        ) {
            Icon(AppIcons.Warning, contentDescription = null, Modifier.size(22.dp), tint = colors.error)
            Column(modifier = Modifier.padding(start = 12.dp)) {
                Text(
                    stringResource(
                        when (problem) {
                            PlayerProblem.MISSING_FILE -> R.string.missing_file_title
                            PlayerProblem.CANT_PLAY -> R.string.cant_play_title
                        },
                    ),
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    stringResource(
                        when (problem) {
                            PlayerProblem.MISSING_FILE -> R.string.missing_file_message
                            PlayerProblem.CANT_PLAY -> R.string.cant_play_message
                        },
                    ),
                    color = MissingFileCardText,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = { onDownloadAgain(episodeId) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.surfaceVariant,
                    contentColor = colors.onBackground,
                ),
            ) {
                Text(stringResource(R.string.download_again), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = { onNext(episodeId) },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
            ) {
                Text(stringResource(R.string.next_episode), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// Podcast name, episode name and publish date.
@Composable
private fun EpisodeNames(item: QueueEpisode) {
    val colors = MaterialTheme.colorScheme
    val episode = item.episode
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
}

// The −10 s / +30 s buttons: the arrow with the number of seconds under it. The arrow is centered like the other
// controls; the number hangs below the button so it doesn't push the arrow up.
@Composable
private fun SkipButton(icon: ImageVector, seconds: Int, label: String, onClick: () -> Unit) {
    Box(contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(30.dp))
        }
        Text(
            seconds.toString(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 12.dp)
                .clearAndSetSemantics {},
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
    // TEMP: 40 dp bar, and icon sizes that make each drawn shape (with its stroke) 24.5 dp tall, like the queue icon.
    // Tap areas: podcasts and settings reach the screen edges; download, queue and settings are spaced 3 times as
    // far apart as originally (settings didn't move) and their tap areas meet halfway between the drawn shapes;
    // download's reaches 10 dp further left and podcasts' 10 dp further right. Widths and icon centers are in dp
    // from each tap area's left edge.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TempBarButton(width = 62.dp, iconCenter = 32.dp, onClick = onOpenPodcasts) {
            Icon(AppIcons.Podcasts, stringResource(R.string.podcasts), Modifier.size(31.3.dp))
        }
        Spacer(Modifier.weight(1f))
        TempBarButton(width = 67.8.dp, iconCenter = 38.9.dp, onClick = onDownloadNow) {
            Icon(AppIcons.DownloadNow, stringResource(R.string.download_now), Modifier.size(33.8.dp))
        }
        val queueLabel = stringResource(R.string.queue_with_count, queueCount)
        TempBarButton(width = 67.8.dp, iconCenter = 34.7.dp, onClick = onOpenQueue) {
            QueueCountIcon(
                count = queueCount,
                color = iconColor,
                modifier = Modifier.clearAndSetSemantics { contentDescription = queueLabel },
            )
        }
        TempBarButton(width = 60.35.dp, iconCenter = 28.35.dp, onClick = onOpenSettings) {
            Icon(AppIcons.Settings, stringResource(R.string.settings), Modifier.size(27.6.dp))
        }
    }
}

// TEMP: a top bar button whose tap area is [width] wide, with the icon centered at [iconCenter].
@Composable
private fun TempBarButton(width: Dp, iconCenter: Dp, onClick: () -> Unit, icon: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset(x = iconCenter - TEMP_ICON_SLOT / 2)
                .width(TEMP_ICON_SLOT),
            contentAlignment = Alignment.Center,
        ) {
            icon()
        }
    }
}

private val TEMP_ICON_SLOT = 40.dp

// TEMP gain badge, to check Normalize volume by ear against the numbers. Remove after testing step 13.
@Composable
private fun TempGainBadge(loaded: Boolean, loudnessLufs: Double?, normalizeVolume: Boolean, modifier: Modifier) {
    val gainDb = 20 * log10(Normalization.gain(loudnessLufs, normalizeVolume).toDouble())
    val text = when {
        !loaded -> "Not loaded"
        !normalizeVolume -> "Normalize off · 0 dB"
        loudnessLufs == null -> "Not measured · 0 dB"
        else -> String.format(Locale.ROOT, "%+.1f dB · %.1f LUFS", gainDb, loudnessLufs)
    }
    Text(
        text = text,
        color = Color.White,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
