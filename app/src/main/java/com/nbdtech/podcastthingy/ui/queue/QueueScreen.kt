package com.nbdtech.podcastthingy.ui.queue

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nbdtech.podcastthingy.R
import com.nbdtech.podcastthingy.data.db.QueueEpisode
import com.nbdtech.podcastthingy.data.settings.AppSettings
import com.nbdtech.podcastthingy.ui.common.CoverArt
import com.nbdtech.podcastthingy.ui.common.coverModel
import com.nbdtech.podcastthingy.ui.common.ScreenHeader
import com.nbdtech.podcastthingy.ui.icons.AppIcons
import com.nbdtech.podcastthingy.ui.theme.PlaceholderIcon
import com.nbdtech.podcastthingy.ui.theme.SnackbarAction
import com.nbdtech.podcastthingy.ui.theme.SnackbarBackground
import com.nbdtech.podcastthingy.ui.theme.SnackbarText
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val nightlyTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)

/**
 * The queue in playback order; the top episode is the one playing (or next to play). [settings] give the empty
 * queue's message its nightly download time and Wi-Fi rule.
 */
@Composable
fun QueueScreen(
    queue: List<QueueEpisode>,
    settings: AppSettings,
    onBack: () -> Unit,
    onDownloadNow: () -> Unit,
    onRemove: (episodeId: Long) -> Unit,
    onUndoRemove: (episodeId: Long, position: Int) -> Unit,
    onPlay: (episodeId: Long) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removedMessage = stringResource(R.string.queue_removed)
    val undoLabel = stringResource(R.string.undo)
    val remove: (QueueEpisode) -> Unit = { item ->
        // Undo puts it back where it was.
        val position = queue.indexOf(item)
        onRemove(item.episode.id)
        // Only the latest removal can be undone.
        snackbarHostState.currentSnackbarData?.dismiss()
        scope.launch {
            val result = snackbarHostState.showSnackbar(
                message = removedMessage.format(item.episode.title),
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onUndoRemove(item.episode.id, position)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ScreenHeader(title = stringResource(R.string.queue), onBack = onBack) {
            IconButton(onClick = onDownloadNow) {
                Icon(AppIcons.DownloadNow, stringResource(R.string.download_now), Modifier.size(26.dp))
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            if (queue.isEmpty()) {
                EmptyQueue(settings, onDownloadNow)
            } else {
                // The now-playing row stays in place; only the episodes after it scroll.
                Column(modifier = Modifier.fillMaxSize()) {
                    val nowPlaying = queue.first()
                    QueueRow(
                        item = nowPlaying,
                        nowPlaying = true,
                        onClick = { onPlay(nowPlaying.episode.id) },
                        onRemove = { remove(nowPlaying) },
                    )
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(queue.drop(1), key = { it.episode.id }) { item ->
                            QueueRow(
                                item = item,
                                nowPlaying = false,
                                onClick = { onPlay(item.episode.id) },
                                onRemove = { remove(item) },
                            )
                        }
                    }
                }
            }
        }
        SnackbarHost(hostState = snackbarHostState) { data ->
            Snackbar(
                snackbarData = data,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                containerColor = SnackbarBackground,
                contentColor = SnackbarText,
                actionColor = SnackbarAction,
            )
        }
    }
}

@Composable
private fun QueueRow(item: QueueEpisode, nowPlaying: Boolean, onClick: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val episode = item.episode
    Row(
        modifier = Modifier
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The now-playing row has an accent-colored left edge.
        Box(
            modifier = Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (nowPlaying) colors.primary else Color.Transparent),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The episode's own cover when it has one, else the podcast's.
            val cover = coverModel(episode.coverPath, artworkUrl = null)
                ?: coverModel(item.podcastCoverPath, item.podcastArtworkUrl)
            CoverArt(cover, size = 56.dp, cornerRadius = 10.dp)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 14.dp),
            ) {
                if (nowPlaying) {
                    Text(
                        text = stringResource(R.string.now_playing).uppercase(),
                        color = colors.primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(bottom = 3.dp),
                    )
                }
                Text(
                    text = episode.title,
                    color = colors.onBackground,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.podcastTitle,
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    AppIcons.NotInterested,
                    stringResource(R.string.not_interested_episode, episode.title),
                    Modifier.size(20.dp),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
    HorizontalDivider(color = colors.surfaceVariant)
}

@Composable
private fun EmptyQueue(settings: AppSettings, onDownloadNow: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 40.dp, end = 40.dp, bottom = 80.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(96.dp)
                .background(colors.surfaceVariant, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(AppIcons.EmptyQueue, contentDescription = null, Modifier.size(40.dp), tint = PlaceholderIcon)
        }
        Text(
            text = stringResource(R.string.queue_empty_title),
            color = colors.onBackground,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 22.dp),
        )
        Text(
            text = stringResource(
                if (settings.wifiOnly) R.string.queue_empty_message else R.string.queue_empty_message_any_network,
                nightlyTimeFormatter.format(LocalTime.of(settings.nightlyHour, settings.nightlyMinute)),
            ),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
        Button(
            onClick = onDownloadNow,
            modifier = Modifier
                .padding(top = 24.dp)
                .heightIn(min = 48.dp)
                .fillMaxWidth(fraction = 0.6f),
            colors = ButtonDefaults.buttonColors(containerColor = colors.primary, contentColor = colors.onPrimary),
        ) {
            Icon(AppIcons.DownloadNow, contentDescription = null, Modifier.size(18.dp))
            Text(
                stringResource(R.string.download_now),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
